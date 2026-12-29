package com.wedledger.core.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.core.common.Problem
import com.wedledger.core.common.isDone
import com.wedledger.core.model.*
import java.math.BigDecimal
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Scenario D: the family buys everything and hires only a cook. */
@RunWith(AndroidJUnit4::class)
class SelfCateringTest {
    private val p = Phone()

    private fun kg(n: Long) = Qty(n * 1_000_000)

    private val day
        get() = p.clock.day

    private fun line(item: String, amount: String, unit: MeasureUnit, rate: Int, pack: Long? = null) =
        InvoiceLine("w:i:$item", "", BigDecimal(amount), unit, rate.rupees, pack)

    private fun invoice(
        id: String,
        v: String,
        lines: List<InvoiceLine>,
        into: String? = null,
        printed: Money? = null,
        pay: Payment? = null,
        no: String = "",
        tax: Money = Money.ZERO,
    ) =
        NewPurchase(
            Purchase(
                id,
                "w",
                Side.GROOM,
                v,
                no,
                day,
                goods = Money.ZERO,
                tax = tax,
                total = Money.ZERO,
                expenseId = "x$id",
            ),
            lines,
            p.cat("groceries"),
            printed,
            pay,
            into,
        )

    @Test
    fun `from the cook's list to the cost per guest`() = runTest {
        p.wedding(Mode.GROOM)
        p.bank(500_000.rupees)
        val feast = "feast"
        p.registry.saveCeremony("w", newId(), Ceremony(feast, "w", Side.GROOM, "Walima", guestsExpected = 500)).ok()
        p.vendor("Agarwal", VendorKind.SUPPLIER)
        p.vendor("Shreeji", VendorKind.SUPPLIER)
        p.vendor("Halwai")
        // The cook's list is a plan.
        p.pantry
            .addNeeds(
                "w",
                newId(),
                listOf(
                    Need("n1", "w", Side.GROOM, "w:i:desighee", "Desi ghee", kg(180)),
                    Need("n2", "w", Side.GROOM, "w:i:basmatirice", "Basmati", kg(60)),
                    Need("n3", "w", Side.GROOM, null, "2 tin tel"),
                ),
            )
            .ok()
        assertEquals(Money.ZERO, p.books().total.actual)
        // Two suppliers: one on credit in tins, one paid in part. A tin has no size until somebody says so.
        p.pantry
            .buy("w", newId(), invoice("a", "Agarwal", listOf(line("desighee", "12", MeasureUnit.TIN, 8_850))))
            .refused(Problem.PACK_SIZE_UNKNOWN, "Desi ghee")
        p.pantry
            .buy("w", newId(), invoice("a", "Agarwal", listOf(line("desighee", "12", MeasureUnit.LITRE, 8_850))))
            .refused(Problem.WRONG_UNIT)
        p.pantry
            .buy(
                "w",
                newId(),
                invoice(
                    "a",
                    "Agarwal",
                    listOf(
                        line("desighee", "12", MeasureUnit.TIN, 8_850, 15_000_000),
                        line("basmatirice", "60", MeasureUnit.KILOGRAM, 98),
                    ),
                    printed = 112_081.rupees,
                ),
            )
            .refused(Problem.TOTAL_MISMATCH, "+₹1")
        p.pantry
            .buy(
                "w",
                "buy-a",
                invoice(
                    "a",
                    "Agarwal",
                    listOf(
                        line("desighee", "12", MeasureUnit.TIN, 8_850, 15_000_000),
                        line("basmatirice", "60", MeasureUnit.KILOGRAM, 98),
                    ),
                    printed = 112_080.rupees,
                    no = "K-1",
                ),
            )
            .ok()
        p.pantry.buy("w", "buy-a", invoice("a", "Agarwal", listOf(line("desighee", "1", MeasureUnit.KILOGRAM, 1)))).ok()
        p.books().run {
            assertEquals("bought once", 112_080.rupees, total.actual)
            assertEquals("nothing is assumed to be paid", 112_080.rupees, total.due)
            assertEquals(1, expenses.size)
        }
        assertEquals("ordered isn't in the store", Money.ZERO, p.kitchen().stockValue)
        p.pantry
            .buy("w", newId(), invoice("b", "Agarwal", listOf(line("suji", "1", MeasureUnit.KILOGRAM, 50)), no = "k-1"))
            .refused(Problem.DUPLICATE)
        p.pantry
            .buy(
                "w",
                newId(),
                invoice(
                    "c",
                    "Shreeji",
                    listOf(line("paneer", "45", MeasureUnit.KILOGRAM, 400)),
                    into = "w:home",
                    pay = p.payment(10_000.rupees),
                    tax = 900.rupees,
                ),
            )
            .ok()
        assertEquals(18_900.rupees, p.kitchen().stockValue)
        assertEquals(8_900.rupees, p.books().vendorLine("Shreeji")!!.due)
        // Ghee comes in two deliveries.
        val ghee = p.kitchen().pendingLines.first { it.line.itemId.endsWith("ghee") }.line.id
        val rice = p.kitchen().pendingLines.first { it.line.itemId.endsWith("rice") }.line.id
        p.pantry.receive("w", newId(), ghee, "w:home", kg(100), day).ok()
        p.pantry.receive("w", newId(), ghee, "w:home", kg(81), day).refused(Problem.MORE_THAN_BOUGHT, "80 kg")
        p.pantry
            .receive("w", newId(), ghee, "w:home", kg(80), day.plusDays(1), batch = "L2", expiry = day.plusDays(60))
            .ok()
        p.pantry.receive("w", newId(), rice, "w:home", kg(58), day).ok()
        p.pantry.shortage("w", newId(), rice, day, "2 kg short", false).ok()
        assertEquals("only what came is owed", 112_080.rupees - 196.rupees, p.books().vendorLine("Agarwal")!!.due)
        assertTrue(p.kitchen().pendingLines.isEmpty())
        // Paying the credit adds no expense.
        val spent = p.books().total.actual
        p.ledger.pay("w", newId(), NewPayment(p.payment(50_000.rupees, "Agarwal"))).ok()
        p.books().run {
            assertEquals(spent, total.actual)
            assertEquals(61_884.rupees, vendorLine("Agarwal")!!.due)
        }
        // Cooking, a store at the venue, waste, and unopened tins going back.
        p.registry.saveCeremony("w", newId(), Ceremony("other", "w", Side.GROOM, "Mehndi")).ok()
        p.pantry.reserve("w", newId(), "w:i:desighee", "other", kg(30)).ok()
        p.pantry
            .take("w", newId(), MoveKind.CONSUMED, "w:i:desighee", "w:home", kg(151), day, feast)
            .refused(Problem.MORE_THAN_AVAILABLE, "150 kg")
        p.pantry.take("w", newId(), MoveKind.CONSUMED, "w:i:desighee", "w:home", kg(120), day, feast).ok()
        p.pantry.take("w", newId(), MoveKind.CONSUMED, "w:i:desighee", "w:home", kg(30), day, "other").ok()
        assertTrue(p.dao.listReservation("w").none { it.status == ReservationStatus.ACTIVE })
        assertEquals("cooking costs nothing extra", spent, p.books().total.actual)
        p.pantry.saveStore("w", newId(), Store("venue", "w", "Venue")).ok()
        p.pantry.moveStock("w", newId(), "w:i:basmatirice", "w:home", "venue", kg(20), day).ok()
        p.pantry
            .take("w", newId(), MoveKind.WASTED, "w:i:basmatirice", "venue", kg(1), day, reason = "")
            .refused(Problem.REQUIRED)
        p.pantry.take("w", newId(), MoveKind.WASTED, "w:i:basmatirice", "venue", kg(1), day, reason = "rain").ok()
        p.pantry
            .sendBack("w", newId(), ghee, "w:home", kg(31), 1.rupees, day, "unopened", false)
            .refused(Problem.MORE_THAN_AVAILABLE)
        p.pantry.sendBack("w", newId(), ghee, "w:home", kg(30), 17_700.rupees, day, "2 tins unopened", false).ok()
        p.books().run {
            assertEquals(spent - 17_700.rupees, total.actual)
            assertEquals(44_184.rupees, vendorLine("Agarwal")!!.due)
        }
        assertEquals(Qty.ZERO, p.kitchen().stock("w:i:desighee").quantity)
        assertEquals(Money.ZERO, p.kitchen().stock("w:i:desighee").value)
        p.pantry.reversePurchase("w", newId(), "a", "x").refused(Problem.STILL_IN_USE)
        p.ledger
            .changeExpense("w", newId(), p.books().expense("xa")!!.copy(amount = 5.rupees))
            .refused(Problem.STILL_IN_USE)
        // The cook for a fixed price with advance; helpers by the day; an extra helper who is in the cook's price.
        p.ledger
            .saveContract(
                "w",
                newId(),
                Contract(
                    "k",
                    "w",
                    Side.GROOM,
                    "Halwai",
                    ContractKind.LABOUR,
                    "Cooking",
                    agreed = 65_000.rupees,
                    status = ContractStatus.SIGNED,
                    includesHelpers = true,
                ),
            )
            .ok()
        p.pantry
            .saveWorker(
                "w",
                newId(),
                Worker("in", "w", Side.GROOM, "Bhatti helper", rate = 900.rupees, contractId = "k"),
            )
            .ok()
        p.pantry.mark("w", newId(), Attendance("t0", "w", "in", day, Mark.FULL)).ok()
        p.pantry.postWages("w", newId(), "in", day, p.cat("cooking")).refused(Problem.INCLUDED_IN_CONTRACT, "Cooking")
        p.pantry
            .saveWorker(
                "w",
                newId(),
                Worker(
                    "six",
                    "w",
                    Side.GROOM,
                    "Kitchen helpers",
                    headcount = 6,
                    rate = 900.rupees,
                    overtimeRate = 150.rupees,
                ),
            )
            .ok()
        p.ledger.pay("w", newId(), NewPayment(p.payment(5_000.rupees, worker = "six"))).ok()
        assertEquals("an advance", 5_000.rupees, p.books().advanceTotal)
        for (i in 0L..2L) p.pantry
            .mark("w", newId(), Attendance("t$i$i", "w", "six", day.plusDays(i), Mark.FULL, present = 6))
            .ok()
        p.pantry.mark("w", newId(), Attendance("again", "w", "six", day, Mark.FULL, present = 6)).ok()
        p.pantry
            .mark("w", newId(), Attendance("x", "w", "six", day, Mark.FULL, present = 7))
            .refused(Problem.TOO_LARGE, "6")
        p.clock.day = day.plusDays(2)
        p.pantry.postWages("w", newId(), "six", day, p.cat("cooking")).ok()
        p.pantry.postWages("w", newId(), "six", day, p.cat("cooking")).refused(Problem.ALREADY_RECORDED)
        p.pantry
            .mark("w", newId(), Attendance("late", "w", "six", day, Mark.HALF, present = 6))
            .refused(Problem.ALREADY_RECORDED)
        p.books().run {
            val e = expenses.first { it.source == Source.LABOUR }
            assertEquals(16_200.rupees, e.amount)
            assertEquals("the advance was used", 11_200.rupees, due(e))
            assertEquals(Money.ZERO, advanceTotal)
        }
        // Gas and vessels on rent with a deposit.
        p.pantry
            .saveRental(
                "w",
                newId(),
                Rental("deg", "w", Side.GROOM, "Deg and bhatti", quantity = 5, rate = 300.rupees, days = 3),
            )
            .ok()
        p.pantry.postRental("w", "rent", "deg", p.cat("equipment"), day).ok()
        p.pantry.postRental("w", newId(), "deg", p.cat("equipment"), day).refused(Problem.ALREADY_RECORDED)
        p.ledger.addDeposit("w", newId(), Deposit("d", "w", Side.GROOM, "Vessels", 10_000.rupees, day, "bank")).ok()
        p.ledger
            .addExpense(
                "w",
                newId(),
                NewExpense(
                    Expense(
                        "cook",
                        "w",
                        Side.GROOM,
                        "Halwai",
                        65_000.rupees,
                        day,
                        p.cat("cooking"),
                        feast,
                        "Halwai",
                        "k",
                    )
                ),
            )
            .ok()
        val b = p.books()
        val catering = b.categoryLine(p.cat("catering"))!!
        assertEquals(b.total.actual, catering.sum.actual)
        val food = 111_884.rupees - 17_700.rupees + 18_900.rupees
        assertEquals(food, b.byChild(p.cat("catering")).entries.first { it.key!!.key == "groceries" }.value.actual)
        assertEquals(food + 65_000.rupees + 16_200.rupees + 4_500.rupees, catering.sum.actual)
        assertEquals((food + 85_700.rupees).per(500), catering.sum.actual.per(500))
        assertEquals(10_000.rupees, b.depositsHeld)
        p.kitchen().run {
            assertTrue(isSound)
            assertEquals(
                "what was bought is in the store, cooked, wasted or sent back",
                received,
                stockValue + consumedValue + wastedValue + sentBackValue,
            )
        }
        assertTrue(b.isSound)
    }

