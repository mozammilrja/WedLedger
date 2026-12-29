package com.wedledger.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * What is typed into a form, as text. It survives turning the phone, switching the language and the app being cleared
 * from memory. [op] is made once per form: sending it twice saves once.
 */
@Stable
class Form(start: Map<String, String>, val op: String = newId(), private var clean: Map<String, String> = start) {
    private val values = mutableStateMapOf<String, String>().apply { putAll(start) }
    var issues by mutableStateOf<List<Issue>>(emptyList())
    val isTouched
        get() = values.any { (k, v) -> v != clean[k].orEmpty() }

    operator fun get(k: String): String = values[k].orEmpty()

    operator fun set(k: String, v: String) {
        if (values[k] != v) {
            values[k] = v
            if (issues.isNotEmpty()) issues = issues.filterNot { it.field == k }
        }
    }

    operator fun set(k: String, v: Boolean) = set(k, if (v) "1" else "0")

    fun flag(k: String) = this[k] == "1"

    fun or(k: String): String? = this[k].ifBlank { null }

    fun money(k: String): Money? = Money.parse(this[k])

    /** An empty field is zero here; anything unreadable is still null. */
    fun moneyOrZero(k: String): Money? = if (this[k].isBlank()) Money.ZERO else Money.parse(this[k])

    fun number(k: String): BigDecimal? = Qty.parseNumber(this[k])

    fun int(k: String): Int? = this[k].latinDigits().trim().toIntOrNull()

    fun bp(k: String): Int? = number(k)?.let { runCatching { it.movePointRight(2).intValueExact() }.getOrNull() }

    fun date(k: String): LocalDate? = or(k)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun time(k: String): LocalTime? = or(k)?.let { runCatching { LocalTime.parse(it) }.getOrNull() }

    inline fun <reified E : Enum<E>> enum(k: String, default: E): E =
        enumValues<E>().find { it.name == this[k] } ?: default

    fun issue(k: String) = issues.find { it.field == k }

    fun saved() {
        clean = values.toMap()
    }

    companion object {
        val Saver =
            listSaver<Form, String>(
                { f ->
                    listOf(f.op, f.clean.size.toString()) +
                        f.clean.flatMap { listOf(it.key, it.value) } +
                        f.values.toMap().flatMap { listOf(it.key, it.value) }
                },
                { l ->
                    val n = l[1].toInt()
                    val p = l.drop(2).chunked(2).map { it[0] to it[1] }
                    Form(p.drop(n).toMap(), l[0], p.take(n).toMap())
                },
            )

        fun text(m: Money?): String =
            m?.toDecimal()
                ?.stripTrailingZeros()
                ?.let { if (it.scale() < 0) it.setScale(0) else it }
                ?.toPlainString()
                .orEmpty()
    }
}

/** [key] is what the form is about: opening it for another record starts a new form. */
@Composable
fun rememberForm(key: Any?, start: () -> Map<String, String>): Form =
    rememberSaveable(key, saver = Form.Saver) { Form(start()) }

/** Shows 120000 as 1,20,000 while typing, without the commas getting into the text or the cursor jumping. */
object IndianGrouping : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val whole = raw.substringBefore('.')
        if (whole.length < 4 || !whole.all { it.isDigit() }) return TransformedText(text, OffsetMapping.Identity)
        val commas =
            (1 until whole.length).filter {
                val left = whole.length - it
                left == 3 || (left > 3 && (left - 3) % 2 == 0)
            }
        val out = buildString {
            whole.forEachIndexed { i, c ->
                if (i in commas) append(',')
                append(c)
            }
            append(raw.substring(whole.length))
        }
        return TransformedText(
            AnnotatedString(out),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) =
                    offset +
                        commas.count {
                            it < offset.coerceAtMost(whole.length) || (it == offset && offset < whole.length && false)
                        }

                override fun transformedToOriginal(offset: Int): Int {
                    var o = 0
                    var t = 0
                    while (t < offset && o < raw.length) {
                        if (o in commas && t == o + commas.count { it < o }) {
                            t++
                            if (t >= offset) break
                        }
                        o++
                        t++
                    }
                    return o
                }
            },
        )
    }
}

