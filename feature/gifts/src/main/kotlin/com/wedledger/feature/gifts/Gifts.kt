package com.wedledger.feature.gifts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.Catalogue
import com.wedledger.core.data.newId
import com.wedledger.core.data.reading
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import com.wedledger.core.ui.Field.What.*

fun Screens.gifts() {
    contributions()
    screen(Scr.S221) { Board() }
    screen(Scr.S222) { Received(it) }
    screen(Scr.S223) { Given() }
    screen(Scr.S224) { GiftForm(it) }
    screen(Scr.S225) { GiftDetail(it) }
    screen(Scr.S226) { Envelopes() }
    screen(Scr.S227) { EnvelopeScan() }
    screen(Scr.S228) { Gallery() }
    screen(Scr.S229) { ReturnGifts() }
}

@Composable
internal fun GiftKind.label() =
    t(
        when (this) {
            GiftKind.CASH -> R.string.cash
            GiftKind.DIGITAL -> R.string.upi_or_bank
            GiftKind.PHYSICAL -> R.string.thing
            GiftKind.JEWELLERY -> R.string.jewellery
            GiftKind.VOUCHER -> R.string.voucher
        }
    )

private val GiftKind.icon
    get() =
        when (this) {
            GiftKind.CASH -> Sym.Payments
            GiftKind.DIGITAL -> Sym.AccountBalance
            GiftKind.PHYSICAL -> Sym.Redeem
            GiftKind.JEWELLERY -> Sym.Diamond
            GiftKind.VOUCHER -> Sym.CardGiftcard
        }
internal val Books.received
    get() = gifts.filter { it.direction == Direction.RECEIVED }
internal val Books.given
    get() = gifts.filter { it.direction == Direction.GIVEN }

@Composable
internal fun Mode.label() =
    t(
        when (this) {
            Mode.GROOM -> R.string.grooms_side_only
            Mode.BRIDE -> R.string.brides_side_only
            Mode.BOTH -> R.string.both_sides_together
            Mode.INDEPENDENT -> R.string.independent_wedding
        }
    )

@Composable
internal fun accounts(b: Books) =
    b.accounts
        .filter { !it.archived }
        .map { Option(it.id, it.name, it.last4.takeIf { x -> x.isNotBlank() }?.let { x -> "*$x" }) }

@Composable
internal fun GiftLine(b: Books, g: Gift, onClick: () -> Unit) =
    Line(
        g.person,
        listOfNotNull(
                g.kind.label(),
                g.item.ifBlank { null },
                g.envelopeNo.ifBlank { null }?.let { "#$it" },
                b.ceremony(g.ceremonyId)?.label() ?: g.occasion.ifBlank { null },
                dayMonth(g.date),
            )
            .joinToString(" · "),
        icon = g.kind.icon,
        iconTone = Tone.SOFT,
        value = g.value?.let { rs(it) },
        valueTone = if (g.kind.isMoney) Tone.PLAIN else Tone.SOFT,
        tag =
            if (g.value == null) t(R.string.value_unknown)
            else if (g.direction == Direction.RECEIVED && g.thankedOn == null) t(R.string.not_thanked_yet) else null,
        tagTone = if (g.value == null) Tone.SOFT else Tone.WARN,
        plainTag = true,
        onClick = onClick,
    )

