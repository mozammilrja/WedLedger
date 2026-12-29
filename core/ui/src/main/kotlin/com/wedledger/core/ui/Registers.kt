package com.wedledger.core.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.wedledger.core.data.Catalogue
import com.wedledger.core.data.NewExpense
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*

/** What a column of a list is called in this list. Columns that aren't named aren't asked for. */
data class Field(val what: What, @StringRes val label: Int, val needed: Boolean = false) {
    enum class What {
        TITLE,
        DETAIL,
        EXTRA,
        PERSON,
        PHONE,
        CEREMONY,
        VENDOR,
        HOUSEHOLD,
        DATE,
        TIME,
        COUNT,
        TARGET,
        MEASURE,
        AMOUNT,
    }
}

/** A state a line can be in, such as "issued" or "waiting". [ends] means nothing is left to do. */
data class ListState(val key: String, @StringRes val label: Int, val tone: Tone, val ends: Boolean = false)

/**
 * One kind of list: its name in the database, what is asked for, which states there are, and in which category its
 * costs belong. The list's meaning is here once; the screens only say how they show it.
 */
class ListSpec(
    val name: String,
    @StringRes val add: Int,
    val fields: List<Field>,
    val states: List<ListState> = emptyList(),
    val ticks: Boolean = false,
    val category: String? = null,
) {
    fun state(l: RegisterLine) = states.find { it.key == l.state } ?: states.firstOrNull()

    fun isDone(l: RegisterLine) = if (states.isEmpty()) l.done else state(l)?.ends == true
}

fun field(what: Field.What, @StringRes label: Int, needed: Boolean = false) = Field(what, label, needed)

/** Everything said under a line's title, in the order of the list's own columns. */
@Composable
fun ListSpec.about(
    l: RegisterLine,
    /** Already said elsewhere on the line. */
    without: Set<Field.What> = emptySet(),
): String {
    val b = books()
    val g = guests()
    return fields
        .filter { it.what !in without }
        .mapNotNull { f ->
            when (f.what) {
                Field.What.TITLE,
                Field.What.AMOUNT,
                Field.What.TARGET -> null
                Field.What.DETAIL -> l.detail
                Field.What.EXTRA -> l.extra
                Field.What.PERSON -> l.person
                Field.What.PHONE -> l.phone
                Field.What.CEREMONY -> l.ceremonyId?.let { b?.ceremony(it).label() }
                Field.What.VENDOR -> b?.vendor(l.vendorId)?.name
                Field.What.HOUSEHOLD -> g?.household(l.householdId)?.name
                Field.What.DATE -> l.date?.let { dayMonth(it) }
                Field.What.TIME -> l.time?.let { clock(it) }
                Field.What.COUNT -> l.count?.let { c -> t(f.label) + " " + c + (l.target?.let { " / $it" } ?: "") }
                Field.What.MEASURE -> l.measure
            }
        }
        .filter { !it.isNullOrBlank() }
        .joinToString(" · ")
}

@Composable
fun RegisterRow(spec: ListSpec, l: RegisterLine, m: ScreenModel, onOpen: () -> Unit) {
    val s = spec.state(l)
    val sub = spec.about(l)
    if (spec.ticks)
        CheckLine(
            l.title,
            l.done,
            { on -> m.send { w, op -> m.registry.save(w, op, l.copy(done = on)) } },
            sub,
            onOpen = onOpen,
        )
    else
        Line(
            l.title,
            sub,
            value = l.amount?.let { rs(it) },
            tag = s?.let { t(it.label) },
            tagTone = s?.tone ?: Tone.SOFT,
            onClick = onOpen,
        )
}

/**
 * A list as a whole: its lines, a way to add one, and the sheet to change one. [preset] fills in what is known, such as
 * the ceremony.
 */
@Composable
fun rememberRegister(
    spec: ListSpec,
    m: ScreenModel,
    /** The category of a line's cost, where the lines of one list differ. */
    category: (RegisterLine) -> String? = { spec.category },
    preset: (RegisterLine) -> RegisterLine = { it },
): RegisterEditor {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val b = books()
    val p = plans()
    val e = remember2(spec) { RegisterEditor { open = it } }
    if (open != null && b != null) {
        val old = p?.line(open)
        val l = old ?: preset(RegisterLine(open!!, b.wedding.id, b.wedding.mode.defaultSide, spec.name, ""))
        EditSheet(spec, l, old == null, m, category(l)) { open = null }
    }
    return e
}

