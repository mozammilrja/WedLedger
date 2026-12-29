package com.wedledger.app.cloud

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.ui.*
import java.time.Instant
import java.time.ZoneId

@Composable
internal fun moment(at: Long): String {
    val z = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
    return day(z.toLocalDate()) + ", " + clock(z.toLocalTime())
}

/** Asks for something once when the page opens, and again when somebody else has signed in. */
@Composable
internal fun Asked(s: CloudState, key: Any?, look: () -> Unit) {
    LaunchedEffect(s.user?.uid, s.signedIn, key) { if (s.signedIn && key != null) look() }
}

/** Leads to signing in, or to the letter that has to be opened, as long as nothing can be synced. */
internal fun PageScope.signInFirst(s: CloudState, go: Go) = block {
    Panel(gap = 12.dp) {
        Txt(t(if (s.user == null) R.string.sign_in_to_sync else R.string.verify_first_title), Wl.type.title)
        Txt(
            t(if (s.user == null) R.string.sign_in_to_sync_note else R.string.verify_first),
            Wl.type.body,
            Wl.color.soft,
        )
        MainButton(
            t(if (s.user == null) R.string.sign_in else R.string.account_and_security),
            { go(if (s.user == null) Scr.A01 else Scr.A04) },
            icon = Sym.AccountCircle,
            enabled = s.there,
        )
    }
}

internal val Link.label
    get() =
        when (state) {
            "synced" -> if (pending > 0) R.string.sync_waiting else R.string.sync_done
            "reader" -> if (pending > 0) R.string.sync_conflict else R.string.sync_reader
            "conflict" -> R.string.sync_conflict
            "review" -> R.string.sync_review
            "quota" -> R.string.sync_quota
            "denied" -> R.string.sync_denied
            "auth" -> R.string.sync_auth
            "offline" -> R.string.sync_offline
            "failed" -> R.string.sync_failed
            else -> R.string.sync_waiting
        }

internal val Link.explanation
    get() =
        when (state) {
            "synced" -> R.string.sync_done_note
            "reader" -> if (pending > 0) R.string.sync_conflict_note else R.string.sync_reader_note
            "conflict" -> R.string.sync_conflict_note
            "review" -> R.string.sync_review_note
            "quota" -> R.string.sync_quota_note
            "denied" -> R.string.sync_denied_note
            "auth" -> R.string.sync_auth_note
            else -> R.string.sync_waiting_note
        }

@Composable
internal fun SyncPage() {
    val go = LocalGo.current
    val desk = desk()
    val s = desk.state.now()
    val b = books()
    val all = weddings()
    val m = model()
    val w = b?.wedding
    val l = s.link(w?.id)
    Asked(s, true) { desk.look(w?.id, Look.COPIES) }
    Page(Scr.SY01, title = t(R.string.family_cloud_sync)) {
        answers(s)
        if (!s.signedIn) signInFirst(s, go)
        else {
            if (s.outdated) block { Note(t(R.string.update_for_cloud), Sym.Info, Tone.INFO) }
            announcement(s)
            if (!s.settings.syncEnabled) block { Note(t(R.string.cloud_paused), Sym.CloudOff, Tone.WARN) }
            if (w != null && l == null) block { NotYet(w.title, s) { desk.start(w.id) } }
            if (w != null && l != null) {
                block { Status(w.title, l, s) { desk.sync(l) } }
                if (l.state == "reader" && l.pending == 0L)
                    block {
                        val here =
                            rememberAsk(
                                t(R.string.write_on_this_phone),
                                t(R.string.write_on_this_phone_note),
                                t(R.string.write_here),
                            ) {
                                desk.writeHere(l)
                            }
                        MainButton(t(R.string.write_on_this_phone), here, kind = Kind.OUTLINE, enabled = !s.busy)
                    }
                if (l.standing() == Standing.TROUBLE && l.state != "auth" || l.state == "reader" && l.pending > 0)
                    block { MainButton(t(R.string.look_at_conflicts), { go(Scr.SY02) }, kind = Kind.OUTLINE) }
            }
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.sync_history_and_conflicts),
                        icon = Sym.History,
                        arrow = true,
                        onClick = { go(Scr.SY02) },
                    )
                },
                {
                    Line(
                        t(R.string.quota_and_drive_backup),
                        icon = Sym.AddToDrive,
                        arrow = true,
                        onClick = { go(Scr.SY03) },
                    )
                },
                {
                    Line(
                        t(R.string.shared_family_members),
                        icon = Sym.Group,
                        arrow = true,
                        onClick = { go(Scr.CO02) },
                    )
                },
            )
        }
        if (s.signedIn) {
            val copies = s.copies.orEmpty().filter { c -> all.orEmpty().none { it.id == c.wedding } }
            if (copies.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.only_in_your_cloud)) }
                rows(copies, { it.project }) { c ->
                    Line(
                        t(R.string.ledger_of, moment(c.changed)),
                        t(R.string.c_steps_n, c.revision),
                        plainSub = true,
                        trailing = {
                            SmallButton(
                                t(R.string.bring_here),
                                {
                                    desk.restore(c) { id ->
                                        m.run {
                                            m.hub.choose(id)
                                            m.hub.preferences.change { it.copy(onboarded = true) }
                                            go.home()
                                        }
                                    }
                                },
                                kind = Kind.PRIMARY,
                                enabled = !s.busy,
                            )
                        },
                    )
                }
                block { Note(t(R.string.cloud_restored), Sym.Info) }
            }
        }
        if (l != null) block { StopSyncing(l, desk, s) }
    }
}

