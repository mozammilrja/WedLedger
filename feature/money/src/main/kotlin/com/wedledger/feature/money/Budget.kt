package com.wedledger.feature.money

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.Catalogue
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.finance.CategoryLine
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*

internal fun Screens.budget() {
    screen(Scr.S061) { Overview() }
    screen(Scr.S062) { CategoryDetail(it) }
    screen(Scr.S063) { Allocation() }
    screen(Scr.S064) { Variance() }
    screen(Scr.S065) { AddCategory(it) }
    screen(Scr.S066) { CeremonySplit() }
    screen(Scr.S067) { FamilySplit() }
    screen(Scr.S068) { Reserve() }
    screen(Scr.S069) { Thresholds() }
    screen(Scr.S070) { PerGuest() }
    screen(Scr.S071) { Forecast() }
    screen(Scr.S072) { Revisions() }
    screen(Scr.S073) { Currencies() }
    screen(Scr.S074) { QuotesAgainstBudget() }
    screen(Scr.S075) { Season() }
    screen(Scr.S076) { HiddenCosts() }
    screen(Scr.S077) { Approvals() }
    screen(Scr.S078) { Locks() }
    screen(Scr.S079) { Savings() }
    screen(Scr.S080) { Templates() }
    screen(Scr.S087) { Reallocate() }
    screen(Scr.S088) { Recovery() }
    screen(Scr.S090) { Health() }
}

/** Categories to choose from, the parts of one under it: "Catering › Groceries". */
@Composable
fun categoryOptions(b: Books, children: Boolean = true): List<Option> =
    b.categories
        .filter { it.parentId == null && !it.archived }
        .flatMap { r ->
            listOf(Option(r.id, r.label())) +
                if (children)
                    b.categories
                        .filter { it.parentId == r.id && !it.archived }
                        .map { Option(it.id, r.label() + " › " + it.label()) }
                else emptyList()
        }

private fun roots(b: Books) = b.byCategory.filter { it.category.nature == Nature.OPERATIONAL }

@Composable
private fun Overview() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S061)
    val c = roots(b).filter { it.cap != null || it.sum.entries > 0 }.sortedByDescending { it.cap ?: it.sum.actual }
    Page(Scr.S061, state = null) {
        block {
            Heading(t(R.string.budget_overview), t(R.string.financial_engine)) {
                SmallButton(t(R.string.rebalance), { go(Scr.S063) }, kind = Kind.OUTLINE)
            }
        }
        block {
            Panel {
                Row {
                    Caps(t(R.string.total_cap), Modifier.weight(1f))
                    Small(if (b.usedBp == null) "" else t(R.string.utilized, share(b.usedBp)))
                }
                BigValue(rs(b.budget))
                if (b.budget == null) LinkText(t(R.string.set_a_total_budget), { go(Scr.S028) })
                Stats(
                    Triple(t(R.string.actual), rs(b.total.actual), Tone.PLAIN),
                    Triple(t(R.string.paid), rs(b.total.paid), Tone.PLAIN),
                    Triple(
                        t(if (b.remaining?.isNegative == true) R.string.over_budget else R.string.remaining),
                        rs(b.remaining),
                        if (b.remaining?.isNegative == true) Tone.BAD else Tone.GOOD,
                    ),
                )
                b.unassigned?.let {
                    if (!it.isZero)
                        Txt(
                            t(
                                if (it.isNegative) R.string.caps_above_budget else R.string.not_given_out,
                                rs(if (it.isNegative) -it else it),
                            ),
                            Wl.type.label,
                            if (it.isNegative) Wl.color.bad else Wl.color.soft,
                        )
                }
            }
        }
        val used = c.maxOfOrNull { it.usedBp ?: 0 }
        alerts(b)
        block(gap = 8) { SectionTitle(t(R.string.categories), t(R.string.plus_add_category), { go(Scr.S065) }) }
        if (c.isEmpty())
            block {
                Empty(
                    Sym.PieChart,
                    t(R.string.no_caps_yet),
                    t(R.string.no_caps_note),
                    t(R.string.set_category_caps),
                    Sym.Tune,
                ) {
                    go(Scr.S063)
                }
            }
        else
            cards(c, { it.category.id }) { x ->
                CapCard(x, x.usedBp == used && (used ?: 0) > 7_500) { go(Scr.S062, x.category.id) }
            }
        block(gap = 8) { SectionTitle(t(R.string.budget_tools)) }
        rows(
            listOf(
                Triple(Sym.TrendingUp, R.string.expense_forecast, Scr.S071),
                Triple(Sym.Balance, R.string.variance_report, Scr.S064),
                Triple(Sym.Event, R.string.ceremony_budget_split, Scr.S066),
                Triple(Sym.SwapHoriz, R.string.move_money_between_categories, Scr.S087),
                Triple(Sym.Savings, R.string.contingency_reserve, Scr.S068),
                Triple(Sym.FactCheck, R.string.budget_approvals, Scr.S077),
                Triple(Sym.Lock, R.string.category_freeze_and_lock, Scr.S078),
                Triple(Sym.NotificationsActive, R.string.budget_alert_thresholds, Scr.S069),
                Triple(Sym.Group, R.string.per_guest_cost, Scr.S070),
                Triple(Sym.CompareArrows, R.string.quotes_vs_budget, Scr.S074),
                Triple(Sym.Receipt, R.string.taxes_and_hidden_costs, Scr.S076),
                Triple(Sym.Sell, R.string.negotiated_savings, Scr.S079),
                Triple(Sym.Warning, R.string.recovery_plan, Scr.S088),
                Triple(Sym.VerifiedUser, R.string.budget_health, Scr.S090),
                Triple(Sym.Groups, R.string.family_side_cost_split, Scr.S067),
                Triple(Sym.CalendarMonth, R.string.seasonal_estimator, Scr.S075),
                Triple(Sym.CurrencyExchange, R.string.currency_converter, Scr.S073),
                Triple(Sym.ContentCopy, R.string.budget_templates, Scr.S080),
                Triple(Sym.History, R.string.budget_revisions, Scr.S072),
            ),
            { it.third },
        ) { (i, n, to) ->
            Line(t(n), icon = i, iconTone = Tone.SOFT, arrow = true, onClick = { go(to) })
        }
    }
}

@Composable
private fun CapCard(x: CategoryLine, hot: Boolean, onClick: () -> Unit) =
    Panel(onClick = onClick, padding = PaddingValues(12.dp)) {
        Beside(gap = 0.dp) {
            Row(Modifier.weight(1f), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                Txt(x.category.label(), Wl.type.labelL)
                if (x.category.locked) Icon(Sym.Lock, 14.dp, Wl.color.soft, label = t(R.string.locked))
            }
            Txt("${rs(x.sum.actual)} / ${rs(x.cap)}", Wl.type.caps, if (x.isOver) Wl.color.bad else Wl.color.text)
        }
        Meter((x.usedBp ?: 0) / 10_000f to if (hot || x.isOver) Tone.BAD else Tone.DARK, label = share(x.usedBp))
    }

