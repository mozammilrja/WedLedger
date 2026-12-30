package com.wedledger.core.backup

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable data class PackedFile(val name: String, val size: Long, val sha256: String)

@Serializable
data class PackedWedding(val title: String, val start: String? = null, val mode: String = "", val status: String = "")

/**
 * What a backup says about itself. It is the first thing inside the encrypted envelope, so it is neither readable nor
 * changeable from outside. [databaseKey] is made for this one backup: the database lies in it as a SQLCipher file under
 * that key and is never written to a disk in readable form, neither here nor on the phone it is restored to.
 */
@Serializable
data class Manifest(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val schema: Int,
    val app: String,
    val createdAt: Long,
    val database: PackedFile,
    val databaseKey: String,
    val documents: List<PackedFile> = emptyList(),
    /** Off when the user left photos and papers out. */
    val withDocuments: Boolean = true,
    /** Papers that are in the records but whose file was missing when the backup was made. */
    val missing: List<String> = emptyList(),
    val rows: Map<String, Long> = emptyMap(),
    val weddings: List<PackedWedding> = emptyList(),
) {
    companion object {
        const val FORMAT = "wedledger-backup"
        const val VERSION = 1
    }
}

class BadBackup(val why: Why, detail: String = "") : IOException("$why $detail") {
    enum class Why {
        INCOMPLETE,
        DAMAGED,
        NEWER_VERSION,
        TOO_LARGE,
        NO_SPACE,
    }
}

/**
 * The content of the envelope: a ZIP with the manifest, the database and the papers, each compared with its fingerprint
 * while it is read.
 */
internal object Package {
    private const val MANIFEST = "manifest.json"
    private const val DATABASE = "database.db"
    private const val DOCUMENTS = "documents/"
    private const val MAX_MANIFEST = 32L shl 20
    private const val MAX_FILES = 200_000
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val NAME = Regex("[A-Za-z0-9_-]{1,80}\\.[A-Za-z0-9]{1,8}")

    fun write(
        out: OutputStream,
        m: Manifest,
        database: File,
        document: (String) -> InputStream,
        progress: (Int, Int) -> Unit = { _, _ -> },
    ) {
        // Encrypted data and photos don't get any smaller; trying would only cost time. The level must stay the same
        // from beginning to end: changed between two files, Android 12 writes a stream that nobody can read.
        val z = ZipOutputStream(out).apply { setLevel(Deflater.NO_COMPRESSION) }
        fun put(name: String, input: InputStream, sum: String) {
            z.putNextEntry(ZipEntry(name).apply { time = 315_532_800_000L })
            val d = MessageDigest.getInstance("SHA-256")
            DigestInputStream(input, d).use { it.copyTo(z, 1 shl 16) }
            z.closeEntry()
            if (d.digest().text() != sum) throw BadBackup(BadBackup.Why.DAMAGED, name)
        }
        z.putNextEntry(ZipEntry(MANIFEST).apply { time = 315_532_800_000L })
        z.write(json.encodeToString(Manifest.serializer(), m).toByteArray())
        z.closeEntry()
        put(DATABASE, database.inputStream(), m.database.sha256)
        m.documents.forEachIndexed { i, f ->
            put(DOCUMENTS + f.name, document(f.name), f.sha256)
            progress(i + 1, m.documents.size)
        }
        z.finish()
    }

    /**
     * Reads everything once. Each file goes to the place [database] or [document] names, or nowhere when the backup is
     * only being checked. Whoever calls this may use the files only after it has returned: then all of them were there,
     * whole and unchanged.
     */
    fun read(
        input: InputStream,
        manifest: (Manifest) -> Unit = {},
        database: ((InputStream) -> Unit)? = null,
        document: ((String, InputStream) -> Unit)? = null,
        progress: (Int, Int) -> Unit = { _, _ -> },
    ): Manifest {
        val z = ZipInputStream(input)
        val first = z.nextEntry
        if (first?.name != MANIFEST) throw BadBackup(BadBackup.Why.INCOMPLETE, MANIFEST)
        val text = Bounded(z, MAX_MANIFEST).readBytes()
        val m =
            try {
                json.decodeFromString(Manifest.serializer(), text.decodeToString())
            } catch (e: IllegalArgumentException) {
                throw BadBackup(BadBackup.Why.DAMAGED, MANIFEST)
            }
        if (m.format != Manifest.FORMAT) throw BadBackup(BadBackup.Why.DAMAGED, m.format)
        if (m.version > Manifest.VERSION) throw BadBackup(BadBackup.Why.NEWER_VERSION)
        // Only plain names: a name like ../../key must not lead out of the folder.
        if (
            m.documents.size > MAX_FILES ||
                m.documents.any { !NAME.matches(it.name) || it.size < 0 } ||
                m.documents.map { it.name }.toSet().size != m.documents.size ||
                !Regex("[0-9a-f]{64}").matches(m.databaseKey)
        )
            throw BadBackup(BadBackup.Why.DAMAGED, "names")
        manifest(m)
        fun take(f: PackedFile, to: ((InputStream) -> Unit)?) {
            val d = MessageDigest.getInstance("SHA-256")
            val s = Bounded(DigestInputStream(z, d), f.size)
            if (to != null) to(s)
            s.skipRest()
            if (s.read != f.size || d.digest().text() != f.sha256) throw BadBackup(BadBackup.Why.DAMAGED, f.name)
        }
        if (z.nextEntry?.name != DATABASE) throw BadBackup(BadBackup.Why.INCOMPLETE, DATABASE)
        take(m.database, database)
        m.documents.forEachIndexed { i, f ->
            if (z.nextEntry?.name != DOCUMENTS + f.name) throw BadBackup(BadBackup.Why.INCOMPLETE, f.name)
            take(f) { s -> document?.invoke(f.name, s) }
            progress(i + 1, m.documents.size)
        }
        if (z.nextEntry != null) throw BadBackup(BadBackup.Why.DAMAGED, "more files than listed")
        return m
    }

    /**
     * Gives out at most [most] bytes, so a file that claims to be small can't fill the phone. Closing it doesn't close
     * the ZIP.
     */
    private class Bounded(private val i: InputStream, private val most: Long) : InputStream() {
        var read = 0L
            private set

        override fun read(): Int =
            i.read().also { if (it >= 0 && ++read > most) throw BadBackup(BadBackup.Why.TOO_LARGE) }

        override fun read(b: ByteArray, off: Int, len: Int): Int =
            i.read(b, off, len).also {
                if (it > 0) {
                    read += it
                    if (read > most) throw BadBackup(BadBackup.Why.TOO_LARGE)
                }
            }

        override fun close() {}

        fun skipRest() {
            val b = ByteArray(1 shl 16)
            while (read(b) >= 0) Unit
        }
    }

    fun ByteArray.text() = joinToString("") { "%02x".format(it) }

    fun sum(i: InputStream): PackedSum {
        val d = MessageDigest.getInstance("SHA-256")
        var n = 0L
        val b = ByteArray(1 shl 16)
        i.use {
            while (true) {
                val k = it.read(b)
                if (k < 0) break
                d.update(b, 0, k)
                n += k
            }
        }
        return PackedSum(n, d.digest().text())
    }

    data class PackedSum(val size: Long, val sha256: String)
}
