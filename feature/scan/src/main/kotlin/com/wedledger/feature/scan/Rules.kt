package com.wedledger.feature.scan

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wedledger.core.data.*
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.scan.*
import com.wedledger.core.ui.*

internal fun Screens.rules() {
    screen(Scr.S338) { Packs() }
    screen(Scr.S339) { Learned() }
    screen(Scr.S340) { Private() }
}

/** What reads and listens on this phone. The letters are part of the app; the ear belongs to Android. */
@Composable
private fun Packs() {
    val shell = LocalShell.current
    val asked = t(R.string.android_was_asked)
    val go = LocalGo.current
    val x = scanner()
    val a = LocalActions.current
    var turn by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        turn++
        onPauseOrDispose {}
    }
    val en by produceState(Speech.UNKNOWN, turn) { value = x.voice.state(Lang.EN) }
    val hi by produceState(Speech.UNKNOWN, turn) { value = x.voice.state(Lang.HI) }
    val c = LocalContext.current
    val size = remember {
        runCatching {
                java.io.File(c.applicationInfo.sourceDir).length() +
                    c.applicationInfo.splitSourceDirs.orEmpty().sumOf { java.io.File(it).length() }
            }
            .getOrDefault(0L)
    }
    fun word(s: Speech) =
        when (s) {
            Speech.READY -> R.string.ready
            Speech.CAN_LOAD -> R.string.can_be_loaded
            Speech.LOADING -> R.string.being_loaded
            Speech.NO -> R.string.not_on_this_phone
            Speech.UNKNOWN -> R.string.try_it
        }
    Page(
        Scr.S338,
        bottom = { MainButton(t(R.string.test_reading), { go(Scr.S309) }, icon = Sym.PlayArrow, kind = Kind.OUTLINE) },
    ) {
        block {
            Figure(
                t(R.string.local_language_packs),
                Actions.size(size),
                t(R.string.packs_note),
                unit = t(R.string.whole_app),
            )
        }
        block(gap = 8) { SectionTitle(t(R.string.reading)) }
        block {
            Rows(
                {
                    Line(
                        t(R.string.latin_letters),
                        t(R.string.latin_letters_note),
                        plainSub = true,
                        tag = t(R.string.installed),
                        tagTone = Tone.GOOD,
                    )
                },
                {
                    Line(
                        t(R.string.devanagari_letters),
                        t(R.string.devanagari_letters_note),
                        plainSub = true,
                        tag = t(R.string.installed),
                        tagTone = Tone.GOOD,
                    )
                },
                {
                    Line(
                        t(R.string.urdu_and_arabic),
                        t(R.string.urdu_and_arabic_note),
                        plainSub = true,
                        tag = t(R.string.by_hand),
                    )
                },
            )
        }
        block(gap = 8) { SectionTitle(t(R.string.listening_)) }
        block {
            Rows(
                *listOf("English · Hinglish" to en to Lang.EN, "हिन्दी" to hi to Lang.HI)
                    .map { (p, l) ->
                        val (n, s) = p
                        val line: @Composable () -> Unit = {
                            Line(
                                n,
                                t(if (x.voice.isThere) R.string.androids_own_ear else R.string.no_speech_on_phone),
                                plainSub = true,
                                tag = if (s == Speech.CAN_LOAD) null else t(word(s)),
                                tagTone = if (s == Speech.READY) Tone.GOOD else Tone.SOFT,
                                trailing =
                                    if (s == Speech.CAN_LOAD)
                                        ({
                                            SmallButton(
                                                t(R.string.ask_android_to_load),
                                                {
                                                    x.voice.load(l)
                                                    turn++
                                                    shell.say(asked)
                                                },
                                            )
                                        })
                                    else null,
                            )
                        }
                        line
                    }
                    .toTypedArray()
            )
        }
        block {
            Rows(
                { Line(t(R.string.rules_that_were_learned), arrow = true, onClick = { go(Scr.S339) }) },
                { Line(t(R.string.privacy_and_reset), arrow = true, onClick = { go(Scr.S340) }) },
            )
        }
        block { Note(t(R.string.loading_is_androids), Sym.Info) }
    }
}

