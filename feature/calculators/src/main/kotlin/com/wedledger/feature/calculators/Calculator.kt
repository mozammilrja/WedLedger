package com.wedledger.feature.calculators

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import java.math.BigDecimal

internal enum class Kind {
    MONEY,
    COUNT,
    NUMBER,
    PERCENT,
    CHOICE,
}

/**
 * One thing a calculator asks. [start] is a common value to begin with, never a hidden one: it stands in the field and
 * can be changed.
 */
internal class Ask(
    val key: String,
    @StringRes val label: Int,
    val kind: Kind,
    val start: String = "",
    val after: String? = null,
    val options: List<Pair<String, Int>> = emptyList(),
)

internal class Out(val label: String, val value: String, val sub: String? = null, val tone: Tone = Tone.PLAIN)

internal class Answer(
    val value: String,
    val note: String,
    val rows: List<Out>,
    val amount: Money? = null,
    val unit: String? = null,
    val tone: Tone = Tone.PLAIN,
)

/**
 * What was typed. An empty field counts as zero. Something unreadable is named, and then nothing is calculated, because
 * a result made of half the inputs would be wrong.
 */
internal class Typed(private val f: Form) {
    val wrong = LinkedHashSet<String>()

    private fun <T> read(k: String, empty: T, value: () -> T?): T =
        if (f[k].isBlank()) empty
        else
            value()
                ?: run {
                    wrong += k
                    empty
                }

    fun money(k: String): Money = read(k, Money.ZERO) { f.money(k) }

    fun count(k: String): Long = read(k, 0L) { f.int(k)?.takeIf { it >= 0 }?.toLong() }

    fun number(k: String): BigDecimal = read(k, BigDecimal.ZERO) { f.number(k) }

    fun bp(k: String): Int = read(k, 0) { f.bp(k)?.takeIf { it in 0..100_000 } }

    fun choice(k: String) = f[k]
}

/** The texts of the chosen language, also outside of drawing. */
internal class Words(private val r: Resources, val lang: Lang) {
    operator fun invoke(@StringRes id: Int, vararg a: Any): String = if (a.isEmpty()) r.getString(id) else r.say(id, *a)
}

/**
 * Every calculator, also those the designs have no page of their own for. Their saved results find the way back by this
 * name.
 */
internal enum class Tool(val scr: Scr, val arg: String?, @StringRes val title: Int, val icon: String) {
    BUDGET(Scr.S236, null, R.string.wedding_budget_calculator, Sym.Savings),
    PER_GUEST(Scr.S237, null, R.string.per_guest_wedding_cost_calculator, Sym.Group),
    PLATE(Scr.S238, null, R.string.catering_per_plate_calculator, Sym.Restaurant),
    FOOD(Scr.S239, null, R.string.food_quantity_calculator, Sym.Scale),
    GROCERY(Scr.S240, null, R.string.grocery_quantity_calculator, Sym.ShoppingBasket),
    GOLD(Scr.S241, null, R.string.gold_price_calculator, Sym.Diamond),
    SILVER(Scr.S241, "silver", R.string.silver_price_calculator, Sym.Diamond),
    JEWEL_TAX(Scr.S242, null, R.string.jewellery_gst_and_hallmark_calculator, Sym.Verified),
    GST(Scr.S236, "x:gst", R.string.gst_calculator, Sym.Receipt),
    DISCOUNT(Scr.S236, "x:discount", R.string.discount_calculator, Sym.Percent),
    SETTLE(Scr.S236, "x:settle", R.string.vendor_settlement_calculator, Sym.Handshake),
    SPLIT(Scr.S236, "x:split", R.string.family_split_calculator, Sym.CallSplit),
    VENUE(Scr.S243, null, R.string.venue_rental_and_corkage_calculator, Sym.Apartment),
    DRINKS(Scr.S244, null, R.string.beverage_calculator, Sym.LocalBar),
    TENT(Scr.S245, null, R.string.tent_lighting_and_generator_calculator, Sym.Bolt),
    FLOWERS(Scr.S246, null, R.string.floral_and_stage_decor_calculator, Sym.LocalFlorist),
    PHOTO(Scr.S247, null, R.string.photography_and_album_package_calculator, Sym.PhotoCamera),
    CARDS(Scr.S248, null, R.string.invitation_card_and_postage_calculator, Sym.Mail),
    FAVOURS(Scr.S249, null, R.string.return_gift_and_sweet_box_calculator, Sym.Redeem),
    GIFTS(Scr.S236, "x:gifts", R.string.gift_budget_calculator, Sym.CardGiftcard),
    FLEET(Scr.S250, null, R.string.travel_fleet_and_fuel_calculator, Sym.DirectionsCar),
    FUEL(Scr.S236, "x:fuel", R.string.fuel_calculator, Sym.LocalGasStation),
    HOTEL(Scr.S251, null, R.string.hotel_room_and_tariff_calculator, Sym.Hotel),
    RESERVE(Scr.S252, null, R.string.contingency_and_buffer_calculator, Sym.Shield),
    RISE(Scr.S253, null, R.string.inflation_and_price_hike_calculator, Sym.TrendingUp),
    LOAN(Scr.S254, null, R.string.emi_and_wedding_loan_calculator, Sym.Calculate),
    SAVING(Scr.S255, null, R.string.savings_goal_and_deposit_planner, Sym.TaskAlt),
}

internal const val SAVED = "calc"

/** Where a saved calculation is opened again. */
internal fun RegisterLine.tool() = Tool.entries.find { it.name == extra } ?: Tool.BUDGET

internal fun RegisterLine.at() = tool().let { it.scr to "d:$id" }

private fun fields(text: String) =
    text.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }

