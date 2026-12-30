package com.wedledger.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.room.Room
import com.wedledger.core.backup.AutoBackup
import com.wedledger.core.backup.BackupDesk
import com.wedledger.core.backup.Backups
import com.wedledger.core.backup.Portable
import com.wedledger.core.common.Outcome
import com.wedledger.core.common.TimeSource
import com.wedledger.core.common.issues
import com.wedledger.core.data.*
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.model.*
import com.wedledger.core.reading.PageText
import com.wedledger.core.scan.ScanDesk
import com.wedledger.core.scan.TextReader
import com.wedledger.core.security.DatabaseKey
import com.wedledger.core.security.SecretFile
import com.wedledger.core.security.SecureFiles
import com.wedledger.core.security.Wrapper
import com.wedledger.core.ui.ScreenModel
import com.wedledger.feature.documents.ExportModel
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The day on which the design's examples make sense: 42 days before the wedding. */
class FixedClock(var day: LocalDate = LocalDate.of(2027, 10, 31)) : TimeSource {
    private var n = 0L

    override fun nowMillis() = day.toEpochDay() * 86_400_000 + ++n * 1000

    override fun today() = day

    override fun zone(): java.time.ZoneId = ZoneOffset.UTC
}

/**
 * A corner of its own for the made-up wedding: on a phone the installed app keeps its settings and files under the
 * usual names.
 */
private class Aside(base: Context) : android.content.ContextWrapper(base) {
    private val at = File(base.filesDir, "aside/${newId()}").apply { mkdirs() }

    override fun getApplicationContext(): Context = this

    override fun getFilesDir() = File(at, "files").apply { mkdirs() }

    override fun getNoBackupFilesDir() = File(at, "none").apply { mkdirs() }

    override fun getCacheDir() = File(at, "cache").apply { mkdirs() }

    override fun getDatabasePath(name: String) = File(File(at, "databases").apply { mkdirs() }, name)

    override fun getSharedPreferences(name: String, mode: Int) =
        super.getSharedPreferences("aside-${at.name}-$name", mode)
}

/**
 * The real repositories over a database in memory, filled with a made-up wedding whose figures are those of the design,
 * so both can be laid side by side.
 */
class World(real: Context, val clock: FixedClock = FixedClock()) {
    private val context: Context = Aside(real)
    val db: WedLedgerDatabase =
        Room.inMemoryDatabaseBuilder(context, WedLedgerDatabase::class.java)
            .addCallback(Vault.ForeignKeys)
            .allowMainThreadQueries()
            .build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val desk = Desk(db, clock)
    val ledger = Ledger(desk)
    val pantry = Pantry(desk)
    val registry = Registry(desk)
    val setup = Setup(db, clock)
    val preferences = PreferenceStore(context, scope)
    val hub = Hub(db, preferences, clock, scope, Dispatchers.IO, Dispatchers.Default)
    /**
     * Papers are kept as the app keeps them, only the key isn't in the phone's key store, which a computer doesn't
     * have.
     */
    private val wrapper =
        object : Wrapper {
            override fun wrap(plain: ByteArray) = plain

            override fun unwrap(blob: ByteArray) = blob
        }
    val secure = SecureFiles(SecretFile(File(context.filesDir, "demo/${newId()}"), wrapper))
    val documents = DocumentStore(context, secure, registry, db, Dispatchers.IO)
    val lock = AppLock(context, wrapper, preferences, scope)
    val backups by lazy {
        val b =
            Backups(
                context,
                db,
                DatabaseKey(SecretFile(File(context.filesDir, "demo/${newId()}"), wrapper)),
                documents,
                secure,
                preferences,
                clock,
                Dispatchers.IO,
            )
        BackupDesk(
            context,
            b,
            AutoBackup(context, b, wrapper, clock, Dispatchers.IO),
            Portable(context, db, documents, clock, Dispatchers.IO),
            scope,
            Dispatchers.IO,
        )
    }

    /** Reads what the test lays in front of it instead of looking at the picture: ML Kit only runs on a phone. */
    class SampleReader : TextReader() {
        val next = ArrayDeque<PageText>()

        override suspend fun readTurned(b: Bitmap) = Turned(next.removeFirstOrNull() ?: PageText(), 0)
    }

    val reader = SampleReader()
    val scans =
        ScanDesk(
            context,
            documents,
            registry,
            ledger,
            db,
            hub,
            reader,
            clock,
            scope,
            Dispatchers.IO,
            Dispatchers.Default,
        )

    fun exports() = ExportModel(context, hub, documents, Dispatchers.IO)

    fun model() = ScreenModel(hub, ledger, pantry, registry, setup)

    val w = "demo"
    private val day
        get() = clock.day

    private val both = Side.SHARED

    private fun op() = newId()

    private fun cat(k: String) = Catalogue.categoryId(w, k)

    private fun Outcome<String>.ok(): String =
        (this as? Outcome.Done)?.value ?: error("the example data was refused: ${issues()}")