@Composable
private fun Board() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S221)
    val inn = b.received
    val out = b.given
    val unknown = inn.count { !it.kind.isMoney && it.value == null }
    val thanks = inn.count { it.thankedOn == null }
    Page(Scr.S221, bottom = { MainButton(t(R.string.log_new_gift_entry), { go(Scr.S224) }, icon = Sym.Add) }) {
        block {
            Rows({
                Line(b.wedding.mode.label(), t(R.string.active_ledger_mode), arrow = true, onClick = { go(Scr.S290) })
            })
        }
        block {
            Figure(
                t(R.string.gifts_received_separate_from_expenses),
                rs(b.giftMoney),
                t(R.string.gifts_board_note, inn.count { it.kind.isMoney }, inn.count { !it.kind.isMoney }),
            )
        }
        block {
            Beside(gap = 12.dp, align = Alignment.Top) {
                Panel(Modifier.weight(1f), { go(Scr.S223) }) {
                    Caps(t(R.string.gifts_given))
                    Txt(rs(out.sumMoney { it.value ?: Money.ZERO }), Wl.type.headlineS)
                }
                Panel(Modifier.weight(1f), { go(Scr.S222, "unknown") }) {
                    Caps(t(R.string.value_unknown))
                    Txt(t(R.string.items_n, unknown), Wl.type.headlineS)
                }
            }
        }
        if (thanks > 0)
            block {
                Note(
                    t(R.string.not_thanked_n, thanks),
                    Sym.Favorite,
                    Tone.INFO,
                    action = { SmallButton(t(R.string.open), { go(Scr.S222, "thanks") }) },
                )
            }
        block {
            Rows(
                *listOf(
                        Triple(Sym.Redeem, R.string.gifts_received_register, Scr.S222),
                        Triple(Sym.CardGiftcard, R.string.gifts_given_and_return_gifts, Scr.S223),
                        Triple(Sym.Payments, R.string.cash_gift_recording, Scr.S226),
                        Triple(Sym.DocumentScanner, R.string.gift_envelope_ocr_scan, Scr.S227),
                        Triple(Sym.PhotoLibrary, R.string.physical_gift_gallery, Scr.S228),
                        Triple(Sym.Inventory2, R.string.return_gift_planning, Scr.S229),
                        Triple(Sym.Diversity3, R.string.family_contribution_dashboard, Scr.S230),
                    )
                    .map { (i, n, to) ->
                        @Composable { Line(t(n), icon = i, iconTone = Tone.SOFT, arrow = true, onClick = { go(to) }) }
                    }
                    .toTypedArray()
            )
        }
    }
}

/** [arg]: which part of the register to begin with: unknown, thanks. */
@Composable
private fun Received(arg: String?) {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S222)
    val f = rememberForm("gifts$arg") { mapOf("s" to (arg ?: "all")) }
    val q = f["q"].trim()
    val all = b.received
    val l =
        all.filter { g ->
                when (f["s"]) {
                    "money" -> g.kind.isMoney
                    "things" -> !g.kind.isMoney
                    "unknown" -> g.value == null
                    "thanks" -> g.thankedOn == null
                    else -> true
                } && (q.isEmpty() || listOf(g.person, g.item, g.envelopeNo).any { it.contains(q, true) })
            }
            .sortedByDescending { it.date }
    Page(
        Scr.S222,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.quick_envelopes), { go(Scr.S226) }, it, Sym.Payments, Kind.OUTLINE) },
                { MainButton(t(R.string.add_gift), { go(Scr.S224) }, it, Sym.Add) },
            )
        },
    ) {
        block {
            Heading(
                t(R.string.gifts_received),
                note = t(R.string.gifts_register_note, all.size, rs(b.giftMoney)),
                small = true,
            )
        }
        block(gap = 12) { f.Text("q", null, hint = t(R.string.search_gifts), last = true) }
        block {
            Chips {
                listOf(
                        "all" to R.string.all,
                        "money" to R.string.money,
                        "things" to R.string.things,
                        "unknown" to R.string.value_unknown,
                        "thanks" to R.string.not_thanked_yet,
                    )
                    .forEach { (k, n) -> Chip(t(n), f["s"] == k, { f["s"] = k }) }
            }
        }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.Redeem,
                    t(if (all.isEmpty()) R.string.no_gifts else R.string.no_matches),
                    t(R.string.no_gifts_note),
                    actionIcon = null,
                )
            }
        else rows(l, { it.id }) { g -> GiftLine(b, g) { go(Scr.S225, g.id) } }
    }
}