    @Test
    fun `a wrong invoice can be taken back while its goods are untouched`() = runTest {
        p.wedding(Mode.GROOM)
        p.bank()
        p.vendor("S", VendorKind.SUPPLIER)
        p.pantry
            .buy(
                "w",
                newId(),
                invoice(
                    "a",
                    "S",
                    listOf(line("sugar", "50", MeasureUnit.KILOGRAM, 44)),
                    into = "w:home",
                    pay = p.payment(2_200.rupees, id = "pay"),
                ),
            )
            .ok()
        p.pantry.reversePurchase("w", newId(), "a", "typed twice").ok()
        assertEquals(Money.ZERO, p.books().total.actual)
        assertEquals("the payment is still there, as an advance", 2_200.rupees, p.books().advanceTotal)
        assertEquals(Money.ZERO, p.kitchen().stockValue)
        assertTrue(p.kitchen().isSound)
        assertTrue(p.kitchen().purchases.isEmpty())
        assertEquals(1, p.dao.listPurchase("w").size)
    }

    @Test
    fun `the amount printed on a bill counts, but only if it is the same but for rounding`() = runTest {
        p.wedding(Mode.GROOM)
        p.bank(50_000.rupees)
        p.vendor("Agarwal", VendorKind.SUPPLIER)
        // 2.35 kg at 47.50 is 111.625: the shop writes 112.
        val potatoes = line("potatoes", "2.35", MeasureUnit.KILOGRAM, 0).copy(rate = Money(47_50))
        p.pantry
            .buy(
                "w",
                newId(),
                invoice(
                    "a",
                    "Agarwal",
                    listOf(potatoes.copy(printed = 112.rupees)),
                    into = "w:home",
                    printed = 112.rupees,
                ),
            )
            .ok()
        assertEquals(112.rupees, p.books().total.actual)
        assertEquals(112.rupees, p.kitchen().stockValue)
        p.pantry
            .buy("w", newId(), invoice("b", "Agarwal", listOf(potatoes.copy(printed = 121.rupees))))
            .refused(Problem.TOTAL_MISMATCH, "Potatoes")
        assertEquals("two swapped digits were caught", 1, p.books().expenses.size)
        // "18 kg for 1,000 rupees" has no exact rate, and still costs exactly 1,000.
        val sugar = InvoiceLine.whole("w:i:sugar", "", BigDecimal(18), MeasureUnit.KILOGRAM, 1_000.rupees)
        assertEquals(Money(55_56), sugar.rate)
        p.pantry.buy("w", newId(), invoice("c", "Agarwal", listOf(sugar), into = "w:home")).ok()
        assertEquals(1_112.rupees, p.books().total.actual)
        assertEquals(1_000.rupees, p.kitchen().stock("w:i:sugar").value)
        // A large quantity makes the rounded rate drift, but never the money.
        val salt = InvoiceLine.whole("w:i:salt", "", BigDecimal(7_000), MeasureUnit.KILOGRAM, 33_333.rupees)
        assertTrue(salt.adds)
        p.pantry.buy("w", newId(), invoice("d", "Agarwal", listOf(salt), into = "w:home")).ok()
        assertEquals(33_333.rupees, p.kitchen().stock("w:i:salt").value)
        assertTrue(p.kitchen().isSound)
    }

