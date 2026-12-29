package com.wedledger.core.inventory

import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.model.*
import java.time.LocalDate

data class KitchenRecords(
    val items: List<GroceryItem> = emptyList(),
    val groups: List<GroceryGroup> = emptyList(),
    val packs: List<PackSize> = emptyList(),
    val stores: List<Store> = emptyList(),
    val needs: List<Need> = emptyList(),
    val purchases: List<Purchase> = emptyList(),
    val lines: List<PurchaseLine> = emptyList(),
    val moves: List<StockMove> = emptyList(),
    val reservations: List<Reservation> = emptyList(),
    val rates: List<SupplierRate> = emptyList(),
    val workers: List<Worker> = emptyList(),
    val attendance: List<Attendance> = emptyList(),
    val wageBills: List<WageBill> = emptyList(),
    val rentals: List<Rental> = emptyList(),
    val dishes: List<Dish> = emptyList(),
    val recipes: List<RecipeLine> = emptyList(),
    val contracts: List<Contract> = emptyList(),
)

data class StockAt(val quantity: Qty = Qty.ZERO, val value: Money = Money.ZERO) {
    operator fun plus(m: StockMove) = StockAt(quantity + m.quantity, value + m.value)
}

/** One item through all its stages. Only [onHand] is in the store; what is needed or ordered isn't stock. */
data class ItemLine(
    val item: GroceryItem,
    val needed: Qty,
    val bought: Qty,
    val received: Qty,
    val returned: Qty,
    val consumed: Qty,
    val lost: Qty,
    val given: Qty,
    val onHand: Qty,
    val value: Money,
    val reserved: Qty,
    /** Bought but not delivered yet. */
    val pending: Qty,
) {
    val available
        get() = onHand - reserved

    val toBuy
        get() = (needed - bought + returned).orZeroIfNegative()

    val isLow
        get() = item.lowStock?.let { onHand < it } == true
}

data class LineState(val line: PurchaseLine, val received: Qty, val returned: Qty) {
    val pending
        get() = (line.quantity - received).orZeroIfNegative()

    val isComplete
        get() = pending.isZero
}

data class Batch(val batch: String, val expiry: LocalDate?, val quantity: Qty)

data class WorkerLine(
    val worker: Worker,
    val included: Boolean,
    val days: Int,
    val halfDays: Int,
    val overtimeMinutes: Int,
    val earned: Money,
    val posted: Money,
) {
    val toPost
        get() = earned - posted
}

data class DishNeed(val dish: Dish, val item: GroceryItem?, val line: RecipeLine, val quantity: Qty)

/**
 * The one place where stock, wages and kitchen needs are calculated. Stock is the sum of its movements; using it up
 * changes no expense, because the goods were already paid for or billed when they were bought.
 */
class Kitchen(val records: KitchenRecords, mode: Mode, val today: LocalDate) {
    private val r = records
    val items = r.items.filter { !it.archived }.sortedBy { it.name }
    val stores = r.stores.sortedBy { it.position }
    val purchases =
        r.purchases
            .filter { it.status == PurchaseStatus.POSTED && mode.shows(it.side) }
            .sortedWith(compareByDescending<Purchase> { it.date }.thenByDescending { it.at })
    val needs = r.needs.filter { !it.dropped && mode.shows(it.side) }
    val moves = r.moves.sortedWith(compareByDescending<StockMove> { it.date }.thenByDescending { it.at })
    val workers = r.workers.filter { mode.shows(it.side) }
    val rentals = r.rentals.filter { mode.shows(it.side) }
    val dishes = r.dishes.sortedBy { it.position }
    private val itemById = r.items.associateBy { it.id }
    private val posted = purchases.mapTo(HashSet()) { it.id }
    private val movesOf by lazy { r.moves.groupBy { it.itemId } }

    fun item(id: String?) = itemById[id]

    fun store(id: String?) = r.stores.find { it.id == id }

    fun packs(itemId: String) = r.packs.filter { it.itemId == itemId }

    // ---- stock
    private val at by lazy {
        r.moves.groupBy { it.itemId to it.storeId }.mapValues { (_, m) -> m.fold(StockAt(), StockAt::plus) }
    }

    fun stock(itemId: String, storeId: String): StockAt = at[itemId to storeId] ?: StockAt()

