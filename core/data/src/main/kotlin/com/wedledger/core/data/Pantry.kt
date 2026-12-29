package com.wedledger.core.data

import com.wedledger.core.common.Problem
import com.wedledger.core.common.refuse
import com.wedledger.core.finance.Rules
import com.wedledger.core.inventory.LineState
import com.wedledger.core.inventory.StockAt
import com.wedledger.core.inventory.StockRules
import com.wedledger.core.inventory.Wages
import com.wedledger.core.model.*
import java.math.BigDecimal
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One line of an invoice as it is typed or read: [amount] of [unit] at [rate] each. [packMilli] says what a tin or sack
 * holds, where the unit is a package. [printed] is the amount written next to the line: shops round it to whole rupees,
 * and then that is what counts.
 */
data class InvoiceLine(
    val itemId: String,
    val name: String,
    val amount: BigDecimal,
    val unit: MeasureUnit,
    val rate: Money,
    val packMilli: Long? = null,
    val dueOn: LocalDate? = null,
    val printed: Money? = null,
) {
    val calculated
        get() = Money.of(rate.toDecimal().multiply(amount))

    val total
        get() = printed ?: calculated

    /**
     * Whether the printed amount is the calculated one but for rounding: up to a rupee, and what a rate rounded to the
     * paisa can be off by over this many units.
     */
    val adds: Boolean
        get() {
            val p = printed ?: return true
            val off = (p - calculated).let { if (it.isNegative) -it else it }
            return off.paise <= 100 + amount.toBigInteger().toLong() / 2
        }

    companion object {
        /** "18 kg for 1,000 rupees": the rate follows from the amount. */
        fun whole(
            itemId: String,
            name: String,
            amount: BigDecimal,
            unit: MeasureUnit,
            total: Money,
            packMilli: Long? = null,
        ) =
            InvoiceLine(
                itemId,
                name,
                amount,
                unit,
                Money.of(total.toDecimal().divide(amount, 2, java.math.RoundingMode.HALF_UP)),
                packMilli,
                printed = total,
            )
    }
}

/**
 * A grocery invoice. [printedTotal] is what stands on the bill: if the lines don't come to it, the app says so and
 * saves nothing.
 */
data class NewPurchase(
    val purchase: Purchase,
    val lines: List<InvoiceLine>,
    val categoryId: String,
    val printedTotal: Money? = null,
    val payNow: Payment? = null,
    /** Where everything goes at once; null when the goods are still to come. */
    val receiveInto: String? = null,
    val dueOn: LocalDate? = null,
    val evenIfDouble: Boolean = false,
    /** The photo it was read from. */
    val scanId: String? = null,
)

/**
 * Everything that can be done with groceries, stock, helpers and kitchen equipment. Where money is involved, the
 * expense is written in the same step.
 */
@Singleton
class Pantry @Inject constructor(private val desk: Desk) {
    // ---- catalogue
    suspend fun saveItem(w: String, op: String, i: GroceryItem) =
        desk.write(w, op, "item") {
            check(Rules.text(i.name, "name"), i.refRate?.let { Rules.amount(it, "rate") })
            val k = kitchen()
            if (k.items.any { it.id != i.id && it.name.equals(i.name.trim(), true) }) refuse(Problem.DUPLICATE, "name")
            val old = k.item(i.id)
            if (
                old != null &&
                    old.dimension != i.dimension &&
                    (k.records.moves.any { it.itemId == i.id } || k.records.lines.any { it.itemId == i.id })
            )
                refuse(Problem.STILL_IN_USE, "unit")
            if (i.archived && k.stock(i.id).quantity.isPositive) refuse(Problem.STILL_IN_USE)
            if (old == null) dao.add(i.copy(weddingId = w, name = i.name.trim(), custom = true))
            else dao.change(i.copy(weddingId = w, name = i.name.trim()))
            i.id
        }

    suspend fun saveGroup(w: String, op: String, g: GroceryGroup) =
        desk.write(w, op, "group") {
            check(Rules.text(g.name, "name"))
            if (g.cap?.isNegative == true) refuse(Problem.NOT_POSITIVE, "cap")
            if (dao.getGroceryGroup(w, g.id) == null) dao.add(g.copy(weddingId = w))
            else dao.change(g.copy(weddingId = w))
            g.id
        }

