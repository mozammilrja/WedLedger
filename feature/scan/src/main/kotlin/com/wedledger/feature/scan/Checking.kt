package com.wedledger.feature.scan

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Outcome
import com.wedledger.core.common.Problem
import com.wedledger.core.data.*
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.reading.*
import com.wedledger.core.scan.*
import com.wedledger.core.ui.*
import kotlinx.coroutines.launch

internal fun Screens.checking() {
    screen(Scr.S309) { Engine() }
    screen(Scr.S310) { LineItems(it) }
    screen(Scr.S311) { NoteLines(it) }
    screen(Scr.S312) { Paste(it) }
    screen(Scr.S313) { Who(it) }
    screen(Scr.S314) { Sums(it) }
    screen(Scr.S315) { Overlay(it) }
    screen(Scr.S316) { Queue() }
    screen(Scr.S317) { Editor(it) }
    screen(Scr.S318) { Doubts(it) }
    screen(Scr.S319) { Tags(it) }
    screen(Scr.S320) { Divide(it) }
    screen(Scr.S321) { MatchVendor(it) }
    screen(Scr.S322) { Post(it) }
}

/**
 * The recognition on this very phone: a line of print is made in memory and read back, so the time and the result are
 * of this moment.
 */
@Composable
private fun Engine() {
    val go = LocalGo.current
    val x = scanner()
    val scope = rememberCoroutineScope()
    val c = LocalContext.current
    val l = papers()?.scans.orEmpty().filter { it.status == ScanStatus.REVIEW || it.status == ScanStatus.POSTED }
    val pages = l.sumOf { it.reading.pages.size }
    val per = if (pages == 0) null else l.sumOf { it.reading.ms } / pages
    val sure = l.mapNotNull { it.confidence }.let { if (it.isEmpty()) null else it.average().toInt() }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Triple<Boolean, Boolean, Long>?>(null) }
    var broken by remember { mutableStateOf(false) }
    fun test() {
        busy = true
        broken = false
        scope.launch {
            val f = WlFonts(c)
            val b = Bitmap.createBitmap(1_200, 420, Bitmap.Config.ARGB_8888)
            AndroidCanvas(b).run {
                drawColor(android.graphics.Color.WHITE)
                val p =
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        typeface = f.plain
                        textSize = 72f
                    }
                drawText("Total 1,25,000", 60f, 150f, p)
                drawText("कुल राशि 48,500", 60f, 310f, p)
            }
            runCatching {
                val from = System.nanoTime()
                val r = x.reader.readTurned(b)
                val text = Reader.text(listOf(r.text))
                result =
                    Triple(
                        "1,25,000" in text && "Total" in text,
                        "कुल" in text && "48,500" in text,
                        (System.nanoTime() - from) / 1_000_000,
                    )
            }
                .onFailure { broken = true }
            busy = false
        }
    }
    Page(Scr.S309, bottom = { MainButton(t(R.string.test_it_now), ::test, icon = Sym.PlayArrow, busy = busy) }) {
        block {
            Figure(
                t(R.string.local_neural_recognition),
                per?.let { t(R.string.ms_per_page, it) } ?: "English + हिन्दी",
                t(if (per == null) R.string.engine_note_new else R.string.engine_note),
            )
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.english_printed_and_thermal),
                        t(R.string.part_of_the_app),
                        plainSub = true,
                        tag =
                            t(
                                result.let {
                                    if (it == null) R.string.ready
                                    else if (it.first) R.string.read_right else R.string.read_wrong
                                }
                            ),
                        tagTone = if (result?.first == false) Tone.BAD else Tone.GOOD,
                    )
                },
                {
                    Line(
                        "हिन्दी · Devanagari",
                        t(R.string.part_of_the_app),
                        plainSub = true,
                        tag =
                            t(
                                result.let {
                                    if (it == null) R.string.ready
                                    else if (it.second) R.string.read_right else R.string.read_wrong
                                }
                            ),
                        tagTone = if (result?.second == false) Tone.BAD else Tone.GOOD,
                    )
                },
                result?.let { r -> { Line(t(R.string.this_test_took), value = "${r.third} ms") } },
                { Line(t(R.string.pages_read_so_far), value = pages.toString()) },
                sure?.let { s -> { Line(t(R.string.how_sure_on_average), value = "$s%") } },
            )
        }
        if (broken) block { Note(t(R.string.engine_broken), Sym.Error, Tone.BAD) }
        block { Rows({ Line(t(R.string.language_packs), arrow = true, onClick = { go(Scr.S338) }) }) }
        block { Note(t(R.string.engine_limits), Sym.Info) }
    }
}

/** The lines of a bill. Quantity times rate is compared with the amount, and all amounts with the total. */
@Composable
private fun LineItems(arg: String?) =
    Opened(Scr.S310, arg, BILLS) { o ->
        val go = LocalGo.current
        val m = model()
        val image = pageOf(o.s, 0)
        var fix by rememberSaveable { mutableStateOf<Int?>(null) }
        val l = o.r.items
        val live = l.filter { !it.gone }
        val sum = live.mapNotNull { money(it.amount) }.sumMoney { it }
        val goods = money(o.r.value("goods")) ?: money(o.r.value("total"))
        val off = goods?.minus(sum)
        Page(
            Scr.S310,
            bottom = {
                if (!o.done)
                    MainButton(
                        t(R.string.add_line),
                        {
                            m.edit(o.s) { it.copy(items = it.items + Item("", fixed = true)) }
                            fix = l.size
                        },
                        icon = Sym.Add,
                        kind = Kind.OUTLINE,
                    )
            },
        ) {
            block { Figure(t(R.string.structured_table_parsing), rs(sum), t(R.string.lines_read, live.size)) }
            if (l.isEmpty())
                block { Empty(Sym.Receipt, t(R.string.no_lines), t(R.string.no_lines_read_note), actionIcon = null) }
            else
                rows(l.withIndex().toList(), { "i${it.index}" }) { (i, x) ->
                    Line(
                        x.name.ifBlank { t(R.string.no_name_read) },
                        listOf(
                                x.qty +
                                    if (x.unit.isNotEmpty())
                                        " " + (MeasureUnit.entries.find { it.name == x.unit }?.let { unit(it) } ?: "")
                                    else "",
                                money(x.rate)?.let { "× " + rs(it) } ?: "",
                            )
                            .filter { it.isNotBlank() }
                            .joinToString(" "),
                        value = money(x.amount)?.let { rs(it) } ?: "—",
                        soft = x.gone,
                        tag =
                            if (x.gone) t(R.string.dropped)
                            else if (x.fixed) t(R.string.checked_by_you)
                            else if (x.adds) t(R.string.adds_up)
                            else if (x.sure < Reading.SURE) t(R.string.please_check) else null,
                        tagTone = if (x.gone) Tone.SOFT else if (x.fixed || x.adds) Tone.GOOD else Tone.WARN,
                        onClick = if (o.done) null else ({ fix = i }),
                    )
                }
            if (off != null && live.isNotEmpty())
                block {
                    Note(
                        if (off.paise in -99..99) t(R.string.lines_match_total, rs(goods))
                        else t(R.string.lines_miss_total, rs(sum), rs(goods), rs(off, true)),
                        if (off.paise in -99..99) Sym.CheckCircle else Sym.Warning,
                        if (off.paise in -99..99) Tone.GOOD else Tone.WARN,
                    )
                }
            block { m.Refusal() }
            block { Rows({ Line(t(R.string.date_amount_and_tax), arrow = true, onClick = { go(Scr.S314, o.s.id) }) }) }
        }
        fix?.let { i -> l.getOrNull(i)?.let { x -> LineFix(o, i, x, image, m) { fix = null } } }
    }