    fun stock(itemId: String): StockAt = movesOf[itemId]?.fold(StockAt(), StockAt::plus) ?: StockAt()

    val stockValue: Money by lazy { r.moves.sumMoney { it.value } }

    fun valueIn(storeId: String) = r.moves.filter { it.storeId == storeId }.sumMoney { it.value }

    private fun moved(vararg k: MoveKind) = r.moves.filter { it.kind in k }

    val received: Money by lazy { moved(MoveKind.RECEIVED, MoveKind.OPENING).sumMoney { it.value } }
    /** What was cooked, less what came back unopened. */
    val consumedValue: Money by lazy { -moved(MoveKind.CONSUMED, MoveKind.RETURNED_TO_STORE).sumMoney { it.value } }
    val wastedValue: Money by lazy { -moved(MoveKind.WASTED, MoveKind.DAMAGED).sumMoney { it.value } }
    val givenValue: Money by lazy { -moved(MoveKind.GIVEN_AWAY).sumMoney { it.value } }
    val sentBackValue: Money by lazy { -moved(MoveKind.RETURNED_TO_SUPPLIER).sumMoney { it.value } }
    val adjustedValue: Money by lazy { moved(MoveKind.ADJUSTED).sumMoney { it.value } }

    private val linesOf by lazy { r.lines.filter { it.purchaseId in posted }.groupBy { it.itemId } }
    private val movesOfLine by lazy { r.moves.filter { it.lineId != null }.groupBy { it.lineId } }

    fun state(l: PurchaseLine): LineState {
        val m = movesOfLine[l.id].orEmpty()
        return LineState(
            l,
            m.filter { it.kind == MoveKind.RECEIVED }.sumQty { it.quantity },
            -m.filter { it.kind == MoveKind.RETURNED_TO_SUPPLIER }.sumQty { it.quantity },
        )
    }

    fun linesOf(p: Purchase) = r.lines.filter { it.purchaseId == p.id }.sortedBy { it.position }.map(::state)

    val pendingLines: List<LineState> by lazy {
        r.lines
            .filter { it.purchaseId in posted }
            .map(::state)
            .filter { !it.isComplete }
            .sortedBy { it.line.dueOn ?: LocalDate.MAX }
    }

    val byItem: List<ItemLine> by lazy {
        val need = needs.filter { it.itemId != null }.groupBy { it.itemId }
        val held = r.reservations.filter { it.status == ReservationStatus.ACTIVE }.groupBy { it.itemId }
        r.items
            .filter { !it.archived || movesOf[it.id] != null }
            .map { i ->
                val m = movesOf[i.id].orEmpty()
                val l = linesOf[i.id].orEmpty()
                val s = stock(i.id)
                fun q(vararg k: MoveKind) = m.filter { it.kind in k }.sumQty { it.quantity }
                ItemLine(
                    i,
                    need[i.id].orEmpty().sumQty { it.quantity ?: Qty.ZERO },
                    l.sumQty { it.quantity },
                    q(MoveKind.RECEIVED),
                    -q(MoveKind.RETURNED_TO_SUPPLIER),
                    -q(MoveKind.CONSUMED, MoveKind.RETURNED_TO_STORE),
                    -q(MoveKind.WASTED, MoveKind.DAMAGED),
                    -q(MoveKind.GIVEN_AWAY),
                    s.quantity,
                    s.value,
                    held[i.id].orEmpty().sumQty { it.quantity },
                    l.sumQty { x -> state(x).pending },
                )
            }
            .sortedBy { it.item.name }
    }
    private val itemLines by lazy { byItem.associateBy { it.item.id } }

    fun line(itemId: String?) = itemLines[itemId]

    val inStock
        get() = byItem.filter { it.onHand.isPositive }

    val low
        get() = byItem.filter { it.isLow }