/**
 * The page all calculators share: the result on top, what goes into it below, and two things to do with it: copy it, or
 * keep it as a draft. A result is never posted as an expense from here. [known] fills in what the wedding's own books
 * say already.
 */
@Composable
internal fun Calculator(
    tool: Tool,
    asks: List<Ask>,
    arg: String?,
    known: Map<String, String> = emptyMap(),
    hint: String? = null,
    label: String = t(tool.title),
    action: (@Composable (Answer) -> Unit)? = null,
    more: (PageScope.(Form, Answer?) -> Unit)? = null,
    work: Typed.(Words) -> Answer,
) {
    val m = model()
    val a = LocalActions.current
    val shell = LocalShell.current
    val p = plans()
    val b = books()
    val saved = arg?.takeIf { it.startsWith("d:") }?.drop(2)
    if (saved != null && p == null) return Loading(tool.scr)
    val old = p?.line(saved)
    val f =
        rememberForm("${tool.name}${old?.id}") {
            asks.associate { it.key to it.start } +
                known.filterValues { it.isNotBlank() } +
                (old?.detail?.let(::fields) ?: emptyMap())
        }
    val words = Words(LocalTexts.current, LocalLang.current)
    var keep by rememberSaveable { mutableStateOf(false) }
    val typed = Typed(f)
    val r =
        try {
            typed.work(words).takeIf { typed.wrong.isEmpty() }
        } catch (e: ArithmeticException) {
            null
        }
    f.issues = typed.wrong.map { Issue(Problem.NOT_A_NUMBER, it) }
    val copied = t(R.string.copied)
    fun text() =
        r?.let { x ->
                (listOf(label, x.value + (x.unit?.let { " $it" } ?: ""), x.note) +
                        x.rows.map { it.label + ": " + it.value })
                    .joinToString("\n")
            }
            .orEmpty()
    Page(
        tool.scr,
        bottom = {
            ButtonPair(
                {
                    MainButton(
                        t(R.string.copy_result),
                        {
                            a.copy(text())
                            shell.say(copied)
                        },
                        it,
                        Sym.ContentCopy,
                        Kind_.OUTLINE,
                        r != null,
                    )
                },
                {
                    MainButton(
                        t(R.string.keep_as_draft),
                        { keep = true },
                        it,
                        Sym.BookmarkAdded,
                        Kind_.DARK,
                        r != null && b != null,
                    )
                },
            )
        },
    ) {
        block {
            Figure(
                label,
                r?.value ?: "—",
                r?.note ?: t(if (typed.wrong.isEmpty()) R.string.numbers_too_large else R.string.check_marked_fields),
                unit = r?.unit,
                tone = r?.tone ?: Tone.PLAIN,
            )
        }
        if (r != null && r.rows.isNotEmpty())
            block {
                Rows(
                    *r.rows
                        .map { o -> @Composable { Line(o.label, o.sub, value = o.value, valueTone = o.tone) } }
                        .toTypedArray()
                )
            }
        block {
            Panel(gap = 12.dp) {
                Caps(t(R.string.your_figures))
                val rows = ArrayList<List<Ask>>()
                var i = 0
                while (i < asks.size) {
                    val x = asks[i]
                    val y = asks.getOrNull(i + 1)
                    if (x.kind != Kind.CHOICE && y != null && y.kind != Kind.CHOICE) {
                        rows += listOf(x, y)
                        i += 2
                    } else {
                        rows += listOf(x)
                        i++
                    }
                }
                for (row in rows) if (row.size == 1 && row[0].kind == Kind.CHOICE) {
                    val x = row[0]
                    Chips { x.options.forEach { (k, n) -> Chip(t(n), f[x.key] == k, { f[x.key] = k }) } }
                } else
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.Bottom,
                    ) {
                        row.forEach { x -> f.One(x, Modifier.weight(1f)) }
                    }
                if (hint != null) Txt(hint, Wl.type.label, Wl.color.soft)
            }
        }
        if (r != null && action != null) block { action(r) }
        more?.invoke(this, f, r)
        block { Note(t(R.string.calculators_post_nothing), Sym.Info) }
    }
    if (keep && r != null) {
        val g = rememberForm("keep") { mapOf("name" to (old?.title ?: label)) }
        val done = t(R.string.saved)
        Sheet(t(R.string.keep_as_draft), { keep = false }) {
            ClosedNote()
            g.Text("name", t(R.string.name), last = true)
            g.OtherIssues("name")
            MainButton(
                t(R.string.save),
                {
                    m.send(
                        g,
                        {
                            shell.say(done)
                            keep = false
                        },
                    ) { w, op ->
                        m.registry.save(
                            w,
                            op,
                            (old ?: RegisterLine(newId(), w, b!!.wedding.mode.defaultSide, SAVED, "")).copy(
                                title = g["name"].trim(),
                                detail = asks.joinToString("\n") { "${it.key}=${f[it.key]}" },
                                extra = tool.name,
                                amount = r.amount?.takeIf { !it.isNegative },
                                measure = r.value + (r.unit?.let { " $it" } ?: ""),
                                date = b!!.today,
                            ),
                        )
                    }
                },
                icon = Sym.Check,
                kind = Kind_.DARK,
                busy = m.busy,
            )
        }
    }
}

private typealias Kind_ = com.wedledger.core.designsystem.Kind

@Composable
private fun Form.One(x: Ask, modifier: Modifier) =
    when (x.kind) {
        Kind.MONEY -> MoneyBox(x.key, t(x.label), modifier)
        Kind.COUNT -> NumberBox(x.key, t(x.label), modifier, after = x.after)
        Kind.NUMBER -> NumberBox(x.key, t(x.label), modifier, after = x.after, decimal = true)
        Kind.PERCENT -> NumberBox(x.key, t(x.label), modifier, after = "%", decimal = true)
        Kind.CHOICE -> Unit
    }
