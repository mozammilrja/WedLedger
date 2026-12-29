package com.wedledger.feature.calculators

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.wedledger.core.data.Catalogue
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.finance.Calc
import com.wedledger.core.finance.JewelMath
import com.wedledger.core.finance.LoanMath
import com.wedledger.core.finance.times
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import com.wedledger.feature.calculators.Kind.*
import java.math.BigDecimal
import java.time.temporal.ChronoUnit

fun Screens.calculators() {
    screen(Scr.S236) { a ->
        when (a) {
            "x:gst" -> Gst(a)
            "x:discount" -> Discount(a)
            "x:settle" -> Settle(a)
            "x:split" -> SplitCosts(a)
            "x:fuel" -> FuelCost(a)
            "x:gifts" -> GiftBudget(a)
            else -> Hub(a)
        }
    }
    screen(Scr.S237) { PerGuest(it) }
    screen(Scr.S238) { Plate(it) }
    screen(Scr.S239) { Food(it) }
    screen(Scr.S240) { Grocery(it) }
    screen(Scr.S241) { Metal(it) }
    screen(Scr.S242) { JewelTax(it) }
    screen(Scr.S243) { Venue(it) }
    screen(Scr.S244) { Drinks(it) }
    screen(Scr.S245) { Tent(it) }
    screen(Scr.S246) { Flowers(it) }
    screen(Scr.S247) { Photos(it) }
    screen(Scr.S248) { Cards(it) }
    screen(Scr.S249) { Favours(it) }
    screen(Scr.S250) { Fleet(it) }
    screen(Scr.S251) { Hotel(it) }
    screen(Scr.S252) { Reserve(it) }
    screen(Scr.S253) { Rise(it) }
    screen(Scr.S254) { Loan(it) }
    screen(Scr.S255) { Saving(it) }
}

private fun Books?.guests() = this?.wedding?.guestsExpected?.toString().orEmpty()

private fun Books.spent(vararg keys: String): Money =
    keys.toList().sumMoney { k ->
        categoryLine(Catalogue.categoryId(wedding.id, k))?.let { it.sum.actual + it.committed } ?: Money.ZERO
    }

private fun Money.text() = if (isPositive) Form.text(this) else ""

/** How much of the whole a part is. */
private fun Money.of(whole: Money) = basisPointsOf(whole)?.let { share(it) }.orEmpty()

private fun number(x: BigDecimal) =
    x.setScale(if (x.abs() < BigDecimal(100)) 1 else 0, java.math.RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .let { if (it.scale() < 0) it.setScale(0) else it }
        .toPlainString()

/** The budget calculator is the way in to all the others, and to what was kept. */
@Composable
private fun Hub(arg: String?) {
    val go = LocalGo.current
    val b = books()
    val m = model()
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val p = plans()
    val line = arg?.takeIf { it.startsWith("d:") }?.let { p?.line(it.drop(2)) }
    if (line != null && line.tool() != Tool.BUDGET)
        return when (line.tool()) {
            Tool.GST -> Gst(arg)
            Tool.DISCOUNT -> Discount(arg)
            Tool.SETTLE -> Settle(arg)
            Tool.SPLIT -> SplitCosts(arg)
            Tool.FUEL -> FuelCost(arg)
            else -> GiftBudget(arg)
        }
    var use by rememberSaveable { mutableStateOf<Long?>(null) }
    val asks =
        listOf(
            Ask("guests", R.string.guests, COUNT),
            Ask("food", R.string.food_per_guest, MONEY),
            Ask("venue", R.string.venue_and_decoration, MONEY),
            Ask("stay", R.string.stay_and_transport, MONEY),
            Ask("wear", R.string.clothing_and_jewellery, MONEY),
            Ask("photo", R.string.photos_and_music, MONEY),
            Ask("rest", R.string.everything_else, MONEY),
            Ask("buffer", R.string.buffer, PERCENT, "10"),
        )
    Calculator(
        Tool.BUDGET,
        asks,
        arg,
        mapOf("guests" to b.guests()),
        label = t(R.string.projected_total_budget),
        action = { r ->
            if (b != null && r.amount?.isPositive == true)
                MainButton(
                    t(R.string.use_as_wedding_budget),
                    { use = r.amount.paise },
                    icon = Sym.Savings,
                    kind = com.wedledger.core.designsystem.Kind.QUIET,
                )
        },
        more = { _, _ ->
            val kept = p?.list(SAVED).orEmpty().sortedByDescending { it.updatedAt }
            if (kept.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.kept_calculations)) }
                rows(kept, { it.id }) { x ->
                    val (s, a) = x.at()
                    Line(
                        x.title,
                        t(x.tool().title),
                        plainSub = true,
                        value = x.measure,
                        onClick = { go(s, a) },
                        trailing = {
                            RoundButton(
                                Sym.Delete,
                                t(R.string.delete),
                                { m.send { w, op -> m.registry.remove(w, op, x) } },
                                edge = false,
                            )
                        },
                    )
                }
            }
            block(gap = 8) { SectionTitle(t(R.string.all_calculators)) }
            rows(Tool.entries.filter { it != Tool.BUDGET }, { it.name }) { x ->
                Line(t(x.title), icon = x.icon, iconTone = Tone.SOFT, arrow = true, onClick = { go(x.scr, x.arg) })
            }
        },
    ) { w ->
        val food = money("food") * count("guests")
        val parts =
            listOf(
                R.string.food to food,
                R.string.venue_and_decoration to money("venue"),
                R.string.stay_and_transport to money("stay"),
                R.string.clothing_and_jewellery to money("wear"),
                R.string.photos_and_music to money("photo"),
                R.string.everything_else to money("rest"),
            )
        val x = Calc.budget(parts.map { it.second }, bp("buffer"))
        Answer(
            rs(x.total),
            w(R.string.budget_calc_note, pct(bp("buffer"))),
            parts.filter { it.second.isPositive }.map { (n, v) -> Out(w(n), rs(v), v.of(x.total)) } +
                Out(w(R.string.buffer), rs(x.buffer), x.buffer.of(x.total)),
            x.total,
        )
    }
    use?.let { v ->
        Ask(
            t(R.string.use_as_wedding_budget),
            t(R.string.use_budget_note, rs(Money(v)), rs(b?.budget)),
            t(R.string.confirm),
            {
                m.send(null, { shell.say(saved) }) { w, op -> m.ledger.setBudget(w, op, Money(v), b?.wedding?.reserve) }
            },
            { use = null },
        )
    }
}

