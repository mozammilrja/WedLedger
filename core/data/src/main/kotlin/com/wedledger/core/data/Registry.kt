package com.wedledger.core.data

import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.common.refuse
import com.wedledger.core.finance.Rules
import com.wedledger.core.model.*
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Guests, plans and lists. Where something here costs money, the expense is posted in the same step and can only be
 * posted once.
 */
@Singleton
class Registry @Inject constructor(private val desk: Desk) {
    // ---- ceremonies
    suspend fun saveCeremony(w: String, op: String, c: Ceremony) =
        desk.write(w, op, "ceremony") {
            check(
                Rules.text(c.name, "name"),
                if (c.startTime != null && c.endTime != null && c.endTime == c.startTime)
                    Issue(Problem.DATE_ORDER, "endTime")
                else null,
                c.budget?.let { Rules.amount(it, "budget") },
                if ((c.guestsExpected ?: 0) < 0 || (c.capacity ?: 0) < 0 || (c.guestsServed ?: 0) < 0)
                    Issue(Problem.NOT_POSITIVE, "guests")
                else null,
            )
            val old = books.ceremony(c.id)
            if (old == null)
                dao.add(
                    c.copy(
                        weddingId = w,
                        name = c.name.trim(),
                        position = books.ceremonies.size,
                        createdAt = now,
                        updatedAt = now,
                    )
                )
            else dao.change(c.copy(weddingId = w, name = c.name.trim(), createdAt = old.createdAt, updatedAt = now))
            log(
                "ceremony",
                c.id,
                if (old == null) "added" else "changed",
                c.name,
                old?.let { mapOf("date" to Format.date(it.date), "venue" to it.venue, "status" to it.status.name) }
                    .orEmpty(),
                mapOf("date" to Format.date(c.date), "venue" to c.venue, "status" to c.status.name),
            )
            c.id
        }

    /**
     * Ceremonies from a template, with a list of what usually has to be arranged for each if wanted. Those that are in
     * the plan already are left alone.
     */
    suspend fun addCeremonies(w: String, op: String, list: List<Ceremony>, lines: List<RegisterLine> = emptyList()) =
        desk.write(w, op, "ceremonies") {
            if (list.isEmpty()) refuse(Problem.REQUIRED, "ceremonies")
            val there =
                books.ceremonies
                    .filter { it.status != CeremonyStatus.CANCELLED && it.templateKey.isNotBlank() }
                    .map { it.templateKey }
                    .toSet()
            val new = list.filter { it.templateKey.isBlank() || it.templateKey !in there }
            new.forEachIndexed { i, c ->
                check(Rules.text(c.name, "name"))
                dao.add(
                    c.copy(
                        weddingId = w,
                        name = c.name.trim(),
                        position = books.ceremonies.size + i,
                        createdAt = now,
                        updatedAt = now,
                    )
                )
                log("ceremony", c.id, "added", c.name)
            }
            val ids = new.map { it.id }.toSet()
            for (l in lines) if (l.ceremonyId in ids) dao.add(l.copy(weddingId = w, createdAt = now, updatedAt = now))
            w
        }

    suspend fun orderCeremonies(w: String, op: String, ids: List<String>) =
        desk.write(w, op, "ceremony.order") {
            ids.forEachIndexed { i, id ->
                books.ceremony(id)?.let { dao.change(it.copy(position = i, updatedAt = now)) }
            }
            w
        }

    /** Only a ceremony nothing refers to can be removed. Otherwise it is cancelled and its bills stay. */
    suspend fun removeCeremony(w: String, op: String, id: String) =
        desk.write(w, op, "ceremony.remove") {
            val c = books.ceremony(id) ?: refuse(Problem.NOT_FOUND)
            val k = kitchen()
            val used =
                dao.listExpense(w).any { it.ceremonyId == id } ||
                    k.dishes.any { it.ceremonyId == id } ||
                    k.records.moves.any { it.ceremonyId == id } ||
                    dao.listRegisterLine(w).any { it.ceremonyId == id }
            if (used) dao.change(c.copy(status = CeremonyStatus.CANCELLED, updatedAt = now))
            else dao.deleteCeremony(w, id)
            log("ceremony", id, if (used) "cancelled" else "removed", c.name)
            id
        }