@Composable
private fun LineFix(o: Open, i: Int, x: Item, image: Bitmap?, m: ScreenModel, onClose: () -> Unit) {
    val f =
        rememberForm("line${o.s.id}$i") {
            mapOf("name" to x.name, "q" to x.qty, "u" to x.unit, "r" to x.rate, "a" to x.amount)
        }
    fun put(y: Item) {
        m.edit(o.s) { r -> r.copy(items = r.items.mapIndexed { k, z -> if (k == i) y else z }) }
        onClose()
    }
    fun take() {
        val q = f.number("q")
        val r = f.money("r")
        val a = f.money("a")
        val product = if (q != null && r != null) Money.of(r.toDecimal().multiply(q)) else null
        val fits = product == null || a == null || (product - a).paise in -99..99
        f.issues =
            listOfNotNull(
                if (f["q"].isNotBlank() && q == null) Issue(Problem.NOT_A_NUMBER, "q") else null,
                if (f["r"].isNotBlank() && r == null) Issue(Problem.NOT_A_NUMBER, "r") else null,
                if (f["a"].isNotBlank() && a == null) Issue(Problem.NOT_A_NUMBER, "a")
                else if (!fits) Issue(Problem.TOTAL_MISMATCH, "a", rs(product)) else null,
            )
        if (f.issues.isEmpty())
            put(
                x.copy(
                    name = f["name"].trim(),
                    qty = q?.stripTrailingZeros()?.toPlainString().orEmpty(),
                    unit = f["u"],
                    rate = r?.let { Form.text(it) }.orEmpty(),
                    amount = (a ?: product)?.let { Form.text(it) }.orEmpty(),
                    sure = 100,
                    adds = product != null,
                    fixed = true,
                    gone = false,
                )
            )
    }
    Sheet(t(R.string.edit_line), onClose) {
        if (x.box != null && x.page == 0) Crop(image, x.box)
        f.Text("name", t(R.string.what_is_it))
        Beside(align = Alignment.Top) {
            f.NumberBox("q", t(R.string.quantity), Modifier.weight(1f), "—", decimal = true)
            f.Pick(
                "u",
                t(R.string.unit),
                MeasureUnit.entries.map { Option(it.name, unit(it)) },
                Modifier.weight(1f),
                none = t(R.string.none),
            )
        }
        Beside(align = Alignment.Top) {
            f.MoneyBox("r", t(R.string.rate), Modifier.weight(1f), "—")
            f.MoneyBox("a", t(R.string.amount), Modifier.weight(1f), "—", true)
        }
        MainButton(t(R.string.take_over), ::take, icon = Sym.Check, kind = Kind.DARK, busy = m.busy)
        LinkText(
            t(if (x.gone) R.string.take_it_back_in else R.string.not_part_of_the_bill),
            { put(x.copy(gone = !x.gone)) },
            Modifier.fillMaxWidth(),
            Tone.SOFT,
        )
    }
}

/** A note with one thing on each line. The user decides whether it is one expense or one for each line. */
@Composable
private fun NoteLines(arg: String?) =
    Opened(Scr.S311, arg, setOf(ScanKind.HANDWRITTEN)) { o ->
        val go = LocalGo.current
        val m = model()
        val shell = LocalShell.current
        val saved = t(R.string.saved)
        val image = pageOf(o.s, 0)
        var fix by rememberSaveable { mutableStateOf<Int?>(null) }
        val l = o.r.items.withIndex().filter { !it.value.gone && money(it.value.amount)?.isPositive == true }
        val sum = l.sumMoney { money(it.value.amount)!! }
        val f = rememberForm("note${o.s.id}") { mapOf("each" to "1") }
        val other = Catalogue.categoryId(o.b.wedding.id, "other")
        fun category(x: Item) =
            o.r.chosen["c${o.r.items.indexOf(x)}"]
                ?: Topics.of(x.name)
                    ?.let { Catalogue.categoryId(o.b.wedding.id, it.key) }
                    ?.takeIf { o.b.category(it) != null }
                ?: other
        fun post() {
            val day = Links.date(o.r) ?: o.b.today
            val parts =
                if (f.flag("each"))
                    l.map { (_, x) ->
                        NewExpense(
                            Expense(
                                newId(),
                                o.b.wedding.id,
                                o.b.wedding.mode.defaultSide,
                                x.name.ifBlank { "—" },
                                money(x.amount)!!,
                                day,
                                category(x),
                            )
                        )
                    }
                else
                    listOf(
                        NewExpense(
                            Expense(
                                newId(),
                                o.b.wedding.id,
                                o.b.wedding.mode.defaultSide,
                                l.joinToString(", ") { it.value.name }.take(80),
                                sum,
                                day,
                                o.categoryId ?: other,
                            )
                        )
                    )
            m.send(
                f,
                {
                    shell.say(saved)
                    go.instead(Scr.S322, o.s.id)
                },
            ) { w, op ->
                m.ledger.postScanParts(w, op, o.s.id, parts, sum)
            }
        }
        Page(
            Scr.S311,
            bottom = {
                if (o.done)
                    MainButton(
                        t(R.string.open_entry),
                        { go(Scr.S322, o.s.id) },
                        icon = Sym.ArrowForward,
                        kind = Kind.OUTLINE,
                    )
                else
                    MainButton(
                        if (f.flag("each")) t(R.string.enter_n_expenses, l.size) else t(R.string.enter_one_expense),
                        ::post,
                        icon = Sym.Check,
                        busy = m.busy,
                        enabled = l.isNotEmpty(),
                    )
            },
        ) {
            block { Figure(t(R.string.devanagari_handwriting_model), rs(sum), t(R.string.note_lines_note)) }
            block { Crop(image, null, Modifier.height(150.dp), { go(Scr.S315, o.s.id) }) }
            if (l.isEmpty())
                block {
                    Empty(
                        Sym.EditNote,
                        t(R.string.no_amounts_found),
                        t(R.string.no_amounts_note),
                        t(R.string.type_it),
                        Sym.Edit,
                    ) {
                        go(Scr.S081)
                    }
                }
            else
                rows(l, { "n${it.index}" }) { (i, x) ->
                    Line(
                        x.name.ifBlank { t(R.string.no_name_read) },
                        o.b.category(category(x)).label(),
                        plainSub = true,
                        value = money(x.amount)?.let { rs(it) },
                        tag = sureWord(x.sure, x.fixed),
                        tagTone = tone(x.sure, x.fixed),
                        onClick = if (o.done) null else ({ fix = i }),
                    )
                }
            if (!o.done && l.size > 1)
                block {
                    Rows({
                        SwitchLine(
                            t(R.string.each_line_by_itself),
                            f.flag("each"),
                            { f["each"] = it },
                            t(R.string.each_line_note),
                        )
                    })
                }
            block { f.OtherIssues() }
            block { Note(t(R.string.handwriting_limits), Sym.Info) }
        }
        fix?.let { i -> o.r.items.getOrNull(i)?.let { x -> LineFix(o, i, x, image, m) { fix = null } } }
    }

/** Text from a message or typed in, in English, Hindi or both mixed: every line becomes a proposal. */
@Composable
private fun Paste(arg: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S312)
    val p = papers()
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val f = rememberForm("paste$arg") { mapOf("text" to (arg?.let { p?.scan(it)?.text }.orEmpty())) }
    val c = LocalContext.current
    var off by rememberSaveable { mutableStateOf<List<Int>>(emptyList()) }
    val other = Catalogue.categoryId(b.wedding.id, "other")
    class Part(val line: String, val name: String, val amount: Money, val category: String, val word: String)
    val parts =
        remember(f["text"], b) {
            f["text"].lines().mapNotNull { l ->
                if (l.isBlank()) return@mapNotNull null
                val at =
                    Regex(
                            """(\d[\d,.]*)\s*(?:\p{L}+\s*)?[@x×*]\s*(?:₹|rs\.?)?\s*(\d[\d,.]*)""",
                            RegexOption.IGNORE_CASE,
                        )
                        .find(l.latinDigits())
                val said = Spoken.parse(l, b.today)
                val v =
                    at?.let { x ->
                        val q = Numerals.parse(x.groupValues[1])?.value
                        val r = Numerals.parse(x.groupValues[2])?.value
                        if (q != null && r != null) q.multiply(r) else null
                    } ?: said.amount ?: return@mapNotNull null
                val h = Topics.of(l)
                val name = said.title.ifBlank { l.trim() }
                Part(
                    l.trim(),
                    name,
                    money(v.toPlainString()) ?: return@mapNotNull null,
                    h?.let { Catalogue.categoryId(b.wedding.id, it.key) }?.takeIf { b.category(it) != null } ?: other,
                    h?.word.orEmpty(),
                )
            }
        }
    val on = parts.withIndex().filter { it.index !in off }.map { it.value }
    fun post() {
        m.send(
            f,
            {
                shell.say(saved)
                go.instead(Scr.S091)
            },
        ) { w, op ->
            var r: Outcome<String> = Outcome.Refused(Problem.REQUIRED)
            for ((i, x) in on.withIndex()) {
                r =
                    m.ledger.addExpense(
                        w,
                        "$op:$i",
                        NewExpense(
                            Expense(
                                newId(),
                                w,
                                b.wedding.mode.defaultSide,
                                x.name.take(80),
                                x.amount,
                                b.today,
                                x.category,
                                note = x.line,
                            )
                        ),
                    )
                if (r is Outcome.Refused) break
            }
            r
        }
    }
    Page(
        Scr.S312,
        bottom = {
            ButtonPair(
                {
                    MainButton(
                        t(R.string.paste),
                        {
                            val x =
                                c.getSystemService(android.content.ClipboardManager::class.java)
                                    ?.primaryClip
                                    ?.getItemAt(0)
                                    ?.coerceToText(c)
                                    ?.toString()
                            if (x != null) f["text"] = x.take(5_000)
                        },
                        it,
                        Sym.ContentCopy,
                        Kind.OUTLINE,
                    )
                },
                {
                    MainButton(
                        t(R.string.enter_n_expenses, on.size),
                        ::post,
                        it,
                        Sym.Check,
                        busy = m.busy,
                        enabled = on.isNotEmpty(),
                    )
                },
            )
        },
    ) {
        block {
            Figure(
                t(R.string.dual_script_normalization),
                if (parts.isEmpty()) "English + हिन्दी" else rs(on.sumMoney { it.amount }),
                t(R.string.paste_note),
            )
        }
        block { f.Text("text", null, hint = "200 thali @ 850\nDJ aur dhol 28 hazar\nफूल माला 6,500", lines = 5) }
        if (parts.isNotEmpty())
            rows(parts.withIndex().toList(), { "p${it.index}" }) { (i, x) ->
                CheckLine(
                    x.name,
                    i !in off,
                    { y -> off = if (y) off - i else off + i },
                    listOf(b.category(x.category).label(), if (x.word.isNotEmpty()) "“${x.word}”" else "")
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    tag = rs(x.amount),
                    tagTone = Tone.DARK,
                    strike = false,
                )
            }
        else if (f["text"].isNotBlank()) block { Note(t(R.string.no_amounts_found), Sym.Info, Tone.WARN) }
        block { f.OtherIssues() }
        block { Note(t(R.string.pasted_unpaid_note), Sym.Info) }
    }
}