@Composable private fun <T> remember2(k: Any?, f: () -> T): T = androidx.compose.runtime.remember(k) { f() }

class RegisterEditor internal constructor(private val show: (String) -> Unit) {
    fun add() = show(newId())

    fun open(l: RegisterLine) = show(l.id)
}

@Composable
private fun EditSheet(
    spec: ListSpec,
    l: RegisterLine,
    isNew: Boolean,
    m: ScreenModel,
    category: String?,
    onClose: () -> Unit,
) {
    val b = books() ?: return
    val g = guests()
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    var post by rememberSaveable { mutableStateOf(false) }
    val f =
        rememberForm(l.id) {
            mapOf(
                "title" to l.title,
                "detail" to l.detail,
                "extra" to l.extra,
                "person" to l.person,
                "phone" to l.phone,
                "ceremony" to l.ceremonyId.orEmpty(),
                "vendor" to l.vendorId.orEmpty(),
                "household" to l.householdId.orEmpty(),
                "date" to (l.date?.toString() ?: ""),
                "time" to (l.time?.toString() ?: ""),
                "count" to (l.count?.toString() ?: ""),
                "target" to (l.target?.toString() ?: ""),
                "measure" to l.measure,
                "amount" to Form.text(l.amount),
                "state" to l.state.ifBlank { spec.states.firstOrNull()?.key.orEmpty() },
            )
        }
    fun line() =
        l.copy(
            title = f["title"].trim(),
            detail = f["detail"].trim(),
            extra = f["extra"].trim(),
            person = f["person"].trim(),
            phone = f["phone"].trim(),
            ceremonyId = f.or("ceremony"),
            vendorId = f.or("vendor"),
            householdId = f.or("household"),
            date = f.date("date"),
            time = f.time("time"),
            count = f.int("count"),
            target = f.int("target"),
            measure = f["measure"].trim(),
            amount = f.or("amount")?.let { f.money("amount") },
            state = f["state"],
            done = if (spec.states.isEmpty()) l.done else spec.states.find { it.key == f["state"] }?.ends == true,
        )
    fun ok(): Boolean {
        val bad =
            spec.fields
                .filter { it.needed && f[it.what.name.lowercase()].isBlank() }
                .map {
                    com.wedledger.core.common.Issue(
                        com.wedledger.core.common.Problem.REQUIRED,
                        it.what.name.lowercase(),
                    )
                } +
                listOfNotNull(
                    if (f["amount"].isNotBlank() && f.money("amount") == null)
                        com.wedledger.core.common.Issue(com.wedledger.core.common.Problem.NOT_A_NUMBER, "amount")
                    else null
                )
        f.issues = bad
        return bad.isEmpty()
    }
    Sheet(t(spec.add), onClose, scroll = false) {
        SheetForm {
            ClosedNote()
            for (x in spec.fields) {
                val k = x.what.name.lowercase()
                val label = t(x.label)
                when (x.what) {
                    Field.What.TITLE,
                    Field.What.DETAIL,
                    Field.What.EXTRA,
                    Field.What.PERSON,
                    Field.What.MEASURE ->
                        f.Text(k, label, lines = if (x.what == Field.What.DETAIL && !spec.ticks) 2 else 1)
                    Field.What.PHONE -> f.Phone(k, label)
                    Field.What.AMOUNT -> f.MoneyBox(k, label, enabled = l.expenseId == null)
                    Field.What.COUNT,
                    Field.What.TARGET -> f.NumberBox(k, label)
                    Field.What.DATE -> f.Date(k, label, optional = !x.needed)
                    Field.What.TIME -> f.Time(k, label)
                    Field.What.CEREMONY ->
                        f.Pick(
                            k,
                            label,
                            b.ceremonies.map { c -> Option(c.id, c.label(), dayMonth(c.date)) },
                            none = t(R.string.whole_wedding),
                        )
                    Field.What.VENDOR ->
                        f.Pick(
                            k,
                            label,
                            b.vendors.filter { !it.archived }.map { Option(it.id, it.name, it.trade) },
                            none = t(R.string.none),
                        )
                    Field.What.HOUSEHOLD ->
                        f.Pick(
                            k,
                            label,
                            g?.households.orEmpty().map { Option(it.id, it.name, it.city) },
                            none = t(R.string.none),
                        )
                }
            }
            if (spec.states.size > 1) {
                Caps(t(R.string.status))
                Chips { spec.states.forEach { s -> Chip(t(s.label), f["state"] == s.key, { f["state"] = s.key }) } }
            }
            f.OtherIssues(*spec.fields.map { it.what.name.lowercase() }.toTypedArray())
        }
        MainButton(
            t(R.string.save),
            {
                if (ok())
                    m.send(
                        f,
                        {
                            shell.say(saved)
                            onClose()
                        },
                    ) { w, op ->
                        m.registry.save(w, op, line())
                    }
            },
            icon = Sym.Check,
            kind = Kind.DARK,
            busy = m.busy,
        )
        if (category != null && l.expenseId == null && f.money("amount")?.isPositive == true)
            MainButton(
                t(R.string.save_and_post_as_expense),
                { if (ok()) post = true },
                icon = Sym.ReceiptLong,
                kind = Kind.OUTLINE,
            )
        if (l.expenseId != null) Note(t(R.string.posted_as_expense), Sym.CheckCircle, Tone.GOOD)
        if (!isNew) {
            val ask =
                rememberAsk(t(R.string.remove_line), l.title, t(R.string.delete), true) {
                    m.send(onDone = { onClose() }) { w, op -> m.registry.remove(w, op, l) }
                }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { LinkText(t(R.string.delete), ask) }
            m.Refusal()
        }
    }
    if (post)
        Ask(
            t(R.string.post_as_expense),
            t(R.string.post_as_expense_note, l.title.ifBlank { f["title"] }, rs(f.money("amount"))),
            t(R.string.post),
            {
                m.send(
                    f,
                    {
                        shell.say(saved)
                        onClose()
                    },
                ) { w, op ->
                    val x = line()
                    m.registry.postLine(
                        w,
                        op,
                        x,
                        NewExpense(
                            Expense(
                                newId(),
                                w,
                                x.side,
                                x.title,
                                x.amount!!,
                                x.date ?: b.today,
                                Catalogue.categoryId(w, category!!),
                                x.ceremonyId,
                                x.vendorId,
                            )
                        ),
                    )
                }
            },
            { post = false },
        )
}