    // ---- guests
    suspend fun saveHousehold(
        w: String,
        op: String,
        h: Household,
        people: List<Guest>? = null,
        ceremonies: Set<String>? = null,
    ) = desk.write(w, op, "household") { putHousehold(h, people, ceremonies) }

    private suspend fun Entry.putHousehold(h: Household, people: List<Guest>?, ceremonies: Set<String>?): String {
        check(Rules.text(h.name, "name"))
        if (h.seats !in 1..500) refuse(Problem.NOT_POSITIVE, "seats")
        val old = dao.getHousehold(w, h.id)
        if (old == null)
            dao.add(
                h.copy(
                    weddingId = w,
                    name = h.name.trim(),
                    number = (dao.listHousehold(w).maxOfOrNull { it.number } ?: 0) + 1,
                    createdAt = now,
                    updatedAt = now,
                )
            )
        else
            dao.change(
                h.copy(
                    weddingId = w,
                    name = h.name.trim(),
                    number = old.number,
                    createdAt = old.createdAt,
                    updatedAt = now,
                )
            )
        if (people != null) {
            dao.listGuest(w).filter { it.householdId == h.id }.forEach { dao.deleteGuest(w, it.id) }
            people.forEachIndexed { i, g -> dao.add(g.copy(weddingId = w, householdId = h.id, position = i)) }
        }
        if (ceremonies != null) {
            val now_ = dao.listInvite(w).filter { it.householdId == h.id }
            now_.filter { it.ceremonyId !in ceremonies }.forEach { dao.deleteInvite(w, it.id) }
            for (c in ceremonies) {
                val i = now_.find { it.ceremonyId == c }
                if (i == null) dao.add(Invite(newId(), w, h.id, c, h.seats))
                else if (i.seats != h.seats)
                    dao.change(i.copy(seats = h.seats, attending = i.attending?.coerceAtMost(h.seats)))
            }
        }
        return h.id
    }

    /** Brings in a list. Rows whose phone number or name is there already are left out and counted. */
    suspend fun importHouseholds(
        w: String,
        op: String,
        rows: List<Household>,
        ceremonies: Set<String>,
        /** The scanned list they come from. It counts as done afterwards. */
        scanId: String? = null,
    ) =
        desk.write(w, op, "household.import") {
            val known = dao.listHousehold(w)
            val phones = known.mapNotNullTo(HashSet()) { it.phone.digits() }
            val names = known.mapTo(HashSet()) { it.name.trim().lowercase() to it.city.trim().lowercase() }
            var added = 0
            for (r in rows) {
                val p = r.phone.digits()
                if ((p != null && !phones.add(p)) or !names.add(r.name.trim().lowercase() to r.city.trim().lowercase()))
                    continue
                putHousehold(r, null, ceremonies)
                added++
            }
            scanId?.let { scanDone(it, "guests", "") }
            added.toString()
        }

