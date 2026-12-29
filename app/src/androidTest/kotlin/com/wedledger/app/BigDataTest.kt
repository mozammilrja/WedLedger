package com.wedledger.app

import android.net.Uri
import android.os.Debug
import android.util.Log
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.core.backup.Step
import com.wedledger.core.common.Outcome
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
 * Two made-up weddings: one of ordinary size, and one far larger than any real one with 10,000 bills, 10,000 payments,
 * 10,000 stock movements, 5,000 guests, 1,000 items and 1,000 vendors. Prints "MEASURED" lines; the figures belong to
 * this emulator and to no phone.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class BigDataTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val r by lazy { Robot(rule) }

    private class Size(val id: String, val bills: Int, val families: Int, val items: Int, val vendors: Int) {
        val said = "%,d bills".format(java.util.Locale.ROOT, bills)
    }

    private val usual = Size("usual", 600, 125, 80, 60)
    private val big = Size("big", 10_000, 1_250, 1_000, 1_000)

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

    /** Every bill has a payment that covers a part of it, every item is bought eight times and used twice. */
    private fun fill(x: Size) {
        val w = x.id
        val n = x.bills
        val day = LocalDate.now()
        r.behind {
            setup()
                .create(
                    Wedding(
                        w,
                        "Large & Larger",
                        mode = Mode.BOTH,
                        budget = (50_000 * n).rupees,
                        startDate = day.plusDays(60),
                    )
                )
            hub().choose(w)
        }
        val dao = r.door.database().records()
        fun cat(i: Int) =
            Catalogue.categoryId(w, listOf("venue", "decor", "caterer", "attire", "music", "groceries")[i % 6])
        val vendors =
            List(x.vendors) {
                Vendor(
                    "$w-v$it",
                    w,
                    Side.SHARED,
                    if (it % 10 == 0) VendorKind.SUPPLIER else VendorKind.VENDOR,
                    "Vendor $it",
                    "Trade ${it % 20}",
                    phone = "+91 98${100_000 + it}",
                    city = "Lucknow",
                )
            }
        val bills =
            List(n) {
                Expense(
                    "$w-e$it",
                    w,
                    Side.SHARED,
                    "Bill $it",
                    (100 + it % 900).rupees,
                    day.minusDays((it % 300).toLong()),
                    cat(it),
                    vendorId = "$w-v${it % x.vendors}",
                    invoiceNo = "N-$it",
                    billed = true,
                    createdAt = it.toLong(),
                )
            }
        val payments =
            List(n) {
                Payment(
                    "$w-p$it",
                    w,
                    Side.SHARED,
                    (50 + it % 450).rupees,
                    day.minusDays((it % 300).toLong()),
                    Method.UPI,
                    "Vendor ${it % x.vendors}",
                    accountId = "$w:cash",
                    vendorId = "$w-v${it % x.vendors}",
                    reference = "UTR$it",
                    createdAt = it.toLong(),
                )
            }
        val (_, ms) =
            time {
                r.behind {
                    database().withTransaction {
                        val had = dao.listGroceryItem(w)
                        dao.addAllVendor(vendors)
                        dao.addAllGroceryItem(
                            List((x.items - had.size).coerceAtLeast(0)) {
                                GroceryItem(
                                    "$w-g$it",
                                    w,
                                    "Item $it",
                                    "वस्तु $it",
                                    "",
                                    had.first().groupKey,
                                    Dimension.WEIGHT,
                                )
                            }
                        )
                        dao.addAllExpense(bills)
                        dao.addAllPayment(payments)
                        dao.addAllAllocation(
                            List(n) { Allocation("$w-a$it", w, "$w-p$it", "$w-e$it", (50 + it % 450).rupees) }
                        )
                        val items = dao.listGroceryItem(w).take(x.items)
                        dao.addAllStockMove(
                            List(items.size * 10) { i ->
                                val bought = i / items.size < 8
                                StockMove(
                                    "$w-m$i",
                                    w,
                                    items[i % items.size].id,
                                    "$w:home",
                                    if (bought) MoveKind.OPENING else MoveKind.CONSUMED,
                                    Qty(if (bought) 5_000 else -1_000),
                                    Money(if (bought) 500 else -100),
                                    day.minusDays(if (bought) 100 else (i % 50).toLong()),
                                    at = i.toLong(),
                                )
                            }
                        )
                        dao.add(Ceremony("$w-c1", w, Side.SHARED, "Reception", date = day.plusDays(60)))
                        dao.addAllHousehold(
                            List(x.families) {
                                Household(
                                    "$w-h$it",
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
                        dao.addAllGuest(List(x.families * 4) { Guest("$w-u$it", w, "$w-h${it / 4}", "Guest $it") })
                        dao.addAllInvite(
                            List(x.families) {
                                Invite(
                                    "$w-i$it",
                                    w,
                                    "$w-h$it",
                                    "$w-c1",
                                    4,
                                    if (it % 3 == 0) Rsvp.YES else Rsvp.PENDING,
                                )
                            }
                        )
                    }
                }
            }
        said("${x.said}: writing all records in one transaction", ms)
        assertEquals(n, r.books.expenses.size)
        assertTrue(r.books.isSound)
        assertTrue(r.kitchen.isSound)
    }

    @Test
    fun a_fill() {
        r.clean()
        File(r.app.filesDir, "check/measured.txt").delete()
        fill(usual)
        fill(big)
    }

    @Test
    fun b_database() {
        val dao = r.door.database().records()
        for (x in listOf(usual, big)) {
            val w = x.id
            val n = x.said
            r.behind { hub().choose(w) }
            r.until("the other wedding") { r.books.wedding.id == w }
            tries("$n: one bill by its id") { r.behind { dao.getExpense(w, "$w-e500") } }
            tries("$n: all bills read") { r.behind { dao.listExpense(w) } }
            tries("$n: all money records read") { r.behind { dao.money(dao.getWedding(w)!!) } }
            val rec = r.behind { dao.money(dao.getWedding(w)!!) }
            tries("$n: totals of the first page") {
                val b = Books(rec, LocalDate.now())
                b.total
                b.byAccount
                b.dues.size
                b.usedBp
            }
            tries("$n: every cross-check of the books") { assertTrue(Books(rec, LocalDate.now()).isSound) }
            tries("$n: whole wedding read and added up (S02)") { r.behind { hub().measure(w) } }
            tries("$n: saving one bill", 5) {
                r.behind {
                    val id = newId()
                    val e =
                        Expense(
                            id,
                            w,
                            Side.SHARED,
                            "Late bill $id",
                            10.rupees,
                            LocalDate.now(),
                            Catalogue.categoryId(w, "decor"),
                        )
                    assertTrue(ledger().addExpense(w, id, NewExpense(e)) is Outcome.Done)
                }
            }
            val b = r.books
            val k = r.kitchen
            tries("$n: search, texts prepared") { Search.over(b, null, k, null, null, null) }
            val all = Search.over(b, null, k, null, null, null)
            tries("$n: search, one letter typed") { all.find("vendor 7") }
        }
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
        assertTrue("${desk.now.value}", (desk.now.value as? Step.Saved)?.addsUp == true)
        said("backup of all of it, with reading it back", ms)
        said("backup file, MB", f.length() / 1048576.0)
        val (_, back) =
            time {
                desk.seen()
                desk.read(Uri.fromFile(f), "lamp-river-seven-42".toCharArray())
                r.wait("the restore", 180_000) { desk.now.value.let { it !is Step.Working && it !is Step.Idle } }
            }
        assertTrue("${desk.now.value}", (desk.now.value as? Step.Ready)?.staged?.addsUp == true)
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