/** The three warnings the user can switch off one by one (screen 069). */
private fun PageScope.alerts(b: Books) =
    block(gap = 0) {
        val p = papers()
        val hot =
            b.byCategory
                .filter { (it.usedBp ?: 0) >= 7_500 }
                .sortedByDescending { it.usedBp }
                .filter { x ->
                    val u = x.usedBp!!
                    if (u > 10_000) p?.flag("alert100", true) != false
                    else if (u >= 9_000) p?.flag("alert90", true) != false else p?.flag("alert75", true) != false
                }
                .take(3)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            hot.forEach { x ->
                val u = x.usedBp!!
                Note(
                    if (u > 10_000) t(R.string.cap_exceeded, x.category.label(), rs(-x.left!!))
                    else t(R.string.cap_nearly, x.category.label(), share(u)),
                    if (u > 10_000) Sym.Error else Sym.Warning,
                    if (u >= 9_000) Tone.BAD else Tone.WARN,
                )
            }
            if (hot.isNotEmpty()) Spacer(Modifier.height(8.dp))
        }
    }

@Composable
private fun CategoryDetail(id: String?) {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S062)
    val x = b.categoryLine(b.rootOf(id)?.id) ?: b.byCategory.first()
    val e = b.expenses.filter { b.rootOf(it.categoryId)?.id == x.category.id }
    val kids = b.byChild(x.category.id)
    Page(
        Scr.S062,
        state = null,
        bottom = { MainButton(t(R.string.add_expense), { go(Scr.S081, "c:${x.category.id}") }, icon = Sym.Add) },
    ) {
        block {
            Heading(x.category.label(), t(R.string.category_ledger)) {
                SmallButton(t(R.string.edit), { go(Scr.S065, x.category.id) })
            }
        }
        block {
            Panel {
                Beside(gap = 0.dp) {
                    Txt(rs(x.sum.actual), Wl.type.headlineL, modifier = Modifier.weight(1f))
                    if (x.cap != null)
                        Tag(t(R.string.share_of, share(x.usedBp), rs(x.cap)), if (x.isOver) Tone.BAD else Tone.GOOD)
                }
                Meter((x.usedBp ?: 0) / 10_000f to if (x.isOver) Tone.BAD else Tone.DARK)
                Row {
                    Txt(t(R.string.paid_amount, rs(x.sum.paid)), Wl.type.mono, modifier = Modifier.weight(1f))
                    Txt(
                        t(R.string.due_amount_, rs(x.sum.due)),
                        Wl.type.mono,
                        if (x.sum.due.isPositive) Wl.color.bad else Wl.color.text,
                    )
                }
                if (x.committed.isPositive) Txt(t(R.string.agreed_more, rs(x.committed)), Wl.type.label, Wl.color.soft)
            }
        }
        if (kids.size > 1 || kids.keys.any { it?.id != x.category.id }) {
            block(gap = 8) { SectionTitle(t(R.string.parts)) }
            rows(kids.toList().sortedByDescending { it.second.actual }, { "k" + it.first?.id }) { (c, s) ->
                Line(
                    if (c?.id == x.category.id) t(R.string.general) else c.label(),
                    c?.cap?.takeIf { c.id != x.category.id }?.let { t(R.string.cap_of, rs(it)) },
                    value = rs(s.actual),
                )
            }
        }
        block(gap = 8) { SectionTitle(t(R.string.recent_entries)) }
        if (e.isEmpty()) block { Note(t(R.string.no_expenses_yet)) }
        else rows(e, { it.id }) { BillLine(b, it) { go(Scr.S082, it.id) } }
    }
}

/**
 * Slides the caps of all categories. Nothing is saved until the button is pressed, and the page says what the caps add
 * up to.
 */
@Composable
private fun Allocation() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S063)
    val total = b.budget
    val all = roots(b).map { it.category }
    val f = rememberForm("caps") { all.associate { it.id to Form.text(it.cap) } }
    val sum = all.sumMoney { f.moneyOrZero(it.id) ?: Money.ZERO } + (b.wedding.reserve ?: Money.ZERO)
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val top = total ?: maxOf(sum, 1_000_000.rupees)
    Page(
        Scr.S063,
        state = null,
        bottom = {
            MainButton(
                t(R.string.save_allocation),
                {
                    all.find { f[it.id].isNotBlank() && f.money(it.id) == null }
                        ?.let { f.issues = listOf(Issue(Problem.NOT_A_NUMBER, it.id)) }
                        ?: m.send(
                            f,
                            {
                                shell.say(saved)
                                go.back()
                            },
                        ) { w, op ->
                            m.ledger.setCaps(
                                w,
                                op,
                                all.filter { !it.locked }
                                    .associate { it.id to f.or(it.id)?.let { _ -> f.money(it.id) } },
                            )
                        }
                },
                busy = m.busy,
            )
        },
    ) {
        block {
            Heading(t(R.string.budget_allocation), t(R.string.rebalance_caps))
        }
        block {
            Small(
                t(R.string.allocated_of, rs(sum), rs(total)),
                if (total != null && sum > total) Wl.color.bad else Wl.color.good,
            )
        }
        b.wedding.reserve?.let { r ->
            block { Fact(t(R.string.contingency_reserve), rs(r), onClick = { go(Scr.S068) }) }
        }
        cards(all, { it.id }, gap = 12) { c ->
            val v = f.moneyOrZero(c.id) ?: Money.ZERO
            val name = c.label()
            Panel(padding = PaddingValues(12.dp), gap = 4.dp) {
                Beside {
                    Txt(
                        name + (if (total != null) " (${pct(v.basisPointsOf(total))})" else ""),
                        Wl.type.labelL,
                        modifier = Modifier.weight(1f),
                    )
                    if (c.locked) Tag(t(R.string.locked)) else f.MoneyField(c.id, name)
                }
                Slide(
                    v.paise.toFloat(),
                    { x -> f[c.id] = Form.text(Money((x / 500_000f).toLong() * 500_000)) },
                    top.paise.toFloat(),
                    name,
                    !c.locked,
                )
                f.issue(c.id)?.let { Txt(it.sentence(), Wl.type.label, Wl.color.bad) }
            }
        }
        block { f.OtherIssues(*all.map { it.id }.toTypedArray()) }
    }
}

@Composable
private fun Form.MoneyField(key: String, label: String) =
    Box(Modifier.width(148.dp)) {
        Text(
            key,
            null,
            hint = label.take(0) + "0",
            type = androidx.compose.ui.text.input.KeyboardType.Decimal,
            look = IndianGrouping,
            before = "₹",
            max = 15,
        )
    }

