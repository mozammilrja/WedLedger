package com.wedledger.feature.traditions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.wedledger.core.data.*
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*

fun Screens.traditions() {
    screen(Scr.S341) { Choose() }
    screen(Scr.S342) { Branches() }
    screen(Scr.S343) { Regions() }
    screen(Scr.S344) { Communities() }
    screen(Scr.S345) { Groups() }
    screen(Scr.S346) { Preview() }
    screen(Scr.S347) { Select() }
    screen(Scr.S348) { Categories() }
    screen(Scr.S349) { Food() }
    screen(Scr.S350) { Ready() }
    screen(Scr.S059) { Library() }
    screen(Scr.S397) { Builder() }
    screen(Scr.S399) { Exchange() }
    planners()
    dashboards()
    mahr()
    settlements()
}

internal val Wedding.chosen
    get() = traditions.split(',').filter { it.isNotBlank() }

internal fun Papers.list(name: String): List<String> = setting(name)?.split(',')?.filter { it.isNotBlank() }.orEmpty()

@Composable internal fun Named.text() = of(LocalLang.current)

internal const val REGION = "trad.regions"
internal const val COMMUNITY = "trad.communities"
internal const val BRANCH = "trad.branches"
internal const val FOOD = "diet.offer"
internal const val FOOD_OWN = "diet.own"

@Composable
internal fun Sort.label() =
    t(
        when (this) {
            Sort.RELIGIOUS -> R.string.religious
            Sort.CULTURAL -> R.string.cultural
            Sort.LEGAL -> R.string.legal_
            Sort.CELEBRATION -> R.string.celebration
        }
    )

internal val Sort.tone
    get() =
        when (this) {
            Sort.RELIGIOUS -> Tone.DARK
            Sort.CULTURAL -> Tone.WARN
            Sort.LEGAL -> Tone.INFO
            Sort.CELEBRATION -> Tone.SOFT
        }

/**
 * What the choices so far propose: the ceremonies of the chosen region or community, or else the usual ones of the
 * tradition. Nothing that is in the plan already.
 */
internal fun proposed(b: Books, p: Papers): List<Pair<Rite, String>> {
    val there = b.ceremonies.filter { it.status != CeremonyStatus.CANCELLED }.map { it.templateKey }.toSet()
    val customs =
        Traditions.REGIONS.filter { it.key in p.list(REGION) } +
            Traditions.COMMUNITIES.filter { it.key in p.list(COMMUNITY) }
    return b.wedding.chosen
        .mapNotNull(Traditions::of)
        .flatMap { tr ->
            val own = customs.filter { it.tradition == tr.key }
            val keys =
                if (own.isEmpty()) tr.rites.map { it.key }
                else
                    own.flatMap { it.rites } +
                        if (own.any { c -> c in Traditions.COMMUNITIES }) emptyList() else listOf("registration")
            keys.distinct().mapNotNull(Traditions::rite).map { it to tr.key }
        }
        .distinctBy { it.first.key }
        .filter { it.first.key !in there }
        .sortedWith(compareBy({ it.first.days }, { it.first.time }))
}

@Composable
private fun Choice(title: String, note: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Panel(
        modifier.semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on },
        onClick,
        on,
        padding = PaddingValues(12.dp),
    ) {
        Beside(gap = 4.dp, align = Alignment.Top) {
            Txt(title, Wl.type.title, modifier = Modifier.weight(1f))
            Icon(
                if (on) Sym.CheckCircle else Sym.RadioButtonUnchecked,
                18.dp,
                if (on) Wl.color.primary else Wl.color.outline,
                on,
            )
        }
        Txt(note, Wl.type.label, Wl.color.soft)
    }

/** Cards two by two; with large letters they stand below each other. */
@Composable
private fun <T> Pairs(l: List<T>, card: @Composable (T, Modifier) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val wide = !largeLetters()
        l.chunked(if (wide) 2 else 1).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                row.forEach { card(it, Modifier.weight(1f).fillMaxHeight()) }
                if (wide && row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }

@Composable
private fun Choose() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S341)
    val w = b.wedding
    val f = rememberForm("trad${w.id}") { mapOf("t" to w.traditions) }
    val on = f["t"].split(',').filter { it.isNotBlank() }
    fun next(to: Scr, list: List<String>) {
        if (list.joinToString(",") == w.traditions) go(to)
        else
            m.send(f, { go(to) }) { id, op ->
                m.ledger.changeWedding(id, op, w.copy(traditions = list.joinToString(",")))
            }
    }
    Page(
        Scr.S341,
        state = "1/10",
        bottom = {
            MainButton(
                t(R.string.continue_to_denomination_and_region),
                { next(Scr.S342, on) },
                busy = m.busy,
                enabled = on.isNotEmpty(),
            )
            MainButton(
                t(R.string.without_a_tradition),
                { next(Scr.S347, emptyList()) },
                kind = Kind.OUTLINE,
                busy = m.busy,
            )
        },
    ) {
        block { Heading(t(R.string.choose_wedding_tradition), note = t(R.string.choose_tradition_note)) }
        block { ClosedNote() }
        block {
            Beside(gap = 0.dp) {
                Txt(t(R.string.kept_private_multi), Wl.type.label, Wl.color.soft, Modifier.weight(1f))
                Tag(t(R.string.chosen_n, on.size), if (on.isEmpty()) Tone.SOFT else Tone.BAD)
            }
        }
        block {
            Pairs(Traditions.ALL) { x, mod ->
                val yes = x.key in on
                Choice(x.name.text(), x.about.text(), yes, mod) {
                    f["t"] = (if (yes) on - x.key else on + x.key).joinToString(",")
                }
            }
        }
        block { f.OtherIssues() }
        block { Note(t(R.string.aid_not_ruling), Sym.Info) }
    }
}

