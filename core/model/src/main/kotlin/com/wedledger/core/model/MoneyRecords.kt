package com.wedledger.core.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.serialization.Serializable

/*
 * The records of the app. They are Room entities and at the same time what the engines calculate with, so there is one definition of everything.
 *
 * Links between records of one wedding go through (weddingId, id), not id alone: the database itself refuses, for example, a payment of one
 * wedding on an expense of another. Money is never deleted: a wrong entry is reversed and stays in the history.
 */

@Entity(tableName = "weddings")
data class Wedding(
    @PrimaryKey val id: String,
    val title: String,
    val partnerOne: String = "",
    val partnerTwo: String = "",
    val mode: Mode = Mode.INDEPENDENT,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val city: String = "",
    val venue: String = "",
    /** Null: no budget set yet, which isn't the same as a budget of zero. */
    val budget: Money? = null,
    val reserve: Money? = null,
    val traditions: String = "",
    val note: String = "",
    val coverId: String? = null,
    val guestsExpected: Int? = null,
    val partnerOnePhone: String = "",
    val partnerTwoPhone: String = "",
    val cateringModel: CateringModel? = null,
    val status: WeddingStatus = WeddingStatus.ACTIVE,
    val closedAt: Long? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

@Entity(
    tableName = "members",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "id", unique = true)],
)
data class Member(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val name: String,
    val relation: String = "",
    val phone: String = "",
    val role: MemberRole = MemberRole.VIEWER,
    val archived: Boolean = false,
    val createdAt: Long = 0,
)

@Entity(
    tableName = "accounts",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "id", unique = true)],
)
data class Account(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val name: String,
    val kind: AccountKind,
    val last4: String = "",
    val handle: String = "",
    val opening: Money = Money.ZERO,
    val isDefault: Boolean = false,
    val archived: Boolean = false,
    val position: Int = 0,
    val createdAt: Long = 0,
)

@Entity(
    tableName = "ceremonies",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "id", unique = true)],
)
data class Ceremony(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val name: String,
    val nameHi: String = "",
    val templateKey: String = "",
    val tradition: String = "",
    val date: LocalDate? = null,
    val startTime: LocalTime? = null,
    val endTime: LocalTime? = null,
    val venue: String = "",
    val address: String = "",
    val capacity: Int? = null,
    val guestsExpected: Int? = null,
    val guestsServed: Int? = null,
    val budget: Money? = null,
    val dressCode: String = "",
    val note: String = "",
    val status: CeremonyStatus = CeremonyStatus.PLANNED,
    val position: Int = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

@Entity(
    tableName = "categories",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "id", unique = true)],
)
data class Category(
    @PrimaryKey val id: String,
    val weddingId: String,
    val name: String,
    val nameHi: String = "",
    val key: String = "",
    val icon: String = "",
    val parentId: String? = null,
    val nature: Nature = Nature.OPERATIONAL,
    val cap: Money? = null,
    val locked: Boolean = false,
    val ceremonyId: String? = null,
    val archived: Boolean = false,
    val position: Int = 0,
)

/** The history of the budget. A change that waits for the other family's consent is PENDING and has no effect. */
@Entity(
    tableName = "budget_changes",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId")],
)
data class BudgetChange(
    @PrimaryKey val id: String,
    val weddingId: String,
    val kind: BudgetChangeKind,
    val categoryId: String? = null,
    val toCategoryId: String? = null,
    val before: Money? = null,
    val after: Money? = null,
    val amount: Money = Money.ZERO,
    val reason: String = "",
    val requestedBy: String = "",
    val decidedBy: String = "",
    val status: Approval = Approval.APPLIED,
    val at: Long = 0,
    val decidedAt: Long? = null,
)

@Entity(
    tableName = "vendors",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "id", unique = true)],
)
data class Vendor(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val kind: VendorKind,
    val name: String,
    val trade: String = "",
    val contact: String = "",
    val phone: String = "",
    val altPhone: String = "",
    val email: String = "",
    val address: String = "",
    val city: String = "",
    val gstin: String = "",
    val upi: String = "",
    val stage: VendorStage = VendorStage.ENQUIRY,
    val rating: Int? = null,
    val ratingNote: String = "",
    val mobiliseHours: Int? = null,
    val note: String = "",
    val signedOffAt: Long? = null,
    val archived: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

@Entity(
    tableName = "quotes",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Vendor::class, ["weddingId", "id"], ["weddingId", "vendorId"]),
        ],
    indices = [Index("weddingId", "id", unique = true), Index("weddingId", "vendorId")],
)
data class Quote(
    @PrimaryKey val id: String,
    val weddingId: String,
    val vendorId: String,
    /** What is compared: quotes with the same subject stand side by side. */
    val subject: String,
    val categoryId: String? = null,
    val ceremonyId: String? = null,
    val base: Money,
    val taxBp: Int = 0,
    val taxIncluded: Boolean = false,
    val validTill: LocalDate? = null,
    val status: QuoteStatus = QuoteStatus.OPEN,
    val note: String = "",
    val createdAt: Long = 0,
) {
    companion object
}