/** A sentence from whoever runs the cloud, for example that it is being looked after today. */
private fun PageScope.announcement(s: CloudState) {
    if (s.settings.messageEn.isNotBlank() || s.settings.messageHi.isNotBlank())
        block {
            val hindi = LocalLang.current == com.wedledger.core.model.Lang.HI
            val text = if (hindi) s.settings.messageHi.ifBlank { s.settings.messageEn } else s.settings.messageEn
            Note(text.ifBlank { s.settings.messageHi }, Sym.Info, Tone.INFO)
        }
}

/** Nothing goes up by itself: the owner of the books reads what will be where, and says yes. */
@Composable
private fun NotYet(title: String, s: CloudState, onStart: () -> Unit) {
    var sure by rememberSaveable { mutableStateOf(false) }
    Panel(gap = 12.dp) {
        Beside {
            Txt(title, Wl.type.title, modifier = Modifier.weight(1f))
            Tag(t(R.string.only_on_this_phone))
        }
        Txt(t(R.string.cloud_what_goes_up), Wl.type.body, Wl.color.soft)
        Txt(t(R.string.cloud_who_can_read), Wl.type.body, Wl.color.soft)
        CheckLine(t(R.string.cloud_i_agree), sure, { sure = it }, strike = false, choice = true)
        MainButton(
            t(R.string.start_syncing),
            onStart,
            icon = Sym.CloudSync,
            enabled = sure && s.settings.syncEnabled,
            busy = s.busy,
        )
    }
}

@Composable
private fun Status(title: String, l: Link, s: CloudState, onSync: () -> Unit) =
    Panel(gap = 12.dp) {
        Beside {
            Tag(
                if (l.pending > 0) t(R.string.changes_waiting_n, l.pending) else t(l.label),
                l.standing().tone,
                plain = true,
            )
            Txt(
                if (l.time > 0) t(R.string.last_sync, moment(l.time)) else t(R.string.not_synced_yet),
                Wl.type.label,
                Wl.color.soft,
                Modifier.weight(1f),
            )
        }
        Txt(title, Wl.type.headlineS)
        Txt(t(l.explanation), Wl.type.body, Wl.color.soft)
        if (!s.online) Note(t(R.string.no_connection_now), Sym.CloudOff)
        MainButton(
            t(R.string.sync_now),
            onSync,
            icon = Sym.Sync,
            enabled = s.online && s.settings.syncEnabled,
            busy = s.busy || s.running,
        )
    }

@Composable
private fun StopSyncing(l: Link, desk: CloudDesk, s: CloudState) {
    val here =
        rememberAsk(t(R.string.stop_syncing), t(R.string.stop_syncing_note), t(R.string.stop_)) { desk.stop(l, false) }
    val both =
        rememberAsk(
            t(R.string.delete_cloud_copy),
            t(R.string.delete_cloud_copy_note),
            t(R.string.delete),
            danger = true,
        ) {
            desk.stop(l, true)
        }
    Column {
        LinkText(t(R.string.stop_syncing), { if (!s.busy) here() }, tone = Tone.SOFT)
        LinkText(t(R.string.delete_cloud_copy), { if (!s.busy) both() })
    }
}

/** The part of the app a table belongs to, for people who don't know tables. */
internal fun partOf(table: String): Int =
    when (table) {
        "expenses",
        "expense_lines",
        "expense_splits",
        "payments",
        "allocations",
        "refunds",
        "credits",
        "deposits",
        "deposit_ends",
        "accounts",
        "transfers",
        "loans",
        "loan_repayments",
        "reimbursements",
        "milestones",
        "budget_changes",
        "categories" -> R.string.money
        "vendors",
        "contracts",
        "quotes",
        "quote_lines" -> R.string.vendors
        "households",
        "guests",
        "invites",
        "seating_tables",
        "dispatches" -> R.string.guests
        "gifts",
        "contributions",
        "contribution_receipts" -> R.string.gifts
        "grocery_items",
        "grocery_groups",
        "pack_sizes",
        "stores",
        "needs",
        "purchases",
        "purchase_lines",
        "stock_moves",
        "reservations",
        "supplier_rates",
        "dishes",
        "recipe_lines",
        "workers",
        "attendance",
        "wage_bills",
        "rentals" -> R.string.groceries_and_stock
        "ceremonies",
        "weddings" -> R.string.ceremonies
        "tasks",
        "register" -> R.string.tasks
        "documents" -> R.string.papers
        "mahr",
        "mahr_payments" -> R.string.private_records
        else -> R.string.other_entries
    }