@Composable
private fun Branches() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S342)
    val p = papers() ?: return Loading(Scr.S342)
    val f = rememberForm("branch") { mapOf("b" to p.list(BRANCH).joinToString(",")) }
    val on = f["b"].split(',').filter { it.isNotBlank() }
    val mine = b.wedding.chosen.mapNotNull(Traditions::of).filter { it.branches.isNotEmpty() }
    val rest = Traditions.ALL.filter { it.branches.isNotEmpty() && it !in mine }
    var all by rememberSaveable { mutableStateOf(mine.isEmpty()) }
    fun next(save: Boolean) {
        if (!save) go(Scr.S343)
        else m.send(f, { go(Scr.S343) }) { w, op -> m.registry.save(w, op, Setting(w, BRANCH, on.joinToString(","))) }
    }
    Page(
        Scr.S342,
        state = "2/10",
        bottom = {
            MainButton(t(R.string.continue_to_regional_tradition), { next(true) }, busy = m.busy)
            MainButton(t(R.string.skip_denomination), { next(false) }, kind = Kind.OUTLINE)
        },
    ) {
        block { Heading(t(R.string.denomination_optional), note = t(R.string.denomination_note)) }
        for (x in if (all) mine + rest else mine) {
            block(gap = 8) { SectionTitle(x.name.text()) }
            block {
                Chips {
                    x.branches.forEach { n ->
                        val yes = n.en in on
                        Chip(n.text(), yes, { f["b"] = (if (yes) on - n.en else on + n.en).joinToString(",") })
                    }
                }
            }
        }
        if (!all && rest.isNotEmpty()) block { LinkText(t(R.string.show_others), { all = true }) }
        block { Note(t(R.string.denomination_private), Sym.Lock) }
    }
}

@Composable
private fun Regions() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S343)
    val p = papers() ?: return Loading(Scr.S343)
    val f = rememberForm("region") { mapOf("r" to p.list(REGION).joinToString(","), "q" to "") }
    val on = f["r"].split(',').filter { it.isNotBlank() }
    val q = f["q"].trim()
    val mine = b.wedding.chosen
    val l =
        Traditions.REGIONS.filter { c ->
            q.isEmpty() && (mine.isEmpty() || c.tradition in mine) ||
                q.isNotEmpty() && listOf(c.name.en, c.name.hi, c.about.en, c.about.hi).any { it.contains(q, true) }
        }
    Page(
        Scr.S343,
        state = "3/10",
        bottom = {
            MainButton(
                t(R.string.continue_to_community_template),
                {
                    m.send(f, { go(Scr.S344) }) { w, op ->
                        m.registry.save(w, op, Setting(w, REGION, on.joinToString(",")))
                    }
                },
                busy = m.busy,
            )
            MainButton(t(R.string.skip_regional_template), { go(Scr.S344) }, kind = Kind.OUTLINE)
        },
    ) {
        block { Heading(t(R.string.regional_wedding_tradition), note = t(R.string.region_note_)) }
        block { f.Text("q", t(R.string.state_or_region), hint = t(R.string.search_region), last = true) }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.SearchOff,
                    t(R.string.no_matches),
                    t(R.string.no_region_note),
                    t(R.string.own_ceremonies),
                    Sym.Edit,
                ) {
                    go(Scr.S397)
                }
            }
        else
            block {
                Pairs(l) { c, mod ->
                    val yes = c.key in on
                    Choice(c.name.text(), c.about.text(), yes, mod) {
                        f["r"] = (if (yes) on - c.key else on + c.key).joinToString(",")
                    }
                }
            }
    }
}

@Composable
private fun Communities() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S344)
    val p = papers() ?: return Loading(Scr.S344)
    val f = rememberForm("comm") { mapOf("c" to p.list(COMMUNITY).joinToString(",")) }
    val on = f["c"].split(',').filter { it.isNotBlank() }
    val mine = b.wedding.chosen
    val l = Traditions.COMMUNITIES.sortedBy { if (it.tradition in mine) 0 else 1 }
    Page(
        Scr.S344,
        state = "4/10",
        bottom = {
            MainButton(
                t(R.string.continue_to_multi_tradition_setup),
                {
                    m.send(f, { go(Scr.S345) }) { w, op ->
                        m.registry.save(w, op, Setting(w, COMMUNITY, on.joinToString(",")))
                    }
                },
                busy = m.busy,
            )
            MainButton(t(R.string.start_without_community_template), { go(Scr.S345) }, kind = Kind.OUTLINE)
        },
    ) {
        block { Heading(t(R.string.community_template), note = t(R.string.community_note)) }
        cards(l, { it.key }) { c ->
            val yes = c.key in on
            Panel(
                Modifier.semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = yes },
                { f["c"] = (if (yes) on - c.key else on + c.key).joinToString(",") },
                yes,
            ) {
                Beside(gap = 0.dp) {
                    Txt(c.name.text(), Wl.type.title, modifier = Modifier.weight(1f))
                    if (yes) Tag(t(R.string.chosen), Tone.BAD)
                }
                Txt(c.about.text(), Wl.type.body, Wl.color.soft)
            }
        }
    }
}

/** Which ceremonies belong together, each group with its own budget. No group is the main one. */
internal fun groups(b: Books): List<Pair<String, List<Ceremony>>> {
    val l = b.ceremonies.filter { it.status != CeremonyStatus.CANCELLED }
    val by = l.groupBy { c -> c.tradition.ifBlank { Traditions.traditionOf(c.templateKey).orEmpty() } }
    return b.wedding.chosen.map { it to by[it].orEmpty() } +
        by.filterKeys { it !in b.wedding.chosen }.toList().sortedBy { it.first.isEmpty() }
}

