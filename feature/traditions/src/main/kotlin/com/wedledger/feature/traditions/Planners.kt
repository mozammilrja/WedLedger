package com.wedledger.feature.traditions

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wedledger.core.data.*
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Everything a planner knows about its ceremonies. */
internal class Plan(
    val b: Books,
    val p: Papers,
    val pl: Plans,
    val g: GuestBook?,
    val m: ScreenModel,
    val all: List<Ceremony>,
    val lines: List<RegisterLine>,
) {
    val c
        get() = all.first()

    val spent
        get() = all.sumMoney { b.ceremonyLine(it.id)?.sum?.actual ?: Money.ZERO }

    val paid
        get() = all.sumMoney { b.ceremonyLine(it.id)?.sum?.paid ?: Money.ZERO }

    val budget
        get() = all.mapNotNull { it.budget }.let { if (it.isEmpty()) null else it.sumMoney { x -> x } }

    /** Prices noted for what isn't an expense yet. */
    val planned
        get() = lines.filter { it.expenseId == null }.mapNotNull { it.amount }.sumMoney { it }

    val guests
        get() =
            all.maxOfOrNull { c ->
                g?.byCeremony?.find { it.ceremony.id == c.id }?.attending?.takeIf { it > 0 } ?: c.guestsExpected ?: 0
            } ?: 0

    val ready
        get() = lines.count { ARRANGE.isDone(it) }
}

internal enum class Show {
    TIME,
    MONEY,
    READY,
}

/**
 * A planner for one ceremony, or a few that belong together. It shows when and where, what has to be arranged and what
 * it costs, proposes what is usual, and turns a priced line into an expense. What is special about each ceremony comes
 * from its own screen as [special].
 */
@Composable
internal fun Planner(
    scr: Scr,
    rites: List<String>,
    caps: Int,
    note: Int,
    show: Show,
    figure: (@Composable (Plan) -> Triple<String, String?, Tone>)? = null,
    special: PageScope.(Plan) -> Unit = {},
) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(scr)
    val p = papers() ?: return Loading(scr)
    val pl = plans() ?: return Loading(scr)
    val g = guests()
    val lang = LocalLang.current
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val all =
        b.ceremonies
            .filter { it.templateKey in rites && it.status != CeremonyStatus.CANCELLED }
            .sortedWith(compareBy({ it.date }, { it.startTime }))
    val ids = all.map { it.id }.toSet()
    val x = Plan(b, p, pl, g, m, all, pl.list(ARRANGE.name).filter { it.ceremonyId in ids })
    var to by rememberSaveable { mutableStateOf<String?>(null) }
    val edit =
        rememberRegister(ARRANGE, m, { it.extra.ifBlank { "ceremony" } }) { l ->
            l.copy(ceremonyId = to ?: all.firstOrNull()?.id, extra = "ceremony", state = "open")
        }
    if (all.isEmpty()) {
        val missing = rites.mapNotNull(Traditions::rite)
        return Page(
            scr,
            bottom = {
                MainButton(
                    t(R.string.take_into_the_plan),
                    {
                        val list = missing.map {
                            Traditions.ceremony(it, b.wedding, Traditions.traditionOf(it.key).orEmpty(), 0)
                        }
                        m.send(onDone = { shell.say(saved) }) { w, op ->
                            m.registry.addCeremonies(
                                w,
                                op,
                                list,
                                list.zip(missing).flatMap { (c, r) -> arrange(b, c, r.hints, lang) },
                            )
                        }
                    },
                    icon = Sym.Add,
                    busy = m.busy,
                )
            },
        ) {
            block { Figure(t(caps), t(R.string.not_planned), t(note)) }
            block { ClosedNote() }
            block { m.Refusal() }
            rows(missing, { it.key }) { r ->
                Line(
                    r.name.text(),
                    r.hints.map { it.name.text() }.joinToString(", "),
                    plainSub = true,
                    tag = r.sort.label(),
                    tagTone = r.sort.tone,
                )
            }
            block { Note(t(R.string.take_in_note), Sym.Info) }
        }
    }
    Page(
        scr,
        bottom = {
            ButtonPair(
                {
                    MainButton(
                        t(R.string.expense),
                        { go(Scr.S081, "y:${all.first().id}") },
                        it,
                        Sym.ReceiptLong,
                        Kind.OUTLINE,
                    )
                },
                {
                    MainButton(
                        t(R.string.arrangement),
                        {
                            to = null
                            edit.add()
                        },
                        it,
                        Sym.Add,
                    )
                },
            )
        },
    ) {
        block {
            val own = figure?.invoke(x)
            val v =
                own
                    ?: when (show) {
                        Show.TIME ->
                            Triple(
                                x.all.firstNotNullOfOrNull { it.startTime }?.let { clock(it) } ?: "—",
                                null,
                                Tone.PLAIN,
                            )
                        Show.MONEY ->
                            Triple(
                                rs(x.spent),
                                x.budget?.let { "/ " + rs(it) },
                                if (x.budget != null && x.spent > x.budget!!) Tone.BAD else Tone.PLAIN,
                            )
                        Show.READY -> Triple("${x.ready} / ${x.lines.size}", t(R.string.ready), Tone.PLAIN)
                    }
            Figure(t(caps), v.first, t(note), unit = v.second, tone = v.third)
        }
        block {
            Rows(
                *all.map { c ->
                        @Composable {
                            Line(
                                c.label(),
                                listOf(
                                        c.date?.let { day(it) } ?: t(R.string.date_open),
                                        c.startTime?.let { clock(it) }.orEmpty(),
                                        c.venue,
                                    )
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · "),
                                plainSub = true,
                                value =
                                    b.ceremonyLine(c.id)
                                        ?.sum
                                        ?.actual
                                        ?.takeIf { it.isPositive && all.size > 1 }
                                        ?.let { rs(it) },
                                arrow = true,
                                onClick = { go(Scr.S044, c.id) },
                            )
                        }
                    }
                    .toTypedArray()
            )
        }
        special(x)
        for (c in all) {
            val mine = x.lines.filter { it.ceremonyId == c.id }
            val rest =
                Traditions.rite(c.templateKey)?.hints.orEmpty().filter { h ->
                    mine.none { it.title == h.name.en || it.title == h.name.hi }
                }
            block(gap = 8, key = "t${c.id}") {
                SectionTitle(
                    if (all.size > 1) c.label() else t(R.string.to_arrange),
                    t(R.string.add_),
                    {
                        to = c.id
                        edit.add()
                    },
                )
            }
            if (mine.isNotEmpty())
                rows(mine, { it.id }) { l ->
                    val s = ARRANGE.state(l)!!
                    Line(
                        l.title,
                        ARRANGE.about(l),
                        value = l.amount?.let { rs(it) },
                        tag = if (l.expenseId != null) t(R.string.entered_) else t(s.label),
                        tagTone = if (l.expenseId != null) Tone.GOOD else s.tone,
                        onClick = { edit.open(l) },
                        trailing =
                            if (s.ends || l.expenseId != null) null
                            else
                                ({
                                    RoundButton(
                                        Sym.Check,
                                        t(R.string.mark_ready),
                                        {
                                            m.send { w, op ->
                                                m.registry.save(w, op, l.copy(state = "ready", done = true))
                                            }
                                        },
                                        edge = false,
                                    )
                                }),
                    )
                }
            if (rest.isNotEmpty())
                block(key = "h${c.id}") {
                    Chips {
                        rest.forEach { h ->
                            SmallButton(
                                h.name.text(),
                                {
                                    m.send { w, op ->
                                        m.registry.saveAll(w, op, arrange(b, c, listOf(h), lang, mine.size))
                                    }
                                },
                                icon = Sym.Add,
                                kind = Kind.OUTLINE,
                            )
                        }
                    }
                }
        }
        block {
            Rows(
                if (x.budget != null || x.spent.isPositive)
                    ({
                        Line(
                            t(R.string.spent_of_budget),
                            value = rs(x.spent) + (x.budget?.let { " / " + rs(it) } ?: ""),
                            valueTone = if (x.budget != null && x.spent > x.budget!!) Tone.BAD else Tone.PLAIN,
                            onClick = { go(Scr.S047, x.c.id) },
                        )
                    })
                else null,
                if (x.planned.isPositive)
                    ({ Line(t(R.string.noted_not_entered), value = rs(x.planned), valueTone = Tone.SOFT) })
                else null,
                if (x.guests > 0)
                    ({ Line(t(R.string.guests), value = x.guests.toString(), onClick = { go(Scr.S148) }) })
                else null,
            )
        }
        block { m.Refusal() }
    }
}

