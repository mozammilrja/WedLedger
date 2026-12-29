package com.wedledger.core.finance

import com.wedledger.core.model.Jewellery
import com.wedledger.core.model.MakingMode
import com.wedledger.core.model.Metal
import com.wedledger.core.model.Money
import java.math.BigDecimal

/** A jeweller's bill, part by part, so it can be laid next to the printed one. */
data class JewelPrice(
    val metal: Money,
    val wastage: Money,
    val making: Money,
    val stones: Money,
    val hallmark: Money,
    val discount: Money,
    val tax: Money,
) {
    val beforeTax
        get() = metal + wastage + making + stones + hallmark - discount

    val total
        get() = beforeTax + tax
}

/** Weights are whole milligrams and prices whole paise; every step is rounded once, the way a bill is. */
object JewelMath {
    /** Purity in parts per thousand as it is stamped, with the carats people say. */
    val GOLD = listOf(999 to "24K", 958 to "23K", 916 to "22K", 750 to "18K", 585 to "14K")
    val SILVER = listOf(999 to "999", 925 to "925")

    fun purities(m: Metal) =
        when (m) {
            Metal.GOLD -> GOLD
            Metal.SILVER -> SILVER
            Metal.PLATINUM -> listOf(950 to "Pt 950")
            else -> emptyList()
        }

    fun carat(m: Metal, fineness: Int?) = purities(m).find { it.first == fineness }?.second

    /** Grams as they are typed, to the milligram. Null when they can't be read or are finer than that. */
    fun milligrams(grams: BigDecimal?): Long? =
        grams?.takeIf { it.signum() >= 0 }?.let { runCatching { it.movePointRight(3).longValueExact() }.getOrNull() }

    /**
     * The price of the same metal in another purity, going by the pure part alone. Jewellers may ask something else, so
     * it is only a first guess.
     */
    fun convert(perGram: Money, from: Int, to: Int): Money {
        require(from > 0)
        return perGram.share(to.toLong(), from.toLong())
    }

    fun price(
        netMg: Long,
        perGram: Money,
        mode: MakingMode,
        making: Long,
        wastageBp: Int = 0,
        stones: Money = Money.ZERO,
        hallmark: Money = Money.ZERO,
        discount: Money = Money.ZERO,
        taxBp: Int = 300,
    ): JewelPrice {
        require(netMg >= 0 && making >= 0 && wastageBp >= 0 && taxBp >= 0) { "no negative parts" }
        val metal = perGram.share(netMg, 1_000)
        val work =
            when (mode) {
                MakingMode.PER_GRAM -> Money(making).share(netMg, 1_000)
                MakingMode.PERCENT -> metal.percent(Math.toIntExact(making))
                MakingMode.FLAT -> Money(making)
            }
        val p = JewelPrice(metal, metal.percent(wastageBp), work, stones, hallmark, discount, Money.ZERO)
        return p.copy(tax = p.beforeTax.orZeroIfNegative().percent(taxBp))
    }

    /** Null while the price per gram isn't known. */
    fun price(j: Jewellery): JewelPrice? =
        j.ratePerGram?.let {
            price(j.netMg, it, j.makingMode, j.making, j.wastageBp, j.stones, j.hallmarkFee, j.discount, j.taxBp)
        }

    /** The making charge as a share of the metal, so jewellers who ask per gram, by percent or flat can be compared. */
    fun makingBp(j: Jewellery): Int? = price(j)?.let { p -> (p.making + p.wastage).basisPointsOf(p.metal) }
}