internal fun home(tradition: String): Scr? =
    when (tradition) {
        "muslim" -> Scr.S351
        "hindu" -> Scr.S363
        "buddhist" -> Scr.S371
        "christian" -> Scr.S379
        "sikh" -> Scr.S387
        "jain" -> Scr.S390
        "parsi" -> Scr.S391
        "civil" -> Scr.S393
        "interfaith" -> Scr.S395
        "secular" -> Scr.S396
        else -> null
    }

@Composable internal fun traditionName(key: String) = Traditions.of(key)?.name?.text() ?: t(R.string.for_everybody)

@Composable
private fun Groups() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S345)
    val l = groups(b)
    var add by rememberSaveable { mutableStateOf(false) }
    val w = b.wedding
    Page(Scr.S345, state = "5/10", bottom = { MainButton(t(R.string.preview_ceremony_timeline), { go(Scr.S346) }) }) {
        block { Heading(t(R.string.multi_tradition_setup), note = t(R.string.groups_note)) }
        block { m.Refusal() }
        if (l.isEmpty())
            block { Empty(Sym.Celebration, t(R.string.no_group_yet), t(R.string.no_group_note), actionIcon = null) }
        else
            cards(l.withIndex().toList(), { it.value.first + it.index }) { (i, g) ->
                val sum = g.second.mapNotNull { it.budget }.sumMoney { it }
                val to = home(g.first)
                Panel(onClick = to?.let { { go(it) } }) {
                    val large = largeLetters()
                    val caps: @Composable (Modifier) -> Unit = {
                        Caps(
                            t(R.string.group_n, ('A' + i % 26).toString()),
                            it,
                            if (i % 2 == 0) Wl.color.primary else Wl.color.info,
                        )
                    }
                    if (large) caps(Modifier)
                    Beside(gap = 0.dp) {
                        if (!large) caps(Modifier.weight(1f))
                        Txt(if (sum.isZero) t(R.string.no_budget_yet) else rs(sum), Wl.type.mono)
                    }
                    Txt(traditionName(g.first), Wl.type.title)
                    Txt(
                        g.second
                            .map { it.label() }
                            .joinToString(", ")
                            .ifBlank { Traditions.of(g.first)?.about?.text().orEmpty() },
                        Wl.type.body,
                        Wl.color.soft,
                    )
                }
            }
        block {
            MainButton(t(R.string.add_another_tradition_group), { add = true }, icon = Sym.Add, kind = Kind.OUTLINE)
        }
    }
    if (add)
        ChooseSheet(
            t(R.string.add_another_tradition_group),
            Traditions.ALL.filter { it.key !in w.chosen }.map { Option(it.key, it.name.text(), it.about.text()) },
            null,
            { add = false },
        ) { k ->
            add = false
            m.send { id, op -> m.ledger.changeWedding(id, op, w.copy(traditions = (w.chosen + k).joinToString(","))) }
        }
}

@Composable
private fun Preview() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S346)
    val p = papers() ?: return Loading(Scr.S346)
    val main = b.wedding.endDate ?: b.wedding.startDate
    val there = b.ceremonies.filter { it.status != CeremonyStatus.CANCELLED }
    val new = proposed(b, p)
    class Row1(
        val key: String,
        val name: String,
        val date: java.time.LocalDate?,
        val time: java.time.LocalTime?,
        val sort: Sort?,
        val extra: String,
        val c: Ceremony?,
    )
    val lang = LocalLang.current
    val all =
        (there.map { c ->
                Row1(
                    c.id,
                    c.label(),
                    c.date,
                    c.startTime,
                    Traditions.rite(c.templateKey)?.sort,
                    listOf(c.venue, c.guestsExpected?.let { t(R.string.guests_n, it) }.orEmpty())
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    c,
                )
            } +
                new.map { (r, _) ->
                    Row1(
                        "n" + r.key,
                        r.name.of(lang),
                        main?.plusDays(r.days.toLong()),
                        r.at,
                        r.sort,
                        t(R.string.proposed_),
                        null,
                    )
                })
            .sortedWith(compareBy({ it.date ?: java.time.LocalDate.MAX }, { it.time }))
    Page(Scr.S346, state = "6/10", bottom = { MainButton(t(R.string.customize_ceremonies), { go(Scr.S347) }) }) {
        block { Heading(t(R.string.ceremony_template_preview), note = t(R.string.preview_note)) }
        if (main == null)
            block {
                Note(
                    t(R.string.date_first_),
                    Sym.Event,
                    Tone.WARN,
                    action = { SmallButton(t(R.string.open), { go(Scr.S028) }) },
                )
            }
        if (all.isEmpty())
            block {
                Empty(
                    Sym.Event,
                    t(R.string.nothing_to_preview),
                    t(R.string.nothing_to_preview_note),
                    t(R.string.choose_wedding_tradition),
                    null,
                ) {
                    go(Scr.S341)
                }
            }
        else
            rows(all.withIndex().toList(), { it.value.key }) { (i, x) ->
                Line(
                    "${i + 1}. ${x.name}",
                    listOf(x.date?.let { day(it) }.orEmpty(), x.time?.let { clock(it) }.orEmpty(), x.extra)
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    plainSub = true,
                    tag = x.sort?.label(),
                    tagTone = x.sort?.tone ?: Tone.SOFT,
                    soft = x.c == null,
                    onClick = x.c?.let { { go(Scr.S044, it.id) } },
                )
            }
        block { Note(t(R.string.customs_apart_note), Sym.Info) }
    }
}

