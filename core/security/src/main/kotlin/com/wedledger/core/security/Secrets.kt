package com.wedledger.core.security

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.security.SecureRandom

/** The next [n] bytes, fewer only at the end. `InputStream.readNBytes` exists only from Android 13. */
internal fun InputStream.upTo(n: Int): ByteArray {
    val out = ByteArray(n)
    var at = 0
    while (at < n) {
        val got = read(out, at, n - at)
        if (got < 0) break
        at += got
    }
    return if (at == n) out else out.copyOf(at)
}

/** Reads to the end: only then is an encrypted stream known to be complete and unchanged. */
internal fun InputStream.drain() {
    val b = ByteArray(1 shl 16)
    while (read(b) >= 0) Unit
}

internal fun random(n: Int) = ByteArray(n).also { SecureRandom().nextBytes(it) }

internal fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

/** Makes a rename survive a power cut. */
internal fun File.syncFolder() {
    runCatching { FileChannel.open(absoluteFile.parentFile!!.toPath(), StandardOpenOption.READ).use { it.force(true) } }
}

/** A small secret in a file, wrapped by the Keystore. It is on disk completely before anyone gets to use it. */
class SecretFile(private val file: File, private val wrapper: Wrapper) {
    val exists
        get() = file.exists()

    @Synchronized fun read(): ByteArray? = if (file.exists()) wrapper.unwrap(file.readBytes()) else null

    @Synchronized
    fun write(secret: ByteArray) {
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        FileOutputStream(tmp).use {
            it.write(wrapper.wrap(secret))
            it.fd.sync()
        }
        if (!tmp.renameTo(file)) throw IOException("the key could not be stored")
        file.syncFolder()
    }

    @Synchronized
    fun delete() {
        file.delete()
    }

    @Synchronized fun orCreate(make: () -> ByteArray): ByteArray = read() ?: make().also(::write)
}

/**
 * The key of the database: 32 random bytes made on the first start, kept only in wrapped form. SQLCipher takes it as a
 * raw key (x'…'), so opening the database needs no key stretching; stretching protects short passwords, and this is 256
 * random bits.
 */
class DatabaseKey(private val secret: SecretFile) {
    val exists
        get() = secret.exists

    fun forSqlCipher(): ByteArray = raw(secret.orCreate { random(32) })

    companion object {
        fun raw(key: ByteArray): ByteArray {
            require(key.size == 32)
            return "x'${key.hex()}'".toByteArray(Charsets.US_ASCII)
        }

        fun fresh(): ByteArray = random(32)
    }
}