@Composable
private fun Variance() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S064)
    val c = roots(b).filter { it.cap != null }
    Page(
        Scr.S064,
        state = null,
        bottom = { MainButton(t(R.string.export_report), { go(Scr.S272) }, icon = Sym.Share, kind = Kind.OUTLINE) },
    ) {
        block { Heading(t(R.string.variance_report), t(R.string.planned_vs_actual)) }
        if (c.isEmpty())
            block {
                Empty(
                    Sym.Balance,
                    t(R.string.no_caps_yet),
                    t(R.string.no_caps_note),
                    t(R.string.set_category_caps),
                    Sym.Tune,
                ) {
                    go(Scr.S063)
                }
            }
        else
            rows(c, { it.category.id }) { x ->
                val d = -(x.left!!)
                Line(
                    x.category.label(),
                    "${rs(x.sum.actual)} / ${rs(x.cap)}",
                    tag = rs(d, plus = true),
                    tagTone = if (d.isPositive) Tone.WARN else Tone.GOOD,
                    onClick = { go(Scr.S062, x.category.id) },
                )
            }
        block {
            Panel(tone = Tone.SOFT) {
                Row {
                    Caps(t(R.string.net_headroom), Modifier.weight(1f))
                    Txt(
                        rs(b.remaining ?: c.sumMoney { it.left!! }),
                        Wl.type.mono,
                        if ((b.remaining ?: Money.ZERO).isNegative) Wl.color.bad else Wl.color.good,
                    )
                }
            }
        }
    }
}

@Composable
private fun AddCategory(id: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S065)
    val old = b.category(id)
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val f =
        rememberForm(id) {
            mapOf(
                "id" to (old?.id ?: newId()),
                "name" to (old?.name ?: ""),
                "nameHi" to (old?.nameHi ?: ""),
                "cap" to Form.text(old?.cap),
                "ceremony" to (old?.ceremonyId ?: ""),
                "parent" to (old?.parentId ?: ""),
                "nature" to (old?.nature ?: Nature.OPERATIONAL).name,
            )
        }
    Page(
        Scr.S065,
        state = null,
        bottom = {
            MainButton(
                t(if (old == null) R.string.create_category else R.string.save_changes),
                {
                    if (f["cap"].isNotBlank() && f.money("cap") == null)
                        f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "cap"))
                    else
                        m.send(
                            f,
                            {
                                shell.say(saved)
                                go.back()
                            },
                        ) { w, op ->
                            m.ledger.saveCategory(
                                w,
                                op,
                                (old ?: Category(f["id"], w, "")).copy(
                                    name = f["name"],
                                    nameHi = f["nameHi"].trim(),
                                    cap = f.or("cap")?.let { f.money("cap") },
                                    ceremonyId = f.or("ceremony"),
                                    parentId = f.or("parent"),
                                    nature = f.enum("nature", Nature.OPERATIONAL),
                                ),
                            )
                        }
                },
                busy = m.busy,
            )
        },
    ) {
        block {
            Heading(
                t(if (old == null) R.string.add_budget_category else R.string.edit_category),
                t(R.string.custom_category),
            )
        }
        block { ClosedNote() }
        block {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                f.Text("name", t(R.string.category_name))
                f.Text("nameHi", t(R.string.name_in_hindi), hint = t(R.string.optional))
                f.MoneyBox("cap", t(R.string.allocated_cap_inr), hint = t(R.string.not_set))
                if (old == null || old.parentId != null)
                    f.Pick(
                        "parent",
                        t(R.string.part_of),
                        categoryOptions(b, false).filter { it.id != old?.id },
                        none = t(R.string.stands_alone),
                    )
                f.Pick(
                    "ceremony",
                    t(R.string.linked_ceremony_optional),
                    b.ceremonies.map { Option(it.id, it.label()) },
                    none = t(R.string.all_ceremonies),
                )
                f.Pick(
                    "nature",
                    t(R.string.counts_as),
                    listOf(
                        Option(Nature.OPERATIONAL.name, t(R.string.operational_expense)),
                        Option(Nature.DONATION.name, t(R.string.donation_separate)),
                    ),
                )
                f.OtherIssues("name", "nameHi", "cap", "parent", "ceremony")
            }
        }
        if (old != null)
            block {
                val used = b.expenses.any { it.categoryId == old.id }
                if (!used)
                    LinkText(
                        t(R.string.remove_category),
                        {
                            m.send(null, { go.back() }) { w, op ->
                                m.ledger.saveCategory(w, op, old.copy(archived = true))
                            }
                        },
                    )
                else Note(t(R.string.category_in_use))
            }
    }
}

@Composable
private fun CeremonySplit() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S066)
    val c = b.byCeremony.filter { it.ceremony != null }
    val sum = c.sumMoney { it.ceremony!!.budget ?: Money.ZERO }
    Page(Scr.S066, state = null) {
        block { Heading(t(R.string.ceremony_budget_split), t(R.string.event_costing)) }
        if (c.isEmpty())
            block {
                Empty(
                    Sym.Event,
                    t(R.string.no_ceremonies_yet),
                    t(R.string.no_ceremonies_note),
                    t(R.string.choose_wedding_traditions),
                    Sym.Tune,
                ) {
                    go(Scr.S341)
                }
            }
        else
            cards(c, { it.ceremony!!.id }) { x ->
                val y = x.ceremony!!
                Panel(onClick = { go(Scr.S047, y.id) }) {
                    Beside(gap = 0.dp) {
                        Column(Modifier.weight(1f)) {
                            Txt(y.label(), Wl.type.labelL)
                            Small(
                                listOfNotNull(
                                        dayMonth(y.date).takeIf { y.date != null },
                                        y.guestsExpected?.let { t(R.string.guests_n, it) },
                                    )
                                    .joinToString(" · ")
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Txt(rs(y.budget), Wl.type.mono)
                            Txt(
                                t(R.string.spent_amount, rs(x.sum.actual)),
                                Wl.type.label,
                                if (x.left?.isNegative == true) Wl.color.bad else Wl.color.soft,
                            )
                        }
                    }
                }
            }
        block {
            Panel(tone = Tone.SOFT) {
                Row {
                    Caps(t(R.string.total_allocated), Modifier.weight(1f))
                    Txt(rs(sum), Wl.type.mono)
                }
                b.budget?.let {
                    if (sum > it) Txt(t(R.string.more_than_budget, rs(sum - it)), Wl.type.label, Wl.color.bad)
                }
            }
        }
    }
}