    suspend fun fill() {
        val d = LocalDate.of(2027, 12, 12)
        setup
            .create(
                Wedding(
                    w,
                    "Aarav & Meera",
                    "Aarav Sharma",
                    "Meera Nair",
                    Mode.BOTH,
                    d.plusDays(0),
                    d.plusDays(2),
                    "Lucknow",
                    "Heritage Palace",
                    1_500_000.rupees,
                    150_000.rupees,
                    traditions = "interfaith,civil",
                    guestsExpected = 350,
                )
            )
            .ok()
        ledger
            .setCaps(
                w,
                op(),
                mapOf(
                    cat("catering") to 450_000.rupees,
                    cat("venue") to 330_000.rupees,
                    cat("jewellery") to 300_000.rupees,
                    cat("attire") to 150_000.rupees,
                    cat("decor") to 120_000.rupees,
                ),
            )
            .ok()
        fun c(id: String, en: String, hi: String, plus: Long, h: Int, m: Int, guests: Int, budget: Int, venue: String) =
            Ceremony(
                id,
                w,
                both,
                en,
                hi,
                date = d.plusDays(plus),
                startTime = LocalTime.of(h, m),
                endTime = LocalTime.of((h + 3).coerceAtMost(23), m),
                venue = venue,
                address = "Heritage Palace, Gomti Nagar, Lucknow",
                capacity = guests + 70,
                guestsExpected = guests,
                budget = budget.rupees,
            )
        for (x in
            listOf(
                c("mehndi", "Welcome & Mehndi", "स्वागत व मेहंदी", 0, 16, 0, 180, 180_000, "Courtyard Lawn"),
                c("sangeet", "Sangeet Evening", "संगीत संध्या", 0, 20, 0, 240, 260_000, "Grand Pavilion"),
                c("morning", "Morning Rituals", "सुबह की रस्में", 1, 10, 0, 120, 140_000, "Heritage Hall"),
                c("vows", "Main Vows & Signing", "मुख्य रस्म व हस्ताक्षर", 1, 18, 30, 300, 330_000, "Grand Pavilion"),
                c("reception", "Grand Reception", "भव्य दावत", 2, 19, 30, 350, 540_000, "Grand Ballroom"),
            )) registry.saveCeremony(w, op(), x).ok()
        for ((id, n, s, r) in
            listOf(
                listOf("m1", "Aarav Sharma", "GROOM", "OWNER"),
                listOf("m2", "Meera Nair", "BRIDE", "OWNER"),
                listOf("m3", "Rohan Sharma", "GROOM", "APPROVER"),
                listOf("m4", "Kavita Nair", "BRIDE", "VIEWER"),
                listOf("m5", "Rajeev Uncle", "GROOM", "EDITOR"),
            )) ledger
            .saveMember(
                w,
                op(),
                Member(
                    id,
                    w,
                    Side.valueOf(s),
                    n,
                    if (id > "m2") "Family" else "",
                    "+91 98200 1122${id.last()}",
                    MemberRole.valueOf(r),
                ),
            )
            .ok()
        ledger
            .saveAccount(
                w,
                op(),
                Account(
                    "hdfc",
                    w,
                    both,
                    "HDFC Joint Wedding Pool",
                    AccountKind.BANK,
                    "4910",
                    opening = 900_000.rupees,
                    isDefault = true,
                ),
            )
            .ok()
        ledger
            .saveAccount(
                w,
                op(),
                Account("icici", w, both, "ICICI UPI Handle", AccountKind.UPI, "8821", "wedpool@icici", 200_000.rupees),
            )
            .ok()
        ledger
            .transfer(w, op(), Transfer(op(), w, "hdfc", "$w:cash", 200_000.rupees, day.minusDays(20), note = "ATM"))
            .ok()
        for ((id, n, trade, city) in
            listOf(
                listOf("caterer", "Royal Marquee Catering", "Catering", "Lucknow"),
                listOf("lawn", "Gomti Banquet Lawn", "Venue", "Lucknow"),
                listOf("jewels", "Zaveri Heritage Jewels", "Jewellery", "Jaipur"),
                listOf("flowers", "Noor Floral & Mandap", "Decoration", "Lucknow"),
                listOf("atelier", "Zardozi Atelier", "Clothing", "Lucknow"),
                listOf("audio", "Noorani Lighting & Sound", "Music & lighting", "Udaipur"),
                listOf("prism", "Prism AV & Stage", "Music & lighting", "Delhi"),
            )) ledger
            .saveVendor(
                w,
                op(),
                Vendor(
                    id,
                    w,
                    both,
                    VendorKind.VENDOR,
                    n,
                    trade,
                    "R. Kulkarni",
                    "+91 98110 4421${id.length}",
                    city = city,
                    rating = 48,
                ),
            )
            .ok()
        suspend fun deal(v: String, category: String, agreed: Int) =
            ledger
                .saveContract(
                    w,
                    op(),
                    Contract(
                        "k-$v",
                        w,
                        both,
                        v,
                        title = "Agreement",
                        number = "CNT-2027-0${v.length}",
                        agreed = agreed.rupees,
                        categoryId = cat(category),
                        status = ContractStatus.SIGNED,
                        signedOn = day.minusDays(25),
                        cancellationTerms = "Full date shift up to 15 days before; half of the advance is returned.",
                        overtimeTerms = "After midnight ₹8,000 per hour.",
                    ),
                )
                .ok()
        deal("caterer", "catering", 300_000)
        deal("lawn", "venue", 225_000)
        suspend fun bill(
            id: String,
            title: String,
            amount: Int,
            category: String,
            v: String?,
            ago: Long,
            y: String? = null,
            k: String? = null,
            due: Long? = null,
            no: String = "",
            taxBp: Int? = null,
            tags: String = "",
        ) =
            ledger
                .addExpense(
                    w,
                    op(),
                    NewExpense(
                        Expense(
                            id,
                            w,
                            both,
                            title,
                            amount.rupees,
                            day.minusDays(ago),
                            cat(category),
                            y,
                            v,
                            k,
                            invoiceNo = no,
                            taxBp = taxBp,
                            tax = taxBp?.let { amount.rupees.taxInside(it) },
                            billed = no.isNotBlank(),
                            dueOn = due?.let { day.plusDays(it) },
                            tags = tags,
                        )
                    ),
                )
                .ok()
        bill(
            "e1",
            "Royal Marquee Catering",
            300_000,
            "caterer",
            "caterer",
            14,
            "reception",
            "k-caterer",
            no = "INV-2027-418",
            taxBp = 500,
            tags = "#gst-invoice",
        )
        bill(
            "e2",
            "Gomti Banquet Lawn",
            225_000,
            "venue",
            "lawn",
            17,
            null,
            "k-lawn",
            no = "GBL-77",
            taxBp = 1800,
            tags = "#gst-invoice #shared",
        )
        bill("e3", "Zaveri Heritage Jewels", 200_000, "jewellery", "jewels", 22, no = "ZH-1021", taxBp = 300, due = 12)
        bill("e4", "Bridal and groom outfits", 100_000, "attire", "atelier", 24, "vows", no = "ZA-9")
        bill(
            "e5",
            "Floral mandap & stage decor",
            150_000,
            "decor",
            "flowers",
            10,
            "mehndi",
            no = "FLR-884",
            taxBp = 1800,
        )
        for ((title, amount, days) in
            listOf(Triple("Catering 2nd instalment", 125_000, 2L), Triple("Venue balance", 100_000, 5L))) ledger
            .saveMilestone(
                w,
                op(),
                Milestone(
                    "i$days",
                    w,
                    both,
                    title,
                    amount.rupees,
                    day.plusDays(days),
                    if (days == 2L) "caterer" else "lawn",
                    if (days == 2L) "k-caterer" else "k-lawn",
                ),
            )
            .ok()
        suspend fun pay(
            amount: Int,
            bill: String,
            v: String,
            account: String,
            how: Method,
            ref: String,
            ago: Long,
            status: PaymentStatus = PaymentStatus.CLEARED,
        ) =
            ledger
                .pay(
                    w,
                    op(),
                    NewPayment(
                        Payment(
                                "p-$bill-$ago",
                                w,
                                both,
                                amount.rupees,
                                day.minusDays(ago),
                                how,
                                "",
                                accountId = account,
                                vendorId = v,
                                reference = ref,
                                status = status,
                            )
                            .let { p -> p.copy(payee = hubName(v)) },
                        listOf(bill to amount.rupees),
                    ),
                )
                .ok()
        pay(175_000, "e1", "caterer", "icici", Method.UPI, "432198041122", 14)
        pay(125_000, "e2", "lawn", "hdfc", Method.BANK, "NEFT9012445109", 17)
        pay(150_000, "e3", "jewels", "hdfc", Method.CARD, "7712", 22)
        pay(100_000, "e4", "atelier", "hdfc", Method.UPI, "430811902241", 21)
        pay(81_500, "e5", "flowers", "$w:cash", Method.CASH, "", 9, PaymentStatus.UNVERIFIED)
        ledger
            .pay(
                w,
                op(),
                NewPayment(
                    Payment(
                        "p-uncle",
                        w,
                        Side.GROOM,
                        18_500.rupees,
                        day.minusDays(8),
                        Method.UPI,
                        "Noor Floral & Mandap",
                        Funding.MEMBER,
                        memberId = "m5",
                        vendorId = "flowers",
                        reference = "UTR556677",
                    ),
                    listOf("e5" to 18_500.rupees),
                ),
            )
            .ok()
        money()
        registry
            .save(
                w,
                op(),
                Task(
                    "t1",
                    w,
                    both,
                    "Verify generator fuel & sound",
                    area = "Vendors & contracts",
                    ceremonyId = "mehndi",
                    memberId = "m3",
                    dueOn = day.plusDays(5),
                    priority = Priority.HIGH,
                ),
            )
            .ok()
        registry
            .save(
                w,
                op(),
                Task(
                    "t2",
                    w,
                    both,
                    "Collect marigold garlands",
                    area = "Ceremony materials",
                    ceremonyId = "mehndi",
                    memberId = "m4",
                    dueOn = day.minusDays(1),
                ),
            )
            .ok()
        registry
            .save(
                w,
                op(),
                Task(
                    "t3",
                    w,
                    both,
                    "Book the lawn",
                    area = "Venue & permits",
                    memberId = "m1",
                    doneAt = clock.nowMillis(),
                ),
            )
            .ok()
        registry
            .save(
                w,
                op(),
                RegisterLine(
                    "n1",
                    w,
                    both,
                    "notes",
                    "Confirm final plate count by 5 Dec",
                    "350 vegetarian and a Jain counter agreed with the caterer.",
                    "Catering",
                    state = "pinned",
                ),
            )
            .ok()
        ledger
            .saveGift(
                w,
                op(),
                Gift(
                    "g1",
                    w,
                    both,
                    Direction.RECEIVED,
                    GiftKind.CASH,
                    "Siddiqui family",
                    value = 21_000.rupees,
                    accountId = "$w:cash",
                    date = day.minusDays(3),
                    occasion = "Shagun",
                ),
            )
            .ok()
        day()
        people()
        preferences.change { it.copy(weddingId = w, onboarded = true) }
    }

    /**
     * Deposits, cheques, refunds, quotes and promises. None of them changes the totals above, which is the point of
     * keeping them apart.
     */
    private suspend fun money() {
        ledger
            .addDeposit(
                w,
                op(),
                Deposit(
                    "d1",
                    w,
                    both,
                    "Heritage lawn damage deposit",
                    50_000.rupees,
                    day.minusDays(15),
                    "hdfc",
                    "lawn",
                    refundDue = LocalDate.of(2027, 12, 20),
                ),
            )
            .ok()
        ledger
            .addDeposit(
                w,
                op(),
                Deposit(
                    "d2",
                    w,
                    both,
                    "Guest villa keys & linen",
                    25_000.rupees,
                    day.minusDays(12),
                    "hdfc",
                    refundDue = LocalDate.of(2027, 12, 19),
                ),
            )
            .ok()
        ledger.closeDeposit(w, op(), "d2", 25_000.rupees, Money.ZERO, day.minusDays(1), "hdfc", null, "").ok()
        ledger
            .pay(
                w,
                op(),
                NewPayment(
                    Payment(
                        "pdc",
                        w,
                        both,
                        75_000.rupees,
                        day.minusDays(2),
                        Method.CHEQUE,
                        "Gomti Banquet Lawn",
                        accountId = "hdfc",
                        vendorId = "lawn",
                        reference = "409124",
                        status = PaymentStatus.AWAITING,
                        chequeDate = day.plusDays(10),
                    ),
                    emptyList(),
                ),
            )
            .ok()
        ledger
            .pay(
                w,
                op(),
                NewPayment(
                    Payment(
                        "coach",
                        w,
                        both,
                        38_000.rupees,
                        day.minusDays(18),
                        Method.BANK,
                        "Airport coach",
                        accountId = "hdfc",
                        reference = "NEFT5512",
                    ),
                    emptyList(),
                ),
            )
            .ok()
        ledger
            .expectRefund(
                w,
                op(),
                Refund("r1", w, both, "Cancelled airport coach", 38_000.rupees, "coach", expectedOn = day.plusDays(5)),
            )
            .ok()
        ledger.receiveRefund(w, op(), "r1", 22_000.rupees, day.minusDays(3), "hdfc", Method.BANK, "NEFT8841").ok()
        ledger
            .saveQuote(
                w,
                op(),
                Quote(
                    "q1",
                    w,
                    "audio",
                    "Audio & lighting",
                    cat("music"),
                    "sangeet",
                    115_000.rupees,
                    1800,
                    true,
                    day.plusDays(32),
                ),
                listOf(QuoteLine(op(), w, "q1", "DG backup"), QuoteLine(op(), w, "q1", "LED wall")),
            )
            .ok()
        ledger
            .saveQuote(
                w,
                op(),
                Quote(
                    "q2",
                    w,
                    "prism",
                    "Audio & lighting",
                    cat("music"),
                    "sangeet",
                    128_000.rupees,
                    1800,
                    false,
                    day.plusDays(35),
                ),
                listOf(
                    QuoteLine(op(), w, "q2", "DG backup", 12_000.rupees, false),
                    QuoteLine(op(), w, "q2", "LED wall"),
                ),
            )
            .ok()
        ledger.setCaps(w, op(), mapOf(cat("music") to 120_000.rupees)).ok()
        for ((id, n, a, side) in
            listOf(
                Q("c1", "Couple's savings", 500_000, both),
                Q("c2", "Parents of Aarav", 350_000, Side.GROOM),
                Q("c3", "Parents of Meera", 300_000, Side.BRIDE),
            )) ledger
            .pledge(w, op(), Contribution(id, w, side, n, pledged = a.rupees, pledgedOn = day.minusDays(60)))
            .ok()
        for ((id, a) in listOf("c1" to 500_000, "c2" to 350_000, "c3" to 200_000)) ledger
            .receiveContribution(w, op(), ContributionReceipt(op(), w, id, a.rupees, day.minusDays(30), "hdfc"))
            .ok()
        ledger
            .hold(
                w,
                op(),
                "e5",
                18_500.rupees,
                "Billed for a 16 ft panel, 12 ft delivered. Waiting for the corrected bill.",
            )
            .ok()
        ledger.requestCap(w, op(), cat("music"), 45_000.rupees, "Lighting upgrade", "Rohan Sharma").ok()
        ledger.drawReserve(w, op(), cat("decor"), 15_000.rupees, "Extra floral lighting").ok()
        registry
            .save(
                w,
                op(),
                RegisterLine(
                    "tds1",
                    w,
                    both,
                    "tds",
                    "Royal Marquee Catering",
                    amount = 3_000.rupees,
                    measure = "1% · 194C",
                    date = day.minusDays(10),
                    state = "open",
                ),
            )
            .ok()
        registry
            .save(
                w,
                op(),
                RegisterLine(
                    "s1",
                    w,
                    both,
                    "savings",
                    "Digital invitations instead of printed ones",
                    amount = 28_000.rupees,
                    state = "idea",
                ),
            )
            .ok()
        registry
            .saveAll(
                w,
                op(),
                listOf(Setting(w, "rate:USD", "84.50"), Setting(w, "rate:AED", "23"), Setting(w, "rate:GBP", "106.80")),
            )
            .ok()
    }

