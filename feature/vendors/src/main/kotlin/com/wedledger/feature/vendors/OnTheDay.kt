package com.wedledger.feature.vendors

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import java.math.BigDecimal
import java.time.temporal.ChronoUnit

internal fun Screens.onTheDay() {
    screen(Scr.S126) { ByCeremony() }
    screen(Scr.S127) { Deliverables() }
    screen(Scr.S128) { Arrivals() }
    screen(Scr.S129) { CrewMeals() }
    screen(Scr.S130) { Backups() }
    screen(Scr.S131) { Ratings() }
    screen(Scr.S132) { Issues() }
    screen(Scr.S133) { Cancellation() }
    screen(Scr.S134) { GstInvoices() }
    screen(Scr.S135) { Contacts() }
    screen(Scr.S136) { Passes() }
    screen(Scr.S137) { Power() }
    screen(Scr.S138) { Tips() }
    screen(Scr.S139) { SignOffs() }
    screen(Scr.S140) { Summary() }
}

private val WANTED =
    ListSpec(
        "wanted",
        R.string.still_needed,
        listOf(
            field(Field.What.TITLE, R.string.who_is_needed, true),
            field(Field.What.CEREMONY, R.string.ceremony),
            field(Field.What.DETAIL, R.string.note),
        ),
        listOf(ListState("open", R.string.open_, Tone.ACCENT), ListState("found", R.string.found, Tone.GOOD, true)),
    )

@Composable
private fun ByCeremony() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S126)
    val p = plans() ?: return Loading(Scr.S126)
    val edit = rememberRegister(WANTED, m)
    val wanted = p.list(WANTED.name)
    val all = b.ceremonies.filter { it.status != CeremonyStatus.CANCELLED }
    fun at(c: Ceremony) =
        b.vendors.filter { v ->
            !v.archived &&
                v.kind == VendorKind.VENDOR &&
                (b.contracts.any {
                    it.vendorId == v.id && (it.ceremonyId == c.id || it.ceremonyId == null) && it.status.binds
                } || b.expenses.any { it.vendorId == v.id && it.ceremonyId == c.id })
        }
    Page(Scr.S126, bottom = { MainButton(t(R.string.still_needed), edit::add, icon = Sym.Add) }) {
        block {
            Figure(
                t(R.string.ceremony_matrix),
                all.size.toString(),
                t(R.string.assign_note),
                unit = t(R.string.events_mapped),
            )
        }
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
        else
            rows(all, { it.id }) { c ->
                val v = at(c)
                val w = wanted.filter { it.ceremonyId == c.id && !WANTED.isDone(it) }
                Line(
                    c.label(),
                    listOfNotNull(
                            c.date?.let { dayMonth(it) },
                            c.venue.ifBlank { null },
                            c.startTime?.let { clock(it) },
                        )
                        .joinToString(" · "),
                    tag = if (w.isEmpty()) t(R.string.assigned_n, v.size) else t(R.string.pending_n, w.size),
                    tagTone = if (w.isEmpty()) Tone.GOOD else Tone.WARN,
                    onClick = { go(Scr.S050, c.id) },
                    below = {
                        if (v.isNotEmpty() || w.isNotEmpty())
                            Chips(Modifier.padding(top = 4.dp)) {
                                v.forEach { Txt(it.name, Wl.type.tab, modifier = Modifier.tonePill()) }
                                w.forEach { Tag(it.title, Tone.ACCENT) }
                            }
                    },
                )
            }
        if (wanted.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.still_needed)) }
            rows(wanted, { it.id }) { x ->
                val s = WANTED.state(x)!!
                Line(x.title, WANTED.about(x), tag = t(s.label), tagTone = s.tone, onClick = { edit.open(x) })
            }
        }
    }
}

@Composable
private fun Modifier.tonePill() = background(Wl.color.tone, Radius.pill).padding(horizontal = 8.dp, vertical = 3.dp)

private val DELIVER =
    ListSpec(
        "deliverables",
        R.string.deliverable,
        listOf(
            field(Field.What.TITLE, R.string.what_is_delivered, true),
            field(Field.What.VENDOR, R.string.vendor),
            field(Field.What.DATE, R.string.due_date),
            field(Field.What.TIME, R.string.time),
        ),
        ticks = true,
    )