    suspend fun mergeHouseholds(w: String, op: String, keep: String, drop: String) =
        desk.write(w, op, "household.merge") {
            val a = dao.getHousehold(w, keep) ?: refuse(Problem.NOT_FOUND)
            val b = dao.getHousehold(w, drop) ?: refuse(Problem.NOT_FOUND)
            if (a.id == b.id) refuse(Problem.DUPLICATE)
            val have = dao.listInvite(w).filter { it.householdId == keep }.mapTo(HashSet()) { it.ceremonyId }
            dao.change(
                a.copy(
                    phone = a.phone.ifBlank { b.phone },
                    city = a.city.ifBlank { b.city },
                    address = a.address.ifBlank { b.address },
                    email = a.email.ifBlank { b.email },
                    seats = maxOf(a.seats, b.seats),
                    vip = a.vip || b.vip,
                    elder = a.elder || b.elder,
                    updatedAt = now,
                )
            )
            dao.listInvite(w)
                .filter { it.householdId == drop }
                .forEach {
                    if (it.ceremonyId in have) dao.deleteInvite(w, it.id) else dao.change(it.copy(householdId = keep))
                }
            dao.listStay(w).filter { it.householdId == drop }.forEach { dao.change(it.copy(householdId = keep)) }
            dao.listTrip(w).filter { it.householdId == drop }.forEach { dao.change(it.copy(householdId = keep)) }
            books.gifts.filter { it.householdId == drop }.forEach { dao.change(it.copy(householdId = keep)) }
            dao.change(b.copy(archived = true, updatedAt = now))
            log("household", keep, "merged", a.name, after = mapOf("with" to b.name))
            keep
        }

    suspend fun answer(w: String, op: String, inviteId: String, rsvp: Rsvp, attending: Int?) =
        desk.write(w, op, "rsvp") {
            val i = dao.getInvite(w, inviteId) ?: refuse(Problem.NOT_FOUND)
            if (attending != null && attending !in 0..i.seats)
                refuse(Problem.TOO_LARGE, "attending", i.seats.toString())
            dao.change(
                i.copy(
                    rsvp = rsvp,
                    attending = if (rsvp == Rsvp.YES) attending ?: i.seats else null,
                    answeredOn = if (rsvp == Rsvp.PENDING) null else today,
                )
            )
            i.id
        }

    suspend fun reminded(w: String, op: String, householdId: String) =
        desk.write(w, op, "rsvp.remind") {
            dao.listInvite(w)
                .filter { it.householdId == householdId && it.rsvp == Rsvp.PENDING }
                .forEach { dao.change(it.copy(remindedOn = today)) }
            householdId
        }

    /** Lets a family in once. Showing the same pass again changes nothing and says so. */
    suspend fun checkIn(w: String, op: String, inviteId: String, people: Int) =
        desk.write(w, op, "checkin") {
            val i = dao.getInvite(w, inviteId) ?: refuse(Problem.NOT_FOUND)
            if (people < 1) refuse(Problem.NOT_POSITIVE, "people")
            if (i.arrived >= i.seats) refuse(Problem.ALREADY_RECORDED, detail = i.arrived.toString())
            if (i.arrived + people > i.seats) refuse(Problem.TOO_LARGE, "people", (i.seats - i.arrived).toString())
            dao.change(i.copy(arrived = i.arrived + people, arrivedAt = now))
            i.id
        }

    suspend fun seat(w: String, op: String, inviteId: String, tableId: String?) =
        desk.write(w, op, "seat") {
            val i = dao.getInvite(w, inviteId) ?: refuse(Problem.NOT_FOUND)
            if (tableId != null) {
                val t = dao.getSeatingTable(w, tableId) ?: refuse(Problem.NOT_FOUND)
                if (t.ceremonyId != i.ceremonyId) refuse(Problem.NOT_FOUND, "table")
                val taken =
                    dao.listInvite(w)
                        .filter { it.tableId == tableId && it.id != i.id && it.rsvp != Rsvp.NO }
                        .sumOf { it.attending ?: it.seats }
                if (taken + (i.attending ?: i.seats) > t.seats)
                    refuse(Problem.MORE_THAN_AVAILABLE, "table", (t.seats - taken).toString())
            }
            dao.change(i.copy(tableId = tableId))
            i.id
        }

    // ---- things that are bought one by one
    /** Something can be billed while the tailor is still at work on it. */
    private fun ShoppingStatus.whenBilled() = if (this == ShoppingStatus.TO_BUY) ShoppingStatus.BOUGHT else this