@Composable
private fun FamilySplit() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S067)
    val x = b.families
    val open = b.expenses.filter { it.side == Side.SHARED && b.splits(it).isEmpty() }
    Page(Scr.S067, state = null, bottom = { MainButton(t(R.string.open_final_settlement), { go(Scr.S235) }) }) {
        block {
            Heading(t(R.string.family_side_cost_split), t(R.string.joint_accounting), t(R.string.family_split_note))
        }
        if (b.wedding.mode != Mode.BOTH) block { Note(t(R.string.one_side_only_note), Sym.Info) }
        block {
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                for ((s, share, paid) in
                    listOf(
                        Triple(Side.BRIDE, x.brideShare, x.bridePaid),
                        Triple(Side.GROOM, x.groomShare, x.groomPaid),
                    )) Panel(Modifier.weight(1f).fillMaxHeight()) {
                    Caps(s.label())
                    Txt(rs(share), Wl.type.headline)
                    Small(t(R.string.paid_amount, rs(paid)), Wl.color.good)
                }
            }
        }
        block {
            Panel {
                Beside {
                    Column(Modifier.weight(1f)) {
                        Txt(t(R.string.net_settlement_balance), Wl.type.labelL)
                        Txt(
                            t(
                                when {
                                    x.groomOwesBride.isPositive -> R.string.groom_owes_bride
                                    x.groomOwesBride.isNegative -> R.string.bride_owes_groom
                                    else -> R.string.families_even
                                }
                            ),
                            Wl.type.label,
                            Wl.color.soft,
                        )
                    }
                    Txt(
                        rs(if (x.groomOwesBride.isNegative) -x.groomOwesBride else x.groomOwesBride),
                        Wl.type.mono,
                        if (x.groomOwesBride.isZero) Wl.color.good else Wl.color.bad,
                    )
                }
            }
        }
        if (open.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.shared_not_divided, open.size)) }
            rows(open, { it.id }) { e ->
                Line(e.title, dayMonth(e.date), value = rs(b.net(e)), arrow = true, onClick = { go(Scr.S107, e.id) })
            }
        }
    }
}

@Composable
private fun Reserve() {
    val m = model()
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S068)
    var open by rememberSaveable { mutableStateOf(false) }
    val r = b.wedding.reserve
    val draws = b.budgetChanges.filter { it.kind == BudgetChangeKind.RESERVE_DRAW }
    val share = r?.let { x -> b.budget?.let(x::basisPointsOf) }
    Page(
        Scr.S068,
        state = null,
        bottom = {
            if (r == null) MainButton(t(R.string.set_aside_a_reserve), { go(Scr.S028) })
            else
                MainButton(
                    t(R.string.allocate_reserve_funds),
                    { open = true },
                    enabled = b.reserveLeft?.isPositive == true,
                )
        },
    ) {
        block {
            Heading(t(R.string.contingency_reserve), t(R.string.safety_buffer) + (share?.let { " · " + pct(it) } ?: ""))
        }
        block {
            Panel {
                Caps(t(R.string.available_buffer))
                BigValue(rs(b.reserveLeft), tone = Tone.GOOD)
                Small(
                    if (r == null) t(R.string.no_reserve_yet)
                    else t(R.string.drawn_from_reserve, rs(b.reserveDrawn), rs(r))
                )
            }
        }
        if (draws.isNotEmpty())
            rows(draws, { it.id }) { d ->
                Line(
                    d.reason.ifBlank { b.category(d.toCategoryId).label() },
                    listOf(dayMonth(at(d.at)), b.category(d.toCategoryId).label()).joinToString(" · "),
                    value = rs(-d.amount),
                    valueTone = Tone.BAD,
                )
            }
    }
    if (open) {
        val f = rememberForm("draw") { emptyMap() }
        Sheet(t(R.string.allocate_reserve_funds), { open = false }) {
            f.MoneyBox("amount", t(R.string.amount))
            f.Pick("category", t(R.string.category), categoryOptions(b, false))
            f.Text("reason", t(R.string.what_for), last = true)
            f.OtherIssues("amount", "category", "reason")
            MainButton(
                t(R.string.allocate),
                {
                    if (f["category"].isBlank()) f.issues = listOf(Issue(Problem.REQUIRED, "category"))
                    else
                        f.money("amount")?.let { a ->
                            m.send(f, { open = false }) { w, op ->
                                m.ledger.drawReserve(w, op, f["category"], a, f["reason"])
                            }
                        } ?: run { f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount")) }
                },
                kind = Kind.DARK,
                busy = m.busy,
            )
        }
    }
}

internal fun at(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate()

@Composable
private fun Thresholds() {
    val go = LocalGo.current
    val m = model()
    val p = papers() ?: return Loading(Scr.S069)
    val f =
        rememberForm("alerts") {
            listOf("alert75", "alert90", "alert100").associateWith { if (p.flag(it, true)) "1" else "0" }
        }
    Page(
        Scr.S069,
        state = null,
        bottom = {
            MainButton(
                t(R.string.save_thresholds),
                {
                    m.send(f, { go.back() }) { w, op ->
                        m.registry.saveAll(
                            w,
                            op,
                            listOf("alert75", "alert90", "alert100").map { Setting(w, it, f[it]) },
                        )
                    }
                },
                busy = m.busy,
            )
        },
    ) {
        block { Heading(t(R.string.budget_alert_thresholds), t(R.string.guardrails)) }
        block {
            Rows(
                {
                    f.Toggle("alert75", t(R.string.n75_pct_category_warning), t(R.string.amber_badge_on_category_cards))
                },
                { f.Toggle("alert90", t(R.string.n90_pct_critical_alert), t(R.string.alert90_note)) },
                {
                    f.Toggle(
                        "alert100",
                        t(R.string.n100_pct_cap_exceeded),
                        t(R.string.suggest_contingency_reserve_transfer),
                    )
                },
            )
        }
        block { f.OtherIssues() }
    }
}

@Composable
private fun PerGuest() {
    val b = books() ?: return Loading(Scr.S070)
    val base = b.wedding.guestsExpected ?: 350
    var n by rememberSaveable { mutableIntStateOf(base) }
    val c =
        b.categoryLine(Catalogue.categoryId(b.wedding.id, "catering"))?.let { it.sum.actual + it.committed }
            ?: Money.ZERO
    val h =
        listOf("gifts", "stay")
            .mapNotNull { b.categoryLine(Catalogue.categoryId(b.wedding.id, it)) }
            .sumMoney { it.sum.actual + it.committed }
    val all = b.total.actual + b.committed
    val rest = all - c - h
    // What is cooked and given per person grows with the guests; hall and decoration cost the same for any number.
    fun grown(m: Money) = m.share(n.toLong(), base.toLong())
    val sum = grown(c) + grown(h) + rest
    Page(Scr.S070, state = null) {
        block { Heading(t(R.string.per_guest_cost), t(R.string.unit_economics)) }
        block {
            Panel {
                Caps(t(R.string.all_in_cost_per_guest))
                BigValue(about(sum.per(n.toLong())))
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                    for (x in listOf((base * 6 / 7).coerceAtLeast(1), base, base * 9 / 7).distinct()) Chip(
                        Format.group(x.toLong()),
                        n == x,
                        { n = x },
                        Modifier.weight(1f),
                        primary = true,
                    )
                }
            }
        }
        block {
            Rows(
                { Line(t(R.string.catering), value = t(R.string.per_guest_amount, about(grown(c).per(n.toLong())))) },
                {
                    Line(
                        t(R.string.gifts_and_stay),
                        value = t(R.string.per_guest_amount, about(grown(h).per(n.toLong()))),
                    )
                },
                { Line(t(R.string.fixed_costs), value = t(R.string.per_guest_amount, about(rest.per(n.toLong())))) },
            )
        }
        block { Note(t(R.string.per_guest_note, base)) }
    }
}

