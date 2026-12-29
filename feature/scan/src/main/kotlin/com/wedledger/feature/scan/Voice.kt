package com.wedledger.feature.scan

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.*
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.reading.*
import com.wedledger.core.scan.*
import com.wedledger.core.ui.*

internal fun Screens.voice() {
    screen(Scr.S335) { Ear() }
    screen(Scr.S336) { Parser(it) }
    screen(Scr.S337) { Confirm(it) }
}

private fun vendor(b: Books, s: Spoken): Vendor? =
    b.vendors
        .filter { !it.archived && s.title.isNotBlank() }
        .map {
            it to
                maxOf(
                    Names.match(it.name, s.title),
                    if (it.trade.isNotBlank()) Names.match(it.trade, s.title) - 8 else 0,
                )
        }
        .maxByOrNull { it.second }
        ?.takeIf { it.second >= 78 }
        ?.first

private fun category(b: Books, s: Spoken, v: Vendor?): String? =
    (b.expenses
            .filter { v != null && it.vendorId == v.id }
            .groupingBy { it.categoryId }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key ?: s.category.ifBlank { null }?.let { Catalogue.categoryId(b.wedding.id, it) })
        ?.takeIf { b.category(it) != null }

/**
 * Speaking an expense. Only the recognizer on the phone itself is used; where there is none, the page says so and
 * offers typing.
 */
@Composable
private fun Ear() {
    val go = LocalGo.current
    val ear = scanner().voice
    val c = LocalContext.current
    val a = LocalActions.current
    var lang by rememberSaveable { mutableStateOf(if (true) null as Lang? else null) }
    val now = lang ?: LocalLang.current
    val state by produceState(Speech.UNKNOWN, now) { value = ear.state(now) }
    var on by remember { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    var level by remember { mutableFloatStateOf(0f) }
    var trouble by remember { mutableStateOf<Heard.Failed.Why?>(null) }
    var refused by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { ear.stop() } }
    fun start() {
        trouble = null
        text = ""
        on = true
        ear.listen(now) { h ->
            when (h) {
                is Heard.Loud -> level = h.level
                is Heard.So -> {
                    text = h.text
                    if (h.done) {
                        on = false
                        go(Scr.S337, h.text.take(300))
                    }
                }
                is Heard.Failed -> {
                    on = false
                    trouble = h.why
                }
            }
        }
    }
    val ask =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (it) start() else refused = true
        }
    val able = ear.isThere && state != Speech.NO
    Page(
        Scr.S335,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.type_it), { go(Scr.S336) }, it, Sym.Edit, Kind.OUTLINE) },
                {
                    MainButton(
                        t(if (on) R.string.stop else R.string.speak),
                        {
                            if (on) {
                                ear.stop()
                                on = false
                            } else if (
                                ContextCompat.checkSelfPermission(c, Manifest.permission.RECORD_AUDIO) ==
                                    PackageManager.PERMISSION_GRANTED
                            )
                                start()
                            else ask.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        it,
                        if (on) Sym.Stop else Sym.Mic,
                        enabled = able,
                    )
                },
            )
        },
    ) {
        block {
            Figure(
                t(R.string.hands_free_expense_capture),
                if (now == Lang.HI) "हिन्दी" else "English",
                t(R.string.voice_note),
            )
        }
        block {
            Chips {
                Chip("English · Hinglish", now == Lang.EN, { lang = Lang.EN })
                Chip("हिन्दी", now == Lang.HI, { lang = Lang.HI })
            }
        }
        if (on || text.isNotBlank())
            block {
                Panel(gap = 12.dp) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Sym.GraphicEq, 20.dp, if (on) Wl.color.accent else Wl.color.soft)
                        Txt(t(if (on) R.string.listening else R.string.heard), Wl.type.label, Wl.color.soft)
                    }
                    if (on) Meter(level to Tone.ACCENT)
                    Txt(text.ifBlank { "…" }, Wl.type.titleL)
                }
            }
        trouble?.let { w ->
            block {
                Note(
                    t(
                        when (w) {
                            Heard.Failed.Why.NOTHING -> R.string.heard_nothing
                            Heard.Failed.Why.NO_LANGUAGE -> R.string.no_speech_language
                            Heard.Failed.Why.BUSY -> R.string.microphone_busy
                            Heard.Failed.Why.NO_PERMISSION -> R.string.microphone_refused
                            else -> R.string.voice_failed
                        }
                    ),
                    Sym.Info,
                    Tone.WARN,
                )
            }
        }
        if (refused)
            block {
                Note(
                    t(R.string.microphone_refused),
                    Sym.Mic,
                    Tone.WARN,
                    action = { SmallButton(t(R.string.open_app_settings), { a.appSettings() }) },
                )
            }
        if (!ear.isThere) block { Note(t(R.string.no_speech_on_phone), Sym.MicOff, Tone.WARN) }
        else
            block {
                Rows({
                    Line(
                        t(R.string.on_device_speech),
                        t(
                            when (state) {
                                Speech.READY -> R.string.speech_ready
                                Speech.CAN_LOAD -> R.string.speech_can_load
                                Speech.LOADING -> R.string.speech_loading
                                Speech.NO -> R.string.no_speech_language
                                Speech.UNKNOWN -> R.string.speech_unknown
                            }
                        ),
                        plainSub = true,
                        tag = if (state == Speech.READY) t(R.string.ready) else null,
                        tagTone = Tone.GOOD,
                        arrow = true,
                        onClick = { go(Scr.S338) },
                    )
                })
            }
        block(gap = 8) { SectionTitle(t(R.string.say_for_example)) }
        block {
            Rows(
                *(if (now == Lang.HI) listOf("हलवाई को पंद्रह हज़ार नकद दिए", "फूल वाले को ढाई हज़ार बाकी")
                    else listOf("Halwai ko 15 hazar cash diya", "Paid 4,500 UPI for flower garlands"))
                    .map { x -> @Composable { Line("“$x”", arrow = true, onClick = { go(Scr.S336, x) }) } }
                    .toTypedArray()
            )
        }
        block { Note(t(R.string.voice_stays_here), Sym.ShieldLock) }
    }
}