    suspend fun buyShopping(w: String, op: String, item: ShoppingItem, n: NewExpense) =
        desk.write(w, op, "shopping.buy") {
            if (dao.getShoppingItem(w, item.id)?.expenseId != null) refuse(Problem.ALREADY_RECORDED)
            val e = insertExpense(n.copy(expense = n.expense.copy(source = Source.SHOPPING, sourceId = item.id)))
            put(
                item.copy(
                    price = e.amount,
                    vendorId = e.vendorId ?: item.vendorId,
                    expenseId = e.id,
                    status = item.status.whenBilled(),
                )
            )
            e.id
        }

    suspend fun returnShopping(
        w: String,
        op: String,
        id: String,
        amount: Money,
        on: LocalDate,
        reason: String,
        exchanged: Boolean,
        expectRefund: Boolean,
    ) =
        desk.write(w, op, "shopping.return") {
            val i = dao.getShoppingItem(w, id) ?: refuse(Problem.NOT_FOUND)
            if (amount.isPositive)
                creditNow(
                    active(i.expenseId),
                    CreditKind.RETURN,
                    amount,
                    on,
                    reason.ifBlank { i.name },
                    expectRefund = expectRefund,
                )
            dao.change(
                i.copy(status = if (exchanged) ShoppingStatus.EXCHANGED else ShoppingStatus.RETURNED, updatedAt = now)
            )
            id
        }

    suspend fun buyJewellery(w: String, op: String, item: Jewellery, n: NewExpense) =
        desk.write(w, op, "jewellery.buy") {
            if (dao.getJewellery(w, item.id)?.expenseId != null) refuse(Problem.ALREADY_RECORDED)
            val e = insertExpense(n.copy(expense = n.expense.copy(source = Source.JEWELLERY, sourceId = item.id)))
            put(
                item.copy(
                    total = e.amount,
                    vendorId = e.vendorId ?: item.vendorId,
                    expenseId = e.id,
                    status = item.status.whenBilled(),
                )
            )
            e.id
        }

    /** A line of a list (a tip, a toll, a rented shuttle) that became an expense. */
    suspend fun postLine(w: String, op: String, l: RegisterLine, n: NewExpense) =
        desk.write(w, op, "register.post") {
            if (dao.getRegisterLine(w, l.id)?.expenseId != null) refuse(Problem.ALREADY_RECORDED)
            val e = insertExpense(n.copy(expense = n.expense.copy(source = Source.REGISTER, sourceId = l.id)))
            put(l.copy(amount = e.amount, expenseId = e.id))
            e.id
        }

    // ---- tasks
    /**
     * Marks a task as done. One that repeats leaves a finished copy behind and moves on to its next day, until the
     * wedding is over.
     */
    suspend fun finishTask(w: String, op: String, id: String) =
        desk.write(w, op, "task.done") {
            val x = dao.getTask(w, id) ?: refuse(Problem.NOT_FOUND)
            if (x.doneAt != null) return@write id
            val on = x.dueOn
            val end = wedding.endDate ?: wedding.startDate
            // Counted from the first day each time: the 31st stays the last of the month and doesn't slide to the 28th
            // for good.
            val next =
                if (on == null || x.repeat == Repeat.NONE) null
                else
                    generateSequence(1L) { it + 1 }
                        .map { if (x.repeat == Repeat.WEEKLY) on.plusWeeks(it) else on.plusMonths(it) }
                        .first { it > today }
                        .takeIf { end == null || it <= end }
            if (next == null) dao.change(x.copy(doneAt = now, snoozedUntil = null, updatedAt = now))
            else {
                dao.add(
                    x.copy(
                        id = newId(),
                        repeat = Repeat.NONE,
                        remind = false,
                        doneAt = now,
                        snoozedUntil = null,
                        createdAt = now,
                        updatedAt = now,
                    )
                )
                dao.change(x.copy(dueOn = next, snoozedUntil = null, updatedAt = now))
            }
            id
        }

    suspend fun reopenTask(w: String, op: String, id: String) =
        desk.write(w, op, "task.reopen") {
            val x = dao.getTask(w, id) ?: refuse(Problem.NOT_FOUND)
            dao.change(x.copy(doneAt = null, updatedAt = now))
            id
        }