/** People without whom the ceremony can't take place: who leads it, who witnesses it. */
internal val PEOPLE =
    ListSpec(
        "officiants",
        R.string.person_,
        listOf(
            field(Field.What.TITLE, R.string.name, true),
            field(Field.What.EXTRA, R.string.role),
            field(Field.What.PHONE, R.string.phone),
            field(Field.What.CEREMONY, R.string.ceremony),
            field(Field.What.AMOUNT, R.string.honorarium),
            field(Field.What.DETAIL, R.string.note),
        ),
        listOf(
            ListState("asked", R.string.asked, Tone.WARN),
            ListState("ok", R.string.confirmed, Tone.GOOD, true),
            ListState("no", R.string.cant_come, Tone.BAD),
        ),
        category = "ceremony",
    )

/** [roles] are offered with one tap. [papers] asks for a copy of an identity paper for each. */
private fun PageScope.people(
    x: Plan,
    l: List<RegisterLine>,
    edit: (String) -> Unit,
    open: (RegisterLine) -> Unit,
    roles: List<String>,
    papers: Boolean,
) {
    if (l.isNotEmpty())
        cards(l, { "p" + it.id }) { r ->
            val a = LocalActions.current
            val go = LocalGo.current
            val s = PEOPLE.state(r)!!
            val d = x.p.of("officiant", r.id)
            val attach = a.pickDocument("officiant", r.id, DocKind.IDENTITY)
            Panel(padding = PaddingValues(12.dp), onClick = { open(r) }) {
                Beside(gap = 0.dp) {
                    Column(Modifier.weight(1f)) {
                        Txt(r.title, Wl.type.labelL)
                        Small(
                            listOf(r.extra, r.phone, r.amount?.let { rs(it) }.orEmpty())
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                        )
                    }
                    Tag(t(s.label), s.tone)
                }
                Chips {
                    if (r.phone.isNotBlank()) SmallButton(t(R.string.call), { a.dial(r.phone) }, icon = Sym.Call)
                    if (papers) {
                        d.forEach { doc ->
                            SmallButton(doc.title.take(20), { go(Scr.S279, doc.id) }, icon = Actions.icon(doc))
                        }
                        SmallButton(t(R.string.identity_paper), attach, icon = Sym.AttachFile, kind = Kind.OUTLINE)
                    }
                }
            }
        }
    val rest = roles.filter { r -> l.none { it.extra == r } }
    if (rest.isNotEmpty())
        block { Chips { rest.forEach { r -> SmallButton(r, { edit(r) }, icon = Sym.Add, kind = Kind.OUTLINE) } } }
}

/** The screen for these people. [need] is how many have to be there. */
@Composable
private fun People(
    scr: Scr,
    caps: Int,
    note: Int,
    roles: List<Int>,
    rites: List<String>,
    need: Int,
    lead: Int,
    after: PageScope.(Plan, List<RegisterLine>) -> Unit = { _, _ -> },
) {
    val m = model()
    val b = books() ?: return Loading(scr)
    val p = papers() ?: return Loading(scr)
    val pl = plans() ?: return Loading(scr)
    var role by rememberSaveable { mutableStateOf("") }
    val names = roles.map { t(it) }
    val c = b.ceremonies.firstOrNull { it.templateKey in rites && it.status != CeremonyStatus.CANCELLED }
    val edit = rememberRegister(PEOPLE, m) { it.copy(extra = role, ceremonyId = c?.id, state = "asked") }
    val l = pl.list(PEOPLE.name).filter { it.extra in names || it.ceremonyId != null && it.ceremonyId == c?.id }
    val ok = l.count { it.state == "ok" }
    Page(
        scr,
        bottom = {
            MainButton(
                t(R.string.person_),
                {
                    role = names.first()
                    edit.add()
                },
                icon = Sym.PersonAdd,
            )
        },
    ) {
        block {
            Figure(
                t(caps),
                "$ok / $need",
                t(note),
                unit = t(R.string.confirmed),
                tone = if (ok >= need) Tone.GOOD else Tone.PLAIN,
            )
        }
        block { ClosedNote() }
        val x = Plan(b, p, pl, null, m, listOfNotNull(c), emptyList())
        people(
            x,
            l,
            {
                role = it
                edit.add()
            },
            { edit.open(it) },
            names,
            true,
        )
        after(x, l)
        block { m.Refusal() }
        block { Note(t(lead), Sym.Info) }
    }
}

/** Papers that have to be brought together, each with its file and state. */
@Composable
private fun PaperList(
    scr: Scr,
    name: String,
    caps: Int,
    note: Int,
    usual: List<Int>,
    hint: Int,
    before: PageScope.() -> Unit = {},
) {
    val go = LocalGo.current
    val m = model()
    val a = LocalActions.current
    val b = books() ?: return Loading(scr)
    val p = papers() ?: return Loading(scr)
    val pl = plans() ?: return Loading(scr)
    val spec =
        remember(name) {
            ListSpec(
                name,
                R.string.paper_or_permit,
                listOf(
                    field(Field.What.TITLE, R.string.which_paper, true),
                    field(Field.What.PERSON, R.string.whose),
                    field(Field.What.DATE, R.string.date),
                    field(Field.What.DETAIL, R.string.note),
                ),
                listOf(
                    ListState("open", R.string.missing_, Tone.WARN),
                    ListState("filed", R.string.handed_in, Tone.INFO),
                    ListState("ok", R.string.ready, Tone.GOOD, true),
                ),
            )
        }
    val edit = rememberRegister(spec, m)
    val l = pl.list(name)
    val names = usual.map { t(it) }
    val ready = l.count { spec.isDone(it) }
    Page(scr, bottom = { MainButton(t(R.string.paper_or_permit), edit::add, icon = Sym.Add) }) {
        block {
            Figure(
                t(caps),
                "$ready / ${l.size}",
                t(note),
                unit = t(R.string.ready),
                tone = if (l.isNotEmpty() && ready == l.size) Tone.GOOD else Tone.PLAIN,
            )
        }
        block { ClosedNote() }
        before()
        if (l.isEmpty())
            block {
                Empty(
                    Sym.Badge,
                    t(R.string.nothing_here_yet),
                    t(R.string.papers_empty),
                    t(R.string.start_with_the_usual),
                    Sym.PlaylistAdd,
                ) {
                    m.send { w, op ->
                        m.registry.saveAll(
                            w,
                            op,
                            names.mapIndexed { i, n ->
                                RegisterLine(
                                    newId(),
                                    w,
                                    b.wedding.mode.defaultSide,
                                    name,
                                    n,
                                    state = "open",
                                    position = i,
                                )
                            },
                        )
                    }
                }
            }
        else
            cards(l, { it.id }) { x ->
                val s = spec.state(x)!!
                val d = p.of(name, x.id)
                val attach =
                    a.pickDocument(name, x.id, DocKind.REGISTRATION) {
                        m.send { w, op -> m.registry.save(w, op, x.copy(state = "ok", done = true)) }
                    }
                Panel(padding = PaddingValues(12.dp), onClick = { edit.open(x) }) {
                    Beside {
                        Column(Modifier.weight(1f)) {
                            Txt(x.title, Wl.type.labelL)
                            spec.about(x).let { if (it.isNotBlank()) Small(it) }
                        }
                        Tag(t(s.label), s.tone)
                    }
                    Chips {
                        d.forEach { doc ->
                            SmallButton(doc.title.take(24), { go(Scr.S279, doc.id) }, icon = Actions.icon(doc))
                        }
                        SmallButton(t(R.string.attach_), attach, icon = Sym.AttachFile, kind = Kind.OUTLINE)
                        if (!s.ends)
                            SmallButton(
                                t(R.string.ready),
                                { m.send { w, op -> m.registry.save(w, op, x.copy(state = "ok", done = true)) } },
                                icon = Sym.Check,
                            )
                    }
                }
            }
        block { m.Refusal() }
        block { Note(t(hint), Sym.Info) }
    }
}