/** What usually has to be arranged for a ceremony, as lines that can be ticked off, priced and entered as expenses. */
internal val ARRANGE =
    ListSpec(
        "arr",
        R.string.arrangement,
        listOf(
            field(Field.What.TITLE, R.string.what_has_to_be_arranged, true),
            field(Field.What.VENDOR, R.string.vendor),
            field(Field.What.PERSON, R.string.responsible),
            field(Field.What.TIME, R.string.time),
            field(Field.What.COUNT, R.string.how_many),
            field(Field.What.AMOUNT, R.string.cost),
            field(Field.What.DETAIL, R.string.note),
        ),
        listOf(
            ListState("open", R.string.open_, Tone.WARN),
            ListState("booked", R.string.booked, Tone.INFO),
            ListState("ready", R.string.ready, Tone.GOOD, true),
        ),
    )

internal fun arrange(b: Books, c: Ceremony, hints: List<Hint>, lang: Lang, from: Int = 0) = hints.mapIndexed { i, h ->
    RegisterLine(
        newId(),
        b.wedding.id,
        c.side,
        ARRANGE.name,
        h.name.of(lang),
        extra = h.category,
        ceremonyId = c.id,
        state = "open",
        position = from + i,
    )
}

@Composable
private fun Select() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S347)
    val p = papers() ?: return Loading(Scr.S347)
    val new = proposed(b, p)
    val there = b.ceremonies.sortedBy { it.position }
    val lang = LocalLang.current
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val f =
        rememberForm("select${new.joinToString { it.first.key }}") {
            new.associate { (r, _) -> r.key to if (r.optional) "0" else "1" } + mapOf("lines" to "1")
        }
    var rename by rememberSaveable { mutableStateOf<String?>(null) }
    var own by rememberSaveable { mutableStateOf(false) }
    val on = new.filter { f.flag(it.first.key) }
    fun next() {
        if (on.isEmpty()) return go(Scr.S348)
        val list = on.map { (r, k) ->
            val c = Traditions.ceremony(r, b.wedding, k, 0)
            val name = f["en:${r.key}"].ifBlank { null }
            val hi = f["hi:${r.key}"].ifBlank { null }
            c.copy(name = name ?: c.name, nameHi = hi ?: c.nameHi)
        }
        m.send(
            f,
            {
                shell.say(saved)
                go(Scr.S348)
            },
        ) { w, op ->
            m.registry.addCeremonies(
                w,
                op,
                list,
                if (f.flag("lines")) list.zip(on).flatMap { (c, r) -> arrange(b, c, r.first.hints, lang) }
                else emptyList(),
            )
        }
    }
    Page(
        Scr.S347,
        state = "7/10",
        bottom = {
            MainButton(
                if (on.isEmpty()) t(R.string.continue_to_expense_categories) else t(R.string.add_n_ceremonies, on.size),
                ::next,
                busy = m.busy,
            )
        },
    ) {
        block { Heading(t(R.string.select_and_customize_ceremonies), note = t(R.string.select_note)) }
        block { ClosedNote() }
        if (new.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.proposed_)) }
            rows(new, { "n" + it.first.key }) { (r, _) ->
                CheckLine(
                    f["en:${r.key}"].ifBlank { r.name.en }.takeIf { lang == Lang.EN }
                        ?: f["hi:${r.key}"].ifBlank { r.name.of(Lang.HI) },
                    f.flag(r.key),
                    { x -> f[r.key] = if (x) "1" else "0" },
                    (if (lang == Lang.EN) r.name.hi else r.name.en) + " · " + r.sort.label(),
                    onOpen = { rename = r.key },
                    strike = false,
                    choice = true,
                )
            }
            block {
                Rows({
                    SwitchLine(
                        t(R.string.with_a_list_for_each),
                        f.flag("lines"),
                        { f["lines"] = it },
                        t(R.string.with_a_list_note),
                    )
                })
            }
        }
        if (there.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.in_your_plan)) }
            rows(there, { it.id }) { c ->
                val off = c.status == CeremonyStatus.CANCELLED
                CheckLine(
                    c.label(),
                    !off,
                    { x ->
                        m.send { w, op ->
                            m.registry.saveCeremony(
                                w,
                                op,
                                c.copy(status = if (x) CeremonyStatus.PLANNED else CeremonyStatus.CANCELLED),
                            )
                        }
                    },
                    listOf(if (lang == Lang.EN) c.nameHi else c.name, c.date?.let { dayMonth(it) }.orEmpty())
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    onOpen = { rename = c.id },
                    strike = false,
                    choice = true,
                )
            }
        }
        block { MainButton(t(R.string.add_custom_ceremony), { own = true }, icon = Sym.Add, kind = Kind.OUTLINE) }
        block { m.Refusal() }
        block { f.OtherIssues() }
    }
    if (own) CeremonySheet(b, null, m) { own = false }
    rename?.let { k ->
        val c = b.ceremony(k)
        if (c != null) CeremonySheet(b, c, m) { rename = null }
        else
            new.find { it.first.key == k }
                ?.first
                ?.let { r ->
                    val x =
                        rememberForm("rn$k") {
                            mapOf("en" to f["en:$k"].ifBlank { r.name.en }, "hi" to f["hi:$k"].ifBlank { r.name.hi })
                        }
                    Sheet(r.name.text(), { rename = null }) {
                        x.Text("en", t(R.string.name_in_english))
                        x.Text("hi", t(R.string.name_in_hindi), last = true)
                        MainButton(
                            t(R.string.take_over),
                            {
                                f["en:$k"] = x["en"].trim()
                                f["hi:$k"] = x["hi"].trim()
                                rename = null
                            },
                            icon = Sym.Check,
                            kind = Kind.DARK,
                        )
                    }
                }
    }
}

