package com.wedledger.feature.vendors

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.finance.VendorLine
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*

fun Screens.vendors() {
    screen(Scr.S116) { Dashboard() }
    screen(Scr.S117) { Directory(it) }
    screen(Scr.S118) { VendorForm(Scr.S118, it) }
    screen(Scr.S119) { WithVendor(Scr.S119, it) { b, x -> Profile(b, x) } }
    screen(Scr.S120) { VendorForm(Scr.S120, it) }
    screen(Scr.S121) { Quotes(it) }
    screen(Scr.S122) { Compare(it) }
    screen(Scr.S123) { WithVendor(Scr.S123, it) { b, x -> Terms(b, x) } }
    screen(Scr.S124) { ContractPapers() }
    screen(Scr.S125) { WithVendor(Scr.S125, it) { b, x -> Instalments(b, x) } }
    onTheDay()
}

/** The vendor a screen is about; opened without one, it takes the one with the largest contract. */
@Composable
internal fun WithVendor(scr: Scr, id: String?, content: @Composable (Books, VendorLine) -> Unit) {
    val b = books() ?: return Loading(scr)
    val go = LocalGo.current
    val x = b.vendorLine(id) ?: b.byVendor.filter { it.vendor.kind == VendorKind.VENDOR }.maxByOrNull { it.value }
    if (x == null)
        Page(scr) {
            block {
                Empty(
                    Sym.Storefront,
                    t(R.string.no_vendors_yet),
                    t(R.string.no_vendors_note),
                    t(R.string.add_vendor),
                    Sym.PersonAdd,
                ) {
                    go(Scr.S118)
                }
            }
        }
    else content(b, x)
}

@Composable
fun VendorStage.label() =
    t(
        when (this) {
            VendorStage.ENQUIRY -> R.string.enquiry
            VendorStage.SHORTLISTED -> R.string.shortlisted
            VendorStage.BOOKED -> R.string.booked
            VendorStage.COMPLETED -> R.string.completed
            VendorStage.CANCELLED -> R.string.cancelled
            VendorStage.STANDBY -> R.string.standby
        }
    )

internal fun VendorStage.tone() =
    when (this) {
        VendorStage.BOOKED,
        VendorStage.COMPLETED -> Tone.GOOD
        VendorStage.CANCELLED -> Tone.BAD
        VendorStage.ENQUIRY -> Tone.WARN
        else -> Tone.SOFT
    }

internal fun List<VendorLine>.real() = filter { it.vendor.kind == VendorKind.VENDOR && !it.vendor.archived }

@Composable
private fun Dashboard() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S116)
    val all = b.byVendor.real()
    val on = all.filter { it.vendor.stage == VendorStage.BOOKED || it.vendor.stage == VendorStage.COMPLETED }
    val signed = b.contracts.count { it.status.binds }
    Page(Scr.S116) {
        block {
            Figure(
                t(R.string.contracted_vendors),
                on.size.toString(),
                t(R.string.contract_value_and_due, rs(on.sumMoney { it.value }), rs(on.sumMoney { it.due })),
                unit = t(R.string.active),
                tag = t(R.string.signed_n, signed),
                tagTone = Tone.GOOD,
            )
        }
        block {
            ButtonPair(
                { MainButton(t(R.string.add_vendor), { go(Scr.S118) }, it, Sym.PersonAdd, Kind.DARK) },
                { MainButton(t(R.string.directory), { go(Scr.S117) }, it, Sym.Storefront, Kind.OUTLINE) },
            )
        }
        if (on.isEmpty())
            block {
                Empty(Sym.Storefront, t(R.string.no_vendors_booked), t(R.string.no_vendors_note), actionIcon = null)
            }
        else
            rows(on.sortedByDescending { it.due }, { it.vendor.id }) { x ->
                Line(
                    x.vendor.name,
                    listOfNotNull(
                            x.vendor.trade.ifBlank { null },
                            x.vendor.stage.label(),
                            if (x.due.isPositive) t(R.string.due_amount, rs(x.due)) else t(R.string.paid),
                        )
                        .joinToString(" · "),
                    arrow = true,
                    onClick = { go(Scr.S119, x.vendor.id) },
                )
            }
        block(gap = 8) { SectionTitle(t(R.string.vendor_tools)) }
        rows(
            listOf(
                Triple(Sym.CompareArrows, R.string.quotes_and_proposals, Scr.S121),
                Triple(Sym.Description, R.string.signed_contracts, Scr.S124),
                Triple(Sym.Event, R.string.vendors_by_ceremony, Scr.S126),
                Triple(Sym.Checklist, R.string.deliverables, Scr.S127),
                Triple(Sym.Schedule, R.string.arrival_and_setup, Scr.S128),
                Triple(Sym.Groups, R.string.crew_and_meals, Scr.S129),
                Triple(Sym.Shield, R.string.backup_vendors, Scr.S130),
                Triple(Sym.Star, R.string.ratings, Scr.S131),
                Triple(Sym.ReportProblem, R.string.issues_log, Scr.S132),
                Triple(Sym.Gavel, R.string.cancellation_terms, Scr.S133),
                Triple(Sym.Receipt, R.string.gst_invoices, Scr.S134),
                Triple(Sym.Contacts, R.string.contacts_on_site, Scr.S135),
                Triple(Sym.Badge, R.string.access_passes, Scr.S136),
                Triple(Sym.Bolt, R.string.power_and_equipment, Scr.S137),
                Triple(Sym.VolunteerActivism, R.string.tips, Scr.S138),
                Triple(Sym.Verified, R.string.settlement_sign_off, Scr.S139),
                Triple(Sym.Summarize, R.string.vendor_summary, Scr.S140),
            ),
            { it.third },
        ) { (i, n, to) ->
            Line(t(n), icon = i, iconTone = Tone.SOFT, arrow = true, onClick = { go(to) })
        }
    }
}