@Composable
private fun Who(arg: String?) =
    Opened(Scr.S313, arg, BILLS + ScanKind.QUOTATION + ScanKind.CONTRACT) { o ->
        val go = LocalGo.current
        val m = model()
        val image = pageOf(o.s, 0)
        val shell = LocalShell.current
        val saved = t(R.string.saved)
        var fix by rememberSaveable { mutableStateOf<String?>(null) }
        val g = o.r.value("gstin")
        val good = Gstin.isValid(g)
        val state = Gstin.state(g)
        val v = o.b.vendor(o.vendorId)
        val hi = LocalLang.current == Lang.HI
        fun card() {
            val x =
                (v
                        ?: Vendor(
                            newId(),
                            o.b.wedding.id,
                            o.b.wedding.mode.defaultSide,
                            if (o.s.kind == ScanKind.GROCERY_BILL) VendorKind.SUPPLIER else VendorKind.VENDOR,
                            o.r.value("vendor"),
                        ))
                    .let {
                        it.copy(
                            gstin = if (good) g else it.gstin,
                            phone = it.phone.ifBlank { o.r.value("phone") },
                            upi = it.upi.ifBlank { o.r.value("vpa") },
                        )
                    }
            m.send(
                onDone = {
                    m.edit(o.s) { r -> r.copy(chosen = r.chosen + ("vendor" to x.id)) }
                    shell.say(saved)
                }
            ) { w, op ->
                m.ledger.saveVendor(w, op, x)
            }
        }
        Page(
            Scr.S313,
            bottom = {
                if (!o.done)
                    MainButton(
                        t(if (v == null) R.string.make_a_vendor_of_it else R.string.take_into_vendor_card),
                        ::card,
                        icon = Sym.Storefront,
                        busy = m.busy,
                        enabled = v != null || o.r.value("vendor").isNotBlank(),
                    )
            },
        ) {
            block {
                Figure(
                    t(R.string.merchant_identity_and_checksum),
                    t(
                        if (g.isBlank()) R.string.no_gst_number
                        else if (good) R.string.gst_number_fits else R.string.gst_number_wrong
                    ),
                    o.r.value("vendor"),
                    tone = if (g.isBlank() || good) Tone.PLAIN else Tone.WARN,
                )
            }
            block { Crop(image, (o.r["gstin"] ?: o.r["vendor"])?.box) }
            block {
                Rows(
                    *listOf("vendor", "gstin", "invoice", "phone", "vpa")
                        .map { k -> @Composable { FoundLine(k, o.r[k], if (o.done) null else ({ fix = k })) } }
                        .toTypedArray(),
                    if (state != null)
                        ({
                            Line(
                                t(R.string.state_code_, g.take(2)),
                                value = if (hi) state.second else state.first,
                                valueTone = if (good) Tone.GOOD else Tone.WARN,
                            )
                        })
                    else null,
                )
            }
            if (g.isNotBlank() && !good) block { Note(t(R.string.checksum_wrong_note), Sym.Warning, Tone.WARN) }
            block {
                Rows({
                    Line(
                        t(R.string.your_vendor),
                        v?.name ?: t(R.string.not_on_the_list),
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S321, o.s.id) },
                    )
                })
            }
            block { m.Refusal() }
            block { Note(t(R.string.gst_not_asked_note), Sym.Info) }
        }
        fix?.let { FixSheet(o, it, image, m) { fix = null } }
    }

@Composable
private fun Sums(arg: String?) =
    Opened(Scr.S314, arg, BILLS + ScanKind.QUOTATION) { o ->
        val go = LocalGo.current
        val m = model()
        val image = pageOf(o.s, 0)
        var fix by rememberSaveable { mutableStateOf<String?>(null) }
        val adds = o.r.value("adds")
        fun v(k: String) = money(o.r.value(k))
        val lines = o.r.items.filter { !it.gone }.mapNotNull { money(it.amount) }.sumMoney { it }
        val base = v("goods") ?: lines.takeIf { it.isPositive }
        val calc = base?.let {
            it - (v("less") ?: Money.ZERO) + (v("tax") ?: Money.ZERO) + (v("freight") ?: Money.ZERO)
        }
        val total = v("total")
        Page(
            Scr.S314,
            bottom = {
                MainButton(
                    t(R.string.go_on),
                    { go(Scr.S322, o.s.id) },
                    icon = Sym.ArrowForward,
                    enabled = total != null,
                )
            },
        ) {
            block {
                Figure(
                    t(R.string.arithmetic_cross_check),
                    total?.let { rs(it) } ?: "—",
                    t(
                        when (adds) {
                            "1" -> R.string.sums_fit
                            "0" -> R.string.sums_dont_fit
                            else -> R.string.sums_cant_be_checked
                        }
                    ),
                    tag =
                        when (adds) {
                            "1" -> t(R.string.adds_up)
                            "0" -> t(R.string.doesnt_add)
                            else -> null
                        },
                    tagTone = if (adds == "1") Tone.GOOD else Tone.BAD,
                )
            }
            block { Crop(image, o.r["total"]?.box) }
            block {
                Rows(
                    { FoundLine("date", o.r["date"], if (o.done) null else ({ fix = "date" })) },
                    *listOf("goods", "less", "tax", "freight", "round", "total")
                        .filter { k -> o.r[k] != null || k in setOf("total", "tax") }
                        .map { k -> @Composable { FoundLine(k, o.r[k], if (o.done) null else ({ fix = k })) } }
                        .toTypedArray(),
                    o.r["rate"]?.let { r -> { Line(t(R.string.gst_rate), value = pct(r.value.toIntOrNull())) } },
                )
            }
            if (calc != null && total != null)
                block {
                    Rows(
                        { Line(t(R.string.worked_out), value = rs(calc)) },
                        {
                            Line(
                                t(R.string.difference_),
                                value = rs(total - calc, true),
                                valueTone = if ((total - calc).paise in -99..99) Tone.GOOD else Tone.BAD,
                            )
                        },
                    )
                }
            if (adds == "0")
                block {
                    Note(
                        t(R.string.sums_dont_fit_note),
                        Sym.Warning,
                        Tone.WARN,
                        action = { SmallButton(t(R.string.lines_), { go(Scr.S310, o.s.id) }) },
                    )
                }
            if (v("paid") != null || v("open") != null)
                block {
                    Rows(
                        { FoundLine("paid", o.r["paid"], if (o.done) null else ({ fix = "paid" })) },
                        { FoundLine("open", o.r["open"], if (o.done) null else ({ fix = "open" })) },
                    )
                }
            block { m.Refusal() }
        }
        fix?.let { FixSheet(o, it, image, m) { fix = null } }
    }

