package com.wedledger.core.finance

import com.wedledger.core.model.Money
import com.wedledger.core.model.sumMoney
import com.wedledger.core.model.total
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * [amount] × [rate], to the nearest paisa. The amounts are kilos, hours, litres or kilometres and may have decimals.
 */
operator fun Money.times(amount: BigDecimal): Money = Money.of(toDecimal().multiply(amount))

/**
 * The formulas behind the calculators. They only calculate: nothing here writes an expense, and every result can be
 * followed by hand. Amounts that weren't entered count as zero, and what would be a division by zero is null.
 */
object Calc {
    /** A price before and after tax. */
    data class Taxed(val net: Money, val tax: Money) {
        val total
            get() = net + tax

        /** Central and state tax are half each; an odd paisa goes to the first. */
        val central
            get() = tax - state

        val state
            get() = Money(Math.floorDiv(tax.paise, 2))
    }

    fun addTax(net: Money, bp: Int) = Taxed(net, net.percent(bp))

    /** The price already contains the tax. */
    fun insideTax(total: Money, bp: Int): Taxed {
        val tax = total.taxInside(bp)
        return Taxed(total - tax, tax)
    }

    data class Discounted(val less: Money, val taxed: Taxed)

    /**
     * First the percentage, then the fixed amount, and tax on what is left. A discount never makes a price negative.
     */
    fun discount(price: Money, bp: Int, flat: Money, taxBp: Int): Discounted {
        val less = minOf(price, price.percent(bp) + flat)
        return Discounted(less, addTax(price - less, taxBp))
    }

    data class Budget(val parts: List<Money>, val buffer: Money) {
        val total
            get() = parts.total() + buffer
    }

    fun budget(parts: List<Money>, bufferBp: Int) = Budget(parts, parts.total().percent(bufferBp))

    data class PerGuest(val each: Money?, val fixedEach: Money?, val growing: Money?, val more: Money?)

    /** Food, gifts and rooms grow with the guests, hall and decoration don't: more guests only add the first part. */
    fun perGuest(growing: Money, fixed: Money, guests: Long, extra: Long) =
        if (guests <= 0) PerGuest(null, null, null, null)
        else
            PerGuest(
                (growing + fixed).share(1, guests),
                fixed.share(1, guests),
                growing.share(1, guests),
                growing.share(extra, guests),
            )

    data class Plate(val each: Taxed, val total: Money)

    fun plate(base: Money, counters: Money, serviceBp: Int, taxBp: Int, plates: Long): Plate {
        val net = base + counters
        val t = addTax(net + net.percent(serviceBp), taxBp)
        return Plate(t, t.total * plates)
    }

    /** People plus a reserve, rounded up: half a portion can't be served. */
    fun portions(guests: Long, reserveBp: Int): Long =
        Math.ceilDiv(Math.multiplyExact(guests, 10_000L + reserveBp), 10_000L)

    /** Several costs and the tax on all of them. */
    data class Costs(val parts: List<Money>, val tax: Money) {
        val net: Money
            get() = parts.total()

        val total: Money
            get() = net + tax
    }

    fun costs(taxBp: Int, parts: List<Money>): Costs = Costs(parts, parts.total().percent(taxBp))

    /** A generator costs its hire and what it burns. */
    fun diesel(hours: BigDecimal, litresPerHour: BigDecimal, price: Money) = price * hours.multiply(litresPerHour)

    data class Fuel(val litres: BigDecimal, val cost: Money)

    /** Null when it isn't known how far a litre goes. */
    fun fuel(km: BigDecimal, kmPerLitre: BigDecimal, price: Money): Fuel? =
        if (kmPerLitre.signum() <= 0) null
        else
            km.divide(kmPerLitre, 3, RoundingMode.HALF_UP).let {
                Fuel(it, price * km.divide(kmPerLitre, MathContext.DECIMAL128))
            }

    data class Drinks(val cups: Long, val litres: BigDecimal, val cost: Money)

    fun drinks(guests: Long, each: BigDecimal, millilitres: Long, price: Money): Drinks {
        val cups = BigDecimal(guests).multiply(each).setScale(0, RoundingMode.CEILING).longValueExact()
        return Drinks(cups, BigDecimal(Math.multiplyExact(cups, millilitres)).movePointLeft(3), price * cups)
    }

    data class Settlement(val value: Money, val tax: Money, val withheld: Money, val toPay: Money)

    /**
     * Agreed price with extras, less deductions, tax on it, less tax that has to be withheld and what was paid.
     * Negative means the vendor has to give something back.
     */
    fun settle(agreed: Money, extras: Money, deductions: Money, taxBp: Int, withheldBp: Int, paid: Money): Settlement {
        val value = agreed + extras - deductions
        val tax = if (value.isNegative) Money.ZERO else value.percent(taxBp)
        val held = if (value.isNegative) Money.ZERO else value.percent(withheldBp)
        return Settlement(value, tax, held, value + tax - held - paid)
    }

    /**
     * By shares that need not be percentages: 2 and 1 means two thirds and one third. The parts always add up to the
     * amount.
     */
    fun split(amount: Money, shares: List<Long>): List<Money>? =
        if (shares.isEmpty() || shares.any { it < 0 } || shares.sum() <= 0) null else amount.split(shares)

    data class Saving(
        /** To be put aside every month, rounded up to a rupee; zero when the goal is reached anyway. */
        val monthly: Money,
        val interest: Money,
        val end: Money,
    )

    /** Monthly savings with interest every month. Null without time left: then only the missing amount itself helps. */
    fun saving(goal: Money, have: Money, months: Int, yearlyBp: Int): Saving? {
        if (months <= 0) return null
        val r = BigDecimal(yearlyBp).divide(BigDecimal(120_000), MathContext.DECIMAL128)
        val f = (BigDecimal.ONE + r).pow(months, MathContext.DECIMAL128)
        val grown = BigDecimal(have.paise).multiply(f)
        val missing = (BigDecimal(goal.paise) - grown).max(BigDecimal.ZERO)
        val factor = if (r.signum() == 0) BigDecimal(months) else (f - BigDecimal.ONE).divide(r, MathContext.DECIMAL128)
        val monthly =
            Money.rupees(
                missing
                    .divide(factor, MathContext.DECIMAL128)
                    .divide(BigDecimal(100), 0, RoundingMode.CEILING)
                    .longValueExact()
            )
        val end =
            Money(
                (grown + BigDecimal(monthly.paise).multiply(factor)).setScale(0, RoundingMode.HALF_UP).longValueExact()
            )
        return Saving(monthly, end - have - monthly * months, end)
    }

    /** Each amount with its own rise. */
    fun raise(amounts: List<Pair<Money, Int>>): Money = amounts.sumMoney { (m, bp) -> m.percent(bp) }
}