@Composable
private fun Boxed(label: String?, issue: Issue?, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Column(modifier, Arrangement.spacedBy(4.dp)) {
        if (label != null) {
            Txt(label, Wl.type.labelM, Wl.color.soft)
        }
        content()
        if (issue != null) Txt(issue.sentence(), Wl.type.label, Wl.color.bad)
    }

/** A screen reader says what a field is for together with what is in it. */
private fun Modifier.named(label: String?, value: String) =
    if (label == null) this else semantics { contentDescription = "$label: $value" }

@Composable
private fun Modifier.field(bad: Boolean) =
    fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(Radius.field)
        .background(if (LocalOnCard.current) Wl.color.low else Wl.color.card)
        .border(1.dp, if (bad) Wl.color.bad else Wl.color.hairline, Radius.field)

@Composable
fun Form.Text(
    key: String,
    label: String?,
    modifier: Modifier = Modifier,
    hint: String = "",
    lines: Int = 1,
    type: KeyboardType = KeyboardType.Text,
    caps: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    look: VisualTransformation = VisualTransformation.None,
    before: String? = null,
    after: String? = null,
    last: Boolean = false,
    enabled: Boolean = true,
    max: Int = 2_000,
) {
    val issue = issue(key)
    val message = issue?.sentence()
    Boxed(label, issue, modifier) {
        BasicTextField(
            this[key],
            { this[key] = it.take(max) },
            Modifier.fillMaxWidth().semantics {
                if (label != null) contentDescription = label
                if (message != null) error(message)
            },
            enabled,
            textStyle =
                (if (look === IndianGrouping) Wl.type.mono else Wl.type.bodyL).copy(
                    color = if (enabled) Wl.color.text else Wl.color.soft
                ),
            singleLine = lines == 1,
            minLines = lines,
            maxLines = if (lines == 1) 1 else 12,
            visualTransformation = look,
            keyboardOptions =
                KeyboardOptions(
                    caps,
                    keyboardType = type,
                    imeAction = if (lines > 1) ImeAction.Default else if (last) ImeAction.Done else ImeAction.Next,
                ),
            cursorBrush = SolidColor(Wl.color.primary),
        ) { inner ->
            Row(
                Modifier.field(issue != null).padding(horizontal = 12.dp, vertical = 12.dp),
                Arrangement.spacedBy(6.dp),
                if (lines == 1) Alignment.CenterVertically else Alignment.Top,
            ) {
                if (before != null)
                    Txt(before, if (look === IndianGrouping) Wl.type.mono else Wl.type.bodyL, Wl.color.soft)
                Box(Modifier.weight(1f)) {
                    if (this@Text[key].isEmpty())
                        Txt(hint, Wl.type.bodyL, Wl.color.soft, maxLines = if (lines == 1) 1 else 6)
                    inner()
                }
                if (after != null) Txt(after, Wl.type.label, Wl.color.soft)
            }
        }
    }
}

@Composable
fun Form.MoneyBox(
    key: String,
    label: String,
    modifier: Modifier = Modifier,
    hint: String = "0",
    last: Boolean = false,
    enabled: Boolean = true,
) =
    Text(
        key,
        label,
        modifier,
        hint,
        type = KeyboardType.Decimal,
        look = IndianGrouping,
        before = "₹",
        last = last,
        enabled = enabled,
        max = 16,
    )

@Composable
fun Form.NumberBox(
    key: String,
    label: String?,
    modifier: Modifier = Modifier,
    hint: String = "0",
    after: String? = null,
    decimal: Boolean = false,
    last: Boolean = false,
) =
    Text(
        key,
        label,
        modifier,
        hint,
        type = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
        after = after,
        last = last,
        max = 12,
    )

@Composable
fun Form.Phone(key: String, label: String, modifier: Modifier = Modifier) =
    Text(key, label, modifier, "+91", type = KeyboardType.Phone, max = 20)

/** The large amount on top of a form, with quick additions below. */
@Composable
fun Form.Amount(key: String, label: String, quick: List<Int> = emptyList(), note: String? = null) = Panel {
    Caps(label)
    val issue = issue(key)
    val message = issue?.sentence()
    Beside(gap = 4.dp) {
        Txt("₹", Wl.type.display)
        BasicTextField(
            this@Amount[key],
            { v -> if (v.length <= 15) this@Amount[key] = v.latinDigits().filter { it.isDigit() || it == '.' } },
            Modifier.weight(1f).semantics {
                contentDescription = label
                if (message != null) error(message)
            },
            textStyle = Wl.type.display.copy(color = Wl.color.text),
            singleLine = true,
            visualTransformation = IndianGrouping,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            cursorBrush = SolidColor(Wl.color.primary),
        ) { inner ->
            Box {
                if (this@Amount[key].isEmpty()) Txt("0", Wl.type.display, Wl.color.outline)
                inner()
            }
        }
    }
    if (issue != null) Txt(issue.sentence(), Wl.type.label, Wl.color.bad)
    if (note != null) Txt(note, Wl.type.label, Wl.color.soft)
    if (quick.isNotEmpty())
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
            for (q in quick) Box(
                Modifier.heightIn(min = 48.dp)
                    .clip(Radius.pill)
                    .background(Wl.color.tone)
                    .clickable(role = Role.Button) {
                        this@Amount[key] = Form.text((money(key) ?: Money.ZERO) + q.rupees)
                    }
                    .padding(horizontal = 12.dp),
                Alignment.Center,
            ) {
                Txt("+" + rs(q.rupees), Wl.type.caps)
            }
        }
}

