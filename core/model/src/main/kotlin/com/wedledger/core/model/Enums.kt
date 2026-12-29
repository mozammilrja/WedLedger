package com.wedledger.core.model

/** Who manages the wedding in this app. Nobody ever has to enter anything about the other family. */
enum class Mode {
    GROOM,
    BRIDE,
    BOTH,
    INDEPENDENT;

    /**
     * The side a new record gets. In [BOTH] the user can choose; nothing is divided between the families unless they
     * say so.
     */
    val defaultSide
        get() =
            when (this) {
                GROOM -> Side.GROOM
                BRIDE -> Side.BRIDE
                BOTH -> Side.SHARED
                INDEPENDENT -> Side.OWN
            }

    /** Records of only the other family stay stored when the mode changes, but aren't shown or counted. */
    fun shows(side: Side) =
        when (this) {
            GROOM -> side != Side.BRIDE
            BRIDE -> side != Side.GROOM
            else -> true
        }
}

enum class Side {
    GROOM,
    BRIDE,
    SHARED,
    OWN,
}

enum class WeddingStatus {
    ACTIVE,
    CLOSED,
    ARCHIVED,
}

enum class CeremonyStatus {
    PLANNED,
    DONE,
    CANCELLED,
}

/** What an expense is, for the separate lines of the settlement. */
enum class Nature {
    OPERATIONAL,
    DONATION,
}

/** Where an expense came from; with its source id it can only be posted once. */
enum class Source {
    MANUAL,
    SCAN,
    VOICE,
    GROCERY,
    LABOUR,
    EQUIPMENT,
    SHOPPING,
    JEWELLERY,
    GIFT,
    STAY,
    TRANSPORT,
    DEPOSIT,
    REGISTER,
    SCHEDULE,
}

enum class EntryStatus {
    ACTIVE,
    REVERSED,
}

enum class Method {
    UPI,
    BANK,
    CASH,
    CHEQUE,
    DRAFT,
    CARD,
    OTHER,
}

enum class AccountKind {
    CASH,
    BANK,
    UPI,
    CARD,
    WALLET,
}

/**
 * Who the money of a payment came from: a wedding account, a relative's own pocket (to be paid back), or a deposit the
 * vendor kept.
 */
enum class Funding {
    ACCOUNT,
    MEMBER,
    DEPOSIT,
}

/**
 * CLEARED: seen in the bank or cash book. UNVERIFIED: given, but only known from a screenshot or from memory. AWAITING:
 * a post-dated cheque; no money has moved. Only the first two count as paid.
 */
enum class PaymentStatus {
    CLEARED,
    UNVERIFIED,
    AWAITING,
    BOUNCED,
    REVERSED;

    val counts
        get() = this == CLEARED || this == UNVERIFIED
}

enum class CreditKind {
    RETURN,
    CANCELLATION,
    DISCOUNT,
    CORRECTION,
}

enum class RefundStatus {
    EXPECTED,
    RECEIVED,
    CANCELLED,
}

enum class DepositEnd {
    RETURNED,
    KEPT,
}

enum class BudgetChangeKind {
    TOTAL,
    CAP,
    MOVE,
    RESERVE,
    RESERVE_DRAW,
}

enum class Approval {
    APPLIED,
    PENDING,
    DECLINED,
}

enum class VendorKind {
    VENDOR,
    SUPPLIER,
}

enum class VendorStage {
    ENQUIRY,
    SHORTLISTED,
    BOOKED,
    COMPLETED,
    CANCELLED,
    STANDBY,
}

enum class ContractKind {
    VENDOR,
    LABOUR,
}

enum class ContractStatus {
    DRAFT,
    SIGNED,
    COMPLETED,
    CANCELLED;

    val binds
        get() = this == SIGNED || this == COMPLETED
}

enum class QuoteStatus {
    OPEN,
    CHOSEN,
    DECLINED,
}

enum class Repeat {
    NONE,
    WEEKLY,
    MONTHLY,
}

enum class MemberRole {
    OWNER,
    APPROVER,
    EDITOR,
    VIEWER,
}

enum class Direction {
    RECEIVED,
    GIVEN,
}

enum class GiftKind {
    CASH,
    DIGITAL,
    PHYSICAL,
    JEWELLERY,
    VOUCHER;

    val isMoney
        get() = this == CASH || this == DIGITAL
}

