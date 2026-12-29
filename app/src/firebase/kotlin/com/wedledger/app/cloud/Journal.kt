package com.wedledger.app.cloud

import android.database.Cursor
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.wedledger.core.data.kitchen
import com.wedledger.core.data.money
import com.wedledger.core.data.newId
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.finance.Books
import com.wedledger.core.inventory.Kitchen
import java.time.LocalDate
import kotlinx.serialization.json.*

internal data class Link(
    val uid: String,
    val project: String,
    val wedding: String,
    val revision: Long,
    val pending: Long,
    val time: Long,
    val state: String,
    val next: Long,
    val failures: Int,
)

internal data class Delta(val table: String, val key: String, val data: Map<String, Any?>?) {
    fun fields() = mapOf("table" to table, "key" to key, "deleted" to (data == null), "data" to data.orEmpty())
}

/** The name of a row across all phones. */
internal data class RowKey(val table: String, val key: String)

/** One step of the syncing that is over: how many rows went up or came down. */
internal data class Passed(val revision: Long, val sent: Boolean, val rows: Int, val at: Long)

internal data class Batch(val id: String, val base: Long, val complete: Boolean, val rows: List<Delta>)

internal class Diverged : Exception()

internal class UnsafeRecord : Exception()

private fun SupportSQLiteDatabase.rows(sql: String, vararg args: Any?) = query(sql, args)

private fun SupportSQLiteDatabase.runSql(sql: String, vararg args: Any?) = execSQL(sql, args)

private fun SupportSQLiteDatabase.exists(sql: String, vararg args: Any?) = rows(sql, *args).use { it.moveToFirst() }

private fun json(data: Map<String, Any?>) = buildJsonObject {
    data.forEach { (k, v) ->
        put(
            k,
            when (v) {
                is Long -> JsonPrimitive(v)
                is String -> JsonPrimitive(v)
                null -> JsonNull
                else -> throw UnsafeRecord()
            },
        )
    }
}
    .toString()

private fun Cursor.delta() =
    Delta(
        getString(0),
        getString(1),
        if (isNull(2)) null
        else
            Json.parseToJsonElement(getString(2)).jsonObject.mapValues { (_, v) ->
                when {
                    v is JsonNull -> null
                    v.jsonPrimitive.isString -> v.jsonPrimitive.content
                    else -> v.jsonPrimitive.long
                }
            },
    )

/**
 * Auxiliary tables in the same SQLCipher file. Triggers run in the Room writer's transaction, including cascades. Only
 * explicitly linked weddings are captured. No network call ever holds the Room writer.
 */
internal class Journal(private val db: WedLedgerDatabase, val device: String) {
    private val tables = WedLedgerDatabase.TABLES - setOf("templates", "backups", "scans")
    private val columns = mutableMapOf<String, Map<String, String>>()
    private var ready = false

    private suspend fun <T> transaction(action: suspend SupportSQLiteDatabase.() -> T): T = db.withTransaction {
        val sql = db.openHelper.writableDatabase
        if (!ready || !sql.exists("SELECT 1 FROM sqlite_master WHERE name='wl_link'")) install(sql)
        sql.action()
    }

    private fun scope(t: String) = if (t == "weddings") "id" else "weddingId"

    private fun key(t: String) = if (t == "settings") "name" else "id"

    /**
     * What a row is called in the cloud. The history is numbered by each phone on its own, so there its number is made
     * from the moment it was written; otherwise two phones would give the same number to different entries.
     */
    private fun name(t: String, prefix: String) =
        if (t == "audit") "($prefix`at`*4096+$prefix`id`%4096)" else "$prefix`${key(t)}`"

    private fun payload(t: String, prefix: String) =
        columns.getValue(t).keys.joinToString(",", "json_object(", ")") {
            val value =
                if (t == "documents" && it == "text") "''" else if (it == key(t)) name(t, prefix) else "$prefix`$it`"
            "'$it',$value"
        }