@Composable
private fun Forecast() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S071)
    val x = b.forecast
    val over = b.budget?.let { x.final - it }
    Page(Scr.S071) {
        block {
            Figure(
                t(R.string.projected_final_spend),
                rs(x.final),
                listOfNotNull(
                        x.daysLeft?.takeIf { it >= 0 }?.let { t(R.string.days_left, it) },
                        t(R.string.avg_burn, about(x.perDay)),
                        over?.let {
                            t(
                                if (it.isPositive) R.string.projected_over else R.string.projected_buffer,
                                rs(if (it.isNegative) -it else it),
                            )
                        },
                    )
                    .joinToString(" · "),
                tag = over?.let { t(if (it.isPositive) R.string.over_budget else R.string.on_track) },
                tagTone = if (over?.isPositive == true) Tone.BAD else Tone.GOOD,
            )
        }
        block {
            Rows(
                { Line(t(R.string.recorded_so_far), value = rs(x.actual)) },
                {
                    Line(
                        t(R.string.agreed_not_billed),
                        value = rs(x.committed),
                        arrow = true,
                        onClick = { go(Scr.S116) },
                    )
                },
                { Line(t(R.string.estimated_unbooked), value = rs(x.unbooked)) },
                { Line(t(R.string.contingency_untouched), value = rs(b.reserveLeft), valueTone = Tone.GOOD) },
            )
        }
        block { Note(t(R.string.forecast_note)) }
    }
}

@Composable
private fun Revisions() {
    val b = books() ?: return Loading(Scr.S072)
    val l = b.budgetChanges
    Page(Scr.S072) {
        block { Heading(t(R.string.budget_revisions), t(R.string.audit_log)) }
        if (l.isEmpty())
            block { Empty(Sym.History, t(R.string.no_changes_yet), t(R.string.no_changes_note), actionIcon = null) }
        else
            rows(l, { it.id }) { x ->
                Line(
                    when (x.kind) {
                        BudgetChangeKind.TOTAL ->
                            t(if (x.before == null) R.string.budget_set else R.string.budget_changed)
                        BudgetChangeKind.CAP -> t(R.string.cap_changed, b.category(x.categoryId).label())
                        BudgetChangeKind.MOVE ->
                            t(
                                R.string.moved_from_to,
                                b.category(x.categoryId).label(),
                                b.category(x.toCategoryId).label(),
                            )
                        BudgetChangeKind.RESERVE -> t(R.string.reserve_changed)
                        BudgetChangeKind.RESERVE_DRAW -> t(R.string.from_reserve_to, b.category(x.toCategoryId).label())
                    },
                    listOf(dayMonth(at(x.at)), x.requestedBy, x.reason).filter { it.isNotBlank() }.joinToString(" · "),
                    value = rs(x.amount, plus = true),
                    valueTone =
                        if (x.status == Approval.DECLINED) Tone.SOFT
                        else if (x.amount.isNegative) Tone.GOOD else Tone.PLAIN,
                    tag =
                        when (x.status) {
                            Approval.PENDING -> t(R.string.waiting)
                            Approval.DECLINED -> t(R.string.declined)
                            else -> null
                        },
                    tagTone = Tone.WARN,
                    struck = x.status == Approval.DECLINED,
                )
            }
    }
}

private val CURRENCIES = listOf("USD" to "$", "AED" to "AED ", "GBP" to "£", "EUR" to "€", "CAD" to "CA$")

@Composable
private fun Currencies() {
    val m = model()
    val b = books() ?: return Loading(Scr.S073)
    val p = papers() ?: return Loading(Scr.S073)
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val f =
        rememberForm("rates") {
            CURRENCIES.associate { it.first to (p.setting("rate:${it.first}") ?: "") } +
                ("amount" to Form.text(b.budget))
        }
    val a = f.money("amount")
    Page(
        Scr.S073,
        state = null,
        bottom = {
            MainButton(
                t(R.string.update_offline_rates),
                {
                    m.send(f, { shell.say(saved) }) { w, op ->
                        m.registry.saveAll(w, op, CURRENCIES.map { Setting(w, "rate:${it.first}", f[it.first].trim()) })
                    }
                },
                busy = m.busy,
            )
        },
    ) {
        block { Heading(t(R.string.currency_converter), t(R.string.nri_and_destination), t(R.string.rates_note)) }
        block {
            Panel(gap = 12.dp) {
                f.MoneyBox("amount", t(R.string.amount_in_rupees))
                for ((c, s) in CURRENCIES) Beside(gap = 12.dp) {
                    f.NumberBox(c, t(R.string.one_unit_is, c), Modifier.weight(1f), "—", "₹", true)
                    val r = f.number(c)
                    Txt(
                        if (a == null || r == null || r.signum() <= 0) "—"
                        else s + Format.number(a.toDecimal().divide(r, 2, java.math.RoundingMode.HALF_UP)),
                        Wl.type.mono,
                        modifier = Modifier.weight(1f),
                        align = androidx.compose.ui.text.style.TextAlign.End,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuotesAgainstBudget() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S074)
    val q = b.quotes.filter { it.quote.status != QuoteStatus.DECLINED }
    Page(Scr.S074) {
        block { Heading(t(R.string.quotes_vs_budget), t(R.string.quote_benchmark)) }
        if (q.isEmpty())
            block {
                Empty(
                    Sym.CompareArrows,
                    t(R.string.no_quotes_yet),
                    t(R.string.no_quotes_note),
                    t(R.string.vendor_quotes),
                    null,
                ) {
                    go(Scr.S121)
                }
            }
        else
            rows(q, { it.quote.id }) { x ->
                val cap = b.category(x.quote.categoryId)?.cap
                val d = cap?.let { x.total - it }
                Line(
                    x.vendor?.name ?: x.quote.subject,
                    t(R.string.budget_and_quote, rs(cap), rs(x.total)),
                    tag = d?.let { Format.compact(it, true) },
                    tagTone = if (d?.isPositive == true) Tone.BAD else Tone.GOOD,
                    onClick = { go(Scr.S122, x.quote.subject) },
                )
            }
    }
}

/**
 * What another date would do to the prices that depend on the season. The percentages are the family's own guess and
 * stay as they enter them.
 */
@Composable
private fun Season() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S075)
    val p = papers() ?: return Loading(Scr.S075)
    val keys = listOf("venue", "stay", "decor", "photo", "music")
    val base =
        keys
            .mapNotNull { b.categoryLine(Catalogue.categoryId(b.wedding.id, it)) }
            .sumMoney { maxOf(it.sum.actual + it.committed, it.cap ?: Money.ZERO) }
    val month = b.wedding.startDate?.monthValue
    val peak = month in listOf(11, 12, 1, 2)
    val f =
        rememberForm("season") {
            mapOf(
                "peak" to (p.setting("season.peak") ?: "18"),
                "week" to (p.setting("season.week") ?: "10"),
                "off" to (p.setting("season.off") ?: "20"),
            )
        }
    fun part(k: String) = f.bp(k)?.let { base.percent(it) }
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    Page(
        Scr.S075,
        state = null,
        bottom = {
            MainButton(
                t(R.string.save_percentages),
                {
                    m.send(f, { shell.say(saved) }) { w, op ->
                        m.registry.saveAll(
                            w,
                            op,
                            listOf("peak", "week", "off").map { Setting(w, "season.$it", f[it].trim()) },
                        )
                    }
                },
                busy = m.busy,
            )
        },
    ) {
        block { Heading(t(R.string.seasonal_estimator), t(R.string.date_impact), t(R.string.season_note)) }
        block {
            Panel {
                Beside(gap = 0.dp) {
                    Txt(
                        listOf(
                                month?.let { Format.monthLong(it, LocalLang.current) } ?: t(R.string.date_open),
                                t(if (peak) R.string.peak_season else R.string.quiet_season),
                            )
                            .joinToString(" · "),
                        Wl.type.labelL,
                        modifier = Modifier.weight(1f),
                    )
                    if (peak) Tag("+" + pct(f.bp("peak")), Tone.WARN)
                }
                Txt(
                    if (peak) t(R.string.peak_adds, rs(part("peak"))) else t(R.string.quiet_is_cheaper),
                    Wl.type.body,
                    Wl.color.soft,
                )
            }
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.mid_week_tue_thu),
                        t(R.string.percent_less, pct(f.bp("week"))),
                        value = rs(part("week")?.let { -it }),
                        valueTone = Tone.GOOD,
                    )
                },
                {
                    Line(
                        t(R.string.off_peak_jul_sep),
                        t(R.string.percent_less, pct(f.bp("off"))),
                        value = rs(part("off")?.let { -it }),
                        valueTone = Tone.GOOD,
                    )
                },
            )
        }
        block {
            Panel(gap = 12.dp) {
                Caps(t(R.string.your_percentages))
                Beside(align = Alignment.Top) {
                    f.NumberBox("peak", t(R.string.peak), Modifier.weight(1f), after = "%", decimal = true)
                    f.NumberBox("week", t(R.string.weekday), Modifier.weight(1f), after = "%", decimal = true)
                    f.NumberBox("off", t(R.string.off_peak), Modifier.weight(1f), after = "%", decimal = true)
                }
            }
        }
    }
}

