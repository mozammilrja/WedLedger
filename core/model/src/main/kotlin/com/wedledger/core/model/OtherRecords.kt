package com.wedledger.core.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.LocalTime

@Entity(
    tableName = "households",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices =
        [
            Index("weddingId", "id", unique = true),
            Index("weddingId", "number", unique = true),
            Index("weddingId", "name"),
        ],
)
data class Household(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val number: Int,
    val name: String,
    val circle: String = "",
    val phone: String = "",
    val email: String = "",
    val city: String = "",
    val address: String = "",
    val seats: Int = 1,
    val vip: Boolean = false,
    val elder: Boolean = false,
    val wheelchair: Boolean = false,
    val outstation: Boolean = false,
    val language: String = "",
    val hamper: String = "",
    val hamperPlaced: Boolean = false,
    val thankedOn: LocalDate? = null,
    val note: String = "",
    val archived: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

@Entity(
    tableName = "guests",
    foreignKeys = [ForeignKey(Household::class, ["weddingId", "id"], ["weddingId", "householdId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "householdId")],
)
data class Guest(
    @PrimaryKey val id: String,
    val weddingId: String,
    val householdId: String,
    val name: String = "",
    val age: AgeGroup = AgeGroup.ADULT,
    /** Null: nobody asked yet. Never guessed from a religion or community. */
    val diet: Diet? = null,
    val allergy: String = "",
    val plusOne: Boolean = false,
    val position: Int = 0,
)

@Entity(
    tableName = "invites",
    foreignKeys =
        [
            ForeignKey(Household::class, ["weddingId", "id"], ["weddingId", "householdId"], ForeignKey.CASCADE),
            ForeignKey(Ceremony::class, ["weddingId", "id"], ["weddingId", "ceremonyId"], ForeignKey.CASCADE),
        ],
    indices =
        [
            Index("weddingId", "householdId", "ceremonyId", unique = true),
            Index("weddingId", "ceremonyId"),
            Index("weddingId", "tableId"),
        ],
)
data class Invite(
    @PrimaryKey val id: String,
    val weddingId: String,
    val householdId: String,
    val ceremonyId: String,
    val seats: Int,
    val rsvp: Rsvp = Rsvp.PENDING,
    val attending: Int? = null,
    val answeredOn: LocalDate? = null,
    val remindedOn: LocalDate? = null,
    val tableId: String? = null,
    val arrived: Int = 0,
    val arrivedAt: Long? = null,
)

@Entity(
    tableName = "seating_tables",
    foreignKeys = [ForeignKey(Ceremony::class, ["weddingId", "id"], ["weddingId", "ceremonyId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "ceremonyId")],
)
data class SeatingTable(
    @PrimaryKey val id: String,
    val weddingId: String,
    val ceremonyId: String,
    val name: String,
    val zone: String = "",
    val seats: Int,
    val position: Int = 0,
)

/** An invitation that was handed to another app, or by hand. Whether it arrived is only known when the user says so. */
@Entity(
    tableName = "dispatches",
    foreignKeys = [ForeignKey(Household::class, ["weddingId", "id"], ["weddingId", "householdId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "householdId")],
)
data class Dispatch(
    @PrimaryKey val id: String,
    val weddingId: String,
    val householdId: String,
    val channel: Channel,
    val what: String = "",
    val status: SendStatus = SendStatus.QUEUED,
    val sentOn: LocalDate? = null,
    val at: Long = 0,
)

@Entity(
    tableName = "shopping",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Vendor::class, ["weddingId", "id"], ["weddingId", "vendorId"]),
        ],
    indices = [Index("weddingId", "id", unique = true), Index("weddingId", "vendorId")],
)
data class ShoppingItem(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val forWhom: ForWhom,
    val section: ShoppingSection,
    val name: String,
    val detail: String = "",
    val quantity: Int = 1,
    val ceremonyId: String? = null,
    val vendorId: String? = null,
    val estimate: Money? = null,
    val price: Money? = null,
    val status: ShoppingStatus = ShoppingStatus.TO_BUY,
    val rental: Boolean = false,
    val fittingOn: LocalDate? = null,
    val readyOn: LocalDate? = null,
    val returnBy: LocalDate? = null,
    val collected: Boolean = false,
    val careState: String = "",
    val luggage: String = "",
    val packed: Boolean = false,
    val expenseId: String? = null,
    val documentId: String? = null,
    val note: String = "",
    val at: Long = 0,
    val updatedAt: Long = 0,
)

@Entity(
    tableName = "jewellery",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Vendor::class, ["weddingId", "id"], ["weddingId", "vendorId"]),
        ],
    indices = [Index("weddingId", "id", unique = true), Index("weddingId", "vendorId")],
)
data class Jewellery(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val name: String,
    val forWhom: ForWhom,
    val metal: Metal,
    /** Parts per thousand: 916 is 22 carat. */
    val fineness: Int? = null,
    val grossMg: Long = 0,
    val netMg: Long = 0,
    val ratePerGram: Money? = null,
    val stones: Money = Money.ZERO,
    val makingMode: MakingMode = MakingMode.PERCENT,
    /** Per gram or flat in paise, percent in basis points. */
    val making: Long = 0,
    val wastageBp: Int = 0,
    val hallmarkFee: Money = Money.ZERO,
    val discount: Money = Money.ZERO,
    val taxBp: Int = 300,
    val total: Money? = null,
    val huid: String = "",
    val vendorId: String? = null,
    val status: ShoppingStatus = ShoppingStatus.TO_BUY,
    val family: Boolean = false,
    val custody: String = "",
    val insurer: String = "",
    val policyNo: String = "",
    val insuredFor: Money? = null,
    val insuredUntil: LocalDate? = null,
    val ceremonyId: String? = null,
    val expenseId: String? = null,
    val documentId: String? = null,
    val note: String = "",
    val at: Long = 0,
)

/** The gold or silver price the family wrote down. The app never fetches prices. */
@Entity(
    tableName = "metal_rates",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "date")],
)
data class MetalRate(
    @PrimaryKey val id: String,
    val weddingId: String,
    val metal: Metal,
    val fineness: Int,
    val perGram: Money,
    val date: LocalDate,
    val source: String = "",
)

@Entity(
    tableName = "hotels",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "id", unique = true)],
)
data class Hotel(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val name: String,
    val address: String = "",
    val phone: String = "",
    val vendorId: String? = null,
    val checkIn: LocalTime? = null,
    val checkOut: LocalTime? = null,
    val rules: String = "",
    val note: String = "",
    val at: Long = 0,
)

@Entity(
    tableName = "rooms",
    foreignKeys = [ForeignKey(Hotel::class, ["weddingId", "id"], ["weddingId", "hotelId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "id", unique = true), Index("weddingId", "hotelId")],
)
data class Room(
    @PrimaryKey val id: String,
    val weddingId: String,
    val hotelId: String,
    val number: String,
    val kind: String = "",
    val capacity: Int = 2,
    val rate: Money? = null,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val position: Int = 0,
)

@Entity(
    tableName = "stays",
    foreignKeys =
        [
            ForeignKey(
                com.wedledger.core.model.Room::class,
                ["weddingId", "id"],
                ["weddingId", "roomId"],
                ForeignKey.CASCADE,
            ),
            ForeignKey(Household::class, ["weddingId", "id"], ["weddingId", "householdId"], ForeignKey.CASCADE),
        ],
    indices = [Index("weddingId", "roomId"), Index("weddingId", "householdId")],
)
data class Stay(
    @PrimaryKey val id: String,
    val weddingId: String,
    val roomId: String,
    val householdId: String,
    val people: Int,
    val from: LocalDate,
    val to: LocalDate,
    val status: StayStatus = StayStatus.PLANNED,
    val arriveAt: LocalTime? = null,
    val leaveAt: LocalTime? = null,
    val kitPlaced: Boolean = false,
    val note: String = "",
    val at: Long = 0,
)

@Entity(
    tableName = "vehicles",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "id", unique = true)],
)
data class Vehicle(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val name: String,
    val kind: String = "",
    val ownership: Ownership = Ownership.RENTED,
    val seats: Int = 4,
    val plate: String = "",
    val driver: String = "",
    val driverPhone: String = "",
    val vendorId: String? = null,
    val perDay: Money? = null,
    val note: String = "",
    val at: Long = 0,
)

@Entity(
    tableName = "trips",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Vehicle::class, ["weddingId", "id"], ["weddingId", "vehicleId"]),
        ],
    indices = [Index("weddingId", "id", unique = true), Index("weddingId", "vehicleId"), Index("weddingId", "date")],
)
data class Trip(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val kind: TripKind,
    val vehicleId: String? = null,
    val householdId: String? = null,
    val title: String = "",
    val fromPlace: String = "",
    val toPlace: String = "",
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    val people: Int = 1,
    val reference: String = "",
    val km: Int? = null,
    val status: TripStatus = TripStatus.PLANNED,
    val ceremonyId: String? = null,
    val note: String = "",
    val at: Long = 0,
)

@Entity(
    tableName = "tasks",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "id", unique = true), Index("weddingId", "dueOn"), Index("weddingId", "parentId")],
)
data class Task(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val title: String,
    val note: String = "",
    val area: String = "",
    val ceremonyId: String? = null,
    val memberId: String? = null,
    val parentId: String? = null,
    val vendorId: String? = null,
    val priority: Priority = Priority.NORMAL,
    val dueOn: LocalDate? = null,
    val dueAt: LocalTime? = null,
    val remind: Boolean = false,
    val snoozedUntil: Long? = null,
    val repeat: Repeat = Repeat.NONE,
    val doneAt: Long? = null,
    val templateKey: String = "",
    val position: Int = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

/**
 * One line of a list that has no money logic of its own: a run sheet, crew passes, a packing list, lost property.
 * [list] names the list; what its columns mean, which states a line can have and what is added up is defined once per
 * list in `Registers`.
 */
@Entity(
    tableName = "register",
    foreignKeys =
        [
            ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE),
            ForeignKey(Ceremony::class, ["weddingId", "id"], ["weddingId", "ceremonyId"]),
            ForeignKey(Vendor::class, ["weddingId", "id"], ["weddingId", "vendorId"]),
        ],
    indices = [Index("weddingId", "list"), Index("weddingId", "ceremonyId"), Index("weddingId", "vendorId")],
)
data class RegisterLine(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val list: String,
    val title: String,
    val detail: String = "",
    val extra: String = "",
    val person: String = "",
    val phone: String = "",
    val ceremonyId: String? = null,
    val vendorId: String? = null,
    val householdId: String? = null,
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    val count: Int? = null,
    val target: Int? = null,
    val measure: String = "",
    val amount: Money? = null,
    val state: String = "",
    val done: Boolean = false,
    val expenseId: String? = null,
    val documentId: String? = null,
    val templateKey: String = "",
    val position: Int = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

/** A file in the encrypted store on this phone. */
@Entity(
    tableName = "documents",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "id", unique = true), Index("weddingId", "sha256"), Index("weddingId", "linkId")],
)
data class Document(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val kind: DocKind,
    val title: String,
    val fileName: String,
    val mime: String,
    val bytes: Long,
    val sha256: String,
    /** What it belongs to: "expense", "vendor", "ceremony"… and its id. */
    val linkKind: String = "",
    val linkId: String? = null,
    val folder: String = "",
    val text: String = "",
    val private: Boolean = false,
    val archived: Boolean = false,
    val at: Long = 0,
)