    suspend fun snoozeTask(w: String, op: String, id: String, until: Long) =
        desk.write(w, op, "task.snooze") {
            val x = dao.getTask(w, id) ?: refuse(Problem.NOT_FOUND)
            if (until <= now) refuse(Problem.DATE_ORDER, "until")
            dao.change(x.copy(remind = true, snoozedUntil = until, updatedAt = now))
            id
        }

    /**
     * The plates of one meal. What was served there also counts for the ceremony, for the cost per plate and the waste.
     */
    suspend fun savePlates(w: String, op: String, l: RegisterLine) =
        desk.write(w, op, "plates") {
            put(l)
            val c = books.ceremony(l.ceremonyId)
            if (c != null) {
                val served =
                    dao.listRegisterLine(w)
                        .filter { it.list == l.list && it.ceremonyId == c.id }
                        .mapNotNull { it.target }
                dao.change(c.copy(guestsServed = served.takeIf { it.isNotEmpty() }?.sum(), updatedAt = now))
            }
            l.id
        }

    // ---- everything without rules of its own
    /**
     * A new paper, such as the final account book, can still be filed when the wedding is closed. It changes no figure.
     * Everything else has to wait until the books are opened again.
     */
    suspend fun save(w: String, op: String, record: Any) =
        desk.write(w, op, "save." + record.javaClass.simpleName, record is Document && desk.isNew(w, record)) {
            put(record)
        }

    suspend fun saveAll(w: String, op: String, records: List<Any>) =
        desk.write(w, op, "save.all") {
            records.forEach { put(it) }
            w
        }

    /** Forgets everything that was learnt from scans. */
    suspend fun forgetRules(w: String, op: String) =
        desk.write(w, op, "rules.forget") {
            dao.listScanRule(w).forEach { dao.deleteScanRule(w, it.id) }
            w
        }

    suspend fun remove(w: String, op: String, record: Any) =
        desk.write(w, op, "remove." + record.javaClass.simpleName) {
            when (record) {
                is Task -> {
                    dao.listTask(w).filter { it.parentId == record.id }.forEach { dao.deleteTask(w, it.id) }
                    dao.deleteTask(w, record.id)
                }
                is RegisterLine -> {
                    if (record.expenseId != null && books.expense(record.expenseId)?.status == EntryStatus.ACTIVE)
                        refuse(Problem.STILL_IN_USE)
                    dao.deleteRegisterLine(w, record.id)
                }
                is SeatingTable -> {
                    dao.listInvite(w).filter { it.tableId == record.id }.forEach { dao.change(it.copy(tableId = null)) }
                    dao.deleteSeatingTable(w, record.id)
                }
                is Hotel -> {
                    val rooms = dao.listRoom(w).filter { it.hotelId == record.id }
                    if (
                        dao.listStay(w).any { s -> s.status != StayStatus.CANCELLED && rooms.any { it.id == s.roomId } }
                    )
                        refuse(Problem.STILL_IN_USE)
                    dao.deleteHotel(w, record.id)
                }
                is Vehicle -> {
                    if (dao.listTrip(w).any { it.vehicleId == record.id && it.status != TripStatus.CANCELLED })
                        refuse(Problem.STILL_IN_USE)
                    dao.listTrip(w)
                        .filter { it.vehicleId == record.id }
                        .forEach { dao.change(it.copy(vehicleId = null)) }
                    dao.deleteVehicle(w, record.id)
                }
                is Trip -> dao.deleteTrip(w, record.id)
                is Stay -> dao.deleteStay(w, record.id)
                is Room -> {
                    if (dao.listStay(w).any { it.roomId == record.id && it.status != StayStatus.CANCELLED })
                        refuse(Problem.STILL_IN_USE)
                    dao.deleteRoom(w, record.id)
                }
                is ShoppingItem -> {
                    if (record.expenseId != null) refuse(Problem.STILL_IN_USE)
                    dao.deleteShoppingItem(w, record.id)
                }
                is Jewellery -> {
                    if (record.expenseId != null) refuse(Problem.STILL_IN_USE)
                    dao.deleteJewellery(w, record.id)
                }
                is Household -> {
                    log("household", record.id, "archived", record.name)
                    dao.change(record.copy(archived = true, updatedAt = now))
                }
                is ScanRule -> dao.deleteScanRule(w, record.id)
                is MetalRate -> dao.deleteMetalRate(w, record.id)
                is Dispatch -> dao.deleteDispatch(w, record.id)
                is Milestone -> {
                    if (books.paidOn(record).isPositive) refuse(Problem.STILL_IN_USE)
                    dao.deleteMilestone(w, record.id)
                }
                else -> error("no way to remove ${record.javaClass.simpleName}")
            }
            w
        }