/** [arg]: k:SUPPLIER for grocery suppliers. */
@Composable
private fun Directory(arg: String?) {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S117)
    val f = rememberForm("find") { mapOf("kind" to if (arg == "k:SUPPLIER") "SUPPLIER" else "") }
    val q = f["q"].trim()
    val l =
        b.byVendor
            .filter { x ->
                !x.vendor.archived &&
                    (f["kind"].isBlank() || x.vendor.kind.name == f["kind"]) &&
                    (q.isEmpty() ||
                        listOf(x.vendor.name, x.vendor.trade, x.vendor.city, x.vendor.contact, x.vendor.phone).any {
                            it.contains(q, true)
                        })
            }
            .sortedBy { it.vendor.name.lowercase() }
    Page(
        Scr.S117,
        bottom = {
            MainButton(t(R.string.add_vendor), { go(Scr.S118, f.or("kind")?.let { "k:$it" }) }, icon = Sym.PersonAdd)
        },
    ) {
        block(gap = 12) {
            f.Text(
                "q",
                null,
                hint = t(R.string.search_vendor_category_or_city),
                caps = KeyboardCapitalization.None,
                last = true,
            )
        }
        block {
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                for ((k, n) in
                    listOf("" to R.string.all, "VENDOR" to R.string.vendors, "SUPPLIER" to R.string.suppliers)) Chip(
                    t(n),
                    f["kind"] == k,
                    { f["kind"] = k },
                )
            }
        }
        if (l.isEmpty())
            block {
                if (q.isEmpty())
                    Empty(Sym.Storefront, t(R.string.no_vendors_yet), t(R.string.no_vendors_note), actionIcon = null)
                else
                    Empty(
                        Sym.SearchOff,
                        t(R.string.no_matches),
                        t(R.string.no_matches_note),
                        t(R.string.clear_filters),
                        Sym.Close,
                    ) {
                        f["q"] = ""
                        f["kind"] = ""
                    }
            }
        else
            rows(l, { it.vendor.id }) { x ->
                val v = x.vendor
                Line(
                    v.name,
                    listOfNotNull(
                            v.trade.ifBlank { null },
                            v.city.ifBlank { null },
                            v.rating?.let { "★ ${it / 10}.${it % 10}" },
                        )
                        .joinToString(" · "),
                    tag = v.stage.label(),
                    tagTone = v.stage.tone(),
                    onClick = { go(if (v.kind == VendorKind.SUPPLIER) Scr.G27 else Scr.S119, v.id) },
                )
            }
    }
}

@Composable
private fun VendorForm(scr: Scr, arg: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(scr)
    val old = b.vendor(arg)
    val deal = b.contracts.find { it.vendorId == old?.id && it.status.binds }
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val kind = old?.kind ?: if (arg == "k:SUPPLIER") VendorKind.SUPPLIER else VendorKind.VENDOR
    val f =
        rememberForm(arg) {
            mapOf(
                "id" to (old?.id ?: newId()),
                "name" to (old?.name ?: ""),
                "trade" to (old?.trade ?: ""),
                "quote" to "",
                "agreed" to Form.text(deal?.agreed),
                "phone" to (old?.phone ?: ""),
                "contact" to (old?.contact ?: ""),
                "alt" to (old?.altPhone ?: ""),
                "city" to (old?.city ?: ""),
                "address" to (old?.address ?: ""),
                "gstin" to (old?.gstin ?: ""),
                "upi" to (old?.upi ?: ""),
                "side" to (old?.side ?: b.wedding.mode.defaultSide).name,
                "stage" to (old?.stage ?: VendorStage.ENQUIRY).name,
                "note" to (old?.note ?: ""),
                "category" to (deal?.categoryId ?: ""),
            )
        }
    var more by rememberSaveable { mutableStateOf(old != null) }
    val cats = b.categories.filter { it.parentId == null && !it.archived }
    Page(
        scr,
        bottom = {
            MainButton(
                t(if (old == null) R.string.save_vendor else R.string.update_vendor),
                {
                    val q = f.or("quote")?.let { f.money("quote") }
                    val a = f.or("agreed")?.let { f.money("agreed") }
                    if (f["quote"].isNotBlank() && q == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "quote"))
                    else if (f["agreed"].isNotBlank() && a == null)
                        f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "agreed"))
                    else
                        m.send(
                            f,
                            { id ->
                                shell.say(saved)
                                if (old == null) go.instead(if (kind == VendorKind.SUPPLIER) Scr.G12 else Scr.S119, id)
                                else go.back()
                            },
                        ) { w, op ->
                            val cat = b.category(f.or("category"))
                            val v =
                                (old ?: Vendor(f["id"], w, b.wedding.mode.defaultSide, kind, "")).copy(
                                    name = f["name"],
                                    trade = f["trade"].trim().ifBlank { cat?.name.orEmpty() },
                                    contact = f["contact"].trim(),
                                    phone = f["phone"].trim(),
                                    altPhone = f["alt"].trim(),
                                    city = f["city"].trim(),
                                    address = f["address"].trim(),
                                    gstin = f["gstin"],
                                    upi = f["upi"].trim(),
                                    side = f.enum("side", b.wedding.mode.defaultSide),
                                    stage = f.enum("stage", VendorStage.ENQUIRY),
                                    note = f["note"].trim(),
                                )
                            var r = m.ledger.saveVendor(w, op, v)
                            if (r is com.wedledger.core.common.Outcome.Done && q != null)
                                r =
                                    m.ledger
                                        .saveQuote(
                                            w,
                                            "$op:q",
                                            Quote(
                                                newId(),
                                                w,
                                                v.id,
                                                v.trade.ifBlank { v.name },
                                                cat?.id,
                                                base = q,
                                                taxIncluded = true,
                                            ),
                                            emptyList(),
                                        )
                                        .let { if (it is com.wedledger.core.common.Outcome.Refused) it else r }
                            if (r is com.wedledger.core.common.Outcome.Done && a != null && a != deal?.agreed)
                                r =
                                    m.ledger
                                        .saveContract(
                                            w,
                                            "$op:k",
                                            (deal
                                                    ?: Contract(
                                                        newId(),
                                                        w,
                                                        v.side,
                                                        v.id,
                                                        title = v.trade.ifBlank { v.name },
                                                        agreed = a,
                                                        categoryId = cat?.id,
                                                        status = ContractStatus.SIGNED,
                                                        signedOn = b.today,
                                                    ))
                                                .copy(agreed = a, categoryId = cat?.id ?: deal?.categoryId),
                                        )
                                        .let {
                                            if (it is com.wedledger.core.common.Outcome.Refused) it
                                            else com.wedledger.core.common.Outcome.Done(v.id)
                                        }
                            r
                        }
                },
                icon = if (old == null) Sym.Check else Sym.Save,
                kind = Kind.DARK,
                busy = m.busy,
            )
        },
    ) {
        block { ClosedNote() }
        block {
            Panel(gap = 12.dp) {
                f.Text(
                    "name",
                    t(R.string.business_vendor_name),
                    hint = t(R.string.vendor_name_hint),
                    caps = KeyboardCapitalization.Words,
                )
                if (kind == VendorKind.VENDOR) {
                    Beside(align = Alignment.Top) {
                        f.Pick(
                            "category",
                            t(R.string.category),
                            cats.map { Option(it.id, it.label()) },
                            Modifier.weight(1f),
                        )
                        if (old == null) f.MoneyBox("quote", t(R.string.quoted_value), Modifier.weight(1f))
                        else f.MoneyBox("agreed", t(R.string.agreed_contract_value), Modifier.weight(1f))
                    }
                } else f.Text("trade", t(R.string.what_they_sell), hint = t(R.string.supplier_trade_hint))
                f.Phone("phone", t(R.string.primary_contact))
                if (more)
                    f.Text(
                        "gstin",
                        t(R.string.gstin_optional),
                        hint = "27AABCS1429B1Z5",
                        caps = KeyboardCapitalization.Characters,
                        max = 15,
                    )
            }
        }
        if (!more) block { LinkText(t(R.string.more_details), { more = true }) }
        else
            block {
                Panel(gap = 12.dp) {
                    if (kind == VendorKind.VENDOR) f.Text("trade", t(R.string.what_they_do))
                    f.Text("contact", t(R.string.contact_person), caps = KeyboardCapitalization.Words)
                    f.Phone("alt", t(R.string.second_number))
                    f.Text("city", t(R.string.city), caps = KeyboardCapitalization.Words)
                    f.Text("address", t(R.string.address), lines = 2)
                    f.Text("upi", t(R.string.upi_id), caps = KeyboardCapitalization.None)
                    if (kind == VendorKind.VENDOR)
                        f.Pick("stage", t(R.string.status), VendorStage.entries.map { Option(it.name, it.label()) })
                    if (b.wedding.mode == Mode.BOTH)
                        f.Pick(
                            "side",
                            t(R.string.family_side),
                            listOf(Side.SHARED, Side.GROOM, Side.BRIDE).map { Option(it.name, it.label()) },
                        )
                    f.Text("note", t(R.string.note), lines = 2, last = true)
                }
            }
        block { f.OtherIssues("name", "category", "quote", "agreed", "phone", "gstin", "trade") }
        if (old != null) {
            block { m.Refusal() }
            block {
                LinkText(
                    t(R.string.remove_from_directory),
                    {
                        m.send(null, { go.tab(Tab.MORE) }) { w, op ->
                            m.ledger.saveVendor(w, op, old.copy(archived = true))
                        }
                    },
                    tone = Tone.SOFT,
                )
            }
        }
    }
}

