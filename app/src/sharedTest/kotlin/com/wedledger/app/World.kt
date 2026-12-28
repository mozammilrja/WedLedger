package com.wedledger.app

import android.content.Context
import androidx.room.Room
import com.wedledger.core.common.Outcome
import com.wedledger.core.common.TimeSource
import com.wedledger.core.common.issues
import com.wedledger.core.data.*
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.model.*
import com.wedledger.core.ui.ScreenModel
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The day on which the design's examples make sense: 42 days before the wedding. */
class FixedClock(var day: LocalDate = LocalDate.of(2027, 10, 31)) : TimeSource { private var n = 0L; override fun nowMillis() = day.toEpochDay() * 86_400_000 + ++n * 1000; override fun today() = day; override fun zone(): java.time.ZoneId = ZoneOffset.UTC }

/** The real repositories over a database in memory, filled with a made-up wedding whose figures are those of the design, so both can be laid side by side. */
class World(context: Context, val clock: FixedClock = FixedClock()) {
    val db: WedLedgerDatabase = Room.inMemoryDatabaseBuilder(context, WedLedgerDatabase::class.java).addCallback(Vault.ForeignKeys).allowMainThreadQueries().build(); private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val desk = Desk(db, clock); val ledger = Ledger(desk); val pantry = Pantry(desk); val registry = Registry(desk); val setup = Setup(db, clock); val preferences = PreferenceStore(context, scope); val hub = Hub(db, preferences, clock, scope, Dispatchers.IO, Dispatchers.Default)
    fun model() = ScreenModel(hub, ledger, pantry, registry, setup)
    val w = "demo"; private val day get() = clock.day; private val both = Side.SHARED
    private fun op() = newId(); private fun cat(k: String) = Catalogue.categoryId(w, k)
    private fun Outcome<String>.ok(): String = (this as? Outcome.Done)?.value ?: error("the example data was refused: ${issues()}")