    suspend fun saveStore(w: String, op: String, s: Store) =
        desk.write(w, op, "store") {
            check(Rules.text(s.name, "name"))
            if (s.archived && kitchen().valueIn(s.id).isPositive) refuse(Problem.STILL_IN_USE)
            if (dao.getStore(w, s.id) == null) dao.add(s.copy(weddingId = w)) else dao.change(s.copy(weddingId = w))
            s.id
        }

    /** What one tin or sack of an item holds. The same item can come in several sizes. */
    suspend fun savePack(w: String, op: String, p: PackSize) =
        desk.write(w, op, "pack") {
            if (!p.unit.isPackage) refuse(Problem.WRONG_UNIT, "unit")
            if (p.milli <= 0) refuse(Problem.NOT_POSITIVE, "size")
            dao.add(p.copy(weddingId = w))
            p.id
        }

    suspend fun saveRate(w: String, op: String, r: SupplierRate) =
        desk.write(w, op, "rate") {
            check(Rules.amount(r.rate, "rate"))
            if (r.unitMilli <= 0) refuse(Problem.PACK_SIZE_UNKNOWN, "unit")
            dao.add(r.copy(weddingId = w))
            r.id
        }

    // ---- what is needed: a plan, never an expense
    suspend fun addNeeds(
        w: String,
        op: String,
        needs: List<Need>,
        /** The list they were read from. */
        scanId: String? = null,
    ) =
        desk.write(w, op, "needs") {
            if (needs.isEmpty()) refuse(Problem.REQUIRED, "items")
            for (n in needs) {
                check(Rules.text(n.name, "name"))
                if (n.quantity?.isNegative == true) refuse(Problem.NOT_POSITIVE, "quantity")
                dao.add(n.copy(weddingId = w, at = now))
                n.itemId?.let { learnName(it, n.name) }
            }
            scanId?.let { scanDone(it, "needs", needs.first().id) }
            needs.first().id
        }

    suspend fun changeNeed(w: String, op: String, n: Need) =
        desk.write(w, op, "need.change") {
            val old = dao.getNeed(w, n.id) ?: refuse(Problem.NOT_FOUND)
            if (n.quantity?.isPositive == false) refuse(Problem.NOT_POSITIVE, "quantity")
            dao.change(n.copy(weddingId = w, at = old.at))
            n.id
        }

    /** Replaces the lines a menu made before, so changing the number of guests doesn't add everything a second time. */
    suspend fun needsFromMenu(w: String, op: String, ceremonyId: String?, listName: String) =
        desk.write(w, op, "needs.menu") {
            val k = kitchen()
            val source = "menu:${ceremonyId ?: "all"}"
            k.records.needs
                .filter { it.sourceId == source && !it.dropped }
                .forEach { dao.change(it.copy(dropped = true)) }
            val all = k.consolidated(k.dishes.filter { ceremonyId == null || it.ceremonyId == ceremonyId })
            if (all.isEmpty()) refuse(Problem.REQUIRED, "recipe")
            for ((i, q) in all) dao.add(
                Need(
                    newId(),
                    w,
                    wedding.mode.defaultSide,
                    i.id,
                    i.name,
                    q,
                    unit = MeasureUnit.baseOf(i.dimension),
                    ceremonyId = ceremonyId,
                    listName = listName,
                    source = NeedSource.RECIPE,
                    sourceId = source,
                    at = now,
                )
            )
            source
        }