@Composable
private fun PerGuest(arg: String?) {
    val b = books()
    val grows = b?.spent("catering", "stay", "transport", "gifts", "invites") ?: Money.ZERO
    val all = b?.let { it.total.actual + it.committed } ?: Money.ZERO
    Calculator(
        Tool.PER_GUEST,
        listOf(
            Ask("grow", R.string.costs_that_grow, MONEY),
            Ask("fixed", R.string.fixed_costs, MONEY),
            Ask("guests", R.string.guests, COUNT),
            Ask("more", R.string.more_guests, COUNT, "25"),
        ),
        arg,
        mapOf("grow" to grows.text(), "fixed" to (all - grows).text(), "guests" to b.guests()),
        t(R.string.per_guest_hint),
        t(R.string.true_cost_per_guest),
    ) { w ->
        val x = Calc.perGuest(money("grow"), money("fixed"), count("guests"), count("more"))
        Answer(
            x.each?.let { about(it) } ?: "—",
            if (x.each == null) w(R.string.enter_guests)
            else w(R.string.more_guests_add, count("more").toInt(), rs(x.more)),
            listOfNotNull(
                x.growing?.let { Out(w(R.string.costs_that_grow), about(it), w(R.string.per_guest)) },
                x.fixedEach?.let { Out(w(R.string.fixed_costs), about(it), w(R.string.per_guest)) },
            ),
            x.each,
        )
    }
}

@Composable
private fun Plate(arg: String?) {
    val b = books()
    Calculator(
        Tool.PLATE,
        listOf(
            Ask("base", R.string.price_per_plate, MONEY),
            Ask("live", R.string.live_counters_per_plate, MONEY),
            Ask("service", R.string.service_charge, PERCENT, "0"),
            Ask("gst", R.string.gst, PERCENT, "5"),
            Ask("n", R.string.plates, COUNT),
        ),
        arg,
        mapOf("n" to b.guests()),
        t(R.string.gst_rates_change),
        t(R.string.all_in_plate_price),
    ) { w ->
        val x = Calc.plate(money("base"), money("live"), bp("service"), bp("gst"), count("n"))
        Answer(
            rs(x.each.total),
            w(R.string.plates_come_to, count("n").toInt(), rs(x.total)),
            listOf(
                Out(w(R.string.price_per_plate), rs(money("base"))),
                Out(w(R.string.live_counters_per_plate), rs(money("live"))),
                Out(w(R.string.service_charge), rs(x.each.net - money("base") - money("live"))),
                Out("GST " + pct(bp("gst")), rs(x.each.tax)),
                Out(w(R.string.together), rs(x.total)),
            ),
            x.total,
        )
    }
}

@Composable
private fun Food(arg: String?) {
    val b = books()
    val go = LocalGo.current
    Calculator(
        Tool.FOOD,
        listOf(
            Ask("n", R.string.guests, COUNT),
            Ask("more", R.string.reserve, PERCENT, "10"),
            Ask("rice", R.string.rice_dish, NUMBER, "150", "g"),
            Ask("dal", R.string.dal_and_gravy, NUMBER, "240", "ml"),
            Ask("roti", R.string.rotis, NUMBER, "2.5"),
            Ask("snack", R.string.starters, NUMBER, "5"),
            Ask("sweet", R.string.sweets, NUMBER, "2"),
            Ask("water", R.string.drinking_water, NUMBER, "1.5", "L"),
        ),
        arg,
        mapOf("n" to b.guests()),
        t(R.string.food_hint),
        action = {
            MainButton(
                t(R.string.raw_ingredients),
                { go(Scr.G10) },
                icon = Sym.ShoppingBasket,
                kind = com.wedledger.core.designsystem.Kind.QUIET,
            )
        },
    ) { w ->
        val n = Calc.portions(count("n"), bp("more"))
        fun all(k: String) = number(k).multiply(BigDecimal(n))
        fun pieces(k: String) = Format.group(all(k).setScale(0, java.math.RoundingMode.CEILING).longValueExact())
        Answer(
            Format.group(n),
            w(R.string.portions_note, count("n").toInt(), pct(bp("more"))),
            listOf(
                Out(w(R.string.rice_dish), number(all("rice").movePointLeft(3)) + " kg"),
                Out(w(R.string.dal_and_gravy), number(all("dal").movePointLeft(3)) + " L"),
                Out(w(R.string.rotis), pieces("roti")),
                Out(w(R.string.starters), pieces("snack")),
                Out(w(R.string.sweets), pieces("sweet")),
                Out(w(R.string.drinking_water), number(all("water")) + " L"),
            ),
            unit = w(R.string.portions),
        )
    }
}