    @Test
    fun `what a tin holds is asked once and remembered`() = runTest {
        p.wedding(Mode.GROOM)
        p.vendor("Agarwal", VendorKind.SUPPLIER)
        repeat(2) {
            p.pantry
                .buy(
                    "w",
                    newId(),
                    invoice("a$it", "Agarwal", listOf(line("refinedoil", "2", MeasureUnit.TIN, 2_150, 15_000_000))),
                )
                .ok()
        }
        p.pantry
            .buy(
                "w",
                newId(),
                invoice("b", "Agarwal", listOf(line("refinedoil", "1", MeasureUnit.TIN, 800, 5_000_000))),
            )
            .ok()
        assertEquals(listOf(5_000_000L, 15_000_000L), p.kitchen().packs("w:i:refinedoil").map { it.milli }.sorted())
        assertTrue(p.kitchen().packs("w:i:paneer").isEmpty())
        assertEquals(Qty(65_000_000), p.kitchen().line("w:i:refinedoil")!!.pending)
    }

    @Test
    fun `plates served at the meals are added up for the ceremony`() = runTest {
        p.wedding(Mode.GROOM)
        p.registry.saveCeremony("w", newId(), Ceremony("y", "w", Side.GROOM, "Reception")).ok()
        fun meal(id: String, served: Int?) =
            RegisterLine(
                id,
                "w",
                Side.GROOM,
                "plates",
                "Meal $id",
                ceremonyId = "y",
                count = 100,
                target = served,
                amount = 500.rupees,
            )
        p.registry.savePlates("w", newId(), meal("a", null)).ok()
        assertNull("not counted isn't zero", p.books().ceremony("y")!!.guestsServed)
        p.registry.savePlates("w", newId(), meal("a", 104)).ok()
        p.registry.savePlates("w", newId(), meal("b", 40)).ok()
        assertEquals(144, p.books().ceremony("y")!!.guestsServed)
        assertEquals("an agreement isn't an expense", Money.ZERO, p.books().total.actual)
    }