@Composable
private fun Given() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S223)
    val l = b.given.sortedByDescending { it.date }
    val bought = l.filter { it.expenseId != null }
    val cash = l.filter { it.expenseId == null && it.kind.isMoney }
    Page(
        Scr.S223,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.return_gifts), { go(Scr.S229) }, it, Sym.Inventory2, Kind.OUTLINE) },
                { MainButton(t(R.string.add_gift), { go(Scr.S224, "given") }, it, Sym.Add) },
            )
        },
    ) {
        block {
            Figure(
                t(R.string.purchased_and_presented_gifts),
                rs(l.sumMoney { it.value ?: Money.ZERO }),
                t(R.string.given_note),
            )
        }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.CardGiftcard,
                    t(R.string.nothing_given_yet),
                    t(R.string.nothing_given_note),
                    actionIcon = null,
                )
            }
        else {
            rows(l, { it.id }) { g ->
                val e = b.expense(g.expenseId)
                Line(
                    g.item.ifBlank { g.person },
                    listOfNotNull(
                            g.person.takeIf { g.item.isNotBlank() },
                            e?.let { t(R.string.linked_to_bill, it.invoiceNo.ifBlank { it.title }) },
                            dayMonth(g.date),
                        )
                        .joinToString(" · "),
                    value = g.value?.let { rs(it) } ?: "—",
                    tag = if (e != null) t(R.string.already_an_expense) else null,
                    plainTag = true,
                    onClick = { go(Scr.S225, g.id) },
                )
            }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.bought_with_a_bill),
                            t(R.string.counted_in_the_bill),
                            plainSub = true,
                            value = rs(bought.sumMoney { it.value ?: Money.ZERO }),
                        )
                    },
                    { Line(t(R.string.given_as_money), value = rs(cash.sumMoney { it.value ?: Money.ZERO })) },
                )
            }
        }
    }
}

