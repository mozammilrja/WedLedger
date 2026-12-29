package com.wedledger.app.cloud

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.core.common.Outcome
import com.wedledger.core.common.TimeSource
import com.wedledger.core.data.*
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.finance.Books
import com.wedledger.core.model.*
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Two phones of one account and a cloud that is only a list of batches. No Firebase takes part: this is about what each
 * phone keeps, sends and takes over.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class JournalTest {
    private object Clock : TimeSource {
        private var n = 0L

        override fun nowMillis() = 1_829_000_000_000 + ++n

        override fun today(): LocalDate = LocalDate.of(2027, 12, 1)

        override fun zone(): ZoneId = ZoneId.of("Asia/Kolkata")
    }

    private inner class Phone(name: String) {
        val db =
            Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), WedLedgerDatabase::class.java)
                .addCallback(Vault.ForeignKeys)
                .allowMainThreadQueries()
                .build()
                .also { open += it }
        val journal = Journal(db, name)
        val ledger = Ledger(Desk(db, Clock))
        val setup = Setup(db, Clock)

        suspend fun link() = journal.links(ME).single()

        suspend fun books() = Books(db.records().money(db.records().getWedding(W)!!), Clock.today())

        suspend fun send() {
            while (true) {
                val b = journal.next(link()) ?: return
                if (link().revision != cloud.size.toLong()) throw Diverged()
                cloud += b
                journal.acknowledge(link(), b)
            }
        }

        suspend fun fetch() {
            while (link().revision < cloud.size) journal.receive(link(), cloud[link().revision.toInt()])
        }

        /** As the desk does it: everything since the last agreement, each record as it was last. */
        suspend fun compare(): Comparison {
            val rows = journal.arrived(link()) + cloud.drop(link().revision.toInt()).flatMap { it.rows }
            val there = rows.associateBy { RowKey(it.table, it.key) }
            return Comparison(link(), cloud.size.toLong(), there, journal.waiting(link()))
        }

        suspend fun bill(id: String, rupees: Int, invoice: String = "") =
            ledger
                .addExpense(
                    W,
                    "op-$id",
                    NewExpense(
                        Expense(
                            id,
                            W,
                            Side.SHARED,
                            "Bill $id",
                            rupees.rupees,
                            Clock.today(),
                            Catalogue.categoryId(W, "decor"),
                            invoiceNo = invoice,
                        )
                    ),
                )
                .ok()

        suspend fun pay(id: String, bill: String, rupees: Int) =
            ledger
                .pay(
                    W,
                    "op-$id",
                    NewPayment(
                        Payment(
                            id,
                            W,
                            Side.SHARED,
                            rupees.rupees,
                            Clock.today(),
                            Method.UPI,
                            "Decorator",
                            accountId = "$W:cash",
                        ),
                        listOf(bill to rupees.rupees),
                    ),
                )
                .ok()

        suspend fun rename(id: String, title: String) =
            ledger.changeExpense(W, newId(), books().expense(id)!!.copy(title = title)).ok()
    }

    private fun Outcome<String>.ok() = assertTrue("$this", this is Outcome.Done)

    private val open = ArrayList<WedLedgerDatabase>()
    private val cloud = ArrayList<Batch>()

    @After fun close() = open.forEach { it.close() }

    private suspend fun first(): Phone =
        Phone("one").apply {
            setup.create(Wedding(W, "Aarav & Meera", mode = Mode.BOTH, budget = 1_500_000.rupees)).ok()
            bill("a", 10_000)
            journal.attach(ME, P, W, restoring = false)
            send()
        }

    private suspend fun second(): Phone =
        Phone("two").apply {
            journal.attach(ME, P, W, restoring = true)
            fetch()
        }

    @Test
    fun `a second phone gets the same books, and later changes follow`() = runBlocking {
        val one = first()
        val two = second()
        assertEquals(one.books().total, two.books().total)
        assertEquals("synced", two.link().state)
        one.bill("b", 5_000)
        one.pay("p", "a", 4_000)
        one.send()
        two.fetch()
        assertEquals(15_000.rupees, two.books().total.actual)
        assertEquals(4_000.rupees, two.books().total.paid)
        assertEquals(0, two.link().pending)
    }

    @Test
    fun `nothing of another wedding is ever sent`() = runBlocking {
        val one = first()
        one.setup.create(Wedding("other", "Zoya & Kabir", mode = Mode.BRIDE)).ok()
        assertNull(one.journal.next(one.link()))
        assertTrue(cloud.flatMap { it.rows }.none { it.data?.get("weddingId") == "other" || it.key == "other" })
    }

    @Test
    fun `an answer that got lost is asked for again with the same batch`() = runBlocking {
        val one = first()
        one.bill("b", 5_000)
        val sent = one.journal.next(one.link())!!
        one.bill("c", 6_000)
        val again = one.journal.next(one.link())!!
        assertEquals(sent.id, again.id)
        assertEquals(sent.rows, again.rows)
    }

    @Test
    fun `changes on both phones stop, and nothing is overwritten`() = runBlocking {
        val one = first()
        val two = second()
        one.bill("b", 5_000)
        one.send()
        two.bill("c", 7_000)
        assertThrows(Diverged::class.java) { runBlocking { two.send() } }
        assertThrows(Diverged::class.java) { runBlocking { two.fetch() } }
        assertEquals(17_000.rupees, two.books().total.actual)
    }

    @Test
    fun `joining keeps new records of both sides and asks only about the same record`() = runBlocking {
        val one = first()
        val two = second()
        one.bill("b", 5_000)
        one.rename("a", "Flowers from one")
        one.send()
        two.bill("c", 7_000)
        two.rename("a", "Flowers from two")
        val c = two.compare()
        assertEquals(listOf(RowKey("expenses", "a")), c.clashes)
        two.journal.merge(c.link, c.revision, c.there, setOf(RowKey("expenses", "a")), dropOwn = false)
        assertEquals("Flowers from two", two.books().expense("a")!!.title)
        assertEquals(22_000.rupees, two.books().total.actual)
        two.send()
        one.fetch()
        assertEquals("Flowers from two", one.books().expense("a")!!.title)
        assertEquals(one.books().total, two.books().total)
        assertTrue(one.books().isSound)
    }

    @Test
    fun `the version of the cloud can be chosen instead`() = runBlocking {
        val one = first()
        val two = second()
        one.rename("a", "Flowers from one")
        one.send()
        two.rename("a", "Flowers from two")
        val c = two.compare()
        two.journal.merge(c.link, c.revision, c.there, emptySet(), dropOwn = false)
        assertEquals("Flowers from one", two.books().expense("a")!!.title)
        two.send()
        one.fetch()
        assertEquals("Flowers from one", one.books().expense("a")!!.title)
    }

    @Test
    fun `a bill paid in full on both phones can't be joined, and nothing has changed after trying`() = runBlocking {
        val one = first()
        val two = second()
        one.pay("p1", "a", 10_000)
        one.send()
        two.pay("p2", "a", 10_000)
        val c = two.compare()
        assertTrue(c.clashes.isEmpty())
        assertThrows(UnsafeRecord::class.java) {
            runBlocking { two.journal.merge(c.link, c.revision, c.there, emptySet(), dropOwn = false) }
        }
        assertEquals(listOf("p2"), two.books().payments.map { it.id })
        assertTrue(two.journal.waiting(two.link()).isNotEmpty())
        // Taking the ledger from the cloud is always possible.
        val back =
            c.here.keys.filter { it !in c.there && it.table != "audit" }.associateWith { Delta(it.table, it.key, null) }
        two.journal.merge(c.link, c.revision, back + c.there, emptySet(), dropOwn = true)
        assertEquals(listOf("p1"), two.books().payments.map { it.id })
        assertEquals(one.books().total, two.books().total)
        assertEquals(0, two.link().pending)
    }

    @Test
    fun `entries of the history of both phones survive under different names`() = runBlocking {
        val one = first()
        val two = second()
        one.bill("b", 5_000)
        one.send()
        two.bill("c", 7_000)
        val c = two.compare()
        two.journal.merge(c.link, c.revision, c.there, emptySet(), dropOwn = false)
        two.send()
        val third = Phone("three")
        third.journal.attach(ME, P, W, restoring = true)
        third.fetch()
        val titles = third.db.records().listAuditEntry(W).filter { it.record == "expense" }.map { it.title }
        assertEquals(setOf("Bill a", "Bill b", "Bill c"), titles.toSet())
    }

    @Test
    fun `a manipulated record is refused as a whole`() = runBlocking {
        val one = first()
        val two = second()
        one.bill("b", 5_000)
        one.send()
        val good = cloud.last()
        val bad =
            listOf(
                good.rows.map { if (it.table == "expenses") it.copy(data = it.data!! + ("weddingId" to "x")) else it },
                good.rows.map { if (it.table == "expenses") it.copy(data = it.data!! + ("amount" to "5")) else it },
                good.rows.map { if (it.table == "expenses") it.copy(data = it.data!! - "amount") else it },
                good.rows + Delta("sqlite_master", "x", mapOf("id" to "x")),
            )
        for (rows in bad) assertThrows(UnsafeRecord::class.java) {
            runBlocking { two.journal.receive(two.link(), good.copy(rows = rows)) }
        }
        assertEquals(10_000.rupees, two.books().total.actual)
        two.fetch()
        assertEquals(15_000.rupees, two.books().total.actual)
    }

    @Test
    fun `what was read on a paper stays on its phone`() = runBlocking {
        val one = first()
        val two = second()
        val d =
            Document("d", W, Side.SHARED, DocKind.OTHER, "Bill", "d.jpg", "image/jpeg", 1, "s", text = "secret words")
        one.db.records().add(d)
        one.send()
        two.fetch()
        assertEquals("", two.db.records().getDocument(W, "d")!!.text)
        two.db.records().change(two.db.records().getDocument(W, "d")!!.copy(title = "Bill of the florist"))
        two.send()
        one.fetch()
        assertEquals("Bill of the florist", one.db.records().getDocument(W, "d")!!.title)
        assertEquals("secret words", one.db.records().getDocument(W, "d")!!.text)
    }

    @Test
    fun `the links of another phone in a restored backup count for nothing`() = runBlocking {
        val one = first()
        val same = Journal(one.db, "another phone")
        assertTrue(same.links(ME).isEmpty())
        same.attach(ME, P, W, restoring = false)
        assertEquals(1, same.links(ME).size)
    }

    private companion object {
        const val ME = "me"
        const val W = "11111111-2222-3333-4444-555555555555"
        const val P = "me_$W"
    }
}
