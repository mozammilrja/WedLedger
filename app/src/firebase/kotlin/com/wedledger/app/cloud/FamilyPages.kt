package com.wedledger.app.cloud

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.Ceremony
import com.wedledger.core.model.Mode
import com.wedledger.core.ui.*

private fun Form.areas() = Area.entries.filter { flag("a." + it.id) }.toSet()

private fun Form.grant() = Grant(enum("role", Role.VIEWER), enum("part", Part.BOTH), this["event"], areas())

private fun start(g: Grant?) =
    mapOf(
        "email" to "",
        "role" to (g?.role ?: Role.VIEWER).name,
        "part" to (g?.part ?: Part.BOTH).name,
        "event" to g?.ceremony.orEmpty(),
    ) + Area.entries.associate { "a." + it.id to if (it in (g?.areas ?: Role.VIEWER.areas)) "1" else "0" }

@Composable
private fun Form.GrantFields(ceremonies: List<Ceremony>, mode: Mode) {
    Txt(t(R.string.ledger_scope), Wl.type.labelM, Wl.color.soft)
    Chips {
        val parts = if (mode == Mode.INDEPENDENT) listOf(Part.BOTH, Part.OWN) else Part.entries - Part.OWN
        parts.forEach { p ->
            Chip(t(p.label), this@GrantFields["part"] == p.name, { this@GrantFields["part"] = p.name })
        }
    }
    Txt(t(R.string.access_role), Wl.type.labelM, Wl.color.soft)
    Chips {
        Role.entries.forEach { r ->
            Chip(
                t(r.label),
                this@GrantFields["role"] == r.name,
                {
                    this@GrantFields["role"] = r.name
                    Area.entries.forEach { this@GrantFields["a." + it.id] = it in r.areas }
                },
            )
        }
    }
    Txt(t(R.string.what_they_see), Wl.type.labelM, Wl.color.soft)
    Chips {
        Area.entries.forEach { a ->
            Chip(t(a.label), flag("a." + a.id), { this@GrantFields["a." + a.id] = !flag("a." + a.id) })
        }
    }
    if (ceremonies.isNotEmpty())
        Pick(
            "event",
            t(R.string.only_one_ceremony),
            ceremonies.map { Option(it.id, it.label()) },
            none = t(R.string.all_ceremonies),
        )
}

@Composable
internal fun InvitePage() {
    val go = LocalGo.current
    val desk = desk()
    val s = desk.state.now()
    val b = books()
    val l = s.link(b?.wedding?.id)
    val f = rememberForm("invite") { start(null) }
    val actions = LocalActions.current
    val words = LocalTexts.current
    Page(Scr.CO01, title = t(R.string.invite_family)) {
        answers(s)
        if (!s.signedIn) signInFirst(s, go)
        else if (b == null || l == null) needsCloud(go)
        else {
            block {
                Panel(gap = 12.dp) {
                    f.Text(
                        "email",
                        t(R.string.family_member_email),
                        hint = "uncle@example.in",
                        type = KeyboardType.Email,
                        caps = KeyboardCapitalization.None,
                        max = 254,
                    )
                    f.GrantFields(b.ceremonies, b.wedding.mode)
                    MainButton(
                        t(R.string.send_family_invite),
                        {
                            val to = f["email"].trim()
                            desk.invite(l, to, f.grant()) {
                                f["email"] = ""
                                actions.share(words.getString(R.string.invite_message, to))
                                go.instead(Scr.CO02)
                            }
                        },
                        icon = Sym.PersonAdd,
                        enabled = EMAIL.matches(f["email"].trim()) && f.areas().isNotEmpty(),
                        busy = s.busy,
                    )
                }
            }
            block { Note(t(R.string.what_relatives_get), Sym.Lock) }
        }
    }
}

private val EMAIL = Regex("[^@ ]+@[^@ ]+[.][^@ ]+")

private fun PageScope.needsCloud(go: Go) = block {
    Panel(gap = 12.dp) {
        Txt(t(R.string.sync_first), Wl.type.title)
        Txt(t(R.string.sync_first_note), Wl.type.body, Wl.color.soft)
        MainButton(t(R.string.family_cloud_sync), { go(Scr.SY01) }, icon = Sym.CloudSync)
    }
}

@Composable
private fun Grant.line() =
    listOfNotNull(
            t(role.label),
            t(part.label),
            areas.map { t(it.label) }.takeIf { areas.size < Area.entries.size }?.joinToString(", "),
        )
        .joinToString(" · ")