@Composable
private fun Learned() {
    val m = model()
    val b = books() ?: return Loading(Scr.S339)
    val p = papers() ?: return Loading(Scr.S339)
    val prefs = prefs()
    val l = p.rules.sortedWith(compareBy({ !it.enabled }, { -it.uses }))
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val f =
        rememberForm("auto${p.setting(SureScans.LIMIT)}") {
            mapOf("most" to Form.text(p.setting(SureScans.LIMIT)?.toLongOrNull()?.let { Money(it) } ?: SureScans.MOST))
        }
    Page(Scr.S339) {
        block {
            Figure(
                t(R.string.smart_categorization),
                t(R.string.rules_n, l.count { it.enabled }),
                t(R.string.rules_note),
            )
        }
        block {
            Rows(
                {
                    SwitchLine(
                        t(R.string.learn_from_my_corrections),
                        prefs.learnFromScans,
                        { on -> m.choose { it.copy(learnFromScans = on) } },
                        t(R.string.learn_note),
                    )
                },
                {
                    SwitchLine(
                        t(R.string.enter_sure_bills_alone),
                        prefs.postSureScans,
                        { on -> m.choose { it.copy(postSureScans = on) } },
                        t(R.string.enter_sure_note),
                    )
                },
            )
        }
        if (prefs.postSureScans)
            block {
                Panel(gap = 12.dp) {
                    f.MoneyBox("most", t(R.string.up_to_this_amount), last = true)
                    SmallButton(
                        t(R.string.save),
                        {
                            f.money("most")?.let { v ->
                                m.send(f) { w, op ->
                                    m.registry.save(w, op, Setting(w, SureScans.LIMIT, v.paise.toString()))
                                }
                            }
                        },
                    )
                    Txt(t(R.string.sure_conditions), Wl.type.label, Wl.color.soft)
                }
            }
        if (l.isEmpty())
            block {
                Empty(Sym.AutoFixHigh, t(R.string.nothing_learned_yet), t(R.string.no_rules_note), actionIcon = null)
            }
        else
            rows(l, { it.id }) { r ->
                Line(
                    b.vendor(r.vendorId)?.name ?: r.pattern,
                    "→ " +
                        b.category(r.categoryId).label() +
                        (r.ceremonyId?.let { " · " + b.ceremony(it).label() } ?: ""),
                    plainSub = true,
                    soft = !r.enabled,
                    tag = if (r.enabled) t(R.string.used_n, r.uses) else t(R.string.off),
                    tagTone = if (r.enabled) Tone.GOOD else Tone.SOFT,
                    onClick = { open = r.id },
                )
            }
        block { m.Refusal() }
        block { Note(t(R.string.never_by_name_note), Sym.ShieldLock) }
    }
    open?.let { id ->
        l.find { it.id == id }
            ?.let { r ->
                val x =
                    rememberForm("rule$id") {
                        mapOf(
                            "c" to (r.categoryId ?: ""),
                            "y" to (r.ceremonyId ?: ""),
                            "on" to if (r.enabled) "1" else "0",
                        )
                    }
                Sheet(b.vendor(r.vendorId)?.name ?: r.pattern, { open = null }) {
                    x.Pick(
                        "c",
                        t(R.string.category),
                        b.categories.filter { !it.archived }.map { Option(it.id, it.label()) },
                    )
                    x.Pick(
                        "y",
                        t(R.string.ceremony),
                        b.ceremonies.map { Option(it.id, it.label()) },
                        none = t(R.string.whole_wedding),
                    )
                    x.Toggle("on", t(R.string.use_this_rule))
                    MainButton(
                        t(R.string.save),
                        {
                            m.send(x, { open = null }) { w, op ->
                                m.registry.save(
                                    w,
                                    op,
                                    r.copy(categoryId = x.or("c"), ceremonyId = x.or("y"), enabled = x.flag("on")),
                                )
                            }
                        },
                        icon = Sym.Check,
                        kind = Kind.DARK,
                        busy = m.busy,
                    )
                }
            }
    }
}

@Composable
private fun Private() {
    val m = model()
    val b = books() ?: return Loading(Scr.S340)
    val p = papers() ?: return Loading(Scr.S340)
    val desk = scanner().desk
    val shell = LocalShell.current
    val done = t(R.string.done)
    val texts =
        p.scans.filter { (it.status == ScanStatus.POSTED || it.status == ScanStatus.DISCARDED) && it.text.isNotEmpty() }
    val size = texts.sumOf { it.text.length + it.fields.length.toLong() }
    val forget =
        rememberAsk(t(R.string.forget_texts), t(R.string.forget_texts_note), t(R.string.forget_), true) {
            m.run {
                desk.forgetTexts(b.wedding.id)
                shell.say(done)
            }
        }
    val reset =
        rememberAsk(t(R.string.forget_rules), t(R.string.forget_rules_note), t(R.string.forget_), true) {
            m.send(onDone = { shell.say(done) }) { w, op -> m.registry.forgetRules(w, op) }
        }
    Page(Scr.S340) {
        block {
            Figure(t(R.string.zero_cloud_intelligence), t(R.string.all_on_this_phone), t(R.string.intelligence_note))
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.sending_anything),
                        t(R.string.internet_impossible_note),
                        plainSub = true,
                        tag = t(R.string.impossible_),
                        tagTone = Tone.GOOD,
                    )
                },
                {
                    Line(
                        t(R.string.recordings_of_your_voice),
                        t(R.string.recordings_note),
                        plainSub = true,
                        tag = t(R.string.none),
                        tagTone = Tone.GOOD,
                    )
                },
                {
                    Line(
                        t(R.string.photos_of_papers),
                        t(R.string.photos_of_papers_note),
                        plainSub = true,
                        tag = t(R.string.encrypted),
                        tagTone = Tone.GOOD,
                    )
                },
            )
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.texts_that_were_read),
                        t(R.string.texts_of_n, texts.size),
                        plainSub = true,
                        value = Actions.size(size),
                        trailing = { SmallButton(t(R.string.forget_), forget, enabled = texts.isNotEmpty()) },
                    )
                },
                {
                    Line(
                        t(R.string.rules_that_were_learned),
                        plainSub = true,
                        value = p.rules.size.toString(),
                        trailing = { SmallButton(t(R.string.forget_), reset, enabled = p.rules.isNotEmpty()) },
                    )
                },
            )
        }
        block { m.Refusal() }
        block { Note(t(R.string.papers_stay_note), Sym.Info) }
    }
}