/** The whole page with a frame around every word. A tap says what was read there, and a word can be given a meaning. */
@Composable
private fun Overlay(arg: String?) =
    Opened(Scr.S315, arg) { o ->
        val go = LocalGo.current
        val m = model()
        val a = LocalActions.current
        val shell = LocalShell.current
        var n by rememberSaveable { mutableIntStateOf(0) }
        val image = pageOf(o.s, n)
        var on by remember(n) { mutableStateOf<Int?>(null) }
        val words = o.r.pages.getOrNull(n)?.words.orEmpty()
        val clear = words.count { it.sure >= 80 }
        val good = Wl.color.good
        val warn = Wl.color.warn
        val bad = Wl.color.bad
        val mark = Wl.color.accent
        val say = t(R.string.words_on_page, words.size)
        val copied = t(R.string.copied)
        val keys =
            when (o.s.kind) {
                in SLIPS -> listOf("amount", "payee", "vpa", "ref", "date")
                ScanKind.GIFT_ENVELOPE -> listOf("person", "amount", "place", "note")
                in BILLS,
                ScanKind.QUOTATION,
                ScanKind.CONTRACT -> listOf("vendor", "invoice", "date", "total", "tax", "gstin")
                else -> listOf("date", "vendor", "amount")
            }
        Page(
            Scr.S315,
            bottom = {
                MainButton(
                    t(R.string.go_on),
                    {
                        if (
                            o.s.kind in BILLS ||
                                o.s.kind in SLIPS ||
                                o.s.kind == ScanKind.GIFT_ENVELOPE ||
                                o.s.kind == ScanKind.GROCERY_LIST
                        )
                            go.check(o.s)
                        else go(Scr.S322, o.s.id)
                    },
                    icon = Sym.ArrowForward,
                )
            },
        ) {
            block {
                Figure(
                    t(R.string.visual_token_overlay),
                    "$clear / ${words.size}",
                    t(R.string.overlay_note),
                    unit = t(R.string.clear_),
                )
            }
            if (o.s.sheets.size > 1)
                block { Chips { o.s.sheets.indices.forEach { i -> Chip((i + 1).toString(), i == n, { n = i }) } } }
            block {
                val i = image
                if (i == null)
                    Box(
                        Modifier.fillMaxWidth().height(320.dp).background(Wl.color.tone, Radius.card),
                        Alignment.Center,
                    ) {
                        Icon(Sym.Image, 32.dp, Wl.color.outline)
                    }
                else {
                    val im = remember(i) { i.asImageBitmap() }
                    Canvas(
                        Modifier.fillMaxWidth()
                            .aspectRatio(i.width / i.height.toFloat())
                            .clip(Radius.field)
                            .background(androidx.compose.ui.graphics.Color.White)
                            .semantics { contentDescription = say }
                            .pointerInput(words) {
                                detectTapGestures { p ->
                                    val x = p.x / size.width * 10_000
                                    val y = p.y / size.height * 10_000
                                    on =
                                        words.indices
                                            .filter { k ->
                                                words[k].let {
                                                    x >= it.x - 60 &&
                                                        x <= it.right + 60 &&
                                                        y >= it.y - 40 &&
                                                        y <= it.bottom + 40
                                                }
                                            }
                                            .minByOrNull { words[it].w }
                                }
                            }
                    ) {
                        drawImage(
                            im,
                            IntOffset.Zero,
                            IntSize(im.width, im.height),
                            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                        )
                        words.forEachIndexed { k, w ->
                            drawRoundRect(
                                if (k == on) mark else if (w.sure >= 80) good else if (w.sure >= 55) warn else bad,
                                Offset(w.x / 10_000f * size.width - 2, w.y / 10_000f * size.height - 2),
                                Size(w.w / 10_000f * size.width + 4, w.h / 10_000f * size.height + 4),
                                CornerRadius(4f),
                                Stroke((if (k == on) 3 else 1).dp.toPx()),
                            )
                        }
                    }
                }
            }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.kind),
                            o.s.kind.label(),
                            plainSub = true,
                            tag = if (o.r.kindSure >= 80) null else t(R.string.please_check),
                            tagTone = Tone.WARN,
                            icon = o.s.kind.icon,
                            iconTone = Tone.SOFT,
                        )
                    },
                    { Line(t(R.string.read_clearly), value = clear.toString(), valueTone = Tone.GOOD) },
                    {
                        Line(
                            t(R.string.look_there),
                            value = (words.size - clear).toString(),
                            valueTone = if (clear == words.size) Tone.GOOD else Tone.WARN,
                        )
                    },
                    {
                        Line(
                            t(R.string.text_on_the_paper),
                            t(R.string.copy_it),
                            plainSub = true,
                            icon = Sym.TextSnippet,
                            iconTone = Tone.SOFT,
                            onClick = {
                                a.copy(o.s.text)
                                shell.say(copied)
                            },
                        )
                    },
                )
            }
            if (!o.done) block { KindPicker(o) }
            block { m.Refusal() }
        }
        on?.let { k ->
            words.getOrNull(k)?.let { w ->
                Sheet(t(R.string.read_here), { on = null }) {
                    Crop(image, w.box)
                    Txt(w.t, Wl.type.titleL)
                    Txt(t(R.string.sure_percent, w.sure), Wl.type.label, Wl.color.soft)
                    if (!o.done) {
                        val line =
                            remember(k) { Row.of(o.r.pages[n], n).firstOrNull { r -> w in r.words }?.text ?: w.t }
                        Txt(t(R.string.this_is_the), Wl.type.label, Wl.color.soft)
                        Chips {
                            keys.forEach { key ->
                                Chip(
                                    t(fieldName(key)),
                                    false,
                                    {
                                        val v =
                                            when (key) {
                                                "total",
                                                "amount",
                                                "tax" -> Numerals.parse(w.t)?.plain
                                                "date" -> Dates.all(line).firstOrNull()?.date?.toString()
                                                "vendor",
                                                "payee",
                                                "person",
                                                "place",
                                                "note" -> line
                                                "gstin" -> Gstin.find(line)?.first
                                                else -> w.t.trim(':', '.', ',')
                                            }
                                        if (v != null)
                                            m.edit(o.s) { r ->
                                                r.copy(
                                                    found =
                                                        r.found.filter { it.key != key } +
                                                            Found(key, v, 100, n, w.box, w.t, fixed = true)
                                                )
                                            }
                                        on = null
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

/** Says what kind of paper it is, and reads it again as such. */
@Composable
internal fun KindPicker(o: Open) {
    val desk = scanner().desk
    val m = model()
    val f = rememberForm("kind${o.s.id}${o.s.kind}") { mapOf("k" to o.s.kind.name) }
    f.Pick("k", t(R.string.its_really_a), ScanKind.entries.map { Option(it.name, it.label(), icon = it.icon) }) { k ->
        m.run { desk.again(o.s, ScanKind.valueOf(k)) }
    }
}

@Composable
private fun Queue() {
    val go = LocalGo.current
    val p = papers() ?: return Loading(Scr.S316)
    val busy = scanner().desk.now.now()
    val l = p.scans.filter { it.status == ScanStatus.REVIEW || it.status == ScanStatus.UNREADABLE }.sortedBy { it.at }
    val ready = l.count { s ->
        s.status == ScanStatus.REVIEW &&
            s.reading.let { r ->
                r.doubtful.none { it.key in SHOWN } && r.doubtfulItems.isEmpty() && r.value("adds") != "0"
            }
    }
    Page(
        Scr.S316,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.scan_a_paper), { go(Scr.S302) }, it, Sym.PhotoCamera, Kind.OUTLINE) },
                { MainButton(t(R.string.enter_ready_ones), { go(Scr.S326) }, it, Sym.DoneAll, enabled = ready > 0) },
            )
        },
    ) {
        block {
            Figure(t(R.string.human_in_the_loop_verification), t(R.string.to_check_n, l.size), t(R.string.queue_note))
        }
        if (busy != null) block { Reading(busy) { go(Scr.S323) } }
        if (l.isEmpty())
            block {
                Empty(Sym.FactCheck, t(R.string.all_checked), t(R.string.nothing_to_check_note), actionIcon = null)
            }
        else rows(l, { it.id }) { ScanLine(it) }
    }
}

/** The paper above, the values below. Whichever value is chosen, the picture shows where it stands. */
@Composable
private fun Editor(arg: String?) =
    Opened(Scr.S317, arg, BILLS + ScanKind.QUOTATION + ScanKind.CONTRACT) { o ->
        val go = LocalGo.current
        val m = model()
        val desk = scanner().desk
        val image = pageOf(o.s, 0)
        var on by rememberSaveable { mutableStateOf("total") }
        var fix by rememberSaveable { mutableStateOf<String?>(null) }
        val keys =
            listOf("vendor", "date", "invoice", "total", "tax", "less", "paid", "open").filter {
                it in setOf("vendor", "date", "total", "invoice") || o.r[it] != null
            }
        val drop =
            rememberAsk(t(R.string.drop_this_scan), t(R.string.drop_this_scan_note), t(R.string.drop_), true) {
                m.run { desk.discard(o.s) }
                go.back()
            }
        val twin = o.l.twins.firstOrNull()
        Page(
            Scr.S317,
            bottom =
                if (o.done)
                    ({
                        MainButton(
                            t(R.string.open_entry),
                            { go(Scr.S322, o.s.id) },
                            icon = Sym.ArrowForward,
                            kind = Kind.OUTLINE,
                        )
                    })
                else
                    ({
                        ButtonPair(
                            {
                                MainButton(
                                    if (o.flags > 0) t(R.string.look_at_n, o.flags) else t(R.string.divide_it),
                                    { if (o.flags > 0) go(Scr.S318, o.s.id) else go(Scr.S320, o.s.id) },
                                    it,
                                    if (o.flags > 0) Sym.Flaky else Sym.CallSplit,
                                    Kind.OUTLINE,
                                )
                            },
                            {
                                MainButton(
                                    t(R.string.go_on),
                                    { go(Scr.S322, o.s.id) },
                                    it,
                                    Sym.ArrowForward,
                                    enabled = o.amount != null,
                                )
                            },
                        )
                    }),
        ) {
            block {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Crop(image, o.r[on]?.box, Modifier.height(150.dp), { go(Scr.S315, o.s.id) })
                    Txt(
                        o.r[on]?.raw?.let { t(R.string.printed_as, it) } ?: t(R.string.not_found_on_paper),
                        Wl.type.label,
                        Wl.color.soft,
                        maxLines = 2,
                    )
                }
            }
            block {
                Figure(
                    o.s.kind.label(),
                    o.amount?.let { rs(it) } ?: "—",
                    o.name,
                    tag =
                        when (o.r.value("adds")) {
                            "1" -> t(R.string.adds_up)
                            "0" -> t(R.string.doesnt_add)
                            else -> null
                        },
                    tagTone = if (o.r.value("adds") == "1") Tone.GOOD else Tone.BAD,
                )
            }
            if (twin != null)
                block {
                    Note(
                        t(R.string.maybe_entered_already, twin.title, rs(twin.amount), dayMonth(twin.date)),
                        Sym.ContentCopy,
                        Tone.WARN,
                        action = {
                            SmallButton(t(R.string.compare), { go(Scr.S330, "${o.s.id}:${twin.kind}:${twin.id}") })
                        },
                    )
                }
            block {
                Rows(
                    *keys
                        .map { k ->
                            @Composable {
                                FoundLine(k, o.r[k], if (o.done) null else ({ if (on == k) fix = k else on = k }))
                            }
                        }
                        .toTypedArray()
                )
            }
            block { Txt(t(R.string.tap_twice_note), Wl.type.label, Wl.color.soft) }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.lines_),
                            value = o.r.items.count { !it.gone }.toString(),
                            arrow = true,
                            onClick = { go(Scr.S310, o.s.id) },
                        )
                    },
                    { Line(t(R.string.vendor_and_gst_number), arrow = true, onClick = { go(Scr.S313, o.s.id) }) },
                    { Line(t(R.string.date_amount_and_tax), arrow = true, onClick = { go(Scr.S314, o.s.id) }) },
                    {
                        Line(
                            t(R.string.category_and_ceremony),
                            o.b.category(o.categoryId).label(),
                            plainSub = true,
                            arrow = true,
                            onClick = { go(Scr.S319, o.s.id) },
                        )
                    },
                )
            }
            if (!o.done) {
                block { KindPicker(o) }
                block { LinkText(t(R.string.drop_this_scan), drop, tone = Tone.SOFT) }
            }
            block { m.Refusal() }
        }
        fix?.let { FixSheet(o, it, image, m) { fix = null } }
    }