/** A ceremony of one's own, or new names for one from the library. */
@Composable
internal fun CeremonySheet(b: Books, c: Ceremony?, m: ScreenModel, onClose: () -> Unit) {
    val f =
        rememberForm("cer${c?.id}") {
            mapOf(
                "id" to (c?.id ?: newId()),
                "en" to (c?.name ?: ""),
                "hi" to (c?.nameHi ?: ""),
                "date" to (c?.date?.toString() ?: ""),
                "time" to (c?.startTime?.toString() ?: ""),
                "group" to (c?.tradition ?: ""),
            )
        }
    Sheet(t(if (c == null) R.string.add_custom_ceremony else R.string.edit), onClose) {
        ClosedNote()
        f.Text("en", t(R.string.name_in_english), caps = KeyboardCapitalization.Words)
        f.Text("hi", t(R.string.name_in_hindi))
        Beside(align = Alignment.Top) {
            f.Date("date", t(R.string.date), Modifier.weight(1f), true)
            f.Time("time", t(R.string.time), Modifier.weight(1f))
        }
        f.Pick(
            "group",
            t(R.string.group),
            Traditions.ALL.map { Option(it.key, it.name.text()) },
            none = t(R.string.for_everybody),
        )
        f.issue("name")?.let { Note(it.sentence(), Sym.Error, Tone.BAD) }
        f.OtherIssues("name", "date", "time")
        MainButton(
            t(R.string.save),
            {
                val en = f["en"].trim()
                val hi = f["hi"].trim()
                m.send(f, { onClose() }) { w, op ->
                    m.registry.saveCeremony(
                        w,
                        op,
                        (c ?: Ceremony(f["id"], w, b.wedding.mode.defaultSide, "")).copy(
                            name = en.ifBlank { hi },
                            nameHi = hi,
                            date = f.date("date"),
                            startTime = f.time("time"),
                            tradition = f["group"],
                        ),
                    )
                }
            },
            icon = Sym.Check,
            kind = Kind.DARK,
            busy = m.busy,
        )
    }
}

@Composable
private fun Categories() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S348)
    val mine = b.wedding.chosen.mapNotNull(Traditions::of).ifEmpty { Traditions.ALL }
    val all = mine.flatMap { it.categories }.distinctBy { it.first.en }
    fun there(n: Named) = b.categories.find { !it.archived && it.name.equals(n.en, true) }
    var own by rememberSaveable { mutableStateOf(false) }
    val f = rememberForm("cat") { mapOf("parent" to Catalogue.categoryId(b.wedding.id, "ceremony")) }
    fun id(k: String) = Catalogue.categoryId(b.wedding.id, k)
    Page(
        Scr.S348,
        state = "8/10",
        bottom = { MainButton(t(R.string.continue_to_dietary_preferences), { go(Scr.S349) }) },
    ) {
        block {
            Heading(
                t(R.string.dynamic_expense_categories),
                note = t(R.string.categories_note, b.categories.count { !it.archived }),
            )
        }
        block { ClosedNote() }
        if (all.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.tradition_specific_categories)) }
            block {
                Chips {
                    all.forEach { (n, parent) ->
                        val old = there(n)
                        Chip(
                            n.text(),
                            old != null,
                            {
                                if (old == null)
                                    m.send { w, op ->
                                        m.ledger.saveCategory(
                                            w,
                                            op,
                                            Category(newId(), w, n.en, n.hi, parentId = id(parent)),
                                        )
                                    }
                                else if (b.expenses.none { it.categoryId == old.id })
                                    m.send { w, op -> m.ledger.saveCategory(w, op, old.copy(archived = true)) }
                                else go(Scr.S062, id(parent))
                            },
                        )
                    }
                }
            }
        }
        block {
            Panel {
                Beside(gap = 12.dp, align = Alignment.Top) {
                    Icon(Sym.VerifiedUser, 20.dp, Wl.color.good)
                    Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                        Txt(t(R.string.kept_in_ledgers_of_their_own), Wl.type.title)
                        Txt(t(R.string.kept_apart_ledgers_note), Wl.type.body, Wl.color.soft)
                    }
                }
            }
        }
        block { MainButton(t(R.string.add_custom_category), { own = true }, icon = Sym.Add, kind = Kind.OUTLINE) }
        block { m.Refusal() }
    }
    if (own)
        Sheet(t(R.string.add_custom_category), { own = false }) {
            f.Text("en", t(R.string.name_in_english))
            f.Text("hi", t(R.string.name_in_hindi))
            f.Pick(
                "parent",
                t(R.string.belongs_to_category),
                b.categories.filter { it.parentId == null && !it.archived }.map { Option(it.id, it.label()) },
                none = t(R.string.category_of_its_own),
            )
            f.OtherIssues("name")
            MainButton(
                t(R.string.save),
                {
                    m.send(f, { own = false }) { w, op ->
                        m.ledger.saveCategory(
                            w,
                            op,
                            Category(
                                newId(),
                                w,
                                f["en"].trim().ifBlank { f["hi"].trim() },
                                f["hi"].trim(),
                                parentId = f.or("parent"),
                            ),
                        )
                    }
                },
                icon = Sym.Check,
                kind = Kind.DARK,
                busy = m.busy,
            )
        }
}

internal val FOODS =
    listOf(
        "halal" to R.string.halal,
        "veg" to R.string.vegetarian,
        "nonveg" to R.string.non_vegetarian,
        "jain" to R.string.jain_food,
        "vegan" to R.string.vegan,
        "satvik" to R.string.satvik,
        "noonion" to R.string.no_onion_and_garlic,
        "allergy" to R.string.allergy_specific,
        "children" to R.string.childrens_meals,
    )

