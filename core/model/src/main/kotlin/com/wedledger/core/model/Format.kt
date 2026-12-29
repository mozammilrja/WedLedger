package com.wedledger.core.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalTime

enum class Lang {
    EN,
    HI,
}

/**
 * Amounts, quantities and dates as the app shows them: Indian digit grouping, 0–9 in both languages, and "—" for what
 * isn't known.
 */
object Format {
    const val UNKNOWN = "—"

    /** 1234567 → 12,34,567 */
    fun group(n: Long): String {
        val digits = n.toString().removePrefix("-")
        val head = digits.dropLast(3)
        val grouped =
            if (head.isEmpty()) digits
            else head.reversed().chunked(2).joinToString(",").reversed() + "," + digits.takeLast(3)
        return if (n < 0) "-$grouped" else grouped
    }

    /** ₹9,75,000 · -₹1,50,000 · ₹84.50; an unknown amount is never shown as zero. */
    fun money(m: Money?, plus: Boolean = false): String {
        if (m == null) return UNKNOWN
        val sign = if (m.isNegative) "-" else if (plus && m.isPositive) "+" else ""
        val abs = BigDecimal.valueOf(m.paise, 2).abs()
        val paise = abs.remainder(BigDecimal.ONE).movePointRight(2).toInt()
        return sign +
            "₹" +
            group(abs.toBigInteger().toLong()) +
            if (paise == 0) "" else "." + paise.toString().padStart(2, '0')
    }

    /** ₹20K · ₹1.5L · ₹2Cr for narrow places. Rounded, so never for a figure someone has to pay. */
    fun compact(m: Money?, plus: Boolean = false): String {
        if (m == null) return UNKNOWN
        val sign = if (m.isNegative) "-" else if (plus && m.isPositive) "+" else ""
        val r = BigDecimal.valueOf(m.paise, 2).abs()
        fun cut(unit: Long, suffix: String) =
            r.divide(BigDecimal(unit), 1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + suffix
        return sign +
            "₹" +
            when {
                r >= BigDecimal(10_000_000) -> cut(10_000_000, "Cr")
                r >= BigDecimal(100_000) -> cut(100_000, "L")
                r >= BigDecimal(1_000) -> cut(1_000, "K")
                else -> r.setScale(0, RoundingMode.HALF_UP).toPlainString()
            }
    }

    /** 6500 → 65% · 1250 → 12.5% */
    fun percent(basisPoints: Int?): String =
        if (basisPoints == null) UNKNOWN
        else
            BigDecimal(basisPoints)
                .movePointLeft(2)
                .setScale(1, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString() + "%"

    private val UNITS_HI =
        mapOf(
            "g" to "ग्राम",
            "kg" to "किग्रा",
            "qtl" to "क्विंटल",
            "ml" to "मिली",
            "L" to "लीटर",
            "pcs" to "नग",
            "dozen" to "दर्जन",
            "packet" to "पैकेट",
            "box" to "डिब्बा",
            "bag" to "थैला",
            "sack" to "बोरी",
            "tin" to "टिन",
            "bottle" to "बोतल",
            "crate" to "क्रेट",
            "cylinder" to "सिलेंडर",
            "unit" to "इकाई",
        )

    fun unit(u: MeasureUnit, lang: Lang = Lang.EN): String =
        if (lang == Lang.HI) UNITS_HI.getValue(u.symbol) else u.symbol

    /** 58 kg · 450 g · 92 L · 960 pcs, whichever unit suits the size. */
    fun qty(q: Qty?, d: Dimension, lang: Lang = Lang.EN): String {
        if (q == null) return UNKNOWN
        val large = MeasureUnit.baseOf(d)
        val small =
            when (d) {
                Dimension.WEIGHT -> MeasureUnit.GRAM
                Dimension.VOLUME -> MeasureUnit.MILLILITRE
                Dimension.COUNT -> MeasureUnit.PIECE
            }
        val u = if (q.isZero || Math.abs(q.milli) >= large.milli!!) large else small
        return number(q.inUnitsOf(u.milli!!)) + " " + unit(u, lang)
    }

    fun number(n: BigDecimal): String {
        val s = n.stripTrailingZeros().toPlainString()
        val whole = s.substringBefore('.').removePrefix("-")
        val rest = s.substringAfter('.', "")
        return (if (s.startsWith("-")) "-" else "") + group(whole.toLong()) + if (rest.isEmpty()) "" else ".$rest"
    }

    private val EN = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val HI =
        listOf(
            "जनवरी",
            "फ़रवरी",
            "मार्च",
            "अप्रैल",
            "मई",
            "जून",
            "जुलाई",
            "अगस्त",
            "सितंबर",
            "अक्टूबर",
            "नवंबर",
            "दिसंबर",
        )
    private val LONG =
        listOf(
            "January",
            "February",
            "March",
            "April",
            "May",
            "June",
            "July",
            "August",
            "September",
            "October",
            "November",
            "December",
        )

    fun monthLong(m: Int, lang: Lang) = (if (lang == Lang.HI) HI else LONG)[m - 1]

    fun month(m: Int, lang: Lang) = (if (lang == Lang.HI) HI else EN)[m - 1]

    /** 28 Dec 2026 · 28 दिसंबर 2026 */
    fun date(d: LocalDate?, lang: Lang = Lang.EN): String =
        if (d == null) UNKNOWN else "${d.dayOfMonth} ${month(d.monthValue, lang)} ${d.year}"

    /** 18 Nov. Where a row is set in small capitals it becomes 18 NOV by itself. */
    fun dayMonth(d: LocalDate?, lang: Lang = Lang.EN): String =
        if (d == null) UNKNOWN else "%02d %s".format(java.util.Locale.ROOT, d.dayOfMonth, month(d.monthValue, lang))

    /** 12–14 DEC 2027, or both months when they differ. */
    fun range(from: LocalDate?, to: LocalDate?, lang: Lang = Lang.EN): String {
        if (from == null) return UNKNOWN
        fun m(d: LocalDate) = month(d.monthValue, lang).uppercase(java.util.Locale.ROOT)
        return when {
            to == null || to == from -> "${from.dayOfMonth} ${m(from)} ${from.year}"
            to.year != from.year -> "${from.dayOfMonth} ${m(from)} ${from.year} – ${to.dayOfMonth} ${m(to)} ${to.year}"
            to.month != from.month -> "${from.dayOfMonth} ${m(from)} – ${to.dayOfMonth} ${m(to)} ${to.year}"
            else -> "${from.dayOfMonth}–${to.dayOfMonth} ${m(to)} ${to.year}"
        }
    }

    /** 7:30 PM · शाम 7:30 */
    fun time(t: LocalTime?, lang: Lang = Lang.EN): String {
        if (t == null) return UNKNOWN
        val h = (t.hour % 12).let { if (it == 0) 12 else it }
        val clock = "$h:${t.minute.toString().padStart(2, '0')}"
        if (lang == Lang.EN) return clock + if (t.hour < 12) " AM" else " PM"
        return when (t.hour) {
            in 4..11 -> "सुबह "
            in 12..15 -> "दोपहर "
            in 16..19 -> "शाम "
            else -> "रात "
        } + clock
    }
}
