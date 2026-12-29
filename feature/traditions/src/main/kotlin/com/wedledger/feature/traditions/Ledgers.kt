package com.wedledger.feature.traditions

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.*
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*

private fun Books.ceremoniesOf(tradition: String) =
    ceremonies
        .filter {
            it.status != CeremonyStatus.CANCELLED &&
                (it.tradition.ifBlank { Traditions.traditionOf(it.templateKey).orEmpty() }) == tradition
        }
        .sortedWith(compareBy({ it.date }, { it.startTime }))

private fun Books.spentOn(l: List<Ceremony>) = l.sumMoney { ceremonyLine(it.id)?.sum?.actual ?: Money.ZERO }

/** The start page of one tradition. */
@Composable
private fun Dashboard(
    scr: Scr,
    tradition: String,
    caps: Int,
    note: Int,
    tools: List<Triple<Scr, Int, String>>,
    gifts: Scr,
    end: Scr,
    cost: Boolean = false,
    extra: PageScope.(Books, Papers, List<Ceremony>) -> Unit = { _, _, _ -> },
) {
    val go = LocalGo.current
    val b = books() ?: return Loading(scr)
    val p = papers() ?: return Loading(scr)
    val g = guests()
    val l = b.ceremoniesOf(tradition)
    val budget = l.mapNotNull { it.budget }.sumMoney { it }
    val spent = b.spentOn(l)
    val next = l.firstOrNull { it.date != null && it.date!! >= b.today }
    Page(
        scr,
        bottom = {
            if (l.isEmpty()) MainButton(t(R.string.choose_ceremonies), { go(Scr.S347) }, icon = Sym.Add)
            else MainButton(t(R.string.settlement), { go(end) }, icon = Sym.Balance, kind = Kind.OUTLINE)
        },
    ) {
        block {
            Figure(t(caps), if (cost && spent.isPositive) rs(spent) else t(R.string.ceremonies_n, l.size), t(note))
        }
        if (l.isEmpty())
            block { Empty(Sym.Celebration, t(R.string.not_planned), t(R.string.dashboard_empty), actionIcon = null) }
        else {
            block {
                Rows(
                    {
                        Line(
                            t(R.string.budget_of_its_ceremonies),
                            value = if (budget.isZero) "—" else rs(budget),
                            onClick = { go(Scr.S065) },
                        )
                    },
                    {
                        Line(
                            t(R.string.spent),
                            value = rs(spent),
                            valueTone = if (budget.isPositive && spent > budget) Tone.BAD else Tone.PLAIN,
                        )
                    },
                    next?.let { c ->
                        {
                            Line(
                                t(R.string.next_),
                                c.label(),
                                plainSub = true,
                                value =
                                    listOfNotNull(c.date?.let { dayMonth(it) }, c.startTime?.let { clock(it) })
                                        .joinToString(", "),
                                onClick = { go(Scr.S044, c.id) },
                            )
                        }
                    },
                    {
                        Line(
                            t(R.string.gifts_apart),
                            value = rs(b.giftMoney),
                            valueTone = Tone.GOOD,
                            onClick = { go(gifts) },
                        )
                    },
                )
            }
            extra(b, p, l)
            block(gap = 8) { SectionTitle(t(R.string.ceremonies)) }
            rows(l, { it.id }) { c ->
                val n = g?.byCeremony?.find { it.ceremony.id == c.id }?.attending ?: 0
                val s = Traditions.rite(c.templateKey)?.sort
                Line(
                    c.label(),
                    listOf(
                            c.date?.let { dayMonth(it) } ?: t(R.string.date_open),
                            c.startTime?.let { clock(it) }.orEmpty(),
                            if (n > 0) t(R.string.guests_n, n) else "",
                        )
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    plainSub = true,
                    value = b.ceremonyLine(c.id)?.sum?.actual?.takeIf { it.isPositive }?.let { rs(it) },
                    tag = s?.label(),
                    tagTone = s?.tone ?: Tone.SOFT,
                    onClick = { go(Scr.S044, c.id) },
                )
            }
        }
        block(gap = 8) { SectionTitle(t(R.string.plan_)) }
        block {
            Rows(
                *tools
                    .map { (to, n, i) ->
                        @Composable { Line(t(n), icon = i, iconTone = Tone.SOFT, arrow = true, onClick = { go(to) }) }
                    }
                    .toTypedArray()
            )
        }
        block { Note(t(R.string.aid_not_ruling), Sym.Info) }
    }
}

/**
 * Gifts as this tradition calls them. The register behind it is the same for the whole wedding, so nothing is counted
 * twice.
 */
@Composable
private fun Blessings(scr: Scr, caps: Int, note: Int, word: Int, extra: PageScope.(Books) -> Unit = {}) {
    val go = LocalGo.current
    val b = books() ?: return Loading(scr)
    val g = guests()
    val l = b.gifts.filter { it.direction == Direction.RECEIVED }
    val cash = l.filter { it.kind == GiftKind.CASH }
    val bank = l.filter { it.kind.isMoney && it.kind != GiftKind.CASH }
    val things = l.filter { !it.kind.isMoney }
    val open = l.count { it.thankedOn == null }
    fun sum(x: List<Gift>) = x.sumMoney { it.value ?: Money.ZERO }
    val back =
        g?.households.orEmpty().count { h ->
            l.any { it.householdId == h.id } &&
                b.gifts.any { it.direction == Direction.GIVEN && it.householdId == h.id }
        }
    Page(
        scr,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.count_envelopes), { go(Scr.S226) }, it, Sym.Mail, Kind.OUTLINE) },
                { MainButton(t(word), { go(Scr.S224) }, it, Sym.Add) },
            )
        },
    ) {
        block { Figure(t(caps), rs(sum(cash) + sum(bank)), t(note)) }
        block {
            Rows(
                {
                    Line(
                        t(R.string.envelopes_n, cash.size),
                        value = rs(sum(cash)),
                        valueTone = Tone.GOOD,
                        onClick = { go(Scr.S222) },
                    )
                },
                {
                    Line(
                        t(R.string.by_upi_or_bank_n, bank.size),
                        value = rs(sum(bank)),
                        valueTone = Tone.GOOD,
                        onClick = { go(Scr.S222) },
                    )
                },
                { Line(t(R.string.things_and_jewellery), value = things.size.toString(), onClick = { go(Scr.S228) }) },
                {
                    Line(
                        t(R.string.thanks_still_to_say),
                        value = open.toString(),
                        valueTone = if (open > 0) Tone.WARN else Tone.GOOD,
                        onClick = { go(Scr.S222, "thanks") },
                    )
                },
            )
        }
        extra(b)
        if (l.isEmpty()) block { Empty(Sym.Redeem, t(R.string.no_gifts), t(R.string.no_gifts_note), actionIcon = null) }
        else {
            block(gap = 8) { SectionTitle(t(R.string.latest)) }
            rows(l.sortedByDescending { it.date }.take(6), { it.id }) { x ->
                Line(
                    x.person,
                    listOf(dayMonth(x.date), x.envelopeNo).filter { it.isNotBlank() }.joinToString(" · "),
                    value = x.value?.let { rs(it) } ?: x.item.ifBlank { "—" },
                    onClick = { go(Scr.S225, x.id) },
                )
            }
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.given_in_return),
                        t(R.string.given_in_return_note),
                        plainSub = true,
                        value = back.toString(),
                        onClick = { go(Scr.S223) },
                    )
                },
                { Line(t(R.string.never_an_expense), tag = t(R.string.always), tagTone = Tone.GOOD) },
            )
        }
    }
}