@Composable
private fun Profile(b: Books, x: VendorLine) {
    val go = LocalGo.current
    val a = LocalActions.current
    val v = x.vendor
    val deal = b.contracts.filter { it.vendorId == v.id && it.status.binds }
    val ceremonies =
        (deal.mapNotNull { it.ceremonyId } + b.expenses.filter { it.vendorId == v.id }.mapNotNull { it.ceremonyId })
            .distinct()
            .mapNotNull(b::ceremony)
    val next = b.dues.firstOrNull { it.vendor?.id == v.id && it.on != null }
    val bills = b.expenses.filter { it.vendorId == v.id }
    val pays = b.payments.filter { it.vendorId == v.id }
    Page(
        Scr.S119,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.edit_vendor), { go(Scr.S120, v.id) }, it, kind = Kind.OUTLINE) },
                { MainButton(t(R.string.log_payment), { go(Scr.S092, "v:${v.id}") }, it, kind = Kind.DARK) },
            )
        },
    ) {
        block {
            Panel {
                Beside(gap = 0.dp) {
                    Caps(
                        listOf(v.trade, v.stage.label()).filter { it.isNotBlank() }.joinToString(" · "),
                        Modifier.weight(1f),
                    )
                    x.paidBp?.let {
                        Tag(
                            t(R.string.paid_share, share(it)),
                            if (it >= 10_000) Tone.GOOD else if (it >= 5_000) Tone.GOOD else Tone.WARN,
                        )
                    }
                }
                Txt(v.name, Wl.type.displayM)
                Small(t(R.string.contract_paid_due, rs(x.value), rs(x.paid), rs(x.due)))
                if (x.value.isPositive) Meter((x.paidBp ?: 0) / 10_000f to Tone.DARK)
                if (x.overpaid.isPositive) Txt(t(R.string.vendor_owes, rs(x.overpaid)), Wl.type.label, Wl.color.info)
            }
        }
        block {
            Rows(
                {
                    Fact(
                        t(R.string.assigned_ceremonies),
                        ceremonies.map { it.label() }.joinToString(", ").ifBlank { null },
                        mono = false,
                    )
                },
                { Fact(t(R.string.contact_person), v.contact, mono = false) },
                {
                    Fact(
                        t(R.string.next_milestone),
                        next?.let { rs(it.amount) + " · " + dayMonth(it.on) },
                        if (next != null) Tone.WARN else Tone.PLAIN,
                        onClick = { go(Scr.S125, v.id) },
                    )
                },
                if (v.gstin.isNotBlank()) ({ Fact("GSTIN", v.gstin) }) else null,
                if (v.upi.isNotBlank()) ({ Fact(t(R.string.upi_id), v.upi) }) else null,
            )
        }
        if (v.phone.isNotBlank() || v.address.isNotBlank())
            block {
                Rows(
                    v.phone
                        .ifBlank { null }
                        ?.let { p ->
                            {
                                Line(
                                    p,
                                    v.contact,
                                    icon = Sym.Call,
                                    plainSub = true,
                                    arrow = true,
                                    onClick = { a.dial(p) },
                                )
                            }
                        },
                    v.altPhone
                        .ifBlank { null }
                        ?.let { p ->
                            {
                                Line(
                                    p,
                                    t(R.string.second_number),
                                    icon = Sym.Call,
                                    plainSub = true,
                                    arrow = true,
                                    onClick = { a.dial(p) },
                                )
                            }
                        },
                    v.address
                        .ifBlank { null }
                        ?.let { p ->
                            {
                                Line(
                                    p,
                                    v.city,
                                    icon = Sym.LocationOn,
                                    plainSub = true,
                                    arrow = true,
                                    onClick = { a.map("$p, ${v.city}") },
                                )
                            }
                        },
                )
            }
        block {
            Rows(
                {
                    Line(
                        t(R.string.contract_terms),
                        if (deal.isEmpty()) t(R.string.not_signed_yet) else rs(deal.sumMoney { it.agreed }),
                        icon = Sym.Description,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { go(Scr.S123, v.id) },
                    )
                },
                {
                    Line(
                        t(R.string.payment_milestones),
                        icon = Sym.Schedule,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { go(Scr.S125, v.id) },
                    )
                },
                {
                    Line(
                        t(R.string.quotes),
                        t(R.string.quotes_n, b.quotes.count { it.quote.vendorId == v.id }),
                        icon = Sym.CompareArrows,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { go(Scr.S121, v.id) },
                    )
                },
                {
                    Line(
                        t(R.string.add_bill),
                        icon = Sym.Receipt,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = {
                            go(
                                Scr.S081,
                                deal.firstOrNull { b.unbilled(it).isPositive }?.let { "k:${it.id}" } ?: "v:${v.id}",
                            )
                        },
                    )
                },
            )
        }
        if (bills.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.bills)) }
            rows(bills, { it.id }) { e ->
                Line(
                    e.title,
                    listOf(dayMonth(e.date), e.invoiceNo).filter { it.isNotBlank() }.joinToString(" · "),
                    value = rs(b.net(e)),
                    valueTone = if (b.due(e).isPositive) Tone.BAD else Tone.PLAIN,
                    onClick = { go(Scr.S082, e.id) },
                )
            }
        }
        if (pays.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.payments)) }
            rows(pays, { "p" + it.id }) { p ->
                Line(
                    p.method.label(),
                    listOf(dayMonth(p.date), p.reference).filter { it.isNotBlank() }.joinToString(" · "),
                    value = rs(p.amount),
                    valueTone = if (p.status.counts) Tone.GOOD else Tone.SOFT,
                    onClick = { go(Scr.S093, p.id) },
                )
            }
        }
        if (v.note.isNotBlank()) block { Panel { Txt(v.note) } }
    }
}