    // ---- buying
    /**
     * Posts an invoice: the bill as one expense, the payment if there was one, and the goods into the store if they
     * came along.
     */
    suspend fun buy(w: String, op: String, n: NewPurchase) =
        desk.write(w, op, "purchase") {
            val p = n.purchase
            val k = kitchen()
            if (n.lines.isEmpty()) refuse(Problem.REQUIRED, "lines")
            val v = books.vendor(p.vendorId) ?: refuse(Problem.REQUIRED, "vendor")
            if (listOf(p.discount, p.tax, p.freight).any { it.isNegative }) refuse(Problem.NOT_POSITIVE, "amount")
            val sized =
                n.lines.mapIndexed { i, l ->
                    val item = k.item(l.itemId) ?: refuse(Problem.NOT_FOUND, "line$i")
                    check(Rules.amount(l.total, "line$i"))
                    if (l.rate.isNegative) refuse(Problem.NOT_POSITIVE, "line$i")
                    val size = l.unit.milli ?: l.packMilli ?: refuse(Problem.PACK_SIZE_UNKNOWN, "line$i", item.name)
                    if (l.unit.dimension != null && l.unit.dimension != item.dimension)
                        refuse(Problem.WRONG_UNIT, "line$i", item.name)
                    val q = Qty.of(l.amount, l.unit, size) ?: refuse(Problem.NOT_A_NUMBER, "line$i")
                    if (!q.isPositive) refuse(Problem.NOT_POSITIVE, "line$i")
                    if (!l.adds) refuse(Problem.TOTAL_MISMATCH, "line$i", item.name)
                    Triple(l, q, size)
                }
            val goods = n.lines.sumMoney { it.total }
            val total = StockRules.invoiceTotal(goods, p.discount, p.tax, p.freight, p.roundOff)
            check(Rules.amount(total, "total"))
            if (n.printedTotal != null && n.printedTotal != total)
                refuse(Problem.TOTAL_MISMATCH, "total", Format.money(n.printedTotal - total, plus = true))
            if (p.roundOff.paise !in -99..99) refuse(Problem.TOO_LARGE, "roundOff")
            val e =
                insertExpense(
                    NewExpense(
                        Expense(
                            p.expenseId,
                            w,
                            p.side,
                            v.name,
                            total,
                            p.date,
                            n.categoryId,
                            p.ceremonyId,
                            v.id,
                            source = Source.GROCERY,
                            sourceId = p.id,
                            invoiceNo = p.invoiceNo,
                            tax = p.tax.takeIf { it.isPositive },
                            billed = p.invoiceNo.isNotBlank(),
                            dueOn = n.dueOn,
                            documentId = p.documentId,
                        ),
                        payNow = n.payNow,
                        evenIfDouble = n.evenIfDouble,
                    )
                )
            dao.add(
                p.copy(
                    weddingId = w,
                    goods = goods,
                    total = total,
                    expenseId = e.id,
                    status = PurchaseStatus.POSTED,
                    at = now,
                )
            )
            val cost = StockRules.landed(n.lines.map { it.total }, total)
            val lines = sized.mapIndexed { i, (l, q, size) ->
                PurchaseLine(
                        newId(),
                        w,
                        p.id,
                        l.itemId,
                        l.name.ifBlank { k.item(l.itemId)!!.name },
                        l.amount.toPlainString(),
                        l.unit,
                        size,
                        q,
                        l.rate,
                        l.total,
                        cost[i],
                        l.dueOn,
                        i,
                    )
                    .also { dao.add(it) }
            }
            // What a tin or sack holds is remembered, so it has to be asked only once.
            for ((l, _, size) in sized) if (
                l.unit.isPackage &&
                    dao.listPackSize(w).none { it.itemId == l.itemId && it.unit == l.unit && it.milli == size }
            )
                dao.add(PackSize(newId(), w, l.itemId, l.unit, size))
            if (n.receiveInto != null) {
                store(k, n.receiveInto)
                for (l in lines) dao.add(
                    StockMove(
                        newId(),
                        w,
                        l.itemId,
                        n.receiveInto,
                        MoveKind.RECEIVED,
                        l.quantity,
                        l.cost,
                        p.date,
                        l.id,
                        at = now,
                    )
                )
            }
            if (v.stage != VendorStage.BOOKED && v.stage != VendorStage.COMPLETED)
                dao.change(v.copy(stage = VendorStage.BOOKED, updatedAt = now))
            n.scanId?.let { s ->
                scanDone(s, "purchase", p.id)
                for (l in n.lines) learnName(l.itemId, l.name)
            }
            p.id
        }