    private suspend fun day() {
        fun r(list: String, title: String, f: (RegisterLine) -> RegisterLine = { it }) =
            f(RegisterLine(op(), w, both, list, title))
        val on = LocalDate.of(2027, 12, 12)
        registry
            .saveAll(
                w,
                op(),
                listOf(
                    r("wanted", "Valet") { it.copy(ceremonyId = "reception", state = "open") },
                    r("deliverables", "3D stage & floral mockup") {
                        it.copy(vendorId = "flowers", date = on.minusDays(4), done = true)
                    },
                    r("deliverables", "Silent DG & backup cable") {
                        it.copy(vendorId = "audio", date = on.minusDays(1))
                    },
                    r("arrivals", "Noor Floral") {
                        it.copy(
                            time = LocalTime.of(6, 0),
                            detail = "Gate 2 service bay",
                            count = 2,
                            vendorId = "flowers",
                            state = "confirmed",
                        )
                    },
                    r("arrivals", "Noorani AV & rigging") {
                        it.copy(time = LocalTime.of(9, 30), detail = "Main lawn", vendorId = "audio", state = "planned")
                    },
                    r("crew", "Decoration crew") {
                        it.copy(
                            count = 18,
                            detail = "Vegetarian thali",
                            time = LocalTime.of(13, 0),
                            vendorId = "flowers",
                        )
                    },
                    r("crew", "Sound & light") { it.copy(count = 18, detail = "Dinner boxes", vendorId = "audio") },
                    r("issues", "Two wireless microphones missing") {
                        it.copy(vendorId = "audio", person = "Rohan", state = "open")
                    },
                    r("issues", "Late floral arch") {
                        it.copy(vendorId = "flowers", amount = 8_000.rupees, state = "solved")
                    },
                    r("tiers", "30 days before") {
                        it.copy(count = 30, target = 25, detail = "75% of the advance comes back")
                    },
                    r("tiers", "15 days before") { it.copy(count = 15, target = 50) },
                    r("passes", "PASS-VND-01") {
                        it.copy(count = 18, detail = "Service gate B", vendorId = "flowers", state = "issued")
                    },
                    r("power", "Sound & LED wall") {
                        it.copy(measure = "38", detail = "3-phase 63 A", vendorId = "audio")
                    },
                    r("power", "Catering warmers") {
                        it.copy(measure = "24.5", detail = "Kitchen feeder", vendorId = "caterer")
                    },
                    r("tips", "Catering captains") {
                        it.copy(count = 12, amount = 6_000.rupees, detail = "Cash envelope", state = "open")
                    },
                    r("run", "Decoration & sound check") {
                        it.copy(ceremonyId = "mehndi", time = LocalTime.of(15, 30), person = "Rohan", state = "done")
                    },
                    r("run", "Guests arrive, tea") {
                        it.copy(ceremonyId = "mehndi", time = LocalTime.of(16, 0), person = "Kavita", state = "planned")
                    },
                    r("check", "Confirm seating & shade") { it.copy(ceremonyId = "mehndi", done = true) },
                    r("check", "Share the playlist with the DJ") { it.copy(ceremonyId = "mehndi") },
                    r("materials", "Henna cones") {
                        it.copy(ceremonyId = "mehndi", measure = "150 pcs", amount = 6_000.rupees, state = "ready")
                    },
                    r("materials", "Marigold petals") {
                        it.copy(ceremonyId = "mehndi", measure = "25 kg", amount = 4_500.rupees, state = "ordered")
                    },
                ),
            )
            .ok()
        ledger
            .saveVendor(
                w,
                op(),
                Vendor(
                    "kesar",
                    w,
                    both,
                    VendorKind.VENDOR,
                    "Kesar Chauffeur & Valet",
                    "Valet",
                    stage = VendorStage.STANDBY,
                    mobiliseHours = 6,
                ),
            )
            .ok()
    }

    private suspend fun people() {
        var n = 0
        val all = db.records().listCeremony(w).map { it.id }.toSet()
        for ((id, name, city, side) in
            listOf(
                listOf("h1", "Farhan & Ayesha Siddiqui", "Lucknow", "GROOM"),
                listOf("h2", "Rohan & Priya Deshmukh", "Pune", "BRIDE"),
                listOf("h3", "Harpreet Singh Bedi family", "Chandigarh", "GROOM"),
                listOf("h4", "Dadi & Nana Ji", "Lucknow", "GROOM"),
                listOf("h5", "Zoya & Tariq Merchant", "Mumbai", "BRIDE"),
                listOf("h6", "Dr. Kabir & Sana Mirza", "Delhi", "SHARED"),
            )) {
            n++
            val seats = listOf(4, 2, 5, 4, 3, 4)[n - 1]
            registry
                .saveHousehold(
                    w,
                    op(),
                    Household(
                        id,
                        w,
                        Side.valueOf(side),
                        0,
                        name,
                        if (n % 2 == 0) "Friends" else "Extended family",
                        "+91 98100 2233$n",
                        city = city,
                        seats = seats,
                        vip = n == 1 || n == 4,
                        elder = n == 4,
                        wheelchair = n == 4,
                        outstation = city != "Lucknow",
                    ),
                    if (n == 1)
                        listOf(
                            Guest(op(), w, id, "Farhan", diet = Diet.HALAL),
                            Guest(op(), w, id, "Ayesha", diet = Diet.VEG, allergy = "Peanuts"),
                            Guest(op(), w, id, "Zain", AgeGroup.CHILD, Diet.HALAL),
                            Guest(op(), w, id, "Mira", AgeGroup.INFANT),
                        )
                    else if (n == 2)
                        listOf(
                            Guest(op(), w, id, "Rohan", diet = Diet.JAIN),
                            Guest(op(), w, id, "Priya", diet = Diet.JAIN),
                        )
                    else emptyList(),
                    all,
                )
                .ok()
        }
        val inv = db.records().listInvite(w)
        for (i in inv) if (i.householdId in listOf("h1", "h2", "h4"))
            registry.answer(w, op(), i.id, Rsvp.YES, null).ok()
        else if (i.householdId == "h6" && i.ceremonyId != "reception")
            registry.answer(w, op(), i.id, Rsvp.NO, null).ok()
        registry.save(w, op(), SeatingTable("t1", w, "reception", "Table 01", "Front row", 10)).ok()
        registry.save(w, op(), SeatingTable("t2", w, "reception", "Table 12", "Lawn east", 10, 1)).ok()
        registry.seat(w, op(), inv.first { it.householdId == "h1" && it.ceremonyId == "reception" }.id, "t1").ok()
        registry.checkIn(w, op(), inv.first { it.householdId == "h4" && it.ceremonyId == "mehndi" }.id, 4).ok()
        registry
            .save(w, op(), Dispatch(op(), w, "h1", Channel.WHATSAPP, "invitation", SendStatus.SENT, day.minusDays(4)))
            .ok()
        registry
            .saveHousehold(
                w,
                op(),
                db.records().getHousehold(w, "h2")!!.copy(hamper = "Sweets & dry fruit", hamperPlaced = true),
            )
            .ok()
        registry.saveHousehold(w, op(), db.records().getHousehold(w, "h3")!!.copy(hamper = "Sweets & dry fruit")).ok()
        registry
            .save(
                w,
                op(),
                Vehicle(
                    "v1",
                    w,
                    both,
                    "Innova Crysta",
                    "SUV",
                    seats = 6,
                    driver = "Imran",
                    driverPhone = "+91 98990 11223",
                    perDay = 3_400.rupees,
                ),
            )
            .ok()
        registry
            .save(
                w,
                op(),
                Trip(
                    "tr1",
                    w,
                    both,
                    TripKind.PICKUP,
                    "v1",
                    "h3",
                    "",
                    "Lucknow airport T3",
                    "Heritage Palace",
                    LocalDate.of(2027, 12, 11),
                    LocalTime.of(14, 20),
                    5,
                    "6E-214",
                ),
            )
            .ok()
        registry
            .save(
                w,
                op(),
                Trip(
                    "tr2",
                    w,
                    both,
                    TripKind.PICKUP,
                    null,
                    "h5",
                    "",
                    "Charbagh station",
                    "Heritage Palace",
                    LocalDate.of(2027, 12, 11),
                    LocalTime.of(10, 40),
                    3,
                    "12015 Shatabdi",
                ),
            )
            .ok()
    }

