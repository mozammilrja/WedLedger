package com.wedledger.core.finance

import com.wedledger.core.model.*
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test

class JewelsTest {
    @Test
    fun `a bill for a necklace, worked out by hand`() {
        // 84.2 g of 22 carat at 7,140: 6,01,188. Making 10%: 60,118.80. Stones 12,000, hallmark 45, 5,000 off. GST 3%.
        val p =
            JewelMath.price(
                84_200,
                7_140.rupees,
                MakingMode.PERCENT,
                1_000,
                stones = 12_000.rupees,
                hallmark = 45.rupees,
                discount = 5_000.rupees,
            )
        assertEquals(601_188.rupees, p.metal)
        assertEquals(Money(60_118_80), p.making)
        assertEquals(Money(668_351_80), p.beforeTax)
        assertEquals(Money(20_050_55), p.tax)
        assertEquals(Money(688_402_35), p.total)
    }

    @Test
    fun `the three ways to ask for the work can be compared`() {
        val base = Jewellery("j", "w", Side.OWN, "Chain", ForWhom.BRIDE, Metal.GOLD, 916, 10_000, 10_000, 7_000.rupees)
        val a = base.copy(makingMode = MakingMode.PER_GRAM, making = 700_00)
        val b = base.copy(makingMode = MakingMode.PERCENT, making = 1_000)
        val c = base.copy(makingMode = MakingMode.FLAT, making = 7_000_00)
        assertEquals(setOf(JewelMath.price(b)!!.total), listOf(a, b, c).map { JewelMath.price(it)!!.total }.toSet())
        assertEquals(setOf(1_000), listOf(a, b, c).map { JewelMath.makingBp(it) }.toSet())
        assertEquals("wastage is part of what the work costs", 1_300, JewelMath.makingBp(b.copy(wastageBp = 300)))
        assertNull(
            "without a rate there is no price, not a price of zero",
            JewelMath.price(base.copy(ratePerGram = null)),
        )
    }

    @Test
    fun `weights and purity`() {
        assertEquals(84_215L, JewelMath.milligrams(BigDecimal("84.215")))
        assertNull(JewelMath.milligrams(BigDecimal("1.0005")))
        assertNull(JewelMath.milligrams(BigDecimal("-1")))
        assertNull(JewelMath.milligrams(null))
        assertEquals("22K", JewelMath.carat(Metal.GOLD, 916))
        assertNull(JewelMath.carat(Metal.SILVER, 916))
        assertEquals("7,789 x 916 / 999 = 7,141.866", Money(7_141_87), JewelMath.convert(7_789.rupees, 999, 916))
    }

    @Test
    fun `nothing overflows silently`() {
        assertThrows(ArithmeticException::class.java) {
            JewelMath.price(Long.MAX_VALUE, Money.MAX_ENTRY, MakingMode.PERCENT, 1_000)
        }
    }
}