@Entity(
    tableName = "quote_lines",
    foreignKeys = [ForeignKey(Quote::class, ["weddingId", "id"], ["weddingId", "quoteId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "quoteId")],
)
data class QuoteLine(
    @PrimaryKey val id: String,
    val weddingId: String,
    val quoteId: String,
    val label: String,
    val amount: Money = Money.ZERO,
    val included: Boolean = true,
    val position: Int = 0,
)

@Entity(
    tableName = "contracts",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Vendor::class, ["weddingId", "id"], ["weddingId", "vendorId"]),
        ],
    indices = [Index("weddingId", "id", unique = true), Index("weddingId", "vendorId")],
)
data class Contract(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val vendorId: String,
    val kind: ContractKind = ContractKind.VENDOR,
    val title: String,
    val number: String = "",
    val agreed: Money,
    val categoryId: String? = null,
    val ceremonyId: String? = null,
    val status: ContractStatus = ContractStatus.DRAFT,
    val signedOn: LocalDate? = null,
    val cancellationTerms: String = "",
    val overtimeTerms: String = "",
    val otherTerms: String = "",
    /** A cook's fixed price often includes the helpers. Workers in it then never get wages on top. */
    val includesHelpers: Boolean = false,
    val crewSize: Int? = null,
    val documentId: String? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

@Entity(
    tableName = "expenses",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Category::class, ["weddingId", "id"], ["weddingId", "categoryId"]),
            ForeignKey(Ceremony::class, ["weddingId", "id"], ["weddingId", "ceremonyId"]),
            ForeignKey(Vendor::class, ["weddingId", "id"], ["weddingId", "vendorId"]),
            ForeignKey(Contract::class, ["weddingId", "id"], ["weddingId", "contractId"]),
        ],
    indices =
        [
            Index("weddingId", "id", unique = true),
            Index("weddingId", "date"),
            Index("weddingId", "categoryId"),
            Index("weddingId", "ceremonyId"),
            Index("weddingId", "vendorId"),
            Index("weddingId", "contractId"),
            // One posting per source, for example one expense per grocery invoice. Manual entries have no source id,
            // and SQLite lets any number of nulls through.
            Index("weddingId", "source", "sourceId", unique = true),
        ],
)
data class Expense(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val title: String,
    val amount: Money,
    val date: LocalDate,
    val categoryId: String,
    val ceremonyId: String? = null,
    val vendorId: String? = null,
    val contractId: String? = null,
    val workerId: String? = null,
    val nature: Nature = Nature.OPERATIONAL,
    val source: Source = Source.MANUAL,
    val sourceId: String? = null,
    val invoiceNo: String = "",
    val taxBp: Int? = null,
    val tax: Money? = null,
    val billed: Boolean = false,
    val dueOn: LocalDate? = null,
    val held: Money = Money.ZERO,
    val holdReason: String = "",
    /** #labels, separated by spaces. */
    val tags: String = "",
    val note: String = "",
    val documentId: String? = null,
    val status: EntryStatus = EntryStatus.ACTIVE,
    val reversedAt: Long? = null,
    val reversalReason: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

@Entity(
    tableName = "expense_lines",
    foreignKeys = [ForeignKey(Expense::class, ["weddingId", "id"], ["weddingId", "expenseId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "expenseId")],
)
data class ExpenseLine(
    @PrimaryKey val id: String,
    val weddingId: String,
    val expenseId: String,
    val name: String,
    val quantity: String = "",
    val unit: String = "",
    val rate: Money? = null,
    val amount: Money,
    val position: Int = 0,
)

/** How a shared expense is divided, only where the user said so. The parts add up to the expense. */
@Entity(
    tableName = "expense_splits",
    foreignKeys = [ForeignKey(Expense::class, ["weddingId", "id"], ["weddingId", "expenseId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "expenseId", "side", unique = true)],
)
data class ExpenseSplit(
    @PrimaryKey val id: String,
    val weddingId: String,
    val expenseId: String,
    val side: Side,
    val amount: Money,
)

/** Lowers what an expense really cost: goods taken back, a cancelled service, a later discount. */
@Entity(
    tableName = "credits",
    foreignKeys = [ForeignKey(Expense::class, ["weddingId", "id"], ["weddingId", "expenseId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "expenseId")],
)
data class Credit(
    @PrimaryKey val id: String,
    val weddingId: String,
    val expenseId: String,
    val kind: CreditKind,
    val amount: Money,
    val date: LocalDate,
    val reason: String = "",
    val at: Long = 0,
)

/**
 * A payment on the calendar: a contract's instalment, a bill's due date, a weekly retainer. It is a plan; only a
 * [Payment] is money.
 */
@Entity(
    tableName = "milestones",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Vendor::class, ["weddingId", "id"], ["weddingId", "vendorId"]),
        ],
    indices = [Index("weddingId", "id", unique = true), Index("weddingId", "dueOn"), Index("weddingId", "vendorId")],
)
data class Milestone(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val title: String,
    val amount: Money,
    val dueOn: LocalDate? = null,
    val vendorId: String? = null,
    val contractId: String? = null,
    val expenseId: String? = null,
    val categoryId: String? = null,
    val ceremonyId: String? = null,
    val repeat: Repeat = Repeat.NONE,
    val waived: Boolean = false,
    val remind: Boolean = true,
    val position: Int = 0,
    val createdAt: Long = 0,
)

@Entity(
    tableName = "payments",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Account::class, ["weddingId", "id"], ["weddingId", "accountId"]),
            ForeignKey(Vendor::class, ["weddingId", "id"], ["weddingId", "vendorId"]),
            ForeignKey(Member::class, ["weddingId", "id"], ["weddingId", "memberId"]),
        ],
    indices =
        [
            Index("weddingId", "id", unique = true),
            Index("weddingId", "date"),
            Index("weddingId", "accountId"),
            Index("weddingId", "vendorId"),
            Index("weddingId", "memberId"),
            Index("weddingId", "reference"),
        ],
)
data class Payment(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val amount: Money,
    val date: LocalDate,
    val method: Method,
    val payee: String,
    val funding: Funding = Funding.ACCOUNT,
    val accountId: String? = null,
    val memberId: String? = null,
    val depositId: String? = null,
    val vendorId: String? = null,
    val workerId: String? = null,
    val milestoneId: String? = null,
    val ceremonyId: String? = null,
    val reference: String = "",
    val status: PaymentStatus = PaymentStatus.CLEARED,
    val chequeDate: LocalDate? = null,
    val emiMonths: Int? = null,
    val emiPaid: Int? = null,
    val emiAmount: Money? = null,
    val ackBy: String = "",
    val ackOn: LocalDate? = null,
    val note: String = "",
    val documentId: String? = null,
    val reversedAt: Long? = null,
    val reversalReason: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

/** Says which expense a payment was for. What isn't allocated is an advance, and is shown as such. */
@Entity(
    tableName = "allocations",
    foreignKeys =
        [
            ForeignKey(Payment::class, ["weddingId", "id"], ["weddingId", "paymentId"], ForeignKey.CASCADE),
            ForeignKey(Expense::class, ["weddingId", "id"], ["weddingId", "expenseId"], ForeignKey.CASCADE),
        ],
    indices = [Index("weddingId", "paymentId"), Index("weddingId", "expenseId")],
)
data class Allocation(
    @PrimaryKey val id: String,
    val weddingId: String,
    val paymentId: String,
    val expenseId: String,
    val amount: Money,
    val at: Long = 0,
    val releasedAt: Long? = null,
)

/** Money a vendor gives back. While it is only EXPECTED it isn't in any account. */
@Entity(
    tableName = "refunds",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Vendor::class, ["weddingId", "id"], ["weddingId", "vendorId"]),
            ForeignKey(Payment::class, ["weddingId", "id"], ["weddingId", "paymentId"]),
            ForeignKey(Account::class, ["weddingId", "id"], ["weddingId", "accountId"]),
        ],
    indices =
        [
            Index("weddingId"),
            Index("weddingId", "vendorId"),
            Index("weddingId", "paymentId"),
            Index("weddingId", "accountId"),
        ],
)
data class Refund(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val title: String,
    val amount: Money,
    /** The payment the money comes back from. */
    val paymentId: String,
    val vendorId: String? = null,
    val status: RefundStatus = RefundStatus.EXPECTED,
    val expectedOn: LocalDate? = null,
    val receivedOn: LocalDate? = null,
    val accountId: String? = null,
    val method: Method = Method.BANK,
    val reference: String = "",
    val note: String = "",
    val at: Long = 0,
)

/** Money left with a vendor as security. It stays the family's own until the vendor keeps part of it. */
@Entity(
    tableName = "deposits",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Vendor::class, ["weddingId", "id"], ["weddingId", "vendorId"]),
            ForeignKey(Account::class, ["weddingId", "id"], ["weddingId", "accountId"]),
        ],
    indices =
        [Index("weddingId", "id", unique = true), Index("weddingId", "vendorId"), Index("weddingId", "accountId")],
)
data class Deposit(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val title: String,
    val amount: Money,
    val paidOn: LocalDate,
    val accountId: String,
    val vendorId: String? = null,
    val method: Method = Method.BANK,
    val reference: String = "",
    val refundDue: LocalDate? = null,
    val ceremonyId: String? = null,
    val note: String = "",
    val status: EntryStatus = EntryStatus.ACTIVE,
    val at: Long = 0,
)

@Entity(
    tableName = "deposit_ends",
    foreignKeys = [ForeignKey(Deposit::class, ["weddingId", "id"], ["weddingId", "depositId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "depositId")],
)
data class DepositClose(
    @PrimaryKey val id: String,
    val weddingId: String,
    val depositId: String,
    val kind: DepositEnd,
    val amount: Money,
    val date: LocalDate,
    val accountId: String? = null,
    val expenseId: String? = null,
    val reason: String = "",
    val at: Long = 0,
)

/** Between the wedding's own accounts, such as cash taken from the bank. Never income or an expense. */
@Entity(
    tableName = "transfers",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Account::class, ["weddingId", "id"], ["weddingId", "fromId"]),
            ForeignKey(Account::class, ["weddingId", "id"], ["weddingId", "toId"]),
        ],
    indices = [Index("weddingId", "fromId"), Index("weddingId", "toId")],
)
data class Transfer(
    @PrimaryKey val id: String,
    val weddingId: String,
    val fromId: String,
    val toId: String,
    val amount: Money,
    val date: LocalDate,
    val reference: String = "",
    val note: String = "",
    val status: EntryStatus = EntryStatus.ACTIVE,
    val at: Long = 0,
)

@Entity(
    tableName = "loans",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Account::class, ["weddingId", "id"], ["weddingId", "accountId"]),
        ],
    indices = [Index("weddingId", "id", unique = true), Index("weddingId", "accountId")],
)
data class Loan(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val lender: String,
    val principal: Money,
    val rateBp: Int = 0,
    val months: Int = 0,
    val receivedOn: LocalDate,
    val accountId: String,
    val note: String = "",
    val status: EntryStatus = EntryStatus.ACTIVE,
    val at: Long = 0,
)

@Entity(
    tableName = "loan_repayments",
    foreignKeys =
        [
            ForeignKey(Loan::class, ["weddingId", "id"], ["weddingId", "loanId"], ForeignKey.CASCADE),
            ForeignKey(Account::class, ["weddingId", "id"], ["weddingId", "accountId"]),
        ],
    indices = [Index("weddingId", "loanId"), Index("weddingId", "accountId")],
)
data class LoanRepayment(
    @PrimaryKey val id: String,
    val weddingId: String,
    val loanId: String,
    val principal: Money,
    val interest: Money = Money.ZERO,
    val date: LocalDate,
    val accountId: String,
    val reference: String = "",
    val at: Long = 0,
)

/** Paying a relative back for what they paid out of their own pocket. */
@Entity(
    tableName = "reimbursements",
    foreignKeys =
        [
            ForeignKey(Member::class, ["weddingId", "id"], ["weddingId", "memberId"], ForeignKey.CASCADE),
            ForeignKey(Account::class, ["weddingId", "id"], ["weddingId", "accountId"]),
        ],
    indices = [Index("weddingId", "memberId"), Index("weddingId", "accountId")],
)
data class Reimbursement(
    @PrimaryKey val id: String,
    val weddingId: String,
    val memberId: String,
    val amount: Money,
    val date: LocalDate,
    val accountId: String,
    val method: Method = Method.UPI,
    val reference: String = "",
    val at: Long = 0,
)

/** What a relative promised to give. A promise isn't money: only a [ContributionReceipt] is. */
@Entity(
    tableName = "contributions",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "id", unique = true)],
)
data class Contribution(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val name: String,
    val memberId: String? = null,
    val pledged: Money,
    val pledgedOn: LocalDate? = null,
    val dueOn: LocalDate? = null,
    val purpose: String = "",
    val note: String = "",
    val cancelled: Boolean = false,
    val at: Long = 0,
)