/** [arg]: given for a gift the family gives, h: a family, g: a gift to change, s: what was read from an envelope. */
@Composable
private fun GiftForm(arg: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S224)
    val gu = guests() ?: return Loading(Scr.S224)
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val old = arg?.takeIf { it.startsWith("g:") }?.let { x -> b.gifts.find { it.id == x.drop(2) } }
    val scan = arg?.takeIf { it.startsWith("s:") }?.let { papers()?.scan(it.drop(2)) }
    val read = remember(scan?.fields) { scan?.reading?.found.orEmpty().associate { it.key to it.value } }
    val h = gu.household(arg?.takeIf { it.startsWith("h:") }?.drop(2))
    val cash = b.accounts.firstOrNull { it.kind == AccountKind.CASH && !it.archived }?.id ?: b.defaultPayer().drop(2)
    val f =
        rememberForm(arg) {
            mapOf(
                "id" to (old?.id ?: newId()),
                "way" to (old?.direction ?: if (arg == "given") Direction.GIVEN else Direction.RECEIVED).name,
                "kind" to (old?.kind ?: GiftKind.CASH).name,
                "person" to (old?.person ?: h?.name ?: read["person"] ?: ""),
                "h" to (old?.householdId ?: h?.id ?: ""),
                "value" to (if (old != null) Form.text(old.value) else read["amount"] ?: ""),
                "item" to (old?.item ?: ""),
                "weight" to (old?.weightMg?.let { Qty(it).inUnitsOf(1_000).toPlainString() } ?: ""),
                "account" to (old?.accountId ?: if (old == null) cash else ""),
                "date" to (old?.date ?: b.today).toString(),
                "no" to (old?.envelopeNo ?: ""),
                "ceremony" to (old?.ceremonyId ?: ""),
                "side" to (old?.side ?: h?.side ?: b.wedding.mode.defaultSide).name,
                "bill" to (old?.expenseId ?: ""),
                "note" to (old?.note ?: read["note"] ?: ""),
            )
        }
    val given = f["way"] == Direction.GIVEN.name
    val kind = f.enum("kind", GiftKind.CASH)
    val anonymous = t(R.string.anonymous_guest)
    var more by rememberSaveable { mutableStateOf(old != null) }
    fun send() {
        val v = f.or("value")?.let { f.money("value") }
        val mg =
            f.or("weight")?.let {
                f.number("weight")?.let { w -> runCatching { w.movePointRight(3).longValueExact() }.getOrNull() }
            }
        f.issues =
            listOfNotNull(
                if (f["value"].isNotBlank() && v == null) Issue(Problem.NOT_A_NUMBER, "amount") else null,
                if (kind.isMoney && f["value"].isBlank()) Issue(Problem.REQUIRED, "amount") else null,
                if (f["weight"].isNotBlank() && mg == null) Issue(Problem.NOT_A_NUMBER, "weight") else null,
            )
        if (f.issues.isNotEmpty()) return
        m.send(
            f,
            { x ->
                shell.say(saved)
                if (old == null) go.instead(Scr.S225, x) else go.back()
            },
        ) { w, op ->
            val g =
                (old ?: Gift(f["id"], w, b.wedding.mode.defaultSide, Direction.RECEIVED, kind, "", date = b.today))
                    .copy(
                        side = f.enum("side", b.wedding.mode.defaultSide),
                        direction = f.enum("way", Direction.RECEIVED),
                        kind = kind,
                        person = f["person"].trim().ifBlank { if (given) "" else anonymous },
                        householdId = f.or("h"),
                        ceremonyId = f.or("ceremony"),
                        item = f["item"].trim(),
                        value = v,
                        weightMg = mg,
                        accountId = f.or("account").takeIf { kind.isMoney && f.or("bill") == null },
                        date = f.date("date") ?: b.today,
                        envelopeNo = f["no"].trim(),
                        expenseId = f.or("bill"),
                        note = f["note"].trim(),
                    )
            m.ledger.saveGift(w, op, g, scan?.id)
        }
    }
    Page(
        Scr.S224,
        bottom = { MainButton(t(R.string.save_gift_to_register), { send() }, icon = Sym.Check, busy = m.busy) },
    ) {
        block {
            Heading(
                t(if (old == null) R.string.add_gift else R.string.edit),
                note = t(R.string.add_gift_note),
                small = true,
            )
        }
        block { ClosedNote() }
        if (scan != null) block { Note(t(R.string.read_from_envelope), Sym.DocumentScanner, Tone.WARN) }
        block {
            Panel(gap = 12.dp) {
                Chips {
                    Chip(t(R.string.received), !given, { f["way"] = Direction.RECEIVED.name })
                    Chip(t(R.string.given), given, { f["way"] = Direction.GIVEN.name })
                }
                f.Pick(
                    "kind",
                    t(R.string.gift_type),
                    GiftKind.entries.map { Option(it.name, it.label(), icon = it.icon) },
                )
                f.Pick(
                    "h",
                    t(if (given) R.string.for_whom else R.string.from_which_family),
                    gu.households.map { Option(it.id, it.name, it.city) },
                    none = t(R.string.not_on_the_list),
                ) { id ->
                    gu.household(id)?.let {
                        f["person"] = it.name
                        f["side"] = it.side.name
                    }
                }
                f.Text(
                    "person",
                    t(R.string.donor_or_recipient),
                    hint = if (given) "" else anonymous,
                    caps = KeyboardCapitalization.Words,
                )
                f.issue("person")?.let {}
                if (!kind.isMoney) f.Text("item", t(R.string.what_is_it), hint = t(R.string.gift_hint))
                f.MoneyBox(
                    "value",
                    t(if (kind.isMoney) R.string.amount else R.string.value_if_known),
                    hint = if (kind.isMoney) "0" else t(R.string.not_known),
                )
                f.issue("amount")?.let { Note(it.sentence(), Sym.Error, Tone.BAD) }
                if (kind == GiftKind.JEWELLERY) f.NumberBox("weight", t(R.string.weight), after = "g", decimal = true)
                if (kind.isMoney && f.or("bill") == null)
                    f.Pick(
                        "account",
                        t(if (given) R.string.taken_from else R.string.put_into),
                        accounts(b),
                        none = t(R.string.kept_apart),
                    )
            }
        }
        if (given)
            block {
                Panel(gap = 12.dp) {
                    f.Pick(
                        "bill",
                        t(R.string.bought_with_which_bill),
                        b.expenses
                            .filter {
                                b.rootOf(it.categoryId)?.id in
                                    listOf("gifts", "jewellery", "attire", "ceremony").map { k ->
                                        Catalogue.categoryId(b.wedding.id, k)
                                    }
                            }
                            .map { Option(it.id, it.title, rs(b.net(it)) + " · " + dayMonth(it.date)) },
                        none = t(R.string.no_bill),
                    )
                    Txt(t(R.string.linked_never_twice), Wl.type.label, Wl.color.soft)
                }
            }
        block {
            if (!more) LinkText(t(R.string.more_details), { more = true })
            else
                Panel(gap = 12.dp) {
                    Beside(align = Alignment.Top) {
                        f.Date("date", t(R.string.date), Modifier.weight(1f))
                        f.Text("no", t(R.string.envelope_number), Modifier.weight(1f), hint = "E-048")
                    }
                    f.Pick(
                        "ceremony",
                        t(R.string.ceremony),
                        b.ceremonies.map { Option(it.id, it.label()) },
                        none = t(R.string.whole_wedding),
                    )
                    if (b.wedding.mode == Mode.BOTH)
                        f.Pick(
                            "side",
                            t(R.string.whose_guest),
                            listOf(Side.SHARED, Side.GROOM, Side.BRIDE).map { Option(it.name, it.label()) },
                        )
                    f.Text("note", t(R.string.note), hint = t(R.string.blessing_or_message), lines = 2, last = true)
                }
        }
        block { f.OtherIssues("person", "amount", "weight", "account") }
        f.issue("person")?.let { x -> block { Note(x.sentence(), Sym.Error, Tone.BAD) } }
    }
}

