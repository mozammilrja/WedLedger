package com.wedledger.feature.guests

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wedledger.core.camera.Qr
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*

internal fun Screens.invitations() {
    screen(Scr.S151) { Hub() }
    screen(Scr.S152) { CardPicker() }
    screen(Scr.S153) { CopyEditor() }
    screen(Scr.S154) { Dispatches() }
    screen(Scr.S155) { PassScreen(it) }
    screen(Scr.S162) { ThankYou() }
    screen(Scr.S163) { PhotoSharing() }
}

/** Frames made only of lines and type. None carries a religious sign; whoever wants one adds it in the text. */
private enum class CardStyle(val title: Int, val note: Int) {
    MONO(R.string.editorial_monochrome, R.string.card_mono_note),
    ARCH(R.string.botanical_arch, R.string.card_arch_note),
    GEOMETRIC(R.string.geometric_heritage, R.string.card_geometric_note),
}

/** The families' own words, or a plain draft made of names, days and places. */
@Composable
private fun invitation(b: Books, saved: String?, lang: Lang): String =
    saved?.ifBlank { null }
        ?: remember(b, lang) {
            val w = b.wedding
            val c = b.ceremonies.filter { it.date != null && it.status == CeremonyStatus.PLANNED }
            val days =
                c.joinToString("\n") { x ->
                    (if (lang == Lang.HI && x.nameHi.isNotBlank()) x.nameHi else x.name) +
                        " · " +
                        Format.date(x.date, lang) +
                        (x.startTime?.let { " · " + Format.time(it, lang) } ?: "") +
                        (x.venue.ifBlank { null }?.let { " · $it" } ?: "")
                }
            if (lang == Lang.HI)
                "${w.title} की शादी में आप सपरिवार सादर आमंत्रित हैं।\n\n$days\n\nकृपया अपने आने की सूचना दें।"
            else
                "You and your family are warmly invited to the wedding of ${w.title}.\n\n$days\n\nPlease let us know if you can come."
        }

@Composable
private fun Hub() {
    val go = LocalGo.current
    val g = guests() ?: return Loading(Scr.S151)
    val p = papers()
    val sent = g.households.count { g.sent(it).isNotEmpty() }
    val style = CardStyle.entries.find { it.name == p?.setting("card") } ?: CardStyle.MONO
    Page(Scr.S151) {
        block {
            Figure(
                t(R.string.invitation_suite),
                sent.toString(),
                t(R.string.invitation_hub_note),
                unit = t(R.string.invitations_sent),
            )
        }
        block {
            Rows(
                { Line(t(R.string.card_template_picker), t(style.title), arrow = true, onClick = { go(Scr.S152) }) },
                { Line(t(R.string.bilingual_copy_editor), "EN + हिन्दी", arrow = true, onClick = { go(Scr.S153) }) },
                {
                    Line(
                        t(R.string.whatsapp_and_sms_dispatch),
                        t(R.string.sent_and_open, sent, g.households.size - sent),
                        arrow = true,
                        onClick = { go(Scr.S154) },
                    )
                },
                {
                    Line(
                        t(R.string.entry_passes),
                        t(R.string.entry_passes_note),
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S155) },
                    )
                },
            )
        }
    }
}