    /**
     * Groceries, cooks and catering. They cost money, so they are added only for the screens that show them; the others
     * keep the design's figures.
     */
    suspend fun kitchen() {
        val d = LocalDate.of(2027, 12, 12)
        fun item(k: String) = "$w:i:$k"
        fun line(k: String, n: String, u: MeasureUnit, rate: Int, pack: Long? = null) =
            InvoiceLine(item(k), "", n.toBigDecimal(), u, rate.rupees, pack)
        for ((id, n, trade) in
            listOf(
                Triple("agarwal", "Agarwal Kirana Wholesale", "Kirana"),
                Triple("shreeji", "Shreeji Dairy & Paneer", "Dairy"),
                Triple("kesari", "Kesar Dry Fruit Mart", "Dry fruit"),
            )) ledger
            .saveVendor(
                w,
                op(),
                Vendor(
                    id,
                    w,
                    both,
                    VendorKind.SUPPLIER,
                    n,
                    trade,
                    "Mohan Lal",
                    "+91 94150 2201${id.length}",
                    city = "Lucknow",
                ),
            )
            .ok()
        pantry.saveStore(w, op(), Store("venue", w, "Venue kitchen", "वेन्यू रसोई", "Mohan Lal", position = 1)).ok()
        ledger.setCaps(w, op(), mapOf(cat("groceries") to 150_000.rupees)).ok()
        suspend fun buy(
            id: String,
            v: String,
            ago: Long,
            no: String,
            tax: Int,
            pay: Int?,
            into: String?,
            vararg l: InvoiceLine,
        ) {
            val sum = l.toList().sumMoney { it.total } + tax.rupees
            pantry
                .buy(
                    w,
                    op(),
                    NewPurchase(
                        Purchase(
                            id,
                            w,
                            both,
                            v,
                            no,
                            day.minusDays(ago),
                            null,
                            Money.ZERO,
                            tax = tax.rupees,
                            total = sum,
                            expenseId = "x-$id",
                        ),
                        l.toList(),
                        cat("groceries"),
                        sum,
                        pay?.let {
                            Payment(
                                "px-$id",
                                w,
                                both,
                                it.rupees,
                                day.minusDays(ago),
                                Method.UPI,
                                "",
                                accountId = "icici",
                                reference = "UPI-$no",
                            )
                        },
                        into,
                    ),
                )
                .ok()
        }
        buy(
            "b1",
            "agarwal",
            6,
            "AK-1184",
            2_100,
            20_000,
            "$w:home",
            line("basmatirice", "4", MeasureUnit.BAG, 2_450, 25_000_000),
            line("wheatflour", "60", MeasureUnit.KILOGRAM, 42),
            line("refinedoil", "4", MeasureUnit.TIN, 2_150, 15_000_000),
            line("sugar", "50", MeasureUnit.KILOGRAM, 44),
            line("uraddal", "22", MeasureUnit.KILOGRAM, 128),
        )
        buy("b2", "kesari", 5, "KD-77", 0, 9_480, "$w:home", line("cashewnuts", "12", MeasureUnit.KILOGRAM, 790))
        buy(
            "b3",
            "shreeji",
            2,
            "SD-305",
            0,
            null,
            null,
            line("paneer", "45", MeasureUnit.KILOGRAM, 320),
            line("milk", "80", MeasureUnit.LITRE, 62),
            line("khoya", "18", MeasureUnit.KILOGRAM, 380),
        )
        val lines = db.records().listPurchaseLine(w)
        pantry
            .receive(
                w,
                op(),
                lines.first { it.itemId == item("milk") }.id,
                "venue",
                Qty(40_000_000),
                day,
                "M-31",
                day.plusDays(2),
                "Mohan Lal",
            )
            .ok()
        pantry.open(w, op(), item("tealeaves"), "$w:home", Qty(3_000_000), 1_200.rupees, day.minusDays(7)).ok()
        pantry
            .moveStock(w, op(), item("basmatirice"), "$w:home", "venue", Qty(50_000_000), day.minusDays(1), "Mohan Lal")
            .ok()
        pantry
            .take(
                w,
                op(),
                MoveKind.CONSUMED,
                item("wheatflour"),
                "$w:home",
                Qty(18_000_000),
                day,
                "mehndi",
                person = "Ustad Rafiq",
            )
            .ok()
        pantry
            .take(
                w,
                op(),
                MoveKind.CONSUMED,
                item("refinedoil"),
                "$w:home",
                Qty(15_000_000),
                day,
                "mehndi",
                person = "Ustad Rafiq",
            )
            .ok()
        pantry.take(w, op(), MoveKind.WASTED, item("milk"), "venue", Qty(5_000_000), day, reason = "Spilled can").ok()
        pantry
            .take(
                w,
                op(),
                MoveKind.GIVEN_AWAY,
                item("sugar"),
                "$w:home",
                Qty(5_000_000),
                day,
                reason = "Community kitchen",
            )
            .ok()
        pantry
            .sendBack(
                w,
                op(),
                lines.first { it.itemId == item("refinedoil") }.id,
                "$w:home",
                Qty(15_000_000),
                2_150.rupees,
                day,
                "Unopened tin",
                false,
            )
            .ok()
        for ((v, r) in listOf("agarwal" to 590, "kesari" to 565, "shreeji" to 610)) pantry
            .saveRate(
                w,
                op(),
                SupplierRate(op(), w, v, item("desighee"), r.rupees, MeasureUnit.KILOGRAM, 1_000_000, day.minusDays(4)),
            )
            .ok()
        pantry
            .saveRate(
                w,
                op(),
                SupplierRate(
                    op(),
                    w,
                    "agarwal",
                    item("basmatirice"),
                    2_450.rupees,
                    MeasureUnit.BAG,
                    25_000_000,
                    day.minusDays(4),
                ),
            )
            .ok()
        pantry
            .saveItem(
                w,
                op(),
                db.records()
                    .getGroceryItem(w, item("desighee"))!!
                    .copy(refRate = 600.rupees, refUnit = MeasureUnit.KILOGRAM, lowStock = Qty(10_000_000)),
            )
            .ok()
        pantry
            .addNeeds(
                w,
                op(),
                listOf(
                    Need(
                        "nd1",
                        w,
                        both,
                        item("desighee"),
                        "Desi ghee",
                        Qty(60_000_000),
                        "60",
                        MeasureUnit.KILOGRAM,
                        listName = "Halwai's list",
                    ),
                    Need(
                        "nd2",
                        w,
                        both,
                        item("basmatirice"),
                        "Basmati rice",
                        Qty(120_000_000),
                        "120",
                        MeasureUnit.KILOGRAM,
                        listName = "Halwai's list",
                        refRate = 98.rupees,
                    ),
                    Need(
                        "nd3",
                        w,
                        both,
                        null,
                        "Kasturi elaichi",
                        null,
                        "do packet",
                        listName = "Halwai's list",
                        buyer = "Rajeev",
                    ),
                ),
            )
            .ok()
        ledger
            .saveVendor(
                w,
                op(),
                Vendor("rafiq", w, both, VendorKind.VENDOR, "Ustad Rafiq", "Head cook", phone = "+91 94150 33120"),
            )
            .ok()
        ledger
            .saveContract(
                w,
                op(),
                Contract(
                    "k-rafiq",
                    w,
                    both,
                    "rafiq",
                    ContractKind.LABOUR,
                    "Head halwai, three days",
                    agreed = 45_000.rupees,
                    categoryId = cat("cooking"),
                    status = ContractStatus.SIGNED,
                    signedOn = day.minusDays(9),
                    crewSize = 3,
                ),
            )
            .ok()
        ledger
            .pay(
                w,
                op(),
                NewPayment(
                    Payment(
                        "adv",
                        w,
                        both,
                        15_000.rupees,
                        day.minusDays(8),
                        Method.CASH,
                        "Ustad Rafiq",
                        accountId = "$w:cash",
                        vendorId = "rafiq",
                    ),
                    emptyList(),
                ),
            )
            .ok()
        pantry
            .saveWorker(
                w,
                op(),
                Worker("wk1", w, both, "Kitchen helpers", headcount = 6, rate = 900.rupees, overtimeRate = 120.rupees),
            )
            .ok()
        pantry.saveWorker(w, op(), Worker("wk2", w, both, "Serving staff", headcount = 6, rate = 1_100.rupees)).ok()
        for (x in 1L..2L) {
            pantry
                .mark(
                    w,
                    op(),
                    Attendance(
                        op(),
                        w,
                        "wk1",
                        day.minusDays(x),
                        Mark.FULL,
                        6,
                        overtimeMinutes = if (x == 1L) 90 else 0,
                    ),
                )
                .ok()
            pantry
                .mark(w, op(), Attendance(op(), w, "wk2", day.minusDays(x), if (x == 1L) Mark.HALF else Mark.FULL, 6))
                .ok()
        }
        pantry
            .saveDish(
                w,
                op(),
                Dish("ds1", w, "reception", "Dal Makhani", "दाल मखनी", adults = 350, children = 40, bufferBp = 500),
                listOf(
                    RecipeLine(op(), w, "ds1", item("uraddal"), Qty(4_400_000), 100),
                    RecipeLine(op(), w, "ds1", item("butter"), Qty(900_000), 100),
                ),
            )
            .ok()
        pantry
            .saveDish(
                w,
                op(),
                Dish("ds2", w, "reception", "Gulab Jamun", "गुलाब जामुन", adults = 350, children = 40, position = 1),
                listOf(RecipeLine(op(), w, "ds2", item("khoya"), Qty(3_600_000), 100, Qty(18_000_000))),
            )
            .ok()
        pantry
            .saveDish(
                w,
                op(),
                Dish("ds3", w, "mehndi", "Masala Chai", "मसाला चाय", MealKind.BEVERAGES, adults = 180, position = 2),
                listOf(RecipeLine(op(), w, "ds3", item("milk"), Qty(8_000_000), 100)),
            )
            .ok()
        pantry
            .saveRental(
                w,
                op(),
                Rental("rn1", w, both, "Commercial gas cylinder", "fuel", 14, 1_750.rupees, vendorId = "agarwal"),
            )
            .ok()
        pantry.postRental(w, op(), "rn1", cat("fuel"), day).ok()
        pantry
            .saveRental(
                w,
                op(),
                Rental(
                    "rn2",
                    w,
                    both,
                    "Large deg with lid",
                    "equipment",
                    6,
                    250.rupees,
                    4,
                    takenOn = day,
                    dueBack = d.plusDays(3),
                    returned = 2,
                ),
            )
            .ok()
        fun r(list: String, title: String, f: (RegisterLine) -> RegisterLine = { it }) =
            f(RegisterLine(op(), w, both, list, title))
        ledger.changeWedding(w, op(), db.records().getWedding(w)!!.copy(cateringModel = CateringModel.HYBRID)).ok()
        for (x in
            listOf(
                r("plates", "Welcome high tea") {
                    it.copy(
                        id = "pl1",
                        ceremonyId = "mehndi",
                        vendorId = "caterer",
                        count = 180,
                        amount = 650.rupees,
                        extra = "600",
                        target = 188,
                    )
                },
                r("plates", "Reception dinner") {
                    it.copy(
                        id = "pl2",
                        ceremonyId = "reception",
                        vendorId = "caterer",
                        count = 324,
                        amount = 850.rupees,
                    )
                },
            )) registry.savePlates(w, op(), x).ok()
        registry
            .saveAll(
                w,
                op(),
                listOf(
                    r("cooking", "Breakfast & chai") {
                        it.copy(date = d, time = LocalTime.of(6, 0), ceremonyId = "mehndi", state = "done")
                    },
                    r("cooking", "Lunch for the procession") {
                        it.copy(
                            date = d,
                            time = LocalTime.of(11, 30),
                            ceremonyId = "mehndi",
                            state = "active",
                            person = "Ustad Rafiq",
                        )
                    },
                    r("excess", "Rice and dal") { it.copy(count = 45, detail = "Night shelter", state = "shared") },
                    r("excess", "Mixed plates") { it.copy(count = 8, state = "wasted") },
                    r("kitchens", "Main feast kitchen") {
                        it.copy(detail = "Behind the pavilion", count = 26, person = "Chef Tariq", state = "ok")
                    },
                    r("kitchens", "Vegetarian & Jain kitchen") {
                        it.copy(detail = "Own utensils and tent", count = 10, state = "open")
                    },
                    r("zones", "Vegetarian & Jain") {
                        it.copy(detail = "No onion, no garlic, fresh oil", count = 168, state = "ok")
                    },
                    r("zones", "Halal meat") {
                        it.copy(detail = "Own grill and serving bay", count = 140, state = "ok")
                    },
                    r("tasting", "Live starters") { it.copy(measure = "4.9", state = "ok") },
                    r("tasting", "Biryani") {
                        it.copy(measure = "4.6", detail = "Less chilli for the elders' tables", state = "change")
                    },
                    r("counters", "Old Delhi chaat") {
                        it.copy(detail = "East lawn", count = 3, extra = "Mineral water only", state = "ok")
                    },
                    r("counters", "Live jalebi & rabri") {
                        it.copy(detail = "Dessert bay", count = 2, extra = "2 gas cylinders", state = "open")
                    },
                    r("drinks", "Kahwa, thandai & rose milk") {
                        it.copy(detail = "Entry gate", count = 320, amount = 34_000.rupees)
                    },
                    r("sweetboxes", "Dry fruit & baklava, 1 kg") {
                        it.copy(
                            count = 120,
                            detail = "Elders and guests from outside, 14 days",
                            amount = 96_000.rupees,
                            state = "ordered",
                        )
                    },
                    r("roster", "Captains & stewards") {
                        it.copy(count = 8, detail = "Elders' tables", state = "briefed")
                    },
                    r("roster", "Buffet runners") {
                        it.copy(count = 22, detail = "Gloves and caps", state = "planned")
                    },
                    r("crockery", "Dinner plates") { it.copy(count = 750, target = 742) },
                    r("crockery", "Brass chafing dishes") { it.copy(count = 28) },
                    r("viptables", "Tables 01–02 · grandparents") {
                        it.copy(count = 16, person = "Arif", detail = "Mild spice, warm water", state = "briefed")
                    },
                    r("rescue", "City food bank") {
                        it.copy(
                            person = "K. Verma",
                            phone = "+91 98100 55667",
                            time = LocalTime.of(23, 30),
                            date = d,
                            count = 12,
                            state = "booked",
                        )
                    },
                    r("islands", "Islands A & B · main feast") {
                        it.copy(detail = "Pavilion, 4 m aisle", state = "ok")
                    },
                    r("water", "Drinking water jars, 20 L") { it.copy(count = 35, measure = "jars", state = "here") },
                    r("water", "Crystal ice") { it.copy(count = 120, measure = "kg", state = "ordered") },
                    r("issues", "Chaat counter without ice") {
                        it.copy(
                            vendorId = "caterer",
                            amount = 4_500.rupees,
                            state = "solved",
                            detail = "Backup came after 18 minutes",
                            templateKey = "catering",
                        )
                    },
                    Setting(w, "crew.pack", "350"),
                    Setting(w, "menu.locked.reception", "1"),
                    Setting(w, "catering.quote", "1100"),
                ),
            )
            .ok()
    }

