package com.wedledger.app

import com.wedledger.core.designsystem.Amounts
import com.wedledger.core.designsystem.of
import org.junit.Assert.assertEquals
import org.junit.Test

class AmountsTest {
    @Test
    fun `hidden amounts show no digit, everything else stays readable`() {
        val h = Amounts(hidden = true)
        assertEquals("−₹••••", h.of("−₹5,10,000"))
        assertEquals("₹•••• of ₹•••• · 12 Dec 2027", h.of("₹1,50,000 of ₹1,35,000.50 · 12 Dec 2027"))
        assertEquals("500 plates", h.of("500 plates"))
        assertEquals("+₹••••", h.of("+₹ 5,000"))
    }

    @Test
    fun `paise are added only where there are none`() {
        val p = Amounts(paise = true)
        assertEquals("₹500.00", p.of("₹500"))
        assertEquals("₹77,314.34", p.of("₹77,314.34"))
        assertEquals("₹330.00 / 500", p.of("₹330 / 500"))
    }

    @Test fun `without either wish nothing changes`() = assertEquals("₹500", Amounts().of("₹500"))
}