@Composable
private fun Deliverables() =
    RegisterPage(
        Scr.S127,
        DELIVER,
        t(R.string.deliverables_tracker),
        t(R.string.deliverables_empty),
        Sym.Checklist,
        head = { l ->
            Head(
                "${l.count { it.done }}/${l.size}",
                t(R.string.confirmed),
                t(R.string.track_pre_event_items_sound_checks_and_post_event),
            )
        },
    )

private val ARRIVE =
    ListSpec(
        "arrivals",
        R.string.arrival,
        listOf(
            field(Field.What.TITLE, R.string.who_arrives, true),
            field(Field.What.TIME, R.string.time, true),
            field(Field.What.DATE, R.string.date),
            field(Field.What.VENDOR, R.string.vendor),
            field(Field.What.DETAIL, R.string.gate_and_place),
            field(Field.What.COUNT, R.string.trucks),
        ),
        listOf(
            ListState("planned", R.string.scheduled, Tone.WARN),
            ListState("confirmed", R.string.confirmed, Tone.SOFT),
            ListState("there", R.string.arrived, Tone.GOOD, true),
        ),
    )

@Composable
private fun Arrivals() =
    RegisterPage(
        Scr.S128,
        ARRIVE,
        t(R.string.load_in_and_soundcheck),
        t(R.string.arrivals_empty),
        Sym.Schedule,
        head = { l ->
            Head(
                l.mapNotNull { it.time }.minOrNull()?.let { clock(it) } ?: "—",
                t(R.string.first_arrival),
                t(R.string.staggered_truck_slots_rigging_clearance_and_handover_times),
            )
        },
        value = { x -> x.time?.let { clock(it) } },
        without = setOf(Field.What.TIME),
    )

@Composable
private fun CrewMeals() =
    RegisterPage(
        Scr.S129,
        CREW,
        t(R.string.crew_hospitality),
        t(R.string.crew_empty),
        Sym.Groups,
        head = { l ->
            Head(
                l.sumOf { it.count ?: 0 }.toString(),
                t(R.string.staff_meals),
                t(R.string.headcount_dietary_split_and_green_room_meal_passes_for),
            )
        },
        value = { x -> (x.count ?: 0).toString() },
        without = setOf(Field.What.COUNT),
    )

@Composable
private fun Backups() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S130)
    val l = b.vendors.filter { it.stage == VendorStage.STANDBY && !it.archived }
    var pick by rememberSaveable { mutableStateOf(false) }
    var hours by rememberSaveable { mutableStateOf<String?>(null) }
    Page(Scr.S130, bottom = { MainButton(t(R.string.name_a_backup), { pick = true }, icon = Sym.Add) }) {
        block {
            Figure(
                t(R.string.contingency_roster),
                l.size.toString(),
                t(R.string.backups_note),
                unit = t(R.string.standby_vendors),
            )
        }
        block { m.Refusal() }
        if (l.isEmpty())
            block { Empty(Sym.Shield, t(R.string.no_backups), t(R.string.no_backups_note), actionIcon = null) }
        else
            rows(l, { it.id }) { v ->
                Line(
                    v.name,
                    listOfNotNull(v.trade.ifBlank { null }, v.mobiliseHours?.let { t(R.string.ready_within_hours, it) })
                        .joinToString(" · "),
                    tag = t(if (v.mobiliseHours != null) R.string.ready else R.string.ask),
                    tagTone = if (v.mobiliseHours != null) Tone.GOOD else Tone.WARN,
                    onClick = { hours = v.id },
                )
            }
    }
    if (pick)
        ChooseSheet(
            t(R.string.name_a_backup),
            b.vendors
                .filter {
                    !it.archived &&
                        it.kind == VendorKind.VENDOR &&
                        it.stage != VendorStage.BOOKED &&
                        it.stage != VendorStage.STANDBY
                }
                .map { Option(it.id, it.name, it.trade) },
            null,
            { pick = false },
            t(R.string.add_vendor),
            { go(Scr.S118) },
        ) { id ->
            pick = false
            b.vendor(id)?.let { v ->
                m.send(onDone = { hours = id }) { w, op ->
                    m.ledger.saveVendor(w, op, v.copy(stage = VendorStage.STANDBY))
                }
            }
        }
    hours?.let { id ->
        val v = b.vendor(id) ?: return@let
        val f = rememberForm(id) { mapOf("h" to (v.mobiliseHours?.toString() ?: ""), "note" to v.note) }
        Sheet(v.name, { hours = null }) {
            f.NumberBox("h", t(R.string.ready_after_hours))
            f.Text("note", t(R.string.note), lines = 2, last = true)
            f.OtherIssues()
            MainButton(
                t(R.string.save),
                {
                    m.send(f, { hours = null }) { w, op ->
                        m.ledger.saveVendor(w, op, v.copy(mobiliseHours = f.int("h"), note = f["note"].trim()))
                    }
                },
                kind = Kind.DARK,
                busy = m.busy,
            )
            Row {
                LinkText(t(R.string.open_profile), { go(Scr.S119, id) })
                LinkText(
                    t(R.string.no_longer_backup),
                    {
                        m.send(onDone = { hours = null }) { w, op ->
                            m.ledger.saveVendor(w, op, v.copy(stage = VendorStage.ENQUIRY))
                        }
                    },
                    tone = Tone.SOFT,
                )
            }
        }
    }
}