/** What the kitchen should offer. It is asked, never concluded from a tradition. */
@Composable
private fun Food() {
    val go = LocalGo.current
    val m = model()
    val p = papers() ?: return Loading(Scr.S349)
    val f = rememberForm("food") { mapOf("on" to p.list(FOOD).joinToString(","), "own" to (p.setting(FOOD_OWN) ?: "")) }
    val on = f["on"].split(',').filter { it.isNotBlank() }
    Page(
        Scr.S349,
        state = "9/10",
        bottom = {
            MainButton(
                t(R.string.review_personalized_plan),
                {
                    m.send(f, { go(Scr.S350) }) { w, op ->
                        m.registry.saveAll(
                            w,
                            op,
                            listOf(Setting(w, FOOD, on.joinToString(",")), Setting(w, FOOD_OWN, f["own"].trim())),
                        )
                    }
                },
                busy = m.busy,
            )
        },
    ) {
        block { Heading(t(R.string.dietary_and_hospitality), note = t(R.string.food_note)) }
        block {
            Chips {
                FOODS.forEach { (k, n) ->
                    val yes = k in on
                    Chip(t(n), yes, { f["on"] = (if (yes) on - k else on + k).joinToString(",") })
                }
            }
        }
        block {
            Panel {
                f.Text(
                    "own",
                    t(R.string.custom_dietary_requirement),
                    hint = t(R.string.diet_hint),
                    lines = 2,
                    last = true,
                )
            }
        }
        block { f.OtherIssues() }
        block {
            Rows(
                {
                    Line(
                        t(R.string.who_eats_what),
                        t(R.string.from_the_guest_list),
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S157) },
                    )
                },
                {
                    Line(
                        t(R.string.counters_),
                        t(R.string.plates_by_ceremony),
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S398) },
                    )
                },
            )
        }
    }
}

@Composable
private fun Ready() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S350)
    val p = papers() ?: return Loading(Scr.S350)
    val food =
        FOODS.filter { it.first in p.list(FOOD) }.map { t(it.second) } +
            listOfNotNull(p.setting(FOOD_OWN)?.ifBlank { null })
    val c = b.ceremonies.count { it.status != CeremonyStatus.CANCELLED }
    Page(Scr.S350, state = "10/10", bottom = { MainButton(t(R.string.launch_wedledger_dashboard), { go.home() }) }) {
        block { Heading(t(R.string.your_wedding_plan_is_ready), note = t(R.string.plan_ready_note)) }
        block {
            Rows(
                {
                    Fact(
                        t(R.string.traditions),
                        b.wedding.chosen
                            .mapNotNull { Traditions.of(it)?.name?.text() }
                            .joinToString(" + ")
                            .ifBlank { t(R.string.none) },
                        mono = false,
                        onClick = { go(Scr.S341) },
                    )
                },
                { Fact(t(R.string.active_ceremonies), t(R.string.ceremonies_n, c), onClick = { go(Scr.S347) }) },
                { Fact(t(R.string.operational_budget), rs(b.budget), onClick = { go(Scr.S061) }) },
                if ("muslim" in b.wedding.chosen)
                    ({
                        Fact(
                            t(R.string.private_mahr_ledger),
                            t(if (p.mahr == null) R.string.not_set_up else R.string.private_),
                            mono = false,
                            onClick = { go(Scr.S357) },
                        )
                    })
                else null,
                {
                    Fact(
                        t(R.string.dietary_profile),
                        food.joinToString(" · ").ifBlank { t(R.string.not_chosen) },
                        mono = false,
                        onClick = { go(Scr.S349) },
                    )
                },
            )
        }
        block {
            Rows(
                *b.wedding.chosen
                    .mapNotNull { k -> home(k)?.let { to -> k to to } }
                    .map { (k, to) ->
                        @Composable {
                            Line(
                                traditionName(k),
                                t(R.string.plan_for_this_tradition),
                                plainSub = true,
                                arrow = true,
                                onClick = { go(to) },
                            )
                        }
                    }
                    .toTypedArray()
            )
        }
    }
}

