package com.wedledger.core.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

/** Something that is bought for the kitchen. Quantities of it are always kept in its [dimension]'s base unit. */
@Entity(
    tableName = "grocery_items",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "id", unique = true), Index("weddingId", "groupKey")],
)
data class GroceryItem(
    @PrimaryKey val id: String,
    val weddingId: String,
    val name: String,
    val nameHi: String = "",
    /** Regional and kitchen names, separated by commas; used to match handwritten lists. */
    val aliases: String = "",
    val groupKey: String,
    val dimension: Dimension,
    val lowStock: Qty? = null,
    val refRate: Money? = null,
    val refUnit: MeasureUnit? = null,
    val custom: Boolean = false,
    val archived: Boolean = false,
)

/** What one tin, sack or crate of this item holds. */
@Entity(
    tableName = "pack_sizes",
    foreignKeys = [ForeignKey(GroceryItem::class, ["weddingId", "id"], ["weddingId", "itemId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "itemId", "unit", "milli", unique = true)],
)
data class PackSize(
    @PrimaryKey val id: String,
    val weddingId: String,
    val itemId: String,
    val unit: MeasureUnit,
    val milli: Long,
    val label: String = "",
)

@Entity(
    tableName = "grocery_groups",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "key", unique = true)],
)
data class GroceryGroup(
    @PrimaryKey val id: String,
    val weddingId: String,
    val key: String,
    val name: String,
    val nameHi: String = "",
    val cap: Money? = null,
    val archived: Boolean = false,
    val position: Int = 0,
)

@Entity(
    tableName = "stores",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "id", unique = true)],
)
data class Store(
    @PrimaryKey val id: String,
    val weddingId: String,
    val name: String,
    val nameHi: String = "",
    val keeper: String = "",
    val archived: Boolean = false,
    val position: Int = 0,
)

/**
 * One line of what the kitchen needs. It is a plan and never an expense. [quantity] is null while a package size or
 * amount isn't known.
 */
@Entity(
    tableName = "needs",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(GroceryItem::class, ["weddingId", "id"], ["weddingId", "itemId"]),
        ],
    indices = [Index("weddingId", "itemId"), Index("weddingId", "sourceId")],
)
data class Need(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val itemId: String? = null,
    val name: String,
    val quantity: Qty? = null,
    val entered: String = "",
    val unit: MeasureUnit? = null,
    val ceremonyId: String? = null,
    val listName: String = "",
    val source: NeedSource = NeedSource.MANUAL,
    val sourceId: String? = null,
    val refRate: Money? = null,
    val picked: Boolean = false,
    val buyer: String = "",
    val dropped: Boolean = false,
    val note: String = "",
    val at: Long = 0,
)

/** A supplier's invoice. It is posted together with exactly one expense, in one transaction. */
@Entity(
    tableName = "purchases",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Vendor::class, ["weddingId", "id"], ["weddingId", "vendorId"]),
            ForeignKey(Expense::class, ["weddingId", "id"], ["weddingId", "expenseId"]),
        ],
    indices =
        [
            Index("weddingId", "id", unique = true),
            Index("weddingId", "vendorId"),
            Index("weddingId", "expenseId", unique = true),
        ],
)
data class Purchase(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val vendorId: String,
    val invoiceNo: String = "",
    val date: LocalDate,
    val ceremonyId: String? = null,
    val goods: Money,
    val discount: Money = Money.ZERO,
    val tax: Money = Money.ZERO,
    val freight: Money = Money.ZERO,
    val roundOff: Money = Money.ZERO,
    val total: Money,
    val expenseId: String,
    val status: PurchaseStatus = PurchaseStatus.POSTED,
    val documentId: String? = null,
    val note: String = "",
    val at: Long = 0,
)