/** What stands in the big card above a list: a figure, its unit and a sentence. */
data class Head(
    val value: String,
    val unit: String? = null,
    val note: String? = null,
    val tag: String? = null,
    val tagTone: Tone = Tone.SOFT,
    val tone: Tone = Tone.PLAIN,
)

/**
 * A whole screen around one list. [head] works its figure out from the lines, [mine] narrows the list down, [value] is
 * what stands on the right of a line. [title] is only used on the screens whose design has a heading instead of a card.
 * [without] names what the title or the value says already.
 */
@Composable
fun RegisterPage(
    scr: Scr,
    spec: ListSpec,
    label: String,
    emptyNote: String,
    icon: String,
    head: @Composable (List<RegisterLine>) -> Head,
    mine: (RegisterLine) -> Boolean = { true },
    preset: (RegisterLine) -> RegisterLine = { it },
    title: String? = null,
    value: (@Composable (RegisterLine) -> String?)? = null,
    sort: Comparator<RegisterLine>? = null,
    without: Set<Field.What> = emptySet(),
    before: PageScope.(List<RegisterLine>) -> Unit = {},
    after: PageScope.(List<RegisterLine>) -> Unit = {},
) {
    val m = model()
    val p = plans() ?: return Loading(scr)
    val edit = rememberRegister(spec, m, preset = preset)
    val all = p.list(spec.name).filter(mine).let { l -> if (sort != null) l.sortedWith(sort) else l }
    Page(scr, bottom = { MainButton(t(spec.add), edit::add, icon = Sym.Add) }) {
        block {
            val h = head(all)
            if (title != null) Heading(title, note = h.note, small = true)
            else Figure(label, h.value, h.note, h.unit, h.tag, h.tagTone, h.tone)
        }
        before(all)
        if (all.isEmpty()) block { Empty(icon, t(R.string.nothing_here_yet), emptyNote, actionIcon = null) }
        else
            rows(all, { it.id }) { x ->
                if (spec.ticks) RegisterRow(spec, x, m) { edit.open(x) }
                else {
                    val s = spec.state(x)
                    Line(
                        x.title,
                        spec.about(x, without),
                        value = value?.invoke(x) ?: x.amount?.let { rs(it) },
                        tag = s?.let { t(it.label) },
                        tagTone = s?.tone ?: Tone.SOFT,
                        onClick = { edit.open(x) },
                    )
                }
            }
        after(all)
    }
}