@Composable
private fun Quotes(vendorId: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S121)
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val l =
        b.quotes
            .filter { (vendorId == null || it.quote.vendorId == vendorId) }
            .sortedWith(compareBy({ it.quote.status }, { it.quote.subject.lowercase() }, { it.total }))
    Page(Scr.S121, bottom = { MainButton(t(R.string.add_quote), { open = newId() }, icon = Sym.Add) }) {
        block {
            Figure(
                t(R.string.open_proposals),
                l.count { it.quote.status == QuoteStatus.OPEN }.toString(),
                t(R.string.compare_inclusions_gst_and_overtime_rates_before_locking),
                unit = t(R.string.quotes),
            )
        }
        if (l.isEmpty())
            block { Empty(Sym.CompareArrows, t(R.string.no_quotes_yet), t(R.string.no_quotes_note), actionIcon = null) }
        else
            rows(l, { it.quote.id }) { x ->
                val old = x.quote.validTill?.let { it < b.today } == true
                Line(
                    x.vendor?.name.orEmpty(),
                    listOfNotNull(
                            x.quote.subject,
                            x.quote.validTill?.let { t(R.string.valid_till, dayMonth(it)) },
                            if (x.quote.taxIncluded) t(R.string.incl_gst)
                            else if (x.quote.taxBp > 0) t(R.string.plus_gst, pct(x.quote.taxBp)) else null,
                        )
                        .joinToString(" · "),
                    value = rs(x.total),
                    tag =
                        when {
                            x.quote.status == QuoteStatus.CHOSEN -> t(R.string.chosen)
                            x.quote.status == QuoteStatus.DECLINED -> t(R.string.declined)
                            old -> t(R.string.expired)
                            else -> null
                        },
                    tagTone = if (x.quote.status == QuoteStatus.CHOSEN) Tone.GOOD else Tone.SOFT,
                    soft = x.quote.status == QuoteStatus.DECLINED,
                    onClick = { go(Scr.S122, x.quote.subject) },
                )
            }
    }
    open?.let { QuoteSheet(b, it, vendorId, null, m) { open = null } }
}