@Entity(
    tableName = "purchase_lines",
    foreignKeys =
        [
            ForeignKey(Purchase::class, ["weddingId", "id"], ["weddingId", "purchaseId"], ForeignKey.CASCADE),
            ForeignKey(GroceryItem::class, ["weddingId", "id"], ["weddingId", "itemId"]),
        ],
    indices = [Index("weddingId", "id", unique = true), Index("weddingId", "purchaseId"), Index("weddingId", "itemId")],
)
data class PurchaseLine(
    @PrimaryKey val id: String,
    val weddingId: String,
    val purchaseId: String,
    val itemId: String,
    val name: String,
    /** As on the bill, for example "2.5" sacks. */
    val entered: String,
    val unit: MeasureUnit,
    val unitMilli: Long,
    val quantity: Qty,
    val rate: Money,
    val lineTotal: Money,
    /** The line with its share of discount, tax and freight: what the goods are worth in stock. */
    val cost: Money,
    val dueOn: LocalDate? = null,
    val position: Int = 0,
)

/**
 * One change of stock. Stock is the sum of its movements and nothing else; a mistake is corrected by another movement.
 */
@Entity(
    tableName = "stock_moves",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(GroceryItem::class, ["weddingId", "id"], ["weddingId", "itemId"]),
            ForeignKey(Store::class, ["weddingId", "id"], ["weddingId", "storeId"]),
            ForeignKey(PurchaseLine::class, ["weddingId", "id"], ["weddingId", "lineId"]),
        ],
    indices =
        [
            Index("weddingId", "itemId", "storeId"),
            Index("weddingId", "storeId"),
            Index("weddingId", "lineId"),
            Index("weddingId", "date"),
        ],
)
data class StockMove(
    @PrimaryKey val id: String,
    val weddingId: String,
    val itemId: String,
    val storeId: String,
    val kind: MoveKind,
    /** Signed: what leaves is negative. */
    val quantity: Qty,
    /** Signed, at average cost. */
    val value: Money,
    val date: LocalDate,
    val lineId: String? = null,
    /** The other half of a transfer. */
    val pairId: String? = null,
    val ceremonyId: String? = null,
    val batch: String = "",
    val expiry: LocalDate? = null,
    val reason: String = "",
    val person: String = "",
    val at: Long = 0,
)

@Entity(
    tableName = "reservations",
    foreignKeys =
        [
            ForeignKey(GroceryItem::class, ["weddingId", "id"], ["weddingId", "itemId"], ForeignKey.CASCADE),
            ForeignKey(Ceremony::class, ["weddingId", "id"], ["weddingId", "ceremonyId"], ForeignKey.CASCADE),
        ],
    indices = [Index("weddingId", "itemId"), Index("weddingId", "ceremonyId")],
)
data class Reservation(
    @PrimaryKey val id: String,
    val weddingId: String,
    val itemId: String,
    val ceremonyId: String,
    val quantity: Qty,
    val status: ReservationStatus = ReservationStatus.ACTIVE,
    val at: Long = 0,
)

/** A supplier's price, to compare before buying. */
@Entity(
    tableName = "supplier_rates",
    foreignKeys =
        [
            ForeignKey(Vendor::class, ["weddingId", "id"], ["weddingId", "vendorId"], ForeignKey.CASCADE),
            ForeignKey(GroceryItem::class, ["weddingId", "id"], ["weddingId", "itemId"], ForeignKey.CASCADE),
        ],
    indices = [Index("weddingId", "vendorId"), Index("weddingId", "itemId")],
)
data class SupplierRate(
    @PrimaryKey val id: String,
    val weddingId: String,
    val vendorId: String,
    val itemId: String,
    val rate: Money,
    val unit: MeasureUnit,
    val unitMilli: Long,
    val date: LocalDate,
    val note: String = "",
)

/**
 * A cook, helper or a group of helpers with one wage. Someone in a contract with a fixed price ([contractId] with
 * helpers included) earns nothing on top.
 */
@Entity(
    tableName = "workers",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Contract::class, ["weddingId", "id"], ["weddingId", "contractId"]),
        ],
    indices = [Index("weddingId", "id", unique = true), Index("weddingId", "contractId")],
)
data class Worker(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val name: String,
    val role: String = "",
    val phone: String = "",
    val headcount: Int = 1,
    val basis: PayBasis = PayBasis.DAILY,
    /** For the whole job, a day or an hour, per person. */
    val rate: Money = Money.ZERO,
    val halfRate: Money? = null,
    /** Per person and hour. */
    val overtimeRate: Money? = null,
    val contractId: String? = null,
    val ceremonyId: String? = null,
    val archived: Boolean = false,
    val at: Long = 0,
)

