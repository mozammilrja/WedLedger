package com.wedledger.feature.gifts

import androidx.compose.foundation.layout.*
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
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*

internal fun Screens.contributions() {
    screen(Scr.S230) { Pool() }
    screen(Scr.S231) { Pledge(it) }
    screen(Scr.S232) { Receive(it) }
    screen(Scr.S233) { ContributionHistory(it) }
    screen(Scr.S234) { Shared() }
    screen(Scr.S235) { Settlement() }
}

@Composable
private fun Pool() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S230)
    val l = b.contributions.filter { !it.contribution.cancelled }
    val pledged = l.sumMoney { it.contribution.pledged }
    Page(
        Scr.S230,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.add_promise), { go(Scr.S231) }, it, Sym.BookmarkAdded, Kind.OUTLINE) },
                {
                    MainButton(t(R.string.money_received), { go(Scr.S232) }, it, Sym.Payments, enabled = l.isNotEmpty())
                },
            )
        },
    ) {
        block {
            Figure(t(R.string.received_voluntary_contributions), rs(b.contributed), t(R.string.contributions_note)) {
                Meter((b.contributed.basisPointsOf(pledged) ?: 0) / 10_000f to Tone.GOOD)
            }
        }
        block {
            Beside(gap = 12.dp, align = Alignment.Top) {
                Panel(Modifier.weight(1f)) {
                    Caps(t(R.string.committed))
                    Txt(rs(pledged), Wl.type.headlineS)
                }
                Panel(Modifier.weight(1f)) {
                    Caps(t(R.string.pending))
                    Txt(
                        rs(b.pledgedOpen),
                        Wl.type.headlineS,
                        if (b.pledgedOpen.isPositive) Wl.color.warn else Wl.color.good,
                    )
                }
            }
        }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.Diversity3,
                    t(R.string.no_contributions),
                    t(R.string.no_contributions_note),
                    actionIcon = null,
                )
            }
        else rows(l, { it.contribution.id }) { x -> ContributionRow(b, x) { go(Scr.S233, x.contribution.id) } }
        block {
            Rows(
                { Line(t(R.string.contribution_history), arrow = true, onClick = { go(Scr.S233) }) },
                { Line(t(R.string.shared_expense_allocation), arrow = true, onClick = { go(Scr.S234) }) },
                { Line(t(R.string.family_settlement), arrow = true, onClick = { go(Scr.S235) }) },
            )
        }
    }
}

@Composable
private fun ContributionRow(b: Books, x: com.wedledger.core.finance.ContributionLine, onClick: () -> Unit) {
    val c = x.contribution
    val late = x.open.isPositive && c.dueOn?.let { it < b.today } == true
    Line(
        c.name,
        listOfNotNull(
                if (b.wedding.mode == Mode.BOTH) c.side.label() else null,
                t(R.string.promised_amount, rs(c.pledged)),
                c.dueOn?.takeIf { x.open.isPositive }?.let { t(R.string.due_on, dayMonth(it)) },
            )
            .joinToString(" · "),
        value = rs(x.received),
        valueTone = if (x.open.isZero) Tone.GOOD else Tone.PLAIN,
        tag =
            if (c.cancelled) t(R.string.cancelled)
            else if (x.open.isZero) t(R.string.complete) else t(R.string.open_amount, rs(x.open)),
        tagTone = if (c.cancelled) Tone.SOFT else if (x.open.isZero) Tone.GOOD else if (late) Tone.BAD else Tone.WARN,
        plainTag = true,
        soft = c.cancelled,
        onClick = onClick,
    )
}