/** What one tradition's ceremonies came to, with everything that isn't an expense beside it and not in it. */
@Composable
private fun Settled(scr: Scr, traditions: List<String>, caps: Int, note: Int, gift: Int) {
    val go = LocalGo.current
    val b = books() ?: return Loading(scr)
    val p = papers()
    val parts = traditions.map { it to b.ceremoniesOf(it) }
    val all = parts.flatMap { it.second }
    val sum = b.spentOn(all)
    val budget = all.mapNotNull { it.budget }.sumMoney { it }
    val due = all.sumMoney { c -> b.ceremonyLine(c.id)?.sum?.due ?: Money.ZERO }
    val ids = all.map { it.id }.toSet()
    val by =
        b.expenses
            .filter { it.ceremonyId in ids && it.nature == Nature.OPERATIONAL }
            .groupBy { b.rootOf(it.categoryId) }
            .mapValues { (_, l) -> l.sumMoney(b::net) }
            .toList()
            .sortedByDescending { it.second.paise }
    Page(scr, bottom = { MainButton(t(R.string.settlement_of_all), { go(Scr.S400) }, icon = Sym.Balance) }) {
        block {
            Figure(
                t(caps),
                rs(sum),
                t(note),
                tag = if (budget.isPositive) rs(sum - budget, true) else null,
                tagTone = if (sum > budget) Tone.BAD else Tone.GOOD,
            )
        }
        if (all.isEmpty())
            block {
                Empty(
                    Sym.Celebration,
                    t(R.string.not_planned),
                    t(R.string.dashboard_empty),
                    t(R.string.choose_ceremonies),
                    null,
                ) {
                    go(Scr.S341)
                }
            }
        else {
            for ((k, l) in parts) if (l.isNotEmpty()) {
                if (parts.size > 1)
                    block(gap = 8, key = "h$k") { SectionTitle(traditionName(k) + " · " + rs(b.spentOn(l))) }
                rows(l, { it.id }) { c ->
                    val x = b.ceremonyLine(c.id)
                    Line(
                        c.label(),
                        c.budget?.let { t(R.string.budget_of, rs(it)) },
                        plainSub = true,
                        value = rs(x?.sum?.actual ?: Money.ZERO),
                        valueTone = if (x?.left?.isNegative == true) Tone.BAD else Tone.PLAIN,
                        onClick = { go(Scr.S047, c.id) },
                    )
                }
            }
            if (by.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.by_category_)) }
                block {
                    Rows(*by.take(8).map { (c, v) -> @Composable { Line(c.label(), value = rs(v)) } }.toTypedArray())
                }
            }
            block {
                Rows({
                    Line(
                        t(R.string.still_to_pay),
                        value = rs(due),
                        valueTone = if (due.isPositive) Tone.WARN else Tone.GOOD,
                        onClick = { go(Scr.S098) },
                    )
                })
            }
        }
        block(gap = 8) { SectionTitle(t(R.string.apart_from_it)) }
        block {
            Rows(
                { Line(t(gift), value = rs(b.giftMoney), valueTone = Tone.GOOD, onClick = { go(Scr.S222) }) },
                { Line(t(R.string.donations), value = rs(b.donations.actual), onClick = { go(Scr.S360) }) },
                if ("muslim" in traditions)
                    ({
                        Line(
                            t(R.string.mahr_register_separate),
                            tag = t(if (p?.mahr == null) R.string.not_set_up else R.string.private_),
                            tagTone = if (p?.mahr == null) Tone.SOFT else Tone.GOOD,
                            onClick = { go(Scr.S357) },
                        )
                    })
                else null,
                { Line(t(R.string.deposits_to_come_back), value = rs(b.depositsHeld), onClick = { go(Scr.S101) }) },
            )
        }
    }
}

/**
 * The overview of a Muslim wedding. Mahr has its own place on it, but its amount only shows after the private page was
 * opened.
 */
