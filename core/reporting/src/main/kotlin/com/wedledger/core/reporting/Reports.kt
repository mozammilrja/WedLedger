package com.wedledger.core.reporting

import androidx.annotation.StringRes
import com.wedledger.core.data.Catalogue
import com.wedledger.core.data.Papers
import com.wedledger.core.data.Plans
import com.wedledger.core.data.Things
import com.wedledger.core.finance.Books
import com.wedledger.core.finance.JewelMath
import com.wedledger.core.finance.Sum
import com.wedledger.core.inventory.Kitchen
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import java.time.LocalDate
import java.time.LocalTime

/** A text in the report's language, which need not be the one on the screen. */
fun interface Say {
    fun text(id: Int, args: Array<out Any>): String
}

operator fun Say.invoke(@StringRes id: Int, vararg a: Any) = text(id, a)

/** Everything reports are made from. What isn't there yet leaves its report empty, never guessed. */
class Source(
    val books: Books,
    val kitchen: Kitchen? = null,
    val guests: GuestBook? = null,
    val plans: Plans? = null,
    val things: Things? = null,
    val papers: Papers? = null,
)

/**
 * [references] prints payment references in full. [mahr] is only ever true when the user asked for that private page by
 * name.
 */
data class Choice(val references: Boolean = true, val totals: Boolean = true, val mahr: Boolean = false)

enum class ReportKind(@StringRes val title: Int, val money: Boolean = true) {
    SUMMARY(R.string.report_summary),
    VARIANCE(R.string.report_variance),
    CATEGORIES(R.string.report_categories),
    CEREMONIES(R.string.report_ceremonies),
    VENDORS(R.string.report_vendors),
    SUPPLIERS(R.string.report_suppliers),
    PURCHASES(R.string.report_purchases),
    CONSUMPTION(R.string.report_consumption),
    LABOUR(R.string.report_labour),
    CATERING(R.string.report_catering),
    CONTRIBUTIONS(R.string.report_contributions),
    CASHFLOW(R.string.report_cashflow),
    DUES(R.string.report_dues),
    GIFTS(R.string.report_gifts),
    JEWELLERY(R.string.report_jewellery),
    INVENTORY(R.string.report_inventory),
    BOOK(R.string.report_book),
    PAYMENTS(R.string.report_payments),
    GST(R.string.report_gst),
    GUESTS(R.string.report_guests, false),
    STAY(R.string.report_stay, false),
    SHOPPING(R.string.report_shopping),
    TASKS(R.string.report_tasks, false),
    MAHR(R.string.report_mahr);

    companion object {
        /** The reports behind the "export" buttons of the app. */
        val BUNDLES =
            mapOf(
                "csv" to listOf(BOOK),
                "statement" to listOf(BOOK, PAYMENTS),
                "vendors" to listOf(VENDORS, GST),
                "guests" to listOf(GUESTS),
                "kitchen" to listOf(PURCHASES, SUPPLIERS, INVENTORY, CONSUMPTION),
                "catering" to listOf(CATERING, LABOUR),
                "shopping" to listOf(SHOPPING, JEWELLERY),
                "stay" to listOf(STAY),
                "tasks" to listOf(TASKS),
                "audit" to listOf(BOOK, PAYMENTS, GST, GIFTS, CONTRIBUTIONS, CASHFLOW),
                "all" to entries.filter { it != MAHR },
            )
    }
}

/**
 * Makes reports out of the figures the engines have. It adds nothing up on its own except to check that a table comes
 * to the same sum.
 */
