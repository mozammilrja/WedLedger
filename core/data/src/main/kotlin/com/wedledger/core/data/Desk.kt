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
import com.wedledger.core.database.WatchedDao
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.finance.Books
import com.wedledger.core.inventory.Kitchen
import com.wedledger.core.model.*
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** The setting that holds the last day of the period that was signed off. */
const val LOCKED_UNTIL = "locked.until"

fun newId(): String = UUID.randomUUID().toString()

/** One user action being written. Everything in it happens together or not at all. */
class Entry
internal constructor(
    dao: RecordsDao,
    val wedding: Wedding,
    /** The books before this action, read in the same transaction. */
    val books: Books,
    val now: Long,
    private val time: TimeSource,
) {
    val w
        get() = wedding.id

    val today
        get() = time.today()

    private val watched = WatchedDao(dao)
    val dao: RecordsDao = watched

    private var money = books.records
    private var moneyAt = 0
    private var kitchenNow: Kitchen? = null
    private var kitchenAt = 0

    suspend fun kitchen(): Kitchen = kitchenNow ?: freshKitchen()

    /** The books as they are after what was written so far. What nobody wrote to is as it was read before. */
    suspend fun fresh(): Books {
        money = dao.money(dao.getWedding(w) ?: wedding, money, watched.since(moneyAt))
        moneyAt = watched.point
        if (Desk.thorough) check(money == dao.money(money.wedding)) { "written past the desk" }
        return Books(money, today)
    }

    suspend fun freshKitchen(): Kitchen {
        val r = dao.kitchen(w, kitchenNow?.records, watched.since(kitchenAt))
        kitchenAt = watched.point
        if (Desk.thorough) check(r == dao.kitchen(w)) { "written past the desk" }
        return Kitchen(r, wedding.mode, today).also { kitchenNow = it }
    }

    fun check(vararg issues: Issue?) {
        issues.filterNotNull().let { if (it.isNotEmpty()) throw RefusedException(it) }
    }

    suspend fun log(
        record: String,
        id: String,
        action: String,
        title: String,
        before: Map<String, String> = emptyMap(),
        after: Map<String, String> = emptyMap(),
        reason: String = "",
    ) {
        val changed = (before.keys + after.keys).filter { before[it] != after[it] }
        dao.add(
            AuditEntry(
                weddingId = w,
                at = now,
                record = record,
                recordId = id,
                action = action,
                title = title,
                before = changed.lines(before),
                after = changed.lines(after),
                reason = reason,
            )
        )
    }

    private fun List<String>.lines(m: Map<String, String>) = mapNotNull { k ->
        m[k]?.let { "$k=${it.replace('\n', ' ')}" }
    }
        .joinToString("\n")
}

/**
 * The only way anything about money or stock is written. An action has an operation id that its form made when it
 * opened: sending the same form twice, or tapping twice, writes once. The rules are checked against the books as they
 * stand inside the transaction, and afterwards the books have to agree with themselves, or the whole action is undone.
 */
@Singleton
class Desk @Inject constructor(private val db: WedLedgerDatabase, private val time: TimeSource) {
    private val dao = db.records()

    companion object {
        /** Tests read everything a second time and compare: the proof that no table is forgotten in [Entry.fresh]. */
        internal var thorough = false
    }

    suspend fun isNew(w: String, d: Document) = db.records().getDocument(w, d.id) == null

    suspend fun write(
        weddingId: String,
        op: String,
        what: String,
        evenIfClosed: Boolean = false,
        action: suspend Entry.() -> String,
    ): Outcome<String> =
        try {
            Outcome.Done(
                db.withTransaction {
                    dao.getOperation(op)?.let {
                        if (it.weddingId != weddingId || it.what != what) refuse(Problem.ALREADY_RECORDED)
                        return@withTransaction it.recordId
                    }
                    val wedding = dao.getWedding(weddingId) ?: refuse(Problem.NOT_FOUND)
                    if (wedding.status != WeddingStatus.ACTIVE && !evenIfClosed) refuse(Problem.WEDDING_LOCKED)
                    val entry = Entry(dao, wedding, Books(dao.money(wedding), time.today()), time.nowMillis(), time)
                    val id = entry.action()
                    dao.add(Operation(op, weddingId, what, id, entry.now))
                    val after = entry.fresh()
                    if (!after.isSound && entry.books.isSound)
                        refuse(Problem.FAILED, detail = after.proofs.firstOrNull { p -> !p.holds }?.name.orEmpty())
                    // A period that was signed off can't change any more, whatever the action was meant to do. This is
                    // the only place that has to know about it.
                    dao.listSetting(weddingId)
                        .find { it.name == LOCKED_UNTIL }
                        ?.value
                        ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                        ?.let { d ->
                            if (entry.books.upTo(d) != after.upTo(d))
                                refuse(Problem.PERIOD_LOCKED, detail = Format.date(d))
                        }
                    id
                }
            )
        } catch (e: RefusedException) {
            Outcome.Refused(e.issues)
        } catch (e: SQLException) {
            Outcome.Refused(e.asIssue())
        }

    private fun SQLException.asIssue() =
        listOf(
            message.orEmpty().let {
                Issue(
                    if ("UNIQUE" in it || "PRIMARY" in it) Problem.DUPLICATE
                    else if ("FOREIGN KEY" in it) Problem.OTHER_WEDDING else Problem.FAILED,
                    detail = if ("FOREIGN KEY" in it || "UNIQUE" in it) "" else it.take(120),
                )
            }
        )
}