@Composable
private fun QuoteSheet(b: Books, id: String, vendorId: String?, subject: String?, m: ScreenModel, onClose: () -> Unit) {
    val old = b.quotes.find { it.quote.id == id }
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val lines = old?.lines.orEmpty()
    val f =
        rememberForm(id) {
            mapOf(
                "vendor" to (old?.quote?.vendorId ?: vendorId ?: ""),
                "subject" to (old?.quote?.subject ?: subject ?: ""),
                "base" to Form.text(old?.quote?.base),
                "tax" to (old?.quote?.taxBp?.let { (it / 100).toString() } ?: "18"),
                "in" to if (old?.quote?.taxIncluded == true) "1" else "0",
                "till" to (old?.quote?.validTill?.toString() ?: ""),
                "category" to (old?.quote?.categoryId ?: ""),
                "ceremony" to (old?.quote?.ceremonyId ?: ""),
                "n" to lines.size.coerceAtLeast(1).toString(),
            ) +
                lines.flatMapIndexed { i, l ->
                    listOf(
                        "l$i" to l.label,
                        "a$i" to Form.text(l.amount.takeIf { !it.isZero }),
                        "i$i" to if (l.included) "1" else "0",
                    )
                }
        }
    val n = f.int("n") ?: 1
    Sheet(t(if (old == null) R.string.add_quote else R.string.edit_quote), onClose, scroll = false) {
        SheetForm {
            ClosedNote()
            f.Pick(
                "vendor",
                t(R.string.vendor),
                b.vendors
                    .filter { !it.archived && it.kind == VendorKind.VENDOR }
                    .map { Option(it.id, it.name, it.trade) },
            )
            f.Text("subject", t(R.string.quote_for), hint = t(R.string.quote_for_hint))
            Beside(align = Alignment.Top) {
                f.MoneyBox("base", t(R.string.basic_price), Modifier.weight(1f))
                f.Pick("tax", "GST", listOf("0", "5", "12", "18", "28").map { Option(it, "$it%") }, Modifier.weight(1f))
            }
            f.Toggle("in", t(R.string.price_includes_gst))
            f.Pick(
                "category",
                t(R.string.category),
                b.categories.filter { it.parentId == null && !it.archived }.map { Option(it.id, it.label()) },
                none = t(R.string.not_chosen),
            )
            f.Date("till", t(R.string.valid_until), optional = true)
            Caps(t(R.string.what_is_included))
            for (i in 0 until n) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Beside(align = Alignment.Top) {
                    f.Text("l$i", null, Modifier.weight(1.4f), hint = t(R.string.item))
                    if (f["i$i"] == "0")
                        f.Text(
                            "a$i",
                            null,
                            Modifier.weight(1f),
                            hint = "0",
                            type = androidx.compose.ui.text.input.KeyboardType.Decimal,
                            look = IndianGrouping,
                            before = "+₹",
                        )
                }
                Chips {
                    Chip(t(R.string.included), f["i$i"] != "0", { f["i$i"] = "1" })
                    Chip(t(R.string.costs_extra), f["i$i"] == "0", { f["i$i"] = "0" })
                }
            }
            LinkText(t(R.string.one_more_item), { f["n"] = (n + 1).toString() })
            f.OtherIssues("vendor", "subject", "base")
        }
        MainButton(
            t(R.string.save),
            {
                val base = f.money("base")
                if (f["vendor"].isBlank()) f.issues = listOf(Issue(Problem.REQUIRED, "vendor"))
                else if (base == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "base"))
                else
                    m.send(
                        f,
                        {
                            shell.say(saved)
                            onClose()
                        },
                    ) { w, op ->
                        m.ledger.saveQuote(
                            w,
                            op,
                            Quote(
                                id,
                                w,
                                f["vendor"],
                                f["subject"].trim(),
                                f.or("category"),
                                f.or("ceremony"),
                                base,
                                f.bp("tax") ?: 0,
                                f.flag("in"),
                                f.date("till"),
                                old?.quote?.status ?: QuoteStatus.OPEN,
                            ),
                            (0 until n)
                                .filter { f["l$it"].isNotBlank() }
                                .map {
                                    QuoteLine(
                                        newId(),
                                        w,
                                        id,
                                        f["l$it"].trim(),
                                        f.moneyOrZero("a$it") ?: Money.ZERO,
                                        f["i$it"] != "0",
                                    )
                                },
                        )
                    }
            },
            icon = Sym.Check,
            kind = Kind.DARK,
            busy = m.busy,
        )
    }
}

/** Quotes for the same thing side by side. What one includes and the other charges extra stands in the same row. */
@Composable
private fun Compare(subject: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S122)
    val s =
        subject
            ?: b.quotes
                .groupBy { it.quote.subject.lowercase() }
                .maxByOrNull { it.value.size }
                ?.value
                ?.first()
                ?.quote
                ?.subject
    val l = b.quotes.filter { it.quote.subject.equals(s, true) }.sortedBy { it.total }.take(4)
    var add by rememberSaveable { mutableStateOf<String?>(null) }
    var pick by rememberSaveable { mutableStateOf<String?>(null) }
    if (l.isEmpty())
        return Page(Scr.S122) {
            block {
                Empty(
                    Sym.CompareArrows,
                    t(R.string.no_quotes_yet),
                    t(R.string.no_quotes_note),
                    t(R.string.quotes),
                    null,
                ) {
                    go(Scr.S121)
                }
            }
        }
    val best = l.first()
    val choice = l.find { it.quote.id == pick } ?: l.find { it.quote.status == QuoteStatus.CHOSEN } ?: best
    val items = l.flatMap { q -> q.lines.map { it.label.trim() } }.distinctBy { it.lowercase() }
    val done = l.any { it.quote.status == QuoteStatus.CHOSEN }
    Page(
        Scr.S122,
        bottom = {
            MainButton(
                if (done) t(R.string.open_contract) else t(R.string.select_and_draft, choice.vendor?.name.orEmpty()),
                {
                    if (done) go(Scr.S123, choice.quote.vendorId)
                    else
                        m.send { w, op ->
                            m.ledger.chooseQuote(w, op, choice.quote.id, newId()).also {
                                if (it is com.wedledger.core.common.Outcome.Done) go(Scr.S123, choice.quote.vendorId)
                            }
                        }
                },
                kind = Kind.DARK,
                busy = m.busy,
            )
        },
    ) {
        block {
            Panel {
                Caps(s.orEmpty())
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    @Composable
                    fun cell(w: Int, content: @Composable () -> Unit) =
                        Box(
                            Modifier.width(w.dp).heightIn(min = 36.dp).padding(vertical = 6.dp),
                            Alignment.CenterStart,
                        ) {
                            content()
                        }
                    Column {
                        cell(104) { Caps(t(R.string.item)) }
                        Rule(Modifier.width(104.dp))
                        cell(104) { Small(t(R.string.basic_price)) }
                        cell(104) { Small("GST") }
                        items.forEach { cell(104) { Small(it, maxLines = 2) } }
                        cell(104) { Small(t(R.string.all_in), Wl.color.text) }
                    }
                    for (q in l) Column {
                        cell(112) {
                            Txt(
                                q.vendor?.name.orEmpty(),
                                Wl.type.label,
                                if (q == choice) Wl.color.primary else Wl.color.text,
                                Modifier.padding(end = 8.dp),
                                maxLines = 2,
                            )
                        }
                        Rule(Modifier.width(112.dp))
                        cell(112) { Txt(rs(q.quote.base), Wl.type.caps) }
                        cell(112) {
                            if (q.quote.taxIncluded) Txt(t(R.string.included), Wl.type.caps, Wl.color.good)
                            else Txt(rs(q.tax, true), Wl.type.caps, Wl.color.warn)
                        }
                        for (i in items) {
                            val x = q.lines.find { it.label.trim().equals(i, true) }
                            cell(112) {
                                when {
                                    x == null -> Txt("—", Wl.type.caps, Wl.color.soft)
                                    x.included -> Txt(t(R.string.included), Wl.type.caps, Wl.color.good)
                                    else -> Txt(rs(x.amount, true), Wl.type.caps)
                                }
                            }
                        }
                        cell(112) { Txt(rs(q.total), Wl.type.mono, if (q == best) Wl.color.good else Wl.color.text) }
                    }
                }
            }
        }
        block { m.Refusal() }
        if (!done && l.size > 1)
            block {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Caps(t(R.string.your_choice))
                    Rows(
                        *l.map { q ->
                                @Composable {
                                    ChoiceLine(
                                        q.vendor?.name.orEmpty(),
                                        q == choice,
                                        { pick = q.quote.id },
                                        rs(q.total) + if (q == best) " · " + t(R.string.lowest) else "",
                                    )
                                }
                            }
                            .toTypedArray()
                    )
                }
            }
        block {
            Chips {
                SmallButton(t(R.string.add_quote), { add = newId() }, icon = Sym.Add)
                SmallButton(t(R.string.edit), { add = choice.quote.id }, icon = Sym.Edit, kind = Kind.OUTLINE)
            }
        }
        block { Note(t(R.string.unknown_is_dash)) }
    }
    add?.let { QuoteSheet(b, it, null, s, m) { add = null } }
}

