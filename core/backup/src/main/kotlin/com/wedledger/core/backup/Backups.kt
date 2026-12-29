package com.wedledger.core.backup

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.wedledger.core.common.IoDispatcher
import com.wedledger.core.common.TimeSource
import com.wedledger.core.data.DocumentStore
import com.wedledger.core.data.Hub
import com.wedledger.core.data.PreferenceStore
import com.wedledger.core.data.Vault
import com.wedledger.core.data.newId
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.model.BackupRecord
import com.wedledger.core.security.BackupCrypto
import com.wedledger.core.security.DatabaseKey
import com.wedledger.core.security.SecureFiles
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.zetetic.database.sqlcipher.SQLiteConnection
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SQLiteDatabaseHook

/** A restore that was read, checked and prepared. Nothing of the app's own data has been touched so far. */
class Staged
internal constructor(
    val manifest: Manifest,
    /**
     * Whether all its sums agree. If not, the user is told and decides: the file is complete and undamaged, and it may
     * be the only one there is.
     */
    val addsUp: Boolean,
)

/**
 * Backups as one file that only its password opens, on this phone or any other. See [BackupCrypto] for the envelope,
 * [Package] for the content and [Swap] for how a restore takes the place of the data.
 */
@Singleton
class Backups
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val db: WedLedgerDatabase,
    private val key: DatabaseKey,
    private val documents: DocumentStore,
    private val secure: SecureFiles,
    private val preferences: PreferenceStore,
    private val time: TimeSource,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    /** One at a time: they share the folder for the copy. */
    private val one = Mutex()
    private val swap = Swap(context)
    private val room
        get() = File(context.noBackupFilesDir, "backup-copy")

    val canUndo
        get() = swap.canUndo

    val undoSince
        get() = swap.undoSince

    /** The exchange at the last start didn't work, and everything was put back as it was. */
    val failed
        get() = swap.failed

    fun failureSeen() = swap.failureSeen()

    /** How many records there are now, by table: to be laid beside those of a backup. */
    suspend fun counts(tables: List<String>): Map<String, Long> =
        withContext(io) {
            val d = db.openHelper.readableDatabase
            tables.associateWith { t ->
                require(t.all { it.isLowerCase() || it == '_' })
                d.query("SELECT COUNT(*) FROM `$t`").use {
                    it.moveToFirst()
                    it.getLong(0)
                }
            }
        }

    /** Whether all sums agree in every wedding, money and stock. */
    suspend fun addsUp(): Boolean = withContext(io) { com.wedledger.core.data.Hub.sound(db, time.today()) }

    /** Whether the database in use is undamaged and its sums agree. */
    suspend fun intact(): Boolean =
        withContext(io) {
            db.openHelper.readableDatabase.query("PRAGMA quick_check").use {
                it.moveToFirst() && it.getString(0).equals("ok", true)
            } && addsUp()
        }

    private val version: String
        get() = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    /** Writes a backup of all weddings to [out]. The caller owns the stream. */
    suspend fun write(
        out: OutputStream,
        password: CharArray,
        withDocuments: Boolean = true,
        progress: (Int, Int) -> Unit = { _, _ -> },
    ): Manifest = one.withLock {
        withContext(io) {
            room.deleteRecursively()
            room.mkdirs()
            try {
                val once = DatabaseKey.fresh()
                val copy = File(room, "copy.db")
                val dao = db.records()
                // While Room holds the writing lock nobody can change anything, so the copy and the list of papers
                // belong together.
                val papers = db.withTransaction {
                    copy(context.getDatabasePath(WedLedgerDatabase.NAME), key.forSqlCipher(), copy, once)
                    dao.allDocumentFiles()
                }
                val packed = ArrayList<PackedFile>()
                val missing = ArrayList<String>()
                if (withDocuments)
                    for (n in papers) {
                        val f = File(documents.folder, n)
                        if (!f.exists()) missing += n
                        else Package.sum(secure.open(f)).let { packed += PackedFile(n, it.size, it.sha256) }
                    }
                val rows = LinkedHashMap<String, Long>()
                val weddings = ArrayList<PackedWedding>()
                open(copy, once).use { d ->
                    // Restore business data only. Never transfer a writer lease, credentials or a stale outbox.
                    val triggers =
                        d.rawQuery("SELECT name FROM sqlite_master WHERE type='trigger' AND name GLOB 'wl_*'", null)
                            .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
                    triggers.forEach { name ->
                        require(name.matches(Regex("[A-Za-z0-9_]+")))
                        d.execSQL("DROP TRIGGER `$name`")
                    }
                    listOf("wl_link", "wl_out", "wl_in", "wl_history", "wl_audit").forEach {
                        d.execSQL("DROP TABLE IF EXISTS `$it`")
                    }
                    d.names().forEach { t -> rows[t] = d.number("SELECT COUNT(*) FROM `$t`") }
                    d.rawQuery("SELECT title, startDate, mode, status FROM weddings ORDER BY createdAt", null).use { c
                        ->
                        while (c.moveToNext()) weddings +=
                            PackedWedding(c.getString(0), c.text(1), c.getString(2), c.getString(3))
                    }
                }
                val m =
                    Manifest(
                        schema = WedLedgerDatabase.VERSION,
                        app = version,
                        createdAt = time.nowMillis(),
                        database =
                            Package.sum(copy.inputStream()).let { PackedFile("database.db", it.size, it.sha256) },
                        databaseKey = with(Package) { once.text() },
                        documents = packed,
                        withDocuments = withDocuments,
                        missing = missing,
                        rows = rows,
                        weddings = weddings,
                    )
                BackupCrypto.encrypt(password, out) {
                    Package.write(it, m, copy, { n -> secure.open(File(documents.folder, n)) }, progress)
                }
                once.fill(0)
                m
            } finally {
                room.deleteRecursively()
            }
        }
    }

    /**
     * Saves to a file the user chose. A backup that couldn't be finished isn't left lying there looking like a good
     * one.
     */
    suspend fun writeTo(
        uri: Uri,
        password: CharArray,
        withDocuments: Boolean = true,
        byItself: Boolean = false,
        progress: (Int, Int) -> Unit = { _, _ -> },
    ): Manifest {
        var begun = false
        try {
            // Opened and closed in one block: a file opened in a block that is cancelled as it ends would stay open.
            val m =
                withContext(io) {
                    (context.contentResolver.openOutputStream(uri, "wt") ?: throw java.io.IOException("no stream"))
                        .use { out ->
                            begun = true
                            write(out, password, withDocuments, progress)
                        }
                }
            val read = check(uri, password)
            if (read != m) throw BadBackup(BadBackup.Why.DAMAGED, "read back differently")
            val at = m.createdAt
            preferences.change { it.copy(lastBackupAt = at) }
            remember(uri, m, byItself)
            return m
        } catch (e: Throwable) {
            if (begun)
                withContext(kotlinx.coroutines.NonCancellable + io) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
                }
            throw e
        }
    }

    /** Notes when and where a backup went. If only this fails, the backup is still a good one. */
    private suspend fun remember(uri: Uri, m: Manifest, byItself: Boolean) =
        withContext(io) {
            runCatching {
                var name = uri.lastPathSegment.orEmpty().substringAfterLast('/')
                var size = 0L
                context.contentResolver
                    .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                    ?.use { c ->
                        if (c.moveToFirst()) {
                            name = c.getString(0) ?: name
                            size = c.getLong(1)
                        }
                    }
                val dao = db.records()
                db.withTransaction {
                    dao.add(
                        BackupRecord(
                            newId(),
                            m.createdAt,
                            name,
                            size,
                            m.database.sha256,
                            m.rows.values.sum().toInt(),
                            m.documents.size,
                            if (byItself) "auto" else "hand",
                            true,
                        )
                    )
                    dao.listBackupRecord()
                        .sortedByDescending { it.at }
                        .drop(MOST_NOTED)
                        .forEach { dao.deleteBackupRecord(it.id) }
                }
            }
        }

    /** Reads a backup from beginning to end and compares every fingerprint. Writes nothing. */
    suspend fun check(uri: Uri, password: CharArray): Manifest =
        withContext(io) { input(uri).use { BackupCrypto.decrypt(password, it) { s -> Package.read(s) } } }

    /** With what Android would clear away for it, such as the caches of other apps. */
    private fun roomLeft(): Long =
        context.getSystemService(android.os.storage.StorageManager::class.java).let {
            it.getAllocatableBytes(it.getUuidForPath(context.filesDir))
        }

    private fun input(uri: Uri): InputStream =
        context.contentResolver.openInputStream(uri) ?: throw java.io.IOException("no stream")

    /** Prepares a restore completely, but changes nothing yet. Throws when anything about the backup isn't right. */
    suspend fun stage(uri: Uri, password: CharArray, progress: (Int, Int) -> Unit = { _, _ -> }): Staged =
        one.withLock {
            withContext(io) {
                swap.discard()
                swap.prepare()
                room.deleteRecursively()
                room.mkdirs()
                try {
                    val arrived = File(room, "arrived.db")
                    val m =
                        input(uri).use { i ->
                            BackupCrypto.decrypt(password, i) { s ->
                                Package.read(
                                    s,
                                    { x ->
                                        val need = x.database.size * 3 + x.documents.sumOf { it.size } + SPARE
                                        if (roomLeft() < need) throw BadBackup(BadBackup.Why.NO_SPACE)
                                        if (x.schema > WedLedgerDatabase.VERSION)
                                            throw BadBackup(BadBackup.Why.NEWER_VERSION)
                                    },
                                    { d -> arrived.outputStream().use { d.copyTo(it) } },
                                    { n, d -> secure.write(d, File(swap.stagedDocuments, n)) },
                                    progress,
                                )
                            }
                        }
                    val once = ByteArray(32) { m.databaseKey.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
                    open(arrived, once).use { d ->
                        if (
                            d.word("PRAGMA integrity_check") != "ok" ||
                                d.rawQuery("PRAGMA foreign_key_check", null).use { it.count } > 0
                        )
                            throw BadBackup(BadBackup.Why.DAMAGED, "database")
                        if (d.number("PRAGMA user_version") != m.schema.toLong())
                            throw BadBackup(BadBackup.Why.DAMAGED, "schema")
                        for ((t, n) in m.rows) if (d.number("SELECT COUNT(*) FROM `$t`") != n)
                            throw BadBackup(BadBackup.Why.INCOMPLETE, t)
                    }
                    // Now under this phone's own key. Opening it with Room runs the migrations, and then the ledger's
                    // own proofs are worked out.
                    copy(arrived, DatabaseKey.raw(once), swap.stagedDatabase, key.forSqlCipher(), raw = true)
                    once.fill(0)
                    arrived.delete()
                    Staged(m, sound(swap.stagedDatabase))
                } catch (e: Throwable) {
                    swap.discard()
                    throw e
                } finally {
                    room.deleteRecursively()
                }
            }
        }

    fun discard() = swap.discard()

    private suspend fun sound(f: File): Boolean {
        val d =
            Vault.builder(context, f.path)
                .openHelperFactory {
                    net.zetetic.database.sqlcipher.SupportOpenHelperFactory(key.forSqlCipher()).create(it)
                }
                .build()
        try {
            val fine = Hub.sound(d, time.today())
            d.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
            return fine
        } finally {
            d.close()
        }
    }

    /** The restore takes effect when the app starts again, which this does at once. */
    fun accept(@Suppress("UNUSED_PARAMETER") staged: Staged) {
        swap.accept()
        restart()
    }

    fun undo() {
        swap.undo()
        restart()
    }

    fun forgetUndo() = swap.forget()

    private fun restart(): Nothing {
        val i = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
        context.startActivity(android.content.Intent.makeRestartActivityTask(i.component))
        Runtime.getRuntime().exit(0)
        throw IllegalStateException()
    }

    private fun open(f: File, k: ByteArray): SQLiteDatabase {
        System.loadLibrary("sqlcipher")
        return SQLiteDatabase.openDatabase(f.path, DatabaseKey.raw(k), null, SQLiteDatabase.OPEN_READWRITE, null, null)
    }

    /**
     * An encrypted copy under another key, made by SQLCipher itself. [raw]: both keys are given in the form SQLCipher
     * takes. All of it runs on the one connection that is just being opened. Asked through the database object, the
     * steps would be spread over several connections, and the others know nothing of the attached copy.
     */
    private fun copy(from: File, fromKey: ByteArray, to: File, toKey: ByteArray, raw: Boolean = false) {
        System.loadLibrary("sqlcipher")
        to.delete()
        to.parentFile?.mkdirs()
        val k = (if (raw) toKey else DatabaseKey.raw(toKey)).toString(Charsets.US_ASCII)
        var done = false
        val work =
            object : SQLiteDatabaseHook {
                override fun preKey(c: SQLiteConnection) {}

                override fun postKey(c: SQLiteConnection) {
                    if (done) return
                    val v = c.executeForLong("PRAGMA user_version", null, null)
                    c.execute("ATTACH DATABASE '${to.path.replace("'", "''")}' AS copy KEY \"$k\"", null, null)
                    c.executeRaw("SELECT sqlcipher_export('copy')", null, null)
                    c.execute("PRAGMA copy.user_version = $v", null, null)
                    c.execute("DETACH DATABASE copy", null, null)
                    done = true
                }
            }
        // The attached copy is opened with the same rights as this file, so it may only be created if this one could
        // be. That it is there is checked first.
        if (!from.exists()) throw java.io.FileNotFoundException(from.name)
        SQLiteDatabase.openDatabase(
                from.path,
                fromKey,
                null,
                SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY,
                null,
                work,
            )
            .use { it.number("PRAGMA user_version") }
        if (!done) throw java.io.IOException("copy")
    }

    private fun SQLiteDatabase.number(q: String) =
        rawQuery(q, null).use {
            it.moveToFirst()
            it.getLong(0)
        }

    private fun SQLiteDatabase.word(q: String) =
        rawQuery(q, null).use {
            it.moveToFirst()
            it.getString(0).orEmpty()
        }

    private fun SQLiteDatabase.names() =
        rawQuery(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'android_%' AND name NOT LIKE 'room_%' ORDER BY name",
                null,
            )
            .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

    private fun Cursor.text(i: Int) = if (isNull(i)) null else getString(i)

    companion object {
        private const val MOST_NOTED = 30
        private const val SPARE = 50L shl 20
        const val MIME = "application/octet-stream"
        const val EXTENSION = "wlbackup"
    }
}