    suspend fun receive(
        w: String,
        op: String,
        lineId: String,
        storeId: String,
        quantity: Qty,
        on: LocalDate,
        batch: String = "",
        expiry: LocalDate? = null,
        person: String = "",
    ) =
        desk.write(w, op, "receive") {
            val k = kitchen()
            val s = line(k, lineId)
            val i = k.item(s.line.itemId)!!
            store(k, storeId)
            check(StockRules.receive(quantity, s, i.dimension))
            val soFar =
                k.records.moves.filter { it.lineId == lineId && it.kind == MoveKind.RECEIVED }.sumMoney { it.value }
            move(
                StockMove(
                    newId(),
                    w,
                    i.id,
                    storeId,
                    MoveKind.RECEIVED,
                    quantity,
                    StockRules.receivedValue(quantity, s, soFar),
                    on,
                    lineId,
                    batch = batch,
                    expiry = expiry,
                    person = person,
                    at = now,
                ),
                i,
            )
        }

    /**
     * Less came than was billed and the rest won't come: the order is cut to what arrived and the supplier credits the
     * difference.
     */
    suspend fun shortage(w: String, op: String, lineId: String, on: LocalDate, reason: String, expectRefund: Boolean) =
        desk.write(w, op, "shortage") {
            val k = kitchen()
            val s = line(k, lineId)
            if (!s.pending.isPositive) refuse(Problem.ALREADY_RECORDED)
            val value =
                s.line.cost -
                    k.records.moves.filter { it.lineId == lineId && it.kind == MoveKind.RECEIVED }.sumMoney { it.value }
            dao.change(s.line.copy(quantity = s.received, cost = s.line.cost - value))
            if (value.isPositive)
                creditNow(
                    active(purchase(k, s.line.purchaseId).expenseId),
                    CreditKind.CORRECTION,
                    value,
                    on,
                    reason.ifBlank { s.line.name },
                    expectRefund = expectRefund,
                )
            lineId
        }

    /** Goods go back to the supplier: out of the store, and off the bill, in one step. */
    suspend fun sendBack(
        w: String,
        op: String,
        lineId: String,
        storeId: String,
        quantity: Qty,
        credit: Money,
        on: LocalDate,
        reason: String,
        expectRefund: Boolean,
    ) =
        desk.write(w, op, "sendback") {
            val k = kitchen()
            val s = line(k, lineId)
            val i = k.item(s.line.itemId)!!
            val here = k.stock(i.id, storeId)
            check(StockRules.sendBack(quantity, s, here, i.dimension))
            if (credit.isNegative) refuse(Problem.NOT_POSITIVE, "amount")
            move(
                StockMove(
                    newId(),
                    w,
                    i.id,
                    storeId,
                    MoveKind.RETURNED_TO_SUPPLIER,
                    -quantity,
                    -StockRules.valueOut(quantity, here),
                    on,
                    lineId,
                    reason = reason,
                    at = now,
                ),
                i,
            )
            if (credit.isPositive)
                creditNow(
                    active(purchase(k, s.line.purchaseId).expenseId),
                    CreditKind.RETURN,
                    credit,
                    on,
                    reason.ifBlank { i.name },
                    expectRefund = expectRefund,
                )
            lineId
        }

    /** Takes a wrong invoice back, as long as none of its goods were used. */
    suspend fun reversePurchase(w: String, op: String, id: String, reason: String) =
        desk.write(w, op, "purchase.reverse") {
            val k = kitchen()
            val p = purchase(k, id)
            if (p.status == PurchaseStatus.REVERSED) refuse(Problem.ALREADY_REVERSED)
            check(Rules.text(reason, "reason"))
            val lines = k.linesOf(p)
            if (lines.any { it.returned.isPositive } || books.credits(active(p.expenseId)).isNotEmpty())
                refuse(Problem.STILL_IN_USE)
            for (m in
                k.records.moves.filter { m -> m.kind == MoveKind.RECEIVED && lines.any { it.line.id == m.lineId } }) {
                val here =
                    StockAt(
                        freshKitchen().stock(m.itemId, m.storeId).quantity,
                        freshKitchen().stock(m.itemId, m.storeId).value,
                    )
                if (here.quantity < m.quantity || here.value < m.value)
                    refuse(Problem.STILL_IN_USE, detail = k.item(m.itemId)?.name.orEmpty())
                if (here.quantity == m.quantity && here.value != m.value)
                    refuse(Problem.STILL_IN_USE, detail = k.item(m.itemId)?.name.orEmpty())
                dao.add(
                    StockMove(
                        newId(),
                        w,
                        m.itemId,
                        m.storeId,
                        MoveKind.RETURNED_TO_SUPPLIER,
                        -m.quantity,
                        -m.value,
                        today,
                        m.lineId,
                        reason = reason,
                        at = now,
                    )
                )
            }
            dao.change(p.copy(status = PurchaseStatus.REVERSED))
            reverseNow(active(p.expenseId), reason)
            id
        }