/** The day at the registrar's, from the plan. */
private fun PageScope.registrar() = block {
    val go = LocalGo.current
    val m = model()
    val b = books()
    val c = b?.ceremonies?.find { it.templateKey == "registration" && it.status != CeremonyStatus.CANCELLED }
    if (c != null)
        Rows({
            Line(
                t(R.string.appointment),
                listOfNotNull(c.date?.let { day(it) }, c.startTime?.let { clock(it) }, c.venue.ifBlank { null })
                    .joinToString(" · ")
                    .ifBlank { t(R.string.date_open) },
                plainSub = true,
                arrow = true,
                onClick = { go(Scr.S044, c.id) },
            )
        })
    else if (b != null)
        Rows({
            Line(
                t(R.string.appointment),
                t(R.string.not_planned),
                plainSub = true,
                trailing = {
                    SmallButton(
                        t(R.string.add_),
                        {
                            m.send { w, op ->
                                m.registry.addCeremonies(
                                    w,
                                    op,
                                    listOf(Traditions.ceremony(Traditions.rite("registration")!!, b.wedding, "", 0)),
                                )
                            }
                        },
                    )
                },
            )
        })
}

/** Gifts to a religious or charitable place. They stand apart from the wedding's expenses in every total. */
@Composable
private fun Giving(scr: Scr, caps: Int, note: Int, icon: String, usual: List<Int>) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(scr)
    val p = papers() ?: return Loading(scr)
    val root = Catalogue.categoryId(b.wedding.id, "donation")
    val l = b.expenses.filter { it.nature == Nature.DONATION }.sortedByDescending { it.date }
    val hide = p.flag("giving.hidden", false)
    Page(
        scr,
        bottom = {
            MainButton(t(R.string.enter_a_donation), { go(Scr.S081, "c:$root") }, icon = Sym.VolunteerActivism)
        },
    ) {
        block { Figure(t(caps), rs(b.donations.actual), t(note)) }
        if (l.isEmpty())
            block {
                Empty(
                    icon,
                    t(R.string.nothing_given_so_far),
                    usual.map { t(it) }.joinToString(" · "),
                    actionIcon = null,
                )
            }
        else
            rows(l, { it.id }) { e ->
                val paper = e.documentId != null || p.of("expense", e.id).isNotEmpty()
                Line(
                    if (hide) t(R.string.a_donation) else e.title,
                    listOf(dayMonth(e.date), if (paper) t(R.string.receipt) else t(R.string.no_receipt))
                        .joinToString(" · "),
                    value = rs(b.net(e)),
                    tag = if (b.due(e).isPositive) t(R.string.promised_) else null,
                    tagTone = Tone.WARN,
                    onClick = { go(Scr.S082, e.id) },
                )
            }
        block {
            Rows(
                {
                    SwitchLine(
                        t(R.string.hide_the_names),
                        hide,
                        { on ->
                            m.send { w, op ->
                                m.registry.save(w, op, Setting(w, "giving.hidden", if (on) "1" else "0"))
                            }
                        },
                        t(R.string.hide_the_names_note),
                    )
                },
                {
                    Line(
                        t(R.string.apart_from_expenses),
                        t(R.string.apart_from_expenses_note, rs(b.total.actual)),
                        plainSub = true,
                        tag = t(R.string.always),
                        tagTone = Tone.GOOD,
                    )
                },
            )
        }
        block { m.Refusal() }
    }
}

private val SERVICE =
    ListSpec(
        "service",
        R.string.hymn_or_reading,
        listOf(
            field(Field.What.TITLE, R.string.title, true),
            field(Field.What.EXTRA, R.string.what_it_is),
            field(Field.What.PERSON, R.string.who_sings_or_reads),
            field(Field.What.DETAIL, R.string.number_or_verse),
        ),
        listOf(ListState("open", R.string.open_, Tone.WARN), ListState("ok", R.string.settled_, Tone.GOOD, true)),
    )
private val CUES =
    ListSpec(
        "toasts",
        R.string.toast_or_cue,
        listOf(
            field(Field.What.TITLE, R.string.what_happens, true),
            field(Field.What.PERSON, R.string.who_),
            field(Field.What.TIME, R.string.time),
            field(Field.What.DETAIL, R.string.note),
        ),
        listOf(ListState("open", R.string.open_, Tone.WARN), ListState("ok", R.string.confirmed, Tone.GOOD, true)),
    )
private val SAMAGRI =
    ListSpec(
        "samagri",
        R.string.item,
        listOf(
            field(Field.What.TITLE, R.string.what_is_it, true),
            field(Field.What.MEASURE, R.string.how_much),
            field(Field.What.PERSON, R.string.who_brings_it),
        ),
        ticks = true,
    )
private val MUHURAT =
    ListSpec(
        "muhurat",
        R.string.time_,
        listOf(
            field(Field.What.TITLE, R.string.for_what, true),
            field(Field.What.DATE, R.string.date),
            field(Field.What.TIME, R.string.from_, true),
            field(Field.What.EXTRA, R.string.until_when),
            field(Field.What.DETAIL, R.string.told_by),
        ),
    )
private val ROOTS =
    "aloo potato potatoes onion onions pyaz pyaaz garlic lehsun ginger adrak carrot carrots gajar radish mooli beetroot turnip shalgam shakarkandi sweet_potato arbi suran yam आलू प्याज प्याज़ लहसुन अदरक गाजर मूली चुकंदर शलगम शकरकंद अरबी सूरन"
        .split(' ')
        .toSet()