@Composable
internal fun HistoryPage() {
    val go = LocalGo.current
    val desk = desk()
    val s = desk.state.now()
    val w = books()?.wedding
    val l = s.link(w?.id)
    val torn = l != null && (l.state == "conflict" || l.state == "reader" && l.pending > 0)
    Asked(s, l?.takeIf { torn }?.revision) { desk.look(w?.id, Look.CLASHES) }
    // Which side counts, record by record. Without a word this phone's version stays.
    val choice = rememberForm("clashes") { emptyMap() }
    Page(
        Scr.SY02,
        title = t(if (torn) R.string.sync_conflicts else R.string.sync_history),
        bottom =
            if (!torn || s.clashes == null) null
            else
                ({
                    MainButton(
                        t(R.string.join_both_sides),
                        {
                            desk.settle(
                                l,
                                s.clashes.map { it.key }.filterNot { choice.flag(it.table + it.key) }.toSet(),
                            )
                        },
                        busy = s.busy,
                    )
                }),
    ) {
        answers(s)
        if (!s.signedIn) signInFirst(s, go)
        else if (l == null) block { Note(t(R.string.nothing_synced_yet)) }
        else {
            if (torn) {
                block { Note(t(R.string.sync_conflict_note), Sym.Warning, Tone.WARN) }
                val c = s.clashes
                if (c != null) {
                    block(gap = 8) { SectionTitle(t(R.string.conflicts_n, c.size)) }
                    if (c.isEmpty()) block { Note(t(R.string.no_record_changed_twice), Sym.CheckCircle, Tone.GOOD) }
                    cards(c, { it.key.table + it.key.key }) { x ->
                        ClashCard(x, choice.flag(x.key.table + x.key.key)) { choice[x.key.table + x.key.key] = it }
                    }
                }
                block {
                    val take =
                        rememberAsk(
                            t(R.string.take_everything_from_the_cloud),
                            t(R.string.take_everything_note, l.pending),
                            t(R.string.take_from_cloud),
                            danger = true,
                        ) {
                            desk.takeCloud(l)
                        }
                    LinkText(t(R.string.take_everything_from_the_cloud), { if (!s.busy) take() })
                }
            }
            val waiting =
                s.waiting[l.project].orEmpty().groupBy { partOf(it.first) }.map { (k, v) -> k to v.sumOf { it.second } }
            if (waiting.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.still_to_be_sent)) }
                rows(waiting, { "w" + it.first }) { (name, n) -> Line(t(name), value = n.toString()) }
            }
            block(gap = 8) { SectionTitle(t(R.string.recent_sync_log)) }
            val log = s.log[l.project].orEmpty()
            if (log.isEmpty()) block { Note(t(R.string.not_synced_yet)) }
            else
                rows(log, { "h${it.revision}${it.sent}${it.at}" }) { x ->
                    Line(
                        t(if (x.sent) R.string.records_sent_n else R.string.records_received_n, x.rows),
                        moment(x.at),
                        plainSub = true,
                        icon = Sym.Sync,
                        iconTone = Tone.GOOD,
                    )
                }
        }
    }
}

@Composable
private fun ClashCard(x: Clash, cloud: Boolean, onCloud: (Boolean) -> Unit) =
    Panel(gap = 12.dp) {
        Beside {
            Txt(x.title.ifEmpty { t(partOf(x.key.table)) }, Wl.type.title, modifier = Modifier.weight(1f))
            Tag(t(partOf(x.key.table)))
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
            for ((v, name) in listOf(x.here to R.string.this_phone, x.there to R.string.in_the_cloud)) StatTile(
                t(name),
                if (v.gone) t(R.string.deleted_) else v.amount?.let { rs(it) } ?: t(R.string.changed_),
                Modifier.weight(1f).fillMaxHeight(),
            )
        }
        val times = listOf(x.here.at, x.there.at)
        if (times.all { it != null })
            Txt(t(R.string.edited_at_both, moment(times[0]!!), moment(times[1]!!)), Wl.type.label, Wl.color.soft)
        Chips {
            Chip(t(R.string.keep_mine), !cloud, { onCloud(false) })
            Chip(t(R.string.use_cloud), cloud, { onCloud(true) })
        }
    }

@Composable
internal fun BackupPage() {
    val s = desk().state.now()
    val l = s.link(books()?.wedding?.id)
    Page(Scr.SY03, title = t(R.string.backup_and_quota)) {
        answers(s)
        if (l?.state == "quota")
            block {
                Panel(tone = Tone.WARN) {
                    Icon(Sym.CloudOff, 20.dp, Wl.color.onWarnBox)
                    Txt(t(R.string.daily_limit_reached), Wl.type.title, Wl.color.onWarnBox)
                    Txt(t(R.string.daily_limit_note), Wl.type.body, Wl.color.onWarnBox)
                }
            }
        else
            block {
                Panel {
                    Txt(t(R.string.free_quota), Wl.type.title)
                    Txt(t(R.string.free_quota_note), Wl.type.body, Wl.color.soft)
                }
            }
        block {
            Panel(gap = 12.dp) {
                Txt(t(R.string.google_drive_backup_title), Wl.type.titleL)
                Txt(t(R.string.google_drive_note), Wl.type.body, Wl.color.soft)
                DrivePanel()
            }
        }
    }
}
