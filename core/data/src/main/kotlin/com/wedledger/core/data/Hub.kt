package com.wedledger.core.data

import androidx.room.withTransaction
import com.wedledger.core.common.ApplicationScope
import com.wedledger.core.common.DefaultDispatcher
import com.wedledger.core.common.IoDispatcher
import com.wedledger.core.common.TimeSource
import com.wedledger.core.database.RecordsDao
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.finance.Books
import com.wedledger.core.finance.MahrBook
import com.wedledger.core.inventory.Kitchen
import com.wedledger.core.model.*
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

/** Tasks and all the simple lists. */
class Plans(tasks: List<Task>, lines: List<RegisterLine>, mode: Mode, val today: LocalDate) {
    val tasks = tasks.filter { mode.shows(it.side) }
    val top =
        this.tasks
            .filter { it.parentId == null }
            .sortedWith(
                compareBy(
                    { it.doneAt != null },
                    { it.dueOn ?: LocalDate.MAX },
                    { it.dueAt },
                    { -it.priority.ordinal },
                    { it.position },
                )
            )
    val open
        get() = top.filter { it.doneAt == null }

    val done
        get() = top.filter { it.doneAt != null }.sortedByDescending { it.doneAt }

    val overdue
        get() = open.filter { it.dueOn != null && it.dueOn!! < today }

    fun parts(t: Task) = tasks.filter { it.parentId == t.id }.sortedBy { it.position }

    fun task(id: String?) = tasks.find { it.id == id }

    private val lists =
        lines
            .filter { mode.shows(it.side) }
            .groupBy { it.list }
            .mapValues { (_, l) ->
                l.sortedWith(compareBy({ it.date ?: LocalDate.MAX }, { it.time }, { it.position }, { it.createdAt }))
            }

    fun list(name: String): List<RegisterLine> = lists[name].orEmpty()

    fun line(id: String?) = lists.values.firstNotNullOfOrNull { l -> l.find { it.id == id } }

    val all
        get() = lists.values.flatten()
}

/** Shopping, jewellery, rooms and vehicles. */
class Things(
    val shopping: List<ShoppingItem>,
    val jewellery: List<Jewellery>,
    val rates: List<MetalRate>,
    val hotels: List<Hotel>,
    val rooms: List<Room>,
    val stays: List<Stay>,
    val vehicles: List<Vehicle>,
    val trips: List<Trip>,
) {
    fun rate(m: Metal, fineness: Int): MetalRate? =
        rates.filter { it.metal == m && it.fineness == fineness }.maxByOrNull { it.date }

    fun roomsOf(h: Hotel) = rooms.filter { it.hotelId == h.id }.sortedBy { it.position }

    fun staysIn(r: Room) = stays.filter { it.roomId == r.id && it.status != StayStatus.CANCELLED }.sortedBy { it.from }

    fun vehicle(id: String?) = vehicles.find { it.id == id }
}

/** Documents, scans, private Mahr and the small settings of a wedding. */
class Papers(
    val documents: List<Document>,
    val scans: List<Scan>,
    val rules: List<ScanRule>,
    val mahr: MahrBook?,
    val signOffs: List<SignOff>,
    settings: List<Setting>,
    val history: List<AuditEntry>,
) {
    private val settings = settings.associate { it.name to it.value }

    fun setting(name: String): String? = settings[name]

    fun settings(start: String): Map<String, String> = settings.filterKeys { it.startsWith(start) }

    fun flag(name: String, default: Boolean) = settings[name]?.let { it == "1" } ?: default

    fun of(kind: String, id: String?) = documents.filter { it.linkKind == kind && it.linkId == id && !it.archived }

    fun document(id: String?) = documents.find { it.id == id }

    fun scan(id: String?) = scans.find { it.id == id }
}

/** One part of a wedding: how many records it has and how many microseconds reading them took. */
data class Timing(val part: Part, val records: Int, val micros: Long) {
    enum class Part {
        MONEY,
        KITCHEN,
        GUESTS,
        PLANS,
        PAPERS,
    }
}