internal fun Screens.planners() {
    screen(Scr.S352) {
        Planner(Scr.S352, listOf("nikah"), R.string.nikah_ceremony_schedule, R.string.nikah_note, Show.TIME) { x ->
            val l = x.pl.list(PEOPLE.name).filter { it.ceremonyId == x.c.id }
            block {
                val go = LocalGo.current
                Rows(
                    {
                        Line(
                            t(R.string.qazi_and_witnesses),
                            value = "${l.count { it.state == "ok" }} / 3",
                            valueTone = if (l.count { it.state == "ok" } >= 3) Tone.GOOD else Tone.WARN,
                            arrow = true,
                            onClick = { go(Scr.S356) },
                        )
                    },
                    { Line(t(R.string.nikahnama_papers), arrow = true, onClick = { go(Scr.S355) }) },
                    {
                        Line(
                            t(R.string.mahr_register_kept_separate),
                            tag = t(R.string.private_),
                            tagTone = Tone.GOOD,
                            onClick = { go(Scr.S357) },
                        )
                    },
                    if (x.guests > 0)
                        ({
                            Line(
                                t(R.string.packets_needed),
                                t(R.string.one_for_each_guest),
                                plainSub = true,
                                value = x.guests.toString(),
                            )
                        })
                    else null,
                )
            }
        }
    }
    screen(Scr.S353) {
        Planner(Scr.S353, listOf("walima"), R.string.walima_dawat, R.string.walima_note, Show.MONEY) { x ->
            block {
                val go = LocalGo.current
                val halal = "halal" in x.p.list(FOOD)
                Rows(
                    {
                        Line(
                            t(R.string.halal_catering_),
                            t(if (halal) R.string.asked_for_in_preferences else R.string.not_noted_yet),
                            plainSub = true,
                            tag = t(if (halal) R.string.noted else R.string.open_),
                            tagTone = if (halal) Tone.GOOD else Tone.SOFT,
                            arrow = true,
                            onClick = { go(Scr.S349) },
                        )
                    },
                    if (x.guests > 0 && x.spent.isPositive)
                        ({ Line(t(R.string.cost_per_guest), value = about(x.spent.per(x.guests.toLong()))) })
                    else null,
                    { Line(t(R.string.whose_event), value = x.c.side.label(), onClick = { go(Scr.S045, x.c.id) }) },
                    { Line(t(R.string.plates_and_menu), arrow = true, onClick = { go(Scr.C04, "y:${x.c.id}") }) },
                )
            }
        }
    }
    screen(Scr.S354) {
        Planner(
            Scr.S354,
            listOf("manjha", "mayun", "sanchaq"),
            R.string.before_the_nikah,
            R.string.manjha_note,
            Show.MONEY,
        ) { x ->
            block {
                val artists = x.lines.filter { it.extra == "beauty" }.sumOf { it.count ?: 0 }
                Rows(
                    {
                        Line(
                            t(R.string.henna_artists_),
                            t(R.string.one_for_about_25),
                            plainSub = true,
                            value = if (artists > 0) artists.toString() else "—",
                        )
                    },
                    if (x.guests > 0)
                        ({
                            Line(
                                t(R.string.enough_for),
                                value = t(R.string.guests_n, artists * 25),
                                valueTone = if (artists * 25 >= x.guests) Tone.GOOD else Tone.WARN,
                            )
                        })
                    else null,
                )
            }
        }
    }
    screen(Scr.S355) {
        PaperList(
            Scr.S355,
            "nikahpapers",
            R.string.marriage_contract_and_registration,
            R.string.nikahnama_note,
            listOf(
                R.string.identity_of_both,
                R.string.consent_of_the_wali,
                R.string.mahr_written_in,
                R.string.photos_of_both,
                R.string.identity_of_witnesses,
                R.string.register_number,
            ),
            R.string.nikahnama_hint,
        ) {
            block {
                val go = LocalGo.current
                Rows(
                    {
                        Line(
                            t(R.string.mahr_register_kept_separate),
                            tag = t(R.string.private_),
                            tagTone = Tone.GOOD,
                            onClick = { go(Scr.S357) },
                        )
                    },
                    { Line(t(R.string.scan_the_nikahnama), arrow = true, onClick = { go(Scr.S302, "paper") }) },
                )
            }
            registrar()
        }
    }
    screen(Scr.S356) {
        People(
            Scr.S356,
            R.string.officiant_and_witnesses,
            R.string.witnesses_note,
            listOf(R.string.qazi, R.string.vakil, R.string.witness_1, R.string.witness_2),
            listOf("nikah"),
            3,
            R.string.witnesses_hint,
        )
    }
    screen(Scr.S360) {
        Giving(
            Scr.S360,
            R.string.charitable_giving,
            R.string.sadaqah_note,
            Sym.VolunteerActivism,
            listOf(R.string.meals_for_the_needy, R.string.orphanage, R.string.masjid),
        )
    }
    screen(Scr.S364) {
        Planner(
            Scr.S364,
            listOf("haldi", "mehndi", "sangeet"),
            R.string.pre_wedding_celebrations,
            R.string.haldi_note,
            Show.MONEY,
        ) { x ->
            block {
                val go = LocalGo.current
                val cues = x.pl.list(RUN.name).count { r -> x.all.any { it.id == r.ceremonyId } }
                Rows({
                    Line(
                        t(R.string.performances_and_cues),
                        value = cues.toString(),
                        arrow = true,
                        onClick = { go(Scr.S263) },
                    )
                })
            }
        }
    }
    screen(Scr.S365) {
        Planner(Scr.S365, listOf("baraat"), R.string.procession_and_milni, R.string.baraat_note, Show.TIME) { x ->
            val cues = x.pl.list(RUN.name).filter { it.ceremonyId == x.c.id }.sortedBy { it.time }
            block(gap = 8) { SectionTitle(t(R.string.order_of_the_procession)) }
            if (cues.isEmpty())
                block {
                    val names =
                        listOf(
                                R.string.safas_tied to -60,
                                R.string.procession_starts to 0,
                                R.string.milni_at_the_gate to 60,
                                R.string.jaimala to 90,
                            )
                            .map { (n, d) -> t(n) to d }
                    Panel {
                        Txt(t(R.string.no_order_yet), Wl.type.body, Wl.color.soft)
                        SmallButton(
                            t(R.string.start_with_the_usual),
                            {
                                val from = x.c.startTime ?: LocalTime.of(19, 0)
                                x.m.send { w, op ->
                                    x.m.registry.saveAll(
                                        w,
                                        op,
                                        names.map { (n, d) ->
                                            RegisterLine(
                                                newId(),
                                                w,
                                                x.c.side,
                                                RUN.name,
                                                n,
                                                time = from.plusMinutes(d.toLong()),
                                                date = x.c.date,
                                                ceremonyId = x.c.id,
                                                state = "planned",
                                            )
                                        },
                                    )
                                }
                            },
                            icon = Sym.PlaylistAdd,
                        )
                    }
                }
            else
                rows(cues, { "c" + it.id }) { r ->
                    val go = LocalGo.current
                    Line(r.title, r.person, plainSub = true, value = clock(r.time), onClick = { go(Scr.S263) })
                }
        }
    }
    screen(Scr.S366) { Samagri() }
    screen(Scr.S367) { Muhurat() }
    screen(Scr.S369) {
        PaperList(
            Scr.S369,
            "hma",
            R.string.legal_certificate_readiness,
            R.string.hma_note,
            listOf(
                R.string.proof_of_age,
                R.string.proof_of_address,
                R.string.photo_of_pheras_and_card,
                R.string.priests_certificate,
                R.string.three_witnesses,
                R.string.affidavits,
            ),
            R.string.ask_your_registrar,
        ) {
            registrar()
        }
    }
    screen(Scr.S372) {
        Planner(
            Scr.S372,
            listOf("vihara"),
            R.string.paritta_and_venue,
            R.string.vihara_note,
            Show.TIME,
            { x ->
                val n = x.p.setting("monks")?.toIntOrNull()
                Triple(n?.toString() ?: "—", t(R.string.monks), Tone.PLAIN)
            },
        ) { x ->
            block { Counter(x, "monks", R.string.monks_invited) }
            block {
                val go = LocalGo.current
                Rows(
                    { Line(t(R.string.transport_for_them), arrow = true, onClick = { go(Scr.S213) }) },
                    { Line(t(R.string.dana_), arrow = true, onClick = { go(Scr.S374) }) },
                )
            }
        }
    }
    screen(Scr.S373) {
        Planner(Scr.S373, listOf("panchsheel"), R.string.vows_and_sequence, R.string.panchsheel_note, Show.TIME) { x ->
            val steps =
                listOf(
                    R.string.step_lamp,
                    R.string.step_vandana,
                    R.string.step_trisharana,
                    R.string.step_panchsheel,
                    R.string.step_garlands,
                    R.string.step_vows,
                    R.string.step_blessing,
                )
            block(gap = 8) { SectionTitle(t(R.string.usual_order)) }
            block { Order(x, "panchsheel.order", steps) }
        }
    }
    screen(Scr.S374) {
        Giving(
            Scr.S374,
            R.string.sangha_and_community_dana,
            R.string.dana_note,
            Sym.VolunteerActivism,
            listOf(R.string.robes_and_essentials, R.string.vihara_library, R.string.meal_for_the_sangha),
        )
    }
    screen(Scr.S375) {
        Planner(
            Scr.S375,
            listOf("feast"),
            R.string.ahimsa_community_dining,
            R.string.feast_note,
            Show.MONEY,
            { x -> Triple(if (x.guests > 0) x.guests.toString() else "—", t(R.string.plates), Tone.PLAIN) },
        ) { x ->
            block {
                val go = LocalGo.current
                val veg = "veg" in x.p.list(FOOD)
                val dry = x.p.flag("feast.dry", true)
                Rows(
                    {
                        Line(
                            t(R.string.vegetarian),
                            tag = t(if (veg) R.string.noted else R.string.open_),
                            tagTone = if (veg) Tone.GOOD else Tone.SOFT,
                            onClick = { go(Scr.S349) },
                        )
                    },
                    {
                        SwitchLine(
                            t(R.string.without_alcohol),
                            dry,
                            { on ->
                                x.m.send { w, op ->
                                    x.m.registry.save(w, op, Setting(w, "feast.dry", if (on) "1" else "0"))
                                }
                            },
                        )
                    },
                    if (x.guests > 0 && x.spent.isPositive)
                        ({ Line(t(R.string.cost_per_plate), value = about(x.spent.per(x.guests.toLong()))) })
                    else null,
                    {
                        Line(
                            t(R.string.what_is_left_goes_to),
                            t(R.string.leftovers_note),
                            plainSub = true,
                            arrow = true,
                            onClick = { go(Scr.S205) },
                        )
                    },
                )
            }
        }
    }
    screen(Scr.S377) {
        PaperList(
            Scr.S377,
            "buddhistpapers",
            R.string.legal_certificate_checklist,
            R.string.buddhist_registration_note,
            listOf(
                R.string.vihara_certificate,
                R.string.proof_of_age,
                R.string.proof_of_address,
                R.string.three_witnesses,
                R.string.registrars_receipt,
            ),
            R.string.ask_your_registrar,
        ) {
            registrar()
        }
    }
    screen(Scr.S380) {
        Planner(
            Scr.S380,
            listOf("church", "rehearsal"),
            R.string.church_and_officiant,
            R.string.church_note,
            Show.TIME,
        ) { x ->
            block {
                val go = LocalGo.current
                val n = x.pl.list(PEOPLE.name).count { it.ceremonyId == x.c.id && it.state == "ok" }
                Rows(
                    {
                        Line(
                            t(R.string.priest_and_helpers),
                            value = n.toString(),
                            arrow = true,
                            onClick = { go(Scr.S367) },
                        )
                    },
                    { Line(t(R.string.banns_and_certificates), arrow = true, onClick = { go(Scr.S381) }) },
                    {
                        Line(
                            t(R.string.order_of_the_service),
                            value = x.pl.list(SERVICE.name).size.toString(),
                            arrow = true,
                            onClick = { go(Scr.S383) },
                        )
                    },
                )
            }
        }
    }
    screen(Scr.S381) {
        PaperList(
            Scr.S381,
            "churchpapers",
            R.string.church_and_civil_readiness,
            R.string.banns_note,
            listOf(
                R.string.baptism_certificates,
                R.string.confirmation_certificates,
                R.string.preparation_course,
                R.string.no_objection_letter,
                R.string.identity_of_both,
                R.string.photos_of_both,
            ),
            R.string.banns_hint,
        ) {
            block { Banns() }
        }
    }
    screen(Scr.S382) {
        Planner(
            Scr.S382,
            listOf("roce", "madhuram"),
            R.string.pre_wedding_family_blessing,
            R.string.roce_note,
            Show.MONEY,
        )
    }
    screen(Scr.S383) { Service() }
    screen(Scr.S384) {
        Planner(Scr.S384, listOf("cake"), R.string.evening_banquet_and_dance, R.string.cake_note, Show.MONEY) { x ->
            val l = x.pl.list(CUES.name).sortedBy { it.time }
            block { CueList(l, x) }
        }
    }
    screen(Scr.S388) {
        Planner(Scr.S388, listOf("anand", "langar"), R.string.darbar_and_langar, R.string.langar_note, Show.MONEY) { x
            ->
            block {
                val go = LocalGo.current
                Rows(
                    {
                        Line(
                            t(R.string.sangat_for_langar),
                            value = if (x.guests > 0) x.guests.toString() else "—",
                            onClick = { go(Scr.S148) },
                        )
                    },
                    { Line(t(R.string.granthi_and_ragi), arrow = true, onClick = { go(Scr.S367) }) },
                    {
                        Line(
                            t(R.string.vegetarian_only),
                            tag = t(R.string.usual_there),
                            tagTone = Tone.GOOD,
                            onClick = { go(Scr.S398) },
                        )
                    },
                )
            }
        }
    }
    screen(Scr.S389) {
        Planner(
            Scr.S389,
            listOf("chooda", "milni", "doli"),
            R.string.family_rituals_and_shagun,
            R.string.milni_note,
            Show.MONEY,
        ) { x ->
            block { Milni(x) }
        }
    }
    screen(Scr.S390) {
        Planner(
            Scr.S390,
            listOf("vinayak", "vivah", "chovihar", "prabhavna"),
            R.string.jain_ceremony_and_menu,
            R.string.jain_note,
            Show.TIME,
            { x ->
                val s = x.p.setting("sunset")?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
                Triple(
                    s?.let { t(R.string.before_time, clock(it)) } ?: "—",
                    if (s == null) t(R.string.sunset) else null,
                    Tone.PLAIN,
                )
            },
        ) { x ->
            block { Sunset(x) }
            block { RootCheck(x) }
        }
    }
    screen(Scr.S391) {
        Planner(
            Scr.S391,
            listOf("lagan", "bhonu", "madhavsaro", "adarni", "nahan"),
            R.string.lagan_and_baug,
            R.string.parsi_note,
            Show.MONEY,
        ) { x ->
            block {
                val go = LocalGo.current
                Rows(
                    {
                        Line(
                            t(R.string.patras_for_bhonu),
                            value = if (x.guests > 0) x.guests.toString() else "—",
                            onClick = { go(Scr.S148) },
                        )
                    },
                    { Line(t(R.string.dasturji), arrow = true, onClick = { go(Scr.S367) }) },
                )
            }
        }
    }
    screen(Scr.S394) { Notice() }
    screen(Scr.S395) { Blocks() }
    screen(Scr.S396) {
        Planner(
            Scr.S396,
            listOf("vows", "dinner"),
            R.string.non_religious_ceremony,
            R.string.secular_note,
            Show.TIME,
        ) { x ->
            block { Vows(x) }
        }
    }
}