@Composable
private fun Muslim() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S351)
    val p = papers() ?: return Loading(Scr.S351)
    val pl = plans()
    val g = guests()
    val lang = LocalLang.current
    val l = b.ceremoniesOf("muslim")
    val main = l.find { it.templateKey == "nikah" }?.date ?: b.wedding.endDate ?: b.wedding.startDate
    val x = p.mahr
    val seen = MahrOpen.value != 0L && android.os.SystemClock.elapsedRealtime() - MahrOpen.value < 300_000
    val open = x != null && MahrPart.entries.any { x.open(it).isPositive || x.openGold(it) > 0 }
    val customs =
        Traditions.REGIONS.filter { it.tradition == "muslim" && it.key in p.list(REGION) }.map { it.name.text() }
    val food = FOODS.filter { it.first in p.list(FOOD) }.map { t(it.second) }
    val coming =
        l.maxOfOrNull { c ->
            g?.byCeremony?.find { it.ceremony.id == c.id }?.attending?.takeIf { it > 0 } ?: c.guestsExpected ?: 0
        } ?: 0
    Page(
        Scr.S351,
        brand = true,
        back = null,
        bottom = {
            if (l.isEmpty()) MainButton(t(R.string.choose_ceremonies), { go(Scr.S347) }, icon = Sym.Add)
            else
                ButtonPair(
                    { MainButton(t(R.string.settlement), { go(Scr.S362) }, it, Sym.Balance, Kind.OUTLINE) },
                    { MainButton(t(R.string.expense), { go(Scr.S081) }, it, Sym.Add) },
                )
        },
    ) {
        block {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Beside {
                    Txt(t(R.string.muslim_wedding), Wl.type.headlineL, modifier = Modifier.weight(1f))
                    main?.let { Tag(day(it), Tone.SOFT) }
                }
                Chips {
                    SmallButton(
                        customs.joinToString(" · ").ifBlank { t(R.string.regional_customs_optional) },
                        { go(Scr.S343) },
                        compact = true,
                    )
                    SmallButton(
                        food.joinToString(" · ").ifBlank { t(R.string.choose_food) },
                        { go(Scr.S349) },
                        compact = true,
                    )
                }
            }
        }
        block {
            Panel(gap = 12.dp, onClick = { go(Scr.S091) }) {
                Beside(align = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Txt(t(R.string.operational_wedding_budget), Wl.type.title)
                        Txt(t(R.string.excludes_mahr_and_voluntary_gifts), Wl.type.label, Wl.color.soft)
                    }
                    Txt(rs(b.total.actual), Wl.type.mono)
                }
                Stats(
                    Triple(t(R.string.paid), rs(b.total.paid), Tone.GOOD),
                    Triple(t(R.string.due_), rs(b.total.due), if (b.total.due.isPositive) Tone.WARN else Tone.PLAIN),
                    Triple(t(R.string.guests), if (coming > 0) coming.toString() else "—", Tone.PLAIN),
                )
            }
        }
        block {
            Panel(gap = 12.dp) {
                Beside(align = Alignment.Top) {
                    Icon(Sym.Lock, 18.dp, Wl.color.primary, true)
                    Column(Modifier.weight(1f)) {
                        Txt(t(R.string.mahr_obligation_ledger), Wl.type.title)
                        Txt(t(R.string.independent_obligation_private_by_default), Wl.type.label, Wl.color.soft)
                    }
                    Tag(
                        t(
                            if (x == null) R.string.not_set_up
                            else if (!seen) R.string.private_ else if (open) R.string.open_ else R.string.fulfilled
                        ),
                        if (x == null) Tone.SOFT else if (seen && open) Tone.WARN else Tone.GOOD,
                    )
                }
                if (x != null)
                    Pair2(
                        t(R.string.agreed_prompt_and_deferred),
                        if (seen) x.agreed.andGold(x.agreedGoldMg, lang) else "••••••",
                    )
                Rule()
                SmallButton(t(R.string.open_mahr_ledger), { go(Scr.S357) }, Modifier.align(Alignment.End), Kind.PRIMARY)
            }
        }
        if (l.isEmpty())
            block { Empty(Sym.Celebration, t(R.string.not_planned), t(R.string.dashboard_empty), actionIcon = null) }
        else {
            block(gap = 8) { SectionTitle(t(R.string.ceremonies_and_arrangements)) }
            rows(l, { it.id }) { c ->
                val rite = Traditions.rite(c.templateKey)
                val lines = pl?.list(ARRANGE.name).orEmpty().filter { it.ceremonyId == c.id }
                val ready = lines.isNotEmpty() && lines.all { ARRANGE.isDone(it) }
                Line(
                    c.label(),
                    listOf(
                            rite?.sort?.label().orEmpty(),
                            c.date?.let { dayMonth(it) } ?: t(R.string.date_open),
                            if (lines.isEmpty()) ""
                            else t(R.string.ready_of, lines.count { ARRANGE.isDone(it) }, lines.size),
                        )
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    plainSub = true,
                    value = b.ceremonyLine(c.id)?.sum?.actual?.takeIf { it.isPositive }?.let { rs(it) },
                    tag = if (ready) t(R.string.ready) else if (rite?.optional == true) t(R.string.optional) else null,
                    tagTone = if (ready) Tone.GOOD else Tone.SOFT,
                    onClick = {
                        go(
                            when (c.templateKey) {
                                "nikah" -> Scr.S352
                                "walima" -> Scr.S353
                                "manjha",
                                "mayun",
                                "sanchaq" -> Scr.S354
                                else -> Scr.S044
                            },
                            if (c.templateKey in setOf("nikah", "walima", "manjha", "mayun", "sanchaq")) null else c.id,
                        )
                    },
                )
            }
        }
        block(gap = 8) { SectionTitle(t(R.string.plan_)) }
        block {
            Rows(
                *listOf(
                        Triple(Scr.S355, R.string.nikahnama_papers, Sym.Badge),
                        Triple(Scr.S356, R.string.qazi_and_witnesses, Sym.Groups),
                        Triple(Scr.S354, R.string.mehendi_and_mayun, Sym.LocalFlorist),
                        Triple(Scr.S360, R.string.sadaqah_and_charity, Sym.VolunteerActivism),
                        Triple(Scr.S361, R.string.salami_and_gifts, Sym.Redeem),
                    )
                    .map { (to, n, i) ->
                        @Composable { Line(t(n), icon = i, iconTone = Tone.SOFT, arrow = true, onClick = { go(to) }) }
                    }
                    .toTypedArray()
            )
        }
        block { Note(t(R.string.aid_not_ruling), Sym.Info) }
    }
}