    // ---- stock: moving and using goods changes no expense
    suspend fun open(
        w: String,
        op: String,
        itemId: String,
        storeId: String,
        quantity: Qty,
        value: Money,
        on: LocalDate,
    ) =
        desk.write(w, op, "opening") {
            val k = kitchen()
            val i = k.item(itemId) ?: refuse(Problem.NOT_FOUND)
            store(k, storeId)
            if (!quantity.isPositive) refuse(Problem.NOT_POSITIVE, "quantity")
            if (value.isNegative) refuse(Problem.NOT_POSITIVE, "value")
            move(StockMove(newId(), w, itemId, storeId, MoveKind.OPENING, quantity, value, on, at = now), i)
        }

    /** Goods leave the store for [kind]: the kitchen, the bin, a charity. */
    suspend fun take(
        w: String,
        op: String,
        kind: MoveKind,
        itemId: String,
        storeId: String,
        quantity: Qty,
        on: LocalDate,
        ceremonyId: String? = null,
        reason: String = "",
        person: String = "",
        batch: String = "",
        evenIfReserved: Boolean = false,
    ) =
        desk.write(w, op, "take") {
            require(kind in listOf(MoveKind.CONSUMED, MoveKind.WASTED, MoveKind.DAMAGED, MoveKind.GIVEN_AWAY))
            val k = kitchen()
            val i = k.item(itemId) ?: refuse(Problem.NOT_FOUND)
            val here = k.stock(itemId, storeId)
            val mine = k.records.reservations.filter { it.itemId == itemId && it.status == ReservationStatus.ACTIVE }
            val others =
                if (evenIfReserved) Qty.ZERO else mine.filter { it.ceremonyId != ceremonyId }.sumQty { it.quantity }
            // What is kept for other ceremonies can lie in any store, so it only blocks what goes beyond the rest of
            // all stores.
            val free = k.stock(itemId).quantity - others
            check(StockRules.out(quantity, here, i.dimension))
            if (quantity > free)
                refuse(Problem.MORE_THAN_AVAILABLE, "quantity", Format.qty(free.orZeroIfNegative(), i.dimension))
            if (kind != MoveKind.CONSUMED) check(Rules.text(reason, "reason"))
            var used = quantity
            if (kind == MoveKind.CONSUMED)
                for (r in mine.filter { it.ceremonyId == ceremonyId }) {
                    if (!used.isPositive) break
                    val m = minOf(used, r.quantity)
                    dao.change(
                        if (m == r.quantity) r.copy(status = ReservationStatus.USED)
                        else r.copy(quantity = r.quantity - m)
                    )
                    used -= m
                }
            move(
                StockMove(
                    newId(),
                    w,
                    itemId,
                    storeId,
                    kind,
                    -quantity,
                    -StockRules.valueOut(quantity, here),
                    on,
                    ceremonyId = ceremonyId,
                    batch = batch,
                    reason = reason,
                    person = person,
                    at = now,
                ),
                i,
            )
        }