/** A promise is only a promise: it changes no balance. [arg]: the one to change. */
@Composable
private fun Pledge(arg: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S231)
    val old = b.contributions.find { it.contribution.id == arg }?.contribution
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val f =
        rememberForm(arg) {
            mapOf(
                "id" to (old?.id ?: newId()),
                "name" to (old?.name ?: ""),
                "member" to (old?.memberId ?: ""),
                "side" to (old?.side ?: b.wedding.mode.defaultSide).name,
                "amount" to Form.text(old?.pledged),
                "due" to (old?.dueOn?.toString() ?: ""),
                "for" to (old?.purpose ?: ""),
                "note" to (old?.note ?: ""),
            )
        }
    Page(
        Scr.S231,
        bottom = {
            MainButton(
                t(R.string.save_commitment_pledge),
                {
                    val v = f.money("amount")
                    if (v == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount"))
                    else
                        m.send(
                            f,
                            { x ->
                                shell.say(saved)
                                go.instead(Scr.S233, x)
                            },
                        ) { w, op ->
                            val c =
                                (old
                                        ?: Contribution(
                                            f["id"],
                                            w,
                                            b.wedding.mode.defaultSide,
                                            "",
                                            pledged = v,
                                            pledgedOn = b.today,
                                        ))
                                    .copy(
                                        name = f["name"].trim(),
                                        memberId = f.or("member"),
                                        side = f.enum("side", b.wedding.mode.defaultSide),
                                        pledged = v,
                                        dueOn = f.date("due"),
                                        purpose = f["for"].trim(),
                                        note = f["note"].trim(),
                                    )
                            if (old == null) m.ledger.pledge(w, op, c) else m.ledger.changePledge(w, op, c)
                        }
                },
                icon = Sym.BookmarkAdded,
                busy = m.busy,
            )
        },
    ) {
        block {
            Heading(
                t(R.string.add_contribution_commitment),
                note = t(R.string.voluntary_pledges_only_not_counted_as_received_cash_until_paid),
                small = true,
            )
        }
        block { ClosedNote() }
        block {
            Panel(gap = 12.dp) {
                if (b.members.isNotEmpty())
                    f.Pick(
                        "member",
                        t(R.string.family_member),
                        b.members.filter { !it.archived }.map { Option(it.id, it.name, it.relation) },
                        none = t(R.string.not_on_the_list),
                    ) { id ->
                        b.member(id)?.let {
                            f["name"] = it.name
                            f["side"] = it.side.name
                        }
                    }
                f.Text(
                    "name",
                    t(R.string.contributor),
                    hint = t(R.string.contributor_hint),
                    caps = KeyboardCapitalization.Words,
                )
                f.MoneyBox("amount", t(R.string.committed_amount))
                f.Date("due", t(R.string.target_date), optional = true)
                if (b.wedding.mode == Mode.BOTH)
                    f.Pick(
                        "side",
                        t(R.string.from_which_side),
                        listOf(Side.SHARED, Side.GROOM, Side.BRIDE).map { Option(it.name, it.label()) },
                    )
                f.Text("for", t(R.string.meant_for), hint = t(R.string.optional))
                f.Text("note", t(R.string.note), hint = t(R.string.optional), last = true)
                f.OtherIssues("name", "amount", "due")
            }
        }
        block { Note(t(R.string.contribution_is_voluntary), Sym.Favorite, Tone.INFO) }
    }
}

@Composable
private fun Receive(arg: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S232)
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val open = b.contributions.filter { !it.contribution.cancelled }
    val first = open.find { it.contribution.id == arg } ?: open.firstOrNull { it.open.isPositive }
    val f =
        rememberForm(arg) {
            mapOf(
                "id" to newId(),
                "c" to (first?.contribution?.id ?: ""),
                "amount" to Form.text(first?.open?.takeIf { it.isPositive }),
                "account" to b.defaultPayer().drop(2),
                "method" to Method.BANK.name,
                "date" to b.today.toString(),
            )
        }
    val c = open.find { it.contribution.id == f["c"] }
    val v = f.money("amount")
    val after = if (c != null && v != null) (c.open - v).orZeroIfNegative() else null
    if (open.isEmpty())
        return Page(Scr.S232) {
            block {
                Empty(
                    Sym.Diversity3,
                    t(R.string.no_contributions),
                    t(R.string.no_contributions_note),
                    t(R.string.add_promise),
                ) {
                    go(Scr.S231)
                }
            }
        }
    Page(
        Scr.S232,
        bottom = {
            MainButton(
                t(R.string.record_receipt),
                {
                    if (v == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount"))
                    else
                        m.send(
                            f,
                            {
                                shell.say(saved)
                                go.instead(Scr.S233, f["c"])
                            },
                        ) { w, op ->
                            m.ledger.receiveContribution(
                                w,
                                op,
                                ContributionReceipt(
                                    f["id"],
                                    w,
                                    f["c"],
                                    v,
                                    f.date("date") ?: b.today,
                                    f["account"],
                                    f.enum("method", Method.BANK),
                                    f["ref"].trim(),
                                ),
                            )
                        }
                },
                icon = Sym.Check,
                busy = m.busy,
            )
        },
    ) {
        block { ClosedNote() }
        block {
            f.Amount(
                "amount",
                t(R.string.partial_contribution_receipt),
                note = c?.let { t(R.string.promised_and_received, rs(it.contribution.pledged), rs(it.received)) },
            )
        }
        block {
            Panel(gap = 12.dp) {
                f.Pick(
                    "c",
                    t(R.string.contributor),
                    open.map { Option(it.contribution.id, it.contribution.name, t(R.string.open_amount, rs(it.open))) },
                ) { id ->
                    f["amount"] = Form.text(open.find { it.contribution.id == id }?.open?.takeIf { it.isPositive })
                }
                Beside(align = Alignment.Top) {
                    f.Pick(
                        "method",
                        t(R.string.payment_mode),
                        Method.entries.map { Option(it.name, it.label()) },
                        Modifier.weight(1f),
                    )
                    f.Text(
                        "ref",
                        t(R.string.utr_ref),
                        Modifier.weight(1f),
                        hint = t(R.string.optional),
                        caps = KeyboardCapitalization.Characters,
                        last = true,
                    )
                }
                Beside(align = Alignment.Top) {
                    f.Pick("account", t(R.string.into_account), accounts(b), Modifier.weight(1f))
                    f.Date("date", t(R.string.date), Modifier.weight(1f))
                }
                f.OtherIssues("amount", "account", "date")
            }
        }
        if (after != null)
            block {
                Rows(
                    {
                        Line(
                            t(R.string.still_open_after),
                            value = rs(after),
                            valueTone = if (after.isPositive) Tone.WARN else Tone.GOOD,
                        )
                    },
                    { Line(t(R.string.pool_classification), tag = t(R.string.received_cash), tagTone = Tone.GOOD) },
                )
            }
        block { Note(t(R.string.contribution_no_income), Sym.Info) }
    }
}