@Composable
private fun Grocery(arg: String?) {
    val b = books()
    val k = kitchen()
    val go = LocalGo.current
    fun rate(vararg s: String) =
        s.mapNotNull {
                k?.item("${b?.wedding?.id}:i:$it")
                    ?.takeIf { i -> i.refUnit == MeasureUnit.KILOGRAM || i.refUnit == MeasureUnit.LITRE }
                    ?.refRate
            }
            .firstOrNull()
            ?.let { Form.text(it) }
            .orEmpty()
    val kinds =
        listOf(
            Triple("grain", R.string.grain_and_pulses, "200"),
            Triple("oil", R.string.oil_and_ghee, "55"),
            Triple("dairy", R.string.dairy_and_paneer, "180"),
            Triple("veg", R.string.vegetables, "250"),
            Triple("dry", R.string.dry_fruit_and_spices, "25"),
            Triple("sugar", R.string.sugar_and_sweets, "60"),
        )
    Calculator(
        Tool.GROCERY,
        listOf(Ask("n", R.string.guests, COUNT), Ask("more", R.string.reserve, PERCENT, "10")) +
            kinds.flatMap { (x, n, g) -> listOf(Ask(x, n, NUMBER, g, "g"), Ask("p$x", R.string.price_per_kg, MONEY)) },
        arg,
        mapOf(
            "n" to b.guests(),
            "pgrain" to rate("basmatirice", "wheatflour"),
            "poil" to rate("desighee", "refinedoil"),
            "pdairy" to rate("paneer"),
            "pveg" to rate("potatoes", "onions"),
            "pdry" to rate("cashewnuts"),
            "psugar" to rate("sugar"),
        ),
        t(R.string.grocery_hint),
        t(R.string.estimated_grocery_cost),
        {
            MainButton(
                t(R.string.exact_items),
                { go(Scr.G10) },
                icon = Sym.Checklist,
                kind = com.wedledger.core.designsystem.Kind.QUIET,
            )
        },
    ) { w ->
        val n = Calc.portions(count("n"), bp("more"))
        val l = kinds.map { (x, name, _) ->
            val kg = number(x).multiply(BigDecimal(n)).movePointLeft(3)
            Triple(name, kg, money("p$x") * kg)
        }
        val sum = l.sumMoney { it.third }
        val open = kinds.count { (x, _, _) -> money("p$x").isZero }
        Answer(
            rs(sum),
            w(R.string.for_portions, n.toInt()) + if (open > 0) " · " + w(R.string.without_price_n, open) else "",
            l.map { (name, kg, v) -> Out(w(name), number(kg) + " kg" + if (v.isPositive) " · " + rs(v) else "") },
            sum,
        )
    }
}

@Composable
private fun Metal(arg: String?) {
    val x = things()
    val silver = arg == "silver"
    val kept = arg?.startsWith("d:") == true
    val r =
        if (silver)
            x?.rate(com.wedledger.core.model.Metal.SILVER, 999) ?: x?.rate(com.wedledger.core.model.Metal.SILVER, 925)
        else x?.rate(com.wedledger.core.model.Metal.GOLD, 916)
    val go = LocalGo.current
    if (x == null) return Loading(Scr.S241)
    val b = books()
    Calculator(
        if (silver || (kept && plans()?.line(arg.drop(2))?.extra == Tool.SILVER.name)) Tool.SILVER else Tool.GOLD,
        listOf(
            Ask("g", R.string.weight_in_grams, NUMBER, after = "g"),
            Ask("rate", R.string.rate_per_gram, MONEY),
            Ask(
                "mode",
                R.string.making_charge,
                CHOICE,
                MakingMode.PERCENT.name,
                options =
                    listOf(
                        MakingMode.PERCENT.name to R.string.percent_of_metal,
                        MakingMode.PER_GRAM.name to R.string.per_gram,
                        MakingMode.FLAT.name to R.string.flat,
                    ),
            ),
            Ask("making", R.string.making, NUMBER),
            Ask("waste", R.string.wastage, PERCENT, "0"),
            Ask("stones", R.string.stones, MONEY),
            Ask("gst", R.string.gst, PERCENT, "3"),
        ),
        arg,
        mapOf("rate" to r?.perGram?.text().orEmpty()),
        if (r != null) t(R.string.rate_from, day(r.date)) else t(R.string.metal_rates_note),
        action = {
            MainButton(
                t(R.string.todays_rates),
                { go(Scr.S170) },
                icon = Sym.Monitoring,
                kind = com.wedledger.core.designsystem.Kind.QUIET,
            )
        },
    ) { w ->
        val mg =
            JewelMath.milligrams(number("g"))
                ?: run {
                    wrong += "g"
                    0L
                }
        val mode = MakingMode.entries.find { it.name == choice("mode") } ?: MakingMode.PERCENT
        val p =
            JewelMath.price(
                mg,
                money("rate"),
                mode,
                number("making").movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact(),
                bp("waste"),
                money("stones"),
                taxBp = bp("gst"),
            )
        Answer(
            rs(p.total),
            w(R.string.metal_calc_note, number(number("g")), rs(money("rate"))),
            listOf(
                Out(w(R.string.metal_value), rs(p.metal)),
                Out(w(R.string.making), rs(p.making)),
                Out(w(R.string.wastage), rs(p.wastage)),
                Out(w(R.string.stones), rs(p.stones)),
                Out("GST " + pct(bp("gst")), rs(p.tax)),
            ),
            p.total,
        )
    }
}

