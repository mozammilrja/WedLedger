package com.wedledger.core.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.core.common.Problem
import com.wedledger.core.model.*
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Ceremonies from templates, Mahr beside the books, and the lists that one wedding hands on to another. */
@RunWith(AndroidJUnit4::class)
class CeremoniesTest {
    private val p = Phone()

    private suspend fun add(vararg keys: String, op: String = newId()) =
        p.dao.getWedding("w")!!.let { w ->
            val l = keys.map { Traditions.ceremony(Traditions.rite(it)!!, w, Traditions.traditionOf(it).orEmpty(), 0) }
            p.registry.addCeremonies(
                "w",
                op,
                l,
                l.zip(keys).flatMap { (c, k) ->
                    Traditions.rite(k)!!.hints.map { h ->
                        RegisterLine(newId(), "w", c.side, "arr", h.name.en, ceremonyId = c.id, state = "open")
                    }
                },
            )
        }

    @Test
    fun `ceremonies of several traditions stand side by side, without a price and in their order`() = runTest {
        p.wedding(Mode.BOTH)
        add("nikah", "walima").ok()
        add("phera", "civil").ok()
        val b = p.books()
        val own = b.ceremonies.filter { it.templateKey.isNotEmpty() }
        assertEquals(listOf("nikah", "walima", "phera", "civil"), own.sortedBy { it.position }.map { it.templateKey })
        assertEquals(setOf("muslim", "hindu", "civil"), own.map { it.tradition }.toSet())
        assertTrue(own.all { it.budget == null && it.nameHi.isNotBlank() })
        val lines = p.dao.listRegisterLine("w").filter { it.list == "arr" }
        assertTrue(lines.size >= 12)
        assertTrue("no prices are made up", lines.all { it.amount == null && it.expenseId == null })
        assertTrue(b.expenses.isEmpty() && b.total.actual.isZero)
    }

    @Test
    fun `tapping twice adds once`() = runTest {
        p.wedding()
        val w = p.dao.getWedding("w")!!
        val l = listOf(Traditions.ceremony(Traditions.rite("nikah")!!, w, "muslim", 0))
        repeat(2) { p.registry.addCeremonies("w", "tap", l).ok() }
        assertEquals(1, p.books().ceremonies.count { it.templateKey == "nikah" })
    }

    @Test
    fun `the figures of the Mahr example, and none of them in the wedding's money`() = runTest {
        p.wedding()
        p.bank()
        p.expense(6_50_000.rupees, id = "e").ok()
        val before = p.books()
        p.ledger.saveMahr("w", "1", Mahr("m", "w", prompt = 75_000.rupees, deferred = 1_25_000.rupees)).ok()
        p.ledger
            .payMahr(
                "w",
                "2",
                MahrPayment("mp", "w", "m", MahrPart.PROMPT, 75_000.rupees, date = p.clock.day, method = Method.BANK),
            )
            .ok()
        val x = p.papers().mahr!!
        assertEquals(2_00_000.rupees, x.agreed)
        assertEquals(1_25_000.rupees, x.open(MahrPart.PROMPT) + x.open(MahrPart.DEFERRED))
        assertEquals(75_000.rupees, x.paid(MahrPart.PROMPT))
        p.ledger
            .payMahr(
                "w",
                "3",
                MahrPayment("mp2", "w", "m", MahrPart.PROMPT, 1.rupees, date = p.clock.day, method = Method.CASH),
            )
            .refused(Problem.MORE_THAN_DUE)
        val after = p.books()
        assertEquals(before.total, after.total)
        assertEquals(before.byAccount.map { it.balance }, after.byAccount.map { it.balance })
        assertTrue(after.expenses.none { "mahr" in it.title.lowercase() })
        assertTrue(after.isSound)
        assertTrue(
            "the history names no amount",
            p.dao
                .listAuditEntry("w")
                .filter { it.record.startsWith("mahr") }
                .all { e -> listOf("75", "125", "200").none { it in e.before + e.after + e.title } },
        )
        p.ledger.reverseMahrPayment("w", "4", "mp").ok()
        assertEquals(75_000.rupees, p.papers().mahr!!.open(MahrPart.PROMPT))
    }

    @Test
    fun `own templates are kept for the next wedding, without dates and people`() = runTest {
        p.wedding()
        p.registry
            .saveCeremony(
                "w",
                "1",
                Ceremony(
                    "c",
                    "w",
                    Side.SHARED,
                    "Lamp for Dadi",
                    "दादी का दीप",
                    date = LocalDate.of(2027, 12, 11),
                    venue = "Our house",
                    budget = 5_000.rupees,
                ),
            )
            .ok()
        val f = TemplateFile.from(p.books(), "Our way")
        assertFalse(listOf("Our house", "2027", "5000", "500000").any { it in f.text() })
        p.setup.keepTemplate(f).ok()
        p.setup.keepTemplate(f.copy(name = "our way")).ok()
        val l = p.dao.listSavedTemplate()
        assertEquals("the same name replaces", 1, l.size)
        assertEquals("Lamp for Dadi", TemplateFile.of(l.single().content)!!.rites.single().name.en)
        p.setup.keepTemplate(f.copy(name = " ")).refused(Problem.REQUIRED)
        p.setup.dropTemplate(l.single().id).ok()
        assertTrue(p.dao.listSavedTemplate().isEmpty())
        p.setup.dropTemplate("x").refused(Problem.NOT_FOUND)
    }

    @Test
    fun `a scanned guest list is used up by the import`() = runTest {
        p.wedding()
        p.registry.saveCeremony("w", "0", Ceremony("c", "w", Side.SHARED, "Reception")).ok()
        p.registry.save("w", "1", Scan("s", "w", Side.SHARED, ScanKind.GUEST_LIST, ScanStatus.REVIEW)).ok()
        val rows =
            listOf(
                Household("a", "w", Side.GROOM, 0, "Khan family", phone = "9810011111", seats = 4),
                Household("b", "w", Side.GROOM, 0, "Khan family", phone = "9810011111", seats = 4),
            )
        assertEquals("1", p.registry.importHouseholds("w", "2", rows, setOf("c"), "s").ok())
        assertEquals(ScanStatus.POSTED, p.dao.getScan("w", "s")!!.status)
        assertEquals(1, p.dao.listHousehold("w").size)
        assertEquals(1, p.dao.listInvite("w").size)
    }

    @Test
    fun `erasing one wedding leaves the other untouched`() = runTest {
        p.wedding()
        p.bank()
        p.expense(100.rupees, id = "e").ok()
        p.setup.create(Wedding("w2", "Second")).ok()
        p.setup.erase("w")
        assertNull(p.dao.getWedding("w"))
        assertTrue(
            p.dao.listExpense("w").isEmpty() && p.dao.listCategory("w").isEmpty() && p.dao.listAuditEntry("w").isEmpty()
        )
        assertNotNull(p.dao.getWedding("w2"))
        assertTrue(p.dao.listCategory("w2").isNotEmpty())
    }
}