@Composable
private fun Ratings() {
    val m = model()
    val b = books() ?: return Loading(Scr.S131)
    val l = b.vendors.filter { !it.archived && it.rating != null }.sortedByDescending { it.rating }
    val avg = l.mapNotNull { it.rating }.let { if (it.isEmpty()) null else it.sum() * 10 / it.size }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var pick by rememberSaveable { mutableStateOf(false) }
    Page(Scr.S131, bottom = { MainButton(t(R.string.rate_a_vendor), { pick = true }, icon = Sym.Star) }) {
        block {
            Figure(
                t(R.string.quality_scorecard),
                avg?.let { "${it / 100}.${it % 100 / 10}" } ?: "—",
                t(R.string.punctuality_sla_adherence_and_family_feedback_across_events),
                unit = t(R.string.of_five_average),
            )
        }
        if (l.isEmpty())
            block { Empty(Sym.Star, t(R.string.no_ratings), t(R.string.no_ratings_note), actionIcon = null) }
        else
            rows(l, { it.id }) { v ->
                val r = v.rating!!
                Line(
                    v.name,
                    v.ratingNote.ifBlank { v.trade },
                    tag = "${r / 10}.${r % 10} ★",
                    tagTone = if (r >= 45) Tone.GOOD else if (r >= 35) Tone.WARN else Tone.BAD,
                    onClick = { open = v.id },
                )
            }
    }
    if (pick)
        ChooseSheet(
            t(R.string.rate_a_vendor),
            b.vendors.filter { !it.archived }.map { Option(it.id, it.name, it.trade) },
            null,
            { pick = false },
        ) {
            pick = false
            open = it
        }
    open?.let { id ->
        val v = b.vendor(id) ?: return@let
        val f = rememberForm(id) { mapOf("r" to (v.rating ?: 40).toString(), "note" to v.ratingNote) }
        val r = f.int("r") ?: 40
        Sheet(v.name, { open = null }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt("${r / 10}.${r % 10}", Wl.type.display, modifier = Modifier.width(88.dp))
                Slide((r - 10).toFloat(), { f["r"] = (it.toInt() + 10).toString() }, 40f, t(R.string.ratings))
            }
            f.Text("note", t(R.string.what_was_good_or_bad), lines = 2, last = true)
            f.OtherIssues()
            MainButton(
                t(R.string.save),
                {
                    m.send(f, { open = null }) { w, op ->
                        m.ledger.saveVendor(w, op, v.copy(rating = r, ratingNote = f["note"].trim()))
                    }
                },
                kind = Kind.DARK,
                busy = m.busy,
            )
        }
    }
}

@Composable
private fun Issues() {
    val go = LocalGo.current
    val b = books()
    RegisterPage(
        Scr.S132,
        ISSUES,
        t(R.string.escalation_register),
        t(R.string.issues_empty),
        Sym.ReportProblem,
        head = { l ->
            Head(
                l.count { !ISSUES.isDone(it) }.toString(),
                t(R.string.open_issues),
                t(R.string.timestamped_sla_breaches_owner_assignments_and_holds),
            )
        },
        sort = compareBy({ ISSUES.isDone(it) }, { -it.createdAt }),
        after = { l ->
            val credits = l.filter { it.amount?.isPositive == true }
            if (credits.isNotEmpty())
                block {
                    Note(
                        t(R.string.credits_note),
                        Sym.Info,
                        action = {
                            SmallButton(
                                t(R.string.bills),
                                {
                                    val v = credits.first().vendorId
                                    val e = b?.expenses?.firstOrNull { it.vendorId == v }
                                    go(if (e != null) Scr.S082 else Scr.S091, e?.id)
                                },
                            )
                        },
                    )
                }
        },
    )
}