    /**
     * What is left of each delivery. Goods taken without naming a batch are counted from the one that expires first.
     */
    fun batches(itemId: String): List<Batch> {
        val m = movesOf[itemId].orEmpty()
        val left = LinkedHashMap<Pair<String, LocalDate?>, Qty>()
        m.filter { it.quantity.isPositive && it.kind != MoveKind.TRANSFER_IN }
            .sortedWith(compareBy({ it.expiry ?: LocalDate.MAX }, { it.date }))
            .forEach {
                val k = it.batch to it.expiry
                left[k] = (left[k] ?: Qty.ZERO) + it.quantity
            }
        for (o in
            m.filter { it.quantity.isNegative && it.kind != MoveKind.TRANSFER_OUT }.sortedBy { it.batch.isEmpty() }) {
            var out = -o.quantity
            for (k in left.keys.toList().sortedBy { if (o.batch.isNotEmpty() && it.first == o.batch) 0 else 1 }) {
                if (!out.isPositive) break
                val take = minOf(out, left.getValue(k))
                left[k] = left.getValue(k) - take
                out -= take
            }
        }
        return left.filterValues { it.isPositive }.map { (k, q) -> Batch(k.first, k.second, q) }
    }

    fun expiring(days: Long): List<Pair<GroceryItem, Batch>> =
        items
            .flatMap { i ->
                batches(i.id).filter { it.expiry != null && it.expiry <= today.plusDays(days) }.map { i to it }
            }
            .sortedBy { it.second.expiry }

    // ---- the plan
    fun rateOf(n: Need): Pair<Money, MeasureUnit>? {
        val i = item(n.itemId) ?: return null
        val rate = n.refRate ?: i.refRate ?: return null
        return rate to (i.refUnit ?: MeasureUnit.baseOf(i.dimension))
    }

    /** Null when the price or size of this item isn't known: an unknown amount isn't zero. */
    fun estimate(n: Need): Money? {
        val (rate, unit) = rateOf(n) ?: return null
        val size = unit.milli ?: packs(n.itemId!!).firstOrNull { it.unit == unit }?.milli ?: return null
        return n.quantity?.costAt(rate, size)
    }

    val estimated: Money by lazy { needs.sumMoney { estimate(it) ?: Money.ZERO } }
    val withoutEstimate: Int by lazy { needs.count { estimate(it) == null } }

    // ---- recipes
    /** People to cook for in hundred-millionths: children by their share, plus the reserve. */
    private fun servings(d: Dish): Long =
        Math.multiplyExact(Math.addExact(d.adults * 10_000L, d.children.toLong() * d.childBp), 10_000L + d.bufferBp)

    fun plates(d: Dish): Int = Math.toIntExact(Math.ceilDiv(servings(d), 100_000_000L))

    fun quantity(d: Dish, l: RecipeLine): Qty =
        l.cookSays ?: l.quantity.scale(servings(d), Math.multiplyExact(l.perServings.toLong(), 100_000_000L))

    fun needsOf(d: Dish): List<DishNeed> =
        r.recipes.filter { it.dishId == d.id }.map { DishNeed(d, item(it.itemId), it, quantity(d, it)) }

    /** All dishes together, one line per ingredient. */
    fun consolidated(of: List<Dish> = dishes): Map<GroceryItem, Qty> =
        of.flatMap(::needsOf)
            .filter { it.item != null }
            .groupBy { it.item!! }
            .mapValues { (_, n) -> n.sumQty { it.quantity } }

    // ---- wages
    private val contractById = r.contracts.associateBy { it.id }

    /** Someone who works under a fixed price that includes the helpers has already been paid for by that contract. */
    fun isIncluded(w: Worker) = contractById[w.contractId]?.let { it.includesHelpers && it.status.binds } == true

    private val daysOf by lazy { r.attendance.groupBy { it.workerId } }
    private val billsOf by lazy { r.wageBills.groupBy { it.workerId } }

    fun attendance(w: Worker) = daysOf[w.id].orEmpty().sortedByDescending { it.date }

    fun worker(w: Worker): WorkerLine {
        val d = attendance(w)
        val in_ = isIncluded(w)
        return WorkerLine(
            w,
            in_,
            d.count { it.mark == Mark.FULL },
            d.count { it.mark == Mark.HALF },
            d.sumOf { it.overtimeMinutes },
            if (in_) Money.ZERO else Wages.earned(w, d),
            billsOf[w.id].orEmpty().sumMoney { it.amount },
        )
    }

    val byWorker: List<WorkerLine> by lazy { workers.map(::worker) }
    val wagesEarned: Money by lazy { byWorker.sumMoney { it.earned } }

