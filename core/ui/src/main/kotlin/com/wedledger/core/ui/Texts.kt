package com.wedledger.core.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.designsystem.LocalLang
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/** The texts in the language chosen in the app. Switching replaces only this, so nothing typed or opened is lost. */
val LocalTexts = staticCompositionLocalOf<Resources> { error("no texts") }

fun Context.texts(lang: Lang): Resources =
    createConfigurationContext(Configuration(resources.configuration).apply { setLocale(lang.locale) }).resources

val Lang.locale: Locale
    get() = if (this == Lang.HI) Locale.forLanguageTag("hi-IN") else Locale.forLanguageTag("en-IN")

@Composable @ReadOnlyComposable fun t(@StringRes id: Int): String = LocalTexts.current.getString(id)

@Composable @ReadOnlyComposable fun t(@StringRes id: Int, vararg args: Any): String = LocalTexts.current.say(id, *args)

/** "%1$d guest|%1$d guests": the first form is for one, the second for all other numbers. */
fun Resources.say(@StringRes id: Int, vararg args: Any): String {
    val s = getString(id)
    val f = if ('|' in s) s.split('|')[if ((args.firstOrNull() as? Number)?.toLong() == 1L) 0 else 1] else s
    return String.format(Locale.ROOT, f, *args)
}

@Composable @ReadOnlyComposable private fun lang() = LocalLang.current

@Composable @ReadOnlyComposable fun day(d: LocalDate?): String = Format.date(d, lang())

@Composable @ReadOnlyComposable fun dayMonth(d: LocalDate?): String = Format.dayMonth(d, lang())

@Composable @ReadOnlyComposable fun range(a: LocalDate?, b: LocalDate?): String = Format.range(a, b, lang())

@Composable @ReadOnlyComposable fun clock(c: LocalTime?): String = Format.time(c, lang())

@Composable @ReadOnlyComposable fun qty(q: Qty?, d: Dimension): String = Format.qty(q, d, lang())

@Composable @ReadOnlyComposable fun unit(u: MeasureUnit): String = Format.unit(u, lang())

fun rs(m: Money?, plus: Boolean = false): String = Format.money(m, plus)

/** A rate, as exact as it was entered: 18%, 12.5%. */
fun pct(bp: Int?): String = Format.percent(bp)

/** How much of something is used or done: whole percents, and never 100% before it really is. */
fun share(bp: Int?): String =
    if (bp == null) Format.UNKNOWN else "${if (bp in 9_950..9_999) 99 else Math.floorDiv(bp + 50, 100)}%"

/** An average, to the rupee: its paise mean nothing. */
fun about(m: Money?): String = rs(m?.let { Money.rupees(it.share(1, 100).paise) })

private fun pick(l: Lang, en: String, hi: String) = if (l == Lang.HI && hi.isNotBlank()) hi else en

@Composable
@ReadOnlyComposable
fun Category?.label(): String = this?.let { pick(lang(), it.name, it.nameHi) } ?: Format.UNKNOWN

@Composable
@ReadOnlyComposable
fun Ceremony?.label(): String = this?.let { pick(lang(), it.name, it.nameHi) } ?: t(R.string.whole_wedding)

@Composable
@ReadOnlyComposable
fun GroceryItem?.label(): String = this?.let { pick(lang(), it.name, it.nameHi) } ?: Format.UNKNOWN

@Composable
@ReadOnlyComposable
fun GroceryGroup?.label(): String = this?.let { pick(lang(), it.name, it.nameHi) } ?: Format.UNKNOWN

@Composable
@ReadOnlyComposable
fun Store?.label(): String = this?.let { pick(lang(), it.name, it.nameHi) } ?: Format.UNKNOWN

@Composable @ReadOnlyComposable fun Dish.label(): String = pick(lang(), name, nameHi)

@Composable
@ReadOnlyComposable
fun Side.label(): String =
    t(
        when (this) {
            Side.GROOM -> R.string.grooms_side
            Side.BRIDE -> R.string.brides_side
            Side.SHARED -> R.string.both_sides
            Side.OWN -> R.string.own_wedding
        }
    )

@Composable
@ReadOnlyComposable
fun Method.label(): String =
    t(
        when (this) {
            Method.UPI -> R.string.upi
            Method.BANK -> R.string.bank_transfer
            Method.CASH -> R.string.cash
            Method.CHEQUE -> R.string.cheque
            Method.DRAFT -> R.string.demand_draft
            Method.CARD -> R.string.card
            Method.OTHER -> R.string.other
        }
    )

/** Why something couldn't be saved, as a sentence that says what to do about it. */
@Composable
@ReadOnlyComposable
fun Issue.sentence(): String =
    t(
        when (problem) {
            Problem.REQUIRED -> R.string.err_required
            Problem.NOT_A_NUMBER -> R.string.err_not_a_number
            Problem.NOT_POSITIVE -> R.string.err_not_positive
            Problem.TOO_LARGE -> R.string.err_too_large
            Problem.DATE_ORDER -> R.string.err_date_order
            Problem.PIN_WEAK -> R.string.err_pin_weak
            Problem.PIN_MISMATCH -> R.string.err_pin_mismatch
            Problem.DUPLICATE -> R.string.err_duplicate
            Problem.NOT_FOUND -> R.string.err_not_found
            Problem.OTHER_WEDDING -> R.string.err_other_wedding
            Problem.WEDDING_LOCKED -> R.string.err_wedding_locked
            Problem.CATEGORY_LOCKED -> R.string.err_category_locked
            Problem.PERIOD_LOCKED -> R.string.err_period_locked
            Problem.ALREADY_RECORDED -> R.string.err_already_recorded
            Problem.ALREADY_REVERSED -> R.string.err_already_reversed
            Problem.MORE_THAN_DUE -> R.string.err_more_than_due
            Problem.MORE_THAN_UNALLOCATED -> R.string.err_more_than_unallocated
            Problem.MORE_THAN_HELD -> R.string.err_more_than_held
            Problem.MORE_THAN_AVAILABLE -> R.string.err_more_than_available
            Problem.MORE_THAN_BOUGHT -> R.string.err_more_than_bought
            Problem.MORE_THAN_RECEIVED -> R.string.err_more_than_received
            Problem.MORE_THAN_PLEDGED -> R.string.err_more_than_due
            Problem.SPLIT_MISMATCH -> R.string.err_split_mismatch
            Problem.TOTAL_MISMATCH -> R.string.err_total_mismatch
            Problem.PACK_SIZE_UNKNOWN -> R.string.err_pack_size
            Problem.WRONG_UNIT -> R.string.err_wrong_unit
            Problem.INCLUDED_IN_CONTRACT -> R.string.err_in_contract
            Problem.STILL_IN_USE -> R.string.err_still_in_use
            Problem.FAILED -> R.string.err_failed
        }
    ) + if (detail.isBlank()) "" else " ($detail)"