    @Test
    fun `changing the number of guests changes the list and doesn't double it`() = runTest {
        p.wedding(Mode.GROOM)
        p.registry.saveCeremony("w", newId(), Ceremony("f", "w", Side.GROOM, "Feast")).ok()
        p.pantry
            .saveDish(
                "w",
                newId(),
                Dish("d", "w", "f", "Pulao", adults = 500),
                listOf(RecipeLine("r", "w", "d", "w:i:basmatirice", kg(12), 100)),
            )
            .ok()
        p.pantry.needsFromMenu("w", newId(), "f", "Menu").ok()
        assertEquals(kg(60), p.kitchen().line("w:i:basmatirice")!!.needed)
        p.pantry.setServings("w", newId(), "f", 600, 0).ok()
        p.pantry.needsFromMenu("w", newId(), "f", "Menu").ok()
        assertEquals(kg(72), p.kitchen().line("w:i:basmatirice")!!.needed)
        assertTrue(p.books().expenses.isEmpty())
    }

    @Test
    fun `counting the shelf and bringing back unopened goods`() = runTest {
        p.wedding(Mode.GROOM)
        p.pantry.open("w", newId(), "w:i:sugar", "w:home", kg(50), 2_200.rupees, day).ok()
        p.registry.saveCeremony("w", newId(), Ceremony("f", "w", Side.GROOM, "Feast")).ok()
        p.pantry.take("w", newId(), MoveKind.CONSUMED, "w:i:sugar", "w:home", kg(30), day, "f").ok()
        p.pantry.bringBack("w", newId(), "w:i:sugar", "w:home", kg(31), day, "f").refused(Problem.MORE_THAN_AVAILABLE)
        p.pantry.bringBack("w", newId(), "w:i:sugar", "w:home", kg(10), day, "f").ok()
        assertEquals(880.rupees, p.kitchen().consumedValue)
        p.pantry.count("w", newId(), "w:i:sugar", "w:home", kg(28), day, "").refused(Problem.REQUIRED)
        p.pantry.count("w", newId(), "w:i:sugar", "w:home", kg(28), day, "spilt").ok()
        p.kitchen().run {
            assertEquals(kg(28), stock("w:i:sugar").quantity)
            assertEquals(-(88.rupees), adjustedValue)
            assertTrue(isSound)
        }
        assertTrue(p.pantry.count("w", newId(), "w:i:sugar", "w:home", kg(28), day, "").isDone)
    }