@Composable
private fun JewelTax(arg: String?) =
    Calculator(
        Tool.JEWEL_TAX,
        listOf(
            Ask("net", R.string.taxable_amount, MONEY),
            Ask("gst", R.string.gst, PERCENT, "3"),
            Ask("n", R.string.pieces, COUNT, "1"),
            Ask("fee", R.string.hallmark_per_piece, MONEY, "45"),
            Ask("feetax", R.string.gst_on_the_fee, PERCENT, "18"),
        ),
        arg,
        hint = t(R.string.gst_rates_change),
        label = t(R.string.final_tax_inclusive_jewellery_bill),
    ) { w ->
        val a = Calc.addTax(money("net"), bp("gst"))
        val h = Calc.addTax(money("fee") * count("n"), bp("feetax"))
        Answer(
            rs(a.total + h.total),
            w(R.string.jewel_tax_note, pct(bp("gst")), count("n").toInt()),
            listOf(
                Out(w(R.string.taxable_amount), rs(a.net)),
                Out("CGST " + pct(bp("gst") / 2), rs(a.central)),
                Out("SGST " + pct(bp("gst") - bp("gst") / 2), rs(a.state)),
                Out(w(R.string.hallmark_fee), rs(h.total), w(R.string.with_gst, pct(bp("feetax")))),
            ),
            a.total + h.total,
        )
    }

@Composable
private fun Venue(arg: String?) =
    Calculator(
        Tool.VENUE,
        listOf(
            Ask("rent", R.string.rent_per_day, MONEY),
            Ask("days", R.string.days, COUNT, "1"),
            Ask("royalty", R.string.outside_vendor_fee, MONEY),
            Ask("cork", R.string.corkage, MONEY),
            Ask("power", R.string.power_and_cleaning, MONEY),
            Ask("gst", R.string.gst, PERCENT, "18"),
        ),
        arg,
        hint = t(R.string.venue_hint),
        label = t(R.string.venue_total),
    ) { w ->
        val x =
            Calc.costs(
                bp("gst"),
                listOf(money("rent") * count("days"), money("royalty"), money("cork"), money("power")),
            )
        Answer(
            rs(x.total),
            w(R.string.for_days, count("days").toInt()),
            listOf(
                Out(w(R.string.rent), rs(x.parts[0])),
                Out(w(R.string.outside_vendor_fee), rs(x.parts[1])),
                Out(w(R.string.corkage), rs(x.parts[2])),
                Out(w(R.string.power_and_cleaning), rs(x.parts[3])),
                Out("GST " + pct(bp("gst")), rs(x.tax)),
            ),
            x.total,
        )
    }

@Composable
private fun Drinks(arg: String?) {
    val b = books()
    Calculator(
        Tool.DRINKS,
        listOf(
            Ask("n", R.string.guests, COUNT),
            Ask("each", R.string.cold_drinks_each, NUMBER, "2.5"),
            Ask("ml", R.string.glass_size, COUNT, "200", "ml"),
            Ask("p", R.string.price_per_glass, MONEY),
            Ask("hot", R.string.tea_and_coffee_each, NUMBER, "1"),
            Ask("ph", R.string.price_per_cup, MONEY),
            Ask("bar", R.string.licence_and_corkage, MONEY),
        ),
        arg,
        mapOf("n" to b.guests()),
        t(R.string.drinks_hint),
        t(R.string.beverage_plan),
    ) { w ->
        val c = Calc.drinks(count("n"), number("each"), count("ml"), money("p"))
        val h = Calc.drinks(count("n"), number("hot"), 150, money("ph"))
        val sum = c.cost + h.cost + money("bar")
        Answer(
            rs(sum),
            w(R.string.glasses_and_litres, c.cups.toInt(), number(c.litres)),
            listOf(
                Out(w(R.string.cold_drinks), "${Format.group(c.cups)} · ${rs(c.cost)}"),
                Out(w(R.string.tea_and_coffee), "${Format.group(h.cups)} · ${rs(h.cost)}"),
                Out(w(R.string.licence_and_corkage), rs(money("bar"))),
            ),
            sum,
        )
    }
}

@Composable
private fun Tent(arg: String?) =
    Calculator(
        Tool.TENT,
        listOf(
            Ask("area", R.string.area_sq_ft, COUNT, after = "sq ft"),
            Ask("pa", R.string.price_per_sq_ft, MONEY),
            Ask("lamps", R.string.lights, COUNT),
            Ask("pl", R.string.price_each, MONEY),
            Ask("dg", R.string.generator_hire, MONEY),
            Ask("h", R.string.running_hours, NUMBER, after = "h"),
            Ask("lph", R.string.diesel_per_hour, NUMBER, "15", "L"),
            Ask("pd", R.string.diesel_price, MONEY),
        ),
        arg,
        hint = t(R.string.tent_hint),
        label = t(R.string.tent_and_power),
    ) { w ->
        val fuel = Calc.diesel(number("h"), number("lph"), money("pd"))
        val x = listOf(money("pa") * count("area"), money("pl") * count("lamps"), money("dg"), fuel)
        Answer(
            rs(x.total()),
            w(R.string.litres_of_diesel, number(number("h").multiply(number("lph")))),
            listOf(
                Out(w(R.string.tent_and_carpet), rs(x[0])),
                Out(w(R.string.lights), rs(x[1])),
                Out(w(R.string.generator_hire), rs(x[2])),
                Out(w(R.string.diesel), rs(x[3])),
            ),
            x.total(),
        )
    }