/** All receipts, or everything about one promise. */
@Composable
private fun ContributionHistory(arg: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S233)
    val x = b.contributions.find { it.contribution.id == arg }
    val all =
        b.contributions
            .flatMap { c -> b.receiptsOf(c.contribution.id).map { c to it } }
            .sortedByDescending { it.second.date }
    val l = if (x != null) b.receiptsOf(x.contribution.id).map { x to it } else all
    var end by rememberSaveable { mutableStateOf(false) }
    Page(
        Scr.S233,
        bottom = {
            if (x != null)
                ButtonPair(
                    { MainButton(t(R.string.edit), { go(Scr.S231, x.contribution.id) }, it, Sym.Edit, Kind.OUTLINE) },
                    {
                        MainButton(
                            t(R.string.money_received),
                            { go(Scr.S232, x.contribution.id) },
                            it,
                            Sym.Payments,
                            enabled = !x.contribution.cancelled,
                        )
                    },
                )
            else MainButton(t(R.string.add_promise), { go(Scr.S231) }, icon = Sym.Add)
        },
    ) {
        if (x != null) {
            val c = x.contribution
            block {
                Figure(
                    c.name,
                    rs(x.received),
                    t(R.string.promised_amount, rs(c.pledged)) + if (c.purpose.isNotBlank()) " · " + c.purpose else "",
                    tag =
                        if (c.cancelled) t(R.string.cancelled)
                        else if (x.open.isZero) t(R.string.complete) else t(R.string.open_amount, rs(x.open)),
                    tagTone = if (c.cancelled) Tone.SOFT else if (x.open.isZero) Tone.GOOD else Tone.WARN,
                ) {
                    Meter((x.received.basisPointsOf(c.pledged) ?: 0) / 10_000f to Tone.GOOD)
                }
            }
        } else
            block {
                Heading(
                    t(R.string.contribution_history),
                    note = t(R.string.chronological_ledger_of_received_and_pending_family),
                    small = true,
                )
            }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.Payments,
                    t(R.string.nothing_received_yet),
                    t(R.string.nothing_received_note),
                    actionIcon = null,
                )
            }
        else
            rows(l, { it.second.id }) { (c, r) ->
                Line(
                    if (x == null) c.contribution.name else r.method.label(),
                    listOfNotNull(
                            dayMonth(r.date),
                            if (x == null) r.method.label() else null,
                            r.reference.ifBlank { null },
                            b.account(r.accountId)?.name,
                        )
                        .joinToString(" · "),
                    value = rs(r.amount),
                    valueTone = Tone.GOOD,
                    onClick = if (x == null) ({ go(Scr.S233, c.contribution.id) }) else null,
                )
            }
        if (x == null) {
            val open = b.contributions.filter { it.open.isPositive }
            if (open.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.still_promised)) }
                rows(open, { "o" + it.contribution.id }) { c ->
                    ContributionRow(b, c) { go(Scr.S233, c.contribution.id) }
                }
            }
        } else if (!x.contribution.cancelled && x.open.isPositive)
            block { LinkText(t(R.string.promise_falls_away), { end = true }, tone = Tone.SOFT) }
        block { m.Refusal() }
    }
    if (end && x != null)
        Ask(
            t(R.string.promise_falls_away),
            t(R.string.promise_falls_away_note, x.contribution.name),
            t(R.string.confirm),
            { m.send { w, op -> m.ledger.changePledge(w, op, x.contribution.copy(cancelled = true)) } },
            { end = false },
        )
}