internal fun Screens.dashboards() {
    screen(Scr.S351) { Muslim() }
    screen(Scr.S363) {
        Dashboard(
            Scr.S363,
            "hindu",
            R.string.vivah_tradition_overview,
            R.string.hindu_dash_note,
            listOf(
                Triple(Scr.S364, R.string.haldi_and_sangeet, Sym.MusicNote),
                Triple(Scr.S365, R.string.baraat_and_jaimala, Sym.DirectionsCar),
                Triple(Scr.S366, R.string.mandap_and_havan, Sym.LocalFireDepartment),
                Triple(Scr.S367, R.string.pandit_and_times, Sym.Schedule),
                Triple(Scr.S369, R.string.registration_papers, Sym.Badge),
            ),
            Scr.S368,
            Scr.S370,
        )
    }
    screen(Scr.S371) {
        Dashboard(
            Scr.S371,
            "buddhist",
            R.string.buddhist_wedding_overview,
            R.string.buddhist_dash_note,
            listOf(
                Triple(Scr.S372, R.string.vihara_and_monks, Sym.Celebration),
                Triple(Scr.S373, R.string.vandana_and_panchsheel, Sym.Checklist),
                Triple(Scr.S374, R.string.dana_, Sym.VolunteerActivism),
                Triple(Scr.S375, R.string.community_meal_, Sym.Restaurant),
                Triple(Scr.S377, R.string.registration_papers, Sym.Badge),
            ),
            Scr.S376,
            Scr.S378,
        )
    }
    screen(Scr.S379) {
        Dashboard(
            Scr.S379,
            "christian",
            R.string.christian_wedding_overview,
            R.string.christian_dash_note,
            listOf(
                Triple(Scr.S380, R.string.church_and_priest, Sym.Celebration),
                Triple(Scr.S381, R.string.banns_and_certificates, Sym.Badge),
                Triple(Scr.S382, R.string.roce_, Sym.LocalFlorist),
                Triple(Scr.S383, R.string.hymns_and_readings, Sym.MusicNote),
                Triple(Scr.S384, R.string.reception_toast_and_cake, Sym.Cake),
            ),
            Scr.S385,
            Scr.S386,
        )
    }
    screen(Scr.S387) {
        Dashboard(
            Scr.S387,
            "sikh",
            R.string.sikh_overview,
            R.string.sikh_dash_note,
            listOf(
                Triple(Scr.S388, R.string.gurdwara_langar_, Sym.Restaurant),
                Triple(Scr.S389, R.string.milni_and_chooda, Sym.Groups),
                Triple(Scr.S367, R.string.granthi_and_ragi, Sym.Schedule),
                Triple(Scr.S280, R.string.registration_papers, Sym.Badge),
            ),
            Scr.S221,
            Scr.S392,
            cost = true,
        )
    }
    screen(Scr.S393) {
        Dashboard(
            Scr.S393,
            "civil",
            R.string.civil_and_court_marriage,
            R.string.civil_dash_note,
            listOf(
                Triple(Scr.S394, R.string.notice_and_waiting, Sym.Schedule),
                Triple(Scr.S280, R.string.registration_papers, Sym.Badge),
            ),
            Scr.S221,
            Scr.S400,
            cost = true,
        ) { b, _, l ->
            block { Witnesses(b, l.find { it.templateKey == "civil" }) }
        }
    }
    screen(Scr.S361) {
        Blessings(Scr.S361, R.string.salami_envelopes_and_gifts, R.string.salami_note, R.string.enter_salami)
    }
    screen(Scr.S368) {
        Blessings(Scr.S368, R.string.blessings_and_vyavhar, R.string.shagun_note, R.string.enter_shagun)
    }
    screen(Scr.S376) {
        Blessings(Scr.S376, R.string.blessings_and_gifts, R.string.buddhist_gifts_note, R.string.add_gift)
    }
    screen(Scr.S385) {
        Blessings(Scr.S385, R.string.gifts_and_envelopes, R.string.christian_gifts_note, R.string.add_gift) { _ ->
            block {
                val go = LocalGo.current
                Rows({ Line(t(R.string.favours_for_guests), arrow = true, onClick = { go(Scr.S229) }) })
            }
        }
    }
}

internal fun Screens.settlements() {
    screen(Scr.S362) {
        Settled(
            Scr.S362,
            listOf("muslim"),
            R.string.compartmentalized_totals,
            R.string.muslim_settle_note,
            R.string.salami_and_gifts,
        )
    }
    screen(Scr.S370) {
        Settled(
            Scr.S370,
            listOf("hindu"),
            R.string.vivah_final_ledger,
            R.string.hindu_settle_note,
            R.string.shagun_received,
        )
    }
    screen(Scr.S378) {
        Settled(
            Scr.S378,
            listOf("buddhist"),
            R.string.buddhist_final_ledger,
            R.string.buddhist_settle_note,
            R.string.gifts_received,
        )
    }
    screen(Scr.S386) {
        Settled(
            Scr.S386,
            listOf("christian"),
            R.string.christian_wedding_settlement,
            R.string.christian_settle_note,
            R.string.gifts_received,
        )
    }
    screen(Scr.S392) {
        Settled(
            Scr.S392,
            listOf("sikh", "jain", "parsi"),
            R.string.tradition_scoped_settlement,
            R.string.three_settle_note,
            R.string.gifts_received,
        )
    }
    screen(Scr.S398) { Matrix() }
    screen(Scr.S400) { Universal() }
}

/** Three witnesses have to sign before the Marriage Officer. */
@Composable
private fun Witnesses(b: Books, c: Ceremony?) {
    val m = model()
    val pl = plans() ?: return
    val word = t(R.string.witness_)
    val l =
        pl.list(PEOPLE.name).filter {
            if (c == null || it.ceremonyId == null) it.extra.startsWith(word) else it.ceremonyId == c.id
        }
    val ok = l.count { it.state == "ok" }
    val edit = rememberRegister(PEOPLE, m) { it.copy(extra = word, ceremonyId = c?.id, state = "asked") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(t(R.string.three_witnesses) + " · $ok / 3", t(R.string.add_), edit::add)
        if (l.isEmpty()) Txt(t(R.string.witnesses_empty), Wl.type.body, Wl.color.soft)
        else
            Rows(
                *l.map { r ->
                        @Composable {
                            val s = PEOPLE.state(r)!!
                            Line(r.title, r.phone, tag = t(s.label), tagTone = s.tone, onClick = { edit.open(r) })
                        }
                    }
                    .toTypedArray()
            )
    }
}

/**
 * Who eats what at which ceremony, and which counter feeds them. Nobody's food is guessed: those who weren't asked are
 * counted as not asked.
 */