/** The contract with one vendor: price, clauses, and the ways to sign, bill or cancel it. */
@Composable
private fun Terms(b: Books, x: VendorLine) {
    val go = LocalGo.current
    val m = model()
    val v = x.vendor
    val all = b.contracts.filter { it.vendorId == v.id }
    val k =
        all.firstOrNull { it.status == ContractStatus.DRAFT }
            ?: all.firstOrNull { it.status == ContractStatus.SIGNED }
            ?: all.firstOrNull()
    var edit by rememberSaveable { mutableStateOf(false) }
    var end by rememberSaveable { mutableStateOf(false) }
    val a = LocalActions.current
    val attach =
        a.pickDocument("vendor", v.id, DocKind.CONTRACT) { d ->
            k?.let { c -> m.send { w, op -> m.ledger.saveContract(w, op, c.copy(documentId = d)) } }
        }
    val docs = papers()?.of("vendor", v.id).orEmpty().filter { it.kind == DocKind.CONTRACT }
    Page(
        Scr.S123,
        bottom = {
            when {
                k == null -> MainButton(t(R.string.write_a_contract), { edit = true }, icon = Sym.EditNote)
                k.status == ContractStatus.DRAFT ->
                    ButtonPair(
                        { MainButton(t(R.string.edit), { edit = true }, it, Sym.Edit, Kind.OUTLINE) },
                        {
                            MainButton(
                                t(R.string.mark_as_signed),
                                {
                                    m.send { w, op ->
                                        m.ledger.saveContract(
                                            w,
                                            op,
                                            k.copy(status = ContractStatus.SIGNED, signedOn = b.today),
                                        )
                                    }
                                },
                                it,
                                Sym.Verified,
                                busy = m.busy,
                            )
                        },
                    )
                k.status == ContractStatus.SIGNED ->
                    ButtonPair(
                        { MainButton(t(R.string.edit), { edit = true }, it, Sym.Edit, Kind.OUTLINE) },
                        {
                            MainButton(
                                t(R.string.payment_milestones),
                                { go(Scr.S125, v.id) },
                                it,
                                Sym.Schedule,
                                Kind.DARK,
                            )
                        },
                    )
            }
        },
    ) {
        block {
            Panel {
                Beside(gap = 0.dp) {
                    Caps(t(R.string.key_contract_clauses), Modifier.weight(1f))
                    if (k != null)
                        Tag(
                            t(
                                when (k.status) {
                                    ContractStatus.DRAFT -> R.string.draft
                                    ContractStatus.SIGNED -> R.string.signed
                                    ContractStatus.COMPLETED -> R.string.completed
                                    ContractStatus.CANCELLED -> R.string.cancelled
                                }
                            ),
                            if (k.status.binds) Tone.GOOD
                            else if (k.status == ContractStatus.CANCELLED) Tone.BAD else Tone.WARN,
                        )
                }
                Txt(v.name, Wl.type.headlineS)
                if (k != null) {
                    BigValue(rs(k.agreed))
                    Small(
                        listOfNotNull(
                                k.number.ifBlank { null }?.let { t(R.string.agreement_no, it) },
                                k.signedOn?.let { t(R.string.signed_on, day(it)) },
                            )
                            .joinToString(" · ")
                    )
                } else Txt(t(R.string.not_signed_yet), Wl.type.body, Wl.color.soft)
            }
        }
        block { m.Refusal() }
        if (k != null) {
            block {
                Rows(
                    *listOf(
                            R.string.cancellation_and_force_majeure to k.cancellationTerms,
                            R.string.overtime_and_extra_plates to k.overtimeTerms,
                            R.string.other_terms to k.otherTerms,
                        )
                        .filter { it.second.isNotBlank() }
                        .map { (n, s) ->
                            @Composable {
                                Column(Modifier.padding(12.dp), Arrangement.spacedBy(4.dp)) {
                                    Caps(t(n))
                                    Txt(s, Wl.type.body)
                                }
                            }
                        }
                        .toTypedArray()
                )
            }
            block {
                Rows(
                    { Fact(t(R.string.category), b.category(k.categoryId)?.let { it.label() }, mono = false) },
                    { Fact(t(R.string.ceremony), b.ceremony(k.ceremonyId).label(), mono = false) },
                    {
                        Fact(
                            t(R.string.billed_so_far),
                            rs(k.agreed - b.unbilled(k)),
                            onClick = { go(Scr.S081, "k:${k.id}") },
                        )
                    },
                    { Fact(t(R.string.agreed_not_billed), rs(b.unbilled(k))) },
                )
            }
        }
        rows(docs, { it.id }) { DocumentLine(it) { go(Scr.S279, it.id) } }
        if (k != null)
            block {
                Rows(
                    {
                        Line(
                            t(R.string.attach_signed_contract),
                            icon = Sym.AttachFile,
                            iconTone = Tone.SOFT,
                            arrow = true,
                            onClick = attach,
                        )
                    },
                    {
                        Line(
                            t(R.string.share_terms),
                            icon = Sym.Share,
                            iconTone = Tone.SOFT,
                            arrow = true,
                            onClick = {
                                a.share(
                                    listOf(
                                            v.name,
                                            k.title,
                                            rs(k.agreed),
                                            k.cancellationTerms,
                                            k.overtimeTerms,
                                            k.otherTerms,
                                        )
                                        .filter { it.isNotBlank() }
                                        .joinToString("\n")
                                )
                            },
                        )
                    },
                    if (k.status.binds)
                        ({
                            Line(
                                t(R.string.cancel_this_contract),
                                icon = Sym.Block,
                                iconTone = Tone.BAD,
                                arrow = true,
                                onClick = { end = true },
                            )
                        })
                    else null,
                )
            }
    }
    if (edit) ContractSheet(b, v, k?.takeIf { it.status != ContractStatus.CANCELLED }, m) { edit = false }
    if (end && k != null) {
        val f = rememberForm("end") { emptyMap() }
        val fee = f.moneyOrZero("fee")
        Sheet(t(R.string.cancel_this_contract), { end = false }) {
            Txt(t(R.string.paid_so_far, rs(x.paid)), Wl.type.body, Wl.color.soft)
            f.MoneyBox("fee", t(R.string.cancellation_fee))
            f.Text("reason", t(R.string.reason), lines = 2, last = true)
            if (fee != null)
                Note(
                    if (x.paid - fee >= Money.ZERO) t(R.string.vendor_must_return, rs(x.paid - fee))
                    else t(R.string.you_still_pay, rs(fee - x.paid)),
                    Sym.Info,
                    Tone.INFO,
                )
            f.OtherIssues("fee", "reason")
            MainButton(
                t(R.string.cancel_this_contract),
                {
                    if (fee == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "fee"))
                    else
                        m.send(f, { end = false }) { w, op ->
                            m.ledger.cancelContract(
                                w,
                                op,
                                k.id,
                                fee,
                                k.categoryId ?: com.wedledger.core.data.Catalogue.categoryId(w, "damage"),
                                b.today,
                                f["reason"],
                            )
                        }
                },
                busy = m.busy,
            )
        }
    }
}