@Composable
private fun HiddenCosts() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S076)
    val l =
        b.expenses
            .filter { it.tax?.isPositive == true }
            .groupBy { b.rootOf(it.categoryId) }
            .mapValues { (_, e) -> e.sumMoney { it.tax!! } to e.mapNotNull { it.taxBp }.distinct() }
            .toList()
            .sortedByDescending { it.second.first }
    val extra = b.expenses.filter { e -> listOf("damage").any { b.rootOf(e.categoryId)?.key == it } }.sumMoney(b::net)
    Page(Scr.S076) {
        block {
            Figure(
                t(R.string.gst_service_and_levies),
                rs(b.taxRecorded + extra),
                t(R.string.share_of_spend, pct((b.taxRecorded + extra).basisPointsOf(b.total.actual))),
            )
        }
        if (l.isEmpty() && extra.isZero) block { Note(t(R.string.no_tax_yet)) }
        else
            rows(l, { it.first?.id ?: "-" }) { (c, x) ->
                Line(c.label(), x.second.joinToString(" / ") { pct(it) }, value = rs(x.first))
            }
        if (extra.isPositive)
            block { Rows({ Line(t(R.string.damage_and_penalties), value = rs(extra), valueTone = Tone.BAD) }) }
        block { MainButton(t(R.string.tax_ledger), { go(Scr.S113) }, kind = Kind.OUTLINE) }
    }
}

@Composable
private fun Approvals() {
    val m = model()
    val b = books() ?: return Loading(Scr.S077)
    val l = b.approvals
    val old = b.budgetChanges.filter { it.status != Approval.PENDING && it.requestedBy.isNotBlank() }
    var open by rememberSaveable { mutableStateOf(false) }
    val people = b.members.filter { !it.archived }
    val who = people.filter { it.role == MemberRole.APPROVER || it.role == MemberRole.OWNER }.map { it.name }
    var asked by rememberSaveable { mutableStateOf<String?>(null) }
    var yes by rememberSaveable { mutableStateOf(true) }
    Page(Scr.S077, bottom = { MainButton(t(R.string.request_a_change), { open = true }, icon = Sym.Add) }) {
        block { Heading(t(R.string.budget_approvals), t(R.string.joint_sign_off), t(R.string.approvals_note)) }
        block { m.Refusal() }
        if (l.isEmpty())
            block {
                Empty(Sym.FactCheck, t(R.string.nothing_waiting), t(R.string.nothing_waiting_note), actionIcon = null)
            }
        else
            cards(l, { it.id }) { x ->
                Panel {
                    Beside(gap = 0.dp) {
                        Txt(
                            "${x.reason} · ${b.category(x.categoryId).label()}",
                            Wl.type.labelL,
                            modifier = Modifier.weight(1f),
                        )
                        Txt(rs(x.amount, true), Wl.type.mono, Wl.color.bad)
                    }
                    Txt(
                        t(R.string.requested_by, x.requestedBy.ifBlank { "—" }, dayMonth(at(x.at))),
                        Wl.type.label,
                        Wl.color.soft,
                    )
                    Chips {
                        SmallButton(
                            t(R.string.approve),
                            {
                                yes = true
                                asked = x.id
                            },
                            Modifier.weight(1f),
                            Kind.PRIMARY,
                        )
                        SmallButton(
                            t(R.string.decline),
                            {
                                yes = false
                                asked = x.id
                            },
                            Modifier.weight(1f),
                        )
                    }
                }
            }
        if (old.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.decided)) }
            rows(old, { it.id }) { x ->
                Line(
                    x.reason,
                    listOf(b.category(x.categoryId).label(), x.decidedBy, dayMonth(x.decidedAt?.let(::at)))
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    value = rs(x.amount, true),
                    tag = t(if (x.status == Approval.APPLIED) R.string.approved else R.string.declined),
                    tagTone = if (x.status == Approval.APPLIED) Tone.GOOD else Tone.SOFT,
                )
            }
        }
    }
    asked?.let { id ->
        ChooseSheet(
            t(if (yes) R.string.who_approves else R.string.who_declines),
            (who.ifEmpty { people.map { it.name } } + t(R.string.me)).distinct().map { Option(it, it) },
            null,
            { asked = null },
        ) { n ->
            asked = null
            m.send { w, op -> m.ledger.decideCap(w, op, id, yes, n) }
        }
    }
    if (open) {
        val f = rememberForm("ask") { emptyMap() }
        Sheet(t(R.string.request_a_change), { open = false }) {
            f.Pick("category", t(R.string.category), categoryOptions(b, false))
            f.MoneyBox("amount", t(R.string.additional_amount))
            f.Text("reason", t(R.string.what_for))
            f.Pick("by", t(R.string.requested_by_), people.map { Option(it.name, it.name) }, none = t(R.string.me))
            f.OtherIssues("category", "amount", "reason", "by")
            val me = t(R.string.me)
            MainButton(
                t(R.string.send_request),
                {
                    val a = f.money("amount")
                    if (f["category"].isBlank()) f.issues = listOf(Issue(Problem.REQUIRED, "category"))
                    else if (a == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount"))
                    else
                        m.send(f, { open = false }) { w, op ->
                            m.ledger.requestCap(w, op, f["category"], a, f["reason"], f["by"].ifBlank { me })
                        }
                },
                kind = Kind.DARK,
                busy = m.busy,
            )
        }
    }
}