@Composable
private fun Matrix() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S398)
    val g = guests() ?: return Loading(Scr.S398)
    val pl = plans() ?: return Loading(Scr.S398)
    var on by rememberSaveable { mutableStateOf<String?>(null) }
    val live = g.byCeremony.filter { it.attending > 0 && it.ceremony.status != CeremonyStatus.CANCELLED }
    val now = live.find { it.ceremony.id == on } ?: live.maxByOrNull { it.attending }
    val edit = rememberRegister(ZONES, m) { it.copy(ceremonyId = now?.ceremony?.id) }
    val counters = pl.list(ZONES.name).filter { it.ceremonyId == null || it.ceremonyId == now?.ceremony?.id }
    val diets =
        remember(g, now?.ceremony?.id) {
            val out = LinkedHashMap<Diet?, Int>()
            if (now != null)
                for (h in g.households) {
                    val i = g.invites(h).find { it.ceremonyId == now.ceremony.id && it.rsvp == Rsvp.YES } ?: continue
                    var left = i.attending ?: i.seats
                    for (p in g.people(h)) {
                        if (left == 0) break
                        out.merge(p.diet, 1, Int::plus)
                        left--
                    }
                    if (left > 0) out.merge(null, left, Int::plus)
                }
            out.toList()
                .sortedWith(
                    compareByDescending<kotlin.Pair<Diet?, Int>> { it.second }.thenBy { it.first?.ordinal ?: 99 }
                )
        }
    val plates = counters.sumOf { it.count ?: 0 }
    val need = now?.attending ?: 0
    Page(Scr.S398, bottom = { MainButton(t(R.string.counter_or_kitchen), edit::add, icon = Sym.Add) }) {
        block {
            Figure(
                t(R.string.kitchens_and_plate_counts),
                if (need > 0) need.toString() else "—",
                now?.ceremony.label(),
                unit = t(R.string.plates),
            )
        }
        if (live.size > 1)
            block { Chips { live.forEach { c -> Chip(c.ceremony.label(), c == now, { on = c.ceremony.id }) } } }
        if (need == 0)
            block {
                Empty(Sym.Group, t(R.string.nobody_said_yes), t(R.string.matrix_empty), t(R.string.guests), null) {
                    go(Scr.S149)
                }
            }
        else
            block {
                Rows(
                    *diets
                        .map { (d, n) ->
                            @Composable {
                                Line(
                                    t(
                                        when (d) {
                                            Diet.VEG -> R.string.vegetarian
                                            Diet.NON_VEG -> R.string.non_vegetarian
                                            Diet.HALAL -> R.string.halal
                                            Diet.JAIN -> R.string.jain_food
                                            Diet.VEGAN -> R.string.vegan
                                            Diet.EGG -> R.string.with_egg
                                            Diet.OTHER -> R.string.other
                                            null -> R.string.not_asked_yet
                                        }
                                    ),
                                    value = n.toString(),
                                    valueTone = if (d == null) Tone.WARN else Tone.PLAIN,
                                    onClick = if (d == null) ({ go(Scr.S157) }) else null,
                                )
                            }
                        }
                        .toTypedArray()
                )
            }
        block(gap = 8) { SectionTitle(t(R.string.counters_)) }
        if (counters.isEmpty()) block { Txt(t(R.string.kitchens_empty), Wl.type.body, Wl.color.soft) }
        else
            rows(counters, { it.id }) { x ->
                val s = ZONES.state(x)!!
                Line(
                    x.title,
                    ZONES.about(x, setOf(Field.What.COUNT, Field.What.CEREMONY)),
                    value = x.count?.toString() ?: "—",
                    tag = t(s.label),
                    tagTone = s.tone,
                    onClick = { edit.open(x) },
                )
            }
        if (counters.isNotEmpty() && need > 0)
            block {
                Note(
                    if (plates >= need) t(R.string.enough_plates, plates)
                    else t(R.string.plates_missing, need - plates),
                    if (plates >= need) Sym.CheckCircle else Sym.Warning,
                    if (plates >= need) Tone.GOOD else Tone.WARN,
                )
            }
        block { m.Refusal() }
        block { Note(t(R.string.food_never_guessed), Sym.Info) }
    }
}

/** The whole wedding on one page: expenses, and beside them everything that must not be mixed with them. */
@Composable
private fun Universal() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S400)
    val p = papers() ?: return Loading(Scr.S400)
    val double =
        b.findings.count {
            it is com.wedledger.core.finance.Finding.SameInvoice ||
                it is com.wedledger.core.finance.Finding.LooksDouble ||
                it is com.wedledger.core.finance.Finding.SameReference
        }
    val fine = b.isSound && double == 0
    val c = b.closing
    Page(
        Scr.S400,
        brand = true,
        back = null,
        bottom = {
            MainButton(t(R.string.generate_privacy_safe_summary), { go(Scr.S284, "k:SUMMARY") }, icon = Sym.ShieldLock)
        },
    ) {
        block { Heading(t(R.string.universal_settlement), note = t(R.string.settlement_note)) }
        block {
            Panel(tone = if (fine) Tone.GOOD else Tone.WARN, onClick = { go(if (double > 0) Scr.S329 else Scr.S099) }) {
                Beside {
                    Icon(
                        if (fine) Sym.CheckCircle else Sym.Warning,
                        20.dp,
                        if (fine) Wl.color.onGoodBox else Wl.color.onWarnBox,
                    )
                    Txt(
                        if (!b.isSound) t(R.string.books_dont_add_up)
                        else if (double > 0) t(R.string.possible_doubles, double) else t(R.string.no_doubles_adds_up),
                        Wl.type.labelL,
                        if (fine) Wl.color.onGoodBox else Wl.color.onWarnBox,
                        Modifier.weight(1f),
                    )
                }
            }
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.operational_expenses),
                        t(R.string.operational_note),
                        plainSub = true,
                        value = rs(b.total.actual),
                        icon = Sym.ReceiptLong,
                        iconTone = Tone.SOFT,
                        onClick = { go(Scr.S091) },
                    )
                },
                {
                    Line(
                        t(R.string.of_it_still_to_pay),
                        value = rs(b.total.due),
                        valueTone = if (b.total.due.isPositive) Tone.WARN else Tone.GOOD,
                        onClick = { go(Scr.S098) },
                    )
                },
                {
                    Line(
                        t(R.string.refundable_deposits),
                        t(R.string.deposits_note),
                        plainSub = true,
                        value = rs(b.depositsHeld),
                        valueTone = Tone.INFO,
                        icon = Sym.Savings,
                        iconTone = Tone.SOFT,
                        onClick = { go(Scr.S101) },
                    )
                },
                {
                    Line(
                        t(R.string.religious_donations),
                        t(R.string.donations_note),
                        plainSub = true,
                        value = rs(b.donations.actual),
                        icon = Sym.VolunteerActivism,
                        iconTone = Tone.SOFT,
                        onClick = { go(Scr.S360) },
                    )
                },
                {
                    Line(
                        t(R.string.voluntary_gifts_and_family),
                        t(R.string.gifts_note_),
                        plainSub = true,
                        value = rs(b.giftMoney),
                        valueTone = Tone.GOOD,
                        icon = Sym.Redeem,
                        iconTone = Tone.SOFT,
                        onClick = { go(Scr.S221) },
                    )
                },
                {
                    Line(
                        t(R.string.family_contributions),
                        value = rs(b.contributed),
                        valueTone = Tone.GOOD,
                        icon = Sym.Groups,
                        iconTone = Tone.SOFT,
                        onClick = { go(Scr.S230) },
                    )
                },
                if (p.mahr != null)
                    ({
                        Line(
                            t(R.string.private_obligations_mahr),
                            t(R.string.never_in_shared),
                            plainSub = true,
                            tag = t(R.string.private_),
                            tagTone = Tone.SOFT,
                            icon = Sym.Lock,
                            iconTone = Tone.SOFT,
                            onClick = { go(Scr.S357) },
                        )
                    })
                else null,
            )
        }
        val l = groups(b).filter { it.second.isNotEmpty() }
        if (l.size > 1) {
            block(gap = 8) { SectionTitle(t(R.string.by_tradition)) }
            block {
                Rows(
                    *l.map { (k, x) ->
                            @Composable {
                                Line(
                                    traditionName(k),
                                    t(R.string.ceremonies_n, x.size),
                                    plainSub = true,
                                    value = rs(b.spentOn(x)),
                                    onClick = home(k)?.let { { go(it) } },
                                )
                            }
                        }
                        .toTypedArray()
                )
            }
        }
        block {
            Rows(
                { Line(t(R.string.between_the_families), arrow = true, onClick = { go(Scr.S235) }) },
                {
                    Line(
                        t(R.string.close_the_books),
                        t(if (c.isReady) R.string.ready_to_close else R.string.something_is_open),
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S115) },
                    )
                },
            )
        }
        block { Note(t(R.string.shared_report_note), Sym.ShieldLock) }
    }
}