/** Only what wasn't read clearly, one after the other, each with the strip of paper and what else it could be. */
@Composable
private fun Doubts(arg: String?) =
    Opened(Scr.S318, arg) { o ->
        val go = LocalGo.current
        val m = model()
        val image = pageOf(o.s, 0)
        val l = o.r.doubtful.filter { it.key in SHOWN }
        val lines = o.r.items.withIndex().filter { (_, x) -> !x.gone && !x.fixed && x.sure < Reading.SURE }
        val done = o.r.found.count { it.fixed } + o.r.items.count { it.fixed }
        var fix by rememberSaveable { mutableStateOf<String?>(null) }
        var line by rememberSaveable { mutableStateOf<Int?>(null) }
        Page(
            Scr.S318,
            bottom = {
                MainButton(
                    t(R.string.go_on),
                    { go.check(o.s) },
                    icon = Sym.ArrowForward,
                    kind = if (l.isEmpty() && lines.isEmpty()) Kind.PRIMARY else Kind.OUTLINE,
                )
            },
        ) {
            block {
                Figure(
                    t(R.string.smart_disambiguation),
                    if (l.isEmpty() && lines.isEmpty()) t(R.string.all_clear)
                    else t(R.string.places_n, l.size + lines.size),
                    t(R.string.doubts_note),
                    tone = if (l.isEmpty() && lines.isEmpty()) Tone.GOOD else Tone.PLAIN,
                )
            }
            if (l.isNotEmpty())
                cards(l, { it.key }) { f ->
                    Panel(padding = PaddingValues(12.dp)) {
                        Beside(gap = 0.dp) {
                            Caps(t(fieldName(f.key)), Modifier.weight(1f))
                            Tag(t(R.string.sure_percent, f.sure), tone(f.sure))
                        }
                        if (f.box != null && f.page == 0) Crop(image, f.box)
                        Chips {
                            (listOf(f.value) + f.options)
                                .distinct()
                                .filter { it.isNotBlank() }
                                .take(4)
                                .forEach { v ->
                                    SmallButton(
                                        shownValue(f.key, v),
                                        { m.edit(o.s) { it.with(f.key, v) } },
                                        kind = Kind.OUTLINE,
                                    )
                                }
                            SmallButton(t(R.string.type_it), { fix = f.key }, icon = Sym.Edit)
                        }
                    }
                }
            if (lines.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.lines_)) }
                rows(lines, { "l${it.index}" }) { (i, x) ->
                    Line(
                        x.name.ifBlank { t(R.string.no_name_read) },
                        x.raw,
                        plainSub = true,
                        value = money(x.amount)?.let { rs(it) } ?: "—",
                        tag = t(R.string.please_check),
                        tagTone = Tone.WARN,
                        onClick = { line = i },
                    )
                }
            }
            block { Rows({ Line(t(R.string.checked_by_you), value = done.toString(), valueTone = Tone.GOOD) }) }
            block { m.Refusal() }
        }
        fix?.let { FixSheet(o, it, image, m) { fix = null } }
        line?.let { i -> o.r.items.getOrNull(i)?.let { x -> LineFix(o, i, x, image, m) { line = null } } }
    }

@Composable
internal fun Why.text() =
    t(
        when (this) {
            Why.GSTIN -> R.string.why_gstin
            Why.UPI -> R.string.why_upi
            Why.PHONE -> R.string.why_phone
            Why.NAME -> R.string.why_name
            Why.RULE -> R.string.why_rule
            Why.BEFORE -> R.string.why_before
            Why.CONTRACT -> R.string.why_contract
            Why.KIND -> R.string.why_kind
            Why.WORDS -> R.string.why_words
            Why.DAY -> R.string.why_day
        }
    )

