package com.wedledger.core.model

import java.math.BigDecimal
import java.math.BigInteger
import kotlinx.serialization.Serializable

enum class Dimension {
    WEIGHT,
    VOLUME,
    COUNT,
}

/**
 * Units a quantity can be bought or cooked in. Packages (tin, sack, crate…) have no size of their own: a tin of oil and
 * a tin of paneer differ, so [milli] is null and the size comes from the item's pack sizes. Nothing is assumed.
 */
@Serializable
enum class MeasureUnit(val symbol: String, val dimension: Dimension?, val milli: Long?) {
    GRAM("g", Dimension.WEIGHT, 1_000),
    KILOGRAM("kg", Dimension.WEIGHT, 1_000_000),
    QUINTAL("qtl", Dimension.WEIGHT, 100_000_000),
    MILLILITRE("ml", Dimension.VOLUME, 1_000),
    LITRE("L", Dimension.VOLUME, 1_000_000),
    PIECE("pcs", Dimension.COUNT, 1_000),
    DOZEN("dozen", Dimension.COUNT, 12_000),
    PACKET("packet", null, null),
    BOX("box", null, null),
    BAG("bag", null, null),
    SACK("sack", null, null),
    TIN("tin", null, null),
    BOTTLE("bottle", null, null),
    CRATE("crate", null, null),
    CYLINDER("cylinder", null, null),
    CUSTOM("unit", null, null);

    val isPackage
        get() = milli == null

    companion object {
        fun baseOf(d: Dimension) =
            when (d) {
                Dimension.WEIGHT -> KILOGRAM
                Dimension.VOLUME -> LITRE
                Dimension.COUNT -> PIECE
            }
    }
}

/**
 * An exact quantity in thousandths of a gram, millilitre or piece, so 1 kg is 1 000 000. Stock is only ever kept in
 * this form.
 */
@JvmInline
@Serializable
value class Qty(val milli: Long) : Comparable<Qty> {
    override fun compareTo(other: Qty) = milli.compareTo(other.milli)

    operator fun plus(other: Qty) = Qty(Math.addExact(milli, other.milli))

    operator fun minus(other: Qty) = Qty(Math.subtractExact(milli, other.milli))

    operator fun unaryMinus() = Qty(Math.negateExact(milli))

    val isZero
        get() = milli == 0L

    val isPositive
        get() = milli > 0

    val isNegative
        get() = milli < 0

    fun orZeroIfNegative() = if (isNegative) ZERO else this

    fun scale(part: Long, whole: Long): Qty {
        require(whole > 0) { "whole must be positive" }
        return Qty(divideRounded(BigInteger.valueOf(milli) * BigInteger.valueOf(part), BigInteger.valueOf(whole)))
    }

    /** The cost of this much at [rate] for every [perMilli] thousandths, to the nearest paisa. */
    fun costAt(rate: Money, perMilli: Long): Money {
        require(perMilli > 0) { "the size of the unit must be positive" }
        return Money(
            divideRounded(BigInteger.valueOf(milli) * BigInteger.valueOf(rate.paise), BigInteger.valueOf(perMilli))
        )
    }

    /** This quantity counted in units of [perMilli], at most three decimals. */
    fun inUnitsOf(perMilli: Long): BigDecimal =
        BigDecimal(milli).divide(BigDecimal(perMilli), 3, java.math.RoundingMode.HALF_UP).stripTrailingZeros().let {
            if (it.scale() < 0) it.setScale(0) else it
        }

    companion object {
        val ZERO = Qty(0)
        private val NUMBER = Regex("""\d+(\.\d+)?|\.\d+""")

        fun parseNumber(text: String): BigDecimal? =
            text.latinDigits().trim().replace(",", "").let { if (NUMBER.matches(it)) BigDecimal(it) else null }

        /** [amount] × the size of the unit. Null when the size isn't known or the result can't be kept exactly. */
        fun of(amount: BigDecimal, unit: MeasureUnit, packMilli: Long? = null): Qty? {
            val size = unit.milli ?: packMilli ?: return null
            if (size <= 0) return null
            return runCatching { Qty(amount.multiply(BigDecimal(size)).longValueExact()) }.getOrNull()
        }
    }
}

fun Iterable<Qty>.total(): Qty = fold(Qty.ZERO) { a, b -> a + b }

inline fun <T> Iterable<T>.sumQty(quantity: (T) -> Qty): Qty {
    var sum = Qty.ZERO
    for (x in this) sum += quantity(x)
    return sum
}
