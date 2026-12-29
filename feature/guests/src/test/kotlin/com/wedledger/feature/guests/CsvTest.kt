package com.wedledger.feature.guests

import com.wedledger.core.model.AgeGroup
import com.wedledger.core.model.Side
import org.junit.Assert.*
import org.junit.Test

class CsvTest {
    @Test
    fun `reads what spreadsheets write`() {
        assertEquals(
            listOf(
                listOf("Name", "Phone", "Seats"),
                listOf("Siddiqui, Farhan", "+91 98100 22334", "4"),
                listOf("He said \"yes\"", "", "2"),
            ),
            Csv.read("Name,Phone,Seats\r\n\"Siddiqui, Farhan\",+91 98100 22334,4\r\n\r\n\"He said \"\"yes\"\"\",,2"),
        )
        assertEquals(listOf(listOf("a", "b"), listOf("1\n2", "3")), Csv.read("a;b\n\"1\n2\";3\n"))
        assertEquals(listOf(listOf("x", "y")), Csv.read("x\ty"))
        assertTrue(Csv.read("  ").isEmpty())
    }

    @Test
    fun `finds the columns in English and Hindi`() {
        assertEquals(
            mapOf("name" to 1, "phone" to 0, "seats" to 2, "city" to 3),
            Csv.guess(listOf("Mobile", "Family name", "No. of people", "City")),
        )
        assertEquals(
            mapOf("name" to 0, "phone" to 1, "seats" to 2, "city" to 3),
            Csv.guess(listOf("परिवार", "मोबाइल", "संख्या", "शहर")),
        )
        assertEquals(0, Csv.guess(listOf("Sharma", "Lucknow"))["name"])
        assertTrue(Csv.hasHeading(Csv.read("Name,Seats\nBedi,5")))
        assertFalse(Csv.hasHeading(Csv.read("Bedi,9810022334,5\nMirza,9810022335,2")))
    }

    @Test
    fun `rows become households and nonsense stays out`() {
        val t =
            Csv.read("Name,Phone,Seats,City\nBedi,९८१००२२३३४,५,Chandigarh\n,999,3,X\nMirza,none,lots,\nHuge,1,99999,Y")
        val h =
            Csv.households(t.drop(1), mapOf("name" to 0, "phone" to 1, "seats" to 2, "city" to 3)::get, "w", Side.GROOM)
        assertEquals(listOf("Bedi", "Mirza", "Huge"), h.map { it.name })
        assertEquals(5, h[0].seats)
        assertEquals("", h[1].phone)
        assertEquals(1, h[1].seats)
        assertEquals(500, h[2].seats)
        assertEquals(Side.GROOM, h[0].side)
    }

    @Test
    fun `children eat half a plate`() {
        assertEquals(292 + 16, plates(mapOf(AgeGroup.ADULT to 292, AgeGroup.CHILD to 32, AgeGroup.INFANT to 16)))
        assertEquals(1, plates(mapOf(AgeGroup.CHILD to 1)))
        assertEquals(0, plates(mapOf(AgeGroup.INFANT to 3)))
    }
}