// ---- Mahr: beside the books, and only after the phone's own lock was opened
private val MahrOpen = mutableLongStateOf(0L)

/** Opened for five minutes. Without a screen lock on the phone there is nothing to ask with, and the page says so. */
@Composable
private fun Guarded(scr: Scr, content: @Composable () -> Unit) {
    val unlock = LocalUnlock.current
    val title = t(R.string.open_mahr)
    val now = android.os.SystemClock.elapsedRealtime()
    if (!unlock.hasScreenLock || MahrOpen.value != 0L && now - MahrOpen.value < 300_000) return content()
    fun ask() = unlock.screenLock(title) { MahrOpen.value = android.os.SystemClock.elapsedRealtime() }
    LaunchedEffect(Unit) { ask() }
    Page(scr, bottom = { MainButton(title, ::ask, icon = Sym.LockOpen) }) {
        block { Figure(t(R.string.mahr_obligation_ledger), t(R.string.private_), t(R.string.mahr_guard_note)) }
    }
}

private fun Money.andGold(mg: Long, lang: Lang) =
    listOfNotNull(
            rs(this).takeIf { isPositive || mg == 0L },
            if (mg > 0) Format.qty(Qty(mg), Dimension.WEIGHT, lang) else null,
        )
        .joinToString(" + ")

internal fun Screens.mahr() {
    screen(Scr.S357) { a -> Guarded(Scr.S357) { MahrPage(a) } }
    screen(Scr.S358) { Guarded(Scr.S358) { Parts() } }
    screen(Scr.S359) { a -> Guarded(Scr.S359) { PayMahr(a) } }
}