/** A number that is asked for once and kept with the wedding. */
@Composable
private fun Counter(x: Plan, key: String, label: Int) {
    val f = rememberForm(key + x.p.setting(key)) { mapOf("n" to (x.p.setting(key) ?: "")) }
    Panel {
        Beside(align = Alignment.Bottom) {
            f.NumberBox("n", t(label), Modifier.weight(1f), last = true)
            if (f["n"] != (x.p.setting(key) ?: ""))
                SmallButton(
                    t(R.string.save),
                    { x.m.send { w, op -> x.m.registry.save(w, op, Setting(w, key, (f.int("n") ?: 0).toString())) } },
                    Modifier.padding(bottom = 6.dp),
                    Kind.DARK,
                )
        }
    }
}

/**
 * The steps of a ceremony in the usual order; each can be left out, because every place does it a little differently.
 */
@Composable
private fun Order(x: Plan, key: String, steps: List<Int>) {
    val off = x.p.setting(key)?.split(',').orEmpty().filter { it.isNotBlank() }
    Rows(
        *steps
            .mapIndexed { i, s ->
                @Composable {
                    val k = i.toString()
                    CheckLine(
                        "${i + 1}. " + t(s),
                        k !in off,
                        { on ->
                            x.m.send { w, op ->
                                x.m.registry.save(
                                    w,
                                    op,
                                    Setting(w, key, (if (on) off - k else off + k).joinToString(",")),
                                )
                            }
                        },
                        strike = false,
                    )
                }
            }
            .toTypedArray()
    )
}