/**
 * What leaving a contract would cost today. The family writes its vendors' steps down: how many days before, and what
 * share of the advance is lost.
 */
private val TIERS =
    ListSpec(
        "tiers",
        R.string.cancellation_step,
        listOf(
            field(Field.What.TITLE, R.string.name, true),
            field(Field.What.COUNT, R.string.at_least_days_before, true),
            field(Field.What.TARGET, R.string.fee_percent, true),
            field(Field.What.DETAIL, R.string.note),
            field(Field.What.VENDOR, R.string.vendor),
        ),
    )

@Composable
private fun Cancellation() {
    val b = books()
    val go = LocalGo.current
    val left = b?.wedding?.startDate?.let { ChronoUnit.DAYS.between(b.today, it) }
    fun step(l: List<RegisterLine>, v: String) =
        l.filter { it.vendorId == v }
            .ifEmpty { l.filter { it.vendorId == null } }
            .filter { left != null && (it.count ?: 0) <= left }
            .maxByOrNull { it.count ?: 0 }
    val at = b?.byVendor.orEmpty().filter { it.vendor.stage == VendorStage.BOOKED && it.paid.isPositive }
    RegisterPage(
        Scr.S133,
        TIERS,
        t(R.string.exit_clause_exposure),
        t(R.string.tiers_empty),
        Sym.Gavel,
        head = { l ->
            Head(
                rs(
                    at.sumMoney { x ->
                        step(l, x.vendor.id)?.target?.let { x.paid.share(it.toLong().coerceIn(0, 100), 100) }
                            ?: Money.ZERO
                    }
                ),
                null,
                if (left == null) t(R.string.set_date_for_exposure) else t(R.string.exposure_note, left),
            )
        },
        value = { x -> t(R.string.fee_of, x.target ?: 0) },
        without = setOf(Field.What.COUNT),
        sort = compareByDescending { it.count ?: 0 },
        after = { l ->
            if (at.isNotEmpty() && l.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.if_cancelled_today)) }
                rows(at, { it.vendor.id }) { x ->
                    val s = step(l, x.vendor.id)
                    Line(
                        x.vendor.name,
                        t(R.string.paid_amount, rs(x.paid)),
                        value = s?.target?.let { rs(x.paid.share(it.toLong().coerceIn(0, 100), 100)) } ?: "—",
                        valueTone = Tone.BAD,
                        onClick = { go(Scr.S123, x.vendor.id) },
                    )
                }
            }
        },
    )
}

@Composable
private fun GstInvoices() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S134)
    val p = papers()
    val l =
        b.expenses.filter {
            it.vendorId != null && (it.tax?.isPositive == true || b.vendor(it.vendorId)?.gstin?.isNotBlank() == true)
        }
    fun seen(e: Expense) = e.documentId != null || p?.of("expense", e.id)?.isNotEmpty() == true
    Page(Scr.S134) {
        block {
            Figure(
                t(R.string.tax_invoice_ledger),
                rs(l.sumMoney { it.tax ?: Money.ZERO }),
                t(R.string.gst_invoices_note, l.size, l.count(::seen)),
            )
        }
        if (l.isEmpty())
            block { Empty(Sym.Receipt, t(R.string.no_gst_invoices), t(R.string.no_tax_yet), actionIcon = null) }
        else
            rows(l, { it.id }) { e ->
                val v = b.vendor(e.vendorId)!!
                Line(
                    listOf(e.invoiceNo.ifBlank { t(R.string.no_number) }, v.name).joinToString(" · "),
                    listOfNotNull(v.gstin.ifBlank { null }?.let { "GSTIN $it" }, e.taxBp?.let { "${pct(it)} GST" })
                        .joinToString(" · "),
                    value = rs(e.tax),
                    tag = t(if (seen(e)) R.string.verified else R.string.bill_missing),
                    tagTone = if (seen(e)) Tone.GOOD else Tone.WARN,
                    onClick = { go(Scr.S082, e.id) },
                )
            }
    }
}