/**
 * What the screens show, kept up to date by the database. Everything is loaded in one transaction, so a screen never
 * sees half of a change.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class Hub
@Inject
constructor(
    private val db: WedLedgerDatabase,
    val preferences: PreferenceStore,
    private val time: TimeSource,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val io: CoroutineDispatcher,
    @DefaultDispatcher private val cpu: CoroutineDispatcher,
) {
    private val dao = db.records()

    private fun <T> Flow<T>.keep(first: T): StateFlow<T> = stateIn(scope, SharingStarted.WhileSubscribed(5_000), first)

    /** Changes at midnight, also when the app stays open: a payment that was due today is overdue tomorrow. */
    val today: StateFlow<LocalDate> = flow {
        while (true) {
            emit(time.today())
            delay(60_000)
        }
    }
        .distinctUntilChanged()
        .keep(time.today())
    val prefs: StateFlow<Prefs?> =
        preferences.flow.map<Prefs, Prefs?> { it }.stateIn(scope, SharingStarted.Eagerly, null)
    /** Null while loading; an empty list means there is no wedding yet. */
    val weddings: StateFlow<List<Wedding>?> =
        dao.watchWedding()
            .map<List<Wedding>, List<Wedding>?> { l ->
                l.sortedWith(compareBy({ it.status }, { it.startDate ?: LocalDate.MAX }, { it.createdAt }))
            }
            .flowOn(io)
            .keep(null)
    /** The user's own sets of ceremonies, and the backups made from this phone. Neither belongs to one wedding. */
    val templates: StateFlow<List<SavedTemplate>> =
        dao.watchSavedTemplate().map { l -> l.sortedBy { it.name.lowercase() } }.flowOn(io).keep(emptyList())
    val backups: StateFlow<List<BackupRecord>> =
        dao.watchBackupRecord().map { l -> l.sortedByDescending { it.at } }.flowOn(io).keep(emptyList())
    val weddingId: Flow<String?> =
        combine(preferences.flow.map { it.weddingId }.distinctUntilChanged(), weddings) { chosen, all ->
                all?.let { l ->
                    (l.find { it.id == chosen }
                            ?: l.firstOrNull { it.status == WeddingStatus.ACTIVE }
                            ?: l.firstOrNull())
                        ?.id
                }
            }
            .distinctUntilChanged()

    /** Every wedding that is still being planned, loaded once. For reminders, which run while no screen is open. */
    suspend fun everything(): List<Pair<Books, Plans>> =
        withContext(io) {
            val all = dao.watchWedding().first().filter { it.status == WeddingStatus.ACTIVE }
            all.mapNotNull { w ->
                db.withTransaction {
                    dao.getWedding(w.id)?.let { x ->
                        Books(dao.money(x), time.today()) to
                            Plans(dao.listTask(x.id), dao.listRegisterLine(x.id), x.mode, time.today())
                    }
                }
            }
        }

    /** The books and papers of one wedding, for work that goes on while no screen shows it. */
    suspend fun of(id: String): Pair<Books, Papers>? =
        withContext(io) {
            db.withTransaction { dao.getWedding(id)?.let { w -> Books(dao.money(w), time.today()) to dao.papersOf(w) } }
        }

    /**
     * How long the phone needs right now to read one wedding, part by part, straight from the encrypted database and
     * with all its sums.
     */
    suspend fun measure(id: String): List<Timing> =
        withContext(io) {
            val w = dao.getWedding(id) ?: return@withContext emptyList()
            val d = time.today()
            suspend fun part(p: Timing.Part, load: suspend () -> Int): Timing {
                val from = System.nanoTime()
                val n = db.withTransaction { load() }
                return Timing(p, n, (System.nanoTime() - from) / 1_000)
            }
            listOf(
                part(Timing.Part.MONEY) {
                    val r = dao.money(w)
                    Books(r, d).total
                    r.expenses.size + r.payments.size
                },
                part(Timing.Part.KITCHEN) {
                    val r = dao.kitchen(id)
                    Kitchen(r, w.mode, d).byItem.size + r.moves.size
                },
                part(Timing.Part.GUESTS) {
                    dao.listHousehold(id).size + dao.listGuest(id).size + dao.listInvite(id).size
                },
                part(Timing.Part.PLANS) { dao.listTask(id).size + dao.listRegisterLine(id).size },
                part(Timing.Part.PAPERS) { dao.papersOf(w).let { it.documents.size + it.scans.size } },
            )
        }

    companion object {
        /**
         * Whether a whole database adds up: every wedding's money and stock, each worked out in two ways. The last test
         * of a restored backup.
         */
        suspend fun sound(db: WedLedgerDatabase, today: LocalDate): Boolean =
            db.records().let { dao ->
                dao.watchWedding().first().all { w ->
                    db.withTransaction {
                        Books(dao.money(w), today).isSound && Kitchen(dao.kitchen(w.id), w.mode, today).isSound
                    }
                }
            }
    }

    suspend fun choose(id: String?) = preferences.change { it.copy(weddingId = id) }

    private fun <T : Any> watch(vararg tables: String, load: suspend RecordsDao.(Wedding) -> T): Flow<T?> =
        weddingId
            .flatMapLatest { id ->
                if (id == null) flowOf(null)
                else
                    db.invalidationTracker.createFlow(*tables).conflate().map {
                        db.withTransaction { dao.getWedding(id)?.let { dao.load(it) } }
                    }
            }
            .flowOn(io)

    val books: StateFlow<Books?> =
        combine(watch(*MONEY_TABLES) { money(it) }, today) { r, d -> r?.let { Books(it, d) } }.flowOn(cpu).keep(null)
    val kitchen: StateFlow<Kitchen?> =
        combine(watch(*KITCHEN_TABLES) { it.mode to kitchen(it.id) }, today) { r, d ->
                r?.let { (m, k) -> Kitchen(k, m, d) }
            }
            .flowOn(cpu)
            .keep(null)
    val guests: StateFlow<GuestBook?> =
        watch("weddings", "ceremonies", "households", "guests", "invites", "seating_tables", "dispatches") { w ->
                GuestBook(
                    GuestRecords(
                        listHousehold(w.id),
                        listGuest(w.id),
                        listInvite(w.id),
                        listSeatingTable(w.id),
                        listDispatch(w.id),
                    ),
                    w.mode,
                    listCeremony(w.id)
                        .filter { w.mode.shows(it.side) && it.status != CeremonyStatus.CANCELLED }
                        .sortedWith(compareBy({ it.date ?: LocalDate.MAX }, { it.startTime }, { it.position })),
                )
            }
            .flowOn(cpu)
            .keep(null)
    val plans: StateFlow<Plans?> =
        combine(
                watch("weddings", "tasks", "register") { Triple(listTask(it.id), listRegisterLine(it.id), it.mode) },
                today,
            ) { r, d ->
                r?.let { Plans(it.first, it.second, it.third, d) }
            }
            .keep(null)
    val things: StateFlow<Things?> =
        watch("weddings", "shopping", "jewellery", "metal_rates", "hotels", "rooms", "stays", "vehicles", "trips") { w
                ->
                fun s(x: Side) = w.mode.shows(x)
                Things(
                    listShoppingItem(w.id).filter { s(it.side) },
                    listJewellery(w.id).filter { s(it.side) },
                    listMetalRate(w.id),
                    listHotel(w.id).filter { s(it.side) },
                    listRoom(w.id),
                    listStay(w.id),
                    listVehicle(w.id).filter { s(it.side) },
                    listTrip(w.id)
                        .filter { s(it.side) }
                        .sortedWith(compareBy({ it.date ?: LocalDate.MAX }, { it.time })),
                )
            }
            .keep(null)
    val papers: StateFlow<Papers?> =
        watch(
                "weddings",
                "documents",
                "scans",
                "scan_rules",
                "mahr",
                "mahr_payments",
                "sign_offs",
                "settings",
                "audit",
            ) { w ->
                papersOf(w)
            }
            .keep(null)
}

internal suspend fun RecordsDao.papersOf(w: Wedding) =
    Papers(
        listDocument(w.id).filter { w.mode.shows(it.side) && !it.archived }.sortedByDescending { it.at },
        listScan(w.id).sortedByDescending { it.at },
        listScanRule(w.id),
        listMahr(w.id).firstOrNull()?.let { MahrBook(it, listMahrPayment(w.id)) },
        listSignOff(w.id),
        listSetting(w.id),
        listAuditEntry(w.id).sortedByDescending { it.id },
    )