/**
 * What was read from a document, waiting to be checked. [fields] keeps the found values with their confidence and place
 * as JSON.
 */
@Entity(
    tableName = "scans",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices =
        [Index("weddingId", "id", unique = true), Index("weddingId", "status"), Index("weddingId", "fingerprint")],
)
data class Scan(
    @PrimaryKey val id: String,
    val weddingId: String,
    val side: Side,
    val kind: ScanKind,
    val status: ScanStatus = ScanStatus.NEW,
    val batch: String = "",
    /** Page documents in order, separated by commas. */
    val pages: String = "",
    val text: String = "",
    val fields: String = "",
    val confidence: Int? = null,
    /** The same bill photographed twice has the same fingerprint. */
    val fingerprint: String = "",
    val resultKind: String = "",
    val resultId: String? = null,
    val error: String = "",
    val at: Long = 0,
    val updatedAt: Long = 0,
)

/** "Bills from this vendor go to that category": learnt only from what the user confirmed. */
@Entity(
    tableName = "scan_rules",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "pattern", unique = true)],
)
data class ScanRule(
    @PrimaryKey val id: String,
    val weddingId: String,
    val pattern: String,
    val vendorId: String? = null,
    val categoryId: String? = null,
    val ceremonyId: String? = null,
    val tags: String = "",
    val uses: Int = 0,
    val enabled: Boolean = true,
    val at: Long = 0,
)

/** A family's or side's consent to close the books. */
@Entity(
    tableName = "sign_offs",
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
    indices = [Index("weddingId", "what", "who", unique = true)],
)
data class SignOff(@PrimaryKey val id: String, val weddingId: String, val what: String, val who: String, val at: Long)

/**
 * Small choices that belong to one wedding and travel with its backup: alert thresholds, currency rates, the invitation
 * text.
 */
@Entity(
    tableName = "settings",
    primaryKeys = ["weddingId", "name"],
    foreignKeys = [ForeignKey(Wedding::class, ["id"], ["weddingId"], ForeignKey.CASCADE)],
)
data class Setting(val weddingId: String, val name: String, val value: String)

/** A ceremony template the user made or imported. The built-in ones are part of the app. */
@Entity(tableName = "templates")
data class SavedTemplate(
    @PrimaryKey val id: String,
    val name: String,
    val nameHi: String = "",
    val content: String,
    val at: Long,
)

@Entity(tableName = "backups")
data class BackupRecord(
    @PrimaryKey val id: String,
    val at: Long,
    val fileName: String,
    val bytes: Long,
    val sha256: String,
    val records: Int,
    val documents: Int,
    val kind: String,
    val verified: Boolean,
)
