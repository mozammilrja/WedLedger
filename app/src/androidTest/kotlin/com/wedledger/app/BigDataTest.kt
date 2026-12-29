package com.wedledger.app

import android.net.Uri
import android.os.Debug
import android.util.Log
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.core.backup.Step
import com.wedledger.core.data.*
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.Scr
import java.io.File
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/**
 * A wedding far larger than any real one: 10,000 bills, 10,000 payments, 10,000 stock movements, 5,000 guests, 1,000
 * items, 1,000 vendors. Prints "MEASURED" lines; the figures belong to this emulator and to no phone.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class BigDataTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val r by lazy { Robot(rule) }

    private fun said(what: String, ms: Double) {
        Log.i("Robot", "MEASURED\t$what\t${"%.1f".format(java.util.Locale.ROOT, ms)}")
        File(File(r.app.filesDir, "check").apply { mkdirs() }, "measured.txt")
            .appendText("$what\t${"%.1f".format(java.util.Locale.ROOT, ms)}\n")
    }

    private inline fun <T> time(f: () -> T): Pair<T, Double> {
        val a = System.nanoTime()
        val x = f()
        return x to (System.nanoTime() - a) / 1e6
    }

    /** The middle and the slowest of several tries. */
    private fun tries(what: String, n: Int = 7, f: () -> Unit) {
        val l = List(n) { time(f).second }.sorted()
        said("$what, middle", l[n / 2])
        said("$what, slowest", l.last())
    }

    @Test
    fun a_fill() {
        r.clean()
        File(r.app.filesDir, "check/measured.txt").delete()
        val n = 10_000
        val w = "big"
        val day = LocalDate.now()
        r.behind {
            setup()
                .create(
                    Wedding(
                        w,
                        "Large & Larger",
                        mode = Mode.BOTH,
                        budget = 500_000_000.rupees,
                        startDate = day.plusDays(60),
                    )
                )
            hub().choose(w)
        }
        val dao = r.door.database().records()
        fun cat(i: Int) =
            Catalogue.categoryId(w, listOf("venue", "decor", "caterer", "attire", "music", "groceries")[i % 6])
        val (_, ms) =
            time {
                r.behind {
                    database().withTransaction {
                        dao.addAllVendor(
                            List(1_000) {
                                Vendor(
                                    "v$it",
                                    w,
                                    Side.SHARED,
                                    if (it < 100) VendorKind.SUPPLIER else VendorKind.VENDOR,
                                    "Vendor $it",
                                    "Trade ${it % 20}",
                                    phone = "+91 98${100_000 + it}",
                                    city = "Lucknow",
                                )
                            }
                        )
                        dao.addAllGroceryItem(
                            List(1_000 - dao.listGroceryItem(w).size.coerceAtMost(900)) {
                                GroceryItem(
                                    "g$it",
                                    w,
                                    "Item $it",
                                    "वस्तु $it",
                                    "",
                                    dao.listGroceryItem(w).first().groupKey,
                                    Dimension.WEIGHT,
                                )
                            }
                        )
                        dao.addAllExpense(
                            List(n) {
                                Expense(
                                    "e$it",
                                    w,
                                    Side.SHARED,
                                    "Bill $it",
                                    (100 + it % 900).rupees,
                                    day.minusDays((it % 300).toLong()),
                                    cat(it),
                                    vendorId = "v${it % 1_000}",
                                    invoiceNo = "N-$it",
                                    billed = true,
                                    createdAt = it.toLong(),
                                )
                            }
                        )
                        dao.addAllPayment(
                            List(n) {
                                Payment(
                                    "p$it",
                                    w,
                                    Side.SHARED,
                                    (50 + it % 450).rupees,
                                    day.minusDays((it % 300).toLong()),
                                    Method.UPI,
                                    "Vendor ${it % 1_000}",
                                    accountId = "$w:cash",
                                    vendorId = "v${it % 1_000}",
                                    reference = "UTR$it",
                                    createdAt = it.toLong(),
                                )
                            }
                        )
                        dao.addAllAllocation(List(n) { Allocation("a$it", w, "p$it", "e$it", (50 + it % 450).rupees) })
                        val items = dao.listGroceryItem(w)
                        dao.addAllStockMove(
                            List(n) { i ->
                                StockMove(
                                    "m$i",
                                    w,
                                    items[i % items.size].id,
                                    "$w:home",
                                    if (i % 10 < 8) MoveKind.OPENING else MoveKind.CONSUMED,
                                    Qty(if (i % 10 < 8) 5_000 else -1_000),
                                    Money(if (i % 10 < 8) 500 else -100),
                                    day.minusDays((i % 100).toLong()),
                                    at = i.toLong(),
                                )
                            }
                        )
                        dao.add(Ceremony("c1", w, Side.SHARED, "Reception", date = day.plusDays(60)))
                        dao.addAllHousehold(
                            List(1_250) {
                                Household(
                                    "h$it",
                                    w,
                                    Side.SHARED,
                                    it + 1,
                                    "Family $it",
                                    phone = "+91 97${100_000 + it}",
                                    city = "Kanpur",
                                    seats = 4,
                                )
                            }
                        )
                        dao.addAllGuest(List(5_000) { Guest("u$it", w, "h${it / 4}", "Guest $it") })
                        dao.addAllInvite(
                            List(1_250) {
                                Invite("i$it", w, "h$it", "c1", 4, if (it % 3 == 0) Rsvp.YES else Rsvp.PENDING)
                            }
                        )
                    }
                }
            }
        said("writing all records in one transaction", ms)
        val b = r.books
        assertEquals(n, b.expenses.size)
        assertTrue(b.isSound)
    }

    @Test
    fun b_database() {
        r.behind { hub().choose("big") }
        val dao = r.door.database().records()
        tries("one bill by its id") { r.behind { dao.getExpense("big", "e5000") } }
        tries("10,000 bills read") { r.behind { dao.listExpense("big") } }
        tries("all money records read") { r.behind { dao.money(dao.getWedding("big")!!) } }
        val rec = r.behind { dao.money(dao.getWedding("big")!!) }
        tries("dashboard totals of 10,000 bills and payments") {
            val b = Books(rec, LocalDate.now())
            b.total
            b.byAccount
            b.dues.size
            b.usedBp
        }
        tries("every cross-check of the books") { Books(rec, LocalDate.now()).isSound }
        tries("whole wedding read and added up (S02)") { r.behind { hub().measure("big") } }
        tries("saving one bill", 5) {
            r.behind {
                val id = newId()
                ledger()
                    .addExpense(
                        "big",
                        id,
                        NewExpense(
                            Expense(
                                id,
                                "big",
                                Side.SHARED,
                                "Late bill $id",
                                10.rupees,
                                LocalDate.now(),
                                Catalogue.categoryId("big", "decor"),
                            )
                        ),
                    )
            }
        }
        val b = r.books
        tries("search over everything") { Search.find("vendor 77", b, null, null, null, null, null) }
    }

    @Test
    fun c_screens() {
        r.behind { hub().choose("big") }
        r.go(Scr.S021)
        r.until("the totals") { r.sees("Large") }
        for ((s, n) in
            listOf(
                Scr.S021 to "home",
                Scr.S091 to "expense ledger",
                Scr.S061 to "budget",
                Scr.S116 to "vendors",
                Scr.S142 to "guest directory",
                Scr.G21 to "stock",
                Scr.S400 to "settlement",
                Scr.S085 to "search in expenses",
            )) {
            r.go(Scr.S024)
            tries("opening $n", 5) { r.go(s) }
        }
        r.go(Scr.S091)
        val list = rule.onAllNodes(hasScrollToIndexAction())[0]
        val (_, ms) =
            time {
                repeat(40) {
                    list.performTouchInput { swipeUp(durationMillis = 120) }
                    rule.waitForIdle()
                }
            }
        said("40 swipes through the ledger, each", ms / 40)
        Runtime.getRuntime().gc()
        val m = Debug.MemoryInfo()
        Debug.getMemoryInfo(m)
        said("memory in use, MB", m.totalPss / 1024.0)
        said(
            "Java heap in use, MB",
            (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1048576.0,
        )
    }

    @Test
    fun d_filesAndBackup() {
        r.behind { hub().choose("big") }
        val f = File(r.app.filesDir, "check/big.wlbackup")
        val desk = r.door.backups()
        val (_, ms) =
            time {
                desk.seen()
                desk.save(Uri.fromFile(f), "lamp-river-seven-42".toCharArray(), true)
                r.wait("the backup", 180_000) { desk.now.value.let { it !is Step.Working && it !is Step.Idle } }
            }
        assertTrue("${desk.now.value}", desk.now.value is Step.Saved)
        said("backup of all of it, with reading it back", ms)
        said("backup file, MB", f.length() / 1048576.0)
        val (_, back) =
            time {
                desk.seen()
                desk.read(Uri.fromFile(f), "lamp-river-seven-42".toCharArray())
                r.wait("the restore", 180_000) { desk.now.value.let { it !is Step.Working && it !is Step.Idle } }
            }
        assertTrue("${desk.now.value}", desk.now.value is Step.Ready)
        said("restore up to the question, with every check", back)
        desk.seen()
        f.delete()
        for (k in listOf("PDF", "XLSX", "CSV")) {
            val had = r.papers.documents.size
            r.go(Scr.S284, "k:BOOK").tap(k)
            val (_, t) =
                time {
                    r.tap(R.string.create)
                    r.wait("the $k", 120_000) { r.papers.documents.size > had }
                }
            said("$k of 10,000 bills", t)
        }
    }

    @Test
    fun e_leave() {
        r.clean()
    }
}
