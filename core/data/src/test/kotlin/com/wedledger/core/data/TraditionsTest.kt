package com.wedledger.core.data

import com.wedledger.core.model.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TraditionsTest {
    private fun hindi(t: String) = t.any { it in 'ऀ'..'ॿ' }

    @Test
    fun `every template is complete in both languages and holds no amount`() {
        val keys = Catalogue.categories("w").map { it.key }.toSet()
        assertEquals(10, Traditions.ALL.size)
        for (t in Traditions.ALL) {
            assertTrue(t.key, hindi(t.name.hi) && hindi(t.about.hi))
            assertEquals("${t.key}: a key twice", t.rites.size, t.rites.map { it.key }.toSet().size)
            for (r in t.rites) {
                assertTrue(r.key, r.name.en.isNotBlank() && hindi(r.name.hi))
                assertNotNull(r.key, r.at)
                for (h in r.hints) {
                    assertTrue("${r.key} ${h.name}", hindi(h.name.hi))
                    assertTrue("${r.key}: ${h.category}", h.category in keys)
                    assertTrue("an amount in ${h.name}", h.name.en.none { it.isDigit() || it == '₹' })
                }
            }
            for ((n, c) in t.categories) assertTrue(n.en, hindi(n.hi) && c in keys)
            assertTrue(t.branches.all { hindi(it.hi) })
        }
    }

    @Test
    fun `customs of regions and communities refer to ceremonies that exist`() {
        for (c in Traditions.REGIONS + Traditions.COMMUNITIES) {
            assertNotNull(c.key, Traditions.of(c.tradition))
            assertTrue(hindi(c.name.hi))
            for (k in c.rites) assertNotNull("${c.key}: $k", Traditions.rite(k))
        }
    }

    @Test
    fun `what is religious, cultural and legal is told apart`() {
        assertEquals(Sort.RELIGIOUS, Traditions.rite("nikah")!!.sort)
        assertEquals(Sort.CULTURAL, Traditions.rite("manjha")!!.sort)
        assertEquals(Sort.LEGAL, Traditions.rite("registration")!!.sort)
        assertEquals("muslim", Traditions.traditionOf("sanchaq"))
        assertNull("shared by all", Traditions.traditionOf("registration"))
    }

    @Test
    fun `a ceremony gets its day from the main day`() {
        val w = Wedding("w", "A & B", startDate = LocalDate.of(2027, 12, 12), endDate = LocalDate.of(2027, 12, 14))
        val c = Traditions.ceremony(Traditions.rite("walima")!!, w, "muslim", 0)
        assertEquals(LocalDate.of(2027, 12, 15), c.date)
        assertNull(
            "no day is made up",
            Traditions.ceremony(Traditions.rite("walima")!!, w.copy(startDate = null, endDate = null), "muslim", 0)
                .date,
        )
        assertNull(c.budget)
    }

    @Test
    fun `a template file is checked before it is used`() {
        val f = TemplateFile(name = "Ours", rites = Traditions.of("sikh")!!.rites)
        val t = f.text()
        assertEquals(f.rites, TemplateFile.of(t)!!.rites)
        assertNull("one changed letter", TemplateFile.of(t.replace("Anand Karaj", "Anand Karai")))
        assertNull(TemplateFile.of("{}"))
        assertNull(TemplateFile.of("not json"))
        assertNull(TemplateFile.of(t.replace("\"version\": 1", "\"version\": 9")))
        assertNull(
            "no sum, no trust",
            TemplateFile.of(t.replace(Regex("\"sha256\": \"[0-9a-f]+\""), "\"sha256\": \"\"")),
        )
    }
}