/** Nothing is divided unless somebody says so. */
@Composable
private fun Shared() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S234)
    val both = b.wedding.mode == Mode.BOTH
    val l = b.expenses.filter { it.side == Side.SHARED }.sortedBy { b.splits(it).isNotEmpty() }
    val open = l.filter { b.splits(it).isEmpty() }
    Page(Scr.S234) {
        block {
            Heading(
                t(R.string.shared_expense_allocation),
                note = t(if (both) R.string.shared_note else R.string.single_side_note),
                small = true,
            )
        }
        if (l.isEmpty())
            block {
                Empty(Sym.CallSplit, t(R.string.nothing_shared), t(R.string.nothing_shared_note), actionIcon = null)
            }
        if (both && open.isNotEmpty())
            block { Note(t(R.string.undivided_amount, rs(open.sumMoney(b::net))), Sym.Info, Tone.INFO) }
        rows(l, { it.id }) { e ->
            val s = b.splits(e)
            Line(
                e.title,
                if (!both) t(R.string.whole_on_our_ledger)
                else if (s.isEmpty()) t(R.string.not_divided)
                else s.map { it.side.label() + " " + rs(it.amount) }.joinToString(" · "),
                plainSub = true,
                value = rs(b.net(e)),
                tag = if (both && s.isEmpty()) t(R.string.divide) else null,
                tagTone = Tone.INFO,
                onClick = { go(if (both) Scr.S107 else Scr.S082, e.id) },
            )
        }
    }
}

/**
 * Contributions, expenses paid out of somebody's pocket, and gifts side by side, never mixed. Between the families only
 * what they divided themselves is settled.
 */
@Composable
private fun Settlement() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S235)
    val fam = b.families
    val owed = fam.groomOwesBride
    val both = b.wedding.mode == Mode.BOTH
    val members = b.byMember.filter { !it.due.isZero }
    val due = members.sumMoney { it.due }
    Page(
        Scr.S235,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.shared_expenses), { go(Scr.S234) }, it, Sym.CallSplit, Kind.OUTLINE) },
                { MainButton(t(R.string.pay_back), { go(Scr.S098) }, it, Sym.Payments, enabled = due.isPositive) },
            )
        },
    ) {
        block {
            Figure(
                t(R.string.net_family_pool_balance),
                if (both) rs(if (owed.isNegative) -owed else owed)
                else rs(b.contributed - b.counted.sumMoney { it.amount }, true),
                if (!both) t(R.string.pool_less_payments)
                else if (owed.isZero) t(R.string.families_are_even)
                else t(if (owed.isPositive) R.string.groom_owes_bride else R.string.bride_owes_groom),
            )
        }
        if (both)
            block {
                Rows(
                    {
                        Line(
                            t(R.string.grooms_side),
                            t(R.string.share_amount, rs(fam.groomShare)),
                            value = t(R.string.paid_amount, rs(fam.groomPaid)),
                        )
                    },
                    {
                        Line(
                            t(R.string.brides_side),
                            t(R.string.share_amount, rs(fam.brideShare)),
                            value = t(R.string.paid_amount, rs(fam.bridePaid)),
                        )
                    },
                    if (fam.undivided.isPositive)
                        ({
                            Line(
                                t(R.string.not_divided),
                                t(R.string.expenses_n, fam.undividedCount),
                                value = rs(fam.undivided),
                                valueTone = Tone.WARN,
                                onClick = { go(Scr.S234) },
                            )
                        })
                    else null,
                )
            }
        block {
            Rows(
                {
                    Line(
                        t(R.string.contributions_received),
                        value = rs(b.contributed),
                        valueTone = Tone.GOOD,
                        onClick = { go(Scr.S230) },
                    )
                },
                {
                    Line(
                        t(R.string.optional_reimbursements_due),
                        value = rs(due),
                        valueTone = if (due.isPositive) Tone.WARN else Tone.GOOD,
                        onClick = { go(Scr.S098) },
                    )
                },
                { Line(t(R.string.gifts_received_non_expense), value = rs(b.giftMoney), onClick = { go(Scr.S222) }) },
            )
        }
        if (members.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.paid_for_the_wedding)) }
            rows(members, { it.member.id }) { x ->
                Line(
                    x.member.name,
                    t(R.string.spent_and_back, rs(x.spent), rs(x.paidBack)),
                    value = rs(x.due),
                    valueTone = Tone.WARN,
                    onClick = { go(Scr.S098) },
                )
            }
        }
        block { Note(t(R.string.kept_apart_note), Sym.Info) }
    }
}
