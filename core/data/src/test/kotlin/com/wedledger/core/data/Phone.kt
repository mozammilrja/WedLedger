package com.wedledger.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.wedledger.core.common.Outcome
import com.wedledger.core.common.Problem
import com.wedledger.core.common.TimeSource
import com.wedledger.core.common.issues
import com.wedledger.core.common.valueOrNull
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.finance.Books
import com.wedledger.core.inventory.Kitchen
import com.wedledger.core.model.*
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.fail

class TestClock(var day: LocalDate = LocalDate.of(2026, 12, 28)) : TimeSource {
    private var n = 0L

    override fun nowMillis() = day.toEpochDay() * 86_400_000 + ++n

    override fun today() = day

    override fun zone(): java.time.ZoneId = ZoneOffset.UTC
}

/**
 * The real repositories on a real (here unencrypted, in-memory) SQLite database. Encryption itself is tested on the
 * emulator.
 */
class Phone(val clock: TestClock = TestClock()) {
    init {
        Desk.thorough = true
    }

    val db =
        Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext<Context>(),
                WedLedgerDatabase::class.java,
            )
            .addCallback(Vault.ForeignKeys)
            .allowMainThreadQueries()
            .build()
    val dao = db.records()
    val desk = Desk(db, clock)
    val ledger = Ledger(desk)
    val pantry = Pantry(desk)
    val registry = Registry(desk)
    val setup = Setup(db, clock)

    suspend fun wedding(mode: Mode = Mode.BOTH, budget: Money? = null, id: String = "w") = id.also {
        setup
            .create(Wedding(id, "Aarav & Meera", mode = mode, budget = budget, startDate = clock.day.plusDays(42)))
            .ok()
    }

    suspend fun books(w: String = "w") = Books(dao.money(dao.getWedding(w)!!), clock.day)

    suspend fun kitchen(w: String = "w") = Kitchen(dao.kitchen(w), dao.getWedding(w)!!.mode, clock.day)

    suspend fun papers(w: String = "w") = dao.papersOf(dao.getWedding(w)!!)

    fun cat(key: String, w: String = "w") = Catalogue.categoryId(w, key)

    suspend fun bank(opening: Money = 1_000_000.rupees, w: String = "w", id: String = "bank", side: Side? = null) =
        id.also {
            ledger
                .saveAccount(
                    w,
                    newId(),
                    Account(
                        id,
                        w,
                        side ?: dao.getWedding(w)!!.mode.defaultSide,
                        "Bank",
                        AccountKind.BANK,
                        opening = opening,
                    ),
                )
                .ok()
        }

    suspend fun vendor(name: String, kind: VendorKind = VendorKind.VENDOR, w: String = "w", id: String = name) =
        id.also {
            ledger.saveVendor(w, newId(), Vendor(id, w, dao.getWedding(w)!!.mode.defaultSide, kind, name)).ok()
        }

    suspend fun expense(
        amount: Money,
        category: String = "other",
        vendor: String? = null,
        w: String = "w",
        id: String = newId(),
        side: Side? = null,
        op: String = newId(),
        invoice: String = "",
        contract: String? = null,
    ) =
        ledger.addExpense(
            w,
            op,
            NewExpense(
                Expense(
                    id,
                    w,
                    side ?: dao.getWedding(w)!!.mode.defaultSide,
                    "Bill $id",
                    amount,
                    clock.day,
                    cat(category, w),
                    vendorId = vendor,
                    contractId = contract,
                    invoiceNo = invoice,
                )
            ),
        )

    fun payment(
        amount: Money,
        vendor: String? = null,
        account: String? = "bank",
        w: String = "w",
        id: String = newId(),
        ref: String = "",
        side: Side = Side.SHARED,
        worker: String? = null,
    ) =
        Payment(
            id,
            w,
            side,
            amount,
            clock.day,
            Method.UPI,
            vendor ?: worker ?: "someone",
            accountId = account,
            vendorId = vendor,
            workerId = worker,
            reference = ref,
        )
}

fun <T> Outcome<T>.ok(): T =
    valueOrNull()
        ?: run {
            fail("refused: ${issues()}")
            throw AssertionError()
        }

fun Outcome<*>.refused(p: Problem, detail: String? = null) {
    assertEquals(p, issues().firstOrNull()?.problem)
    if (detail != null) assertEquals(detail, issues().first().detail)
}