    private fun install(sql: SupportSQLiteDatabase) =
        with(sql) {
            execSQL(
                """CREATE TABLE IF NOT EXISTS wl_link(
            project TEXT PRIMARY KEY, uid TEXT NOT NULL, w TEXT NOT NULL UNIQUE, device TEXT NOT NULL,
            rev INTEGER NOT NULL DEFAULT 0, muted INTEGER NOT NULL DEFAULT 0, stamp INTEGER NOT NULL DEFAULT 0,
            state TEXT NOT NULL DEFAULT 'pending', next INTEGER NOT NULL DEFAULT 0, failures INTEGER NOT NULL DEFAULT 0,
            flight TEXT, until_seq INTEGER, boundary INTEGER)"""
            )
            execSQL(
                "CREATE TABLE IF NOT EXISTS wl_out(seq INTEGER PRIMARY KEY AUTOINCREMENT, p TEXT, t TEXT,k TEXT,d TEXT)"
            )
            execSQL("CREATE INDEX IF NOT EXISTS wl_queue ON wl_out(p,seq)")
            execSQL(
                "CREATE TABLE IF NOT EXISTS wl_in(seq INTEGER PRIMARY KEY AUTOINCREMENT,p TEXT,t TEXT,k TEXT,d TEXT)"
            )
            execSQL("CREATE TABLE IF NOT EXISTS wl_history(p TEXT,rev INTEGER,direction TEXT,n INTEGER,at INTEGER)")
            execSQL("CREATE TABLE IF NOT EXISTS wl_audit(p TEXT,remote TEXT,local INTEGER,PRIMARY KEY(p,remote))")
            // A backup of another phone brings its links along. They say nothing about this one.
            for (t in listOf("wl_out", "wl_in", "wl_history", "wl_audit")) runSql(
                "DELETE FROM $t WHERE p IN (SELECT project FROM wl_link WHERE device<>?)",
                device,
            )
            runSql("DELETE FROM wl_link WHERE device<>?", device)
            for (t in tables) {
                columns[t] =
                    query("PRAGMA table_info(`$t`)").use { c ->
                        buildMap { while (c.moveToNext()) put(c.getString(1), c.getString(2)) }
                    }
                val w = scope(t)
                for (event in listOf("INSERT", "UPDATE", "DELETE")) {
                    val row = if (event == "DELETE") "OLD" else "NEW"
                    val body = if (event == "DELETE") "NULL" else payload(t, "NEW.")
                    execSQL(
                        """CREATE TRIGGER IF NOT EXISTS wl_${t}_$event AFTER $event ON `$t`
                    WHEN EXISTS(SELECT 1 FROM wl_link WHERE w=$row.$w AND muted=0)
                    BEGIN INSERT INTO wl_out(p,t,k,d)
                    SELECT project,'$t',CAST(${name(t, "$row.")} AS TEXT),$body FROM wl_link WHERE w=$row.$w;
                    END"""
                    )
                }
            }
            ready = true
        }

    suspend fun links(uid: String) = transaction {
        rows(
                """SELECT project,w,rev,(SELECT count(*) FROM wl_out WHERE p=project),stamp,state,next,failures
            FROM wl_link WHERE uid=? AND device=? ORDER BY project""",
                uid,
                device,
            )
            .use { c ->
                buildList {
                    while (c.moveToNext()) add(
                        Link(
                            uid,
                            c.getString(0),
                            c.getString(1),
                            c.getLong(2),
                            c.getLong(3),
                            c.getLong(4),
                            c.getString(5),
                            c.getLong(6),
                            c.getInt(7),
                        )
                    )
                }
            }
    }