    /**
     * Clothes and jewellery. The bridal outfit is already in the books as bill e4 and the necklace as e3, so only the
     * lists and two small purchases are added.
     */
    suspend fun shopping() {
        fun i(
            id: String,
            whom: ForWhom,
            s: ShoppingSection,
            name: String,
            est: Int?,
            f: (ShoppingItem) -> ShoppingItem = { it },
        ) = f(ShoppingItem(id, w, both, whom, s, name, estimate = est?.rupees))
        val d = LocalDate.of(2027, 12, 12)
        registry
            .saveAll(
                w,
                op(),
                listOf(
                    i("o1", ForWhom.BRIDE, ShoppingSection.ATTIRE, "Main ceremony ensemble", 85_000) {
                        it.copy(
                            vendorId = "atelier",
                            ceremonyId = "vows",
                            status = ShoppingStatus.ORDERED,
                            fittingOn = day.plusDays(2),
                            readyOn = day.plusDays(20),
                        )
                    },
                    i("o2", ForWhom.BRIDE, ShoppingSection.ATTIRE, "Reception gown", 45_000) {
                        it.copy(status = ShoppingStatus.READY, ceremonyId = "reception")
                    },
                    i("o3", ForWhom.GROOM, ShoppingSection.ATTIRE, "Sherwani", 38_000) {
                        it.copy(
                            status = ShoppingStatus.ORDERED,
                            ceremonyId = "vows",
                            vendorId = "atelier",
                            fittingOn = day,
                        )
                    },
                    i("o4", ForWhom.GROOM_FAMILY, ShoppingSection.TAILORING, "Suits for the uncles", 7_500) {
                        it.copy(quantity = 4)
                    },
                    i("o5", ForWhom.BRIDE, ShoppingSection.FOOTWEAR, "Embroidered juttis", 3_200) {
                        it.copy(quantity = 2, status = ShoppingStatus.BOUGHT, packed = true, luggage = "TRK-02")
                    },
                    i("o6", ForWhom.GROOM, ShoppingSection.ACCESSORY, "Cufflinks", 2_400),
                    i("o7", ForWhom.BRIDE, ShoppingSection.COSMETIC, "Touch-up pouch", 6_200) {
                        it.copy(
                            detail = "Lip shade, blotting sheets",
                            status = ShoppingStatus.ORDERED,
                            readyOn = day.plusDays(9),
                        )
                    },
                    i("o9", ForWhom.FAMILY, ShoppingSection.GIFTING, "Silk sarees and shawls", 6_500) {
                        it.copy(quantity = 14)
                    },
                ),
            )
            .ok()
        registry
            .save(
                w,
                op(),
                i("o8", ForWhom.GROOM, ShoppingSection.FOOTWEAR, "Leather loafers", 11_000) {
                    it.copy(vendorId = "atelier", returnBy = day.plusDays(5))
                },
            )
            .ok()
        fun buy(item: ShoppingItem, price: Int, key: String, no: String) =
            NewExpense(
                Expense(
                    "x-${item.id}",
                    w,
                    both,
                    item.name,
                    price.rupees,
                    day.minusDays(4),
                    cat(key),
                    vendorId = item.vendorId,
                    invoiceNo = no,
                    billed = true,
                ),
                payNow =
                    Payment(
                        "px-${item.id}",
                        w,
                        both,
                        price.rupees,
                        day.minusDays(4),
                        Method.UPI,
                        "",
                        accountId = "icici",
                        reference = "UPI-$no",
                    ),
            )
        db.records().getShoppingItem(w, "o8")!!.let {
            registry.buyShopping(w, op(), it, buy(it, 10_500, "attire", "MF-881")).ok()
        }
        val rent =
            i("r1", ForWhom.GROOM, ShoppingSection.ACCESSORY, "Turban brooch and kalgi", 42_000) {
                it.copy(rental = true, returnBy = d.plusDays(5), status = ShoppingStatus.ORDERED)
            }
        registry.buyShopping(w, op(), rent, buy(rent, 9_500, "attire", "RN-12")).ok()
        registry
            .saveAll(
                w,
                op(),
                listOf(
                    MetalRate("mr1", w, Metal.GOLD, 999, 7_789.rupees, day.minusDays(1), "Zaveri"),
                    MetalRate("mr2", w, Metal.GOLD, 916, 7_140.rupees, day.minusDays(1), "Zaveri"),
                    MetalRate("mr3", w, Metal.SILVER, 999, 92.rupees, day.minusDays(1)),
                    Jewellery(
                        "j1",
                        w,
                        both,
                        "Bridal necklace set",
                        ForWhom.BRIDE,
                        Metal.GOLD,
                        916,
                        91_000,
                        84_200,
                        7_140.rupees,
                        12_000.rupees,
                        MakingMode.PERCENT,
                        1_050,
                        huid = "9A4K21",
                        vendorId = "jewels",
                        status = ShoppingStatus.ORDERED,
                        custody = "Bank locker",
                        insurer = "National",
                        policyNo = "WL-8841",
                        insuredFor = 700_000.rupees,
                        insuredUntil = d.plusDays(10),
                        ceremonyId = "vows",
                    ),
                    Jewellery(
                        "j2",
                        w,
                        both,
                        "Wedding bands",
                        ForWhom.BRIDE,
                        Metal.GOLD,
                        750,
                        11_400,
                        10_900,
                        5_850.rupees,
                        45_000.rupees,
                        MakingMode.PER_GRAM,
                        900_00,
                        vendorId = "jewels",
                        status = ShoppingStatus.READY,
                        custody = "Home safe",
                    ),
                    Jewellery(
                        "j3",
                        w,
                        both,
                        "Grandmother's bangles",
                        ForWhom.BRIDE,
                        Metal.GOLD,
                        916,
                        112_000,
                        112_000,
                        family = true,
                        status = ShoppingStatus.BOUGHT,
                        custody = "Bank locker",
                    ),
                ),
            )
            .ok()
        fun r(list: String, title: String, f: (RegisterLine) -> RegisterLine) =
            f(RegisterLine(op(), w, both, list, title))
        registry
            .saveAll(
                w,
                op(),
                listOf(
                    r("trunks", "TRK-01") {
                        it.copy(person = "Kavita", detail = "Main ceremony garments", state = "sealed")
                    },
                    r("trunks", "TRK-02") {
                        it.copy(person = "Rohan", detail = "Shoes and day outfits", state = "packing")
                    },
                    r("fittings", "Family drapes") {
                        it.copy(
                            date = day.plusDays(6),
                            time = LocalTime.of(11, 0),
                            detail = "Ceremony shoes",
                            state = "planned",
                        )
                    },
                    r("care", "Hotel steam press") {
                        it.copy(date = d.minusDays(1), time = LocalTime.of(9, 0), count = 8, state = "booked")
                    },
                    r("pickups", "Gold coins for gifts") {
                        it.copy(person = "Rohan", date = day.plusDays(20), detail = "Identity card", state = "open")
                    },
                ),
            )
            .ok()
    }