/** One of several, from a list that opens from below. With more than eight entries it can be searched. */
data class Option(val id: String, val text: String, val sub: String? = null, val icon: String? = null)

@Composable
fun Form.Pick(
    key: String,
    label: String?,
    options: List<Option>,
    modifier: Modifier = Modifier,
    hint: String = t(R.string.choose),
    none: String? = null,
    addText: String? = null,
    onAdd: (() -> Unit)? = null,
    onPicked: (String) -> Unit = {},
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val now = options.find { it.id == this[key] }
    val issue = issue(key)
    Boxed(label, issue, modifier) {
        val shown = now?.text ?: none.takeIf { this@Pick[key].isBlank() } ?: hint
        Row(
            Modifier.field(issue != null)
                .clickable(role = Role.DropdownList) { open = true }
                .named(label, shown)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            Arrangement.spacedBy(6.dp),
            Alignment.CenterVertically,
        ) {
            Txt(shown, Wl.type.bodyL, if (now == null) Wl.color.soft else Wl.color.text, Modifier.weight(1f), 3)
            Icon(Sym.ExpandMore, 18.dp, Wl.color.soft)
        }
    }
    if (open)
        ChooseSheet(
            label ?: hint,
            (if (none != null) listOf(Option("", none)) else emptyList()) + options,
            this[key],
            { open = false },
            addText,
            onAdd,
        ) {
            this[key] = it
            onPicked(it)
            open = false
        }
}