@Composable
private fun CardPreview(style: CardStyle, text: String, title: String) {
    val ink = Wl.color.text
    val red = Wl.color.accent
    Box(Modifier.fillMaxWidth().heightIn(min = 220.dp).background(Wl.color.surface, Radius.field).padding(8.dp)) {
        Canvas(Modifier.matchParentSize()) {
            val s = Stroke(1.5.dp.toPx())
            val m = 6.dp.toPx()
            val w = size.width - 2 * m
            val h = size.height - 2 * m
            when (style) {
                CardStyle.MONO -> {
                    drawRect(ink, Offset(m, m), Size(w, h), style = s)
                    drawLine(
                        red,
                        Offset(size.width / 2 - 24.dp.toPx(), 30.dp.toPx()),
                        Offset(size.width / 2 + 24.dp.toPx(), 30.dp.toPx()),
                        2.dp.toPx(),
                    )
                }
                CardStyle.ARCH -> {
                    drawPath(
                        Path().apply {
                            moveTo(m, m + h)
                            lineTo(m, m + w * .35f)
                            quadraticTo(m, m, size.width / 2, m)
                            quadraticTo(m + w, m, m + w, m + w * .35f)
                            lineTo(m + w, m + h)
                            close()
                        },
                        ink,
                        style = s,
                    )
                    for (i in 0..5) {
                        val y = m + h - (i + 1) * 22.dp.toPx()
                        drawOval(
                            ink.copy(alpha = .5f),
                            Offset(m + 6.dp.toPx(), y),
                            Size(5.dp.toPx(), 12.dp.toPx()),
                            style = Stroke(1.dp.toPx()),
                        )
                        drawOval(
                            ink.copy(alpha = .5f),
                            Offset(m + w - 11.dp.toPx(), y),
                            Size(5.dp.toPx(), 12.dp.toPx()),
                            style = Stroke(1.dp.toPx()),
                        )
                    }
                }
                CardStyle.GEOMETRIC -> {
                    drawRoundRect(ink, Offset(m, m), Size(w, h), CornerRadius(4.dp.toPx()), s)
                    val d = 14.dp.toPx()
                    for (c in listOf(Offset(m, m), Offset(m + w, m), Offset(m, m + h), Offset(m + w, m + h))) drawPath(
                        Path().apply {
                            moveTo(c.x, c.y - d)
                            lineTo(c.x + d, c.y)
                            lineTo(c.x, c.y + d)
                            lineTo(c.x - d, c.y)
                            close()
                        },
                        red,
                        style = s,
                    )
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 44.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterHorizontally,
        ) {
            Txt(title, Wl.type.headline, align = TextAlign.Center)
            Txt(text, Wl.type.body, align = TextAlign.Center)
        }
    }
}

@Composable
private fun CardPicker() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S152)
    val p = papers() ?: return Loading(Scr.S152)
    val now = CardStyle.entries.find { it.name == p.setting("card") } ?: CardStyle.MONO
    val text = invitation(b, p.setting("invite.${LocalLang.current}"), LocalLang.current)
    Page(Scr.S152, bottom = { MainButton(t(R.string.edit_invite_copy), { go(Scr.S153) }, icon = Sym.EditNote) }) {
        block {
            Panel {
                Caps(t(R.string.cultural_layouts))
                Txt(t(R.string.select_card_architecture), Wl.type.headlineS)
                Txt(t(R.string.cards_note), Wl.type.body, Wl.color.soft)
            }
        }
        cards(CardStyle.entries, { it.name }) { s ->
            Panel(
                onClick = { m.send { w, op -> m.registry.save(w, op, Setting(w, "card", s.name)) } },
                selected = s == now,
            ) {
                CardPreview(s, text.lineSequence().first(), b.wedding.title)
                Beside(gap = 0.dp) {
                    Column(Modifier.weight(1f)) {
                        Txt(t(s.title), Wl.type.labelL)
                        Small(t(s.note))
                    }
                    Tag(
                        t(if (s == now) R.string.selected else R.string.preview),
                        if (s == now) Tone.GOOD else Tone.SOFT,
                    )
                }
            }
        }
    }
}

@Composable
private fun CopyEditor() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S153)
    val p = papers() ?: return Loading(Scr.S153)
    val en = invitation(b, p.setting("invite.EN"), Lang.EN)
    val hi = invitation(b, p.setting("invite.HI"), Lang.HI)
    val f = rememberForm("copy") { mapOf("EN" to en, "HI" to hi) }
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    Page(
        Scr.S153,
        bottom = {
            MainButton(
                t(R.string.prepare_dispatch),
                {
                    m.send(
                        f,
                        {
                            shell.say(saved)
                            go(Scr.S154)
                        },
                    ) { w, op ->
                        m.registry.saveAll(
                            w,
                            op,
                            listOf(Setting(w, "invite.EN", f["EN"].trim()), Setting(w, "invite.HI", f["HI"].trim())),
                        )
                    }
                },
                icon = Sym.Send,
                busy = m.busy,
            )
        },
    ) {
        block {
            Panel(gap = 12.dp) {
                Caps(t(R.string.english_and_hindi_copy))
                f.Text("EN", t(R.string.english_message), lines = 6)
                f.Text("HI", "हिन्दी संदेश", lines = 6)
            }
        }
        block {
            LinkText(
                t(R.string.draft_from_ceremonies),
                {
                    m.send { w, op ->
                        m.registry.saveAll(w, op, listOf(Setting(w, "invite.EN", ""), Setting(w, "invite.HI", "")))
                    }
                    f["EN"] = ""
                    f["HI"] = ""
                    go.back()
                },
                tone = Tone.SOFT,
            )
        }
        block { Note(t(R.string.draft_note)) }
    }
}