    /** Rooms, trips and gifts. Nothing here is an expense, so the totals of the other screens stay as they are. */
    suspend fun travel() {
        val d = LocalDate.of(2027, 12, 12)
        fun r(list: String, title: String, f: (RegisterLine) -> RegisterLine) =
            f(RegisterLine(op(), w, both, list, title))
        fun room(h: String, n: String, kind: String, rate: Int, beds: Int = 2) =
            Room("$h$n", w, h, n, kind, beds, rate.rupees, d.minusDays(1), d.plusDays(3))
        registry
            .saveAll(
                w,
                op(),
                listOf(
                    Hotel(
                        "ho1",
                        w,
                        both,
                        "Heritage Wing",
                        "Gomti Nagar",
                        "+91 522 400 1100",
                        null,
                        LocalTime.of(13, 0),
                        LocalTime.of(11, 0),
                        "Tea and coffee are ours, minibar is the guest's.",
                    ),
                    Hotel(
                        "ho2",
                        w,
                        both,
                        "City Residency",
                        "Hazratganj",
                        "+91 522 400 2200",
                        "lawn",
                        LocalTime.of(12, 0),
                        LocalTime.of(11, 0),
                    ),
                    room("ho1", "102", "Deluxe", 9_500, 3),
                    room("ho1", "103", "Deluxe", 9_500),
                    room("ho1", "208", "Suite", 14_000, 4),
                    room("ho2", "411", "Family", 6_200, 5),
                    room("ho2", "412", "Family", 6_200, 5),
                ),
            )
            .ok()
        registry
            .save(
                w,
                op(),
                Stay(
                    "st1",
                    w,
                    "ho1208",
                    "h2",
                    2,
                    d.minusDays(1),
                    d.plusDays(3),
                    StayStatus.PLANNED,
                    LocalTime.of(9, 0),
                    LocalTime.of(18, 0),
                ),
            )
            .ok()
        registry
            .save(
                w,
                op(),
                Stay(
                    "st2",
                    w,
                    "ho2411",
                    "h3",
                    5,
                    d.minusDays(1),
                    d.plusDays(2),
                    StayStatus.CHECKED_IN,
                    kitPlaced = true,
                ),
            )
            .ok()
        registry
            .save(
                w,
                op(),
                Vehicle("v2", w, both, "Tempo Traveller", "Van", seats = 16, driver = "Suresh", perDay = 6_800.rupees),
            )
            .ok()
        registry
            .saveAll(
                w,
                op(),
                listOf(
                    r("slots", "Bridal make-up suite, 6:30") {
                        it.copy(date = d.plusDays(1), time = LocalTime.of(6, 30), amount = 9_500.rupees, state = "ok")
                    },
                    r("kits", "Sweets & dry fruit") { it.copy(count = 40, amount = 26_000.rupees, state = "ready") },
                    r("procession", "Vintage convertible with flowers") {
                        it.copy(
                            time = LocalTime.of(17, 30),
                            detail = "Gate 2",
                            amount = 38_000.rupees,
                            state = "booked",
                        )
                    },
                    r("loops", "Heritage Wing → venue") {
                        it.copy(time = LocalTime.of(17, 0), extra = "1:00 AM", measure = "20 min", state = "planned")
                    },
                    r("parking", "Zone A · family porch") {
                        it.copy(count = 30, detail = "Stickers 001–030", state = "issued")
                    },
                    r("fuel", "Night allowance, 14 drivers") {
                        it.copy(amount = 16_800.rupees, date = day, detail = "Cash")
                    },
                    r("claims", "Officiant's train ticket") {
                        it.copy(amount = 4_800.rupees, detail = "Varanasi–Lucknow, PNR 2415", state = "ok")
                    },
                    r("lost", "Navy cabin trolley") {
                        it.copy(detail = "Hotel lobby", person = "A. Kapoor", state = "here")
                    },
                    r("lost", "Silk shawl") { it.copy(detail = "Shuttle", person = "S. Nair", state = "back") },
                    r("favours", "Brass lamp & sweets box") {
                        it.copy(count = 120, target = 110, amount = 96_000.rupees)
                    },
                    r("favours", "Craft kit for children") { it.copy(count = 40, target = 20) },
                ),
            )
            .ok()
        for (g in
            listOf(
                Gift(
                    "g2",
                    w,
                    Side.GROOM,
                    Direction.RECEIVED,
                    GiftKind.DIGITAL,
                    "Maternal aunt & family",
                    value = 51_000.rupees,
                    accountId = "icici",
                    date = day.minusDays(1),
                    envelopeNo = "",
                    note = "With love and blessings",
                ),
                Gift(
                    "g3",
                    w,
                    both,
                    Direction.RECEIVED,
                    GiftKind.PHYSICAL,
                    "Dr. Kulkarni",
                    item = "Silver tea set",
                    date = day.minusDays(2),
                ),
                Gift(
                    "g4",
                    w,
                    both,
                    Direction.RECEIVED,
                    GiftKind.JEWELLERY,
                    "Paternal uncle",
                    item = "Gold coin 10 g",
                    value = 72_000.rupees,
                    weightMg = 10_000,
                    date = day.minusDays(2),
                    thankedOn = day,
                ),
                Gift(
                    "g5",
                    w,
                    both,
                    Direction.GIVEN,
                    GiftKind.CASH,
                    "Helpers at the venue",
                    value = 6_000.rupees,
                    accountId = "$w:cash",
                    date = day,
                ),
                Gift(
                    "g6",
                    w,
                    both,
                    Direction.RECEIVED,
                    GiftKind.CASH,
                    "Anonymous guest",
                    value = 5_100.rupees,
                    accountId = "$w:cash",
                    date = day,
                    envelopeNo = "E-002",
                ),
            )) ledger.saveGift(w, op(), g).ok()
    }

    /** Things to do and to be reminded of. */
    suspend fun planning() {
        val d = LocalDate.of(2027, 12, 12)
        fun r(list: String, title: String, f: (RegisterLine) -> RegisterLine) =
            f(RegisterLine(op(), w, both, list, title))
        for (x in
            listOf(
                Task(
                    "t4",
                    w,
                    both,
                    "Confirm the officiants' arrival",
                    "Transport, kit and envelope",
                    "Ceremony",
                    "vows",
                    "m3",
                    dueOn = day,
                    dueAt = LocalTime.of(17, 0),
                    priority = Priority.HIGH,
                    remind = true,
                    vendorId = "caterer",
                ),
                Task("t4a", w, both, "Share the venue pin", parentId = "t4", doneAt = clock.nowMillis()),
                Task("t4b", w, both, "Prepare the envelope", parentId = "t4"),
                Task(
                    "t5",
                    w,
                    both,
                    "Collect the tent vendor's GST invoice",
                    area = "Vendors & contracts",
                    memberId = "m4",
                    dueOn = day.minusDays(3),
                ),
                Task(
                    "t6",
                    w,
                    both,
                    "Look at budget & ledger",
                    dueOn = day.plusDays(7),
                    dueAt = LocalTime.of(11, 0),
                    remind = true,
                    repeat = Repeat.WEEKLY,
                ),
                Task("t7", w, both, "Invitations posted", area = "Guests", doneAt = clock.nowMillis()),
            )) registry.save(w, op(), x).ok()
        registry
            .saveAll(
                w,
                op(),
                listOf(
                    r("permits", "Marriage registration") {
                        it.copy(date = day.plusDays(12), detail = "Sub-registrar", state = "filed")
                    },
                    r("permits", "Loudspeaker permission") { it.copy(date = day.minusDays(1), state = "open") },
                    r("permits", "Copies of guests' IDs") { it.copy(count = 26, target = 28, state = "ok") },
                    r("milestones", "Plates confirmed with the caterer") {
                        it.copy(date = d.minusDays(10), state = "open")
                    },
                    r("milestones", "Final number of guests") { it.copy(date = d.minusDays(14), state = "done") },
                ),
            )
            .ok()
    }

    private var bill = ""
    private var secret = ""