@Entity(
    tableName = "attendance",
    foreignKeys = [ForeignKey(Worker::class, ["weddingId", "id"], ["weddingId", "workerId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "workerId", "date", unique = true)],
)
data class Attendance(
    @PrimaryKey val id: String,
    val weddingId: String,
    val workerId: String,
    val date: LocalDate,
    val mark: Mark,
    val present: Int = 1,
    val minutes: Int = 0,
    val overtimeMinutes: Int = 0,
    val ceremonyId: String? = null,
    val note: String = "",
    val at: Long = 0,
)

/** Wages that were turned into an expense. The days up to [until] can't be posted again. */
@Entity(
    tableName = "wage_bills",
    foreignKeys =
        [
            ForeignKey(Worker::class, ["weddingId", "id"], ["weddingId", "workerId"], ForeignKey.CASCADE),
            ForeignKey(Expense::class, ["weddingId", "id"], ["weddingId", "expenseId"]),
        ],
    indices = [Index("weddingId", "workerId"), Index("weddingId", "expenseId", unique = true)],
)
data class WageBill(
    @PrimaryKey val id: String,
    val weddingId: String,
    val workerId: String,
    val from: LocalDate,
    val until: LocalDate,
    val amount: Money,
    val expenseId: String,
    val at: Long = 0,
)

@Entity(
    tableName = "rentals",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Vendor::class, ["weddingId", "id"], ["weddingId", "vendorId"]),
        ],
    indices = [Index("weddingId", "id", unique = true), Index("weddingId", "vendorId")],
)
data class Rental(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val name: String,
    val kind: String = "",
    val quantity: Int = 1,
    val rate: Money = Money.ZERO,
    val days: Int = 1,
    val vendorId: String? = null,
    val ceremonyId: String? = null,
    val depositId: String? = null,
    val takenOn: LocalDate? = null,
    val dueBack: LocalDate? = null,
    val returned: Int = 0,
    val damaged: Int = 0,
    val expenseId: String? = null,
    val note: String = "",
    val at: Long = 0,
) {
    val total
        get() = rate * quantity.toLong() * days.toLong()
}

@Entity(
    tableName = "dishes",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Ceremony::class, ["weddingId", "id"], ["weddingId", "ceremonyId"]),
        ],
    indices = [Index("weddingId", "id", unique = true), Index("weddingId", "ceremonyId")],
)
data class Dish(
    @PrimaryKey val id: String,
    val weddingId: String,
    val ceremonyId: String? = null,
    val name: String,
    val nameHi: String = "",
    val meal: MealKind = MealKind.DINNER,
    val course: String = "",
    val counter: String = "",
    val diet: Diet = Diet.VEG,
    val adults: Int = 0,
    val children: Int = 0,
    /** How much a child eats compared with an adult. */
    val childBp: Int = 5_000,
    val bufferBp: Int = 0,
    val perPlate: Money? = null,
    val note: String = "",
    val position: Int = 0,
    val at: Long = 0,
)

/**
 * [quantity] is enough for [perServings] servings, or the cook's own figure for the whole dish in [cookSays], which
 * then counts instead.
 */
@Entity(
    tableName = "recipe_lines",
    foreignKeys =
        [
            ForeignKey(Dish::class, ["weddingId", "id"], ["weddingId", "dishId"], ForeignKey.CASCADE),
            ForeignKey(GroceryItem::class, ["weddingId", "id"], ["weddingId", "itemId"]),
        ],
    indices = [Index("weddingId", "dishId"), Index("weddingId", "itemId")],
)
data class RecipeLine(
    @PrimaryKey val id: String,
    val weddingId: String,
    val dishId: String,
    val itemId: String,
    val quantity: Qty,
    val perServings: Int,
    val cookSays: Qty? = null,
    val note: String = "",
)