@Composable
fun ChooseSheet(
    title: String,
    options: List<Option>,
    chosen: String?,
    onClose: () -> Unit,
    addText: String? = null,
    onAdd: (() -> Unit)? = null,
    onChoose: (String) -> Unit,
) =
    Sheet(title, onClose, scroll = false) {
        val f = rememberForm("search") { emptyMap() }
        if (options.size > 8)
            f.Text("q", null, hint = t(R.string.search), caps = KeyboardCapitalization.None, last = true)
        val q = f["q"].trim()
        val shown =
            if (q.isEmpty()) options
            else options.filter { it.text.contains(q, true) || it.sub?.contains(q, true) == true }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
            items(shown, { "o" + it.id }) { o ->
                Row(
                    Modifier.fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable(role = Role.RadioButton) { onChoose(o.id) }
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    Arrangement.spacedBy(12.dp),
                    Alignment.CenterVertically,
                ) {
                    if (o.icon != null) Icon(o.icon, 18.dp, Wl.color.soft)
                    Column(Modifier.weight(1f)) {
                        Txt(o.text, Wl.type.labelL)
                        if (!o.sub.isNullOrBlank()) Txt(o.sub, Wl.type.label, Wl.color.soft)
                    }
                    if (o.id == chosen) Icon(Sym.Check, 18.dp, Wl.color.primary)
                }
            }
            if (onAdd != null)
                item {
                    DashedAction(
                        addText.orEmpty(),
                        {
                            onClose()
                            onAdd()
                        },
                        Modifier.padding(top = 8.dp),
                    )
                }
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Form.Date(key: String, label: String?, modifier: Modifier = Modifier, optional: Boolean = false) {
    var open by rememberSaveable { mutableStateOf(false) }
    val issue = issue(key)
    val d = date(key)
    Boxed(label, issue, modifier) {
        val shown = if (d == null) t(R.string.not_chosen) else day(d)
        Row(
            Modifier.field(issue != null)
                .clickable(role = Role.Button) { open = true }
                .named(label, shown)
                .padding(start = 12.dp, end = if (optional && d != null) 0.dp else 12.dp),
            Arrangement.spacedBy(6.dp),
            Alignment.CenterVertically,
        ) {
            Txt(
                shown,
                Wl.type.bodyL,
                if (d == null) Wl.color.soft else Wl.color.text,
                Modifier.weight(1f).padding(vertical = 10.dp),
                2,
            )
            if (optional && d != null)
                RoundButton(
                    Sym.Close,
                    t(R.string.clear),
                    { this@Date[key] = "" },
                    box = androidx.compose.ui.graphics.Color.Transparent,
                    edge = false,
                )
            else Icon(Sym.CalendarMonth, 18.dp, Wl.color.soft)
        }
    }
    if (open) {
        val s = rememberDatePickerState((d ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            { open = false },
            {
                TextButton({
                    s.selectedDateMillis?.let {
                        this[key] = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()
                    }
                    open = false
                }) {
                    Txt(t(R.string.ok), Wl.type.labelL, Wl.color.primary)
                }
            },
            dismissButton = { TextButton({ open = false }) { Txt(t(R.string.cancel), Wl.type.labelL) } },
        ) {
            DatePicker(s)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Form.Time(key: String, label: String?, modifier: Modifier = Modifier, optional: Boolean = true) {
    var open by rememberSaveable { mutableStateOf(false) }
    val issue = issue(key)
    val v = time(key)
    Boxed(label, issue, modifier) {
        val shown = if (v == null) t(R.string.not_chosen) else clock(v)
        Row(
            Modifier.field(issue != null)
                .clickable(role = Role.Button) { open = true }
                .named(label, shown)
                .padding(start = 12.dp, end = if (optional && v != null) 0.dp else 12.dp),
            Arrangement.spacedBy(6.dp),
            Alignment.CenterVertically,
        ) {
            Txt(
                shown,
                Wl.type.bodyL,
                if (v == null) Wl.color.soft else Wl.color.text,
                Modifier.weight(1f).padding(vertical = 10.dp),
                2,
            )
            if (optional && v != null)
                RoundButton(
                    Sym.Close,
                    t(R.string.clear),
                    { this@Time[key] = "" },
                    box = androidx.compose.ui.graphics.Color.Transparent,
                    edge = false,
                )
            else Icon(Sym.Schedule, 18.dp, Wl.color.soft)
        }
    }
    if (open) {
        val s = rememberTimePickerState(v?.hour ?: 10, v?.minute ?: 0, false)
        androidx.compose.material3.AlertDialog(
            { open = false },
            {
                TextButton({
                    this[key] = LocalTime.of(s.hour, s.minute).toString()
                    open = false
                }) {
                    Txt(t(R.string.ok), Wl.type.labelL, Wl.color.primary)
                }
            },
            dismissButton = { TextButton({ open = false }) { Txt(t(R.string.cancel), Wl.type.labelL) } },
            text = { TimePicker(s) },
        )
    }
}

/** A row with a switch. The whole row is the switch. */
@Composable
fun SwitchLine(
    title: String,
    on: Boolean,
    onChange: (Boolean) -> Unit,
    sub: String? = null,
    icon: String? = null,
    enabled: Boolean = true,
) =
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(
                enabled,
                role = Role.Switch,
                onClick = felt(if (on) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn) { onChange(!on) },
            )
            .semantics(true) {
                this[androidx.compose.ui.semantics.SemanticsProperties.ToggleableState] =
                    if (on) androidx.compose.ui.state.ToggleableState.On
                    else androidx.compose.ui.state.ToggleableState.Off
            }
            .padding(12.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, 18.dp, Wl.color.soft)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Txt(title, Wl.type.labelL)
            if (sub != null) Txt(sub, Wl.type.label, Wl.color.soft)
        }
        Switch(
            on,
            null,
            enabled = enabled,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = Wl.color.onPrimary,
                    checkedTrackColor = Wl.color.primary,
                    uncheckedTrackColor = Wl.color.tone,
                    uncheckedBorderColor = Wl.color.outline,
                    uncheckedThumbColor = Wl.color.outline,
                ),
        )
    }

@Composable
fun Form.Toggle(key: String, title: String, sub: String? = null) = SwitchLine(title, flag(key), { this[key] = it }, sub)

/** A row that can be ticked off. */
@Composable
fun CheckLine(
    title: String,
    on: Boolean,
    onChange: (Boolean) -> Unit,
    sub: String? = null,
    tag: String? = null,
    tagTone: Tone = Tone.SOFT,
    onOpen: (() -> Unit)? = null,
    enabled: Boolean = true,
    /** Things to do are crossed out when done; things to choose aren't. */
    strike: Boolean = true,
    /** Chosen is red like every choice, done is green. */
    choice: Boolean = false,
) =
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(
                if (onOpen == null)
                    Modifier.toggleable(on, enabled, Role.Checkbox, onValueChange = feltChange(onChange))
                else Modifier
            )
            .padding(end = 12.dp),
        Arrangement.spacedBy(0.dp),
        Alignment.CenterVertically,
    ) {
        // Without anything to open, the whole row ticks. Otherwise only the circle does.
        Box(
            (if (onOpen == null) Modifier
                else
                    Modifier.toggleable(on, enabled, Role.Checkbox, onValueChange = feltChange(onChange)).semantics {
                        contentDescription = title
                    })
                .padding(14.dp),
            Alignment.Center,
        ) {
            Icon(
                if (on) Sym.CheckCircle else Sym.RadioButtonUnchecked,
                20.dp,
                if (on) {
                    if (choice) Wl.color.primary else Wl.color.good
                } else Wl.color.outline,
                on,
            )
        }
        val done = on && strike
        Row(
            Modifier.weight(1f)
                .then(if (onOpen != null) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier)
                .heightIn(min = 48.dp)
                .padding(vertical = 12.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Txt(
                    title,
                    if (done)
                        Wl.type.labelL.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)
                    else Wl.type.labelL,
                    if (done) Wl.color.soft else Wl.color.text,
                )
                if (!sub.isNullOrBlank()) Txt(sub, Wl.type.label, Wl.color.soft)
                if (tag != null && largeLetters()) Tag(tag, tagTone)
            }
            if (tag != null && !largeLetters()) Tag(tag, tagTone)
        }
    }

/** One of a few, all visible. */
@Composable
fun ChoiceLine(title: String, on: Boolean, onChoose: () -> Unit, sub: String? = null) =
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.RadioButton, onClick = onChoose)
            .semantics(true) { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on }
            .padding(12.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Txt(title, Wl.type.body)
            if (sub != null) Txt(sub, Wl.type.label, Wl.color.soft)
        }
        Icon(
            if (on) Sym.RadioButtonChecked else Sym.RadioButtonUnchecked,
            20.dp,
            if (on) Wl.color.primary else Wl.color.outline,
        )
    }

/** What went wrong with fields that aren't on the page, so no refusal stays without a reason. */
@Composable
fun Form.OtherIssues(vararg shown: String) {
    issues.filter { it.field !in shown }.forEach { Note(it.sentence(), Sym.Error, Tone.BAD) }
}