    /** Unopened goods come back from the kitchen, at the value they were taken out with. */
    suspend fun bringBack(
        w: String,
        op: String,
        itemId: String,
        storeId: String,
        quantity: Qty,
        on: LocalDate,
        ceremonyId: String? = null,
        person: String = "",
    ) =
        desk.write(w, op, "bringback") {
            val k = kitchen()
            val i = k.item(itemId) ?: refuse(Problem.NOT_FOUND)
            store(k, storeId)
            val out =
                k.records.moves.filter {
                    it.itemId == itemId &&
                        (it.kind == MoveKind.CONSUMED || it.kind == MoveKind.RETURNED_TO_STORE) &&
                        (ceremonyId == null || it.ceremonyId == ceremonyId)
                }
            val used = StockAt(-out.sumQty { it.quantity }, -out.sumMoney { it.value })
            check(StockRules.out(quantity, used, i.dimension))
            move(
                StockMove(
                    newId(),
                    w,
                    itemId,
                    storeId,
                    MoveKind.RETURNED_TO_STORE,
                    quantity,
                    StockRules.valueOut(quantity, used),
                    on,
                    ceremonyId = ceremonyId,
                    person = person,
                    at = now,
                ),
                i,
            )
        }

    suspend fun moveStock(
        w: String,
        op: String,
        itemId: String,
        from: String,
        to: String,
        quantity: Qty,
        on: LocalDate,
        person: String = "",
    ) =
        desk.write(w, op, "transfer.stock") {
            val k = kitchen()
            val i = k.item(itemId) ?: refuse(Problem.NOT_FOUND)
            store(k, to)
            if (from == to) refuse(Problem.DUPLICATE, "store")
            val here = k.stock(itemId, from)
            check(StockRules.out(quantity, here, i.dimension))
            val v = StockRules.valueOut(quantity, here)
            val a = newId()
            val b = newId()
            dao.add(
                StockMove(
                    a,
                    w,
                    itemId,
                    from,
                    MoveKind.TRANSFER_OUT,
                    -quantity,
                    -v,
                    on,
                    pairId = b,
                    person = person,
                    at = now,
                )
            )
            dao.add(
                StockMove(
                    b,
                    w,
                    itemId,
                    to,
                    MoveKind.TRANSFER_IN,
                    quantity,
                    v,
                    on,
                    pairId = a,
                    person = person,
                    at = now,
                )
            )
            sound(i)
            a
        }

    /** What was really counted on the shelf. The difference is written as an adjustment, visible as such. */
    suspend fun count(
        w: String,
        op: String,
        itemId: String,
        storeId: String,
        counted: Qty,
        on: LocalDate,
        reason: String,
    ) =
        desk.write(w, op, "count") {
            val k = kitchen()
            val i = k.item(itemId) ?: refuse(Problem.NOT_FOUND)
            store(k, storeId)
            if (counted.isNegative) refuse(Problem.NOT_POSITIVE, "quantity")
            val here = k.stock(itemId, storeId)
            val diff = counted - here.quantity
            if (diff.isZero) return@write itemId
            check(Rules.text(reason, "reason"))
            val v =
                if (diff.isNegative) -StockRules.valueOut(-diff, here)
                else if (here.quantity.isPositive) here.value.share(diff.milli, here.quantity.milli)
                else
                    i.refRate?.let { r ->
                        (i.refUnit ?: MeasureUnit.baseOf(i.dimension)).milli?.let { diff.costAt(r, it) }
                    } ?: Money.ZERO
            move(StockMove(newId(), w, itemId, storeId, MoveKind.ADJUSTED, diff, v, on, reason = reason, at = now), i)
        }

    suspend fun reserve(w: String, op: String, itemId: String, ceremonyId: String, quantity: Qty) =
        desk.write(w, op, "reserve") {
            val k = kitchen()
            val l = k.line(itemId) ?: refuse(Problem.NOT_FOUND)
            check(StockRules.out(quantity, StockAt(l.available, l.value), l.item.dimension))
            newId().also { dao.add(Reservation(it, w, itemId, ceremonyId, quantity, at = now)) }
        }

    suspend fun release(w: String, op: String, id: String) =
        desk.write(w, op, "release") {
            val r = dao.getReservation(w, id) ?: refuse(Problem.NOT_FOUND)
            dao.change(r.copy(status = ReservationStatus.RELEASED))
            id
        }