/** What the app understands of a sentence, spoken or typed. For trying out, and for typing quickly. */
@Composable
private fun Parser(arg: String?) {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S336)
    val f = rememberForm("say$arg") { mapOf("text" to arg.orEmpty()) }
    val s = remember(f["text"], b.today) { Spoken.parse(f["text"], b.today) }
    val v = vendor(b, s)
    val c = category(b, s, v)
    val some = f["text"].isNotBlank()
    Page(
        Scr.S336,
        bottom = {
            MainButton(
                t(R.string.go_on),
                { go(Scr.S337, f["text"].take(300)) },
                icon = Sym.ArrowForward,
                enabled = s.amount != null,
            )
        },
    ) {
        block {
            Figure(
                t(R.string.slot_extraction),
                s.amount?.let { rs(money(it.toPlainString())) } ?: "—",
                t(R.string.parser_note),
            )
        }
        block { f.Text("text", null, hint = "Halwai ko 15 hazar cash diya", lines = 2) }
        block {
            Rows(
                {
                    Line(
                        t(R.string.amount),
                        value = s.amount?.let { rs(money(it.toPlainString())) } ?: "—",
                        tag = if (some && s.amount == null) t(R.string.not_said) else null,
                        tagTone = Tone.WARN,
                    )
                },
                { Line(t(R.string.what_for), value = s.title.ifBlank { "—" }) },
                { Line(t(R.string.vendor), value = v?.name ?: "—") },
                {
                    Line(
                        t(R.string.category),
                        if (s.word.isNotBlank()) "“${s.word}”" else null,
                        value = c?.let { b.category(it).label() } ?: "—",
                    )
                },
                {
                    Line(
                        t(R.string.payment_mode),
                        value = s.method.ifBlank { null }?.let { Method.valueOf(it).label() } ?: "—",
                    )
                },
                { Line(t(R.string.paid_already), value = t(if (s.paid) R.string.yes else R.string.not_said)) },
                { Line(t(R.string.date), value = s.date?.let { day(it) } ?: t(R.string.today)) },
            )
        }
        block(gap = 8) { SectionTitle(t(R.string.words_for_numbers)) }
        block {
            Rows(
                *listOf(
                        "sawa lakh" to "1,25,000",
                        "dhai hazar" to "2,500",
                        "paune do lakh" to "1,75,000",
                        "साढ़े तीन हज़ार" to "3,500",
                    )
                    .map { (w, n) -> @Composable { Line(w, value = "₹$n", onClick = { f["text"] = w }) } }
                    .toTypedArray()
            )
        }
    }
}

