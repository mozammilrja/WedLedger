package com.wedledger.core.data

import com.wedledger.core.finance.Books
import com.wedledger.core.finance.MoneyRecords
import com.wedledger.core.model.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {
    private val day = LocalDate.of(2027, 10, 31)
    private val w = Wedding("w", "A & B")

    private fun e(id: String, title: String, a: Int, v: String? = null, no: String = "", note: String = "") =
        Expense(
            id,
            "w",
            Side.SHARED,
            title,
            a.rupees,
            day,
            Catalogue.categoryId("w", "decor"),
            vendorId = v,
            invoiceNo = no,
            note = note,
        )

    private val books =
        Books(
            MoneyRecords(
                w,
                categories = Catalogue.categories("w"),
                vendors =
                    listOf(
                        Vendor(
                            "v1",
                            "w",
                            Side.SHARED,
                            VendorKind.VENDOR,
                            "Noor Floral & Mandap",
                            "Decoration",
                            phone = "+91 98110 44217",
                        ),
                        Vendor("v2", "w", Side.SHARED, VendorKind.VENDOR, "फ़िरदौस कैटरर्स", "Catering"),
                    ),
                expenses =
                    listOf(
                        e("e1", "Floral mandap", 18_500, "v1", "FLR-884"),
                        e("e2", "Lights", 1_85_000, note = "above the mandap"),
                    ),
                payments =
                    listOf(
                        Payment(
                            "p1",
                            "w",
                            Side.SHARED,
                            18_500.rupees,
                            day,
                            Method.UPI,
                            "Noor Floral & Mandap",
                            reference = "427519663412",
                        )
                    ),
            ),
            day,
        )

    private fun find(q: String, p: Papers? = null) = Search.over(books, null, null, null, null, p).find(q)

    @Test
    fun `names come before notes that only mention the word`() {
        val l = find("mandap")
        assertEquals(setOf("e1", "v1", "p1", "e2"), l.map { it.id }.toSet())
        assertEquals("e2", l.last().id)
    }

    @Test
    fun `amounts are found as they are written`() {
        for (q in listOf("18500", "18,500", "₹18,500", "18500.00")) assertEquals(
            q,
            setOf("e1", "p1"),
            find(q).filter { it.sure == 100 }.map { it.id }.toSet(),
        )
        assertFalse(find("18500").first().id == "e2")
    }

    @Test
    fun `numbers of phones, bills and payments`() {
        assertEquals(listOf("v1"), find("98110 44").map { it.id })
        assertEquals(listOf("p1"), find("427519663412").map { it.id })
        assertEquals(listOf("e1"), find("flr-884").map { it.id })
    }

    @Test
    fun `hindi is found without its small dots, and digits in both scripts`() {
        assertEquals(listOf("v2"), find("फिरदौस").map { it.id })
        assertEquals(setOf("e1", "p1"), find("१८५००").filter { it.sure == 100 }.map { it.id }.toSet())
    }

    @Test
    fun `every word has to be there`() {
        assertTrue(find("noor lights").isEmpty())
        assertTrue(find("   ").isEmpty())
        assertTrue(find("₹").isEmpty())
    }

    @Test
    fun `private papers and the nikahnama stay hidden`() {
        fun d(id: String, title: String, kind: DocKind) =
            Document(id, "w", Side.SHARED, kind, title, id + ".pdf", "application/pdf", 1, id)
        val hidden = d("d1", "Mahr agreement", DocKind.OTHER).copy(private = true)
        val p =
            Papers(
                listOf(
                    hidden,
                    d("d2", "Mahr in the Nikahnama", DocKind.NIKAHNAMA),
                    d("d3", "Mahr question for the lawyer", DocKind.OTHER),
                ),
                emptyList(),
                emptyList(),
                null,
                emptyList(),
                emptyList(),
                emptyList(),
            )
        assertEquals(listOf("d3"), find("mahr", p).map { it.id })
    }
}