@Composable
private fun Samagri() {
    val m = model()
    val b = books() ?: return Loading(Scr.S366)
    val pl = plans() ?: return Loading(Scr.S366)
    val edit =
        rememberRegister(SAMAGRI, m) { it.copy(ceremonyId = b.ceremonies.find { c -> c.templateKey == "phera" }?.id) }
    val l = pl.list(SAMAGRI.name)
    val done = l.count { it.done }
    val usual =
        listOf(
                R.string.havan_kund,
                R.string.samidha,
                R.string.ghee_,
                R.string.havan_samagri,
                R.string.kalash,
                R.string.coconut_,
                R.string.mango_leaves,
                R.string.rice_haldi_kumkum,
                R.string.betel_and_supari,
                R.string.flowers_and_garlands,
                R.string.sindoor,
                R.string.mangalsutra,
                R.string.gathbandhan,
                R.string.lamp_and_wicks,
                R.string.camphor_matches,
                R.string.gangajal,
                R.string.asanas,
                R.string.plates_and_bowls,
            )
            .map { t(it) }
    val a = LocalActions.current
    val title = t(R.string.vedi_and_puja_essentials)
    Page(
        Scr.S366,
        bottom = {
            ButtonPair(
                {
                    MainButton(
                        t(R.string.share_),
                        {
                            a.share(
                                title +
                                    "\n" +
                                    l.joinToString("\n") {
                                        (if (it.done) "✓ " else "– ") +
                                            it.title +
                                            it.measure.let { x -> if (x.isBlank()) "" else " ($x)" }
                                    }
                            )
                        },
                        it,
                        Sym.Share,
                        Kind.OUTLINE,
                        l.isNotEmpty(),
                    )
                },
                { MainButton(t(R.string.item), edit::add, it, Sym.Add) },
            )
        },
    ) {
        block {
            Figure(
                title,
                "$done / ${l.size}",
                t(R.string.samagri_note),
                unit = t(R.string.packed_),
                tone = if (l.isNotEmpty() && done == l.size) Tone.GOOD else Tone.PLAIN,
            )
        }
        block { ClosedNote() }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.LocalFireDepartment,
                    t(R.string.nothing_here_yet),
                    t(R.string.samagri_empty),
                    t(R.string.start_with_the_usual),
                    Sym.PlaylistAdd,
                ) {
                    m.send { w, op ->
                        m.registry.saveAll(
                            w,
                            op,
                            usual.mapIndexed { i, n ->
                                RegisterLine(newId(), w, b.wedding.mode.defaultSide, SAMAGRI.name, n, position = i)
                            },
                        )
                    }
                }
            }
        else rows(l.sortedBy { it.done }, { it.id }) { x -> RegisterRow(SAMAGRI, x, m) { edit.open(x) } }
        block { m.Refusal() }
        block { Note(t(R.string.fire_note), Sym.LocalFireDepartment, Tone.WARN) }
    }
}

/** Times that a priest has given. The app writes them down and never works them out. */
@Composable
private fun Muhurat() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S367)
    val p = papers() ?: return Loading(Scr.S367)
    val pl = plans() ?: return Loading(Scr.S367)
    val a = LocalActions.current
    val main = b.wedding.endDate ?: b.wedding.startDate
    val edit = rememberRegister(MUHURAT, m) { it.copy(date = main) }
    val l = pl.list(MUHURAT.name).sortedWith(compareBy({ it.date }, { it.time }))
    var role by rememberSaveable { mutableStateOf("") }
    val who = rememberRegister(PEOPLE, m) { it.copy(extra = role, state = "asked") }
    val roles =
        b.wedding.chosen
            .ifEmpty { listOf("hindu") }
            .mapNotNull { k ->
                mapOf(
                    "hindu" to R.string.pandit,
                    "sikh" to R.string.granthi,
                    "jain" to R.string.pandit,
                    "christian" to R.string.priest,
                    "parsi" to R.string.dastur,
                    "buddhist" to R.string.monk,
                    "muslim" to R.string.qazi,
                )[k]
            }
            .distinct()
            .map { t(it) }
    val word = t(R.string.witness_)
    val team = pl.list(PEOPLE.name).filter { !it.extra.startsWith(word) }
    val next = l.firstOrNull { it.time != null }
    val lang = LocalLang.current
    Page(Scr.S367, bottom = { MainButton(t(R.string.time_), edit::add, icon = Sym.Schedule) }) {
        block {
            Figure(
                t(R.string.auspicious_timings_and_dakshina),
                next?.time?.let { clock(it) } ?: "—",
                t(R.string.muhurat_note),
                unit = next?.title,
            )
        }
        block { ClosedNote() }
        if (l.isEmpty())
            block { Empty(Sym.Schedule, t(R.string.no_times_yet), t(R.string.no_times_note), actionIcon = null) }
        else
            rows(l, { it.id }) { x ->
                Line(
                    x.title,
                    listOf(x.date?.let { dayMonth(it) }.orEmpty(), x.detail)
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    plainSub = true,
                    value = clock(x.time) + if (x.extra.isNotBlank()) " – ${x.extra}" else "",
                    onClick = { edit.open(x) },
                )
            }
        block(gap = 8) { SectionTitle(t(R.string.who_leads_it)) }
        people(
            Plan(b, p, pl, null, m, emptyList(), emptyList()),
            team,
            {
                role = it
                who.add()
            },
            { who.open(it) },
            roles,
            false,
        )
        if (l.isNotEmpty())
            block {
                LinkText(
                    t(R.string.share_the_times),
                    {
                        a.share(
                            l.joinToString("\n") { x ->
                                x.title +
                                    ": " +
                                    Format.date(x.date, lang) +
                                    ", " +
                                    Format.time(x.time, lang) +
                                    if (x.extra.isNotBlank()) " – " + x.extra else ""
                            }
                        )
                    },
                )
            }
        block { m.Refusal() }
        block { Rows({ Line(t(R.string.minute_by_minute), arrow = true, onClick = { go(Scr.S263) }) }) }
    }
}

/**
 * The three Sundays before a church wedding on which it is announced. They follow from the date; which ones were read
 * is ticked off.
 */
@Composable
private fun Banns() {
    val m = model()
    val b = books() ?: return
    val p = papers() ?: return
    val day =
        b.ceremonies.find { it.templateKey == "church" && it.status != CeremonyStatus.CANCELLED }?.date
            ?: b.wedding.endDate
    val done = p.setting("banns")?.split(',').orEmpty().filter { it.isNotBlank() }
    if (day == null) return Note(t(R.string.date_first_), Sym.Event, Tone.WARN)
    val last = day.minusDays(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
    val l = listOf(last.minusWeeks(2), last.minusWeeks(1), last)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(t(R.string.banns_on_three_sundays))
        Rows(
            *l.mapIndexed { i, d ->
                    @Composable {
                        val k = d.toString()
                        CheckLine(
                            t(R.string.reading_n, i + 1),
                            k in done,
                            { on ->
                                m.send { w, op ->
                                    m.registry.save(
                                        w,
                                        op,
                                        Setting(w, "banns", (if (on) done + k else done - k).joinToString(",")),
                                    )
                                }
                            },
                            day(d),
                            tag = if (k !in done && d < b.today) t(R.string.overdue) else null,
                            tagTone = Tone.BAD,
                            strike = false,
                        )
                    }
                }
                .toTypedArray()
        )
    }
}