@Composable
private fun Tags(arg: String?) =
    Opened(Scr.S319, arg) { o ->
        val go = LocalGo.current
        val m = model()
        val f =
            rememberForm("tags${o.s.id}") {
                mapOf(
                    "category" to (o.categoryId ?: ""),
                    "ceremony" to (o.ceremonyId ?: ""),
                    "side" to (o.r.chosen["side"] ?: o.b.wedding.mode.defaultSide.name),
                )
            }
        fun put(k: String, v: String) = m.edit(o.s) { it.copy(chosen = it.chosen + (k to v)) }
        val c = o.l.category
        val y = o.l.ceremony
        Page(
            Scr.S319,
            bottom = {
                ButtonPair(
                    {
                        MainButton(
                            t(R.string.divide_it),
                            { go(Scr.S320, o.s.id) },
                            it,
                            Sym.CallSplit,
                            Kind.OUTLINE,
                            !o.done,
                        )
                    },
                    { MainButton(t(R.string.go_on), { go(Scr.S322, o.s.id) }, it, Sym.ArrowForward) },
                )
            },
        ) {
            block {
                Figure(
                    t(R.string.context_aware_classification),
                    o.b.category(o.categoryId).label().let { if (it == Format.UNKNOWN) t(R.string.not_chosen) else it },
                    o.b.ceremony(o.ceremonyId).label(),
                )
            }
            block {
                Panel(gap = 12.dp) {
                    f.Pick(
                        "category",
                        t(R.string.category),
                        o.b.categories.filter { !it.archived }.map { Option(it.id, it.label()) },
                        hint = t(R.string.choose),
                    ) {
                        put("category", it)
                    }
                    if (c != null && f["category"] == c.id)
                        Txt(
                            c.why.text() + if (c.word.isNotEmpty()) " (“${c.word}”)" else "",
                            Wl.type.label,
                            Wl.color.soft,
                        )
                    f.Pick(
                        "ceremony",
                        t(R.string.ceremony),
                        o.b.ceremonies.map { Option(it.id, it.label(), it.date?.let { d -> day(d) }) },
                        none = t(R.string.whole_wedding),
                    ) {
                        put("ceremony", it)
                    }
                    if (y != null && f["ceremony"] == y.id) Txt(y.why.text(), Wl.type.label, Wl.color.soft)
                    if (o.b.wedding.mode == Mode.BOTH)
                        f.Pick(
                            "side",
                            t(R.string.whose_expense),
                            listOf(Side.SHARED, Side.GROOM, Side.BRIDE).map { Option(it.name, it.label()) },
                        ) {
                            put("side", it)
                        }
                }
            }
            if (y != null && f["ceremony"] != y.id)
                block {
                    Note(
                        t(R.string.maybe_ceremony, o.b.ceremony(y.id).label(), y.why.text()),
                        Sym.Event,
                        action = {
                            SmallButton(
                                t(R.string.take_),
                                {
                                    f["ceremony"] = y.id
                                    put("ceremony", y.id)
                                },
                            )
                        },
                    )
                }
            block { m.Refusal() }
            block { Note(t(R.string.never_by_name_note), Sym.Info) }
        }
    }

/** One bill for several ceremonies. The parts always come to the bill's total, to the last paisa. */
@Composable
private fun Divide(arg: String?) =
    Opened(Scr.S320, arg, BILLS, false) { o ->
        val go = LocalGo.current
        val m = model()
        val shell = LocalShell.current
        val saved = t(R.string.saved)
        val total = o.amount ?: Money.ZERO
        val all = o.b.ceremonies.filter { it.status != CeremonyStatus.CANCELLED }
        val f = rememberForm("divide${o.s.id}") { emptyMap() }
        val parts = all.map { it to (f.moneyOrZero("y${it.id}") ?: Money.ZERO) }
        val rest = total - parts.sumMoney { it.second }
        val category = o.categoryId
        val used = parts.filter { it.second.isPositive }
        fun post() {
            val date = Links.date(o.r) ?: o.b.today
            val list =
                used.map { it.first.id to it.second } + if (rest.isPositive) listOf(null to rest) else emptyList()
            m.send(
                f,
                {
                    shell.say(saved)
                    go.instead(Scr.S322, o.s.id)
                },
            ) { w, op ->
                m.ledger.postScanParts(
                    w,
                    op,
                    o.s.id,
                    list.map { (y, v) ->
                        NewExpense(
                            Expense(
                                newId(),
                                w,
                                o.r.chosen["side"]?.let { Side.valueOf(it) } ?: o.b.wedding.mode.defaultSide,
                                o.name.ifBlank { o.s.kind.name },
                                v,
                                date,
                                category!!,
                                y,
                                o.vendorId,
                                o.l.contract?.id,
                                invoiceNo = o.r.value("invoice"),
                                billed = true,
                            )
                        )
                    },
                    total,
                )
            }
        }
        Page(
            Scr.S320,
            bottom = {
                MainButton(
                    t(R.string.enter_n_expenses, used.size + if (rest.isPositive) 1 else 0),
                    ::post,
                    icon = Sym.Check,
                    busy = m.busy,
                    enabled = used.isNotEmpty() && !rest.isNegative && category != null,
                )
            },
        ) {
            block { Figure(t(R.string.single_invoice_multiple_events), rs(total), t(R.string.divide_by_ceremony_note)) }
            if (all.isEmpty())
                block {
                    Empty(
                        Sym.Event,
                        t(R.string.no_ceremonies_yet),
                        t(R.string.no_ceremonies_note),
                        t(R.string.choose_wedding_traditions),
                        Sym.Tune,
                    ) {
                        go(Scr.S341)
                    }
                }
            else {
                block {
                    Chips {
                        SmallButton(
                            t(R.string.in_equal_parts),
                            {
                                val p = total.split(all.map { 1L })
                                all.forEachIndexed { i, y -> f["y${y.id}"] = Form.text(p[i]) }
                            },
                            kind = Kind.OUTLINE,
                        )
                        SmallButton(
                            t(R.string.by_number_of_guests),
                            {
                                val n = all.map { (it.guestsExpected ?: 0).toLong() }
                                if (n.sum() > 0) {
                                    val p = total.split(n)
                                    all.forEachIndexed { i, y -> f["y${y.id}"] = Form.text(p[i]) }
                                }
                            },
                            kind = Kind.OUTLINE,
                            enabled = all.any { (it.guestsExpected ?: 0) > 0 },
                        )
                    }
                }
                block {
                    Panel(gap = 12.dp) {
                        all.forEach { y ->
                            f.MoneyBox(
                                "y${y.id}",
                                y.label() +
                                    (parts
                                        .first { it.first.id == y.id }
                                        .second
                                        .basisPointsOf(total)
                                        ?.takeIf { it > 0 }
                                        ?.let { " · " + share(it) } ?: ""),
                            )
                        }
                    }
                }
            }
            block {
                Rows({
                    Line(
                        t(R.string.whole_wedding),
                        t(R.string.rest_note),
                        plainSub = true,
                        value = rs(rest),
                        valueTone = if (rest.isNegative) Tone.BAD else Tone.PLAIN,
                    )
                })
            }
            if (rest.isNegative) block { Note(t(R.string.too_much_divided, rs(-rest)), Sym.Error, Tone.BAD) }
            if (category == null)
                block {
                    Note(
                        t(R.string.choose_category_first),
                        Sym.Warning,
                        Tone.WARN,
                        action = { SmallButton(t(R.string.choose), { go(Scr.S319, o.s.id) }) },
                    )
                }
            block { f.OtherIssues() }
        }
    }