@Composable
private fun Contacts() {
    val go = LocalGo.current
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S135)
    val l =
        b.vendors
            .filter { !it.archived && it.phone.isNotBlank() && it.stage != VendorStage.CANCELLED }
            .sortedBy { it.contact.ifBlank { it.name } }
    val none = b.vendors.filter { !it.archived && it.phone.isBlank() && it.stage == VendorStage.BOOKED }
    Page(Scr.S135) {
        block {
            Figure(
                t(R.string.on_site_contacts),
                l.size.toString(),
                t(R.string.direct_mobile_numbers_and_escalation_backups_for_event_day),
                unit = t(R.string.contacts),
            )
        }
        if (l.isEmpty())
            block { Empty(Sym.Contacts, t(R.string.no_contacts), t(R.string.no_contacts_note), actionIcon = null) }
        else
            rows(l, { it.id }) { v ->
                Line(
                    listOf(v.contact, v.name).filter { it.isNotBlank() }.joinToString(" · "),
                    listOf(v.trade, v.phone).filter { it.isNotBlank() }.joinToString(" · "),
                    onClick = { go(Scr.S119, v.id) },
                    trailing = {
                        RoundButton(
                            Sym.Call,
                            t(R.string.call_named, v.contact.ifBlank { v.name }),
                            { a.dial(v.phone) },
                            box = Wl.color.tone,
                            edge = false,
                        )
                    },
                )
            }
        if (none.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.booked_without_number)) }
            rows(none, { it.id }) { v -> Line(v.name, v.trade, arrow = true, onClick = { go(Scr.S120, v.id) }) }
        }
    }
}

private val PASSES =
    ListSpec(
        "passes",
        R.string.pass,
        listOf(
            field(Field.What.TITLE, R.string.pass_number, true),
            field(Field.What.VENDOR, R.string.vendor),
            field(Field.What.COUNT, R.string.people),
            field(Field.What.DETAIL, R.string.gate_or_area),
        ),
        listOf(
            ListState("open", R.string.to_be_issued, Tone.WARN),
            ListState("issued", R.string.issued, Tone.GOOD, true),
            ListState("back", R.string.returned, Tone.SOFT, true),
        ),
    )

@Composable
private fun Passes() =
    RegisterPage(
        Scr.S136,
        PASSES,
        t(R.string.security_and_gate_passes),
        t(R.string.passes_empty),
        Sym.Badge,
        head = { l ->
            Head(
                l.sumOf { it.count ?: 0 }.toString(),
                t(R.string.wristbands),
                t(R.string.passes_note, l.count { it.state == "issued" }, l.size),
            )
        },
    )

private val POWER =
    ListSpec(
        "power",
        R.string.equipment,
        listOf(
            field(Field.What.TITLE, R.string.equipment, true),
            field(Field.What.MEASURE, R.string.load_kva, true),
            field(Field.What.DETAIL, R.string.connection),
            field(Field.What.VENDOR, R.string.vendor),
            field(Field.What.CEREMONY, R.string.ceremony),
        ),
    )

@Composable
private fun Power() =
    RegisterPage(
        Scr.S137,
        POWER,
        t(R.string.venue_power_and_rigging),
        t(R.string.power_empty),
        Sym.Bolt,
        head = { l ->
            Head(
                Format.number(l.mapNotNull { Qty.parseNumber(it.measure) }.fold(BigDecimal.ZERO, BigDecimal::add)),
                t(R.string.kva_at_the_same_time),
                t(R.string.power_note),
            )
        },
        value = { x -> x.measure + " kVA" },
    )

private val TIPS =
    ListSpec(
        "tips",
        R.string.tip,
        listOf(
            field(Field.What.TITLE, R.string.who_gets_it, true),
            field(Field.What.AMOUNT, R.string.amount, true),
            field(Field.What.COUNT, R.string.people),
            field(Field.What.DETAIL, R.string.how_given),
            field(Field.What.VENDOR, R.string.vendor),
            field(Field.What.DATE, R.string.date),
        ),
        listOf(ListState("open", R.string.to_give, Tone.WARN), ListState("given", R.string.given, Tone.GOOD, true)),
        category = "other",
    )