@Entity(
    tableName = "contribution_receipts",
    foreignKeys =
        [
            ForeignKey(Contribution::class, ["weddingId", "id"], ["weddingId", "contributionId"], ForeignKey.CASCADE),
            ForeignKey(Account::class, ["weddingId", "id"], ["weddingId", "accountId"]),
        ],
    indices = [Index("weddingId", "contributionId"), Index("weddingId", "accountId")],
)
data class ContributionReceipt(
    @PrimaryKey val id: String,
    val weddingId: String,
    val contributionId: String,
    val amount: Money,
    val date: LocalDate,
    val accountId: String,
    val method: Method = Method.BANK,
    val reference: String = "",
    val at: Long = 0,
)

/** Voluntary gifts. Kept apart from expenses; a bought gift points to its expense instead of being counted again. */
@Entity(
    tableName = "gifts",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Account::class, ["weddingId", "id"], ["weddingId", "accountId"]),
        ],
    indices = [Index("weddingId", "id", unique = true), Index("weddingId", "accountId")],
)
data class Gift(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val direction: Direction,
    val kind: GiftKind,
    val person: String,
    val householdId: String? = null,
    val ceremonyId: String? = null,
    val occasion: String = "",
    val item: String = "",
    /** Money given. For objects it is only the family's own estimate, or null when nobody estimated it. */
    val value: Money? = null,
    val weightMg: Long? = null,
    /** The account cash gifts were put into. */
    val accountId: String? = null,
    val date: LocalDate,
    val envelopeNo: String = "",
    val thankedOn: LocalDate? = null,
    val returnGift: String = "",
    val returnGivenOn: LocalDate? = null,
    val expenseId: String? = null,
    val documentId: String? = null,
    val note: String = "",
    val status: EntryStatus = EntryStatus.ACTIVE,
    val at: Long = 0,
)