    // ---- cooks and helpers
    suspend fun saveWorker(w: String, op: String, x: Worker) =
        desk.write(w, op, "worker") {
            check(Rules.text(x.name, "name"))
            if (x.headcount < 1) refuse(Problem.NOT_POSITIVE, "headcount")
            if (x.rate.isNegative) refuse(Problem.NOT_POSITIVE, "rate")
            val c = x.contractId?.let { books.contract(it) ?: refuse(Problem.NOT_FOUND, "contract") }
            if (c?.includesHelpers != true) check(Rules.amount(x.rate, "rate"))
            val old = dao.getWorker(w, x.id)
            if (old == null) dao.add(x.copy(weddingId = w, at = now))
            else {
                if (
                    kitchen().worker(old).posted.isPositive &&
                        (old.rate != x.rate || old.basis != x.basis || old.headcount != x.headcount)
                )
                    refuse(Problem.STILL_IN_USE, "rate")
                dao.change(x.copy(weddingId = w, at = old.at))
            }
            x.id
        }

    suspend fun mark(w: String, op: String, a: Attendance) =
        desk.write(w, op, "attendance") {
            val x = dao.getWorker(w, a.workerId) ?: refuse(Problem.NOT_FOUND)
            if (a.present !in 0..x.headcount) refuse(Problem.TOO_LARGE, "present", x.headcount.toString())
            if (a.minutes !in 0..1440 || a.overtimeMinutes !in 0..1440) refuse(Problem.TOO_LARGE, "minutes")
            val k = kitchen()
            if (k.records.wageBills.any { it.workerId == a.workerId && a.date in it.from..it.until })
                refuse(Problem.ALREADY_RECORDED, "date")
            val old = k.records.attendance.find { it.workerId == a.workerId && it.date == a.date }
            if (old == null) dao.add(a.copy(weddingId = w, at = now))
            else dao.change(a.copy(id = old.id, weddingId = w, at = now))
            old?.id ?: a.id
        }

    /** Turns the days worked so far into an expense, once. Advances already given are used for it straight away. */
    suspend fun postWages(w: String, op: String, workerId: String, until: LocalDate, categoryId: String) =
        desk.write(w, op, "wages") {
            val k = kitchen()
            val x = dao.getWorker(w, workerId) ?: refuse(Problem.NOT_FOUND)
            if (k.isIncluded(x))
                refuse(Problem.INCLUDED_IN_CONTRACT, detail = books.contract(x.contractId)?.title.orEmpty())
            val bills = k.records.wageBills.filter { it.workerId == workerId }
            val from = bills.maxOfOrNull { it.until }?.plusDays(1)
            val days = k.attendance(x).filter { it.date <= until && (from == null || it.date >= from) }
            val amount =
                days.sumMoney { Wages.day(x, it) } +
                    if (x.basis == PayBasis.FIXED && bills.isEmpty()) x.rate * x.headcount.toLong() else Money.ZERO
            if (!amount.isPositive) refuse(Problem.ALREADY_RECORDED)
            val id = newId()
            val e =
                insertExpense(
                    NewExpense(
                        Expense(
                            newId(),
                            w,
                            x.side,
                            x.name,
                            amount,
                            today,
                            categoryId,
                            x.ceremonyId,
                            workerId = x.id,
                            source = Source.LABOUR,
                            sourceId = id,
                        )
                    )
                )
            dao.add(WageBill(id, w, x.id, from ?: days.minOfOrNull { it.date } ?: until, until, amount, e.id, now))
            payOldest(e, books.advances.filter { it.first.workerId == workerId })
            id
        }

    // ---- equipment
    suspend fun saveRental(w: String, op: String, r: Rental) =
        desk.write(w, op, "rental") {
            check(Rules.text(r.name, "name"))
            if (r.quantity < 1 || r.days < 1) refuse(Problem.NOT_POSITIVE, "quantity")
            if (r.rate.isNegative) refuse(Problem.NOT_POSITIVE, "rate")
            if (r.returned + r.damaged > r.quantity || r.returned < 0 || r.damaged < 0)
                refuse(Problem.MORE_THAN_AVAILABLE, "returned", r.quantity.toString())
            if (r.takenOn != null && r.dueBack != null && r.dueBack!! < r.takenOn) refuse(Problem.DATE_ORDER, "dueBack")
            val old = dao.getRental(w, r.id)
            if (old == null) dao.add(r.copy(weddingId = w, expenseId = null, at = now))
            else {
                if (old.expenseId != null && old.total != r.total) refuse(Problem.STILL_IN_USE, "rate")
                dao.change(r.copy(weddingId = w, expenseId = old.expenseId, at = old.at))
            }
            r.id
        }