enum class MahrPart {
    PROMPT,
    DEFERRED,
}

enum class AgeGroup {
    ADULT,
    CHILD,
    INFANT,
}

enum class Diet {
    VEG,
    NON_VEG,
    HALAL,
    JAIN,
    VEGAN,
    EGG,
    OTHER,
}

enum class Rsvp {
    PENDING,
    YES,
    NO,
    MAYBE,
}

enum class Channel {
    WHATSAPP,
    SMS,
    EMAIL,
    CARD,
    CALL,
}

enum class SendStatus {
    QUEUED,
    SENT,
    DELIVERED,
    FAILED,
}

enum class PurchaseStatus {
    POSTED,
    REVERSED,
}

enum class NeedSource {
    MANUAL,
    SCAN,
    RECIPE,
    CALCULATOR,
}

/** Every way stock can change. Plus and minus are fixed by the kind; only [ADJUSTED] can go either way. */
enum class MoveKind(val sign: Int) {
    OPENING(1),
    RECEIVED(1),
    RETURNED_TO_STORE(1),
    TRANSFER_IN(1),
    CONSUMED(-1),
    RETURNED_TO_SUPPLIER(-1),
    WASTED(-1),
    DAMAGED(-1),
    GIVEN_AWAY(-1),
    TRANSFER_OUT(-1),
    ADJUSTED(0),
}

enum class ReservationStatus {
    ACTIVE,
    RELEASED,
    USED,
}

enum class PayBasis {
    FIXED,
    DAILY,
    HOURLY,
}

enum class Mark {
    FULL,
    HALF,
    HOURS,
    ABSENT,
}

enum class MealKind {
    BREAKFAST,
    LUNCH,
    SNACKS,
    DINNER,
    BEVERAGES,
}

enum class CateringModel {
    SELF_MANAGED,
    FULL_SERVICE,
    HYBRID,
    COMMUNITY,
}

enum class ShoppingStatus {
    TO_BUY,
    ORDERED,
    READY,
    BOUGHT,
    RETURNED,
    EXCHANGED,
}

enum class ShoppingSection {
    ATTIRE,
    FOOTWEAR,
    ACCESSORY,
    COSMETIC,
    TAILORING,
    HOUSEHOLD,
    GIFTING,
    OTHER,
}

enum class ForWhom {
    BRIDE,
    GROOM,
    BRIDE_FAMILY,
    GROOM_FAMILY,
    FAMILY,
    GUESTS,
}

enum class Metal {
    GOLD,
    SILVER,
    PLATINUM,
    DIAMOND,
    GEMSTONE,
    OTHER,
}

enum class MakingMode {
    PER_GRAM,
    PERCENT,
    FLAT,
}

enum class Ownership {
    OWNED,
    BORROWED,
    RENTED,
    PROVIDED,
}

enum class TripKind {
    PICKUP,
    DROP,
    SHUTTLE,
    PROCESSION,
    LOCAL,
}

enum class TripStatus {
    PLANNED,
    ON_THE_WAY,
    DONE,
    CANCELLED,
}

enum class StayStatus {
    PLANNED,
    CHECKED_IN,
    CHECKED_OUT,
    CANCELLED,
}

enum class Priority {
    LOW,
    NORMAL,
    HIGH,
}

enum class DocKind {
    BILL,
    RECEIPT,
    CONTRACT,
    QUOTE,
    IDENTITY,
    REGISTRATION,
    NIKAHNAMA,
    INVITATION,
    PHOTO,
    INSURANCE,
    GUEST_LIST,
    GROCERY_LIST,
    STATEMENT,
    OTHER,
}

enum class ScanKind {
    GROCERY_BILL,
    GROCERY_LIST,
    CATERING_BILL,
    JEWELLERY_BILL,
    CLOTHING_BILL,
    QUOTATION,
    CONTRACT,
    PAYMENT_RECEIPT,
    UPI_SCREENSHOT,
    BANK_STATEMENT,
    GUEST_LIST,
    INVITATION,
    GIFT_ENVELOPE,
    NIKAHNAMA,
    MAHR_AGREEMENT,
    HANDWRITTEN,
    OTHER,
}

/** A scan never becomes an expense by itself: it stays a draft until it is checked and confirmed. */
enum class ScanStatus {
    NEW,
    REVIEW,
    UNREADABLE,
    POSTED,
    DISCARDED,
}
