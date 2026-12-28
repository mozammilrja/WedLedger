package com.wedledger.core.data

import android.database.SQLException
import androidx.room.withTransaction
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Outcome
import com.wedledger.core.common.Problem
import com.wedledger.core.common.RefusedException
import com.wedledger.core.common.TimeSource
import com.wedledger.core.common.refuse
import com.wedledger.core.database.RecordsDao
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.finance.Books
import com.wedledger.core.inventory.Kitchen
import com.wedledger.core.model.*
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

fun newId(): String = UUID.randomUUID().toString()

/** One user action being written. Everything in it happens together or not at all. */
class Entry internal constructor(val dao: RecordsDao, val wedding: Wedding, /** The books before this action, read in the same transaction. */ val books: Books, val now: Long, private val time: TimeSource) {
    val w get() = wedding.id
    val today get() = time.today()
    private var kitchenNow: Kitchen? = null
    suspend fun kitchen(): Kitchen = kitchenNow ?: Kitchen(dao.kitchen(w), wedding.mode, today).also { kitchenNow = it }

    /** The books as they are after what was written so far. */
    suspend fun fresh() = Books(dao.money(dao.getWedding(w) ?: wedding), today)
    suspend fun freshKitchen() = Kitchen(dao.kitchen(w), wedding.mode, today).also { kitchenNow = it }

    fun check(vararg issues: Issue?) { issues.filterNotNull().let { if (it.isNotEmpty()) throw RefusedException(it) } }
    suspend fun log(record: String, id: String, action: String, title: String, before: Map<String, String> = emptyMap(), after: Map<String, String> = emptyMap(), reason: String = "") {
        val changed = (before.keys + after.keys).filter { before[it] != after[it] }
        dao.add(AuditEntry(weddingId = w, at = now, record = record, recordId = id, action = action, title = title, before = changed.lines(before), after = changed.lines(after), reason = reason))
    }
    private fun List<String>.lines(m: Map<String, String>) = mapNotNull { k -> m[k]?.let { "$k=${it.replace('\n', ' ')}" } }.joinToString("\n")
}

/**
 * The only way anything about money or stock is written. An action has an operation id that its form made when it opened: sending the same form twice, or tapping
 * twice, writes once. The rules are checked against the books as they stand inside the transaction, and afterwards the books have to agree with themselves, or
 * the whole action is undone.
 */
@Singleton
class Desk @Inject constructor(private val db: WedLedgerDatabase, private val time: TimeSource) {
    private val dao = db.records()

    suspend fun write(weddingId: String, op: String, what: String, evenIfClosed: Boolean = false, action: suspend Entry.() -> String): Outcome<String> = try {
        Outcome.Done(
            db.withTransaction {
                dao.getOperation(op)?.let { if (it.weddingId != weddingId || it.what != what) refuse(Problem.ALREADY_RECORDED); return@withTransaction it.recordId }
                val wedding = dao.getWedding(weddingId) ?: refuse(Problem.NOT_FOUND)
                if (wedding.status != WeddingStatus.ACTIVE && !evenIfClosed) refuse(Problem.WEDDING_LOCKED)
                val entry = Entry(dao, wedding, Books(dao.money(wedding), time.today()), time.nowMillis(), time)
                val id = entry.action()
                dao.add(Operation(op, weddingId, what, id, entry.now))
                if (entry.books.isSound) entry.fresh().let { if (!it.isSound) refuse(Problem.FAILED, detail = it.proofs.firstOrNull { p -> !p.holds }?.name.orEmpty()) }
                id
            },
        )
    } catch (e: RefusedException) { Outcome.Refused(e.issues) } catch (e: SQLException) { Outcome.Refused(e.asIssue()) }

    private fun SQLException.asIssue() = listOf(message.orEmpty().let { Issue(if ("UNIQUE" in it || "PRIMARY" in it) Problem.DUPLICATE else if ("FOREIGN KEY" in it) Problem.OTHER_WEDDING else Problem.FAILED, detail = if ("FOREIGN KEY" in it || "UNIQUE" in it) "" else it.take(120)) })
}