    suspend fun postRental(
        w: String,
        op: String,
        id: String,
        categoryId: String,
        on: LocalDate,
        payNow: Payment? = null,
    ) =
        desk.write(w, op, "rental.post") {
            val r = dao.getRental(w, id) ?: refuse(Problem.NOT_FOUND)
            if (r.expenseId != null) refuse(Problem.ALREADY_RECORDED)
            val e =
                insertExpense(
                    NewExpense(
                        Expense(
                            newId(),
                            w,
                            r.side,
                            r.name,
                            r.total,
                            on,
                            categoryId,
                            r.ceremonyId,
                            r.vendorId,
                            source = Source.EQUIPMENT,
                            sourceId = r.id,
                        ),
                        payNow = payNow,
                    )
                )
            dao.change(r.copy(expenseId = e.id))
            e.id
        }

    // ---- menu
    suspend fun saveDish(w: String, op: String, d: Dish, recipe: List<RecipeLine>) =
        desk.write(w, op, "dish") {
            check(Rules.text(d.name, "name"))
            if (d.adults < 0 || d.children < 0 || d.bufferBp < 0 || d.childBp !in 0..10_000)
                refuse(Problem.NOT_POSITIVE, "servings")
            for (l in recipe) if (l.perServings < 1 || (l.cookSays ?: l.quantity).isNegative)
                refuse(Problem.NOT_POSITIVE, "quantity")
            if (dao.getDish(w, d.id) == null) dao.add(d.copy(weddingId = w, at = now))
            else dao.change(d.copy(weddingId = w))
            dao.listRecipeLine(w).filter { it.dishId == d.id }.forEach { dao.deleteRecipeLine(w, it.id) }
            recipe.forEach { dao.add(it.copy(weddingId = w, dishId = d.id)) }
            d.id
        }

    /** The number of guests changed: every dish of the ceremony is cooked for the new number. */
    suspend fun setServings(w: String, op: String, ceremonyId: String, adults: Int, children: Int) =
        desk.write(w, op, "servings") {
            if (adults < 0 || children < 0) refuse(Problem.NOT_POSITIVE, "servings")
            kitchen()
                .dishes
                .filter { it.ceremonyId == ceremonyId }
                .forEach { dao.change(it.copy(adults = adults, children = children)) }
            ceremonyId
        }

    suspend fun removeDish(w: String, op: String, id: String) =
        desk.write(w, op, "dish.remove") {
            dao.deleteDish(w, id)
            id
        }

    private fun Entry.store(k: com.wedledger.core.inventory.Kitchen, id: String) =
        k.store(id)?.takeIf { !it.archived } ?: refuse(Problem.NOT_FOUND, "store")

    private fun Entry.line(k: com.wedledger.core.inventory.Kitchen, id: String): LineState {
        val l = k.records.lines.find { it.id == id } ?: refuse(Problem.NOT_FOUND, "line")
        if (purchase(k, l.purchaseId).status == PurchaseStatus.REVERSED) refuse(Problem.ALREADY_REVERSED)
        return k.state(l)
    }

    private fun Entry.purchase(k: com.wedledger.core.inventory.Kitchen, id: String) =
        k.records.purchases.find { it.id == id } ?: refuse(Problem.NOT_FOUND, "purchase")

    private suspend fun Entry.move(m: StockMove, i: GroceryItem): String {
        dao.add(m)
        log(
            "stock",
            i.id,
            m.kind.name.lowercase(),
            i.name,
            after = mapOf("quantity" to Format.qty(m.quantity, i.dimension), "value" to Format.money(m.value)),
            reason = m.reason,
        )
        sound(i)
        return m.id
    }

    private suspend fun Entry.sound(i: GroceryItem) {
        if (!freshKitchen().isSound) refuse(Problem.FAILED, detail = i.name)
    }
}