@Composable
private fun Tips() =
    RegisterPage(
        Scr.S138,
        TIPS,
        t(R.string.crew_gratuity),
        t(R.string.tips_empty),
        Sym.VolunteerActivism,
        head = { l ->
            val open = l.filter { it.expenseId == null }
            Head(
                rs(l.sumMoney { it.amount ?: Money.ZERO }),
                null,
                if (open.isEmpty()) t(R.string.cash_envelopes_and_upi_tips_distributed_to_on_site)
                else t(R.string.tips_not_posted, rs(open.sumMoney { it.amount ?: Money.ZERO })),
            )
        },
    )

@Composable
private fun SignOffs() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S139)
    val l = b.byVendor.real().filter { it.value.isPositive || it.vendor.stage == VendorStage.BOOKED }
    val done = l.filter { it.vendor.signedOffAt != null }
    Page(Scr.S139) {
        block {
            Figure(
                t(R.string.vendor_closure),
                "${done.size}/${l.size}",
                t(R.string.sign_off_note),
                unit = t(R.string.settled),
            )
        }
        block { m.Refusal() }
        if (l.isEmpty())
            block { Empty(Sym.Verified, t(R.string.no_vendors_booked), t(R.string.no_vendors_note), actionIcon = null) }
        else
            rows(l.sortedBy { it.vendor.signedOffAt != null }, { it.vendor.id }) { x ->
                val v = x.vendor
                val clear = x.due.isZero && x.held.isZero
                Line(
                    v.name,
                    when {
                        x.held.isPositive -> t(R.string.held_back_amount, rs(x.held))
                        x.due.isPositive -> t(R.string.due_amount, rs(x.due))
                        else -> t(R.string.paid_no_dues, rs(x.paid))
                    },
                    tag =
                        when {
                            v.signedOffAt != null -> t(R.string.signed_off_)
                            x.held.isPositive -> t(R.string.on_hold)
                            !clear -> t(R.string.dues)
                            else -> null
                        },
                    tagTone = if (v.signedOffAt != null) Tone.GOOD else Tone.WARN,
                    onClick = { go(Scr.S119, v.id) },
                    trailing =
                        if (clear && v.signedOffAt == null)
                            ({
                                SmallButton(
                                    t(R.string.sign_off),
                                    {
                                        m.send { w, op ->
                                            m.ledger.saveVendor(
                                                w,
                                                op,
                                                v.copy(
                                                    signedOffAt = System.currentTimeMillis(),
                                                    stage = VendorStage.COMPLETED,
                                                ),
                                            )
                                        }
                                    },
                                    kind = Kind.DARK,
                                )
                            })
                        else null,
                )
            }
    }
}

@Composable
private fun Summary() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S140)
    val l = b.byVendor.real()
    val gst = b.expenses.filter { it.vendorId != null && it.tax?.isPositive == true }
    Page(
        Scr.S140,
        bottom = { MainButton(t(R.string.export_report), { go(Scr.S284, "vendors") }, icon = Sym.Summarize) },
    ) {
        block {
            Figure(
                t(R.string.contract_portfolio),
                rs(l.sumMoney { it.value }),
                t(R.string.portfolio_note, b.contracts.count { it.status.binds }),
            )
        }
        block {
            Rows(
                { Line(t(R.string.paid_to_date), value = rs(l.sumMoney { it.paid }), valueTone = Tone.GOOD) },
                {
                    Line(
                        t(R.string.balance),
                        value = rs(l.sumMoney { it.due }),
                        valueTone = if (l.any { it.due.isPositive }) Tone.BAD else Tone.GOOD,
                    )
                },
                { Line(t(R.string.held_back), value = rs(l.sumMoney { it.held })) },
                { Line(t(R.string.refunds_expected), value = rs(l.sumMoney { it.refundExpected })) },
                {
                    Line(
                        t(R.string.gst_invoices_with_document),
                        value = "${gst.count { it.documentId != null }} / ${gst.size}",
                    )
                },
            )
        }
        rows(l.filter { it.value.isPositive }.sortedByDescending { it.value }, { it.vendor.id }) { x ->
            Line(
                x.vendor.name,
                t(R.string.paid_of, rs(x.paid), rs(x.value)),
                value = if (x.due.isZero) t(R.string.paid) else rs(x.due),
                valueTone = if (x.due.isZero) Tone.GOOD else Tone.BAD,
                plainSub = true,
                onClick = { go(Scr.S119, x.vendor.id) },
            )
        }
    }
}
