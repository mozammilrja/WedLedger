package com.wedledger.core.model

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import kotlinx.serialization.Serializable

/**
 * An exact amount of rupees in whole paise. Arithmetic stops with an error on overflow; it never gives a wrong amount.
 */
@JvmInline
@Serializable
value class Money(val paise: Long) : Comparable<Money> {
    override fun compareTo(other: Money) = paise.compareTo(other.paise)

    operator fun plus(other: Money) = Money(Math.addExact(paise, other.paise))

    operator fun minus(other: Money) = Money(Math.subtractExact(paise, other.paise))

    operator fun unaryMinus() = Money(Math.negateExact(paise))

    operator fun times(count: Long) = Money(Math.multiplyExact(paise, count))

    operator fun times(count: Int) = times(count.toLong())

    val isZero
        get() = paise == 0L

    val isPositive
        get() = paise > 0

    val isNegative
        get() = paise < 0

    fun orZeroIfNegative() = if (isNegative) ZERO else this

    /** This × [part] ÷ [whole], to the nearest paisa; exactly half goes away from zero. */
    fun share(part: Long, whole: Long): Money {
        require(whole > 0) { "whole must be positive" }
        return Money(divideRounded(BigInteger.valueOf(paise) * BigInteger.valueOf(part), BigInteger.valueOf(whole)))
    }

    /** [basisPoints] hundredths of a percent: 1800 is 18 %. */
    fun percent(basisPoints: Int) = share(basisPoints.toLong(), 10_000)

    /** The tax contained in an amount that already includes it. */
    fun taxInside(basisPoints: Int) = share(basisPoints.toLong(), 10_000L + basisPoints)

    /** This amount per one of [count], to the nearest paisa; null when there is nobody to divide by. */
    fun per(count: Long): Money? = if (count > 0) share(1, count) else null

    /**
     * Divides the amount by [weights]. The parts always add up to exactly this amount: left-over paise go to the
     * largest remainders.
     */
    fun split(weights: List<Long>): List<Money> {
        require(weights.isNotEmpty() && weights.all { it >= 0 } && weights.any { it > 0 }) {
            "at least one positive weight is needed"
        }
        val whole = weights.fold(BigInteger.ZERO) { a, w -> a + BigInteger.valueOf(w) }
        val exact = weights.map { (BigInteger.valueOf(paise) * BigInteger.valueOf(it)).divideAndRemainder(whole) }
        val parts = exact.map { it[0].longValueExact() }.toLongArray()
        var left = paise - parts.sum()
        val step = if (left < 0) -1L else 1L
        for (i in weights.indices.sortedByDescending { exact[it][1].abs() }) {
            if (left == 0L) break
            parts[i] += step
            left -= step
        }
        return parts.map(::Money)
    }

    /** How much of [whole] this is, in basis points; null when there is no whole to compare with. */
    fun basisPointsOf(whole: Money): Int? =
        if (whole.paise <= 0) null
        else
            divideRounded(BigInteger.valueOf(paise) * BigInteger.valueOf(10_000), BigInteger.valueOf(whole.paise))
                .coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
                .toInt()

    fun toDecimal(): BigDecimal = BigDecimal.valueOf(paise, 2)

    companion object {
        val ZERO = Money(0)
        /**
         * Ten thousand crore rupees: more than any wedding, far below where adding up thousands of entries could
         * overflow.
         */
        val MAX_ENTRY = rupees(100_000_000_000)

        fun rupees(rupees: Long) = Money(Math.multiplyExact(rupees, 100L))

        fun of(rupees: BigDecimal) = Money(rupees.setScale(2, RoundingMode.HALF_UP).unscaledValue().longValueExact())

        private val AMOUNT = Regex("""\d+(\.\d{1,2})?|\.\d{1,2}""")

        /**
         * Reads what a person types or a bill shows: "₹1,20,000", "Rs. 450.50", "१,२०,०००/-". Null when it isn't
         * clearly one amount.
         */
        fun parse(text: String): Money? {
            val t =
                text
                    .latinDigits()
                    .trim()
                    .removePrefix("₹")
                    .replace(Regex("^(rs\\.?|inr|रु\\.?)", RegexOption.IGNORE_CASE), "")
                    .removeSuffix("/-")
                    .replace(",", "")
                    .replace(" ", "")
            if (!AMOUNT.matches(t)) return null
            return runCatching { of(BigDecimal(t)) }.getOrNull()
        }
    }
}

internal fun divideRounded(a: BigInteger, b: BigInteger): Long =
    BigDecimal(a).divide(BigDecimal(b), 0, RoundingMode.HALF_UP).toBigIntegerExact().longValueExact()

/** Devanagari digits as 0–9, so amounts can be typed or read in either script. */
fun String.latinDigits(): String =
    if (none { it in '०'..'९' }) this else map { if (it in '०'..'९') '0' + (it - '०') else it }.joinToString("")

fun Iterable<Money>.total(): Money = fold(Money.ZERO) { a, b -> a + b }

inline fun <T> Iterable<T>.sumMoney(amount: (T) -> Money): Money {
    var sum = Money.ZERO
    for (x in this) sum += amount(x)
    return sum
}

val Long.rupees
    get() = Money.rupees(this)
val Int.rupees
    get() = Money.rupees(toLong())