@Composable
private fun MatchVendor(arg: String?) =
    Opened(Scr.S321, arg) { o ->
        val go = LocalGo.current
        val m = model()
        val v = o.b.vendor(o.vendorId)
        val best = o.l.vendors.find { it.id == v?.id }
        val line = o.b.vendorLine(v?.id)
        val deal = o.l.contract
        val left = deal?.let(o.b::unbilled)
        fun take(id: String) = m.edit(o.s) { it.copy(chosen = it.chosen + ("vendor" to id)) }
        val f = rememberForm("mv${o.s.id}${o.vendorId}") { mapOf("v" to (o.vendorId ?: "")) }
        Page(
            Scr.S321,
            bottom = {
                ButtonPair(
                    {
                        MainButton(t(R.string.new_vendor), { go(Scr.S313, o.s.id) }, it, Sym.Add, Kind.OUTLINE, !o.done)
                    },
                    { MainButton(t(R.string.go_on), { go(Scr.S322, o.s.id) }, it, Sym.ArrowForward) },
                )
            },
        ) {
            block {
                Figure(
                    t(R.string.contract_and_phone_linking),
                    best?.let { t(R.string.fits_percent, it.sure) }
                        ?: if (v != null) t(R.string.chosen_by_you) else t(R.string.no_match),
                    o.r.value("vendor").ifEmpty { o.r.value("payee") }.ifBlank { t(R.string.name_not_readable) },
                )
            }
            if (o.l.vendors.isNotEmpty())
                rows(o.l.vendors.take(5), { it.id }) { x ->
                    Line(
                        o.b.vendor(x.id)?.name.orEmpty(),
                        x.why.text(),
                        plainSub = true,
                        value = "${x.sure}%",
                        modifier = Modifier.semantics { selected = x.id == v?.id },
                        tag = if (x.id == v?.id) t(R.string.chosen) else null,
                        tagTone = Tone.GOOD,
                        onClick = if (o.done) null else ({ take(x.id) }),
                    )
                }
            if (!o.done)
                block {
                    Panel {
                        f.Pick(
                            "v",
                            t(R.string.or_another),
                            o.b.vendors.filter { !it.archived }.map { Option(it.id, it.name, it.trade) },
                            none = t(R.string.not_on_the_list),
                        ) {
                            take(it)
                        }
                    }
                }
            if (line != null)
                block {
                    Rows(
                        deal?.let { d ->
                            {
                                Line(
                                    t(R.string.contract),
                                    d.title,
                                    plainSub = true,
                                    value = rs(d.agreed),
                                    onClick = { go(Scr.S123, d.vendorId) },
                                )
                            }
                        },
                        if (left != null) ({ Line(t(R.string.not_billed_yet), value = rs(left)) }) else null,
                        if (left != null && o.amount != null)
                            ({
                                Line(
                                    t(R.string.after_this_bill),
                                    value = rs(left - o.amount!!),
                                    valueTone = if ((left - o.amount!!).isNegative) Tone.BAD else Tone.GOOD,
                                )
                            })
                        else null,
                        { Line(t(R.string.still_due), value = rs(line.billDue)) },
                        if (line.advance.isPositive)
                            ({ Line(t(R.string.advance_open_), value = rs(line.advance), valueTone = Tone.INFO) })
                        else null,
                    )
                }
            if (left != null && o.amount != null && (left - o.amount!!).isNegative)
                block { Note(t(R.string.more_than_agreed, rs(o.amount!! - left)), Sym.Warning, Tone.WARN) }
            block { m.Refusal() }
        }
    }

/** What entering would change, shown before it happens; and afterwards what was entered. */
@Composable private fun Post(arg: String?) = Opened(Scr.S322, arg) { o -> if (o.done) Posted(o) else Confirm(o) }

@Composable
private fun Confirm(o: Open) {
    val go = LocalGo.current
    val m = model()
    val b = o.b
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val sum = o.amount
    val money = o.s.kind in BILLS
    val learn = prefs().learnFromScans
    val f = rememberForm("post${o.s.id}") { b.payStart(false) + mapOf("paid" to (o.r.value("paid"))) }
    val category = o.categoryId
    val line = b.categoryLine(b.rootOf(category)?.id)
    val after = line?.let { it.sum.actual + (sum ?: Money.ZERO) }
    val over = line?.cap?.let { c -> after!! - c }?.takeIf { it.isPositive }
    val twin = o.l.twins.firstOrNull { it.sure >= 80 }
    val date = Links.date(o.r)
    fun send(double: Boolean = false, locked: Boolean = false) {
        if (sum == null || category == null) {
            f.issues = listOf(Issue(Problem.REQUIRED, if (sum == null) "amount" else "category"))
            return
        }
        m.send(f, { shell.say(saved) }) { w, op ->
            val side =
                o.r.chosen["side"]?.let { Side.valueOf(it) }
                    ?: b.contract(o.l.contract?.id)?.side
                    ?: b.wedding.mode.defaultSide
            val name =
                b.vendor(o.vendorId)?.name
                    ?: o.r.value("vendor").ifBlank { o.s.kind.name.lowercase().replace('_', ' ') }
            val e =
                Expense(
                    "scan-" + o.s.id,
                    w,
                    side,
                    name,
                    sum,
                    date ?: b.today,
                    category,
                    o.ceremonyId,
                    o.vendorId,
                    o.l.contract?.id,
                    invoiceNo = o.r.value("invoice"),
                    taxBp = o.r.value("rate").toIntOrNull(),
                    tax = money(o.r.value("tax"))?.takeIf { it.isPositive && it <= sum },
                    billed = true,
                )
            val lines =
                o.r.items
                    .filter { !it.gone && money(it.amount) != null }
                    .takeIf { l -> l.isNotEmpty() && l.sumMoney { money(it.amount)!! } == sum }
                    .orEmpty()
                    .mapIndexed { i, x ->
                        ExpenseLine(newId(), w, e.id, x.name, x.qty, x.unit, money(x.rate), money(x.amount)!!, i)
                    }
            m.ledger.postScan(
                w,
                op,
                o.s.id,
                NewExpense(
                    e,
                    lines,
                    payNow = f.paidNow(w, side, sum, date ?: b.today),
                    evenIfDouble = double,
                    evenIfLocked = locked,
                ),
                if (learn && o.vendorId != null)
                    ScanRule(
                        newId(),
                        w,
                        Links.pattern(o.r),
                        o.vendorId,
                        category,
                        o.r.chosen["ceremony"]?.ifBlank { null },
                    )
                else null,
            )
        }
    }
    val stop = f.issues.firstOrNull { it.problem == Problem.DUPLICATE || it.problem == Problem.CATEGORY_LOCKED }
    if (!money) return KeepPaper(o)
    Page(
        Scr.S322,
        bottom = {
            if (stop != null)
                MainButton(
                    t(R.string.save_anyway),
                    { send(stop.problem == Problem.DUPLICATE, true) },
                    icon = Sym.Warning,
                    kind = Kind.OUTLINE,
                    busy = m.busy,
                )
            MainButton(
                t(R.string.enter_in_ledger),
                { send() },
                icon = Sym.CheckCircle,
                busy = m.busy,
                enabled = sum != null && category != null,
            )
        },
    ) {
        block {
            Figure(
                t(R.string.atomic_ledger_commit),
                sum?.let { rs(it) } ?: "—",
                o.name.ifBlank { o.s.kind.label() },
                tag = if (o.flags > 0) t(R.string.flags_n, o.flags) else t(R.string.ready),
                tagTone = if (o.flags > 0) Tone.WARN else Tone.GOOD,
            )
        }
        block { ClosedNote() }
        if (o.flags > 0)
            block {
                Note(
                    t(R.string.still_unsure_note, o.flags),
                    Sym.Flaky,
                    Tone.WARN,
                    action = { SmallButton(t(R.string.look), { go(Scr.S318, o.s.id) }) },
                )
            }
        if (twin != null)
            block {
                Note(
                    t(R.string.maybe_entered_already, twin.title, rs(twin.amount), dayMonth(twin.date)),
                    Sym.ContentCopy,
                    Tone.WARN,
                    action = {
                        SmallButton(t(R.string.compare), { go(Scr.S330, "${o.s.id}:${twin.kind}:${twin.id}") })
                    },
                )
            }
        block {
            Rows(
                {
                    Line(
                        t(R.string.vendor),
                        o.b.vendor(o.vendorId)?.name ?: t(R.string.not_on_the_list),
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S321, o.s.id) },
                    )
                },
                {
                    Line(
                        t(R.string.category),
                        b.category(category).label().let { if (it == Format.UNKNOWN) t(R.string.not_chosen) else it },
                        plainSub = true,
                        tag = if (category == null) t(R.string.please_choose) else null,
                        tagTone = Tone.BAD,
                        arrow = true,
                        onClick = { go(Scr.S319, o.s.id) },
                    )
                },
                {
                    Line(
                        t(R.string.ceremony),
                        b.ceremony(o.ceremonyId).label(),
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S319, o.s.id) },
                    )
                },
                {
                    Line(
                        t(R.string.date),
                        date?.let { day(it) } ?: t(R.string.not_read_today_is_taken),
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S314, o.s.id) },
                    )
                },
                { Line(t(R.string.invoice_number), o.r.value("invoice").ifBlank { "—" }, plainSub = true) },
            )
        }
        if (line != null && sum != null) {
            block(gap = 8) { SectionTitle(t(R.string.what_changes)) }
            block {
                Rows(
                    {
                        Line(
                            line.category.label(),
                            t(R.string.from_to, rs(line.sum.actual), rs(after)),
                            plainSub = true,
                            value = rs(sum, true),
                        )
                    },
                    line.cap?.let { c ->
                        {
                            Line(
                                t(R.string.cap),
                                if (over != null) t(R.string.over_by, rs(over))
                                else t(R.string.left_of_cap, rs(c - after!!)),
                                plainSub = true,
                                value = rs(c),
                                valueTone = if (over != null) Tone.BAD else Tone.PLAIN,
                            )
                        }
                    },
                    {
                        Line(
                            t(R.string.all_expenses),
                            t(R.string.from_to, rs(b.total.actual), rs(b.total.actual + sum)),
                            plainSub = true,
                        )
                    },
                )
            }
        }
        block {
            Panel(gap = 12.dp) {
                f.PayNow(b, sum ?: Money.ZERO, t(R.string.paid_already), t(R.string.scan_unpaid_note))
            }
        }
        if (learn && o.vendorId != null) block { Txt(t(R.string.will_be_remembered), Wl.type.label, Wl.color.soft) }
        block { f.OtherIssues(*PAY_FIELDS) }
    }
}