/** Notes that were counted, one kind on each line: n500=12. */
internal fun countedNotes(text: String?): Map<String, String> =
    text
        .orEmpty()
        .lines()
        .filter { '=' in it }
        .associate { it.substringBefore('=').trim() to it.substringAfter('=').trim() }
        .filterValues { it.isNotEmpty() }

@Composable
private fun GiftDetail(id: String?) {
    val go = LocalGo.current
    val m = model()
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S225)
    val gu = guests()
    val g =
        b.gifts.find { it.id == id }
            ?: b.received.firstOrNull()
            ?: return Page(Scr.S225) {
                block {
                    Empty(Sym.Redeem, t(R.string.no_gifts), t(R.string.no_gifts_note), t(R.string.add_gift)) {
                        go(Scr.S224)
                    }
                }
            }
    val inn = g.direction == Direction.RECEIVED
    val h = gu?.household(g.householdId)
    val docs = papers()?.of("gift", g.id).orEmpty()
    val add = a.pickPhotos("gift", g.id)
    var undo by rememberSaveable { mutableStateOf(false) }
    val text = t(R.string.thanks_gift_text, g.person, b.wedding.title)
    var ret by rememberSaveable { mutableStateOf(false) }
    Page(
        Scr.S225,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.edit), { go(Scr.S224, "g:${g.id}") }, it, Sym.Edit, Kind.OUTLINE) },
                {
                    MainButton(
                        t(if (g.thankedOn == null) R.string.say_thanks else R.string.thanked),
                        {
                            if (h != null && h.phone.isNotBlank()) a.whatsApp(h.phone, text) else a.share(text)
                            m.send { w, op -> m.ledger.saveGift(w, op, g.copy(thankedOn = b.today)) }
                        },
                        it,
                        Sym.Favorite,
                        enabled = inn && g.thankedOn == null,
                    )
                },
            )
        },
    ) {
        block {
            Figure(
                listOfNotNull(
                        t(if (inn) R.string.gift_received else R.string.gift_given),
                        g.envelopeNo.ifBlank { null }?.let { "#$it" },
                    )
                    .joinToString(" · "),
                g.value?.let { rs(it) } ?: g.item.ifBlank { t(R.string.value_unknown) },
                listOfNotNull(g.person, g.kind.label(), t(R.string.not_in_expenses).takeIf { g.expenseId == null })
                    .joinToString(" · "),
            )
        }
        if (docs.isNotEmpty())
            block {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    docs.take(3).forEach { d ->
                        Panel(Modifier.weight(1f), { go(Scr.S279, d.id) }, padding = PaddingValues(4.dp)) {
                            a.Thumbnail(d, Modifier.fillMaxWidth().aspectRatio(1f))
                        }
                    }
                }
            }
        block {
            Rows(
                { Fact(t(R.string.date), day(g.date), mono = false) },
                if (g.item.isNotBlank()) ({ Fact(t(R.string.what_is_it), g.item, mono = false) }) else null,
                g.weightMg?.let { w ->
                    { Fact(t(R.string.weight), Format.qty(Qty(w), Dimension.WEIGHT, LocalLang.current)) }
                },
                h?.let { x -> { Fact(t(R.string.family), x.name, mono = false, onClick = { go(Scr.S144, x.id) }) } },
                g.ceremonyId?.let { c -> { Fact(t(R.string.ceremony), b.ceremony(c).label(), mono = false) } },
                { Fact(t(R.string.ledger_side), g.side.label(), mono = false) },
                if (g.kind.isMoney)
                    ({
                        Fact(
                            t(if (inn) R.string.put_into else R.string.taken_from),
                            b.account(g.accountId)?.name ?: t(R.string.kept_apart),
                            mono = false,
                        )
                    })
                else null,
                b.expense(g.expenseId)?.let { e ->
                    { Fact(t(R.string.bill), e.title, mono = false, onClick = { go(Scr.S082, e.id) }) }
                },
                if (inn)
                    ({
                        Fact(
                            t(R.string.thank_you_note),
                            g.thankedOn?.let { day(it) } ?: t(R.string.not_yet),
                            if (g.thankedOn == null) Tone.WARN else Tone.GOOD,
                            mono = false,
                        )
                    })
                else null,
                if (inn)
                    ({
                        Fact(
                            t(R.string.return_gift),
                            g.returnGift.ifBlank { t(R.string.none) } + if (g.returnGivenOn != null) " ✓" else "",
                            mono = false,
                            onClick = { ret = true },
                        )
                    })
                else null,
            )
        }
        if (g.note.isNotBlank()) block { Panel { Txt(g.note) } }
        block {
            Rows(
                {
                    Line(
                        t(R.string.add_a_photo),
                        icon = Sym.PhotoCamera,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = add,
                    )
                },
                {
                    Line(
                        t(R.string.take_entry_back),
                        icon = Sym.Undo,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { undo = true },
                    )
                },
            )
        }
        block { m.Refusal() }
    }
    if (undo) {
        val f = rememberForm("undo${g.id}") { emptyMap() }
        Sheet(t(R.string.take_entry_back), { undo = false }) {
            Txt(t(R.string.take_entry_back_note), Wl.type.body, Wl.color.soft)
            f.Text("reason", t(R.string.why_changed), last = true)
            f.OtherIssues("reason")
            MainButton(
                t(R.string.take_back),
                {
                    m.send(
                        f,
                        {
                            undo = false
                            go.back()
                        },
                    ) { w, op ->
                        m.ledger.reverseGift(w, op, g.id, f["reason"].trim())
                    }
                },
                icon = Sym.Undo,
                kind = Kind.DANGER,
                busy = m.busy,
            )
        }
    }
    if (ret) {
        val f =
            rememberForm("ret${g.id}") {
                mapOf("what" to g.returnGift, "done" to if (g.returnGivenOn != null) "1" else "0")
            }
        Sheet(t(R.string.return_gift), { ret = false }) {
            f.Text("what", t(R.string.what_is_it), last = true)
            f.Toggle("done", t(R.string.handed_over))
            MainButton(
                t(R.string.save),
                {
                    m.send(f, { ret = false }) { w, op ->
                        m.ledger.saveGift(
                            w,
                            op,
                            g.copy(
                                returnGift = f["what"].trim(),
                                returnGivenOn = if (f.flag("done")) g.returnGivenOn ?: b.today else null,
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

private val NOTES = listOf(500, 200, 100, 50, 20, 10)

/** Entering envelopes one after another at the reception, and counting the notes against what was written down. */
@Composable
private fun Envelopes() {
    val m = model()
    val b = books() ?: return Loading(Scr.S226)
    val p = papers()
    val l = b.received.filter { it.kind == GiftKind.CASH }
    val sum = l.sumMoney { it.value ?: Money.ZERO }
    var round by rememberSaveable { mutableIntStateOf(0) }
    val shell = LocalShell.current
    val saved = t(R.string.envelope_saved)
    val cash = b.accounts.firstOrNull { it.kind == AccountKind.CASH && !it.archived }?.id.orEmpty()
    val anonymous = t(R.string.anonymous_guest)
    var account by rememberSaveable { mutableStateOf(cash) }
    val f =
        rememberForm("env$round") { mapOf("id" to newId(), "no" to "E-%03d".format(java.util.Locale.ROOT, l.size + 1)) }
    val c = rememberForm("notes") { countedNotes(p?.setting("gift.count")) }
    val counted = NOTES.sumOf { it.toLong() * (c.int("n$it") ?: 0) } + (c.int("coins") ?: 0)
    val diff = Money.rupees(counted) - sum
    val go = LocalGo.current
    fun send() {
        val v = f.money("amount")
        if (v == null) {
            f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount"))
            return
        }
        m.send(
            f,
            {
                shell.say(saved)
                round++
            },
        ) { w, op ->
            m.ledger.saveGift(
                w,
                op,
                Gift(
                    f["id"],
                    w,
                    b.wedding.mode.defaultSide,
                    Direction.RECEIVED,
                    GiftKind.CASH,
                    f["person"].trim().ifBlank { anonymous },
                    value = v,
                    accountId = account.ifBlank { null },
                    date = b.today,
                    envelopeNo = f["no"].trim(),
                ),
            )
        }
    }
    Page(Scr.S226, bottom = { MainButton(t(R.string.save_and_next), { send() }, icon = Sym.Check, busy = m.busy) }) {
        block { Figure(t(R.string.cash_and_shagun_envelope_counter), rs(sum), t(R.string.envelopes_note, l.size)) }
        block { ClosedNote() }
        block { f.Amount("amount", t(R.string.this_envelope), listOf(1_100, 2_100, 5_100)) }
        block {
            Panel(gap = 12.dp) {
                f.Text("person", t(R.string.name), hint = anonymous, caps = KeyboardCapitalization.Words, last = true)
                Beside(align = Alignment.Top) {
                    f.Text("no", t(R.string.envelope_number), Modifier.weight(1f))
                    val x = rememberForm("acc") { mapOf("a" to account) }
                    x.Pick(
                        "a",
                        t(R.string.put_into),
                        accounts(b),
                        Modifier.weight(1.4f),
                        none = t(R.string.kept_apart),
                    ) {
                        account = it
                    }
                    if (x["a"].isBlank()) account = ""
                }
                f.OtherIssues("person", "no")
            }
        }
        if (l.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.last_envelopes)) }
            rows(l.sortedByDescending { it.at }.take(5), { it.id }) { g ->
                Line(
                    g.person,
                    listOf(g.envelopeNo, dayMonth(g.date)).filter { it.isNotBlank() }.joinToString(" · "),
                    value = rs(g.value),
                    onClick = { go(Scr.S225, g.id) },
                )
            }
        }
        block(gap = 8) { SectionTitle(t(R.string.count_the_notes)) }
        block {
            Panel(gap = 12.dp) {
                NOTES.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { n -> c.NumberBox("n$n", "₹$n", Modifier.weight(1f)) }
                    }
                }
                c.NumberBox("coins", t(R.string.coins_in_rupees), last = true)
                Fact(t(R.string.counted), rs(Money.rupees(counted)))
                if (counted > 0)
                    Note(
                        if (diff.isZero) t(R.string.count_matches)
                        else
                            t(
                                if (diff.isNegative) R.string.count_less else R.string.count_more,
                                rs(if (diff.isNegative) -diff else diff),
                            ),
                        if (diff.isZero) Sym.CheckCircle else Sym.Warning,
                        if (diff.isZero) Tone.GOOD else Tone.WARN,
                    )
                if (c.isTouched)
                    SmallButton(
                        t(R.string.remember_this),
                        {
                            m.send(c) { w, op ->
                                m.registry.save(
                                    w,
                                    op,
                                    Setting(
                                        w,
                                        "gift.count",
                                        (NOTES.map { "n$it" } + "coins").joinToString("\n") { k -> "$k=${c[k]}" },
                                    ),
                                )
                            }
                        },
                    )
            }
        }
    }
}

@Composable
private fun EnvelopeScan() {
    val go = LocalGo.current
    val l = papers()?.scans.orEmpty().filter { it.kind == ScanKind.GIFT_ENVELOPE && it.status != ScanStatus.DISCARDED }
    Page(
        Scr.S227,
        bottom = {
            ButtonPair(
                {
                    MainButton(
                        t(R.string.choose_photos),
                        { go(Scr.S306, "envelope") },
                        it,
                        Sym.PhotoLibrary,
                        Kind.OUTLINE,
                    )
                },
                { MainButton(t(R.string.photograph), { go(Scr.S302, "envelope") }, it, Sym.CenterFocusStrong) },
            )
        },
    ) {
        block { Heading(t(R.string.gift_envelope_scan), note = t(R.string.envelope_scan_note), small = true) }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.DocumentScanner,
                    t(R.string.no_envelopes),
                    t(R.string.no_envelopes_note),
                    t(R.string.type_instead),
                    Sym.EditNote,
                ) {
                    go(Scr.S226)
                }
            }
        else
            rows(l, { it.id }) { s ->
                val x = s.reading.found.associate { it.key to it.value }
                val done = s.status == ScanStatus.POSTED
                Line(
                    x["person"] ?: t(R.string.name_not_readable),
                    listOfNotNull(x["place"], x["amount"]?.let { a -> t(R.string.amount) + " ₹" + a }, x["note"])
                        .joinToString(" · "),
                    plainSub = true,
                    tag = t(if (done) R.string.posted else R.string.please_check),
                    tagTone = if (done) Tone.GOOD else Tone.WARN,
                    onClick = { if (done) go(Scr.S225, s.resultId) else go(Scr.S224, "s:${s.id}") },
                )
            }
    }
}