    suspend fun attach(uid: String, project: String, wedding: String, restoring: Boolean) = transaction {
        if (
            exists("SELECT 1 FROM wl_link WHERE w=? OR project=?", wedding, project) ||
                exists("SELECT 1 FROM weddings WHERE id=?", wedding) == restoring
        )
            throw Diverged()
        runSql("INSERT INTO wl_link(project,uid,w,device) VALUES (?,?,?,?)", project, uid, wedding, device)
        if (!restoring)
            for (t in tables) {
                runSql(
                    """INSERT INTO wl_out(p,t,k,d) SELECT ?,'$t',CAST(${name(t, "")} AS TEXT),${payload(t,"")}
                FROM `$t` WHERE ${scope(t)}=? ORDER BY rowid""",
                    project,
                    wedding,
                )
            }
    }

    suspend fun detach(uid: String, project: String) = transaction {
        if (!exists("SELECT 1 FROM wl_link WHERE uid=? AND project=?", uid, project)) return@transaction
        for (t in listOf("wl_in", "wl_out", "wl_audit", "wl_history")) runSql("DELETE FROM $t WHERE p=?", project)
        runSql("DELETE FROM wl_link WHERE project=?", project)
    }

    suspend fun status(l: Link, state: String, wait: Long = 0) = transaction {
        runSql(
            """UPDATE wl_link SET state=?,next=?,failures=? WHERE project=? AND uid=?""",
            state,
            if (wait == 0L) 0L else System.currentTimeMillis() + wait,
            if (wait == 0L) 0 else l.failures + 1,
            l.project,
            l.uid,
        )
    }

    suspend fun history(l: Link) = transaction {
        rows("SELECT rev,direction,n,at FROM wl_history WHERE p=? ORDER BY rev DESC LIMIT 30", l.project).use { c ->
            buildList {
                while (c.moveToNext()) add(Passed(c.getLong(0), c.getString(1) == "↑", c.getInt(2), c.getLong(3)))
            }
        }
    }

    /** What came from the cloud so far without being complete, and what waits here, each row as it was last. */
    suspend fun arrived(l: Link): List<Delta> = transaction {
        rows("SELECT t,k,d FROM wl_in WHERE p=? ORDER BY seq", l.project).use { c ->
            buildList { while (c.moveToNext()) add(c.delta()) }
        }
    }

    suspend fun waiting(l: Link): Map<RowKey, Delta> = transaction { out(l.project) }

    private fun SupportSQLiteDatabase.out(p: String): Map<RowKey, Delta> =
        rows("SELECT t,k,d FROM wl_out WHERE p=? ORDER BY seq", p).use { c ->
            buildMap { while (c.moveToNext()) c.delta().let { put(RowKey(it.table, it.key), it) } }
        }

    /**
     * Brings two phones back together. Everything of [there] is taken in, except the rows in [mine], which stay as they
     * are here and are sent again. With [dropOwn] nothing of this phone is sent any more. If the books don't add up
     * afterwards, nothing of it has happened.
     */
    suspend fun merge(l: Link, revision: Long, there: Map<RowKey, Delta>, mine: Set<RowKey>, dropOwn: Boolean) =
        transaction {
            val p = l.project
            if (!exists("SELECT 1 FROM wl_link WHERE project=? AND uid=? AND rev=?", p, l.uid, l.revision))
                throw Diverged()
            val own = if (dropOwn) emptyMap() else out(p)
            runSql("UPDATE wl_link SET muted=1 WHERE project=?", p)
            execSQL("PRAGMA defer_foreign_keys=ON")
            for ((k, d) in there) {
                d.data?.let { check(l, d, it) }
                if (k !in own || k !in mine) applyRow(l, d)
            }
            runSql("DELETE FROM wl_in WHERE p=?", p)
            runSql("DELETE FROM wl_out WHERE p=?", p)
            for ((k, d) in own) if (k !in there || k in mine)
                runSql("INSERT INTO wl_out(p,t,k,d) VALUES(?,?,?,?)", p, d.table, d.key, d.data?.let(::json))
            prove(l)
            runSql(
                """UPDATE wl_link SET rev=?,muted=0,stamp=?,state='pending',next=0,failures=0,
                flight=NULL,until_seq=NULL,boundary=NULL WHERE project=?""",
                revision,
                System.currentTimeMillis(),
                p,
            )
            runSql("INSERT INTO wl_history VALUES(?,?,?,?,?)", p, revision, "↓", there.size, System.currentTimeMillis())
        }

