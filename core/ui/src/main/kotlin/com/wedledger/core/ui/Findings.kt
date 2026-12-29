package com.wedledger.core.ui

import androidx.compose.runtime.Composable
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.finance.Finding
import com.wedledger.core.finance.Proof
import com.wedledger.core.localization.R
import com.wedledger.core.model.sumMoney

/** Something the engine wants the user to look at, in words, with a way to the entries it is about. */
@Composable
fun FindingLine(b: Books, x: Finding) {
    val go = LocalGo.current
    when (x) {
        is Finding.SameReference ->
            Line(
                t(R.string.same_reference, x.payments.first().reference),
                x.payments.joinToString(" · ") { it.payee + " " + rs(it.amount) },
                icon = Sym.ContentCopy,
                iconTone = Tone.WARN,
                plainSub = true,
                arrow = true,
                onClick = { go(Scr.S093, x.payments.last().id) },
            )
        is Finding.SameInvoice ->
            Line(
                t(R.string.same_invoice, x.expenses.first().invoiceNo),
                x.expenses.joinToString(" · ") { it.title + " " + rs(it.amount) },
                icon = Sym.ContentCopy,
                iconTone = Tone.WARN,
                plainSub = true,
                arrow = true,
                onClick = { go(Scr.S329) },
            )
        is Finding.LooksDouble ->
            Line(
                t(R.string.looks_double, x.expenses.first().title),
                t(R.string.same_amount_same_day, rs(x.expenses.first().amount), x.expenses.size),
                icon = Sym.ContentCopy,
                iconTone = Tone.WARN,
                plainSub = true,
                arrow = true,
                onClick = { go(Scr.S329) },
            )
        is Finding.Unverified ->
            Line(
                t(R.string.payments_not_verified, x.payments.size),
                rs(x.payments.sumMoney { it.amount }),
                icon = Sym.FactCheck,
                iconTone = Tone.WARN,
                arrow = true,
                onClick = { go(Scr.S099) },
            )
        is Finding.Advance ->
            Line(
                t(R.string.advance_open, x.payment.payee),
                t(R.string.advance_note),
                value = rs(x.open),
                valueTone = Tone.INFO,
                icon = Sym.Savings,
                iconTone = Tone.INFO,
                plainSub = true,
                onClick = { go(Scr.S093, x.payment.id) },
            )
        is Finding.Undivided ->
            Line(
                t(R.string.shared_not_divided, x.expenses.size),
                t(R.string.never_split_note),
                value = rs(x.expenses.sumMoney(b::net)),
                icon = Sym.Balance,
                iconTone = Tone.INFO,
                plainSub = true,
                onClick = { go(Scr.S067) },
            )
        is Finding.BelowZero ->
            Line(
                t(R.string.account_below_zero, x.account.account.name),
                t(R.string.account_below_zero_note),
                value = rs(x.account.balance),
                valueTone = Tone.BAD,
                icon = Sym.Warning,
                iconTone = Tone.BAD,
                plainSub = true,
                onClick = { go(Scr.S110) },
            )
        is Finding.OverCap ->
            Line(
                t(R.string.category_over_cap, x.line.category.label()),
                t(R.string.actual_of_cap, rs(x.line.sum.actual), rs(x.line.cap)),
                value = rs(-x.line.left!!, true),
                valueTone = Tone.BAD,
                icon = Sym.TrendingUp,
                iconTone = Tone.BAD,
                plainSub = true,
                onClick = { go(Scr.S062, x.line.category.id) },
            )
        is Finding.DoesNotAdd ->
            Line(
                t(R.string.books_dont_add_up),
                "${x.proof.name}: ${rs(x.proof.left)} / ${rs(x.proof.right)}",
                icon = Sym.Error,
                iconTone = Tone.BAD,
                plainSub = true,
            )
    }
}

/** One of the engine's cross-checks: the same total worked out in two ways. */
@Composable
fun ProofLine(p: Proof) =
    Line(
        t(
            when (p.name) {
                "categories" -> R.string.proof_categories
                "ceremonies" -> R.string.proof_ceremonies
                "sides" -> R.string.proof_sides
                "vendors" -> R.string.proof_vendors
                "bills" -> R.string.proof_bills
                "payments" -> R.string.proof_payments
                "accounts" -> R.string.proof_accounts
                "transfers" -> R.string.proof_transfers
                else -> R.string.proof_deposits
            }
        ),
        value = rs(p.left),
        valueTone = if (p.holds) Tone.PLAIN else Tone.BAD,
        icon = if (p.holds) Sym.CheckCircle else Sym.Error,
        iconTone = if (p.holds) Tone.GOOD else Tone.BAD,
    )