    @Test
    fun `guests rooms and lists`() = runTest {
        p.wedding(Mode.GROOM)
        val r = p.registry
        r.saveCeremony("w", newId(), Ceremony("f", "w", Side.GROOM, "Feast")).ok()
        fun h(id: String, n: String, phone: String = "", seats: Int = 4) =
            Household(id, "w", Side.GROOM, 0, n, phone = phone, seats = seats)
        r.saveHousehold(
                "w",
                newId(),
                h("a", "Siddiqui", "+91 98100 22334"),
                listOf(Guest("g", "w", "a", "Farhan")),
                setOf("f"),
            )
            .ok()
        assertEquals(
            "the phone number is known already",
            "1",
            r.importHouseholds(
                    "w",
                    newId(),
                    listOf(h("b", "Farhan S", "9810022334"), h("c", "Bedi", "9810000000", 5)),
                    setOf("f"),
                )
                .ok(),
        )
        assertEquals(listOf(1, 2), p.dao.listHousehold("w").map { it.number }.sorted())
        assertNull("a diet is never guessed", p.dao.listGuest("w").single().diet)
        val i = p.dao.listInvite("w").first { it.householdId == "a" }.id
        r.answer("w", newId(), i, Rsvp.YES, 5).refused(Problem.TOO_LARGE)
        r.answer("w", newId(), i, Rsvp.YES, 3).ok()
        r.checkIn("w", newId(), i, 4).ok()
        r.checkIn("w", newId(), i, 1).refused(Problem.ALREADY_RECORDED, "4")
        r.save("w", newId(), SeatingTable("t", "w", "f", "Table 1", seats = 6)).ok()
        r.seat("w", newId(), i, "t").ok()
        val j = p.dao.listInvite("w").first { it.householdId == "c" }.id
        r.seat("w", newId(), j, "t").refused(Problem.MORE_THAN_AVAILABLE, "3")
        r.save("w", newId(), Hotel("o", "w", Side.GROOM, "Residency")).ok()
        r.save("w", newId(), Room("r", "w", "o", "304", capacity = 4)).ok()
        r.save("w", newId(), Stay("s", "w", "r", "a", 4, day, day.plusDays(2))).ok()
        r.save("w", newId(), Stay("u", "w", "r", "c", 1, day.plusDays(1), day.plusDays(3)))
            .refused(Problem.MORE_THAN_AVAILABLE, "0")
        r.save("w", newId(), Stay("u", "w", "r", "c", 4, day.plusDays(2), day.plusDays(3))).ok()
        val tip = RegisterLine("l", "w", Side.GROOM, "tips", "Valet", amount = 5_000.rupees)
        r.save("w", newId(), tip).ok()
        r.postLine(
                "w",
                "post",
                tip,
                NewExpense(Expense("te", "w", Side.GROOM, "Valet", 5_000.rupees, day, p.cat("other"))),
            )
            .ok()
        r.postLine(
                "w",
                newId(),
                tip,
                NewExpense(Expense("tf", "w", Side.GROOM, "Valet", 5_000.rupees, day, p.cat("other"))),
            )
            .refused(Problem.ALREADY_RECORDED)
        r.remove("w", newId(), p.dao.listRegisterLine("w").single()).refused(Problem.STILL_IN_USE)
        assertEquals(5_000.rupees, p.books().total.actual)
    }
}