@Composable
private fun Flowers(arg: String?) =
    Calculator(
        Tool.FLOWERS,
        listOf(
            Ask("stage", R.string.stage_per_ceremony, MONEY),
            Ask("n", R.string.ceremonies, COUNT, "1"),
            Ask("gate", R.string.entrance_and_path, MONEY),
            Ask("tables", R.string.tables, COUNT),
            Ask("pt", R.string.price_per_table, MONEY),
            Ask("gst", R.string.gst, PERCENT, "0"),
        ),
        arg,
        label = t(R.string.floral_and_stage_styling_estimate),
        hint = t(R.string.flowers_hint),
    ) { w ->
        val x = Calc.costs(bp("gst"), listOf(money("stage") * count("n"), money("gate"), money("pt") * count("tables")))
        Answer(
            rs(x.total),
            w(R.string.for_ceremonies, count("n").toInt()),
            listOf(
                Out(w(R.string.stage_and_canopy), rs(x.parts[0])),
                Out(w(R.string.entrance_and_path), rs(x.parts[1])),
                Out(w(R.string.table_flowers), rs(x.parts[2])),
                Out("GST " + pct(bp("gst")), rs(x.tax)),
            ),
            x.total,
        )
    }

@Composable
private fun Photos(arg: String?) =
    Calculator(
        Tool.PHOTO,
        listOf(
            Ask("days", R.string.days, COUNT, "2"),
            Ask("still", R.string.photos_per_day, MONEY),
            Ask("film", R.string.film_per_day, MONEY),
            Ask("drone", R.string.drone_and_extras, MONEY),
            Ask("albums", R.string.albums, COUNT),
            Ask("pa", R.string.price_per_album, MONEY),
            Ask("off", R.string.discount, PERCENT, "0"),
            Ask("gst", R.string.gst, PERCENT, "0"),
        ),
        arg,
        label = t(R.string.photo_and_film_package),
    ) { w ->
        val x =
            listOf(
                money("still") * count("days"),
                money("film") * count("days"),
                money("drone"),
                money("pa") * count("albums"),
            )
        val d = Calc.discount(x.total(), bp("off"), Money.ZERO, bp("gst"))
        Answer(
            rs(d.taxed.total),
            w(R.string.for_days, count("days").toInt()),
            listOf(
                Out(w(R.string.photos), rs(x[0])),
                Out(w(R.string.film), rs(x[1])),
                Out(w(R.string.drone_and_extras), rs(x[2])),
                Out(w(R.string.albums), rs(x[3])),
                Out(w(R.string.discount), rs(-d.less), tone = Tone.GOOD),
                Out("GST " + pct(bp("gst")), rs(d.taxed.tax)),
            ),
            d.taxed.total,
        )
    }

@Composable
private fun Cards(arg: String?) {
    val g = guests()
    Calculator(
        Tool.CARDS,
        listOf(
            Ask("n", R.string.families, COUNT),
            Ask("more", R.string.spare_cards, PERCENT, "5"),
            Ask("p", R.string.price_per_card, MONEY),
            Ask("post", R.string.sent_by_post, COUNT),
            Ask("pp", R.string.postage_each, MONEY),
            Ask("web", R.string.digital_card_design, MONEY),
        ),
        arg,
        mapOf(
            "n" to (g?.households?.size?.takeIf { it > 0 }?.toString().orEmpty()),
            "post" to (g?.outstation?.size?.takeIf { it > 0 }?.toString().orEmpty()),
        ),
        label = t(R.string.invitation_budget),
    ) { w ->
        val cards = Calc.portions(count("n"), bp("more"))
        val x = listOf(money("p") * cards, money("pp") * count("post"), money("web"))
        Answer(
            rs(x.total()),
            w(R.string.cards_and_each, cards.toInt(), x.total().per(count("n"))?.let { rs(it) } ?: "—"),
            listOf(
                Out(w(R.string.printed_cards), rs(x[0]), "$cards × " + rs(money("p"))),
                Out(w(R.string.postage), rs(x[1])),
                Out(w(R.string.digital_card_design), rs(x[2])),
            ),
            x.total(),
        )
    }
}

@Composable
private fun Favours(arg: String?) {
    val g = guests()
    Calculator(
        Tool.FAVOURS,
        listOf(
            Ask("n", R.string.families, COUNT),
            Ask("more", R.string.reserve, PERCENT, "5"),
            Ask("kg", R.string.sweets_per_box, NUMBER, "1", "kg"),
            Ask("p", R.string.sweets_price_per_kg, MONEY),
            Ask("gift", R.string.keepsake_each, MONEY),
            Ask("box", R.string.box_each, MONEY),
        ),
        arg,
        mapOf("n" to (g?.households?.size?.takeIf { it > 0 }?.toString().orEmpty())),
        label = t(R.string.return_gift_estimate),
    ) { w ->
        val n = Calc.portions(count("n"), bp("more"))
        val kg = number("kg").multiply(BigDecimal(n))
        val x = listOf(money("p") * kg, money("gift") * n, money("box") * n)
        Answer(
            rs(x.total()),
            w(R.string.boxes_each, n.toInt(), x.total().per(n)?.let { rs(it) } ?: "—"),
            listOf(
                Out(w(R.string.sweets), rs(x[0]), number(kg) + " kg"),
                Out(w(R.string.keepsakes), rs(x[1])),
                Out(w(R.string.boxes), rs(x[2])),
            ),
            x.total(),
        )
    }
}