@Composable
private fun Service() {
    val m = model()
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S383)
    val pl = plans() ?: return Loading(Scr.S383)
    val c = b.ceremonies.find { it.templateKey == "church" }
    val l = pl.list(SERVICE.name)
    var kind by rememberSaveable { mutableStateOf("") }
    val edit = rememberRegister(SERVICE, m) { it.copy(extra = kind, ceremonyId = c?.id, position = l.size) }
    val kinds =
        listOf(
                R.string.processional_,
                R.string.psalm,
                R.string.reading_,
                R.string.offertory,
                R.string.communion_hymn,
                R.string.recessional,
            )
            .map { t(it) }
    val hymns = l.count { x -> x.extra != t(R.string.reading_) }
    val title = t(R.string.order_of_the_service)
    fun up(i: Int) {
        if (i == 0) return
        val x = l[i]
        val y = l[i - 1]
        m.send { w, op -> m.registry.saveAll(w, op, listOf(x.copy(position = i - 1), y.copy(position = i))) }
    }
    Page(
        Scr.S383,
        bottom = {
            ButtonPair(
                {
                    MainButton(
                        t(R.string.share_),
                        {
                            a.share(
                                title +
                                    "\n" +
                                    l.mapIndexed { i, x ->
                                            "${i + 1}. " +
                                                listOf(x.extra, x.title, x.detail, x.person)
                                                    .filter { it.isNotBlank() }
                                                    .joinToString(" · ")
                                        }
                                        .joinToString("\n")
                            )
                        },
                        it,
                        Sym.Share,
                        Kind.OUTLINE,
                        l.isNotEmpty(),
                    )
                },
                {
                    MainButton(
                        t(R.string.hymn_or_reading),
                        {
                            kind = kinds.first()
                            edit.add()
                        },
                        it,
                        Sym.Add,
                    )
                },
            )
        },
    ) {
        block { Figure(t(R.string.nuptial_mass_and_music), t(R.string.hymns_n, hymns), t(R.string.service_note)) }
        block { ClosedNote() }
        if (l.isEmpty())
            block { Empty(Sym.MusicNote, t(R.string.nothing_here_yet), t(R.string.service_empty), actionIcon = null) }
        else
            rows(l.withIndex().toList(), { it.value.id }) { (i, x) ->
                val s = SERVICE.state(x)!!
                Line(
                    "${i + 1}. ${x.title}",
                    listOf(x.extra, x.detail, x.person).filter { it.isNotBlank() }.joinToString(" · "),
                    plainSub = true,
                    tag = t(s.label),
                    tagTone = s.tone,
                    onClick = { edit.open(x) },
                    trailing =
                        if (i > 0) ({ RoundButton(Sym.ArrowUpward, t(R.string.move_up), { up(i) }, edge = false) })
                        else null,
                )
            }
        block {
            Chips {
                kinds
                    .filter { k -> l.none { it.extra == k } }
                    .forEach { k ->
                        SmallButton(
                            k,
                            {
                                kind = k
                                edit.add()
                            },
                            icon = Sym.Add,
                            kind = Kind.OUTLINE,
                        )
                    }
            }
        }
        block { m.Refusal() }
    }
}

@Composable
private fun CueList(l: List<RegisterLine>, x: Plan) {
    val edit = rememberRegister(CUES, x.m) { it.copy(ceremonyId = x.c.id, state = "open") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(t(R.string.toasts_and_cues), t(R.string.add_), edit::add)
        if (l.isEmpty()) Txt(t(R.string.no_toasts_yet), Wl.type.body, Wl.color.soft)
        else
            Rows(
                *l.map { r ->
                        @Composable {
                            val s = CUES.state(r)!!
                            Line(
                                r.title,
                                r.person,
                                plainSub = true,
                                value = r.time?.let { clock(it) },
                                tag = t(s.label),
                                tagTone = s.tone,
                                onClick = { edit.open(r) },
                            )
                        }
                    }
                    .toTypedArray()
            )
    }
}

/** Pairs for the Milni: who embraces whom, so nobody is forgotten and there are enough garlands. */
@Composable
private fun Milni(x: Plan) {
    val spec = remember {
        ListSpec(
            "milni",
            R.string.milni_pair,
            listOf(
                field(Field.What.TITLE, R.string.from_the_grooms_side, true),
                field(Field.What.PERSON, R.string.from_the_brides_side),
                field(Field.What.EXTRA, R.string.relation),
            ),
            ticks = true,
        )
    }
    val edit = rememberRegister(spec, x.m) { it.copy(ceremonyId = x.c.id) }
    val l = x.pl.list(spec.name)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(t(R.string.milni_pairs), t(R.string.add_), edit::add)
        if (l.isEmpty()) Txt(t(R.string.milni_empty), Wl.type.body, Wl.color.soft)
        else {
            Rows(*l.map { r -> @Composable { RegisterRow(spec, r, x.m) { edit.open(r) } } }.toTypedArray())
            Txt(t(R.string.garlands_needed, l.size * 2), Wl.type.label, Wl.color.soft)
        }
    }
}

/**
 * The meal has to be over when the sun sets. The time is entered by hand, because the app doesn't go online to look it
 * up.
 */
@Composable
private fun Sunset(x: Plan) {
    val now = x.p.setting("sunset").orEmpty()
    val f = rememberForm("sunset$now") { mapOf("t" to now) }
    val set = runCatching { LocalTime.parse(now) }.getOrNull()
    val meal = x.all.find { it.templateKey == "chovihar" }
    val end = meal?.endTime ?: meal?.startTime?.plusMinutes(90)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Panel(gap = 8.dp) {
            f.Time("t", t(R.string.sunset_on_that_day))
            if (f["t"] != now)
                SmallButton(
                    t(R.string.save),
                    { x.m.send { w, op -> x.m.registry.save(w, op, Setting(w, "sunset", f["t"])) } },
                    kind = Kind.DARK,
                )
        }
        if (set != null && meal != null && end != null)
            Note(
                t(if (end <= set) R.string.meal_ends_in_time else R.string.meal_too_late, clock(end), clock(set)),
                if (end <= set) Sym.CheckCircle else Sym.Warning,
                if (end <= set) Tone.GOOD else Tone.WARN,
            )
    }
}

/** Looks through the recipes of the planned dishes for vegetables that grow under the ground. */
@Composable
private fun RootCheck(x: Plan) {
    val go = LocalGo.current
    val k = kitchen()
    val ids = x.all.map { it.id }.toSet()
    val dishes = k?.dishes.orEmpty().filter { it.ceremonyId in ids }
    val found = dishes.mapNotNull { d ->
        k!!
            .needsOf(d)
            .mapNotNull { it.item }
            .filter { i ->
                (i.name + " " + i.nameHi + " " + i.aliases).lowercase().split(Regex("[^\\p{L}\\p{M}]+")).any {
                    it in ROOTS
                }
            }
            .takeIf { it.isNotEmpty() }
            ?.let { d to it }
    }
    if (dishes.isEmpty())
        Rows({
            Line(
                t(R.string.menu_check),
                t(R.string.no_dishes_for_check),
                plainSub = true,
                arrow = true,
                onClick = { go(Scr.C04, x.all.find { it.templateKey == "chovihar" }?.let { "y:${it.id}" }) },
            )
        })
    else if (found.isEmpty()) Note(t(R.string.no_roots_found, dishes.size), Sym.CheckCircle, Tone.GOOD)
    else
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Note(t(R.string.roots_found), Sym.Warning, Tone.WARN)
            Rows(
                *found
                    .map { (d, l) ->
                        @Composable {
                            Line(
                                d.label(),
                                l.map { it.label() }.joinToString(", "),
                                plainSub = true,
                                onClick = { go(Scr.C04, "d:${d.id}") },
                            )
                        }
                    }
                    .toTypedArray()
            )
        }
}

/**
 * The waiting time after a notice under the Special Marriage Act. The dates are worked out, whether everything is in
 * order the officer decides.
 */