/** Papers without money to enter: they are kept where they belong. */
@Composable
private fun KeepPaper(o: Open) {
    val go = LocalGo.current
    val m = model()
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val b = o.b
    val vendor = o.s.kind == ScanKind.QUOTATION || o.s.kind == ScanKind.CONTRACT
    val f =
        rememberForm("keep${o.s.id}") {
            mapOf("vendor" to (o.vendorId ?: ""), "title" to (o.r.value("vendor").ifBlank { "" }))
        }
    val a = LocalActions.current
    val image = pageOf(o.s, 0)
    val title = o.s.kind.label()
    fun keep() =
        m.send(f, { shell.say(saved) }) { w, op ->
            if (vendor && f["vendor"].isNotBlank()) {
                val deal = b.contracts.find { it.vendorId == f["vendor"] && it.documentId == null }
                if (o.s.kind == ScanKind.CONTRACT && deal != null)
                    m.ledger.attachScan(w, op, o.s.id, "contract", deal.id)
                else m.ledger.attachScan(w, op, o.s.id, "vendor", f["vendor"])
            } else
                m.registry.saveAll(
                    w,
                    op,
                    o.s.documentIds
                        .mapNotNull { o.p.document(it) }
                        .map { it.copy(title = f["title"].ifBlank { title }, linkKind = "", linkId = null) } +
                        o.s.copy(
                            status = ScanStatus.POSTED,
                            resultKind = "document",
                            resultId = o.s.documentIds.firstOrNull(),
                        ),
                )
        }
    Page(
        Scr.S322,
        bottom = { MainButton(t(R.string.keep_in_the_vault), ::keep, icon = Sym.FolderShared, busy = m.busy) },
    ) {
        block { Figure(title, o.name.ifBlank { t(R.string.paper_) }, t(R.string.keeps_no_money_note)) }
        block { Crop(image, null, Modifier.height(180.dp), { go(Scr.S315, o.s.id) }) }
        block {
            Panel(gap = 12.dp) {
                if (vendor)
                    f.Pick(
                        "vendor",
                        t(R.string.vendor),
                        b.vendors.filter { !it.archived }.map { Option(it.id, it.name, it.trade) },
                        none = t(R.string.not_on_the_list),
                    )
                f.Text("title", t(R.string.name), hint = title, last = true)
            }
        }
        if (vendor && o.amount != null)
            block {
                Rows(
                    { Line(t(R.string.amount_named), value = rs(o.amount)) },
                    if (f["vendor"].isNotBlank())
                        ({
                            Line(
                                t(
                                    if (o.s.kind == ScanKind.CONTRACT) R.string.write_the_contract
                                    else R.string.compare_quotes
                                ),
                                arrow = true,
                                onClick = {
                                    go(if (o.s.kind == ScanKind.CONTRACT) Scr.S123 else Scr.S120, f["vendor"])
                                },
                            )
                        })
                    else null,
                )
            }
        if (o.s.kind == ScanKind.GUEST_LIST)
            block {
                Rows({
                    Line(
                        t(R.string.take_over_the_guests),
                        t(R.string.families_read, o.r.items.size),
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S164, "s:${o.s.id}") },
                    )
                })
            }
        if (o.s.kind == ScanKind.NIKAHNAMA || o.s.kind == ScanKind.MAHR_AGREEMENT)
            block { Note(t(R.string.mahr_never_filled), Sym.Lock) }
        block { f.OtherIssues("title") }
    }
}

@Composable
private fun Posted(o: Open) {
    val go = LocalGo.current
    val e = o.b.expense(o.s.resultId)
    val pay = o.b.payment(o.s.resultId)
    val parts = o.b.expenses.filter { it.source == Source.SCAN && it.sourceId?.substringBefore(':') == o.s.id }
    val next = o.p.scans.filter { it.status == ScanStatus.REVIEW }.minByOrNull { it.at }
    val gone = e == null && pay == null && o.s.resultKind in setOf("expense", "payment")
    Page(
        Scr.S322,
        bottom = {
            if (next != null) MainButton(t(R.string.next_paper), { go.check(next) }, icon = Sym.ArrowForward)
            else MainButton(t(R.string.scan_a_paper), { go(Scr.S302) }, icon = Sym.PhotoCamera)
        },
    ) {
        block {
            Figure(t(R.string.atomic_ledger_commit), t(R.string.entered), o.amount?.let { rs(it) }, tone = Tone.GOOD)
        }
        val entries: List<@Composable () -> Unit> =
            if (parts.size > 1)
                parts.map { x ->
                    @Composable {
                        Line(
                            x.title,
                            o.b.ceremony(x.ceremonyId).label(),
                            plainSub = true,
                            value = rs(x.amount),
                            tag = t(R.string.entered),
                            tagTone = Tone.GOOD,
                            onClick = { go(Scr.S082, x.id) },
                        )
                    }
                }
            else
                listOfNotNull<@Composable () -> Unit>(
                    e?.let { x ->
                        {
                            Line(
                                t(R.string.expense),
                                x.title,
                                plainSub = true,
                                value = rs(x.amount),
                                tag = t(R.string.entered),
                                tagTone = Tone.GOOD,
                                onClick = { go(Scr.S082, x.id) },
                            )
                        }
                    },
                    pay?.let { x ->
                        {
                            Line(
                                t(R.string.payment),
                                x.payee,
                                plainSub = true,
                                value = rs(x.amount),
                                tag = x.status.label(),
                                tagTone = if (x.status == PaymentStatus.UNVERIFIED) Tone.WARN else Tone.GOOD,
                                onClick = { go(Scr.S093, x.id) },
                            )
                        }
                    },
                    if (o.s.resultKind == "gift")
                        ({
                            Line(
                                t(R.string.gifts_received),
                                tag = t(R.string.entered),
                                tagTone = Tone.GOOD,
                                onClick = { go(Scr.S225, o.s.resultId) },
                            )
                        })
                    else null,
                    if (o.s.resultKind == "purchase")
                        ({
                            Line(
                                t(R.string.grocery_bill),
                                tag = t(R.string.entered),
                                tagTone = Tone.GOOD,
                                onClick = { go(Scr.G15, "p:${o.s.resultId}") },
                            )
                        })
                    else null,
                    if (o.s.resultKind == "needs")
                        ({
                            Line(
                                t(R.string.shopping_list_),
                                tag = t(R.string.entered),
                                tagTone = Tone.GOOD,
                                onClick = { go(Scr.G08) },
                            )
                        })
                    else null,
                )
        block {
            Rows(
                *entries.toTypedArray(),
                (e?.vendorId ?: pay?.vendorId)?.let { v ->
                    o.b.vendorLine(v)?.let { l ->
                        {
                            Line(
                                l.vendor.name,
                                t(R.string.still_due),
                                plainSub = true,
                                value = rs(l.billDue),
                                onClick = { go(Scr.S119, v) },
                            )
                        }
                    }
                },
                o.s.documentIds.firstOrNull()?.let { d ->
                    {
                        Line(
                            t(R.string.copy_in_the_vault),
                            tag = t(R.string.encrypted),
                            tagTone = Tone.GOOD,
                            onClick = { go(Scr.S279, d) },
                        )
                    }
                },
            )
        }
        if (gone) block { Note(t(R.string.entry_was_taken_back), Sym.Info, Tone.WARN) }
    }
}