    /** A sheet of paper with some print on it, as a camera would see it. */
    private fun sheet(vararg lines: String): ByteArray {
        val b = Bitmap.createBitmap(900, 1_200, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.WHITE)
        val p =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 38f
            }
        lines.forEachIndexed { i, l ->
            p.isFakeBoldText = i == 0
            c.drawText(l, 60f, 110f + i * 74f, p)
        }
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    suspend fun papers() {
        suspend fun add(
            title: String,
            kind: DocKind,
            link: String = "",
            id: String? = null,
            private: Boolean = false,
            vararg lines: String,
        ): String {
            val made =
                documents
                    .add(
                        w,
                        both,
                        sheet(title, *lines).inputStream(),
                        title,
                        "image/png",
                        kind,
                        link,
                        id,
                        private = private,
                    )
                    .ok()
            if (lines.isNotEmpty())
                registry.save(w, op(), db.records().getDocument(w, made)!!.copy(text = lines.joinToString("\n"))).ok()
            return made
        }
        bill =
            add(
                "Catering invoice",
                DocKind.BILL,
                "expense",
                "e1",
                false,
                "Royal Marquee Catering",
                "INV-2027-418",
                "500 plates    3,00,000",
            )
        add("Advance receipt", DocKind.RECEIPT, "expense", "e2", false, "Gomti Banquet Lawn", "Received 1,25,000")
        add("Lawn agreement", DocKind.CONTRACT, "vendor", "lawn", false, "Agreement for two days")
        add("Hallmark card", DocKind.BILL, "jewellery", "j1", false, "HUID 9A4K21", "916   84.200 g")
        add("Invitation card", DocKind.INVITATION, "ceremony", "reception")
        add("Family portrait", DocKind.PHOTO, "ceremony", "reception")
        add("Identity card", DocKind.IDENTITY, "household", "h2")
        secret = add("Agreement about Mahr", DocKind.NIKAHNAMA, private = true)
        registry
            .saveAll(
                w,
                op(),
                listOf(
                        "Proof of age, both" to "ok",
                        "Proof of identity, both" to "ok",
                        "Proof of address, both" to "open",
                        "IDs of the witnesses" to "open",
                        "Certificate of the ceremony" to "after",
                    )
                    .mapIndexed { i, (n, s) -> RegisterLine("rp$i", w, both, "regpack", n, state = s, position = i) },
            )
            .ok()
        add("Birth certificates", DocKind.REGISTRATION, "regpack", "rp0")
    }

    /** Papers that were scanned: some to be checked, one that couldn't be read, one that was entered. */
    suspend fun scanned() {
        suspend fun scan(
            id: String,
            title: String,
            batch: String = "",
            empty: Boolean = false,
            spoil: (PageText) -> PageText = { it },
        ) {
            val s = com.wedledger.core.testing.Samples.ALL.first { it.title == title }
            reader.next += if (empty) PageText() else spoil(s.page())
            scans
                .begin(
                    w,
                    both,
                    null,
                    listOf(com.wedledger.core.scan.Incoming("$title.png", "image/png") { painted(s).inputStream() }),
                    batch,
                    id = id,
                )
                .ok()
            scans.work()
        }
        fun unsure(vararg w: String): (PageText) -> PageText = { p ->
            p.copy(
                words = p.words.map { x -> if (w.any { it in x.t }) x.copy(t = x.t.replace("6", "8"), c = 58) else x }
            )
        }
        scan("s-posted", "tailor's slip", "b1")
        ledger
            .postScan(
                w,
                op(),
                "s-posted",
                NewExpense(
                    Expense(
                        "scan-s-posted",
                        w,
                        both,
                        "Perfect Tailors",
                        17_000.rupees,
                        day.minusDays(6),
                        cat("attire"),
                        invoiceNo = "676",
                        billed = true,
                    )
                ),
            )
            .ok()
        scan("s-clothes", "wedding clothes", "b1", spoil = unsure("ZA-341", "4,500.00"))
        scan("s-gold", "diamond ring invoice", "b1")
        scan("s-tent", "tent house estimate")
        scan("s-dark", "small receipt", "b1", empty = true)
        scan("s-note", "note of small expenses")
        scan("s-upi", "payment to the florist")
        scan("s-env", "envelope in English")
        scan("s-list", "सामान की सूची")
        scan("s-grocery", "grocery tax invoice")
        scan("s-bank", "bank statement with debit and credit")
        registry.save(w, op(), ScanRule("r1", w, "noorfloral", "flowers", cat("decor"), uses = 3)).ok()
        registry.save(w, op(), ScanRule("r2", w, "ROYAL", "caterer", cat("caterer"), uses = 1, enabled = false)).ok()
        ledger
            .addExpense(
                w,
                op(),
                NewExpense(
                    Expense(
                        "twin",
                        w,
                        both,
                        "Bridal and groom outfits",
                        100_000.rupees,
                        day.minusDays(24),
                        cat("attire"),
                        vendorId = "atelier",
                    )
                ),
            )
            .ok()
    }

    /** The choices of the first ten pages about traditions: two of them, one region, a few wishes for the food. */
    suspend fun choosing() {
        val z = db.records().getWedding(w)!!
        ledger.changeWedding(w, op(), z.copy(traditions = "muslim,civil")).ok()
        registry
            .saveAll(
                w,
                op(),
                listOf(
                    Setting(w, "trad.regions", Traditions.REGIONS.first().key),
                    Setting(w, "diet.offer", "halal,veg,allergy,children"),
                ),
            )
            .ok()
        setup
            .keepTemplate(
                TemplateFile(
                    name = "Sharma family",
                    rites = listOf("roka", "haldi", "phera").map { Traditions.rite(it)!! },
                )
            )
            .ok()
    }