/**
 * Sending is done by WhatsApp, SMS or the share sheet. The app opens them with the text ready and notes down what the
 * user sent; it can't know whether it arrived.
 */
@Composable
private fun Dispatches() {
    val go = LocalGo.current
    val m = model()
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S154)
    val g = guests() ?: return Loading(Scr.S154)
    val p = papers()
    val todo = g.households.filter { g.invites(it).isNotEmpty() && g.sent(it).isEmpty() }
    val done = g.households.filter { g.sent(it).isNotEmpty() }
    var hindi by rememberSaveable { mutableStateOf(false) }
    val en = invitation(b, p?.setting("invite.EN"), Lang.EN)
    val hi = invitation(b, p?.setting("invite.HI"), Lang.HI)
    val text = if (hindi) hi else en
    fun sent(h: Household, c: Channel) = m.send { w, op ->
        m.registry.save(w, op, Dispatch(newId(), w, h.id, c, "invitation", SendStatus.SENT, b.today))
    }
    Page(
        Scr.S154,
        bottom = { MainButton(t(R.string.entry_passes), { go(Scr.S155) }, icon = Sym.QrCode2, kind = Kind.OUTLINE) },
    ) {
        block {
            Figure(
                t(R.string.dispatch_queue),
                "${done.size}/${done.size + todo.size}",
                t(R.string.dispatch_note),
                unit = t(R.string.sent),
            ) {
                Meter((done.size / (done.size + todo.size).coerceAtLeast(1).toFloat()) to Tone.GOOD)
            }
        }
        block {
            Chips {
                Chip("English", !hindi, { hindi = false })
                Chip("हिन्दी", hindi, { hindi = true })
            }
        }
        if (todo.isEmpty() && done.isEmpty())
            block {
                Empty(
                    Sym.Mail,
                    t(R.string.nobody_invited),
                    t(R.string.nobody_invited_note),
                    t(R.string.guest_directory_and_search),
                    null,
                ) {
                    go(Scr.S142)
                }
            }
        if (todo.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.still_to_send, todo.size)) }
            cards(todo, { it.id }) { h ->
                Panel(padding = PaddingValues(12.dp)) {
                    Txt("${h.name} (${h.seats})", Wl.type.labelL)
                    Small(
                        listOf(h.phone.ifBlank { t(R.string.no_number) }, h.city)
                            .filter { it.isNotBlank() }
                            .joinToString(" · ")
                    )
                    Chips {
                        if (h.phone.isNotBlank()) {
                            SmallButton(
                                "WhatsApp",
                                {
                                    a.whatsApp(h.phone, text)
                                    sent(h, Channel.WHATSAPP)
                                },
                                kind = Kind.PRIMARY,
                            )
                            SmallButton(
                                "SMS",
                                {
                                    a.sms(h.phone, text)
                                    sent(h, Channel.SMS)
                                },
                            )
                        } else
                            SmallButton(
                                t(R.string.share_),
                                {
                                    a.share(text)
                                    sent(h, Channel.WHATSAPP)
                                },
                                kind = Kind.PRIMARY,
                            )
                        SmallButton(t(R.string.handed_over), { sent(h, Channel.CARD) }, kind = Kind.OUTLINE)
                    }
                }
            }
        }
        if (done.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.sent)) }
            rows(done, { "s" + it.id }) { h ->
                val d = g.sent(h).first()
                Line(
                    h.name,
                    listOf(
                            t(
                                when (d.channel) {
                                    Channel.WHATSAPP -> R.string.whatsapp
                                    Channel.SMS -> R.string.sms
                                    Channel.EMAIL -> R.string.email
                                    Channel.CARD -> R.string.printed_card
                                    Channel.CALL -> R.string.call
                                }
                            ),
                            dayMonth(d.sentOn),
                        )
                        .joinToString(" · "),
                    tag = t(if (d.status == SendStatus.DELIVERED) R.string.arrived else R.string.sent),
                    tagTone = Tone.GOOD,
                    onClick = {
                        m.send { w, op ->
                            m.registry.save(
                                w,
                                op,
                                d.copy(
                                    status =
                                        if (d.status == SendStatus.DELIVERED) SendStatus.SENT else SendStatus.DELIVERED
                                ),
                            )
                        }
                    },
                )
            }
        }
    }
}

