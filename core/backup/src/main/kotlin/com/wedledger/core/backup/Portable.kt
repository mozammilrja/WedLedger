package com.wedledger.core.backup

import android.content.Context
import android.database.Cursor
import com.wedledger.core.common.IoDispatcher
import com.wedledger.core.common.TimeSource
import com.wedledger.core.data.DocumentStore
import com.wedledger.core.database.WedLedgerDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/** What the app takes up on this phone. */
data class Space(
    val database: Long,
    val documents: Long,
    val files: Int,
    val copy: Long,
    val loose: Long,
    val app: Long,
) {
    val total
        get() = database + documents + copy
}

/**
 * Everything of one wedding in open formats, so nobody is tied to this app. Readable by anyone who has the file; the
 * user is told so first.
 */
@Singleton
class Portable
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val db: WedLedgerDatabase,
    private val documents: DocumentStore,
    private val time: TimeSource,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    /** One ZIP: data.json with every table and column, and the papers under their own names if wanted. */
    suspend fun write(
        out: OutputStream,
        weddingId: String,
        withDocuments: Boolean,
        /** The record about Mahr and papers marked as private. */
        withPrivate: Boolean = false,
    ) =
        withContext(io) {
            val z = ZipOutputStream(out)
            z.putNextEntry(ZipEntry("data.json"))
            val w = z.bufferedWriter()
            val d = db.openHelper.readableDatabase
            w.write(
                "{\"format\":\"wedledger-export\",\"version\":1,\"schema\":${WedLedgerDatabase.VERSION},\"createdAt\":${time.nowMillis()},\"note\":\"Amounts are in paise, quantities in thousandths of a gram, millilitre or piece.\",\"tables\":{"
            )
            var first = true
            for (t in tables(d)) {
                if (!withPrivate && t in PRIVATE) continue
                val key = if (t == "weddings") "id" else "weddingId"
                d.query(
                        "SELECT * FROM `$t` WHERE `$key` = ?" +
                            if (t == "documents" && !withPrivate) " AND private = 0" else "",
                        arrayOf(weddingId),
                    )
                    .use { c ->
                        w.write((if (first) "" else ",") + JsonPrimitive(t) + ":[")
                        first = false
                        var row = 0
                        while (c.moveToNext()) {
                            w.write(if (row++ > 0) ",\n{" else "\n{")
                            for (i in 0 until c.columnCount) w.write(
                                (if (i > 0) "," else "") + JsonPrimitive(c.getColumnName(i)) + ":" + value(c, i)
                            )
                            w.write("}")
                        }
                        w.write("]")
                    }
            }
            w.write("}}")
            w.flush()
            z.closeEntry()
            if (withDocuments) {
                val used = HashSet<String>()
                for (x in db.records().listDocument(weddingId)) if (
                    !x.archived && (withPrivate || !x.private) && File(documents.folder, x.fileName).exists()
                ) {
                    val ext = x.fileName.substringAfterLast('.')
                    val base =
                        x.title
                            .substringBeforeLast('.')
                            .map { if (it.isLetterOrDigit() || it in " -_") it else '_' }
                            .joinToString("")
                            .trim()
                            .take(60)
                            .ifBlank { "document" }
                    var n = "$base.$ext"
                    var i = 2
                    while (!used.add(n.lowercase())) n = "$base ${i++}.$ext"
                    z.putNextEntry(ZipEntry("documents/$n"))
                    documents.open(x).use { it.copyTo(z) }
                    z.closeEntry()
                }
            }
            z.finish()
        }

    private companion object {
        val PRIVATE = setOf("mahr", "mahr_payments")
    }

    private fun value(c: Cursor, i: Int): String =
        when (c.getType(i)) {
            Cursor.FIELD_TYPE_NULL -> JsonNull.toString()
            Cursor.FIELD_TYPE_INTEGER -> c.getLong(i).toString()
            Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i).toString()
            else -> JsonPrimitive(c.getString(i)).toString()
        }

    /** Only tables that belong to a wedding. */
    private fun tables(d: androidx.sqlite.db.SupportSQLiteDatabase): List<String> {
        val all =
            d.query("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name").use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0)) }
            }
        return all.filter { t ->
            t == "weddings" ||
                d.query("SELECT COUNT(*) FROM pragma_table_info(?) WHERE name = 'weddingId'", arrayOf(t)).use {
                    it.moveToFirst()
                    it.getInt(0) > 0
                }
        }
    }

    suspend fun space(): Space =
        withContext(io) {
            val base = context.getDatabasePath(WedLedgerDatabase.NAME)
            val l = documents.folder.listFiles().orEmpty().filter { it.isFile }
            Space(
                listOf("", "-wal", "-shm").sumOf { File(base.path + it).length() },
                l.sumOf { it.length() },
                l.size,
                Swap(context).before.walkBottomUp().filter { it.isFile }.sumOf { it.length() },
                loose(l).sumOf { it.length() },
                File(context.applicationInfo.sourceDir).length() +
                    context.applicationInfo.splitSourceDirs.orEmpty().sumOf { File(it).length() },
            )
        }

    /**
     * Files no record knows: left behind when something was interrupted. Only what is older than a day, so nothing that
     * is just being saved.
     */
    private suspend fun loose(l: List<File>): List<File> {
        val known = db.records().allDocumentFiles().toSet()
        return l.filter { it.name !in known && it.lastModified() < time.nowMillis() - 86_400_000L }
    }

    /** Deletes the papers of a wedding that was just erased. */
    suspend fun forget(names: List<String>) =
        withContext(io) {
            val known = db.records().allDocumentFiles().toSet()
            for (n in names) if (n !in known) File(documents.folder, n).delete()
        }

    suspend fun clean(): Int =
        withContext(io) {
            val l = loose(documents.folder.listFiles().orEmpty().filter { it.isFile })
            context.cacheDir.deleteRecursively()
            l.count { it.delete() }
        }
}