@Composable
private fun Fleet(arg: String?) =
    Calculator(
        Tool.FLEET,
        listOf(
            Ask("days", R.string.days, COUNT, "2"),
            Ask("cars", R.string.cars, COUNT),
            Ask("pc", R.string.price_per_car_and_day, MONEY),
            Ask("buses", R.string.buses, COUNT),
            Ask("pb", R.string.price_per_bus_and_day, MONEY),
            Ask("km", R.string.extra_km, COUNT, after = "km"),
            Ask("pk", R.string.price_per_km, MONEY),
            Ask("toll", R.string.tolls_and_parking, MONEY),
            Ask("night", R.string.driver_per_night, MONEY),
        ),
        arg,
        label = t(R.string.fleet_estimate),
        hint = t(R.string.fleet_hint),
    ) { w ->
        val drivers = count("cars") + count("buses")
        val x =
            listOf(
                money("pc") * count("cars") * count("days"),
                money("pb") * count("buses") * count("days"),
                money("pk") * count("km"),
                money("toll"),
                money("night") * drivers * count("days"),
            )
        Answer(
            rs(x.total()),
            w(R.string.vehicles_and_days, drivers.toInt(), count("days").toInt()),
            listOf(
                Out(w(R.string.cars), rs(x[0])),
                Out(w(R.string.buses), rs(x[1])),
                Out(w(R.string.extra_km), rs(x[2])),
                Out(w(R.string.tolls_and_parking), rs(x[3])),
                Out(w(R.string.driver_allowance), rs(x[4])),
            ),
            x.total(),
        )
    }

@Composable
private fun Hotel(arg: String?) {
    val x0 = things()
    Calculator(
        Tool.HOTEL,
        listOf(
            Ask("rooms", R.string.rooms, COUNT),
            Ask("nights", R.string.nights, COUNT, "2"),
            Ask("p", R.string.price_per_night, MONEY),
            Ask("beds", R.string.extra_mattresses, COUNT),
            Ask("pb", R.string.price_per_mattress, MONEY),
            Ask("gst", R.string.gst, PERCENT, "5"),
        ),
        arg,
        mapOf(
            "rooms" to (x0?.rooms?.size?.takeIf { it > 0 }?.toString().orEmpty()),
            "p" to x0?.rooms?.mapNotNull { it.rate }?.minByOrNull { it.paise }?.text().orEmpty(),
        ),
        t(R.string.gst_rates_change),
        t(R.string.room_block_total),
    ) { w ->
        val x =
            Calc.costs(
                bp("gst"),
                listOf(money("p") * count("rooms") * count("nights"), money("pb") * count("beds") * count("nights")),
            )
        Answer(
            rs(x.total),
            w(R.string.rooms_and_nights, count("rooms").toInt(), count("nights").toInt()),
            listOf(
                Out(w(R.string.rooms), rs(x.parts[0])),
                Out(w(R.string.extra_mattresses), rs(x.parts[1])),
                Out("GST " + pct(bp("gst")), rs(x.tax)),
            ),
            x.total,
        )
    }
}

@Composable
private fun Reserve(arg: String?) {
    val b = books()
    val m = model()
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    var use by rememberSaveable { mutableStateOf<Long?>(null) }
    Calculator(
        Tool.RESERVE,
        listOf(
            Ask("core", R.string.budget_without_reserve, MONEY),
            Ask("guests", R.string.more_guests_than_planned, PERCENT, "5"),
            Ask("rain", R.string.rain_and_weather, PERCENT, "3"),
            Ask("cash", R.string.last_minute_cash, PERCENT, "2"),
        ),
        arg,
        mapOf("core" to (b?.budget?.minus(b.wedding.reserve ?: Money.ZERO)?.text().orEmpty())),
        label = t(R.string.recommended_reserve),
        action = { r ->
            if (b != null && r.amount?.isPositive == true)
                MainButton(
                    t(R.string.use_as_reserve),
                    { use = r.amount.paise },
                    icon = Sym.Shield,
                    kind = com.wedledger.core.designsystem.Kind.QUIET,
                )
        },
    ) { w ->
        val c = money("core")
        val x = listOf("guests", "rain", "cash").map { c.percent(bp(it)) }
        Answer(
            rs(x.total()),
            w(R.string.reserve_note, pct(bp("guests") + bp("rain") + bp("cash")), rs(c)),
            listOf(
                Out(w(R.string.more_guests_than_planned), rs(x[0])),
                Out(w(R.string.rain_and_weather), rs(x[1])),
                Out(w(R.string.last_minute_cash), rs(x[2])),
            ),
            x.total(),
        )
    }
    use?.let { v ->
        Ask(
            t(R.string.use_as_reserve),
            t(R.string.use_reserve_note, rs(Money(v)), rs(b?.wedding?.reserve)),
            t(R.string.confirm),
            { m.send(null, { shell.say(saved) }) { w, op -> m.ledger.setBudget(w, op, b?.budget, Money(v)) } },
            { use = null },
        )
    }
}