@Composable
private fun Locks() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S078)
    val c = roots(b).map { it.category }
    val f = rememberForm("locks") { c.associate { it.id to if (it.locked) "1" else "0" } }
    Page(
        Scr.S078,
        state = null,
        bottom = {
            MainButton(
                t(R.string.save_lock_rules),
                {
                    m.send(f, { go.back() }) { w, op ->
                        m.ledger.lockCategories(w, op, c.associate { it.id to f.flag(it.id) })
                    }
                },
                busy = m.busy,
            )
        },
    ) {
        block { Heading(t(R.string.category_freeze_and_lock), t(R.string.spend_guardrails), t(R.string.locks_note)) }
        block { f.OtherIssues() }
        rows(c, { it.id }) { x ->
            val a = b.categoryLine(x.id)?.sum?.actual
            SwitchLine(
                x.label(),
                f.flag(x.id),
                { f[x.id] = it },
                t(if (f.flag(x.id)) R.string.locked_at else R.string.flexible_at, rs(a)),
            )
        }
    }
}

@Composable
private fun Savings() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S079)
    val s = b.savings
    val under =
        roots(b).filter {
            it.cap != null && it.sum.entries > 0 && it.committed.isZero && it.sum.due.isZero && it.left!!.isPositive
        }
    Page(Scr.S079) {
        block {
            Figure(
                t(R.string.negotiated_savings),
                rs(s.sumMoney { it.second }),
                t(R.string.savings_note, s.size),
                tone = Tone.GOOD,
            )
        }
        if (s.isEmpty() && under.isEmpty())
            block {
                Empty(
                    Sym.Sell,
                    t(R.string.no_savings_yet),
                    t(R.string.no_savings_note),
                    t(R.string.vendor_quotes),
                    null,
                ) {
                    go(Scr.S121)
                }
            }
        else
            rows(s, { it.first.id }) { (c, a) ->
                Line(
                    b.vendor(c.vendorId)?.name ?: c.title,
                    c.title,
                    value = rs(a),
                    valueTone = Tone.GOOD,
                    onClick = { go(Scr.S123, c.vendorId) },
                )
            }
        if (under.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.finished_below_cap)) }
            rows(under, { "u" + it.category.id }) { x ->
                Line(x.category.label(), value = rs(x.left), valueTone = Tone.GOOD)
            }
        }
    }
}

/**
 * Shares of a whole budget, as starting points for the caps. They change the family's own budget, not the example
 * amounts.
 */
private class Plan(val name: Int, val guests: Int, val budget: Int, val split: List<Pair<String, Int>>)

private val PLANS =
    listOf(
        Plan(
            R.string.intimate_civil_and_dinner,
            80,
            500_000,
            listOf("catering" to 40, "venue" to 20, "attire" to 15, "photo" to 10, "legal" to 5),
        ),
        Plan(
            R.string.multi_day_interfaith,
            350,
            1_500_000,
            listOf("catering" to 30, "venue" to 22, "jewellery" to 15, "attire" to 10, "decor" to 8, "photo" to 5),
        ),
        Plan(
            R.string.destination_3_day_retreat,
            200,
            3_500_000,
            listOf("stay" to 30, "catering" to 25, "venue" to 12, "transport" to 10, "decor" to 8, "photo" to 5),
        ),
    )

@Composable
private fun Templates() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S080)
    var pick by rememberSaveable { mutableIntStateOf(-1) }
    val p = papers()
    Page(
        Scr.S080,
        state = null,
        bottom = { MainButton(t(R.string.customize_active_template), { go(Scr.S063) }, kind = Kind.OUTLINE) },
    ) {
        block {
            Heading(t(R.string.budget_templates), t(R.string.starter_blueprints), t(R.string.templates_budget_note))
        }
        block { m.Refusal() }
        rows(PLANS, { it.name }) { x ->
            val i = PLANS.indexOf(x)
            val on = p?.setting("budgetPlan") == i.toString()
            Line(
                t(x.name),
                t(R.string.guests_and_amount, x.guests, rs(x.budget.rupees)),
                tag = if (on) t(R.string.active) else null,
                tagTone = Tone.BAD,
                arrow = !on,
                onClick = { pick = i },
            )
        }
    }
    PLANS.getOrNull(pick)?.let { x ->
        val total = b.budget
        Ask(
            t(x.name),
            if (total == null) t(R.string.set_total_first)
            else
                x.split.joinToString("\n") { (k, s) ->
                    Catalogue.categories("")
                        .first { it.key == k }
                        .let { c -> c.name + "  " + rs(total.percent(s * 100)) }
                },
            t(if (total == null) R.string.set_a_total_budget else R.string.apply),
            {
                val i = pick
                if (total == null) go(Scr.S028)
                else
                    m.send(onDone = { go(Scr.S063) }) { w, op ->
                        val r =
                            m.ledger.setCaps(
                                w,
                                op,
                                x.split.associate { (k, s) -> Catalogue.categoryId(w, k) to total.percent(s * 100) },
                            )
                        if (r is com.wedledger.core.common.Outcome.Done)
                            m.registry.save(w, "$op:plan", Setting(w, "budgetPlan", i.toString()))
                        else r
                    }
            },
            { pick = -1 },
        )
    }
}