    private suspend fun Entry.put(r: Any): String =
        when (r) {
            is Task -> {
                check(Rules.text(r.title, "title"))
                val o = dao.getTask(w, r.id)
                if (o == null) dao.add(r.copy(weddingId = w, createdAt = now, updatedAt = now))
                else dao.change(r.copy(weddingId = w, createdAt = o.createdAt, updatedAt = now))
                r.id
            }
            is RegisterLine -> {
                check(
                    Rules.text(r.title, "title"),
                    if (r.amount?.isNegative == true) Issue(Problem.NOT_POSITIVE, "amount") else null,
                    if ((r.count ?: 0) < 0 || (r.target ?: 0) < 0) Issue(Problem.NOT_POSITIVE, "count") else null,
                )
                val o = dao.getRegisterLine(w, r.id)
                if (o?.expenseId != null && r.expenseId != null && o.amount != r.amount)
                    refuse(Problem.STILL_IN_USE, "amount")
                if (o == null) dao.add(r.copy(weddingId = w, createdAt = now, updatedAt = now))
                else dao.change(r.copy(weddingId = w, createdAt = o.createdAt, updatedAt = now))
                r.id
            }
            is ShoppingItem -> {
                check(Rules.text(r.name, "name"))
                if (r.quantity < 1) refuse(Problem.NOT_POSITIVE, "quantity")
                val o = dao.getShoppingItem(w, r.id)
                if (o == null) dao.add(r.copy(weddingId = w, at = now, updatedAt = now))
                else
                    dao.change(
                        r.copy(weddingId = w, at = o.at, updatedAt = now, expenseId = r.expenseId ?: o.expenseId)
                    )
                r.id
            }
            is Jewellery -> {
                check(Rules.text(r.name, "name"))
                if (r.netMg < 0 || r.grossMg < r.netMg) refuse(Problem.TOTAL_MISMATCH, "weight")
                val o = dao.getJewellery(w, r.id)
                if (o == null) dao.add(r.copy(weddingId = w, at = now))
                else dao.change(r.copy(weddingId = w, at = o.at, expenseId = r.expenseId ?: o.expenseId))
                r.id
            }
            is MetalRate -> {
                check(Rules.amount(r.perGram, "rate"))
                if (dao.getMetalRate(w, r.id) == null) dao.add(r.copy(weddingId = w))
                else dao.change(r.copy(weddingId = w))
                r.id
            }
            is Hotel -> {
                check(Rules.text(r.name, "name"))
                val o = dao.getHotel(w, r.id)
                if (o == null) dao.add(r.copy(weddingId = w, at = now))
                else dao.change(r.copy(weddingId = w, at = o.at))
                r.id
            }
            is Room -> {
                check(Rules.text(r.number, "number"))
                if (r.capacity < 1) refuse(Problem.NOT_POSITIVE, "capacity")
                if (dao.getRoom(w, r.id) == null) dao.add(r.copy(weddingId = w)) else dao.change(r.copy(weddingId = w))
                r.id
            }
            is Stay -> {
                val room = dao.getRoom(w, r.roomId) ?: refuse(Problem.NOT_FOUND, "room")
                if (r.to <= r.from) refuse(Problem.DATE_ORDER, "to")
                if (r.people < 1) refuse(Problem.NOT_POSITIVE, "people")
                if (r.status != StayStatus.CANCELLED) {
                    val same =
                        dao.listStay(w)
                            .filter {
                                it.roomId == r.roomId &&
                                    it.id != r.id &&
                                    it.status != StayStatus.CANCELLED &&
                                    it.from < r.to &&
                                    r.from < it.to
                            }
                            .sumOf { it.people }
                    if (same + r.people > room.capacity)
                        refuse(Problem.MORE_THAN_AVAILABLE, "people", (room.capacity - same).toString())
                }
                val o = dao.getStay(w, r.id)
                if (o == null) dao.add(r.copy(weddingId = w, at = now))
                else dao.change(r.copy(weddingId = w, at = o.at))
                r.id
            }
            is Vehicle -> {
                check(Rules.text(r.name, "name"))
                if (r.seats < 1) refuse(Problem.NOT_POSITIVE, "seats")
                val o = dao.getVehicle(w, r.id)
                if (o == null) dao.add(r.copy(weddingId = w, at = now))
                else dao.change(r.copy(weddingId = w, at = o.at))
                r.id
            }
            is Trip -> {
                if (r.people < 0) refuse(Problem.NOT_POSITIVE, "people")
                r.vehicleId?.let { v ->
                    val x = dao.getVehicle(w, v) ?: refuse(Problem.NOT_FOUND, "vehicle")
                    if (r.people > x.seats && r.kind != TripKind.SHUTTLE && r.kind != TripKind.PROCESSION)
                        refuse(Problem.MORE_THAN_AVAILABLE, "people", x.seats.toString())
                }
                val o = dao.getTrip(w, r.id)
                if (o == null) dao.add(r.copy(weddingId = w, at = now))
                else dao.change(r.copy(weddingId = w, at = o.at))
                r.id
            }
            is SeatingTable -> {
                check(Rules.text(r.name, "name"))
                if (r.seats < 1) refuse(Problem.NOT_POSITIVE, "seats")
                if (dao.getSeatingTable(w, r.id) == null) dao.add(r.copy(weddingId = w))
                else dao.change(r.copy(weddingId = w))
                r.id
            }
            is Dispatch -> {
                val o = dao.getDispatch(w, r.id)
                if (o == null) dao.add(r.copy(weddingId = w, at = now))
                else dao.change(r.copy(weddingId = w, at = o.at))
                r.id
            }
            is Document -> {
                check(Rules.text(r.title, "title"))
                val o = dao.getDocument(w, r.id)
                if (o == null) dao.add(r.copy(weddingId = w, at = now))
                else dao.change(r.copy(weddingId = w, at = o.at))
                r.id
            }
            is Scan -> {
                val o = dao.getScan(w, r.id)
                if (o == null) dao.add(r.copy(weddingId = w, at = now, updatedAt = now))
                else {
                    if (o.status == ScanStatus.POSTED && r.status != ScanStatus.POSTED) refuse(Problem.ALREADY_RECORDED)
                    dao.change(r.copy(weddingId = w, at = o.at, updatedAt = now))
                }
                r.id
            }
            is ScanRule -> {
                check(Rules.text(r.pattern, "pattern"))
                val o = dao.listScanRule(w).find { it.id == r.id || it.pattern == r.pattern }
                if (o == null) dao.add(r.copy(weddingId = w, at = now))
                else dao.change(r.copy(id = o.id, weddingId = w, at = o.at))
                r.id
            }
            is Setting -> {
                if (dao.change(r.copy(weddingId = w)) == 0) dao.add(r.copy(weddingId = w))
                r.name
            }
            is Household -> putHousehold(r, null, null)
            else -> error("no way to save ${r.javaClass.simpleName}")
        }

    private fun String.digits() = latinDigits().filter(Char::isDigit).takeLast(10).takeIf { it.length == 10 }
}