class Reports(
    private val s: Source,
    private val say: Say,
    private val lang: Lang,
    private val made: String,
    private val choice: Choice = Choice(),
) {
    private val b = s.books
    private val whole: Sum = b.total + b.donations

    private fun name(en: String, hi: String) = if (lang == Lang.HI && hi.isNotBlank()) hi else en

    private fun Category?.name() = this?.let { name(it.name, it.nameHi) } ?: "—"

    private fun Ceremony?.name() = this?.let { name(it.name, it.nameHi) } ?: say(R.string.whole_wedding)

    private fun GroceryItem?.name() = this?.let { name(it.name, it.nameHi) } ?: "—"

    private fun Store?.name() = this?.let { name(it.name, it.nameHi) } ?: "—"

    private fun Side.name() =
        say(
            when (this) {
                Side.GROOM -> R.string.grooms_side
                Side.BRIDE -> R.string.brides_side
                Side.SHARED -> R.string.both_sides
                Side.OWN -> R.string.own_wedding
            }
        )

    private fun Method.name() =
        say(
            when (this) {
                Method.UPI -> R.string.upi
                Method.BANK -> R.string.bank_transfer
                Method.CASH -> R.string.cash
                Method.CHEQUE -> R.string.cheque
                Method.DRAFT -> R.string.demand_draft
                Method.CARD -> R.string.card
                Method.OTHER -> R.string.other
            }
        )

    private fun PaymentStatus.name() =
        say(
            when (this) {
                PaymentStatus.CLEARED -> R.string.cleared
                PaymentStatus.UNVERIFIED -> R.string.not_verified
                PaymentStatus.AWAITING -> R.string.awaiting_clearance
                PaymentStatus.BOUNCED -> R.string.bounced
                PaymentStatus.REVERSED -> R.string.reversed
            }
        )

    private fun c(@StringRes id: Int, weight: Float = 1f, number: Boolean = false) = Column(say(id), weight, number)

    private fun cash(@StringRes id: Int, weight: Float = 1.1f) = c(id, weight, true)

    private fun words(@StringRes id: Int) = Cell.Words(say(id))

    private val none = Cell.Words("")

    private fun reference(r: String) = if (choice.references || r.length <= 4) r else "•••• " + r.takeLast(4)

    private fun time(t: LocalTime?) = t?.let { Format.time(it, lang) }.orEmpty()

    private fun table(
        @StringRes title: Int,
        columns: List<Column>,
        rows: List<List<Cell>>,
        total: List<Cell>? = null,
        sumOf: Int? = null,
        agrees: Money? = null,
    ): Part =
        if (rows.isEmpty()) Part.Text(say(title) + ": " + say(R.string.no_entries))
        else Part.Table(say(title), columns, rows, total.takeIf { choice.totals }, sumOf, agrees)

    private fun sumRow(first: Int, size: Int, vararg at: Pair<Int, Money?>): List<Cell> =
        List(size) { i ->
            at.find { it.first == i }?.let { Cell.Cash(it.second) } ?: if (i == 0) words(first) else none
        }

    fun make(kind: ReportKind): Report {
        val w = b.wedding
        return Report(
            say(kind.title),
            listOf(
                w.title + if (w.city.isNotBlank()) " · " + w.city else "",
                listOfNotNull(
                        listOfNotNull(w.startDate, w.endDate?.takeIf { it != w.startDate })
                            .joinToString(" – ") { Format.date(it, lang) }
                            .ifBlank { null },
                        say(R.string.kept_for, w.mode.defaultSide.name()),
                    )
                    .joinToString(" · "),
            ),
            lang,
            say(R.string.made_on, made),
            parts(kind),
        )
    }

    private fun parts(k: ReportKind): List<Part> =
        when (k) {
            ReportKind.SUMMARY ->
                listOf(
                    Part.Facts(
                        say(R.string.overview),
                        listOf(
                            say(R.string.wedding_budget) to b.budget.cell(),
                            say(R.string.actual_expenses) to b.total.actual.cell(),
                            say(R.string.remaining) to b.remaining.cell(),
                            say(R.string.paid) to b.total.paid.cell(),
                            say(R.string.still_due) to b.total.due.cell(),
                            say(R.string.agreed_not_billed) to b.committed.cell(),
                            say(R.string.reserve) to b.wedding.reserve.cell(),
                        ),
                    ),
                    categories(),
                    Part.Facts(
                        say(R.string.kept_apart_from_expenses),
                        listOfNotNull(
                            say(R.string.gifts_of_money_received) to b.giftMoney.cell(),
                            say(R.string.contributions_received) to b.contributed.cell(),
                            say(R.string.deposits_held) to b.depositsHeld.cell(),
                            say(R.string.advances_no_bill) to b.advanceTotal.cell(),
                            if (b.donations.actual.isPositive) say(R.string.donations) to b.donations.actual.cell()
                            else null,
                            say(R.string.owed_to_relatives) to b.byMember.sumMoney { it.due }.cell(),
                        ),
                    ),
                )
            ReportKind.VARIANCE ->
                b.byCategory
                    .filter { it.cap != null || it.sum.actual.isPositive || it.committed.isPositive }
                    .let { l ->
                        listOf(
                            table(
                                R.string.report_variance,
                                listOf(
                                    c(R.string.category, 1.8f),
                                    cash(R.string.budget),
                                    cash(R.string.spent),
                                    cash(R.string.agreed_not_billed),
                                    cash(R.string.difference),
                                    c(R.string.used, .7f, true),
                                ),
                                l.map { x ->
                                    listOf(
                                        x.category.name().cell(),
                                        x.cap.cell(),
                                        x.sum.actual.cell(),
                                        x.committed.cell(),
                                        x.cap?.let { x.sum.actual + x.committed - it }.cell(),
                                        Cell.Rate(x.usedBp),
                                    )
                                },
                                sumRow(R.string.total, 6, 1 to b.caps, 2 to whole.actual, 3 to b.committed),
                                2,
                                whole.actual,
                            ),
                            Part.Text(say(R.string.no_cap_no_difference)),
                        )
                    }
            ReportKind.CATEGORIES ->
                listOf(
                    categories(),
                    table(
                        R.string.in_detail,
                        listOf(
                            c(R.string.category, 1.6f),
                            c(R.string.part, 1.6f),
                            cash(R.string.spent),
                            cash(R.string.paid),
                            cash(R.string.due),
                        ),
                        b.byCategory
                            .filter { it.sum.entries > 0 }
                            .flatMap { x ->
                                b.byChild(x.category.id)
                                    .toList()
                                    .sortedByDescending { it.second.actual.paise }
                                    .map { (ch, m) ->
                                        listOf(
                                            x.category.name().cell(),
                                            (if (ch?.id == x.category.id) "—" else ch.name()).cell(),
                                            m.actual.cell(),
                                            m.paid.cell(),
                                            m.due.cell(),
                                        )
                                    }
                            },
                        sums(5, 2),
                        2,
                        whole.actual,
                    ),
                )
            ReportKind.CEREMONIES ->
                listOf(
                    table(
                        R.string.report_ceremonies,
                        listOf(
                            c(R.string.ceremony, 1.8f),
                            c(R.string.date),
                            cash(R.string.budget),
                            cash(R.string.spent),
                            cash(R.string.paid),
                            cash(R.string.due),
                        ),
                        b.byCeremony.map { x ->
                            listOf(
                                x.ceremony.name().cell(),
                                x.ceremony?.date.cell(),
                                x.ceremony?.budget.cell(),
                                x.sum.actual.cell(),
                                x.sum.paid.cell(),
                                x.sum.due.cell(),
                            )
                        },
                        sums(6, 3),
                        3,
                        whole.actual,
                    )
                )
            ReportKind.VENDORS -> vendors(VendorKind.VENDOR, R.string.report_vendors)
            ReportKind.SUPPLIERS -> vendors(VendorKind.SUPPLIER, R.string.report_suppliers)
            ReportKind.PURCHASES -> purchases()
            ReportKind.CONSUMPTION -> consumption()
            ReportKind.LABOUR -> labour()
            ReportKind.CATERING -> catering()
            ReportKind.INVENTORY -> inventory()
            ReportKind.CONTRIBUTIONS ->
                listOf(
                    table(
                        R.string.report_contributions,
                        listOf(
                            c(R.string.contributor, 1.8f),
                            c(R.string.side),
                            cash(R.string.promised),
                            cash(R.string.received),
                            cash(R.string.open_),
                        ),
                        b.contributions.map { x ->
                            listOf(
                                (x.contribution.name +
                                        if (x.contribution.cancelled) " (" + say(R.string.cancelled) + ")" else "")
                                    .cell(),
                                x.contribution.side.name().cell(),
                                x.contribution.pledged.cell(),
                                x.received.cell(),
                                x.open.cell(),
                            )
                        },
                        sumRow(R.string.total, 5, 3 to b.contributed, 4 to b.pledgedOpen),
                        3,
                        b.contributed,
                    ),
                    Part.Text(say(R.string.contribution_no_income)),
                )
            ReportKind.CASHFLOW ->
                listOf(
                    table(
                        R.string.accounts,
                        listOf(
                            c(R.string.account, 1.8f),
                            cash(R.string.opening),
                            cash(R.string.money_in),
                            cash(R.string.money_out),
                            cash(R.string.balance),
                        ),
                        b.byAccount.map { x ->
                            listOf(
                                x.account.name.cell(),
                                x.account.opening.cell(),
                                x.moneyIn.cell(),
                                x.moneyOut.cell(),
                                x.balance.cell(),
                            )
                        },
                        sumRow(
                            R.string.total,
                            5,
                            1 to b.accounts.sumMoney { it.opening },
                            2 to b.byAccount.sumMoney { it.moneyIn },
                            3 to b.byAccount.sumMoney { it.moneyOut },
                            4 to b.byAccount.sumMoney { it.balance },
                        ),
                        4,
                        b.accounts.sumMoney { it.opening } + b.flows.sumMoney { it.amount },
                    ),
                    table(
                        R.string.movements,
                        listOf(
                            c(R.string.date, 1.15f),
                            c(R.string.account, 1.3f),
                            c(R.string.what, 1.2f),
                            c(R.string.who, 1.5f),
                            cash(R.string.amount),
                        ),
                        b.flows
                            .sortedBy { it.date }
                            .map { f ->
                                listOf(
                                    f.date.cell(),
                                    b.account(f.accountId)?.name.cell(),
                                    flow(f.kind).cell(),
                                    f.title.cell(),
                                    f.amount.cell(),
                                )
                            },
                        sumRow(R.string.total, 5, 4 to b.flows.sumMoney { it.amount }),
                        4,
                        b.byAccount.sumMoney { it.moneyIn - it.moneyOut },
                    ),
                )
            ReportKind.DUES ->
                listOf(
                    table(
                        R.string.report_dues,
                        listOf(
                            c(R.string.due_date),
                            c(R.string.what_for, 1.8f),
                            c(R.string.vendor, 1.5f),
                            c(R.string.status),
                            cash(R.string.amount),
                        ),
                        b.dues.map { d ->
                            listOf(
                                d.on.cell(),
                                d.title.cell(),
                                d.vendor?.name.cell(),
                                (if (d.isOverdue(b.today)) say(R.string.overdue) else say(R.string.open_)).cell(),
                                d.amount.cell(),
                            )
                        },
                        sumRow(R.string.total, 5, 4 to b.dues.sumMoney { it.amount }),
                    )
                )
            ReportKind.GIFTS -> {
                fun rows(d: Direction) = b.gifts.filter { it.direction == d }.sortedBy { it.date }
                val money = rows(Direction.RECEIVED).filter { it.kind.isMoney }
                val things = rows(Direction.RECEIVED).filter { !it.kind.isMoney }
                val given = rows(Direction.GIVEN)
                listOf(
                    table(
                        R.string.gifts_of_money_received,
                        listOf(
                            c(R.string.date, 1.15f),
                            c(R.string.from_whom, 1.8f),
                            c(R.string.kind),
                            c(R.string.envelope_number, .9f),
                            cash(R.string.amount),
                        ),
                        money.map { g ->
                            listOf(
                                g.date.cell(),
                                g.person.cell(),
                                say(if (g.kind == GiftKind.CASH) R.string.cash else R.string.upi_or_bank).cell(),
                                g.envelopeNo.cell(),
                                g.value.cell(),
                            )
                        },
                        sumRow(R.string.total, 5, 4 to b.giftMoney),
                        4,
                        b.giftMoney,
                    ),
                    table(
                        R.string.things_received,
                        listOf(
                            c(R.string.date, 1.15f),
                            c(R.string.from_whom, 1.6f),
                            c(R.string.what_is_it, 1.8f),
                            cash(R.string.value_if_known),
                        ),
                        things.map { g -> listOf(g.date.cell(), g.person.cell(), g.item.cell(), g.value.cell()) },
                    ),
                    table(
                        R.string.gifts_given,
                        listOf(
                            c(R.string.date, 1.15f),
                            c(R.string.for_whom, 1.6f),
                            c(R.string.what_is_it, 1.6f),
                            c(R.string.bill, 1.2f),
                            cash(R.string.amount),
                        ),
                        given.map { g ->
                            listOf(
                                g.date.cell(),
                                g.person.cell(),
                                g.item.cell(),
                                b.expense(g.expenseId)?.title.cell(),
                                g.value.cell(),
                            )
                        },
                    ),
                    Part.Text(say(R.string.kept_apart_note)),
                )
            }
            ReportKind.JEWELLERY ->
                listOf(
                    table(
                        R.string.report_jewellery,
                        listOf(
                            c(R.string.what_is_it, 1.8f),
                            c(R.string.metal),
                            c(R.string.weight, .9f, true),
                            c(R.string.huid, .8f),
                            c(R.string.where_it_is_kept, 1.3f),
                            cash(R.string.price),
                        ),
                        s.things
                            ?.jewellery
                            .orEmpty()
                            .filter { it.status != ShoppingStatus.RETURNED }
                            .map { j ->
                                listOf(
                                    j.name.cell(),
                                    listOfNotNull(
                                            say(
                                                when (j.metal) {
                                                    Metal.GOLD -> R.string.gold
                                                    Metal.SILVER -> R.string.silver
                                                    Metal.PLATINUM -> R.string.platinum
                                                    Metal.DIAMOND -> R.string.diamond
                                                    Metal.GEMSTONE -> R.string.gemstone
                                                    Metal.OTHER -> R.string.other
                                                }
                                            ),
                                            JewelMath.carat(j.metal, j.fineness),
                                        )
                                        .joinToString(" ")
                                        .cell(),
                                    if (j.netMg > 0) Cell.Much(Qty(j.netMg), Dimension.WEIGHT) else none,
                                    j.huid.cell(),
                                    j.custody.cell(),
                                    if (j.family) say(R.string.heirloom).cell()
                                    else j.expenseId?.let(b::expense)?.let(b::net).cell(),
                                )
                            },
                    )
                )
            ReportKind.BOOK -> book()
            ReportKind.PAYMENTS -> payments()
            ReportKind.GST -> {
                val l = b.expenses.filter { it.tax?.isPositive == true }.sortedBy { it.date }
                listOf(
                    table(
                        R.string.by_rate,
                        listOf(c(R.string.gst), c(R.string.bills, 1f, true), cash(R.string.gst_amount)),
                        b.byTaxRate.map { (r, x) -> listOf(Cell.Rate(r), x.second.cell(), x.first.cell()) },
                    ),
                    table(
                        R.string.gst_invoices,
                        listOf(
                            c(R.string.date, 1.15f),
                            c(R.string.vendor, 1.5f),
                            c(R.string.gstin, 1.4f),
                            c(R.string.invoice_number, 1f),
                            c(R.string.gst, .7f, true),
                            cash(R.string.gst_amount, 1f),
                            cash(R.string.bill_total),
                        ),
                        l.map { e ->
                            listOf(
                                e.date.cell(),
                                (b.vendor(e.vendorId)?.name ?: e.title).cell(),
                                b.vendor(e.vendorId)?.gstin.cell(),
                                e.invoiceNo.cell(),
                                Cell.Rate(e.taxBp),
                                e.tax.cell(),
                                e.amount.cell(),
                            )
                        },
                        sumRow(R.string.total, 7, 5 to b.taxRecorded, 6 to l.sumMoney { it.amount }),
                        5,
                        b.taxRecorded,
                    ),
                )
            }
            ReportKind.GUESTS -> guests()
            ReportKind.STAY -> stay()
            ReportKind.SHOPPING -> shopping()
            ReportKind.TASKS -> tasks()
            ReportKind.MAHR -> mahr()
        }

    private fun sums(size: Int, from: Int) =
        sumRow(R.string.total, size, from to whole.actual, from + 1 to whole.paid, from + 2 to whole.due)

    private fun categories() =
        table(
            R.string.by_category,
            listOf(
                c(R.string.category, 1.8f),
                cash(R.string.budget),
                cash(R.string.spent),
                cash(R.string.paid),
                cash(R.string.due),
            ),
            b.byCategory
                .filter { it.sum.entries > 0 || it.cap != null }
                .map { x ->
                    listOf(
                        x.category.name().cell(),
                        x.cap.cell(),
                        x.sum.actual.cell(),
                        x.sum.paid.cell(),
                        x.sum.due.cell(),
                    )
                },
            sums(5, 2),
            2,
            whole.actual,
        )

    private fun vendors(kind: VendorKind, @StringRes title: Int): List<Part> {
        val l =
            b.byVendor.filter {
                it.vendor.kind == kind && (it.billed.isPositive || it.agreed.isPositive || it.paid.isPositive)
            }
        val all = l.map { it.vendor.id }.toSet()
        return listOf(
            table(
                title,
                listOf(
                    c(R.string.name, 1.8f),
                    c(R.string.trade),
                    cash(R.string.agreed),
                    cash(R.string.billed),
                    cash(R.string.paid),
                    cash(R.string.due),
                ),
                l.map { x ->
                    listOf(
                        x.vendor.name.cell(),
                        x.vendor.trade.cell(),
                        x.agreed.cell(),
                        x.billed.cell(),
                        x.paid.cell(),
                        x.due.cell(),
                    )
                },
                sumRow(
                    R.string.total,
                    6,
                    2 to l.sumMoney { it.agreed },
                    3 to l.sumMoney { it.billed },
                    4 to l.sumMoney { it.paid },
                    5 to l.sumMoney { it.due },
                ),
                3,
                b.expenses.filter { it.vendorId in all }.sumMoney(b::net),
            )
        )
    }

    /**
     * The complete account book: every expense by date with its bill, what was paid and what is open, and the proof
     * that it adds up.
     */
    private fun book(): List<Part> {
        val l = b.expenses.sortedWith(compareBy({ it.date }, { it.createdAt }))
        val back = b.reversedExpenses
        return listOf(
            table(
                R.string.all_expenses,
                listOf(
                    c(R.string.date, 1.15f),
                    c(R.string.what_for, 1.8f),
                    c(R.string.category, 1.2f),
                    c(R.string.invoice_number, .9f),
                    cash(R.string.spent, 1f),
                    cash(R.string.paid, 1f),
                    cash(R.string.due, 1f),
                ),
                l.map { e ->
                    listOf(
                        e.date.cell(),
                        listOfNotNull(e.title, b.vendor(e.vendorId)?.name?.takeIf { it != e.title })
                            .joinToString(" · ")
                            .cell(),
                        b.rootOf(e.categoryId).name().cell(),
                        e.invoiceNo.cell(),
                        b.net(e).cell(),
                        b.paid(e).cell(),
                        b.due(e).cell(),
                    )
                },
                sums(7, 4),
                4,
                whole.actual,
            ),
            table(
                R.string.taken_back_entries,
                listOf(
                    c(R.string.date, 1.15f),
                    c(R.string.what_for, 1.8f),
                    c(R.string.reason, 1.6f),
                    cash(R.string.amount),
                ),
                back.map { e -> listOf(e.date.cell(), e.title.cell(), e.reversalReason.cell(), e.amount.cell()) },
            ),
            Part.Facts(
                say(R.string.the_books_add_up),
                b.proofs.map { p ->
                    proof(p.name) to
                        Cell.Words(
                            if (p.holds) say(R.string.right_amount, Format.money(p.left))
                            else say(R.string.wrong_amount, Format.money(p.left), Format.money(p.right))
                        )
                },
            ),
        )
    }

    private fun proof(name: String) =
        say(
            when (name) {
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
        )

    private fun payments(): List<Part> {
        val l = b.payments.sortedWith(compareBy({ it.date }, { it.createdAt }))
        return listOf(
            table(
                R.string.payments,
                listOf(
                    c(R.string.date, 1.15f),
                    c(R.string.payee, 1.7f),
                    c(R.string.payment_mode, .9f),
                    c(R.string.reference, 1.2f),
                    c(R.string.paid_from, 1.3f),
                    c(R.string.status, 1f),
                    cash(R.string.amount),
                ),
                l.map { p ->
                    listOf(
                        p.date.cell(),
                        p.payee.cell(),
                        p.method.name().cell(),
                        reference(p.reference).cell(),
                        (b.account(p.accountId)?.name ?: b.member(p.memberId)?.name).cell(),
                        p.status.name().cell(),
                        p.amount.cell(),
                    )
                },
            ),
            Part.Facts(
                say(R.string.total),
                listOf(
                    say(R.string.counted_payments) to b.counted.sumMoney { it.amount }.cell(),
                    say(R.string.of_it_for_bills) to whole.paid.cell(),
                    say(R.string.advances_no_bill) to b.advanceTotal.cell(),
                    say(R.string.refunds_received) to b.counted.sumMoney(b::refunded).cell(),
                ),
            ),
        )
    }

    private fun flow(k: Books.Flow.Kind) =
        say(
            when (k) {
                Books.Flow.Kind.PAYMENT -> R.string.payment
                Books.Flow.Kind.REFUND -> R.string.refund
                Books.Flow.Kind.DEPOSIT -> R.string.deposit
                Books.Flow.Kind.DEPOSIT_BACK -> R.string.deposit_back
                Books.Flow.Kind.CONTRIBUTION -> R.string.contribution
                Books.Flow.Kind.GIFT -> R.string.gift
                Books.Flow.Kind.LOAN -> R.string.loan
                Books.Flow.Kind.REPAYMENT -> R.string.repayment
                Books.Flow.Kind.REIMBURSEMENT -> R.string.paid_back
                Books.Flow.Kind.TRANSFER -> R.string.transfer
            }
        )

    private fun purchases(): List<Part> {
        val k = s.kitchen ?: return emptyList()
        fun e(p: Purchase) = b.expense(p.expenseId)
        val l = k.purchases.sortedBy { it.date }
        val ids = l.map { it.id }.toSet()
        return listOf(
            table(
                R.string.report_purchases,
                listOf(
                    c(R.string.date, 1.15f),
                    c(R.string.supplier, 1.6f),
                    c(R.string.invoice_number),
                    cash(R.string.bill_total),
                    cash(R.string.returned),
                    cash(R.string.paid),
                    cash(R.string.due),
                ),
                l.map { p ->
                    val x = e(p)
                    listOf(
                        p.date.cell(),
                        b.vendor(p.vendorId)?.name.cell(),
                        p.invoiceNo.cell(),
                        p.total.cell(),
                        x?.let { p.total - b.net(it) }.cell(),
                        x?.let(b::paid).cell(),
                        x?.let(b::due).cell(),
                    )
                },
                sumRow(
                    R.string.total,
                    7,
                    3 to l.sumMoney { it.total },
                    4 to l.sumMoney { p -> e(p)?.let { p.total - b.net(it) } ?: Money.ZERO },
                    5 to l.sumMoney { e(it)?.let(b::paid) ?: Money.ZERO },
                    6 to l.sumMoney { e(it)?.let(b::due) ?: Money.ZERO },
                ),
                3,
                b.expenses.filter { it.source == Source_.GROCERY }.sumMoney { it.amount },
            ),
            table(
                R.string.bought_items,
                listOf(
                    c(R.string.item, 1.6f),
                    c(R.string.quantity, 1f, true),
                    cash(R.string.rate),
                    c(R.string.unit, .7f),
                    cash(R.string.amount),
                ),
                k.records.lines
                    .filter { it.purchaseId in ids }
                    .map { x ->
                        val i = k.item(x.itemId)
                        listOf(
                            i.name().cell(),
                            i?.let { Cell.Much(x.quantity, it.dimension) } ?: none,
                            x.rate.cell(),
                            Format.unit(x.unit, lang).cell(),
                            x.lineTotal.cell(),
                        )
                    },
            ),
        )
    }

    private fun inventory(): List<Part> {
        val k = s.kitchen ?: return emptyList()
        val l =
            k.stores
                .flatMap { st -> k.byItem.map { Triple(st, it.item, k.stock(it.item.id, st.id)) } }
                .filter { it.third.quantity.isPositive }
        return listOf(
            table(
                R.string.report_inventory,
                listOf(
                    c(R.string.store, 1.2f),
                    c(R.string.item, 1.8f),
                    c(R.string.quantity, 1f, true),
                    cash(R.string.worth),
                ),
                l.map { (st, i, a) ->
                    listOf(st.name().cell(), i.name().cell(), Cell.Much(a.quantity, i.dimension), a.value.cell())
                },
                sumRow(R.string.total, 4, 3 to k.stockValue),
                3,
                k.stockValue,
            ),
            Part.Text(say(R.string.stock_is_no_expense)),
        )
    }

    private fun consumption(): List<Part> {
        val k = s.kitchen ?: return emptyList()
        val l =
            k.moves
                .filter { it.kind == MoveKind.CONSUMED || it.kind == MoveKind.RETURNED_TO_STORE }
                .sortedBy { it.date }
        val other =
            k.moves
                .filter { it.kind in listOf(MoveKind.WASTED, MoveKind.DAMAGED, MoveKind.GIVEN_AWAY) }
                .sortedBy { it.date }
        fun row(m: StockMove, extra: Cell) =
            listOf(
                m.date.cell(),
                k.item(m.itemId).name().cell(),
                extra,
                k.item(m.itemId)?.let { Cell.Much(-m.quantity, it.dimension) } ?: none,
                (-m.value).cell(),
            )
        return listOf(
            table(
                R.string.report_consumption,
                listOf(
                    c(R.string.date, 1.15f),
                    c(R.string.item, 1.6f),
                    c(R.string.ceremony, 1.4f),
                    c(R.string.quantity, 1f, true),
                    cash(R.string.worth),
                ),
                l.map { row(it, b.ceremony(it.ceremonyId).name().cell()) },
                sumRow(R.string.total, 5, 4 to k.consumedValue),
                4,
                k.consumedValue,
            ),
            table(
                R.string.wasted_or_given,
                listOf(
                    c(R.string.date, 1.15f),
                    c(R.string.item, 1.6f),
                    c(R.string.reason, 1.4f),
                    c(R.string.quantity, 1f, true),
                    cash(R.string.worth),
                ),
                other.map { row(it, it.reason.cell()) },
                sumRow(R.string.total, 5, 4 to k.wastedValue + k.givenValue),
                4,
                k.wastedValue + k.givenValue,
            ),
            Part.Text(say(R.string.stock_is_no_expense)),
        )
    }

    private fun labour(): List<Part> {
        val k = s.kitchen ?: return emptyList()
        val deals = b.contracts.filter { it.kind == ContractKind.LABOUR && it.status.binds }
        return listOf(
            table(
                R.string.contracts,
                listOf(
                    c(R.string.name, 1.6f),
                    c(R.string.what_is_agreed, 1.6f),
                    cash(R.string.agreed),
                    cash(R.string.paid),
                ),
                deals.map { d ->
                    listOf(
                        b.vendor(d.vendorId)?.name.cell(),
                        d.title.cell(),
                        d.agreed.cell(),
                        b.vendorLine(d.vendorId)?.paid.cell(),
                    )
                },
            ),
            table(
                R.string.helpers,
                listOf(
                    c(R.string.name, 1.6f),
                    c(R.string.people, .8f, true),
                    c(R.string.full_days, .8f, true),
                    c(R.string.half_days, .8f, true),
                    cash(R.string.earned),
                    cash(R.string.billed),
                ),
                k.byWorker.map { x ->
                    listOf(
                        x.worker.name.cell(),
                        x.worker.headcount.cell(),
                        x.days.cell(),
                        x.halfDays.cell(),
                        (if (x.included) null else x.earned)?.cell() ?: words(R.string.in_the_contract),
                        x.posted.cell(),
                    )
                },
                sumRow(R.string.total, 6, 4 to k.wagesEarned, 5 to k.byWorker.sumMoney { it.posted }),
                4,
                k.wagesEarned,
            ),
        )
    }

    private fun catering(): List<Part> {
        val root = Catalogue.categoryId(b.wedding.id, "catering")
        val l = b.byChild(root).toList().sortedByDescending { it.second.actual.paise }
        val sum = b.categoryLine(root)?.sum ?: Sum()
        val n = b.wedding.guestsExpected?.takeIf { it > 0 }
        val plates = s.plans?.list("plates").orEmpty()
        return listOf(
            table(
                R.string.report_catering,
                listOf(c(R.string.kind, 1.8f), cash(R.string.spent), cash(R.string.paid), cash(R.string.due)),
                l.map { (x, m) -> listOf(x.name().cell(), m.actual.cell(), m.paid.cell(), m.due.cell()) },
                sumRow(R.string.total, 4, 1 to sum.actual, 2 to sum.paid, 3 to sum.due),
                1,
                sum.actual,
            ),
            Part.Facts(
                say(R.string.cost_per_guest),
                listOf(
                    say(R.string.guests) to n.cell(),
                    say(R.string.cost_per_guest) to n?.let { sum.actual.share(1, it.toLong()) }.cell(),
                    say(R.string.budget) to b.category(root)?.cap.cell(),
                    say(R.string.remaining) to b.category(root)?.cap?.minus(sum.actual).cell(),
                ),
            ),
            table(
                R.string.meals_and_plates,
                listOf(
                    c(R.string.meal, 1.6f),
                    c(R.string.guaranteed_plates, 1f, true),
                    c(R.string.plates_served, 1f, true),
                    cash(R.string.price_per_plate),
                ),
                plates.map { p -> listOf(p.title.cell(), p.count.cell(), p.target.cell(), p.amount.cell()) },
            ),
        )
    }

    private fun guests(): List<Part> {
        val g = s.guests ?: return emptyList()
        return listOf(
            table(
                R.string.by_ceremony,
                listOf(
                    c(R.string.ceremony, 1.8f),
                    c(R.string.invited, 1f, true),
                    c(R.string.coming, 1f, true),
                    c(R.string.no_answer, 1f, true),
                    c(R.string.arrived, 1f, true),
                ),
                g.byCeremony.map { x ->
                    listOf(
                        x.ceremony.name().cell(),
                        x.invited.cell(),
                        x.attending.cell(),
                        x.waiting.cell(),
                        x.arrived.cell(),
                    )
                },
            ),
            table(
                R.string.report_guests,
                listOf(
                    c(R.string.family, 1.8f),
                    c(R.string.city),
                    c(R.string.side),
                    c(R.string.phone, 1.1f),
                    c(R.string.seats, .6f, true),
                    c(R.string.answer, .9f),
                ),
                g.households.map { h ->
                    listOf(
                        h.name.cell(),
                        h.city.cell(),
                        h.side.name().cell(),
                        h.phone.cell(),
                        h.seats.cell(),
                        say(
                                when (g.answer(h)) {
                                    Rsvp.YES -> R.string.coming
                                    Rsvp.NO -> R.string.not_coming
                                    Rsvp.MAYBE -> R.string.maybe
                                    Rsvp.PENDING -> R.string.no_answer
                                }
                            )
                            .cell(),
                    )
                },
            ),
        )
    }

    private fun stay(): List<Part> {
        val x = s.things ?: return emptyList()
        val g = s.guests
        return listOf(
            table(
                R.string.rooms,
                listOf(
                    c(R.string.hotel, 1.5f),
                    c(R.string.room, .8f),
                    c(R.string.family, 1.8f),
                    c(R.string.people, .7f, true),
                    c(R.string.from_, 1f),
                    c(R.string.until, 1f),
                ),
                x.stays
                    .filter { it.status != StayStatus.CANCELLED }
                    .sortedBy { it.from }
                    .map { t ->
                        val r = x.rooms.find { it.id == t.roomId }
                        listOf(
                            x.hotels.find { it.id == r?.hotelId }?.name.cell(),
                            r?.number.cell(),
                            g?.household(t.householdId)?.name.cell(),
                            t.people.cell(),
                            t.from.cell(),
                            t.to.cell(),
                        )
                    },
            ),
            table(
                R.string.pickups_and_trips,
                listOf(
                    c(R.string.date, 1.15f),
                    c(R.string.time, .8f),
                    c(R.string.from_place, 1.5f),
                    c(R.string.family, 1.6f),
                    c(R.string.people, .7f, true),
                    c(R.string.vehicle, 1.2f),
                    c(R.string.driver, 1.1f),
                ),
                x.trips
                    .filter { it.status != TripStatus.CANCELLED }
                    .map { t ->
                        val v = x.vehicle(t.vehicleId)
                        listOf(
                            t.date.cell(),
                            time(t.time).cell(),
                            listOf(t.fromPlace, t.reference).filter { it.isNotBlank() }.joinToString(" · ").cell(),
                            g?.household(t.householdId)?.name.cell(),
                            t.people.cell(),
                            v?.name.cell(),
                            v?.driver.cell(),
                        )
                    },
            ),
        )
    }

    private fun shopping(): List<Part> {
        val x = s.things ?: return emptyList()
        return listOf(
            table(
                R.string.report_shopping,
                listOf(
                    c(R.string.what_is_it, 1.8f),
                    c(R.string.how_many, .7f, true),
                    c(R.string.shop_or_tailor, 1.3f),
                    c(R.string.ceremony, 1.2f),
                    cash(R.string.estimate),
                    cash(R.string.price),
                ),
                x.shopping
                    .filter { it.status != ShoppingStatus.RETURNED }
                    .map { i ->
                        listOf(
                            i.name.cell(),
                            i.quantity.cell(),
                            b.vendor(i.vendorId)?.name.cell(),
                            (i.ceremonyId?.let { b.ceremony(it).name() } ?: "").cell(),
                            i.estimate?.times(i.quantity).cell(),
                            i.expenseId?.let(b::expense)?.let(b::net).cell(),
                        )
                    },
            ),
            Part.Text(say(R.string.estimates_are_no_expense)),
        )
    }

    private fun tasks(): List<Part> {
        val p = s.plans ?: return emptyList()
        val cues =
            p.list("run")
                .sortedWith(
                    compareBy(
                        { it.date ?: b.ceremony(it.ceremonyId)?.date ?: LocalDate.MAX },
                        {
                            it.time?.let { t -> if (t.hour < 4) t.toSecondOfDay() + 86_400 else t.toSecondOfDay() }
                                ?: Int.MAX_VALUE
                        },
                    )
                )
        return listOf(
            table(
                R.string.open_tasks,
                listOf(
                    c(R.string.due_date, 1.15f),
                    c(R.string.task, 2.2f),
                    c(R.string.ceremony, 1.3f),
                    c(R.string.assigned_to, 1.2f),
                ),
                p.open.map { t ->
                    listOf(
                        t.dueOn.cell(),
                        t.title.cell(),
                        (t.ceremonyId?.let { b.ceremony(it).name() } ?: t.area).cell(),
                        b.member(t.memberId)?.name.cell(),
                    )
                },
            ),
            table(
                R.string.run_sheet,
                listOf(
                    c(R.string.date, 1.15f),
                    c(R.string.time, .8f),
                    c(R.string.what_happens, 2f),
                    c(R.string.ceremony, 1.3f),
                    c(R.string.responsible, 1.2f),
                ),
                cues.map { t ->
                    listOf(
                        (t.date ?: b.ceremony(t.ceremonyId)?.date).cell(),
                        time(t.time).cell(),
                        t.title.cell(),
                        (t.ceremonyId?.let { b.ceremony(it).name() } ?: "").cell(),
                        t.person.cell(),
                    )
                },
            ),
            Part.Facts(
                say(R.string.overview),
                listOf(
                    say(R.string.done) to p.done.size.cell(),
                    say(R.string.open_) to p.open.size.cell(),
                    say(R.string.overdue) to p.overdue.size.cell(),
                ),
            ),
        )
    }

    /** Private, and therefore on its own page that no other report mentions. */
    private fun mahr(): List<Part> {
        val m = s.papers?.mahr?.takeIf { choice.mahr } ?: return listOf(Part.Text(say(R.string.no_entries)))
        fun part(p: MahrPart) =
            listOf(
                say(if (p == MahrPart.PROMPT) R.string.mahr_prompt else R.string.mahr_deferred).cell(),
                m.agreed(p).cell(),
                m.paid(p).cell(),
                m.open(p).cell(),
            )
        return listOf(
            table(
                R.string.report_mahr,
                listOf(c(R.string.part, 1.6f), cash(R.string.agreed), cash(R.string.paid), cash(R.string.open_)),
                MahrPart.entries.map(::part),
                sumRow(R.string.total, 4, 1 to m.agreed, 2 to m.paid, 3 to m.open),
                1,
                m.agreed,
            ),
            table(
                R.string.payments,
                listOf(c(R.string.date), c(R.string.part, 1.4f), c(R.string.note, 1.8f), cash(R.string.amount)),
                m.payments
                    .sortedBy { it.date }
                    .map { p ->
                        listOf(
                            p.date.cell(),
                            say(if (p.part == MahrPart.PROMPT) R.string.mahr_prompt else R.string.mahr_deferred).cell(),
                            p.note.cell(),
                            p.amount.cell(),
                        )
                    },
            ),
            Part.Text(say(R.string.mahr_is_private)),
        )
    }
}

private typealias Source_ = com.wedledger.core.model.Source