/**
 * What the code at the gate says: the wedding, the family and a check value, so a pass of another wedding or a made-up
 * one isn't let in. No name or number is in it.
 */
internal fun passText(weddingId: String, householdId: String): String {
    val h =
        java.security.MessageDigest.getInstance("SHA-256")
            .digest("$weddingId/$householdId".toByteArray())
            .take(5)
            .joinToString("") { "%02x".format(it) }
    return "WL1:$householdId:$h"
}

internal fun readPass(text: String, weddingId: String): String? =
    text
        .trim()
        .split(':')
        .takeIf { it.size == 3 && it[0] == "WL1" && passText(weddingId, it[1]) == text.trim() }
        ?.get(1)

@Composable
internal fun QrCode(text: String, modifier: Modifier = Modifier, say: String) {
    val q = remember(text) { Qr.encode(text) }
    Canvas(modifier.aspectRatio(1f).background(Color.White).semantics { contentDescription = say }) {
        val n = q.size + 8
        val k = size.width / n
        for (y in q.indices) for (x in q.indices) if (q[y][x])
            drawRect(Color.Black, Offset((x + 4) * k, (y + 4) * k), Size(k + .5f, k + .5f))
    }
}

@Composable
private fun PassScreen(id: String?) {
    val go = LocalGo.current
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S155)
    val g = guests() ?: return Loading(Scr.S155)
    var now by rememberSaveable { mutableStateOf(id ?: g.households.firstOrNull { g.invites(it).isNotEmpty() }?.id) }
    val h = g.household(now)
    var pick by rememberSaveable { mutableStateOf(false) }
    if (h == null)
        return Page(Scr.S155) {
            block { Empty(Sym.QrCode2, t(R.string.nobody_invited), t(R.string.nobody_invited_note), actionIcon = null) }
        }
    val code = passText(b.wedding.id, h.id)
    val inv = g.invites(h)
    val text = t(R.string.pass_text, h.name, b.wedding.title, code)
    Page(
        Scr.S155,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.another_family), { pick = true }, it, kind = Kind.OUTLINE) },
                {
                    MainButton(
                        t(R.string.share_),
                        { if (h.phone.isNotBlank()) a.whatsApp(h.phone, text) else a.share(text) },
                        it,
                        Sym.Share,
                    )
                },
            )
        },
    ) {
        block {
            Panel {
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    Caps(code(h) + " · " + t(R.string.gate_pass))
                    Box(
                        Modifier.fillMaxWidth()
                            .border(1.dp, Wl.color.hairline, Radius.tile)
                            .background(Color.White, Radius.tile)
                            .padding(12.dp),
                        Alignment.Center,
                    ) {
                        QrCode(code, Modifier.widthIn(max = 240.dp).fillMaxWidth(), t(R.string.entry_pass_of, h.name))
                    }
                    Txt(h.name + " · " + t(R.string.seats_n, h.seats), Wl.type.labelL)
                    Small(t(R.string.valid_for_ceremonies, inv.size))
                }
            }
        }
        block { Note(t(R.string.pass_note), Sym.ShieldLock) }
        block {
            MainButton(t(R.string.check_in_at_the_gate), { go(Scr.S160) }, icon = Sym.QrCodeScanner, kind = Kind.QUIET)
        }
    }
    if (pick)
        ChooseSheet(
            t(R.string.another_family),
            g.households.filter { g.invites(it).isNotEmpty() }.map { Option(it.id, it.name, it.city) },
            now,
            { pick = false },
        ) {
            now = it
            pick = false
        }
}