@Composable
private fun Reallocate() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S087)
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val best = roots(b).filter { it.cap != null }.maxByOrNull { (it.left!! - it.committed).paise }
    val worst = roots(b).filter { it.isOver }.maxByOrNull { -it.left!!.paise }
    val f =
        rememberForm("move") {
            mapOf(
                "from" to (best?.category?.id ?: ""),
                "to" to (worst?.category?.id ?: ""),
                "amount" to
                    Form.text(
                        worst
                            ?.let { minOf(-it.left!!, best?.left?.orZeroIfNegative() ?: Money.ZERO) }
                            ?.takeIf { it.isPositive }
                    ),
            )
        }
    val a = f.money("amount") ?: Money.ZERO
    val x = b.category(f["from"])
    val y = b.category(f["to"])
    Page(
        Scr.S087,
        bottom = {
            MainButton(
                t(R.string.apply_reallocation),
                {
                    if (x == null || y == null)
                        f.issues = listOf(Issue(Problem.REQUIRED, if (x == null) "from" else "to"))
                    else
                        m.send(
                            f,
                            {
                                shell.say(saved)
                                go.back()
                            },
                        ) { w, op ->
                            m.ledger.moveCap(w, op, x.id, y.id, a)
                        }
                },
                icon = Sym.SwapHoriz,
                kind = Kind.DARK,
                busy = m.busy,
            )
        },
    ) {
        block {
            f.Amount(
                "amount",
                t(R.string.transfer_surplus),
                listOf(5_000, 25_000, 50_000),
                t(R.string.total_stays, rs(b.budget)),
            )
        }
        block {
            Panel(gap = 12.dp) {
                f.Pick("from", t(R.string.from_under_budget), categoryOptions(b, false))
                if (x != null) Txt("${rs(x.cap)} → ${rs(x.cap?.minus(a))}", Wl.type.mono, Wl.color.good)
                f.Pick("to", t(R.string.to_needs_buffer), categoryOptions(b, false))
                if (y != null) Txt("${rs(y.cap)} → ${rs((y.cap ?: Money.ZERO) + a)}", Wl.type.mono, Wl.color.bad)
            }
        }
        block { f.OtherIssues("amount", "from", "to") }
    }
}

private val IDEAS =
    ListSpec(
        "savings",
        R.string.saving_idea,
        listOf(
            field(Field.What.TITLE, R.string.saving_idea, true),
            field(Field.What.AMOUNT, R.string.would_save, true),
            field(Field.What.DETAIL, R.string.note),
        ),
        listOf(
            ListState("idea", R.string.idea, Tone.SOFT),
            ListState("agreed", R.string.agreed, Tone.WARN),
            ListState("done", R.string.done, Tone.GOOD, true),
        ),
    )

@Composable
private fun Recovery() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S088)
    val p = plans() ?: return Loading(Scr.S088)
    val edit = rememberRegister(IDEAS, m)
    val over = roots(b).filter { it.isOver }
    val gap = maxOf(over.sumMoney { -it.left!! }, b.remaining?.let { -it } ?: Money.ZERO).orZeroIfNegative()
    val spare = roots(b).filter { it.cap != null && (it.left!! - it.committed).isPositive && it.sum.entries > 0 }
    val ideas = p.list(IDEAS.name)
    val help =
        (b.reserveLeft ?: Money.ZERO) +
            spare.sumMoney { it.left!! - it.committed } +
            ideas.sumMoney { it.amount ?: Money.ZERO }
    Page(Scr.S088, bottom = { MainButton(t(R.string.saving_idea), edit::add, icon = Sym.Add) }) {
        block {
            Figure(
                t(R.string.overrun_to_offset),
                rs(gap),
                t(
                    if (gap.isZero) R.string.no_overrun
                    else if (help >= gap) R.string.recoverable_note else R.string.not_recoverable_note,
                    rs(help),
                ),
                tag =
                    if (gap.isZero) t(R.string.on_track)
                    else t(if (help >= gap) R.string.recoverable else R.string.short_),
                tagTone = if (gap.isZero) Tone.GOOD else Tone.WARN,
                tone = if (gap.isZero) Tone.GOOD else Tone.ACCENT,
            )
        }
        if (over.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.over_their_cap)) }
            rows(over, { "o" + it.category.id }) { x ->
                Line(
                    x.category.label(),
                    value = rs(-x.left!!, true),
                    valueTone = Tone.BAD,
                    onClick = { go(Scr.S062, x.category.id) },
                )
            }
        }
        block(gap = 8) { SectionTitle(t(R.string.what_can_offset_it)) }
        block {
            Rows(
                {
                    Line(
                        t(R.string.contingency_reserve),
                        value = rs(b.reserveLeft),
                        valueTone = Tone.GOOD,
                        arrow = true,
                        onClick = { go(Scr.S068) },
                    )
                },
                *spare
                    .sortedByDescending { it.left }
                    .take(4)
                    .map { x ->
                        @Composable {
                            Line(
                                x.category.label(),
                                t(R.string.left_in_cap),
                                value = rs(x.left!! - x.committed),
                                valueTone = Tone.GOOD,
                                arrow = true,
                                onClick = { go(Scr.S087) },
                            )
                        }
                    }
                    .toTypedArray(),
            )
        }
        if (ideas.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.saving_ideas)) }
            rows(ideas, { it.id }) { x ->
                val s = IDEAS.state(x)!!
                Line(
                    x.title,
                    x.detail,
                    value = x.amount?.let { rs(-it) },
                    valueTone = Tone.GOOD,
                    tag = t(s.label),
                    tagTone = s.tone,
                    onClick = { edit.open(x) },
                )
            }
        }
    }
}

/**
 * A figure out of 100 from four plain questions, each worth 25: are the bills documented, is little cash without a
 * bill, are the categories within their caps, is the reserve untouched.
 */
@Composable
private fun Health() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S090)
    val n = b.expenses.size
    val capped = roots(b).filter { it.cap != null }
    val fine = capped.count { !it.isOver }
    val cashBp = b.unbilledCash.basisPointsOf(b.total.actual) ?: 0
    val used = b.wedding.reserve?.let(b.reserveDrawn::basisPointsOf)
    val points =
        listOf(
                if (n == 0) null else b.withDocument * 25 / n,
                if (n == 0) null else (25 - cashBp * 25 / 10_000),
                if (capped.isEmpty()) null else fine * 25 / capped.size,
                used?.let { 25 - it * 25 / 10_000 },
            )
            .filterNotNull()
    val score = if (points.isEmpty()) null else points.sum() * 100 / (points.size * 25)
    Page(Scr.S090) {
        block {
            Figure(
                t(R.string.budget_health_score),
                score?.let { "$it / 100" } ?: "—",
                t(R.string.health_note),
                tag =
                    score?.let { t(if (it >= 80) R.string.strong else if (it >= 50) R.string.fair else R.string.weak) },
                tagTone = if ((score ?: 0) >= 80) Tone.GOOD else if ((score ?: 0) >= 50) Tone.WARN else Tone.BAD,
            )
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.receipt_coverage),
                        value = "${b.withDocument} / $n",
                        valueTone = if (b.withDocument == n) Tone.GOOD else Tone.WARN,
                        arrow = true,
                        onClick = { go(Scr.S109) },
                    )
                },
                { Line(t(R.string.unbilled_cash_ratio), value = share(cashBp)) },
                {
                    Line(
                        t(R.string.categories_within_cap),
                        value = "$fine / ${capped.size}",
                        valueTone = if (fine == capped.size) Tone.GOOD else Tone.BAD,
                        arrow = true,
                        onClick = { go(Scr.S064) },
                    )
                },
                { Line(t(R.string.reserve_used), value = share(used)) },
            )
        }
    }
}
