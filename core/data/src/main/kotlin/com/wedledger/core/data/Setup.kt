package com.wedledger.core.data

import androidx.room.withTransaction
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Outcome
import com.wedledger.core.common.Problem
import com.wedledger.core.common.TimeSource
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.finance.Rules
import com.wedledger.core.model.*
import javax.inject.Inject
import javax.inject.Singleton

/** Makes and removes whole weddings. */
@Singleton
class Setup @Inject constructor(private val db: WedLedgerDatabase, private val time: TimeSource) {
    private val dao = db.records()

    /**
     * A new wedding with its categories, a cash box, a store room and the grocery catalogue, and not a single amount.
     * Nothing about the other family is asked for.
     */
    suspend fun create(
        wedding: Wedding,
        ceremonies: List<Ceremony> = emptyList(),
        cashName: String = "Cash",
        storeName: String = "Home store",
        cashNameHi: Boolean = false,
    ): Outcome<String> {
        val issues =
            listOfNotNull(
                Rules.text(wedding.title, "title"),
                wedding.budget?.let { Rules.amount(it, "budget") },
                wedding.reserve?.takeIf { it.isNegative }?.let { Issue(Problem.NOT_POSITIVE, "reserve") },
                if (wedding.startDate != null && wedding.endDate != null && wedding.endDate!! < wedding.startDate)
                    Issue(Problem.DATE_ORDER, "endDate")
                else null,
            )
        if (issues.isNotEmpty()) return Outcome.Refused(issues)
        return db.withTransaction {
            if (dao.getWedding(wedding.id) != null) return@withTransaction Outcome.Done(wedding.id)
            val now = time.nowMillis()
            val w = wedding.id
            val side = wedding.mode.defaultSide
            dao.add(
                wedding.copy(
                    title = wedding.title.trim(),
                    status = WeddingStatus.ACTIVE,
                    createdAt = now,
                    updatedAt = now,
                )
            )
            dao.addAllCategory(Catalogue.categories(w))
            dao.add(Account("$w:cash", w, side, cashName, AccountKind.CASH, isDefault = true, createdAt = now))
            dao.add(Store("$w:home", w, storeName, "घर का भंडार"))
            dao.addAllGroceryGroup(Catalogue.groups(w))
            dao.addAllGroceryItem(Catalogue.items(w))
            ceremonies.forEachIndexed { i, c ->
                dao.add(c.copy(weddingId = w, position = i, createdAt = now, updatedAt = now))
            }
            if (wedding.budget != null)
                dao.add(
                    BudgetChange(
                        newId(),
                        w,
                        BudgetChangeKind.TOTAL,
                        after = wedding.budget,
                        amount = wedding.budget!!,
                        at = now,
                    )
                )
            dao.add(
                AuditEntry(
                    weddingId = w,
                    at = now,
                    record = "wedding",
                    recordId = w,
                    action = "added",
                    title = wedding.title,
                )
            )
            Outcome.Done(w)
        }
    }

    /** A set of ceremonies to use again in another wedding. The same name replaces the older one. */
    suspend fun keepTemplate(f: TemplateFile): Outcome<String> {
        val name = f.name.trim()
        if (name.isEmpty()) return Outcome.Refused(Problem.REQUIRED, "name")
        if (f.rites.isEmpty()) return Outcome.Refused(Problem.REQUIRED)
        return db.withTransaction {
            dao.listSavedTemplate().filter { it.name.equals(name, true) }.forEach { dao.deleteSavedTemplate(it.id) }
            val t = SavedTemplate(newId(), name, "", f.copy(name = name).text(), time.nowMillis())
            dao.add(t)
            Outcome.Done(t.id)
        }
    }

    suspend fun dropTemplate(id: String): Outcome<String> =
        if (dao.deleteSavedTemplate(id) > 0) Outcome.Done(id) else Outcome.Refused(Problem.NOT_FOUND)

    /**
     * Removes a wedding and everything in it for good. Only the settings screen calls this, after the user typed the
     * wedding's name. Returns the files that belonged to it.
     */
    suspend fun erase(weddingId: String): List<String> = db.withTransaction {
        val files = dao.listDocument(weddingId).map { it.fileName }
        dao.forgetOperations(weddingId)
        dao.deleteWedding(weddingId)
        files
    }
}