@Composable
private fun ThankYou() {
    val m = model()
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S162)
    val g = guests() ?: return Loading(Scr.S162)
    val l = g.households.filter { h -> g.invites(h).any { it.arrived > 0 } || b.gifts.any { it.householdId == h.id } }
    val done = l.count { it.thankedOn != null }
    Page(Scr.S162) {
        block {
            Figure(
                t(R.string.post_event_gratitude),
                "$done/${l.size}",
                t(R.string.personalized_thank_you_messages_linked_with_gift_and),
                unit = t(R.string.notes_sent),
            )
        }
        if (l.isEmpty())
            block {
                Empty(Sym.Favorite, t(R.string.nobody_to_thank), t(R.string.nobody_to_thank_note), actionIcon = null)
            }
        else
            rows(l.sortedBy { it.thankedOn != null }, { it.id }) { h ->
                val gift = b.gifts.filter { it.householdId == h.id }
                val text =
                    if (gift.isEmpty()) t(R.string.thanks_text, h.name, b.wedding.title)
                    else t(R.string.thanks_gift_text, h.name, b.wedding.title)
                Line(
                    h.name,
                    listOfNotNull(
                            if (g.invites(h).any { it.arrived > 0 }) t(R.string.attended) else null,
                            if (gift.isNotEmpty()) t(R.string.gift_recorded) else null,
                        )
                        .joinToString(" + "),
                    tag = if (h.thankedOn != null) t(R.string.sent) else null,
                    tagTone = Tone.GOOD,
                    trailing =
                        if (h.thankedOn == null)
                            ({
                                SmallButton(
                                    t(R.string.thank),
                                    {
                                        if (h.phone.isNotBlank()) a.whatsApp(h.phone, text) else a.share(text)
                                        m.send { w, op -> m.registry.saveHousehold(w, op, h.copy(thankedOn = b.today)) }
                                    },
                                    kind = Kind.PRIMARY,
                                )
                            })
                        else null,
                )
            }
    }
}

/**
 * The app has no server, so albums live with a service the family already uses. Here is the link and its PIN, ready to
 * be sent to confirmed guests.
 */
@Composable
private fun PhotoSharing() {
    val go = LocalGo.current
    val m = model()
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S163)
    val p = papers() ?: return Loading(Scr.S163)
    val photos = p.documents.count { it.kind == DocKind.PHOTO }
    val f =
        rememberForm("album") {
            mapOf("link" to (p.setting("album.link") ?: ""), "pin" to (p.setting("album.pin") ?: ""))
        }
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val text = t(R.string.album_text, b.wedding.title, f["link"].trim(), f["pin"].trim().ifBlank { "—" })
    Page(
        Scr.S163,
        bottom = {
            ButtonPair(
                {
                    MainButton(
                        t(R.string.save),
                        {
                            m.send(f, { shell.say(saved) }) { w, op ->
                                m.registry.saveAll(
                                    w,
                                    op,
                                    listOf(
                                        Setting(w, "album.link", f["link"].trim()),
                                        Setting(w, "album.pin", f["pin"].trim()),
                                    ),
                                )
                            }
                        },
                        it,
                        kind = Kind.OUTLINE,
                        busy = m.busy,
                    )
                },
                { MainButton(t(R.string.share_), { a.share(text) }, it, Sym.Share, enabled = f["link"].isNotBlank()) },
            )
        },
    ) {
        block {
            Figure(
                t(R.string.private_gallery),
                Format.group(photos.toLong()),
                t(R.string.album_note),
                unit = t(R.string.photos),
                onClick = { go(Scr.S279) },
            )
        }
        block {
            Panel(gap = 12.dp) {
                f.Text(
                    "link",
                    t(R.string.album_link),
                    hint = "https://",
                    type = androidx.compose.ui.text.input.KeyboardType.Uri,
                    caps = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                )
                f.Text("pin", t(R.string.gallery_access_pin), hint = t(R.string.optional), last = true)
            }
        }
    }
}