@Composable
private fun Notice() {
    val go = LocalGo.current
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val m = model()
    val b = books() ?: return Loading(Scr.S394)
    val p = papers() ?: return Loading(Scr.S394)
    fun date(k: String) = p.setting(k)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val given = date("notice.given")
    val shown = date("notice.shown") ?: given
    val first = shown?.plusDays(31)
    val until = given?.plusMonths(3)
    val gone = shown?.let { ChronoUnit.DAYS.between(it, b.today).coerceIn(0, 30) }
    val objection = p.flag("notice.objection", false)
    val f =
        rememberForm("notice$given$shown") {
            mapOf("given" to (given?.toString() ?: ""), "shown" to (shown?.toString() ?: ""))
        }
    val c = b.ceremonies.find { it.templateKey == "civil" && it.status != CeremonyStatus.CANCELLED }
    val planned = c?.date
    Page(
        Scr.S394,
        bottom = {
            MainButton(
                t(R.string.save),
                {
                    m.send(f, { shell.say(saved) }) { w, op ->
                        m.registry.saveAll(
                            w,
                            op,
                            listOf(
                                Setting(w, "notice.given", f["given"]),
                                Setting(w, "notice.shown", f["shown"].ifBlank { f["given"] }),
                            ),
                        )
                    }
                },
                icon = Sym.Check,
                busy = m.busy,
                enabled = f["given"].isNotBlank(),
            )
        },
    ) {
        block {
            Figure(
                t(R.string.statutory_notice_window),
                gone?.let { "$it / 30" } ?: "—",
                t(R.string.notice_note),
                unit = t(R.string.days),
                tone = if (gone == 30L && !objection) Tone.GOOD else Tone.PLAIN,
            ) {
                Meter((gone ?: 0) / 30f to Tone.DARK)
            }
        }
        block { ClosedNote() }
        block {
            Panel(gap = 12.dp) {
                f.Date("given", t(R.string.notice_handed_in), optional = true)
                f.Date("shown", t(R.string.notice_put_up), optional = true)
                f.OtherIssues("given", "shown")
            }
        }
        if (first != null && until != null)
            block {
                Rows(
                    {
                        Line(
                            t(R.string.earliest_day),
                            value = day(first),
                            valueTone = if (b.today >= first) Tone.GOOD else Tone.PLAIN,
                        )
                    },
                    {
                        Line(
                            t(R.string.notice_valid_until),
                            value = day(until),
                            valueTone = if (b.today > until) Tone.BAD else Tone.PLAIN,
                        )
                    },
                    planned?.let { d ->
                        {
                            Line(
                                t(R.string.planned_day),
                                value = day(d),
                                tag =
                                    t(
                                        if (d < first) R.string.too_early
                                        else if (d > until) R.string.too_late else R.string.fits_
                                    ),
                                tagTone = if (d < first || d > until) Tone.BAD else Tone.GOOD,
                                onClick = { go(Scr.S044, c.id) },
                            )
                        }
                    },
                )
            }
        block {
            Rows(
                {
                    SwitchLine(
                        t(R.string.objection_was_raised),
                        objection,
                        { on ->
                            m.send { w, op ->
                                m.registry.save(w, op, Setting(w, "notice.objection", if (on) "1" else "0"))
                            }
                        },
                        t(R.string.objection_note),
                    )
                },
                { Line(t(R.string.affidavits), arrow = true, onClick = { go(Scr.S280) }) },
                { Line(t(R.string.three_witnesses), arrow = true, onClick = { go(Scr.S393) }) },
            )
        }
        block { m.Refusal() }
        block { Note(t(R.string.notice_hint), Sym.Info) }
    }
}

/** Two ceremonies and what both families share, next to each other and with equal weight. */
@Composable
private fun Blocks() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S395)
    val g = guests()
    val live = b.ceremonies.filter { it.status != CeremonyStatus.CANCELLED }
    val shared = live.filter { it.templateKey == "together" || it.templateKey == "reception" }
    val blocks =
        live
            .filter {
                it !in shared && Traditions.rite(it.templateKey)?.sort == Sort.RELIGIOUS ||
                    it.templateKey in setOf("first", "second")
            }
            .sortedWith(compareBy({ it.date }, { it.startTime }))
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val names = blocks.map { it.tradition }.filter { it.isNotBlank() && it != "interfaith" }.distinct()
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    fun cost(l: List<Ceremony>) = l.sumMoney { b.ceremonyLine(it.id)?.sum?.actual ?: Money.ZERO }
    Page(
        Scr.S395,
        bottom = {
            if (blocks.isEmpty())
                MainButton(
                    t(R.string.take_into_the_plan),
                    {
                        val l =
                            listOf("first", "second", "together").mapNotNull(Traditions::rite).map {
                                Traditions.ceremony(it, b.wedding, "interfaith", 0)
                            }
                        m.send(onDone = { shell.say(saved) }) { w, op -> m.registry.addCeremonies(w, op, l) }
                    },
                    icon = Sym.Add,
                    busy = m.busy,
                )
            else MainButton(t(R.string.choose_both_traditions), { go(Scr.S345) }, icon = Sym.Tune, kind = Kind.OUTLINE)
        },
    ) {
        block {
            Figure(
                t(R.string.multi_tradition_combination),
                if (names.isEmpty()) t(R.string.two_ceremonies) else t(R.string.traditions_n, names.size),
                t(R.string.interfaith_note),
            )
        }
        block { ClosedNote() }
        if (blocks.isEmpty())
            block { Empty(Sym.Celebration, t(R.string.not_planned), t(R.string.interfaith_empty), actionIcon = null) }
        else {
            cards(blocks, { it.id }) { c ->
                val n = g?.byCeremony?.find { it.ceremony.id == c.id }?.attending ?: 0
                Panel(onClick = { open = c.id }) {
                    Beside(gap = 0.dp) {
                        Caps(
                            if (c.tradition.isBlank() || c.tradition == "interfaith") t(R.string.choose_its_tradition)
                            else traditionName(c.tradition),
                            Modifier.weight(1f),
                        )
                        Txt(rs(cost(listOf(c))) + (c.budget?.let { " / " + rs(it) } ?: ""), Wl.type.mono)
                    }
                    Txt(c.label(), Wl.type.title)
                    Txt(
                        listOf(
                                c.date?.let { day(it) }.orEmpty(),
                                c.startTime?.let { clock(it) }.orEmpty(),
                                if (n > 0) t(R.string.guests_n, n) else "",
                            )
                            .filter { it.isNotBlank() }
                            .joinToString(" · "),
                        Wl.type.body,
                        Wl.color.soft,
                    )
                }
            }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.shared_by_both),
                            shared.map { it.label() }.joinToString(", ").ifBlank { t(R.string.nothing_shared_yet) },
                            plainSub = true,
                            value = rs(cost(shared)),
                            onClick = shared.firstOrNull()?.let { { go(Scr.S044, it.id) } },
                        )
                    },
                    { Line(t(R.string.who_pays_for_what), arrow = true, onClick = { go(Scr.S234) }) },
                    { Line(t(R.string.counters_), arrow = true, onClick = { go(Scr.S398) }) },
                )
            }
        }
        block { m.Refusal() }
    }
    open?.let { CeremonySheet(b, b.ceremony(it), m) { open = null } }
}

/** Two texts, each covered until its owner opens it, so the vows stay a surprise. */
@Composable
private fun Vows(x: Plan) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val w = x.b.wedding
    val names =
        listOf(
            "vows.one" to w.partnerOne.ifBlank { t(R.string.partner_1) },
            "vows.two" to w.partnerTwo.ifBlank { t(R.string.partner_2) },
        )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(t(R.string.personal_vows_))
        Rows(
            *names
                .map { (k, n) ->
                    @Composable {
                        val has = !x.p.setting(k).isNullOrBlank()
                        Line(
                            n,
                            t(if (has) R.string.written_covered else R.string.not_written_yet),
                            plainSub = true,
                            icon = Sym.EditNote,
                            iconTone = Tone.SOFT,
                            tag = if (has) t(R.string.ready) else null,
                            tagTone = Tone.GOOD,
                            arrow = true,
                            onClick = { open = k },
                        )
                    }
                }
                .toTypedArray()
        )
    }
    open?.let { k ->
        val f = rememberForm(k) { mapOf("t" to (x.p.setting(k) ?: "")) }
        Sheet(names.first { it.first == k }.second, { open = null }) {
            f.Text("t", t(R.string.personal_vows_), lines = 8, last = true)
            Txt(
                t(R.string.words_n, f["t"].split(Regex("\\s+")).count { it.isNotBlank() }),
                Wl.type.label,
                Wl.color.soft,
            )
            MainButton(
                t(R.string.save),
                { x.m.send(f, { open = null }) { w, op -> x.m.registry.save(w, op, Setting(w, k, f["t"].trim())) } },
                icon = Sym.Check,
                kind = Kind.DARK,
                busy = x.m.busy,
            )
        }
    }
}
