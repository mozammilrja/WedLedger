package com.wedledger.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.Scr
import org.junit.Assert.*
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/**
 * The required walk-throughs A to L on a phone: every step through the real pages, every result compared with what the
 * ledger itself holds afterwards.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ScenarioTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val r by lazy { Robot(rule) }

    @Before
    fun begin() {
        r.clean()
    }

    private fun cat(n: Int) = r.s(n)

    /**
     * One family keeps books of its own. The whole way from the first bill to the report nothing asks about the other
     * family.
     */
    private fun oneSide(mode: Mode, chip: Int, side: Side) {
        r.wedding("Aarav", "Meera", chip, "1500000", "350")
        r.expense("Hall advance bill", "300000", "Venue", paid = "200000", ref = "UTR700111")
        r.expense("Groceries for the feast", "105000", "Catering", paid = "80000")
        r.expense("Clothes", "70000", "Clothing & attire")
        r.go(Scr.S092, "e:${r.books.expenses.first { it.title == "Hall advance bill" }.id}")
            .type(R.string.payment_amount, "50000")
            .tap(R.string.record_payment)
        r.until("a second payment") { r.books.payments.size == 3 }
        r.go(Scr.S143)
            .type(R.string.primary_guest_family_name, "Siddiqui family")
            .type(R.string.seats, "4")
            .hides(r.s(R.string.family_side))
            .tap(R.string.save_household)
        r.until("the family") { r.households == 1 }
        r.go(Scr.S224)
            .type(R.string.donor_or_recipient, "Dadi")
            .type(R.string.amount, "11000")
            .tap(R.string.save_gift_to_register)
        r.until("the gift") { r.books.gifts.size == 1 }
        val b = r.books
        assertEquals(mode, b.wedding.mode)
        assertEquals(475_000.rupees, b.total.actual)
        assertEquals(330_000.rupees, b.total.paid)
        assertEquals(145_000.rupees, b.total.due)
        assertEquals(11_000.rupees, b.giftMoney)
        assertTrue(
            "everything belongs to this side",
            b.expenses.all { it.side == side } && b.payments.all { it.side == side } && b.gifts.all { it.side == side },
        )
        assertTrue(b.isSound)
        r.go(Scr.S021).see(r.rupees(475_000), r.rupees(330_000), r.rupees(145_000))
        r.go(Scr.S271)
        r.picture("scenario-${mode.name.lowercase()}")
        for (s in listOf(Scr.S061, Scr.S091, Scr.S141, Scr.S221, Scr.S186, Scr.S234, Scr.S235)) r.go(s)
    }

    @Test fun a_groomSideAlone() = oneSide(Mode.GROOM, R.string.groom_side, Side.GROOM)

    @Test fun b_brideSideAlone() = oneSide(Mode.BRIDE, R.string.bride_side, Side.BRIDE)

    /** Two families, shared bills. Nothing is split until somebody says how. */
    @Test
    fun c_bothFamilies() {
        r.wedding("Aarav", "Meera", R.string.joint, "2000000", "500")
        r.expense("Grand reception hall", "400000", "Venue", paid = "100000", side = r.s(R.string.both_sides))
        r.expense("Bridal lehenga", "120000", "Clothing & attire", paid = "120000", side = r.s(R.string.brides_side))
        r.expense("Sherwani", "60000", "Clothing & attire", side = r.s(R.string.grooms_side))
        val hall = r.books.expenses.first { it.title == "Grand reception hall" }
        assertTrue("not divided by itself", r.books.splits(hall).isEmpty())
        r.go(Scr.S067).see(r.rupees(400_000), r.rupees(120_000), r.rupees(60_000))
        r.go(Scr.S107, hall.id)
        r.tap("60 : 40").see("2,40,000", "1,60,000").tap(R.string.save_division)
        r.until("the division") { r.books.splits(r.books.expense(hall.id)!!).size == 2 }
        val b = r.books
        assertEquals(580_000.rupees, b.total.actual)
        assertEquals(
            mapOf(Side.GROOM to 240_000.rupees, Side.BRIDE to 160_000.rupees),
            b.splits(b.expense(hall.id)!!).associate { it.side to it.amount },
        )
        assertTrue(b.isSound)
        r.go(Scr.S234)
        r.go(Scr.S235)
        r.picture("scenario-both")
    }

    /**
     * The family cooks itself: one cook, helpers by the day, two suppliers, goods in two deliveries, credit, a return,
     * and at the end the real price of a plate.
     */
    @Test
    fun d_ownKitchen() {
        r.wedding("Aarav", "Meera", R.string.joint, "1500000", "500")
        val w = r.books.wedding.id
        r.behind {
            ledger()
                .setCaps(
                    w,
                    "caps",
                    mapOf(com.wedledger.core.data.Catalogue.categoryId(w, "catering") to 200_000.rupees),
                )
        }
        r.go(Scr.S043)
            .type(R.string.ceremony_name, "Walima")
            .type(R.string.expected_guests, "500")
            .tap(R.string.create_ceremony)
        r.until("the ceremony") { r.books.ceremonies.any { it.name == "Walima" } }
        // a cook for the whole job, helpers by the day
        r.go(Scr.C01)
            .tap(R.string.hire_a_cook)
            .type(R.string.name_of_the_cook, "Halwai Ramu")
            .type(R.string.price_for_the_whole_job, "15000")
            .toggle(R.string.is_agreed)
            .tap(R.string.save)
        r.until("the cook's contract") { r.books.contracts.any { it.kind == ContractKind.LABOUR && it.status.binds } }
        r.go(Scr.C02)
            .tap(R.string.add_helpers, -1)
            .type(R.string.name_or_role, "Kitchen helpers")
            .type(R.string.people, "10")
            .type(R.string.wage_per_person, "500")
            .tap(R.string.save)
        r.until("the helpers") { r.kitchen.workers.size == 1 }
        for (d in 0..1) {
            if (d == 1) r.tap(Format.dayMonth(java.time.LocalDate.now().minusDays(1), Lang.EN))
            r.tap(R.string.full_day).tap(R.string.save)
            r.until("day ${d + 1}") { r.kitchen.byWorker.single().days == d + 1 }
        }
        assertEquals(10_000.rupees, r.kitchen.wagesEarned)
        r.go(Scr.C03).tap(R.string.bill_all_wages)
        r.until("the wage bill") { r.books.expenses.any { it.workerId != null } }
        r.go(Scr.S092, "v:" + r.books.vendors.first { it.name == "Halwai Ramu" }.id)
            .type(R.string.payment_amount, "5000")
            .tap(R.string.record_payment)
        r.until("the cook's advance") { r.books.payments.any { it.amount == 5_000.rupees } }
        assertEquals("an advance is no expense", 10_000.rupees, r.books.total.actual)
        r.go(Scr.S081, "k:" + r.books.contracts.first { it.kind == ContractKind.LABOUR }.id)
            .toggle(R.string.paid_now)
            .tap(R.string.save_expense)
            .at(Scr.S082)
        // the cook's list, by hand and from a photo
        r.go(Scr.G08)
            .tap(R.string.add_item, -1)
            .pick(R.string.item, "Basmati rice")
            .type(R.string.quantity, "100")
            .tap(R.string.save)
        r.until("the first need") { r.behind { database().records().listNeed(w) }.size == 1 }
        val list = r.scan("सामान की सूची", ScanKind.GROCERY_LIST)
        assertEquals(ScanStatus.REVIEW, list.status)
        r.go(Scr.G07, list.id).tap(R.string.take_over_the_list)
        r.until("the list from the photo") { r.behind { database().records().listNeed(w) }.size > 3 }
        r.picture("scenario-own-kitchen-list")
        // two suppliers
        for (n in listOf("Agarwal Grocers", "Taj Meat House")) {
            r.go(Scr.S118, "k:SUPPLIER").type(R.string.business_vendor_name, n).tap(R.string.save_vendor)
            r.until(n) { r.books.vendors.any { it.name == n && it.kind == VendorKind.SUPPLIER } }
        }
        val grocer = r.books.vendors.first { it.name == "Agarwal Grocers" }.id
        r.go(Scr.G15, "v:$grocer").type(R.string.invoice_number, "AG-101")
        for ((item, n, rate) in listOf(Triple("Basmati rice", "100", "650"), Triple("Refined oil", "100", "150"))) r
            .tap(R.string.add_line, -1)
            .pick(R.string.item, item, -1)
            .type(R.string.quantity, n)
            .type(r.s(R.string.rate_per, if (item == "Refined oil") "L" else "kg"), rate)
            .tap(R.string.take_over)
        r.see(r.rupees(80_000))
            .toggle(R.string.paid_already)
            .type(R.string.of_which_paid, "60000")
            .toggle(R.string.goods_have_arrived)
            .tap(R.string.save_invoice)
        r.until("the invoice") { r.kitchen.purchases.size == 1 }
        assertTrue("nothing has arrived yet", r.kitchen.inStock.isEmpty())
        r.go(Scr.G14)
            .type(R.string.actual_expense_entry, "27000")
            .pick(R.string.supplier, "Taj Meat House")
            .pick(R.string.item, "Chicken")
            .type(R.string.quantity, "108")
            .type(R.string.of_which_paid, "20000")
            .tap(R.string.save_purchase)
        r.until("the second supplier") { r.kitchen.purchases.size == 2 }
        // the rice comes in two loads
        for ((n, left) in listOf("60" to 40, "40" to 0)) {
            r.go(Scr.G19)
                .tap(R.string.receive_goods)
                .at(Scr.G20)
                .see("Basmati rice")
                .type(R.string.weighed, n)
                .tap(R.string.put_into_store)
            r.until("$n kg of rice") {
                r.kitchen.pendingLines
                    .firstOrNull { it.line.itemId.endsWith("basmatirice") }
                    ?.pending
                    ?.milli
                    .let { (it ?: 0L) == left * 1_000_000L }
            }
        }
        r.go(Scr.G19).tap(R.string.receive_goods).at(Scr.G20).see("Refined oil").tap(R.string.put_into_store)
        r.until("all delivered") { r.kitchen.pendingLines.isEmpty() }
        // cooking uses up stock and costs nothing a second time
        val before = r.books.total.actual
        r.go(Scr.G22)
            .pick(R.string.item, "Basmati rice")
            .type(R.string.quantity, "90")
            .tap(R.string.issue_to_the_kitchen)
        r.until("rice in the kitchen") {
            r.kitchen.line(r.kitchen.items.first { it.name == "Basmati rice" }.id)?.onHand?.milli == 10_000_000L
        }
        assertEquals(before, r.books.total.actual)
        // some oil goes back, the supplier takes it off the bill
        r.go(Scr.G24, "p:" + r.kitchen.purchases.first { it.vendorId == grocer }.id)
            .open("Refined oil")
            .type(R.string.quantity, "10")
            .type(R.string.supplier_credits, "2000")
            .tap(R.string.return_goods, -1)
        r.until("the return") { r.books.total.actual == before - 2_000.rupees }
        r.go(Scr.C05)
            .tap(R.string.add_equipment, -1)
            .type(R.string.what_is_it, "Bhatti, degs and burners")
            .type(R.string.price_each, "12000")
            .tap(R.string.save_and_post_as_expense)
        r.until("the equipment") { r.books.expenses.any { it.amount == 12_000.rupees } }
        r.go(Scr.S104)
            .tap(R.string.add_deposit, -1)
            .type(R.string.what_for, "Deposit for the vessels")
            .type(R.string.amount, "10000")
            .tap(R.string.save)
        r.until("the deposit") { r.books.depositsHeld == 10_000.rupees }
        for ((n, a, c) in
            listOf(
                Triple("Waiters", "8000", "Catering › Serving staff"),
                Triple("Gas and generator", "6000", "Catering › Fuel & electricity"),
                Triple("Water and plates", "5000", "Catering › Water & disposables"),
                Triple("Tempo", "4000", "Catering › Kitchen transport & other"),
            )) r.expense(n, a, c, paid = a)
        r.go(Scr.G28, grocer).type(R.string.settle_credit_balance, "1000").tap(R.string.record_payment)
        r.until("a part of the credit") { r.books.vendorLine(grocer)?.due == 17_000.rupees }
        val b = r.books
        val line = b.categoryLine(com.wedledger.core.data.Catalogue.categoryId(w, "catering"))!!
        assertEquals("the price of the catering", 165_000.rupees, line.sum.actual)
        assertEquals(35_000.rupees, line.left)
        assertTrue(b.isSound && r.kitchen.isSound)
        assertEquals("a deposit is no expense", 165_000.rupees, b.total.actual)
        r.go(Scr.C08).see(r.rupees(165_000), r.rupees(330))
        r.picture("scenario-own-kitchen")
    }

    /**
     * A caterer with a price for each plate: the number of guests changes, an advance is paid, more was eaten than
     * agreed, and the last bill settles it.
     */
    @Test
    fun e_fullService() {
        r.wedding("Aarav", "Meera", R.string.joint, "1500000", "350")
        r.go(Scr.S043)
            .type(R.string.ceremony_name, "Reception")
            .type(R.string.expected_guests, "350")
            .tap(R.string.create_ceremony)
        r.until("the ceremony") { r.books.ceremonies.size == 1 }
        r.go(Scr.S118).type(R.string.business_vendor_name, "Royal Marquee Catering").tap(R.string.save_vendor)
        r.until("the caterer") { r.books.vendors.size == 1 }
        val v = r.books.vendors.single().id
        r.go(Scr.S191)
            .tap(R.string.meal_and_plates, -1)
            .pick(R.string.ceremony, "Reception")
            .type(R.string.meal, "Dinner")
            .pick(R.string.vendor, "Royal Marquee Catering")
            .type(R.string.guaranteed_plates, "300")
            .type(R.string.price_per_plate, "1200")
            .type(R.string.price_of_extra_plates, "1300")
            .tap(R.string.save)
            .see(r.rupees(360_000))
        assertTrue("an agreement is no expense", r.books.total.actual.isZero)
        r.go(Scr.S191).open("Dinner").type(R.string.guaranteed_plates, "350").tap(R.string.save).see(r.rupees(420_000))
        r.go(Scr.S092, "v:$v").type(R.string.payment_amount, "100000").tap(R.string.record_payment)
        r.until("the advance") { r.books.advanceTotal == 100_000.rupees }
        assertTrue(r.books.total.actual.isZero)
        r.go(Scr.S200)
            .open("Dinner")
            .type(R.string.plates_served, "380")
            .tap(R.string.save)
            .see(r.rupees(39_000), r.rupees(459_000))
        r.expense(
            "Dinner for 380",
            "459000",
            "Catering › Full-service caterer",
            vendor = "Royal Marquee Catering",
            ceremony = "Reception",
            invoice = "RM-88",
        )
        r.expense(
            "Extra dessert counter",
            "21000",
            "Catering › Sweets & beverages",
            paid = "21000",
            vendor = "Royal Marquee Catering",
            ceremony = "Reception",
        )
        val dinner = r.books.expenses.first { it.title == "Dinner for 380" }
        r.go(Scr.S103)
        r.picture("scenario-advance")
        r.go(Scr.S200).see(r.rupees(459_000))
        r.go(Scr.S092, "e:${dinner.id}").tap(R.string.record_payment)
        r.until("the last bill") { r.books.total.paid >= 380_000.rupees }
        val b = r.books
        assertEquals(480_000.rupees, b.total.actual)
        assertTrue(b.isSound)
        r.go(Scr.S201)
        r.picture("scenario-full-service")
    }

    /** Gold by weight, making charge and tax; clothes with an itemised bill, one piece goes back. */
    @Test
    fun f_jewelleryAndClothes() {
        r.wedding("Aarav", "Meera", R.string.joint, "2000000")
        r.go(Scr.S118).type(R.string.business_vendor_name, "Zaveri Jewels").tap(R.string.save_vendor)
        r.until("the jeweller") { r.books.vendors.size == 1 }
        r.go(Scr.S169)
            .tap(R.string.add_jewellery, -1)
            .type(R.string.what_is_it, "Bridal necklace")
            .pick(R.string.metal_or_stone, "Gold")
            .type(R.string.net_weight, "40")
            .pick(R.string.jeweller, "Zaveri Jewels")
            .type(R.string.rate_per_gram, "6000")
            .type(R.string.making, "10")
            .see(r.rupees(271_920))
        r.picture("scenario-gold")
        r.tap(R.string.save)
        val id = r.books.wedding.id
        r.until("the necklace") { r.behind { database().records().listJewellery(id) }.size == 1 }
        assertTrue("a wish is no expense", r.books.total.actual.isZero)
        r.go(Scr.S169)
            .open("Bridal necklace")
            .tap(R.string.enter_the_price)
            .type(R.string.whole_price, "271900")
            .type(R.string.of_which_paid, "150000")
            .tap(R.string.save_and_post_as_expense)
        r.until("the gold bill") { r.books.total.actual == 271_900.rupees }
        assertEquals(121_900.rupees, r.books.total.due)
        r.expense(
            "Lehenga and two saris",
            "90000",
            "Clothing & attire",
            paid = "90000",
            side = r.s(R.string.brides_side),
            invoice = "LS-7",
        )
        val e = r.books.expenses.first { it.title == "Lehenga and two saris" }
        r.go(Scr.S082, e.id)
            .tap(R.string.return_or_discount)
            .type(R.string.amount, "15000")
            .type(R.string.reason, "One sari sent back")
            .tap(R.string.save)
        r.until("the return") { r.books.net(r.books.expense(e.id)!!) == 75_000.rupees }
        val b = r.books
        assertEquals(346_900.rupees, b.total.actual)
        assertEquals("the shop owes it back", 15_000.rupees, b.closing.refundsOpen)
        assertTrue(b.isSound)
        r.go(Scr.S111)
        r.picture("scenario-refund")
    }

    /** A photographed bill: read on the phone, corrected, checked, entered once and never twice. */
    @Test
    fun g_smartScan() {
        r.wedding("Aarav", "Meera", R.string.joint, "1500000")
        val s = r.scan("wedding clothes")
        assertEquals(ScanStatus.REVIEW, s.status)
        assertEquals(ScanKind.CLOTHING_BILL, s.kind)
        assertTrue("nothing is entered by itself", r.books.expenses.isEmpty())
        r.go(Scr.S310, s.id)
        r.picture("scenario-scan-lines")
        r.go(Scr.S322, s.id).see(r.rupees(122_080)).see("ZA-341")
        r.go(Scr.S321, s.id).tap(R.string.new_vendor).at(Scr.S313).tap(R.string.make_a_vendor_of_it)
        r.until("the vendor") { r.books.vendors.isNotEmpty() }
        r.go(Scr.S322, s.id).see(r.rupees(122_080)).tap(R.string.enter_in_ledger)
        r.until("the expense") { r.books.expenses.size == 1 }
        val e = r.books.expenses.single()
        assertEquals(122_080.rupees, e.amount)
        assertEquals("ZA-341", e.invoiceNo)
        assertEquals(Source.SCAN, e.source)
        assertEquals("a bill is never paid by itself", 122_080.rupees, r.books.total.due)
        val again = r.scan("wedding clothes")
        r.go(Scr.S322, again.id).tap(R.string.enter_in_ledger)
        r.see(r.s(R.string.save_anyway))
        assertEquals("not entered twice", 1, r.books.expenses.size)
        r.picture("scenario-double")
        r.go(Scr.S329)
        val bill = r.scan("grocery tax invoice")
        assertEquals(ScanKind.GROCERY_BILL, bill.kind)
        r.go(Scr.G17, bill.id)
        r.picture("scenario-scan-groceries")
        assertTrue(r.books.isSound)
    }

    /** Mahr: written down, partly paid, and in no total of the wedding. */
    @Test
    fun h_privateMahr() {
        r.wedding("Farhan", "Ayesha", R.string.joint, "1500000")
        r.expense("Hall", "400000", "Venue", paid = "100000")
        val before = r.books
        r.go(Scr.S357)
            .tap(R.string.write_down_mahr)
            .type(R.string.prompt_money, "75000")
            .type(R.string.deferred_money, "125000")
            .tap(R.string.save)
            .see(r.rupees(200_000))
        r.go(Scr.S359)
            .type(R.string.in_money, "75000")
            .type(R.string.reference, "NEFT500")
            .tap(R.string.record_mahr_payment)
        r.until("the payment") { r.papers.mahr?.payments?.size == 1 }
        val x = r.papers.mahr!!
        assertEquals(200_000.rupees, x.agreed)
        assertEquals(75_000.rupees, x.paid(MahrPart.PROMPT))
        assertEquals(125_000.rupees, x.open(MahrPart.DEFERRED))
        val after = r.books
        assertEquals(before.total, after.total)
        assertEquals(before.byAccount.map { it.balance }, after.byAccount.map { it.balance })
        r.go(Scr.S358).see(r.rupees(125_000))
        r.picture("scenario-mahr")
        for (p in listOf(Scr.S021, Scr.S091, Scr.S061, Scr.S400, Scr.S362)) r.go(p)
            .hides(r.rupees(75_000))
            .hides(r.rupees(125_000))
            .hides(r.rupees(200_000))
        r.go(Scr.X07, "mahr").hides(r.rupees(200_000))
        assertTrue(
            "the history names no amount",
            r.papers.history.filter { it.record.startsWith("mahr") }.none { "75" in it.after || "125" in it.after },
        )
    }

    /**
     * The end of a wedding: everything paid, both families agree, the books are closed, printed and still open to read.
     */
    @Test
    fun j_settlement() {
        r.wedding("Aarav", "Meera", R.string.joint, "1500000", "350")
        r.expense("Hall", "525000", "Venue", paid = "525000")
        r.expense("Caterer", "300000", "Catering", paid = "100000")
        r.expense("Clothes", "150000", "Clothing & attire", paid = "150000")
        r.go(Scr.S115).tap(R.string.close_books, -1).see(r.s(R.string.close_with_open_points)).back()
        r.go(Scr.S092, "e:" + r.books.expenses.first { it.title == "Caterer" }.id).tap(R.string.record_payment)
        r.until("everything paid") { r.books.total.due.isZero }
        r.go(Scr.S115)
        repeat(2) {
            r.tap(R.string.agree)
            Thread.sleep(400)
        }
        r.tap(R.string.close_books, -1).tap(R.string.close_books, -1)
        r.until("closed books") { r.books.wedding.status == WeddingStatus.CLOSED }
        r.at(Scr.S400).see(r.rupees(975_000))
        r.go(Scr.S081).type(R.string.expense_amount, "100").pick(R.string.category, "Venue").tap(R.string.save_expense)
        Thread.sleep(500)
        assertEquals("closed books take nothing new", 3, r.books.expenses.size)
        for (k in listOf("PDF", "XLSX", "CSV")) {
            r.go(Scr.S284, if (k == "CSV") "k:SUMMARY" else "all")
            r.tap(k).tap(R.string.create)
            r.until("the $k file") { r.papers.documents.any { it.title.endsWith("." + k.lowercase(), true) } }
        }
        val made =
            r.papers.documents.associate { d ->
                d.title.substringAfterLast('.').uppercase() to r.behind { documents().open(d) }.use { it.readBytes() }
            }
        assertEquals("%PDF", String(made.getValue("PDF"), 0, 4))
        assertEquals("PK", String(made.getValue("XLSX"), 0, 2))
        assertTrue("the total is in the table", "975000" in String(made.getValue("CSV")).replace(",", ""))
        r.picture("scenario-files")
        r.go(Scr.S040).see("Aarav").tap(R.string.open)
        r.at(Scr.S400).see(r.rupees(975_000))
    }

    /**
     * English to Hindi, light to dark and back in the middle of a form, and a rebuilt window: nothing typed is lost.
     */
    @Test
    fun l_switching() {
        r.wedding("Aarav", "Meera", R.string.joint, "1500000")
        r.go(Scr.S081)
            .type(R.string.expense_amount, "123456")
            .type(R.string.description, "Mandap with marigolds")
            .pick(R.string.category, "Decoration")
        r.tap(R.string.switch_language)
        r.lang = Lang.HI
        r.see(r.s(R.string.save_expense)).see("Mandap with marigolds").see("1,23,456")
        r.picture("scenario-hindi")
        r.tap(R.string.switch_theme).see("Mandap with marigolds")
        r.picture("scenario-hindi-dark")
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        r.at(Scr.S081).see("Mandap with marigolds").see("1,23,456")
        r.tap(R.string.switch_language)
        r.lang = Lang.EN
        r.tap(R.string.switch_theme)
        r.see("Mandap with marigolds").toggle(R.string.paid_now).tap(R.string.save_expense).at(Scr.S082)
        assertEquals(123_456.rupees, r.books.total.actual)
    }
}