/** Mahr is private: never an expense, a gift or part of a shared report, and not drawn from the wedding's accounts. */
@Entity(
    tableName = "mahr",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "id", unique = true)],
)
data class Mahr(
    @PrimaryKey val id: String,
    val weddingId: String,
    val prompt: Money = Money.ZERO,
    val deferred: Money = Money.ZERO,
    val promptGoldMg: Long = 0,
    val deferredGoldMg: Long = 0,
    val otherItems: String = "",
    val agreedOn: LocalDate? = null,
    val deferredTerms: String = "",
    val note: String = "",
    val documentId: String? = null,
    val at: Long = 0,
)

@Entity(
    tableName = "mahr_payments",
    foreignKeys = [ForeignKey(Mahr::class, ["weddingId", "id"], ["weddingId", "mahrId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "mahrId")],
)
data class MahrPayment(
    @PrimaryKey val id: String,
    val weddingId: String,
    val mahrId: String,
    val part: MahrPart,
    val amount: Money = Money.ZERO,
    val goldMg: Long = 0,
    val goldRate: Money? = null,
    val date: LocalDate,
    val method: Method = Method.BANK,
    val reference: String = "",
    val note: String = "",
    val status: EntryStatus = EntryStatus.ACTIVE,
    val at: Long = 0,
)

/**
 * Every write gets an operation id made when the form opens. Saving the same form twice finds the id and changes
 * nothing.
 */
@Serializable
@Entity(tableName = "operations")
data class Operation(
    @PrimaryKey val id: String,
    val weddingId: String,
    val what: String,
    val recordId: String,
    val at: Long,
)

/** Who changed what, with the values before and after. Entries are only ever added. */
@Entity(
    tableName = "audit",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "at"), Index("weddingId", "recordId")],
)
data class AuditEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val weddingId: String,
    val at: Long,
    val record: String,
    val recordId: String,
    val action: String,
    val title: String,
    val before: String = "",
    val after: String = "",
    val reason: String = "",
)