@Composable
private fun MahrPage(arg: String?) {
    val go = LocalGo.current
    val m = model()
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S357)
    val p = papers() ?: return Loading(Scr.S357)
    val x = p.mahr
    val lang = LocalLang.current
    var edit by rememberSaveable { mutableStateOf(arg == "edit") }
    val unlock = LocalUnlock.current
    val attach = a.pickDocument("mahr", x?.mahr?.id ?: "mahr", DocKind.NIKAHNAMA)
    val docs = p.of("mahr", x?.mahr?.id)
    Page(
        Scr.S357,
        t(R.string.mahr_overview),
        t(R.string.private_),
        bottom = {
            MainButton(
                t(if (x == null) R.string.write_down_mahr else R.string.record_mahr_payment),
                { if (x == null) edit = true else go(Scr.S359) },
                icon = if (x == null) Sym.Edit else Sym.Payments,
            )
        },
    ) {
        block { Note(t(R.string.mahr_note), Sym.ShieldLock) }
        block { ClosedNote() }
        if (!unlock.hasScreenLock) block { Note(t(R.string.phone_without_lock_mahr), Sym.Warning, Tone.WARN) }
        if (x == null)
            block { Empty(Sym.Lock, t(R.string.nothing_written_down), t(R.string.mahr_empty), actionIcon = null) }
        else {
            val open = MahrPart.entries.any { x.open(it).isPositive || x.openGold(it) > 0 }
            val some = x.payments.isNotEmpty()
            block {
                Figure(
                    t(R.string.agreed_mahr_obligation),
                    x.agreed.andGold(x.agreedGoldMg, lang),
                    x.mahr.agreedOn?.let { day(it) },
                    tag = t(if (!open) R.string.fulfilled else if (some) R.string.partly else R.string.open_),
                    tagTone = if (!open) Tone.GOOD else Tone.WARN,
                ) {
                    Stats(
                        Triple(
                            t(R.string.prompt_),
                            if (x.open(MahrPart.PROMPT).isZero && x.openGold(MahrPart.PROMPT) == 0L) t(R.string.paid)
                            else x.open(MahrPart.PROMPT).andGold(x.openGold(MahrPart.PROMPT), lang),
                            if (x.open(MahrPart.PROMPT).isZero && x.openGold(MahrPart.PROMPT) == 0L) Tone.GOOD
                            else Tone.WARN,
                        ),
                        Triple(
                            t(R.string.deferred_),
                            x.open(MahrPart.DEFERRED).andGold(x.openGold(MahrPart.DEFERRED), lang),
                            Tone.PLAIN,
                        ),
                    )
                }
            }
            block {
                Rows(
                    { Line(t(R.string.prompt_and_deferred), arrow = true, onClick = { go(Scr.S358) }) },
                    { Line(t(R.string.change_what_was_agreed), arrow = true, onClick = { edit = true }) },
                    if (x.mahr.otherItems.isNotBlank())
                        ({ Line(t(R.string.other_things_agreed), x.mahr.otherItems, plainSub = true) })
                    else null,
                    if (x.mahr.deferredTerms.isNotBlank())
                        ({ Line(t(R.string.when_deferred_is_due), x.mahr.deferredTerms, plainSub = true) })
                    else null,
                )
            }
            block {
                Panel(gap = 8.dp) {
                    Txt(t(R.string.nikahnama_attachment), Wl.type.title)
                    Txt(t(R.string.nikahnama_attachment_note), Wl.type.body, Wl.color.soft)
                    Chips {
                        docs.forEach { d ->
                            SmallButton(d.title.take(24), { go(Scr.S279, d.id) }, icon = Actions.icon(d))
                        }
                        SmallButton(t(R.string.attach_), attach, icon = Sym.AttachFile, kind = Kind.OUTLINE)
                    }
                }
            }
            block(gap = 8) { SectionTitle(t(R.string.payment_history)) }
            if (x.payments.isEmpty()) block { Txt(t(R.string.no_mahr_payments), Wl.type.body, Wl.color.soft) }
            else
                rows(x.payments, { it.id }) { y ->
                    val undo =
                        rememberAsk(
                            t(R.string.take_entry_back),
                            y.amount.andGold(y.goldMg, lang),
                            t(R.string.take_back),
                            true,
                        ) {
                            m.send { w, op -> m.ledger.reverseMahrPayment(w, op, y.id) }
                        }
                    Line(
                        t(if (y.part == MahrPart.PROMPT) R.string.prompt_ else R.string.deferred_),
                        listOf(day(y.date), y.method.label(), y.reference)
                            .filter { it.isNotBlank() }
                            .joinToString(" · "),
                        plainSub = true,
                        value = y.amount.andGold(y.goldMg, lang),
                        valueTone = Tone.GOOD,
                        onClick = undo,
                    )
                }
        }
        block { m.Refusal() }
        block { Note(t(R.string.mahr_no_ruling), Sym.Info) }
    }
    if (edit) {
        val o = x?.mahr
        val f =
            rememberForm("mahr${o?.id}") {
                mapOf(
                    "id" to (o?.id ?: newId()),
                    "prompt" to Form.text(o?.prompt),
                    "deferred" to Form.text(o?.deferred),
                    "pg" to
                        (o?.promptGoldMg?.takeIf { it > 0 }?.let { Qty(it).inUnitsOf(1_000).toPlainString() } ?: ""),
                    "dg" to
                        (o?.deferredGoldMg?.takeIf { it > 0 }?.let { Qty(it).inUnitsOf(1_000).toPlainString() } ?: ""),
                    "other" to (o?.otherItems ?: ""),
                    "terms" to (o?.deferredTerms ?: ""),
                    "on" to (o?.agreedOn?.toString() ?: ""),
                    "note" to (o?.note ?: ""),
                )
            }
        fun mg(k: String) =
            if (f[k].isBlank()) 0L
            else f.number(k)?.let { runCatching { it.movePointRight(3).longValueExact() }.getOrNull() }
        Sheet(t(R.string.write_down_mahr), { edit = false }) {
            Beside(align = Alignment.Top) {
                f.MoneyBox("prompt", t(R.string.prompt_money), Modifier.weight(1f), "—")
                f.NumberBox("pg", t(R.string.prompt_gold), Modifier.weight(1f), "—", "g", true)
            }
            Beside(align = Alignment.Top) {
                f.MoneyBox("deferred", t(R.string.deferred_money), Modifier.weight(1f), "—")
                f.NumberBox("dg", t(R.string.deferred_gold), Modifier.weight(1f), "—", "g", true)
            }
            f.Text("terms", t(R.string.when_deferred_is_due), hint = t(R.string.on_demand))
            f.Text("other", t(R.string.other_things_agreed), hint = t(R.string.optional))
            f.Date("on", t(R.string.agreed_on), optional = true)
            f.issue("gold")?.let { Note(it.sentence(), Sym.Error, Tone.BAD) }
            f.issue("amount")?.let { Note(it.sentence(), Sym.Error, Tone.BAD) }
            f.OtherIssues("amount", "gold", "on", "terms", "other")
            MainButton(
                t(R.string.save),
                {
                    val pr = f.moneyOrZero("prompt")
                    val de = f.moneyOrZero("deferred")
                    val pg = mg("pg")
                    val dg = mg("dg")
                    if (pr == null || de == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount"))
                    else if (pg == null || dg == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "gold"))
                    else if (pr.isZero && de.isZero && pg == 0L && dg == 0L && f["other"].isBlank())
                        f.issues = listOf(Issue(Problem.REQUIRED, "amount"))
                    else
                        m.send(f, { edit = false }) { w, op ->
                            m.ledger.saveMahr(
                                w,
                                op,
                                (o ?: Mahr(f["id"], w)).copy(
                                    prompt = pr,
                                    deferred = de,
                                    promptGoldMg = pg,
                                    deferredGoldMg = dg,
                                    otherItems = f["other"].trim(),
                                    deferredTerms = f["terms"].trim(),
                                    agreedOn = f.date("on"),
                                    note = f["note"].trim(),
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
}

@Composable
private fun Pair2(name: String, value: String, tone: Tone = Tone.PLAIN) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Txt(name, Wl.type.body, Wl.color.soft, Modifier.weight(1f))
        Txt(value, Wl.type.mono, tone.ink())
    }

@Composable
private fun Parts() {
    val go = LocalGo.current
    val p = papers() ?: return Loading(Scr.S358)
    val x = p.mahr
    val lang = LocalLang.current
    if (x == null)
        return Page(Scr.S358) {
            block {
                Empty(
                    Sym.Lock,
                    t(R.string.nothing_written_down),
                    t(R.string.mahr_empty),
                    t(R.string.write_down_mahr),
                    Sym.Edit,
                ) {
                    go.instead(Scr.S357, "edit")
                }
            }
        }
    Page(Scr.S358, bottom = { MainButton(t(R.string.record_mahr_payment), { go(Scr.S359) }, icon = Sym.Payments) }) {
        block {
            Figure(
                t(R.string.prompt_and_deferred_split),
                x.agreed.andGold(x.agreedGoldMg, lang),
                t(R.string.parts_note),
            )
        }
        for (k in MahrPart.entries) block(key = k.name) {
            val a = x.agreed(k)
            val g = x.agreedGold(k)
            val done = x.open(k).isZero && x.openGold(k) == 0L
            Panel(gap = 8.dp) {
                Beside(gap = 0.dp) {
                    Txt(
                        t(if (k == MahrPart.PROMPT) R.string.prompt_long else R.string.deferred_long),
                        Wl.type.title,
                        modifier = Modifier.weight(1f),
                    )
                    Tag(
                        t(if (a.isZero && g == 0L) R.string.none else if (done) R.string.paid else R.string.open_),
                        if (done) Tone.GOOD else Tone.WARN,
                    )
                }
                if (a.isPositive) {
                    Pair2(t(R.string.agreed_), rs(a))
                    Pair2(t(R.string.paid), rs(x.paid(k)), Tone.GOOD)
                    Pair2(t(R.string.still_open), rs(x.open(k)), if (x.open(k).isPositive) Tone.WARN else Tone.GOOD)
                    Meter(x.paid(k).paise / a.paise.coerceAtLeast(1).toFloat() to Tone.GOOD)
                }
                if (g > 0) {
                    Pair2(t(R.string.gold), Format.qty(Qty(g), Dimension.WEIGHT, lang))
                    Pair2(
                        t(R.string.still_open),
                        Format.qty(Qty(x.openGold(k)), Dimension.WEIGHT, lang),
                        if (x.openGold(k) > 0) Tone.WARN else Tone.GOOD,
                    )
                }
            }
        }
        block {
            Rows({ Line(t(R.string.excluded_from_expense_totals), tag = t(R.string.always), tagTone = Tone.GOOD) })
        }
    }
}

@Composable
private fun PayMahr(arg: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S359)
    val p = papers() ?: return Loading(Scr.S359)
    val x = p.mahr
    val lang = LocalLang.current
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    if (x == null)
        return Page(Scr.S359) {
            block {
                Empty(
                    Sym.Lock,
                    t(R.string.nothing_written_down),
                    t(R.string.mahr_empty),
                    t(R.string.write_down_mahr),
                    Sym.Edit,
                ) {
                    go.instead(Scr.S357, "edit")
                }
            }
        }
    val first =
        if (x.open(MahrPart.PROMPT).isPositive || x.openGold(MahrPart.PROMPT) > 0) MahrPart.PROMPT
        else MahrPart.DEFERRED
    val rate = things()?.rates?.firstOrNull { it.metal == Metal.GOLD }?.perGram
    val f =
        rememberForm("mp${x.payments.size}") {
            mapOf(
                "id" to newId(),
                "part" to first.name,
                "amount" to "",
                "gold" to "",
                "rate" to Form.text(rate),
                "date" to b.today.toString(),
                "method" to Method.BANK.name,
                "ref" to "",
                "note" to "",
            )
        }
    val part = f.enum("part", first)
    val mg =
        if (f["gold"].isBlank()) 0L
        else f.number("gold")?.let { runCatching { it.movePointRight(3).longValueExact() }.getOrNull() }
    val worth = f.money("rate")?.let { r -> mg?.takeIf { it > 0 }?.let { r.share(it, 1_000) } }
    fun send() {
        val a = f.moneyOrZero("amount")
        if (a == null) {
            f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount"))
            return
        }
        if (mg == null) {
            f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "gold"))
            return
        }
        m.send(
            f,
            {
                shell.say(saved)
                go.instead(Scr.S357)
            },
        ) { w, op ->
            m.ledger.payMahr(
                w,
                op,
                MahrPayment(
                    f["id"],
                    w,
                    x.mahr.id,
                    part,
                    a,
                    mg,
                    if (mg > 0) f.money("rate") else null,
                    f.date("date") ?: b.today,
                    f.enum("method", Method.BANK),
                    f["ref"].trim(),
                    f["note"].trim(),
                ),
            )
        }
    }
    Page(Scr.S359, bottom = { MainButton(t(R.string.record_mahr_payment), ::send, icon = Sym.Check, busy = m.busy) }) {
        block {
            Figure(
                t(R.string.cash_gold_and_silver_proof),
                x.open(part).andGold(x.openGold(part), lang),
                t(R.string.mahr_pay_note),
                tag = t(R.string.still_open),
                tagTone = Tone.WARN,
            )
        }
        block { ClosedNote() }
        block {
            Chips {
                MahrPart.entries.forEach { k ->
                    Chip(
                        t(if (k == MahrPart.PROMPT) R.string.prompt_ else R.string.deferred_),
                        part == k,
                        { f["part"] = k.name },
                    )
                }
            }
        }
        block {
            Panel(gap = 12.dp) {
                f.MoneyBox("amount", t(R.string.in_money))
                Beside(align = Alignment.Top) {
                    f.NumberBox("gold", t(R.string.in_gold), Modifier.weight(1f), "0", "g", true)
                    f.MoneyBox("rate", t(R.string.rate_that_day), Modifier.weight(1f))
                }
                if (worth != null) Txt(t(R.string.gold_worth, rs(worth)), Wl.type.label, Wl.color.soft)
                Beside(align = Alignment.Top) {
                    f.Date("date", t(R.string.date), Modifier.weight(1f))
                    f.Pick(
                        "method",
                        t(R.string.payment_mode),
                        Method.entries.map { Option(it.name, it.label()) },
                        Modifier.weight(1f),
                    )
                }
                f.Text("ref", t(R.string.reference), hint = "UTR")
                f.Text("note", t(R.string.who_was_there), hint = t(R.string.optional), last = true)
                f.issue("gold")?.let { Note(it.sentence(), Sym.Error, Tone.BAD) }
                f.OtherIssues("amount", "gold", "date", "ref", "note", "rate")
            }
        }
        block { Note(t(R.string.mahr_never_expense), Sym.Lock) }
    }
}
