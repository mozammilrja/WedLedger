package com.wedledger.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import java.time.LocalDate

/** A bill in a list: what it was for, what it cost, and whether it is paid. */
@Composable
fun BillLine(b: Books, e: Expense, onClick: () -> Unit) {
    val due = b.due(e)
    val how = b.paymentsFor(e).firstOrNull()?.first?.method
    Line(
        e.title,
        listOfNotNull(dayMonth(e.date), how?.label(), b.rootOf(e.categoryId).label()).joinToString(" · "),
        value = rs(b.net(e)),
        tag =
            t(
                when {
                    e.held.isPositive -> R.string.on_hold
                    !due.isPositive -> R.string.paid
                    b.paid(e).isPositive -> R.string.partial
                    else -> R.string.due
                }
            ),
        tagTone =
            when {
                e.held.isPositive -> Tone.WARN
                !due.isPositive -> Tone.GOOD
                b.paid(e).isPositive -> Tone.WARN
                else -> Tone.BAD
            },
        plainTag = true,
        onClick = onClick,
    )
}

@Composable
fun PaymentLine(b: Books, p: Payment, onClick: () -> Unit) =
    Line(
        p.payee.ifBlank { t(R.string.payment) },
        listOfNotNull(dayMonth(p.date), p.method.label(), p.reference.ifBlank { null }).joinToString(" · "),
        value = rs(p.amount),
        valueTone = if (p.status.counts) Tone.PLAIN else Tone.SOFT,
        tag =
            when {
                p.status != PaymentStatus.CLEARED -> p.status.label()
                b.unallocated(p).isPositive -> t(R.string.advance)
                else -> null
            },
        tagTone = if (p.status == PaymentStatus.BOUNCED) Tone.BAD else Tone.WARN,
        struck = p.status == PaymentStatus.REVERSED,
        plainTag = true,
        onClick = onClick,
    )

@Composable
fun PaymentStatus.label() =
    t(
        when (this) {
            PaymentStatus.CLEARED -> R.string.cleared
            PaymentStatus.UNVERIFIED -> R.string.not_verified
            PaymentStatus.AWAITING -> R.string.awaiting_clearance
            PaymentStatus.BOUNCED -> R.string.bounced
            PaymentStatus.REVERSED -> R.string.reversed
        }
    )

/** Who can be named as the one who pays: an account of the wedding, or a relative who will get the money back. */
@Composable
fun payerOptions(b: Books) =
    b.accounts
        .filter { !it.archived }
        .map {
            Option(
                "a:${it.id}",
                it.name,
                it.last4.takeIf { x -> x.isNotBlank() }?.let { x -> "*$x" },
                if (it.kind == AccountKind.CASH) Sym.Payments else Sym.AccountBalance,
            )
        } +
        b.members
            .filter { !it.archived }
            .map { Option("m:${it.id}", it.name, t(R.string.paid_from_own_pocket), Sym.Person) }

fun Payment.paidFrom(x: String) =
    if (x.startsWith("m:")) copy(funding = Funding.MEMBER, memberId = x.drop(2), accountId = null)
    else copy(funding = Funding.ACCOUNT, accountId = x.drop(2).ifBlank { null }, memberId = null)

fun Books.defaultPayer() =
    (accounts.find { it.isDefault && !it.archived } ?: accounts.firstOrNull { !it.archived })
        ?.let { "a:${it.id}" }
        .orEmpty()

/** What the fields of [PayNow] begin with. */
fun Books.payStart(paid: Boolean) =
    mapOf(
        "pay" to if (paid) "1" else "0",
        "method" to Method.UPI.name,
        "payer" to defaultPayer(),
        "paid" to "",
        "ref" to "",
    )

/** "Paid already?" and how: the same questions wherever something is bought. */
@Composable
fun Form.PayNow(
    b: Books,
    total: Money?,
    title: String = t(R.string.paid_now),
    note: String = t(R.string.paid_now_note),
) {
    SwitchLine(title, flag("pay"), { this["pay"] = it }, note)
    if (flag("pay")) {
        Beside(align = Alignment.Top) {
            Pick(
                "method",
                t(R.string.payment_mode),
                Method.entries.map { Option(it.name, it.label()) },
                Modifier.weight(1f),
            )
            Pick("payer", t(R.string.paid_by), payerOptions(b), Modifier.weight(1f))
        }
        Beside(align = Alignment.Top) {
            MoneyBox(
                "paid",
                t(R.string.of_which_paid),
                Modifier.weight(1f),
                hint = total?.let { Format.group(it.paise / 100) } ?: "0",
            )
            Text("ref", t(R.string.reference), Modifier.weight(1f), hint = "UTR")
        }
        (issue("payment") ?: issue("reference") ?: issue("account"))?.let { Note(it.sentence(), Sym.Error, Tone.BAD) }
    }
}

/**
 * The payment that was described there. An amount that can't be read becomes zero, which the ledger refuses with a
 * reason.
 */
fun Form.paidNow(w: String, side: Side, total: Money, on: LocalDate): Payment? =
    if (!flag("pay")) null
    else
        Payment(
                newId(),
                w,
                side,
                if (this["paid"].isBlank()) total else money("paid") ?: Money.ZERO,
                on,
                enum("method", Method.UPI),
                "",
                reference = this["ref"].trim(),
            )
            .paidFrom(this["payer"])

val PAY_FIELDS = arrayOf("method", "payer", "payment", "reference", "account")
