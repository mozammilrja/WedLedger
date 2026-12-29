package com.wedledger.core.inventory

import com.wedledger.core.common.Problem
import com.wedledger.core.model.*
import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class KitchenTest {
    private val day = LocalDate.of(2026, 12, 28)

    private fun kg(n: Long) = Qty(n * 1_000_000)

    private val ghee =
        GroceryItem(
            "ghee",
            "w",
            "Desi ghee",
            "देसी घी",
            groupKey = "dairy",
            dimension = Dimension.WEIGHT,
            lowStock = kg(20),
            refRate = 590.rupees,
            refUnit = MeasureUnit.KILOGRAM,
        )
    private val rice = GroceryItem("rice", "w", "Basmati rice", groupKey = "grain", dimension = Dimension.WEIGHT)

    private fun kitchen(r: KitchenRecords) =
        Kitchen(
            r.copy(
                items = r.items.ifEmpty { listOf(ghee, rice) },
                stores = listOf(Store("home", "w", "Home"), Store("venue", "w", "Venue")),
            ),
            Mode.GROOM,
            day,
        )

    private var n = 0

    private fun move(
        k: MoveKind,
        q: Qty,
        v: Money,
        item: String = "ghee",
        store: String = "home",
        line: String? = null,
        pair: String? = null,
        id: String = "m${++n}",
        batch: String = "",
        expiry: LocalDate? = null,
    ) = StockMove(id, "w", item, store, k, q, v, day, line, pair, batch = batch, expiry = expiry, at = n.toLong())

    private fun line(id: String, q: Qty, cost: Money, item: String = "ghee") =
        PurchaseLine(id, "w", "p", item, item, "12", MeasureUnit.TIN, 15_000_000, q, 8_850.rupees, cost, cost)

    private val invoice =
        Purchase("p", "w", Side.GROOM, "v", date = day, goods = 106_200.rupees, total = 106_200.rupees, expenseId = "e")

    @Test
    fun `buying receiving cooking and sending back`() {
        val l = line("l", kg(180), 106_200.rupees)
        val got = move(MoveKind.RECEIVED, kg(150), 88_500.rupees, line = "l")
        kitchen(KitchenRecords(purchases = listOf(invoice), lines = listOf(l), moves = listOf(got))).run {
            assertEquals(kg(30), state(l).pending)
            assertEquals(kg(150), line("ghee")!!.onHand)
            assertEquals("ordered goods aren't stock", kg(30), line("ghee")!!.pending)
            assertNull(StockRules.receive(kg(30), state(l), Dimension.WEIGHT))
            assertEquals(Problem.MORE_THAN_BOUGHT, StockRules.receive(kg(31), state(l), Dimension.WEIGHT)!!.problem)
            assertEquals(17_700.rupees, StockRules.receivedValue(kg(30), state(l), 88_500.rupees))
            assertTrue(isSound)
        }
        val out = move(MoveKind.CONSUMED, -kg(120), -70_800.rupees)
        val back = move(MoveKind.RETURNED_TO_SUPPLIER, -kg(15), -8_850.rupees, line = "l")
        val bad = move(MoveKind.WASTED, -kg(5), -2_950.rupees)
        kitchen(KitchenRecords(purchases = listOf(invoice), lines = listOf(l), moves = listOf(got, out, back, bad)))
            .run {
                line("ghee")!!.run {
                    assertEquals(kg(10), onHand)
                    assertEquals(5_900.rupees, value)
                    assertEquals(kg(120), consumed)
                    assertEquals(kg(15), returned)
                    assertEquals(kg(5), lost)
                    assertTrue(isLow)
                }
                assertEquals(70_800.rupees, consumedValue)
                assertEquals(2_950.rupees, wastedValue)
                assertEquals(8_850.rupees, sentBackValue)
                assertEquals(5_900.rupees, stockValue)
                assertTrue(isSound)
                assertEquals(
                    Problem.MORE_THAN_AVAILABLE,
                    StockRules.out(kg(11), stock("ghee", "home"), Dimension.WEIGHT)!!.problem,
                )
                assertEquals(
                    Problem.MORE_THAN_AVAILABLE,
                    StockRules.out(kg(8), stock("ghee", "home"), Dimension.WEIGHT, reservedElsewhere = kg(4))!!.problem,
                )
                assertEquals(
                    Problem.MORE_THAN_RECEIVED,
                    StockRules.sendBack(kg(136), state(l), stock("ghee", "home"), Dimension.WEIGHT)!!.problem,
                )
                assertEquals(
                    Problem.MORE_THAN_AVAILABLE,
                    StockRules.sendBack(kg(11), state(l), stock("ghee", "home"), Dimension.WEIGHT)!!.problem,
                )
            }
    }

    @Test
    fun `moving goods between stores buys nothing`() {
        val a = move(MoveKind.OPENING, kg(100), 9_000.rupees)
        val o = move(MoveKind.TRANSFER_OUT, -kg(40), -3_600.rupees, id = "x", pair = "y")
        val i = move(MoveKind.TRANSFER_IN, kg(40), 3_600.rupees, store = "venue", id = "y", pair = "x")
        kitchen(KitchenRecords(moves = listOf(a, o, i))).run {
            assertEquals(kg(100), stock("ghee").quantity)
            assertEquals(9_000.rupees, stockValue)
            assertEquals(3_600.rupees, valueIn("venue"))
            assertEquals(Money.ZERO, consumedValue)
            assertTrue(purchases.isEmpty())
            assertTrue(isSound)
        }
        assertFalse("half a transfer is noticed", kitchen(KitchenRecords(moves = listOf(a, o))).isSound)
        assertFalse(
            "negative stock is noticed",
            kitchen(KitchenRecords(moves = listOf(move(MoveKind.CONSUMED, -kg(1), Money(-5))))).isSound,
        )
    }

    @Test
    fun `costs on an invoice are spread without losing a paisa`() {
        val total = StockRules.invoiceTotal(64_800.rupees, Money.ZERO, 3_240.rupees, Money.ZERO, Money.ZERO)
        assertEquals(68_040.rupees, total)
        val r = Random(1)
        repeat(5_000) {
            val lines = List(r.nextInt(1, 20)) { Money(r.nextLong(0, 9_999_999)) }
            val t = Money(r.nextLong(1, 99_999_999))
            assertEquals(t, StockRules.landed(lines, t).total())
        }
    }

    @Test
    fun `random stock never goes below zero and never loses value`() {
        val r = Random(9)
        repeat(400) { round ->
            val moves = ArrayList<StockMove>()
            fun at(s: String) = moves.filter { it.storeId == s }.fold(StockAt(), StockAt::plus)
            var refused = 0
            repeat(60) {
                val s = if (r.nextBoolean()) "home" else "venue"
                val q = Qty(r.nextLong(1, 90_000_000))
                val here = at(s)
                when (val k = MoveKind.entries[r.nextInt(MoveKind.entries.size)]) {
                    MoveKind.OPENING,
                    MoveKind.RECEIVED -> moves += move(k, q, Money(r.nextLong(1, 9_999_999)), store = s)
                    MoveKind.CONSUMED,
                    MoveKind.WASTED,
                    MoveKind.DAMAGED,
                    MoveKind.GIVEN_AWAY,
                    MoveKind.RETURNED_TO_SUPPLIER -> {
                        val take = if (r.nextInt(4) == 0) here.quantity else q
                        if (StockRules.out(take, here, Dimension.WEIGHT) == null)
                            moves += move(k, -take, -StockRules.valueOut(take, here), store = s)
                        else refused++
                    }
                    MoveKind.TRANSFER_OUT ->
                        if (StockRules.out(q, here, Dimension.WEIGHT) == null) {
                            val v = StockRules.valueOut(q, here)
                            val a = "o${++n}"
                            val b = "i$n"
                            moves += move(k, -q, -v, store = s, id = a, pair = b)
                            moves +=
                                move(
                                    MoveKind.TRANSFER_IN,
                                    q,
                                    v,
                                    store = if (s == "home") "venue" else "home",
                                    id = b,
                                    pair = a,
                                )
                        } else refused++
                    else -> Unit
                }
            }
            kitchen(KitchenRecords(moves = moves)).let {
                assertTrue("round $round", it.isSound)
                assertEquals(at("home").value + at("venue").value, it.stockValue)
            }
        }
    }

    @Test
    fun `a list from the cook is a plan and unknown prices stay unknown`() {
        val a = Need("1", "w", Side.GROOM, "ghee", "Ghee", kg(180))
        val b = Need("2", "w", Side.GROOM, "rice", "Rice", kg(60))
        val c = Need("3", "w", Side.BRIDE, "ghee", "Ghee", kg(999))
        val d = Need("4", "w", Side.GROOM, "ghee", "2 tins", null)
        kitchen(KitchenRecords(needs = listOf(a, b, c, d))).run {
            assertEquals(106_200.rupees, estimated)
            assertEquals(2, withoutEstimate)
            assertEquals(kg(180), line("ghee")!!.needed)
            assertEquals(kg(180), line("ghee")!!.toBuy)
            assertEquals(Qty.ZERO, line("ghee")!!.onHand)
            assertTrue(purchases.isEmpty())
        }
    }

    @Test
    fun `recipes scale with the guests and the cook has the last word`() {
        val dish = Dish("d", "w", null, "Dal", adults = 300, children = 100, bufferBp = 1000)
        val urad = RecipeLine("r", "w", "d", "rice", Qty(5_000_000), 100)
        val fat = RecipeLine("f", "w", "d", "ghee", kg(1), 100, cookSays = kg(22))
        val more = Dish("e", "w", null, "Pulao", adults = 100)
        val again = RecipeLine("g", "w", "e", "rice", kg(12), 100)
        kitchen(KitchenRecords(dishes = listOf(dish, more), recipes = listOf(urad, fat, again))).run {
            assertEquals(385, plates(dish))
            assertEquals(Qty(19_250_000), quantity(dish, urad))
            assertEquals(kg(22), quantity(dish, fat))
            assertEquals(Qty(31_250_000), consolidated().getValue(rice))
        }
    }

    @Test
    fun `wages by day half day hour and overtime`() {
        val helpers =
            Worker("h", "w", Side.GROOM, "Helpers", headcount = 6, rate = 900.rupees, overtimeRate = 150.rupees)
        val days = List(3) { Attendance("a$it", "w", "h", day.plusDays(it.toLong()), Mark.FULL, present = 6) }
        assertEquals("the design's 6 helpers for 3 days", 16_200.rupees, Wages.earned(helpers, days))
        assertEquals(
            16_200.rupees + 2_700.rupees + 1_350.rupees,
            Wages.earned(
                helpers,
                days + Attendance("x", "w", "h", day.plusDays(5), Mark.HALF, present = 6, overtimeMinutes = 90),
            ),
        )
        assertEquals(
            Money.ZERO,
            Wages.day(helpers, Attendance("z", "w", "h", day, Mark.ABSENT, 6, overtimeMinutes = 60)),
        )
        assertEquals(
            675.rupees,
            Wages.day(
                Worker("o", "w", Side.GROOM, "O", basis = PayBasis.HOURLY, rate = 150.rupees),
                Attendance("o", "w", "o", day, Mark.HOURS, minutes = 270),
            ),
        )
        val halwai = Worker("c", "w", Side.GROOM, "Halwai", basis = PayBasis.FIXED, rate = 45_000.rupees)
        assertEquals("a fixed price is earned once", 45_000.rupees, Wages.earned(halwai, days))
        val all =
            Contract(
                "k",
                "w",
                Side.GROOM,
                "v",
                ContractKind.LABOUR,
                "Halwai with team",
                agreed = 65_000.rupees,
                status = ContractStatus.SIGNED,
                includesHelpers = true,
            )
        kitchen(
                KitchenRecords(
                    workers = listOf(helpers.copy(contractId = "k")),
                    attendance = days,
                    contracts = listOf(all),
                )
            )
            .byWorker
            .single()
            .run {
                assertTrue(included)
                assertEquals("helpers in the cook's price earn nothing on top", Money.ZERO, earned)
            }
        assertEquals(
            16_200.rupees,
            kitchen(
                    KitchenRecords(
                        workers = listOf(helpers.copy(contractId = "k")),
                        attendance = days,
                        contracts = listOf(all.copy(includesHelpers = false)),
                    )
                )
                .wagesEarned,
        )
    }

    @Test
    fun `what expires first is used first`() {
        val a = move(MoveKind.RECEIVED, kg(10), 10.rupees, batch = "A", expiry = day.plusDays(9))
        val b = move(MoveKind.RECEIVED, kg(10), 10.rupees, batch = "B", expiry = day.plusDays(2))
        val o = move(MoveKind.CONSUMED, -kg(12), -12.rupees)
        kitchen(KitchenRecords(moves = listOf(a, b, o))).run {
            assertEquals(listOf(Batch("A", day.plusDays(9), kg(8))), batches("ghee"))
            assertTrue(expiring(3).isEmpty())
            assertEquals(1, expiring(9).size)
        }
        kitchen(KitchenRecords(moves = listOf(a, b, o.copy(quantity = -kg(4), batch = "A")))).run {
            assertEquals(kg(6), batches("ghee").first { it.batch == "A" }.quantity)
            assertEquals(kg(10), batches("ghee").first { it.batch == "B" }.quantity)
        }
    }
}
