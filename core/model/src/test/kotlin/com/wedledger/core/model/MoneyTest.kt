package com.wedledger.core.model

import java.math.BigDecimal
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyTest {
    @Test
    fun `overflow stops with an error instead of wrapping round`() {
        val big = Money(Long.MAX_VALUE)
        assertThrows(ArithmeticException::class.java) { big + Money(1) }
        assertThrows(ArithmeticException::class.java) { Money(Long.MIN_VALUE) - Money(1) }
        assertThrows(ArithmeticException::class.java) { big * 2 }
        assertThrows(ArithmeticException::class.java) { -Money(Long.MIN_VALUE) }
        assertThrows(ArithmeticException::class.java) { Money.rupees(Long.MAX_VALUE / 10) }
        assertThrows(ArithmeticException::class.java) { listOf(big, big).total() }
        // The intermediate product is larger than a Long, the result isn't.
        assertEquals(big, big.share(7, 7))
    }

    @Test
    fun `half a paisa is rounded away from zero, always the same way`() {
        assertEquals(Money(3), Money(5).share(1, 2))
        assertEquals(Money(-3), Money(-5).share(1, 2))
        assertEquals(Money(2), Money(5).share(49, 100))
        assertEquals(Money(33), Money(100).share(1, 3))
        assertEquals(Money(67), Money(100).share(2, 3))
    }

    @Test
    fun `tax on top and tax inside an amount`() {
        assertEquals(18_000.rupees, 100_000.rupees.percent(1800))
        // The design's example: 48,500 including 18 % GST contains 7,398.31.
        assertEquals(Money(739_831), 48_500.rupees.taxInside(1800))
        assertEquals(Money.ZERO, 48_500.rupees.taxInside(0))
    }

    @Test
    fun `the parts of a split always add up to the whole`() {
        assertEquals(listOf(Money(34), Money(33), Money(33)), Money(100).split(listOf(1, 1, 1)))
        assertEquals(listOf(120_000.rupees, 80_000.rupees), 200_000.rupees.split(listOf(180, 120)))
        assertEquals(listOf(Money.ZERO, Money(5)), Money(5).split(listOf(0, 9)))
        val r = Random(20261228)
        repeat(20_000) {
            val m = Money(r.nextLong(-5_000_000_000_000, 5_000_000_000_000))
            val w =
                List(r.nextInt(1, 9)) { r.nextLong(0, 1_000_000) }
                    .let { if (it.all { x -> x == 0L }) listOf(1L) else it }
            val parts = m.split(w)
            assertEquals(m, parts.total())
            val whole = w.sum()
            parts.zip(w).forEach { (p, x) ->
                assertTrue(
                    "$m $w",
                    BigDecimal(p.paise)
                        .subtract(
                            BigDecimal(m.paise)
                                .multiply(BigDecimal(x))
                                .divide(BigDecimal(whole), 9, java.math.RoundingMode.HALF_UP)
                        )
                        .abs() < BigDecimal("1.00001"),
                )
            }
        }
        assertThrows(IllegalArgumentException::class.java) { Money(5).split(listOf(0, 0)) }
        assertThrows(IllegalArgumentException::class.java) { Money(5).split(listOf(2, -1)) }
    }

    @Test
    fun `reads amounts as people and bills write them`() {
        assertEquals(120_000.rupees, Money.parse("₹1,20,000"))
        assertEquals(Money(45_050), Money.parse("Rs. 450.50"))
        assertEquals(120_000.rupees, Money.parse("१,२०,०००/-"))
        assertEquals(48_500.rupees, Money.parse(" 48500 "))
        assertEquals(Money(50), Money.parse(".5"))
        assertEquals(Money.ZERO, Money.parse("0"))
        for (bad in
            listOf(
                "",
                "abc",
                "-500",
                "12.345",
                "1.2.3",
                "₹",
                "50 000 rupees",
                "1e5",
                "99999999999999999999",
            )) assertNull(bad, Money.parse(bad))
    }

    @Test
    fun `share of the budget and cost per guest`() {
        assertEquals(6500, 975_000.rupees.basisPointsOf(1_500_000.rupees))
        assertNull(5.rupees.basisPointsOf(Money.ZERO))
        assertEquals(330.rupees, 165_000.rupees.per(500))
        assertNull(165_000.rupees.per(0))
    }
}