@Composable
private fun Rise(arg: String?) {
    val b = books()
    fun left(vararg k: String) =
        k.toList()
            .sumMoney { x ->
                b?.categoryLine(Catalogue.categoryId(b.wedding.id, x))?.let { l ->
                    l.cap?.minus(l.sum.actual + l.committed)?.orZeroIfNegative()
                } ?: Money.ZERO
            }
            .text()
    Calculator(
        Tool.RISE,
        listOf(
            Ask("gold", R.string.gold_still_to_buy, MONEY),
            Ask("rg", R.string.rise, PERCENT, "8"),
            Ask("venue", R.string.venue_still_to_book, MONEY),
            Ask("rv", R.string.rise, PERCENT, "12"),
            Ask("food", R.string.food_still_to_buy, MONEY),
            Ask("rf", R.string.rise, PERCENT, "7"),
            Ask("rest", R.string.everything_else, MONEY),
            Ask("rr", R.string.rise, PERCENT, "5"),
        ),
        arg,
        mapOf(
            "gold" to left("jewellery"),
            "venue" to left("venue"),
            "food" to left("catering"),
            "rest" to left("decor", "attire", "photo", "music", "stay", "transport"),
        ),
        t(R.string.rise_hint),
        t(R.string.price_later),
    ) { w ->
        val l =
            listOf(
                Triple(R.string.gold_still_to_buy, money("gold"), bp("rg")),
                Triple(R.string.venue_still_to_book, money("venue"), bp("rv")),
                Triple(R.string.food_still_to_buy, money("food"), bp("rf")),
                Triple(R.string.everything_else, money("rest"), bp("rr")),
            )
        val now = l.sumMoney { it.second }
        val up = Calc.raise(l.map { it.second to it.third })
        Answer(
            rs(now + up),
            w(R.string.book_now_saves, rs(up)),
            l.filter { it.second.isPositive }
                .map { (n, v, r) -> Out(w(n), rs(v.percent(r), true), rs(v) + " + " + pct(r)) },
            now + up,
        )
    }
}

@Composable
private fun Loan(arg: String?) {
    var all by rememberSaveable { mutableStateOf(false) }
    Calculator(
        Tool.LOAN,
        listOf(
            Ask("p", R.string.loan_amount, MONEY),
            Ask("r", R.string.interest_per_year, PERCENT, "11"),
            Ask("n", R.string.months, COUNT, "24"),
        ),
        arg,
        label = t(R.string.monthly_instalment),
        hint = t(R.string.loan_hint),
        more = { f, r ->
            if (r != null) {
                block(gap = 8) {
                    SectionTitle(
                        t(R.string.month_by_month),
                        if (all) t(R.string.less) else t(R.string.show),
                        { all = !all },
                    )
                }
                if (all) {
                    val l = runCatching {
                        LoanMath.schedule(
                            f.money("p") ?: Money.ZERO,
                            f.bp("r") ?: 0,
                            (f.int("n") ?: 1).coerceIn(1, 600),
                        )
                    }
                        .getOrDefault(emptyList())
                    rows(l, { "m" + it.number }) { x ->
                        Line(
                            t(R.string.month_n, x.number),
                            t(R.string.interest_and_rest, rs(x.interest), rs(x.balance)),
                            value = rs(x.payment),
                        )
                    }
                }
            }
        },
    ) { w ->
        val n = count("n").toInt()
        val p = money("p")
        if (n < 1 || n > 600 || !p.isPositive) {
            if (n > 600) wrong += "n"
            Answer("—", w(R.string.enter_loan), emptyList())
        } else {
            val l = LoanMath.schedule(p, bp("r"), n)
            val paid = l.sumMoney { it.payment }
            Answer(
                rs(l.first().payment),
                w(R.string.loan_note, rs(p), n),
                listOf(
                    Out(w(R.string.loan_amount), rs(p)),
                    Out(w(R.string.total_interest), rs(paid - p), tone = Tone.WARN),
                    Out(w(R.string.total_repayment), rs(paid)),
                ),
                l.first().payment,
            )
        }
    }
}

@Composable
private fun Saving(arg: String?) {
    val b = books()
    val left = b?.wedding?.startDate?.let { ChronoUnit.MONTHS.between(b.today, it).coerceAtLeast(0) }
    Calculator(
        Tool.SAVING,
        listOf(
            Ask("goal", R.string.savings_goal, MONEY),
            Ask("have", R.string.saved_already, MONEY),
            Ask("n", R.string.months, COUNT),
            Ask("r", R.string.interest_per_year, PERCENT, "6"),
        ),
        arg,
        mapOf(
            "goal" to b?.budget?.text().orEmpty(),
            "have" to b?.contributed?.text().orEmpty(),
            "n" to left?.toString().orEmpty(),
        ),
        label = t(R.string.save_every_month),
        hint = t(R.string.saving_hint),
    ) { w ->
        val x = Calc.saving(money("goal"), money("have"), count("n").toInt().coerceAtMost(1_200), bp("r"))
        if (x == null) {
            val miss = (money("goal") - money("have")).orZeroIfNegative()
            Answer(rs(miss), w(R.string.needed_at_once), emptyList(), miss)
        } else
            Answer(
                rs(x.monthly),
                w(R.string.saving_note, count("n").toInt(), rs(money("goal"))),
                listOf(
                    Out(w(R.string.saved_already), rs(money("have"))),
                    Out(w(R.string.put_aside), rs(x.monthly * count("n"))),
                    Out(w(R.string.interest), rs(x.interest, true), tone = Tone.GOOD),
                    Out(w(R.string.in_the_end), rs(x.end)),
                ),
                x.monthly,
            )
    }
}

// ---- calculators without a page of their own in the designs; they open under the calculator hub's number
@Composable
private fun Gst(arg: String?) =
    Calculator(
        Tool.GST,
        listOf(
            Ask("p", R.string.amount, MONEY),
            Ask("gst", R.string.gst, PERCENT, "18"),
            Ask(
                "way",
                R.string.gst,
                CHOICE,
                "add",
                options = listOf("add" to R.string.add_gst, "inside" to R.string.gst_is_inside),
            ),
        ),
        arg,
        hint = t(R.string.gst_rates_change),
    ) { w ->
        val x =
            if (choice("way") == "inside") Calc.insideTax(money("p"), bp("gst")) else Calc.addTax(money("p"), bp("gst"))
        Answer(
            rs(if (choice("way") == "inside") x.net else x.total),
            w(if (choice("way") == "inside") R.string.price_without_gst else R.string.price_with_gst),
            listOf(
                Out(w(R.string.price_without_gst), rs(x.net)),
                Out("CGST", rs(x.central)),
                Out("SGST", rs(x.state)),
                Out(w(R.string.price_with_gst), rs(x.total)),
            ),
            if (choice("way") == "inside") x.net else x.total,
        )
    }