/** Ready-made sets that can be added with one tap. */
@Composable
private fun Library() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S059)
    val lang = LocalLang.current
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val there = b.ceremonies.filter { it.status != CeremonyStatus.CANCELLED }.map { it.templateKey }.toSet()
    val l = Traditions.COMMUNITIES + Traditions.REGIONS
    val own = m.hub.templates.now()
    Page(Scr.S059, state = null, bottom = { MainButton(t(R.string.open_full_tradition_engine), { go(Scr.S341) }) }) {
        block { Heading(t(R.string.ceremony_templates), t(R.string.universal_library), t(R.string.library_note)) }
        block { ClosedNote() }
        block { m.Refusal() }
        if (own.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.your_own_templates)) }
            rows(own, { "o" + it.id }) { x ->
                val file = remember(x.content) { TemplateFile.of(x.content) }
                val rest =
                    file
                        ?.rites
                        .orEmpty()
                        .filter { r -> there.none { it == r.key } || r.key.startsWith("own-") }
                        .filter { r -> b.ceremonies.none { it.name.equals(r.name.en, true) } }
                val drop =
                    rememberAsk(t(R.string.delete_template), x.name, t(R.string.delete), true) {
                        m.send { _, _ -> m.setup.dropTemplate(x.id) }
                    }
                Line(
                    x.name,
                    file?.rites?.joinToString(", ") { it.name.of(lang) },
                    plainSub = true,
                    tag = if (rest.isEmpty()) t(R.string.all_there) else null,
                    tagTone = Tone.GOOD,
                    trailing = {
                        if (rest.isNotEmpty())
                            RoundButton(
                                Sym.AddCircle,
                                t(R.string.add_this_template),
                                {
                                    val list = rest.map { r ->
                                        Traditions.ceremony(r, b.wedding, Traditions.traditionOf(r.key).orEmpty(), 0)
                                            .let { if (r.key.startsWith("own-")) it.copy(templateKey = "") else it }
                                    }
                                    m.send(onDone = { shell.say(saved) }) { w, op ->
                                        m.registry.addCeremonies(
                                            w,
                                            op,
                                            list,
                                            list.zip(rest).flatMap { (y, r) -> arrange(b, y, r.hints, lang) },
                                        )
                                    }
                                },
                                edge = false,
                            )
                        RoundButton(Sym.Delete, t(R.string.delete), drop, edge = false)
                    },
                )
            }
            block(gap = 8) { SectionTitle(t(R.string.ready_made)) }
        }
        rows(l, { it.key }) { c ->
            val rest = c.rites.filter { it !in there }.mapNotNull(Traditions::rite)
            Line(
                c.name.text(),
                c.rites.mapNotNull { Traditions.rite(it)?.name?.of(lang) }.joinToString(", "),
                plainSub = true,
                tag = if (rest.isEmpty()) t(R.string.all_there) else null,
                tagTone = Tone.GOOD,
                trailing =
                    if (rest.isEmpty()) null
                    else
                        ({
                            RoundButton(
                                Sym.AddCircle,
                                t(R.string.add_this_template),
                                {
                                    val list = rest.map { Traditions.ceremony(it, b.wedding, c.tradition, 0) }
                                    m.send(onDone = { shell.say(saved) }) { w, op ->
                                        m.registry.addCeremonies(
                                            w,
                                            op,
                                            list,
                                            list.zip(rest).flatMap { (x, r) -> arrange(b, x, r.hints, lang) },
                                        )
                                    }
                                },
                                edge = false,
                            )
                        }),
            )
        }
        block { Note(t(R.string.aid_not_ruling), Sym.Info) }
    }
}

/** All ceremonies in one's own order, under one's own names. */
@Composable
private fun Builder() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S397)
    val all = b.ceremonies.sortedBy { it.position }
    val lang = LocalLang.current
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var keep by rememberSaveable { mutableStateOf(false) }
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    fun move(i: Int, by: Int) {
        val ids = all.map { it.id }.toMutableList()
        val to = i + by
        if (to !in ids.indices) return
        ids.add(to, ids.removeAt(i))
        m.send { w, op -> m.registry.orderCeremonies(w, op, ids) }
    }
    val own = b.categories.count { it.key.isBlank() && !it.archived }
    Page(Scr.S397, bottom = { MainButton(t(R.string.add_custom_ceremony), { open = "" }, icon = Sym.Add) }) {
        block {
            Figure(
                t(R.string.dynamic_template_engine),
                t(R.string.ceremonies_n, all.count { it.status != CeremonyStatus.CANCELLED }),
                t(R.string.builder_note),
            )
        }
        block { ClosedNote() }
        block { m.Refusal() }
        if (all.isEmpty())
            block {
                Empty(Sym.Celebration, t(R.string.no_ceremonies_yet), t(R.string.builder_empty), actionIcon = null)
            }
        else
            rows(all.withIndex().toList(), { it.value.id }) { (i, c) ->
                val off = c.status == CeremonyStatus.CANCELLED
                Line(
                    c.label(),
                    listOf(
                            if (lang == Lang.EN) c.nameHi else c.name,
                            if (c.templateKey.isBlank()) t(R.string.your_own) else "",
                            if (off) t(R.string.switched_off) else c.date?.let { dayMonth(it) }.orEmpty(),
                        )
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    plainSub = true,
                    soft = off,
                    onClick = { open = c.id },
                    trailing = {
                        if (i > 0) RoundButton(Sym.ArrowUpward, t(R.string.move_up), { move(i, -1) }, edge = false)
                        RoundButton(
                            if (off) Sym.Visibility else Sym.VisibilityOff,
                            t(if (off) R.string.switch_on else R.string.switch_off),
                            {
                                m.send { w, op ->
                                    m.registry.saveCeremony(
                                        w,
                                        op,
                                        c.copy(status = if (off) CeremonyStatus.PLANNED else CeremonyStatus.CANCELLED),
                                    )
                                }
                            },
                            edge = false,
                        )
                    },
                )
            }
        block {
            Rows(
                {
                    Line(
                        t(R.string.own_expense_categories),
                        value = own.toString(),
                        arrow = true,
                        onClick = { go(Scr.S348) },
                    )
                },
                {
                    Line(
                        t(R.string.whose_side_sees_what),
                        b.wedding.mode.label(),
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S290) },
                    )
                },
                { Line(t(R.string.pass_on_as_template), arrow = true, onClick = { go(Scr.S399) }) },
                {
                    Line(
                        t(R.string.keep_for_other_weddings),
                        t(R.string.keep_for_other_weddings_note),
                        plainSub = true,
                        trailing = { SmallButton(t(R.string.keep_), { keep = true }, enabled = all.isNotEmpty()) },
                    )
                },
            )
        }
    }
    open?.let { CeremonySheet(b, b.ceremony(it), m) { open = null } }
    if (keep) {
        val f = rememberForm("keep") { mapOf("n" to b.wedding.title) }
        Sheet(t(R.string.keep_for_other_weddings), { keep = false }) {
            f.Text("n", t(R.string.name_of_the_template), last = true)
            f.OtherIssues("n")
            MainButton(
                t(R.string.save),
                {
                    m.send(
                        f,
                        {
                            keep = false
                            shell.say(saved)
                        },
                    ) { _, _ ->
                        m.setup.keepTemplate(TemplateFile.from(b, f["n"].trim()))
                    }
                },
                icon = Sym.Check,
                kind = Kind.DARK,
                busy = m.busy,
            )
        }
    }
}