/** The spoken entry, to be looked at before anything is saved. */
@Composable
private fun Confirm(arg: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S337)
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val s = remember(arg) { Spoken.parse(arg.orEmpty(), b.today) }
    val v = remember(arg) { vendor(b, s) }
    val f =
        rememberForm("voice$arg") {
            b.payStart(s.paid) +
                mapOf(
                    "id" to newId(),
                    "amount" to s.amount?.toPlainString().orEmpty(),
                    "title" to s.title,
                    "vendor" to (v?.id ?: ""),
                    "category" to (category(b, s, v) ?: ""),
                    "date" to (s.date ?: b.today).toString(),
                    "ceremony" to "",
                    "side" to b.wedding.mode.defaultSide.name,
                    "method" to s.method.ifBlank { Method.UPI.name },
                )
        }
    val amount = f.money("amount")
    fun send(double: Boolean = false) {
        f.issues =
            listOfNotNull(
                if (amount == null) Issue(Problem.NOT_A_NUMBER, "amount") else null,
                if (f["category"].isBlank()) Issue(Problem.REQUIRED, "category") else null,
            )
        if (f.issues.isNotEmpty()) return
        val day = f.date("date") ?: b.today
        val side = f.enum("side", b.wedding.mode.defaultSide)
        m.send(
            f,
            { id ->
                shell.say(saved)
                go.instead(Scr.S082, id)
            },
        ) { w, op ->
            m.ledger.addExpense(
                w,
                op,
                NewExpense(
                    Expense(
                        f["id"],
                        w,
                        side,
                        f["title"].trim().ifBlank { b.vendor(f.or("vendor"))?.name ?: arg.orEmpty().take(60) },
                        amount!!,
                        day,
                        f["category"],
                        f.or("ceremony"),
                        f.or("vendor"),
                        source = Source.VOICE,
                        note = arg?.let { "“${it.take(200)}”" }.orEmpty(),
                    ),
                    payNow = f.paidNow(w, side, amount, day),
                    evenIfDouble = double,
                ),
            )
        }
    }
    Page(
        Scr.S337,
        bottom = {
            if (f.issues.any { it.problem == Problem.DUPLICATE })
                MainButton(
                    t(R.string.save_anyway),
                    { send(true) },
                    icon = Sym.Warning,
                    kind = Kind.OUTLINE,
                    busy = m.busy,
                )
            ButtonPair(
                { MainButton(t(R.string.say_it_again), { go.instead(Scr.S335) }, it, Sym.Mic, Kind.OUTLINE) },
                { MainButton(t(R.string.save), { send() }, it, Sym.CheckCircle, busy = m.busy) },
            )
        },
    ) {
        block { ClosedNote() }
        if (!arg.isNullOrBlank()) block { Note("“$arg”", Sym.GraphicEq) }
        block { f.Amount("amount", t(R.string.expense_amount)) }
        if (s.amount == null) block { Note(t(R.string.no_amount_heard), Sym.Info, Tone.WARN) }
        block {
            Panel(gap = 12.dp) {
                f.Text("title", t(R.string.description), hint = t(R.string.what_was_it_for))
                f.Pick(
                    "category",
                    t(R.string.category),
                    b.categories.filter { !it.archived }.map { Option(it.id, it.label()) },
                )
                f.Pick(
                    "vendor",
                    t(R.string.vendor),
                    b.vendors.filter { !it.archived }.map { Option(it.id, it.name, it.trade) },
                    none = t(R.string.none),
                )
                Beside(align = Alignment.Top) {
                    f.Date("date", t(R.string.date), Modifier.weight(1f))
                    f.Pick(
                        "ceremony",
                        t(R.string.ceremony),
                        b.ceremonies.map { Option(it.id, it.label()) },
                        Modifier.weight(1f),
                        none = t(R.string.whole_wedding),
                    )
                }
                if (b.wedding.mode == Mode.BOTH)
                    f.Pick(
                        "side",
                        t(R.string.whose_expense),
                        listOf(Side.SHARED, Side.GROOM, Side.BRIDE).map { Option(it.name, it.label()) },
                    )
            }
        }
        block {
            Panel(gap = 12.dp) {
                f.PayNow(
                    b,
                    amount ?: Money.ZERO,
                    t(R.string.paid_already),
                    t(if (s.paid) R.string.you_said_paid else R.string.you_didnt_say_paid),
                )
            }
        }
        block { f.OtherIssues("amount", "category", "date", *PAY_FIELDS) }
    }
}