@Composable
private fun Discount(arg: String?) =
    Calculator(
        Tool.DISCOUNT,
        listOf(
            Ask("p", R.string.price, MONEY),
            Ask("off", R.string.discount, PERCENT, "10"),
            Ask("flat", R.string.and_off, MONEY),
            Ask("gst", R.string.gst, PERCENT, "0"),
        ),
        arg,
    ) { w ->
        val x = Calc.discount(money("p"), bp("off"), money("flat"), bp("gst"))
        Answer(
            rs(x.taxed.total),
            w(R.string.you_save, rs(x.less)),
            listOf(
                Out(w(R.string.price), rs(money("p"))),
                Out(w(R.string.discount), rs(-x.less), tone = Tone.GOOD),
                Out("GST " + pct(bp("gst")), rs(x.taxed.tax)),
            ),
            x.taxed.total,
        )
    }

@Composable
private fun Settle(arg: String?) =
    Calculator(
        Tool.SETTLE,
        listOf(
            Ask("agreed", R.string.agreed_price, MONEY),
            Ask("more", R.string.extras, MONEY),
            Ask("less", R.string.deductions, MONEY),
            Ask("gst", R.string.gst, PERCENT, "0"),
            Ask("tds", R.string.tds, PERCENT, "0"),
            Ask("paid", R.string.paid_already, MONEY),
        ),
        arg,
        hint = t(R.string.settle_hint),
    ) { w ->
        val x = Calc.settle(money("agreed"), money("more"), money("less"), bp("gst"), bp("tds"), money("paid"))
        val back = x.toPay.isNegative
        Answer(
            rs(if (back) -x.toPay else x.toPay),
            w(if (back) R.string.vendor_gives_back else R.string.still_to_pay),
            listOf(
                Out(w(R.string.value_of_the_work), rs(x.value)),
                Out("GST", rs(x.tax)),
                Out(w(R.string.tds), rs(-x.withheld)),
                Out(w(R.string.paid_already), rs(-money("paid"))),
            ),
            if (back) null else x.toPay,
            tone = if (back) Tone.GOOD else Tone.PLAIN,
        )
    }

@Composable
private fun SplitCosts(arg: String?) =
    Calculator(
        Tool.SPLIT,
        listOf(
            Ask("p", R.string.amount, MONEY),
            Ask("a", R.string.grooms_side, COUNT, "1"),
            Ask("b", R.string.brides_side, COUNT, "1"),
            Ask("c", R.string.someone_else_, COUNT, "0"),
        ),
        arg,
        hint = t(R.string.split_hint),
    ) { w ->
        val names = listOf(R.string.grooms_side, R.string.brides_side, R.string.someone_else_)
        val x = Calc.split(money("p"), listOf("a", "b", "c").map(::count))
        if (x == null) Answer("—", w(R.string.enter_shares), emptyList())
        else
            Answer(
                rs(money("p")),
                w(R.string.split_calc_note),
                names.zip(x).filter { it.second.isPositive }.map { (n, v) -> Out(w(n), rs(v), v.of(money("p"))) },
                money("p"),
            )
    }

@Composable
private fun FuelCost(arg: String?) =
    Calculator(
        Tool.FUEL,
        listOf(
            Ask("km", R.string.kilometres, NUMBER, after = "km"),
            Ask("kmpl", R.string.km_per_litre, NUMBER, "12"),
            Ask("p", R.string.price_per_litre, MONEY),
            Ask("n", R.string.vehicles, COUNT, "1"),
        ),
        arg,
    ) { w ->
        val f = Calc.fuel(number("km"), number("kmpl"), money("p"))
        if (f == null) Answer("—", w(R.string.enter_mileage), emptyList())
        else {
            val sum = f.cost * count("n")
            Answer(
                rs(sum),
                w(R.string.litres_n, number(f.litres.multiply(BigDecimal(count("n"))))),
                listOf(
                    Out(w(R.string.per_vehicle), rs(f.cost)),
                    Out(
                        w(R.string.per_km),
                        f.cost
                            .takeIf { number("km").signum() > 0 }
                            ?.let {
                                rs(Money.of(it.toDecimal().divide(number("km"), 2, java.math.RoundingMode.HALF_UP)))
                            } ?: "—",
                    ),
                ),
                sum,
            )
        }
    }

@Composable
private fun GiftBudget(arg: String?) {
    val l =
        listOf(
            Triple("close", R.string.close_family, "10"),
            Triple("rel", R.string.relatives, "30"),
            Triple("fr", R.string.friends, "20"),
            Triple("staff", R.string.helpers_and_staff, "15"),
        )
    Calculator(
        Tool.GIFTS,
        l.flatMap { (k, n, s) -> listOf(Ask(k, n, COUNT, s), Ask("p$k", R.string.each, MONEY)) },
        arg,
    ) { w ->
        val x = l.map { (k, n, _) -> n to money("p$k") * count(k) }
        val sum = x.sumMoney { it.second }
        val n = l.sumOf { count(it.first) }
        Answer(
            rs(sum),
            w(R.string.gifts_and_average, n.toInt(), sum.per(n)?.let { rs(it) } ?: "—"),
            x.map { (k, v) -> Out(w(k), rs(v)) },
            sum,
        )
    }
}
