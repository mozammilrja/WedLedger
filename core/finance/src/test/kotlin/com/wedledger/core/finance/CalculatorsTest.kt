package com.wedledger.core.finance

import com.wedledger.core.model.*
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test

/** The expected figures are those of the approved screens where these add up, and otherwise worked out by hand. */
class CalculatorsTest {
    private fun n(s: String) = BigDecimal(s)

    @Test
    fun `a plate with counters and tax`() {
        val p = Calc.plate(1_650.rupees, 200.rupees, 0, 1_800, 350)
        assertEquals(2_183.rupees, p.each.total)
        assertEquals(333.rupees, p.each.tax)
        assertEquals(764_050.rupees, p.total)
        assertEquals(
            "service is taxed as well",
            Money(1_155_00),
            Calc.plate(1_000.rupees, Money.ZERO, 1_000, 500, 1).each.total,
        )
    }

    @Test
    fun `tax on a price and inside a price`() {
        val a = Calc.addTax(942_800.rupees, 300)
        assertEquals(28_284.rupees, a.tax)
        assertEquals(14_142.rupees, a.central)
        assertEquals(971_084.rupees, a.total)
        val b = Calc.insideTax(1_180.rupees, 1_800)
        assertEquals(1_000.rupees, b.net)
        assertEquals(180.rupees, b.tax)
        val odd = Calc.addTax(Money(1_01), 500)
        assertEquals(Money(5), odd.tax)
        assertEquals(Money(3), odd.central)
        assertEquals(Money(2), odd.state)
        assertEquals("no tax rate, no tax", Money.ZERO, Calc.addTax(100.rupees, 0).tax)
    }

    @Test
    fun `discount never goes below nothing`() {
        val d = Calc.discount(10_000.rupees, 1_000, 500.rupees, 500)
        assertEquals(1_500.rupees, d.less)
        assertEquals(8_925.rupees, d.taxed.total)
        assertEquals(Money.ZERO, Calc.discount(100.rupees, 5_000, 900.rupees, 1_800).taxed.total)
    }

    @Test
    fun `budget with a buffer`() {
        val b = Calc.budget(listOf(1_000_000.rupees, 500_000.rupees), 1_000)
        assertEquals(150_000.rupees, b.buffer)
        assertEquals(1_650_000.rupees, b.total)
        assertEquals(Money.ZERO, Calc.budget(emptyList(), 1_000).total)
    }

    @Test
    fun `more guests only add what grows with them`() {
        val p = Calc.perGuest(350_000.rupees, 700_000.rupees, 350, 25)
        assertEquals(3_000.rupees, p.each)
        assertEquals(1_000.rupees, p.growing)
        assertEquals(25_000.rupees, p.more)
        assertNull("nobody is coming yet", Calc.perGuest(1.rupees, 1.rupees, 0, 5).each)
    }

    @Test
    fun `portions drinks and fuel`() {
        assertEquals(385, Calc.portions(350, 1_000))
        assertEquals(106, Calc.portions(101, 450))
        assertEquals(0, Calc.portions(0, 1_000))
        val d = Calc.drinks(350, n("2.5"), 200, 40.rupees)
        assertEquals(875, d.cups)
        assertEquals(0, n("175").compareTo(d.litres))
        assertEquals(35_000.rupees, d.cost)
        val f = Calc.fuel(n("320"), n("12.5"), Money(94_50))!!
        assertEquals(0, n("25.6").compareTo(f.litres))
        assertEquals(Money(2_419_20), f.cost)
        assertNull(Calc.fuel(n("320"), n("0"), 94.rupees))
        assertEquals(Money(9_450_00), Calc.diesel(n("5"), n("20"), Money(94_50)))
    }

    @Test
    fun `hotel rooms with mattresses and tax`() {
        val h = Calc.costs(1_200, listOf(5_200.rupees * 56, 800.rupees * 26))
        assertEquals(312_000.rupees, h.net)
        assertEquals(37_440.rupees, h.tax)
        assertEquals(349_440.rupees, h.total)
    }

    @Test
    fun `settling with a vendor`() {
        val s = Calc.settle(300_000.rupees, 18_000.rupees, 8_000.rupees, 500, 100, 175_000.rupees)
        assertEquals(310_000.rupees, s.value)
        assertEquals(15_500.rupees, s.tax)
        assertEquals(3_100.rupees, s.withheld)
        assertEquals(147_400.rupees, s.toPay)
        assertEquals(
            "paid too much",
            (-5_000).rupees,
            Calc.settle(10_000.rupees, Money.ZERO, Money.ZERO, 0, 0, 15_000.rupees).toPay,
        )
    }

    @Test
    fun `a split loses nothing`() {
        val p = Calc.split(100.rupees, listOf(1, 1, 1))!!
        assertEquals(100.rupees, p.total())
        assertEquals(listOf(Money(33_34), Money(33_33), Money(33_33)), p)
        assertEquals(listOf(200_000.rupees, 100_000.rupees), Calc.split(300_000.rupees, listOf(2, 1)))
        assertNull(Calc.split(1.rupees, listOf(0, 0)))
        assertNull(Calc.split(1.rupees, emptyList()))
    }

    @Test
    fun `saving for a goal`() {
        val plain = Calc.saving(1_200_000.rupees, 760_000.rupees, 4, 0)!!
        assertEquals(110_000.rupees, plain.monthly)
        assertEquals(Money.ZERO, plain.interest)
        assertEquals(1_200_000.rupees, plain.end)
        val s = Calc.saving(1_200_000.rupees, 760_000.rupees, 8, 710)!!
        assertTrue("interest helps", s.monthly < 55_000.rupees && s.interest.isPositive)
        assertTrue(s.end >= 1_200_000.rupees && s.end < 1_200_010.rupees)
        var x = 760_000.0
        repeat(8) { x = x * (1 + 0.071 / 12) + s.monthly.paise / 100.0 }
        assertEquals("the same month by month", x, s.end.paise / 100.0, 0.02)
        assertEquals("reached already", Money.ZERO, Calc.saving(100.rupees, 200.rupees, 5, 0)!!.monthly)
        assertNull(Calc.saving(100.rupees, Money.ZERO, 0, 700))
    }

    @Test
    fun `prices that rise`() =
        assertEquals(Money(1_110_00 + 840_00), Calc.raise(listOf(10_000.rupees to 1_110, 7_000.rupees to 1_200)))

    @Test
    fun `EMI against the formula worked month by month`() {
        val e = LoanMath.emi(500_000.rupees, 1_125, 24)
        var left = 500_000.0
        repeat(24) { left = left * (1 + 0.1125 / 12) - e.paise / 100.0 }
        assertEquals("the loan is paid off", 0.0, left, 0.5)
        assertEquals("worked out separately to 50 digits: 23,361.99586", 23_362.rupees, e)
    }
}