    /** Rows refer to each other, and the sums of money and stock agree. Otherwise the whole transaction is undone. */
    private suspend fun SupportSQLiteDatabase.prove(l: Link) {
        if (exists("PRAGMA foreign_key_check")) throw UnsafeRecord()
        val dao = db.records()
        dao.getWedding(l.wedding)?.let { w ->
            if (
                !Books(dao.money(w), LocalDate.now()).isSound ||
                    !Kitchen(dao.kitchen(w.id), w.mode, LocalDate.now()).isSound
            )
                throw UnsafeRecord()
        }
    }

    suspend fun pending(l: Link) = transaction {
        rows("SELECT t,count(*) FROM wl_out WHERE p=? GROUP BY t ORDER BY t", l.project).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0) to c.getLong(1)) }
        }
    }

    // Freeze the high-water mark and request ID before sending. A lost acknowledgement replays exactly that batch.
    suspend fun next(l: Link): Batch? = transaction {
        val p = l.project
        val (id, limit, end) =
            rows(
                    """SELECT flight,until_seq,coalesce(boundary,(SELECT max(seq) FROM wl_out WHERE p=?))
            FROM wl_link WHERE project=? AND rev=? AND uid=?""",
                    p,
                    p,
                    l.revision,
                    l.uid,
                )
                .use {
                    if (!it.moveToFirst()) throw Diverged()
                    Triple(it.getString(0), it.getLong(1), it.getLong(2))
                }
        if (end == 0L) return@transaction null
        var size = 0
        var last = 0L
        val changes = mutableListOf<Delta>()
        rows(
                "SELECT t,k,d,seq FROM wl_out WHERE p=? AND seq<=? ORDER BY seq LIMIT 150",
                p,
                if (id == null) end else limit,
            )
            .use { c ->
                while (c.moveToNext()) {
                    val n = (c.getString(2)?.toByteArray()?.size ?: 0) + 512
                    if (n > 500_000) throw UnsafeRecord()
                    if (size + n > 3_000_000) break
                    size += n
                    changes += c.delta()
                    last = c.getLong(3)
                }
            }
        if (changes.isEmpty() || (id != null && last != limit)) throw Diverged()
        val op = id ?: newId()
        runSql("UPDATE wl_link SET flight=?,until_seq=?,boundary=? WHERE project=?", op, last, end, p)
        Batch(op, l.revision, last == end, changes)
    }

    private fun SupportSQLiteDatabase.advance(l: Link, b: Batch, send: Boolean) {
        val p = l.project
        val now = System.currentTimeMillis()
        runSql(
            """UPDATE wl_link SET rev=rev+1,muted=0,stamp=?,state=?,next=0,failures=0,
            flight=NULL,until_seq=NULL,boundary=CASE WHEN ? THEN NULL ELSE boundary END WHERE project=?""",
            now,
            if (b.complete) "synced" else "pending",
            if (b.complete) 1 else 0,
            p,
        )
        runSql("INSERT INTO wl_history VALUES(?,?,?,?,?)", p, l.revision + 1, if (send) "↑" else "↓", b.rows.size, now)
        runSql("DELETE FROM wl_history WHERE p=? AND rev<?", p, l.revision - 99)
    }

    suspend fun acknowledge(l: Link, b: Batch) = transaction {
        if (!exists("SELECT 1 FROM wl_link WHERE project=? AND flight=? AND rev=?", l.project, b.id, b.base))
            throw Diverged()
        runSql(
            "DELETE FROM wl_out WHERE p=? AND seq <= (SELECT until_seq FROM wl_link WHERE project=?)",
            l.project,
            l.project,
        )
        advance(l, b, true)
    }

    suspend fun receive(l: Link, b: Batch) = transaction {
        val p = l.project
        if (
            l.revision != b.base ||
                !exists("SELECT 1 FROM wl_link WHERE project=? AND uid=? AND rev=?", p, l.uid, b.base) ||
                exists("SELECT 1 FROM wl_out WHERE p=?", p)
        )
            throw Diverged()
        for (d in b.rows) {
            val t = d.table
            if (t !in columns) throw UnsafeRecord()
            d.data?.let { check(l, d, it) }
            runSql("INSERT INTO wl_in(p,t,k,d) VALUES(?,?,?,?)", p, t, d.key, d.data?.let(::json))
        }
        if (b.complete) {
            runSql("UPDATE wl_link SET muted=1 WHERE project=?", p)
            execSQL("PRAGMA defer_foreign_keys=ON")
            rows("SELECT t,k,d FROM wl_in WHERE p=? ORDER BY seq", p).use { c ->
                while (c.moveToNext()) applyRow(l, c.delta())
            }
            prove(l)
            runSql("DELETE FROM wl_in WHERE p=?", p)
        }
        advance(l, b, false)
    }

    /** A row from the cloud has every column in its right type, and belongs to this wedding. */
    private fun check(l: Link, d: Delta, data: Map<String, Any?>) {
        val t = d.table
        val schema = columns[t] ?: throw UnsafeRecord()
        if (
            schema.keys != data.keys ||
                data[scope(t)] != l.wedding ||
                data[key(t)].toString() != d.key ||
                schema.any { (k, type) ->
                    data[k]?.let { if (type == "INTEGER") it !is Long else it !is String } == true
                }
        )
            throw UnsafeRecord()
        if (
            t == "documents" &&
                (!Regex("[A-Za-z0-9_-]{1,80}\\.[A-Za-z0-9]{1,8}").matches(data["fileName"].toString()) ||
                    data["text"] != "")
        )
            throw UnsafeRecord()
    }

    private fun SupportSQLiteDatabase.known(l: Link, d: Delta) =
        exists("SELECT 1 FROM `${d.table}` WHERE `${key(d.table)}`=? AND `${scope(d.table)}`=?", d.key, l.wedding)

    private fun SupportSQLiteDatabase.applyRow(l: Link, d: Delta) {
        val t = d.table
        val values = d.data
        if (t == "audit") {
            if (values == null) return // audit entries are immutable, and use local row IDs
            if (exists("SELECT 1 FROM wl_audit WHERE p=? AND remote=?", l.project, d.key)) return
            val fields = values.keys - "id"
            runSql(
                "INSERT INTO audit(${fields.joinToString { "`$it`" }}) VALUES(${fields.joinToString { "?" }})",
                *fields.map { values[it] }.toTypedArray(),
            )
            runSql("INSERT INTO wl_audit VALUES(?,?,last_insert_rowid())", l.project, d.key)
            return
        }
        val condition = "`" + key(t) + "`=? AND `" + scope(t) + "`=?"
        if (values == null) {
            runSql("DELETE FROM `$t` WHERE $condition", d.key, l.wedding)
            return
        }
        // What was read on a paper stays on the phone that read it.
        val fields = columns.getValue(t).keys - if (t == "documents" && known(l, d)) setOf("text") else emptySet()
        if (exists("SELECT 1 FROM `$t` WHERE $condition", d.key, l.wedding)) {
            if (t == "operations") throw Diverged()
            runSql(
                "UPDATE `$t` SET ${fields.joinToString { "`$it`=?" }} WHERE $condition",
                *fields.map { values[it] }.toTypedArray(),
                d.key,
                l.wedding,
            )
        } else {
            runSql(
                "INSERT INTO `$t`(${fields.joinToString { "`$it`" }}) VALUES(${fields.joinToString { "?" }})",
                *fields.map { values[it] }.toTypedArray(),
            )
        }
    }
}