@Composable
private fun Gallery() {
    val go = LocalGo.current
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S228)
    val p = papers()
    val l = b.received.filter { !it.kind.isMoney }.sortedByDescending { it.date }
    fun photo(g: Gift) = p?.of("gift", g.id)?.firstOrNull { it.mime.startsWith("image/") }
    Page(Scr.S228, bottom = { MainButton(t(R.string.add_gift), { go(Scr.S224) }, icon = Sym.Add) }) {
        block {
            Heading(
                t(R.string.physical_gift_gallery),
                note = t(R.string.gallery_note, l.size, l.count { photo(it) != null }),
                small = true,
            )
        }
        if (l.isEmpty())
            block { Empty(Sym.PhotoLibrary, t(R.string.no_things), t(R.string.no_things_note), actionIcon = null) }
        else
            cards(l.chunked(2), { it.first().id }) { row ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    row.forEach { g ->
                        val d = photo(g)
                        Panel(Modifier.weight(1f), { go(Scr.S225, g.id) }, padding = PaddingValues(8.dp)) {
                            Box(
                                Modifier.fillMaxWidth().aspectRatio(1.3f).background(Wl.color.low, Radius.tile),
                                Alignment.Center,
                            ) {
                                if (d != null) a.Thumbnail(d, Modifier.fillMaxSize())
                                else Icon(g.kind.icon, 28.dp, Wl.color.soft)
                            }
                            Txt(g.item.ifBlank { g.kind.label() }, Wl.type.labelL, maxLines = 2)
                            Small(
                                listOf(g.person, g.value?.let { rs(it) } ?: t(R.string.value_unknown))
                                    .joinToString(" · "),
                                maxLines = 3,
                            )
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
    }
}

private val FAVOURS =
    ListSpec(
        "favours",
        R.string.return_gift,
        listOf(
            field(TITLE, R.string.what_is_it, true),
            field(COUNT, R.string.how_many, true),
            field(TARGET, R.string.handed_out),
            field(AMOUNT, R.string.cost_of_all),
            field(DETAIL, R.string.note),
            field(VENDOR, R.string.vendor),
        ),
        category = "gifts",
    )

@Composable
private fun ReturnGifts() {
    val m = model()
    val g = guests()
    RegisterPage(
        Scr.S229,
        FAVOURS,
        t(R.string.return_gifts),
        t(R.string.favours_empty),
        Sym.CardGiftcard,
        title = t(R.string.return_gift_planning),
        head = { l ->
            Head(
                "",
                null,
                t(R.string.favours_note, l.sumOf { it.count ?: 0 }, l.sumOf { it.target ?: 0 }, g?.attending ?: 0),
            )
        },
        value = { x -> t(R.string.left_n, ((x.count ?: 0) - (x.target ?: 0)).coerceAtLeast(0)) },
        without = setOf(COUNT),
        after = { l ->
            val open = l.filter { (it.target ?: 0) < (it.count ?: 0) }
            if (open.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.hand_out)) }
                rows(open, { "o" + it.id }) { x ->
                    fun more(n: Int) = m.send { w, op ->
                        m.registry.save(w, op, x.copy(target = ((x.target ?: 0) + n).coerceIn(0, x.count ?: 0)))
                    }
                    Line(
                        x.title,
                        t(R.string.handed_out_of, x.target ?: 0, x.count ?: 0),
                        trailing = {
                            SmallButton("+1", { more(1) }, kind = Kind.OUTLINE)
                            SmallButton("+10", { more(10) }, kind = Kind.OUTLINE)
                        },
                    )
                }
                block { m.Refusal() }
            }
        },
    )
}
