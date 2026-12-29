package com.wedledger.core.model

data class GuestRecords(
    val households: List<Household> = emptyList(),
    val guests: List<Guest> = emptyList(),
    val invites: List<Invite> = emptyList(),
    val tables: List<SeatingTable> = emptyList(),
    val dispatches: List<Dispatch> = emptyList(),
)

data class CeremonyCount(
    val ceremony: Ceremony,
    val invited: Int,
    val attending: Int,
    val waiting: Int,
    val declined: Int,
    val arrived: Int,
    val households: Int,
)

data class TableLine(val table: SeatingTable, val taken: Int, val families: List<Household>) {
    val free
        get() = table.seats - taken
}

/**
 * Who comes to what. A person is counted once per ceremony, and once for the wedding as a whole however many ceremonies
 * they attend.
 */
class GuestBook(private val r: GuestRecords, mode: Mode, val ceremonies: List<Ceremony>) {
    val households = r.households.filter { !it.archived && mode.shows(it.side) }.sortedBy { it.name.lowercase() }
    private val shown = households.mapTo(HashSet()) { it.id }
    private val byId = households.associateBy { it.id }
    val invites = r.invites.filter { it.householdId in shown }
    private val invitesOf = invites.groupBy { it.householdId }
    private val peopleOf = r.guests.filter { it.householdId in shown }.groupBy { it.householdId }

    fun household(id: String?) = byId[id]

    fun people(h: Household) = peopleOf[h.id].orEmpty().sortedBy { it.position }

    fun invites(h: Household) = invitesOf[h.id].orEmpty()

    fun ceremony(id: String) = ceremonies.find { it.id == id }

    /** Yes as soon as they come to one ceremony, no only when they declined everything. */
    fun answer(h: Household): Rsvp {
        val i = invites(h)
        return when {
            i.any { it.rsvp == Rsvp.YES } -> Rsvp.YES
            i.isNotEmpty() && i.all { it.rsvp == Rsvp.NO } -> Rsvp.NO
            i.any { it.rsvp == Rsvp.MAYBE } -> Rsvp.MAYBE
            else -> Rsvp.PENDING
        }
    }

    /** The most people of a family who come to any one ceremony. */
    fun attending(h: Household): Int =
        invites(h).filter { it.rsvp == Rsvp.YES }.maxOfOrNull { it.attending ?: it.seats } ?: 0

    val invited: Int by lazy { households.filter { invites(it).isNotEmpty() }.sumOf { it.seats } }
    val seats: Int by lazy { households.sumOf { it.seats } }
    val attending: Int by lazy { households.sumOf(::attending) }
    val waiting: List<Household> by lazy {
        households.filter { invites(it).isNotEmpty() && answer(it) in listOf(Rsvp.PENDING, Rsvp.MAYBE) }
    }
    val declined: List<Household> by lazy { households.filter { answer(it) == Rsvp.NO } }
    /** Share of invited seats that have an answer, in basis points; null while nobody is invited. */
    val answeredBp: Int? by lazy {
        if (invited == 0) null else ((invited - waiting.sumOf { it.seats }) * 10_000L / invited).toInt()
    }
    val vip
        get() = households.filter { it.vip || it.elder }

    val outstation
        get() = households.filter { it.outstation }

    val byCeremony: List<CeremonyCount> by lazy {
        val m = invites.groupBy { it.ceremonyId }
        ceremonies.map { c ->
            val i = m[c.id].orEmpty()
            CeremonyCount(
                c,
                i.sumOf { it.seats },
                i.filter { it.rsvp == Rsvp.YES }.sumOf { it.attending ?: it.seats },
                i.filter { it.rsvp == Rsvp.PENDING || it.rsvp == Rsvp.MAYBE }.sumOf { it.seats },
                i.filter { it.rsvp == Rsvp.NO }.sumOf { it.seats },
                i.sumOf { it.arrived },
                i.size,
            )
        }
    }

    /**
     * People who come, by what they eat. Those nobody asked are counted under null and never put into a group by
     * guessing.
     */
    fun diets(): Map<Diet?, Int> {
        val out = HashMap<Diet?, Int>()
        for (h in households) {
            var left = attending(h)
            if (left == 0) continue
            for (p in people(h)) {
                if (left == 0) break
                out.merge(p.diet, 1, Int::plus)
                left--
            }
            if (left > 0) out.merge(null, left, Int::plus)
        }
        return out
    }

    fun ages(): Map<AgeGroup, Int> {
        val out = HashMap<AgeGroup, Int>()
        for (h in households) {
            var left = attending(h)
            if (left == 0) continue
            for (p in people(h)) {
                if (left == 0) break
                out.merge(p.age, 1, Int::plus)
                left--
            }
            if (left > 0) out.merge(AgeGroup.ADULT, left, Int::plus)
        }
        return out
    }

    val allergies: List<Pair<Household, Guest>> by lazy {
        households.flatMap { h -> people(h).filter { it.allergy.isNotBlank() }.map { h to it } }
    }
    val plusOnes: Int by lazy { households.sumOf { h -> people(h).count { it.plusOne } } }

    fun tables(ceremonyId: String): List<TableLine> {
        val i =
            invites
                .filter { it.ceremonyId == ceremonyId && it.tableId != null && it.rsvp != Rsvp.NO }
                .groupBy { it.tableId }
        return r.tables
            .filter { it.ceremonyId == ceremonyId }
            .sortedBy { it.position }
            .map { t ->
                val x = i[t.id].orEmpty()
                TableLine(t, x.sumOf { it.attending ?: it.seats }, x.mapNotNull { household(it.householdId) })
            }
    }

    val dispatches = r.dispatches.filter { it.householdId in shown }.sortedByDescending { it.at }

    fun sent(h: Household) = dispatches.filter {
        it.householdId == h.id && it.status != SendStatus.QUEUED && it.status != SendStatus.FAILED
    }

    /** The same family twice: the same phone number, or the same name in the same town. */
    val doubles: List<List<Household>> by lazy {
        val phone =
            households
                .filter { it.phone.filter(Char::isDigit).length >= 10 }
                .groupBy { it.phone.latinDigits().filter(Char::isDigit).takeLast(10) }
                .values
                .filter { it.size > 1 }
        val seen = phone.flatten().mapTo(HashSet()) { it.id }
        phone +
            households
                .filter { it.id !in seen }
                .groupBy { it.name.trim().lowercase() to it.city.trim().lowercase() }
                .values
                .filter { it.size > 1 }
    }
}