/** With a [project]: the board of a family this account takes part in. Without: the relatives of the open wedding. */
@Composable
internal fun FamilyPage(project: String?) {
    val go = LocalGo.current
    val desk = desk()
    val s = desk.state.now()
    val b = books()
    val l = s.link(b?.wedding?.id)
    if (project != null) return Board(project, s.memberships?.find { it.project == project })
    var edit by remember { mutableStateOf<Relative?>(null) }
    var out by remember { mutableStateOf<Relative?>(null) }
    LaunchedEffect(s.signedIn, l?.project) {
        if (!s.signedIn) return@LaunchedEffect
        if (l != null) desk.look(l.wedding, Look.FAMILY)
        if (s.offers == null) desk.look(null, Look.OFFERS)
    }
    Page(Scr.CO02, title = t(R.string.family_members)) {
        answers(s)
        if (!s.signedIn) signInFirst(s, go)
        else {
            val offers = s.offers.orEmpty()
            if (offers.isNotEmpty()) block(gap = 8) { SectionTitle(t(R.string.you_are_invited)) }
            cards(offers, { "o" + it.id }) { i ->
                Panel {
                    Txt(t(R.string.invited_by, i.from), Wl.type.title)
                    Txt(i.grant.line(), Wl.type.body, Wl.color.soft)
                    Chips {
                        SmallButton(t(R.string.join_), { desk.accept(i) }, kind = Kind.PRIMARY, enabled = !s.busy)
                        SmallButton(t(R.string.decline), { desk.drop(i) }, kind = Kind.OUTLINE, enabled = !s.busy)
                    }
                }
            }
            val member = s.memberships.orEmpty()
            if (member.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.families_you_take_part_in)) }
                rows(member, { "m" + it.project }) { x ->
                    Line(
                        x.from,
                        x.grant.line(),
                        plainSub = true,
                        icon = Sym.Group,
                        arrow = true,
                        onClick = { go(Scr.CO02, x.project) },
                    )
                }
            }
            if (l == null) needsCloud(go)
            else {
                block(gap = 8) { SectionTitle(b?.wedding?.title.orEmpty(), caps = false) }
                block {
                    Rows(
                        {
                            Line(
                                t(R.string.you_, s.user?.email.orEmpty()),
                                t(R.string.owner_of_the_ledger),
                                plainSub = true,
                                tag = t(R.string.owner),
                                tagTone = Tone.GOOD,
                            )
                        },
                        *s.relatives
                            .orEmpty()
                            .map<Relative, @Composable () -> Unit> { r ->
                                {
                                    Line(
                                        r.email,
                                        r.grant.line(),
                                        plainSub = true,
                                        below = {
                                            Chips {
                                                SmallButton(t(R.string.edit_role), { edit = r }, enabled = !s.busy)
                                                SmallButton(
                                                    t(R.string.remove),
                                                    { out = r },
                                                    kind = Kind.DANGER,
                                                    enabled = !s.busy,
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                            .toTypedArray(),
                    )
                }
                val asked = s.invitations.orEmpty()
                if (asked.isNotEmpty()) {
                    block(gap = 8) { SectionTitle(t(R.string.invited_not_joined)) }
                    rows(asked, { "i" + it.id }) { i ->
                        Line(
                            i.email,
                            i.grant.line(),
                            plainSub = true,
                            trailing = {
                                SmallButton(
                                    t(R.string.withdraw),
                                    { desk.drop(i) },
                                    kind = Kind.OUTLINE,
                                    enabled = !s.busy,
                                )
                            },
                        )
                    }
                }
                block { MainButton(t(R.string.invite_family), { go(Scr.CO01) }, icon = Sym.PersonAdd) }
                block {
                    Rows({
                        Line(
                            t(R.string.family_board),
                            t(R.string.family_board_note),
                            plainSub = true,
                            icon = Sym.Send,
                            arrow = true,
                            onClick = { go(Scr.CO02, l.project) },
                        )
                    })
                }
            }
        }
    }
    edit?.let { r ->
        val f = rememberForm("role-" + r.uid) { start(r.grant) }
        Sheet(r.email, { edit = null }) {
            f.GrantFields(b?.ceremonies.orEmpty(), b?.wedding?.mode ?: Mode.BOTH)
            MainButton(
                t(R.string.save),
                {
                    l?.let { desk.change(it, r, f.grant()) }
                    edit = null
                },
                enabled = f.areas().isNotEmpty() && !s.busy,
            )
        }
    }
    out?.let { r ->
        Ask(
            t(R.string.remove_person, r.email),
            t(R.string.remove_person_note),
            t(R.string.remove),
            { l?.let { desk.remove(it, r) } },
            { out = null },
            true,
        )
    }
}

/** What the family writes to each other. The owner takes from it into the ledger what belongs there. */
@Composable
private fun Board(project: String, me: Membership?) {
    val go = LocalGo.current
    val desk = desk()
    val s = desk.state.now()
    val owner = s.links.any { it.project == project }
    val g = me?.grant
    var write by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(s.signedIn, project, g, owner) {
        if (!s.signedIn) return@LaunchedEffect
        if (owner || g != null) desk.board(project, g)
        // Opened on its own, the page doesn't know yet in which families this account takes part.
        else if (s.memberships == null) desk.look(null, Look.OFFERS)
    }
    val leave =
        rememberAsk(t(R.string.leave_family), t(R.string.leave_family_note), t(R.string.leave_), danger = true) {
            me?.let(desk::leave)
            go.back()
        }
    val may = Area.entries.filter { a -> owner || g?.let { it.role.writes(a) && a in it.areas } == true }
    Page(
        Scr.CO02,
        title = t(R.string.family_board),
        bottom =
            if (may.isEmpty()) null
            else
                ({
                    MainButton(
                        t(R.string.write_to_the_family),
                        { write = true },
                        icon = Sym.Send,
                        enabled = !s.busy,
                    )
                }),
    ) {
        answers(s)
        if (!s.signedIn) signInFirst(s, go)
        if (me != null) block { Note(t(R.string.board_of, me.from), Sym.Group) }
        if (s.signedIn && !owner && me == null && s.memberships != null)
            block {
                Empty(Sym.Group, t(R.string.not_in_this_family), t(R.string.not_in_this_family_note), actionIcon = null)
            }
        val l = s.posts
        if (l != null && l.isEmpty())
            block { Empty(Sym.Send, t(R.string.nothing_written_yet), t(R.string.family_board_note), actionIcon = null) }
        cards(l.orEmpty(), { it.id }) { p ->
            Panel {
                Beside {
                    Txt(p.title, Wl.type.title, modifier = Modifier.weight(1f))
                    Tag(t(p.area.label))
                }
                if (p.note.isNotBlank()) Txt(p.note, Wl.type.body)
                val from =
                    if (p.author == s.user?.uid) t(R.string.you)
                    else s.relatives.orEmpty().find { it.uid == p.author }?.email ?: t(R.string.family_)
                Txt(from + " · " + moment(p.at) + " · " + t(p.part.label), Wl.type.label, Wl.color.soft)
                if (owner)
                    Chips {
                        if (p.area == Area.FINANCE || p.area == Area.GROCERY || p.area == Area.CATERING)
                            SmallButton(
                                t(R.string.enter_in_the_ledger_),
                                { go(Scr.S337, (p.title + " " + p.note).trim().take(300)) },
                                kind = Kind.OUTLINE,
                            )
                        SmallButton(
                            t(R.string.delete),
                            { desk.unpost(project, g, p) },
                            kind = Kind.DANGER,
                            enabled = !s.busy,
                        )
                    }
            }
        }
        if (me != null) block { LinkText(t(R.string.leave_family), { if (!s.busy) leave() }) }
    }
    if (write) {
        val f =
            rememberForm("post") {
                mapOf("title" to "", "note" to "", "area" to may.first().name, "part" to (g?.part ?: Part.BOTH).name)
            }
        Sheet(t(R.string.write_to_the_family), { write = false }) {
            f.Text("title", t(R.string.in_one_line), max = 160)
            f.Text("note", t(R.string.more_optional), lines = 3, max = 1_000, last = true)
            if (may.size > 1)
                Chips { may.forEach { a -> Chip(t(a.label), f["area"] == a.name, { f["area"] = a.name }) } }
            if (g == null || g.part == Part.BOTH) {
                Txt(t(R.string.for_whom), Wl.type.labelM, Wl.color.soft)
                Chips {
                    (Part.entries - Part.OWN).forEach { p ->
                        Chip(t(p.label), f["part"] == p.name, { f["part"] = p.name })
                    }
                }
                Txt(t(R.string.for_whom_note), Wl.type.label, Wl.color.soft)
            }
            MainButton(
                t(R.string.send),
                {
                    desk.post(
                        project,
                        g,
                        f.enum("area", may.first()),
                        f.enum("part", Part.BOTH),
                        f["title"],
                        f["note"],
                    ) {
                        write = false
                    }
                },
                icon = Sym.Send,
                enabled = f["title"].isNotBlank(),
                busy = s.busy,
            )
        }
    }
}