    /** One ceremony of every kind with things to arrange, some of them booked and priced. */
    suspend fun faiths() {
        val z = db.records().getWedding(w)!!
        ledger
            .changeWedding(
                w,
                op(),
                z.copy(traditions = "muslim,hindu,buddhist,christian,sikh,jain,parsi,civil,interfaith,secular"),
            )
            .ok()
        val on = LocalDate.of(2027, 12, 12)
        fun r(list: String, title: String, f: (RegisterLine) -> RegisterLine) =
            f(RegisterLine(op(), w, both, list, title))
        val spend =
            mapOf(
                "nikah" to 112_000,
                "walima" to 480_000,
                "manjha" to 68_500,
                "haldi" to 45_000,
                "sangeet" to 170_000,
                "baraat" to 66_500,
                "phera" to 84_000,
                "vihara" to 18_500,
                "panchsheel" to 21_200,
                "feast" to 261_000,
                "church" to 57_000,
                "roce" to 135_000,
                "cake" to 540_000,
                "anand" to 45_000,
                "langar" to 170_000,
                "chooda" to 24_000,
                "milni" to 106_000,
                "vivah" to 90_000,
                "chovihar" to 315_000,
                "prabhavna" to 51_000,
                "lagan" to 385_000,
                "bhonu" to 405_000,
                "civil" to 3_500,
                "lunch" to 45_000,
                "first" to 310_000,
                "second" to 285_000,
                "together" to 560_000,
                "vows" to 34_500,
                "dinner" to 75_000,
            )
        val list =
            spend.keys
                .map { Traditions.rite(it)!! }
                .map { q ->
                    Traditions.ceremony(q, z, Traditions.traditionOf(q.key).orEmpty(), 0)
                        .copy(
                            id = "t-${q.key}",
                            date = on.plusDays((q.days + 1).toLong().coerceIn(-3, 4)),
                            guestsExpected = 450,
                            budget = (spend.getValue(q.key) * 11 / 10).rupees,
                            venue = "Heritage Palace",
                        )
                }
                .map {
                    if (it.templateKey == "first") it.copy(tradition = "muslim")
                    else if (it.templateKey == "second") it.copy(tradition = "hindu") else it
                }
        val costs = listOf(18_500, 22_000, 28_500, 12_000, 9_000)
        registry
            .addCeremonies(
                w,
                op(),
                list,
                list.flatMap { c ->
                    Traditions.rite(c.templateKey)!!.hints.dropLast(1).mapIndexed { i, h ->
                        RegisterLine(
                            op(),
                            w,
                            both,
                            "arr",
                            h.name.en,
                            extra = h.category,
                            ceremonyId = c.id,
                            state = listOf("ready", "booked", "open")[i % 3],
                            done = i % 3 == 0,
                            amount = if (i % 3 == 2) null else costs[(i + c.templateKey.length) % 5].rupees,
                            count = if (h.category == "beauty") 4 else null,
                        )
                    }
                },
            )
            .ok()
        for ((k, a) in spend) ledger
            .addExpense(
                w,
                op(),
                NewExpense(
                    Expense(
                        "t-e-$k",
                        w,
                        both,
                        Traditions.rite(k)!!.name.en,
                        a.rupees,
                        day.minusDays(3),
                        cat(
                            if (
                                k in
                                    setOf(
                                        "walima",
                                        "feast",
                                        "cake",
                                        "langar",
                                        "chovihar",
                                        "bhonu",
                                        "lunch",
                                        "dinner",
                                        "together",
                                    )
                            )
                                "catering"
                            else if (k in setOf("haldi", "sangeet", "manjha", "roce")) "decor" else "ceremony"
                        ),
                        "t-$k",
                    ),
                    evenIfDouble = true,
                ),
            )
            .ok()
        for ((id, n, a) in
            listOf(
                Triple("dn1", "Community meal", 12_000),
                Triple("dn2", "Orphanage", 9_000),
                Triple("dn3", "Vihara library", 15_000),
            )) ledger
            .addExpense(w, op(), NewExpense(Expense(id, w, both, n, a.rupees, day.minusDays(2), cat("donation"))))
            .ok()
        registry
            .saveAll(
                w,
                op(),
                listOf(
                    r("officiants", "Qazi Sahab, Jama Masjid") {
                        it.copy(
                            extra = "Qazi",
                            phone = "+91 98100 55221",
                            ceremonyId = "t-nikah",
                            amount = 5_100.rupees,
                            state = "ok",
                        )
                    },
                    r("officiants", "Imran Siddiqui") {
                        it.copy(extra = "Witness 1", phone = "+91 98100 55222", ceremonyId = "t-nikah", state = "ok")
                    },
                    r("officiants", "Tariq Merchant") {
                        it.copy(extra = "Witness 2", ceremonyId = "t-nikah", state = "asked")
                    },
                    r("officiants", "Acharya Sharma") {
                        it.copy(extra = "Pandit", phone = "+91 98100 55224", amount = 11_000.rupees, state = "ok")
                    },
                    r("officiants", "Father Joseph") {
                        it.copy(extra = "Priest", ceremonyId = "t-church", state = "ok")
                    },
                    r("officiants", "Nisha Rao") { it.copy(extra = "Witness", ceremonyId = "t-civil", state = "ok") },
                    r("officiants", "Vikram Rao") { it.copy(extra = "Witness", ceremonyId = "t-civil", state = "ok") },
                    r("officiants", "Anita Das") {
                        it.copy(extra = "Witness", ceremonyId = "t-civil", state = "asked")
                    },
                ),
            )
            .ok()
        fun set(list: String, vararg l: Pair<String, String>) =
            l.toList().mapIndexed { i, (n, s) -> r(list, n) { it.copy(state = s, done = s == "ok", position = i) } }
        registry
            .saveAll(
                w,
                op(),
                set(
                    "nikahpapers",
                    "Identity papers of both" to "ok",
                    "Consent of both, and of the Wali" to "ok",
                    "Mahr written into the Nikahnama" to "ok",
                    "Number in the Qazi's register" to "open",
                ) +
                    set(
                        "hma",
                        "Proof of age, both" to "ok",
                        "Proof of address, both" to "ok",
                        "Photo of the Pheras & invitation card" to "filed",
                        "Three witnesses with identity papers" to "open",
                    ) +
                    set(
                        "buddhistpapers",
                        "Certificate of the vihara" to "ok",
                        "Three witnesses with identity papers" to "ok",
                        "Receipt for the registrar's fee" to "ok",
                    ) +
                    set(
                        "churchpapers",
                        "Baptism certificates of both" to "ok",
                        "Marriage preparation course" to "ok",
                        "No-objection letter of the other parish" to "open",
                    ),
            )
            .ok()
        registry
            .saveAll(
                w,
                op(),
                listOf(
                        "Havan kund",
                        "Samidha (wood for the fire)",
                        "Ghee",
                        "Kalash",
                        "Coconuts",
                        "Mango leaves",
                        "Sindoor",
                        "Mangalsutra",
                        "Camphor & matches",
                    )
                    .mapIndexed { i, n ->
                        r("samagri", n) {
                            it.copy(
                                done = i < 6,
                                measure = if (i == 2) "5 L" else "",
                                person = if (i > 5) "Kavita Nair" else "",
                                position = i,
                            )
                        }
                    },
            )
            .ok()
        registry
            .saveAll(
                w,
                op(),
                listOf(
                    r("muhurat", "Ganesh Puja") {
                        it.copy(date = on, time = LocalTime.of(9, 15), detail = "Acharya Sharma")
                    },
                    r("muhurat", "Saptapadi & Sindoor Daan") {
                        it.copy(
                            date = on.plusDays(1),
                            time = LocalTime.of(22, 15),
                            extra = "11:30 PM",
                            detail = "Acharya Sharma",
                        )
                    },
                    r("run", "Safas are tied") {
                        it.copy(
                            ceremonyId = "t-baraat",
                            time = LocalTime.of(18, 0),
                            person = "Rohan Sharma",
                            state = "planned",
                        )
                    },
                    r("run", "Procession starts") {
                        it.copy(ceremonyId = "t-baraat", time = LocalTime.of(19, 0), state = "planned")
                    },
                    r("run", "Milni at the gate") {
                        it.copy(ceremonyId = "t-baraat", time = LocalTime.of(20, 0), state = "planned")
                    },
                ),
            )
            .ok()
        registry
            .saveAll(
                w,
                op(),
                listOf(
                        "Here comes the bride" to "Processional",
                        "Psalm 33" to "Psalm",
                        "Colossians 3:12-17" to "Reading",
                        "Take our bread" to "Offertory",
                    )
                    .mapIndexed { i, (n, k) ->
                        r("service", n) {
                            it.copy(
                                extra = k,
                                person = if (i == 2) "Maria D'Souza" else "Parish choir",
                                state = if (i < 3) "ok" else "open",
                                position = i,
                                ceremonyId = "t-church",
                            )
                        }
                    } +
                    listOf(
                        r("toasts", "Toast by the best man") {
                            it.copy(time = LocalTime.of(20, 15), person = "Kevin", ceremonyId = "t-cake", state = "ok")
                        },
                        r("toasts", "The cake is cut") {
                            it.copy(time = LocalTime.of(20, 30), ceremonyId = "t-cake", state = "open")
                        },
                        r("milni", "Rajeev Uncle") {
                            it.copy(person = "Suresh Nair", extra = "Uncles", ceremonyId = "t-chooda", done = true)
                        },
                        r("milni", "Rohan Sharma") {
                            it.copy(person = "Arjun Nair", extra = "Brothers", ceremonyId = "t-chooda")
                        },
                        r("zones", "Vegetarian & Jain counter") {
                            it.copy(
                                count = 6,
                                vendorId = "caterer",
                                detail = "own utensils, east side",
                                state = "ok",
                                ceremonyId = "mehndi",
                            )
                        },
                        r("zones", "Halal counter") {
                            it.copy(count = 2, vendorId = "caterer", state = "open", ceremonyId = "mehndi")
                        },
                    ),
            )
            .ok()
        registry
            .saveAll(
                w,
                op(),
                listOf(
                    Setting(w, "monks", "5"),
                    Setting(w, "sunset", "17:20"),
                    Setting(w, "notice.given", "2027-10-07"),
                    Setting(w, "notice.shown", "2027-10-07"),
                    Setting(w, "banns", "2027-11-28"),
                    Setting(w, "vows.one", "I promise to listen."),
                    Setting(w, "diet.offer", "halal,veg,jain"),
                ),
            )
            .ok()
        ledger
            .saveMahr(
                w,
                op(),
                Mahr(
                    "mahr",
                    w,
                    75_000.rupees,
                    125_000.rupees,
                    deferredGoldMg = 50_000,
                    deferredTerms = "On demand",
                    agreedOn = on,
                ),
            )
            .ok()
        ledger
            .payMahr(
                w,
                op(),
                MahrPayment(
                    "mp1",
                    w,
                    "mahr",
                    MahrPart.PROMPT,
                    75_000.rupees,
                    0,
                    null,
                    day.minusDays(1),
                    Method.BANK,
                    "NEFT88412",
                    "",
                ),
            )
            .ok()
    }

    fun isChoosing(s: String) = (no(s) in 341..350 || s == "S059")

    fun isFaith(s: String) = no(s) in 351..400

    /** Further ways to open a screen that shows different things: one paper instead of all of them. */
    fun more(s: String): Map<String, String?> =
        when (s) {
            "S279" -> mapOf("paper" to bill, "private" to secret, "drawer" to "g:LEGAL")
            "S284" -> mapOf("one" to "k:VARIANCE")
            "S299" -> mapOf("guide" to "SIDE")
            "S322" -> mapOf("posted" to "s-posted", "paper" to "s-tent")
            "X07" -> mapOf("amount" to "18,500", "none" to "xyz")
            "X04" -> mapOf("none" to "s-clothes")
            "S307" -> mapOf("code" to "upi://pay?pa=noorfloral@ybl&pn=Noor%20Floral&am=12500")
            "S308" -> mapOf("start" to null)
            "S330" -> mapOf("scan" to "s-upi:payment:p-uncle")
            "S335" -> mapOf("mute" to "mute")
            "S300" -> mapOf("privacy" to "privacy", "licences" to "licences", "text" to "t:ofl")
            else -> emptyMap()
        }

    private data class Q(val id: String, val name: String, val amount: Int, val side: Side)

    private fun hubName(v: String) =
        mapOf(
                "caterer" to "Royal Marquee Catering",
                "lawn" to "Gomti Banquet Lawn",
                "jewels" to "Zaveri Heritage Jewels",
                "atelier" to "Zardozi Atelier",
                "flowers" to "Noor Floral & Mandap",
            )
            .getValue(v)

    /** What a screen that shows one record is opened with. */
    fun argument(s: String): String? =
        when (s) {
            "S014" -> "1284"
            "S062" -> cat("catering")
            "S044",
            "S045",
            "S046",
            "S047",
            "S048",
            "S049",
            "S050",
            "S051",
            "S052",
            "S053",
            "S054",
            "S057",
            "S058",
            "S060" -> "mehndi"
            "S055",
            "S056" -> "reception"
            "S082",
            "S083" -> "e5"
            "S092" -> "m:i2"
            "S093",
            "S094",
            "S114" -> "p-e1-14"
            "S107" -> "e2"
            "S144",
            "S145",
            "S155" -> "h1"
            "S108",
            "S233" -> "c3"
            "S119",
            "S120",
            "S123",
            "S125",
            "S139" -> "caterer"
            "S122" -> "Audio & lighting"
            "G05" -> "$w:i:refinedoil"
            "G15" -> "p:b1"
            "G27",
            "G28" -> "agarwal"
            "S225" -> "g2"
            "S231",
            "S232" -> "c3"
            "S259",
            "S265" -> "t4"
            "S258" -> "t:t4"
            "S303",
            "S304",
            "S305",
            "S310",
            "S313",
            "S314",
            "S315",
            "S317",
            "S318",
            "S319",
            "S320",
            "S321",
            "S322" -> "s-clothes"
            "S307" -> "s-upi"
            "S308" -> "s-env"
            "S311" -> "s-note"
            "S312" -> null
            "S323",
            "S326",
            "S328" -> "b1"
            "S331",
            "S332" -> "s-bank"
            "S330" -> "e:e4:twin"
            "S336",
            "S337" -> "Halwai ko 15 hazar cash diya"
            "X07" -> "mehndi"
            "X04" -> "s-dark"
            "G07" -> "s-list"
            "G17" -> "s-grocery"
            else -> null
        }

    /** 81 for S081, and 0 for the screens that are numbered otherwise. */
    private fun no(s: String) = if (s[0] == 'S') s.drop(1).toIntOrNull() ?: 0 else 0

    /** Whether a screen is about food. */
    fun isPlanning(s: String) = s == "S037" || no(s) in 256..270

    fun isTravel(s: String) = no(s) in 206..235

    fun isShopping(s: String) = no(s) in 166..185

    fun isScan(s: String) = no(s) in 301..340 || s == "G07" || s == "G17" || s == "X02" || s == "X04"

    fun isPapers(s: String) = no(s) in 279..285 || s in setOf("S055", "S056", "S109", "S124")

    fun isKitchen(s: String) = s[0] == 'G' || s[0] == 'C' || s == "X06" || s == "X07" || no(s) in 186..205

    fun close() = db.close()
}