@Composable
internal fun ContractSheet(b: Books, v: Vendor, old: Contract?, m: ScreenModel, onClose: () -> Unit) {
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val f =
        rememberForm(old?.id ?: "new-${v.id}") {
            mapOf(
                "id" to (old?.id ?: newId()),
                "title" to (old?.title ?: v.trade.ifBlank { v.name }),
                "agreed" to Form.text(old?.agreed),
                "number" to (old?.number ?: ""),
                "category" to (old?.categoryId ?: ""),
                "ceremony" to (old?.ceremonyId ?: ""),
                "cancel" to (old?.cancellationTerms ?: ""),
                "over" to (old?.overtimeTerms ?: ""),
                "other" to (old?.otherTerms ?: ""),
                "signed" to if (old?.status?.binds == true) "1" else "0",
            )
        }
    Sheet(t(R.string.contract_with, v.name), onClose, scroll = false) {
        SheetForm {
            ClosedNote()
            f.Text("title", t(R.string.what_is_agreed))
            Beside(align = Alignment.Top) {
                f.MoneyBox("agreed", t(R.string.agreed_price), Modifier.weight(1f))
                f.Text("number", t(R.string.agreement_number), Modifier.weight(1f), hint = t(R.string.optional))
            }
            f.Pick(
                "category",
                t(R.string.category),
                b.categories.filter { !it.archived }.map { Option(it.id, it.label()) },
                none = t(R.string.not_chosen),
            )
            f.Pick(
                "ceremony",
                t(R.string.ceremony),
                b.ceremonies.map { Option(it.id, it.label()) },
                none = t(R.string.whole_wedding),
            )
            f.Text("cancel", t(R.string.cancellation_and_force_majeure), lines = 2)
            f.Text("over", t(R.string.overtime_and_extra_plates), lines = 2)
            f.Text("other", t(R.string.other_terms), lines = 2, last = true)
            if (old?.status?.binds != true) f.Toggle("signed", t(R.string.already_signed), t(R.string.signed_means))
            f.OtherIssues("title", "agreed", "category")
        }
        MainButton(
            t(R.string.save),
            {
                val a = f.money("agreed")
                if (a == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "agreed"))
                else
                    m.send(
                        f,
                        {
                            shell.say(saved)
                            onClose()
                        },
                    ) { w, op ->
                        val signed = f.flag("signed")
                        m.ledger.saveContract(
                            w,
                            op,
                            (old ?: Contract(f["id"], w, v.side, v.id, title = "", agreed = a)).copy(
                                title = f["title"].trim(),
                                agreed = a,
                                number = f["number"].trim(),
                                categoryId = f.or("category"),
                                ceremonyId = f.or("ceremony"),
                                cancellationTerms = f["cancel"].trim(),
                                overtimeTerms = f["over"].trim(),
                                otherTerms = f["other"].trim(),
                                status =
                                    if (signed) (old?.status?.takeIf { it.binds } ?: ContractStatus.SIGNED)
                                    else ContractStatus.DRAFT,
                                signedOn = if (signed) old?.signedOn ?: b.today else null,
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
private fun ContractPapers() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S124)
    val l = papers()?.documents.orEmpty().filter { it.kind == DocKind.CONTRACT }
    val a = LocalActions.current
    val add = a.pickDocument("", null, DocKind.CONTRACT)
    val missing = b.contracts.filter { it.status.binds && it.documentId == null }
    Page(Scr.S124, bottom = { MainButton(t(R.string.add_document), add, icon = Sym.UploadFile) }) {
        block {
            Figure(
                t(R.string.signed_agreements),
                l.size.toString(),
                t(R.string.stored_offline_in_local_encrypted_vault_available_without),
                unit = t(R.string.documents),
            )
        }
        if (l.isEmpty())
            block {
                Empty(Sym.Description, t(R.string.no_documents_yet), t(R.string.no_documents_note), actionIcon = null)
            }
        else rows(l, { it.id }) { DocumentLine(it) { go(Scr.S279, it.id) } }
        if (missing.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.signed_without_document)) }
            rows(missing, { it.id }) { k ->
                Line(
                    b.vendor(k.vendorId)?.name.orEmpty(),
                    k.title,
                    value = rs(k.agreed),
                    arrow = true,
                    onClick = { go(Scr.S123, k.vendorId) },
                )
            }
        }
    }
}

@Composable
private fun Instalments(b: Books, x: VendorLine) {
    val go = LocalGo.current
    val m = model()
    val v = x.vendor
    val k = b.contracts.firstOrNull { it.vendorId == v.id && it.status.binds }
    val l =
        b.milestones.filter { it.vendorId == v.id && !it.waived }.sortedWith(compareBy({ it.dueOn }, { it.position }))
    val planned = l.filter { it.contractId == k?.id }
    var plan by rememberSaveable { mutableStateOf(false) }
    val names = listOf(t(R.string.booking_token), t(R.string.second_instalment), t(R.string.settlement_on_the_day))
    Page(
        Scr.S125,
        bottom = {
            MainButton(
                t(if (planned.isEmpty()) R.string.plan_instalments else R.string.log_payment),
                { if (planned.isEmpty() && k != null) plan = true else go(Scr.S092, "v:${v.id}") },
                icon = if (planned.isEmpty()) Sym.Schedule else Sym.Payments,
                enabled = k != null || planned.isNotEmpty(),
            )
        },
    ) {
        block { Figure(v.name, rs(k?.agreed ?: x.value), t(R.string.tranches_paid_due, l.size, rs(x.paid), rs(x.due))) }
        block { m.Refusal() }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.Schedule,
                    t(R.string.no_instalments),
                    t(if (k == null) R.string.sign_contract_first else R.string.no_instalments_note),
                    if (k == null) t(R.string.contract_terms) else null,
                    null,
                ) {
                    go(Scr.S123, v.id)
                }
            }
        else
            rows(l, { it.id }) { i ->
                val paid = b.paidOn(i)
                val done = paid >= i.amount
                val share = k?.let { i.amount.basisPointsOf(it.agreed) }
                Line(
                    "${l.indexOf(i) + 1}. ${i.title}" + (share?.let { " (${pct(it)})" } ?: ""),
                    if (done) t(R.string.paid)
                    else
                        i.dueOn?.let { d ->
                            t(if (d < b.today) R.string.overdue_since else R.string.due_on, dayMonth(d))
                        } ?: t(R.string.no_date),
                    value = rs(i.amount),
                    valueTone =
                        if (done) Tone.GOOD else if (i.dueOn?.let { it < b.today } == true) Tone.BAD else Tone.PLAIN,
                    tag = if (!done && paid.isPositive) t(R.string.paid_amount, rs(paid)) else null,
                    tagTone = Tone.WARN,
                    onClick = { if (!done) go(Scr.S092, "m:${i.id}") },
                )
            }
        if (planned.isNotEmpty() && planned.none { b.paidOn(it).isPositive })
            block { LinkText(t(R.string.plan_again), { plan = true }) }
    }
    if (plan && k != null) {
        val event = b.ceremony(k.ceremonyId)?.date ?: b.wedding.startDate
        val f =
            rememberForm("plan") {
                mapOf("n" to "3") +
                    names.flatMapIndexed { i, s ->
                        listOf(
                            "t$i" to s,
                            "p$i" to listOf("30", "30", "40")[i],
                            "d$i" to
                                (listOf(b.today, event?.minusDays(30)?.let { maxOf(it, b.today) }, event)[i]?.toString()
                                    ?: ""),
                        )
                    }
            }
        val n = f.int("n") ?: 3
        val parts = (0 until n).map { f.bp("p$it") ?: 0 }
        val ok = parts.sum() == 10_000
        val amounts = if (ok) k.agreed.split(parts.map { it.toLong() }) else emptyList()
        Sheet(t(R.string.plan_instalments), { plan = false }, scroll = false) {
            SheetForm {
                for (i in 0 until n) Panel(padding = PaddingValues(12.dp)) {
                    f.Text("t$i", null)
                    Beside(align = Alignment.Top) {
                        f.NumberBox("p$i", t(R.string.share), Modifier.weight(1f), after = "%", decimal = true)
                        f.Date("d$i", t(R.string.due_date), Modifier.weight(1.4f), true)
                    }
                    amounts.getOrNull(i)?.let { Txt(rs(it), Wl.type.mono) }
                }
                Row {
                    LinkText(t(R.string.one_more), { f["n"] = (n + 1).toString() })
                    if (n > 1) LinkText(t(R.string.one_less), { f["n"] = (n - 1).toString() }, tone = Tone.SOFT)
                }
                if (!ok) Note(t(R.string.shares_must_be_100, pct(parts.sum())), Sym.Info, Tone.WARN)
                f.OtherIssues()
            }
            MainButton(
                t(R.string.save),
                {
                    m.send(f, { plan = false }) { w, op ->
                        m.ledger.saveMilestones(
                            w,
                            op,
                            k.id,
                            (0 until n).map {
                                Milestone(
                                    newId(),
                                    w,
                                    v.side,
                                    f["t$it"].trim(),
                                    amounts[it],
                                    f.date("d$it"),
                                    ceremonyId = k.ceremonyId,
                                )
                            },
                        )
                    }
                },
                icon = Sym.Check,
                kind = Kind.DARK,
                enabled = ok,
                busy = m.busy,
            )
        }
    }
}