    suspend fun fill() {
        val d = LocalDate.of(2027, 12, 12)
        setup.create(Wedding(w, "Aarav & Meera", "Aarav Sharma", "Meera Nair", Mode.BOTH, d.plusDays(0), d.plusDays(2), "Lucknow", "Heritage Palace", 1_500_000.rupees, 150_000.rupees, traditions = "interfaith,civil", guestsExpected = 350)).ok()
        ledger.setCaps(w, op(), mapOf(cat("catering") to 450_000.rupees, cat("venue") to 330_000.rupees, cat("jewellery") to 300_000.rupees, cat("attire") to 150_000.rupees, cat("decor") to 120_000.rupees)).ok()
        fun c(id: String, en: String, hi: String, plus: Long, h: Int, m: Int, guests: Int, budget: Int, venue: String) = Ceremony(id, w, both, en, hi, date = d.plusDays(plus), startTime = LocalTime.of(h, m), endTime = LocalTime.of((h + 3).coerceAtMost(23), m), venue = venue, address = "Heritage Palace, Gomti Nagar, Lucknow", capacity = guests + 70, guestsExpected = guests, budget = budget.rupees)
        for (x in listOf(c("mehndi", "Welcome & Mehndi", "स्वागत व मेहंदी", 0, 16, 0, 180, 180_000, "Courtyard Lawn"), c("sangeet", "Sangeet Evening", "संगीत संध्या", 0, 20, 0, 240, 260_000, "Grand Pavilion"), c("morning", "Morning Rituals", "सुबह की रस्में", 1, 10, 0, 120, 140_000, "Heritage Hall"), c("vows", "Main Vows & Signing", "मुख्य रस्म व हस्ताक्षर", 1, 18, 30, 300, 330_000, "Grand Pavilion"), c("reception", "Grand Reception", "भव्य दावत", 2, 19, 30, 350, 540_000, "Grand Ballroom"))) registry.saveCeremony(w, op(), x).ok()
        for ((id, n, s, r) in listOf(listOf("m1", "Aarav Sharma", "GROOM", "OWNER"), listOf("m2", "Meera Nair", "BRIDE", "OWNER"), listOf("m3", "Rohan Sharma", "GROOM", "APPROVER"), listOf("m4", "Kavita Nair", "BRIDE", "VIEWER"), listOf("m5", "Rajeev Uncle", "GROOM", "EDITOR"))) ledger.saveMember(w, op(), Member(id, w, Side.valueOf(s), n, if (id > "m2") "Family" else "", "+91 98200 1122${id.last()}", MemberRole.valueOf(r))).ok()
        ledger.saveAccount(w, op(), Account("hdfc", w, both, "HDFC Joint Wedding Pool", AccountKind.BANK, "4910", opening = 900_000.rupees, isDefault = true)).ok(); ledger.saveAccount(w, op(), Account("icici", w, both, "ICICI UPI Handle", AccountKind.UPI, "8821", "wedpool@icici", 200_000.rupees)).ok(); ledger.transfer(w, op(), Transfer(op(), w, "hdfc", "$w:cash", 200_000.rupees, day.minusDays(20), note = "ATM")).ok()
        for ((id, n, trade, city) in listOf(listOf("caterer", "Royal Marquee Catering", "Catering", "Lucknow"), listOf("lawn", "Gomti Banquet Lawn", "Venue", "Lucknow"), listOf("jewels", "Zaveri Heritage Jewels", "Jewellery", "Jaipur"), listOf("flowers", "Noor Floral & Mandap", "Decoration", "Lucknow"), listOf("atelier", "Zardozi Atelier", "Clothing", "Lucknow"), listOf("audio", "Noorani Lighting & Sound", "Music & lighting", "Udaipur"), listOf("prism", "Prism AV & Stage", "Music & lighting", "Delhi"))) ledger.saveVendor(w, op(), Vendor(id, w, both, VendorKind.VENDOR, n, trade, "R. Kulkarni", "+91 98110 4421${id.length}", city = city, rating = 48)).ok()
        suspend fun deal(v: String, category: String, agreed: Int) = ledger.saveContract(w, op(), Contract("k-$v", w, both, v, title = "Agreement", number = "CNT-2027-0${v.length}", agreed = agreed.rupees, categoryId = cat(category), status = ContractStatus.SIGNED, signedOn = day.minusDays(25), cancellationTerms = "Full date shift up to 15 days before; half of the advance is returned.", overtimeTerms = "After midnight ₹8,000 per hour.")).ok()
        deal("caterer", "catering", 300_000); deal("lawn", "venue", 225_000)
        suspend fun bill(id: String, title: String, amount: Int, category: String, v: String?, ago: Long, y: String? = null, k: String? = null, due: Long? = null, no: String = "", taxBp: Int? = null, tags: String = "") = ledger.addExpense(w, op(), NewExpense(Expense(id, w, both, title, amount.rupees, day.minusDays(ago), cat(category), y, v, k, invoiceNo = no, taxBp = taxBp, tax = taxBp?.let { amount.rupees.taxInside(it) }, billed = no.isNotBlank(), dueOn = due?.let { day.plusDays(it) }, tags = tags))).ok()
        bill("e1", "Royal Marquee Catering", 300_000, "caterer", "caterer", 14, "reception", "k-caterer", no = "INV-2027-418", taxBp = 500, tags = "#gst-invoice"); bill("e2", "Gomti Banquet Lawn", 225_000, "venue", "lawn", 17, null, "k-lawn", no = "GBL-77", taxBp = 1800, tags = "#gst-invoice #shared"); bill("e3", "Zaveri Heritage Jewels", 200_000, "jewellery", "jewels", 22, no = "ZH-1021", taxBp = 300, due = 12); bill("e4", "Bridal and groom outfits", 100_000, "attire", "atelier", 24, "vows", no = "ZA-9"); bill("e5", "Floral mandap & stage decor", 150_000, "decor", "flowers", 10, "mehndi", no = "FLR-884", taxBp = 1800)
        for ((title, amount, days) in listOf(Triple("Catering 2nd instalment", 125_000, 2L), Triple("Venue balance", 100_000, 5L))) ledger.saveMilestone(w, op(), Milestone("i$days", w, both, title, amount.rupees, day.plusDays(days), if (days == 2L) "caterer" else "lawn", if (days == 2L) "k-caterer" else "k-lawn")).ok()
        suspend fun pay(amount: Int, bill: String, v: String, account: String, how: Method, ref: String, ago: Long, status: PaymentStatus = PaymentStatus.CLEARED) = ledger.pay(w, op(), NewPayment(Payment("p-$bill-$ago", w, both, amount.rupees, day.minusDays(ago), how, "", accountId = account, vendorId = v, reference = ref, status = status).let { p -> p.copy(payee = hubName(v)) }, listOf(bill to amount.rupees))).ok()
        pay(175_000, "e1", "caterer", "icici", Method.UPI, "432198041122", 14); pay(125_000, "e2", "lawn", "hdfc", Method.BANK, "NEFT9012445109", 17); pay(150_000, "e3", "jewels", "hdfc", Method.CARD, "7712", 22); pay(100_000, "e4", "atelier", "hdfc", Method.UPI, "430811902241", 21); pay(100_000, "e5", "flowers", "$w:cash", Method.CASH, "", 9, PaymentStatus.UNVERIFIED)
        registry.save(w, op(), Task("t1", w, both, "Verify generator fuel & sound", area = "Vendors & contracts", ceremonyId = "mehndi", memberId = "m3", dueOn = day.plusDays(5), priority = Priority.HIGH)).ok(); registry.save(w, op(), Task("t2", w, both, "Collect marigold garlands", area = "Ceremony materials", ceremonyId = "mehndi", memberId = "m4", dueOn = day.minusDays(1))).ok(); registry.save(w, op(), Task("t3", w, both, "Book the lawn", area = "Venue & permits", memberId = "m1", doneAt = clock.nowMillis())).ok()
        registry.save(w, op(), RegisterLine("n1", w, both, "notes", "Confirm final plate count by 5 Dec", "350 vegetarian and a Jain counter agreed with the caterer.", "Catering", state = "pinned")).ok()
        ledger.saveGift(w, op(), Gift("g1", w, both, Direction.RECEIVED, GiftKind.CASH, "Siddiqui family", value = 21_000.rupees, accountId = "$w:cash", date = day.minusDays(3), occasion = "Shagun")).ok()
        preferences.change { it.copy(weddingId = w, onboarded = true) }
    }
    private fun hubName(v: String) = mapOf("caterer" to "Royal Marquee Catering", "lawn" to "Gomti Banquet Lawn", "jewels" to "Zaveri Heritage Jewels", "atelier" to "Zardozi Atelier", "flowers" to "Noor Floral & Mandap").getValue(v)
    /** What a screen that shows one record is opened with. */
    fun argument(s: String): String? = when (s) { "S014" -> "1284"; "S062" -> cat("catering"); "S044", "S045", "S046", "S047", "S048", "S049", "S050", "S051", "S052", "S053", "S054", "S055", "S056", "S057", "S058", "S060" -> "mehndi"; "S082", "S083" -> "e5"; "S092" -> "m:i2"; "S093", "S094", "S114" -> "p-e1-14"; "S119", "S120", "S123", "S125" -> "caterer"; else -> null }
    fun close() = db.close()
}