/**
 * Templates as files: to pass on what worked, or to take over somebody else's list. Dates, money and people stay here.
 */
@Composable
private fun Exchange() {
    val go = LocalGo.current
    val m = model()
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S399)
    val c = androidx.compose.ui.platform.LocalContext.current
    val lang = LocalLang.current
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val failed = t(R.string.file_failed)
    var text by rememberSaveable { mutableStateOf<String?>(null) }
    var bad by rememberSaveable { mutableStateOf(false) }
    val file = remember(text) { text?.let(TemplateFile::of) }
    val there = b.ceremonies.filter { it.status != CeremonyStatus.CANCELLED }
    val f = rememberForm("tpl${file?.sha256}") { emptyMap() }
    val out =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u ->
            if (u != null)
                m.run {
                    val ok =
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            runCatching {
                                    c.contentResolver.openOutputStream(u, "wt")!!.use {
                                        it.write(TemplateFile.from(b, b.wedding.title).text().toByteArray())
                                    }
                                }
                                .isSuccess
                        }
                    shell.say(if (ok) saved else failed)
                }
        }
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
            if (u != null)
                m.run {
                    val s =
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            runCatching {
                                    c.contentResolver.openInputStream(u)!!.use { i ->
                                        val x = ByteArray(TemplateFile.MOST + 1)
                                        var n = 0
                                        while (n < x.size) {
                                            val r = i.read(x, n, x.size - n)
                                            if (r < 0) break
                                            n += r
                                        }
                                        x.decodeToString(0, n)
                                    }
                                }
                                .getOrNull()
                        }
                    bad = s == null || TemplateFile.of(s) == null
                    text = if (bad) null else s
                }
        }
    fun double(r: Rite) = there.any {
        it.templateKey == r.key && !r.key.startsWith("own-") || it.name.equals(r.name.en, true)
    }
    val take = file?.rites.orEmpty().filter { r -> f[r.key + r.name.en].ifBlank { if (double(r)) "0" else "1" } == "1" }
    fun add() {
        val list = take.map { r ->
            Traditions.ceremony(r, b.wedding, Traditions.traditionOf(r.key).orEmpty(), 0)
                .copy(templateKey = if (r.key.startsWith("own-") || double(r)) "" else r.key)
        }
        m.send(
            f,
            {
                shell.say(saved)
                text = null
                go(Scr.S397)
            },
        ) { w, op ->
            m.registry.addCeremonies(w, op, list, list.zip(take).flatMap { (x, r) -> arrange(b, x, r.hints, lang) })
        }
    }
    Page(
        Scr.S399,
        bottom = {
            if (file != null)
                ButtonPair(
                    { MainButton(t(R.string.cancel), { text = null }, it, kind = Kind.OUTLINE) },
                    {
                        MainButton(
                            t(R.string.add_n_ceremonies, take.size),
                            ::add,
                            it,
                            Sym.Check,
                            busy = m.busy,
                            enabled = take.isNotEmpty(),
                        )
                    },
                )
            else
                ButtonPair(
                    {
                        MainButton(
                            t(R.string.import_),
                            {
                                a.leavingForPicker()
                                pick.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                            },
                            it,
                            Sym.Download,
                            Kind.OUTLINE,
                        )
                    },
                    {
                        MainButton(
                            t(R.string.export_),
                            {
                                a.leavingForPicker()
                                out.launch(
                                    b.wedding.title
                                        .map { if (it.isLetterOrDigit()) it else '-' }
                                        .joinToString("")
                                        .take(40) + "-template.json"
                                )
                            },
                            it,
                            Sym.UploadFile,
                            enabled = there.isNotEmpty(),
                        )
                    },
                )
        },
    ) {
        block {
            Figure(
                t(R.string.portable_json_templates),
                if (file == null) t(R.string.ceremonies_n, there.size) else file.name,
                t(if (file == null) R.string.exchange_note else R.string.conflict_note),
            )
        }
        if (bad) block { Note(t(R.string.bad_template), Sym.Error, Tone.BAD) }
        if (file != null)
            rows(file.rites, { it.key + it.name.en }) { r ->
                val k = r.key + r.name.en
                CheckLine(
                    r.name.text(),
                    f[k].ifBlank { if (double(r)) "0" else "1" } == "1",
                    { x -> f[k] = if (x) "1" else "0" },
                    (if (r.days == 0) t(R.string.on_the_main_day)
                    else
                        t(
                            if (r.days < 0) R.string.days_before_main else R.string.days_after_main,
                            kotlin.math.abs(r.days),
                        )) + if (r.hints.isNotEmpty()) " · " + t(R.string.items_n, r.hints.size) else "",
                    tag = if (double(r)) t(R.string.there_already) else null,
                    tagTone = Tone.WARN,
                    strike = false,
                    choice = true,
                )
            }
        else
            block {
                Rows(
                    { Line(t(R.string.what_is_in_the_file), t(R.string.what_is_in_the_file_note), plainSub = true) },
                    {
                        Line(
                            t(R.string.never_in_the_file),
                            t(R.string.never_in_the_file_note),
                            plainSub = true,
                            tag = t(R.string.private_),
                            tagTone = Tone.GOOD,
                        )
                    },
                    {
                        Line(
                            t(R.string.checked_by_its_sum),
                            t(R.string.checked_by_its_sum_note),
                            plainSub = true,
                            tag = "SHA-256",
                        )
                    },
                )
            }
        block { f.OtherIssues() }
    }
}