    /** Each figure calculated a second way. */
    val isSound: Boolean by lazy {
        at.values.none { it.quantity.isNegative || it.value.isNegative || (it.quantity.isZero && !it.value.isZero) } &&
            received + adjustedValue == stockValue + consumedValue + wastedValue + givenValue + sentBackValue &&
            r.moves
                .filter { it.pairId != null }
                .groupBy { minOf(it.id, it.pairId!!) }
                .values
                .all { p -> p.size == 2 && p.sumQty { it.quantity }.isZero && p.sumMoney { it.value }.isZero } &&
            r.moves.none { it.kind.sign != 0 && Integer.signum(it.quantity.milli.compareTo(0)) != it.kind.sign }
    }
}

object Wages {
    fun day(w: Worker, a: Attendance): Money {
        val people = a.present.toLong()
        val base =
            when (a.mark) {
                Mark.ABSENT -> return Money.ZERO
                Mark.FULL -> if (w.basis == PayBasis.DAILY) w.rate * people else Money.ZERO
                Mark.HALF -> if (w.basis == PayBasis.DAILY) (w.halfRate ?: w.rate.share(1, 2)) * people else Money.ZERO
                Mark.HOURS ->
                    if (w.basis == PayBasis.HOURLY) (w.rate * people).share(a.minutes.toLong(), 60) else Money.ZERO
            }
        return base + (w.overtimeRate?.let { (it * people).share(a.overtimeMinutes.toLong(), 60) } ?: Money.ZERO)
    }

    /** A fixed price is earned once, however many days it takes. */
    fun earned(w: Worker, days: List<Attendance>): Money =
        (if (w.basis == PayBasis.FIXED) w.rate * w.headcount.toLong() else Money.ZERO) + days.sumMoney { day(w, it) }
}

object StockRules {
    /**
     * The value of [quantity] at average cost. Taking the last of it takes the whole value, so no paisa stays behind on
     * an empty shelf.
     */
    fun valueOut(quantity: Qty, stock: StockAt): Money =
        if (quantity == stock.quantity) stock.value else stock.value.share(quantity.milli, stock.quantity.milli)

    /**
     * Discount, tax, freight and rounding spread over the lines by value. The costs add up to exactly the invoice
     * total.
     */
    fun landed(lines: List<Money>, total: Money): List<Money> =
        total.split(if (lines.all { it.isZero }) lines.map { 1L } else lines.map { it.paise })

    fun invoiceTotal(goods: Money, discount: Money, tax: Money, freight: Money, roundOff: Money) =
        goods - discount + tax + freight + roundOff

    /**
     * Nothing leaves the store that isn't there. What is kept for another ceremony is only given out when asked
     * explicitly.
     */
    fun out(quantity: Qty, stock: StockAt, dimension: Dimension, reservedElsewhere: Qty = Qty.ZERO): Issue? =
        when {
            !quantity.isPositive -> Issue(Problem.NOT_POSITIVE, "quantity")
            quantity > stock.quantity ->
                Issue(Problem.MORE_THAN_AVAILABLE, "quantity", Format.qty(stock.quantity, dimension))
            quantity > stock.quantity - reservedElsewhere ->
                Issue(
                    Problem.MORE_THAN_AVAILABLE,
                    "quantity",
                    Format.qty((stock.quantity - reservedElsewhere).orZeroIfNegative(), dimension),
                )
            else -> null
        }

    fun receive(quantity: Qty, s: LineState, dimension: Dimension): Issue? =
        when {
            !quantity.isPositive -> Issue(Problem.NOT_POSITIVE, "quantity")
            quantity > s.pending -> Issue(Problem.MORE_THAN_BOUGHT, "quantity", Format.qty(s.pending, dimension))
            else -> null
        }

    /** What part of a line's cost belongs to a delivery. The last delivery takes the rest. */
    fun receivedValue(quantity: Qty, s: LineState, valueSoFar: Money): Money =
        if (quantity == s.pending) s.line.cost - valueSoFar
        else s.line.cost.share(quantity.milli, s.line.quantity.milli)

    fun sendBack(quantity: Qty, s: LineState, stock: StockAt, dimension: Dimension): Issue? =
        when {
            !quantity.isPositive -> Issue(Problem.NOT_POSITIVE, "quantity")
            quantity > s.received - s.returned ->
                Issue(Problem.MORE_THAN_RECEIVED, "quantity", Format.qty(s.received - s.returned, dimension))
            else -> out(quantity, stock, dimension)
        }
}
