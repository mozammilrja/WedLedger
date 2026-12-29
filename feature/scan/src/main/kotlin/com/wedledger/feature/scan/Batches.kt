package com.wedledger.feature.scan

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Outcome
import com.wedledger.core.data.*
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.reading.*
import com.wedledger.core.scan.*
import com.wedledger.core.ui.*

internal fun Screens.batches() {
    screen(Scr.S323) { Batch(it) }
    screen(Scr.S324) { Many() }
    screen(Scr.S325) { Trouble(it) }
    screen(Scr.S326) { Approve(it) }
    screen(Scr.S327) { Folders() }
    screen(Scr.S328) { Summary(it) }
}

private fun List<Scan>.of(batch: String?) = if (batch.isNullOrBlank()) this else filter { it.batch == batch }

/** The pile of papers that is being worked through. [arg] is one batch, or nothing for everything that is open. */
@Composable
private fun Batch(arg: String?) {
    val go = LocalGo.current
    val p = papers() ?: return Loading(Scr.S323)
    val desk = scanner().desk
    val busy = desk.now.now()
    val l =
        p.scans
            .of(arg)
            .let { x ->
                if (arg == null)
                    x.filter { it.status in setOf(ScanStatus.NEW, ScanStatus.REVIEW, ScanStatus.UNREADABLE) }
                else x
            }
            .sortedBy { it.at }
    val read = l.count { it.status != ScanStatus.NEW }
    val waiting = l.count { it.status == ScanStatus.NEW }
    val bad = l.count { it.status == ScanStatus.UNREADABLE }
    LaunchedEffect(waiting > 0) { if (waiting > 0) desk.read() }
    Page(
        Scr.S323,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.add_more), { go(Scr.S324) }, it, Sym.Add, Kind.OUTLINE) },
                {
                    MainButton(
                        t(R.string.check_and_enter),
                        { go(Scr.S326, arg) },
                        it,
                        Sym.DoneAll,
                        enabled = l.any { it.status == ScanStatus.REVIEW },
                    )
                },
            )
        },
    ) {
        block {
            Figure(t(R.string.high_volume_post_event_capture), t(R.string.papers_n, l.size), t(R.string.batch_note)) {
                if (l.isNotEmpty()) Meter(read / l.size.toFloat() to Tone.DARK)
            }
        }
        if (busy != null) block { Reading(busy) }
        block {
            Rows(
                {
                    Line(
                        t(R.string.read_),
                        value = "$read / ${l.size}",
                        valueTone = if (waiting == 0) Tone.GOOD else Tone.PLAIN,
                    )
                },
                { Line(t(R.string.waiting_to_be_read), value = waiting.toString()) },
                if (bad > 0)
                    ({
                        Line(
                            t(R.string.couldnt_be_read),
                            value = bad.toString(),
                            valueTone = Tone.BAD,
                            arrow = true,
                            onClick = { go(Scr.S325, null) },
                        )
                    })
                else null,
            )
        }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.DynamicFeed,
                    t(R.string.no_papers_waiting),
                    t(R.string.nothing_to_check_note),
                    t(R.string.many_papers_at_once),
                    Sym.Add,
                ) {
                    go(Scr.S324)
                }
            }
        else rows(l, { it.id }) { ScanLine(it) }
        if (arg != null && l.isNotEmpty())
            block { Rows({ Line(t(R.string.summary_of_this_batch), arrow = true, onClick = { go(Scr.S328, arg) }) }) }
        block { Note(t(R.string.goes_on_in_background), Sym.Info) }
    }
}

/** Many files at once. Each is a paper of its own; photos that belong together can be joined before reading. */
@Composable
private fun Many() {
    val go = LocalGo.current
    val m = model()
    val desk = scanner().desk
    val b = books() ?: return Loading(Scr.S324)
    val c = androidx.compose.ui.platform.LocalContext.current
    val shell = LocalShell.current
    val failed = t(R.string.document_failed)
    var uris by rememberSaveable { mutableStateOf<List<Uri>>(emptyList()) }
    /** Files that belong to the one before them. */
    var joined by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    val files = pickFiles { uris = (uris + it).distinct() }
    val photos = pickPictures { uris = (uris + it).distinct() }
    val info = remember(uris) { uris.associateWith { u -> desk.incoming(u).let { it.name to it.mime } } }
    val groups =
        remember(uris, joined) {
            uris.fold(ArrayList<ArrayList<Uri>>()) { g, u ->
                if (g.isNotEmpty() && u.toString() in joined) g.last() += u else g += arrayListOf(u)
                g
            }
        }
    fun start() {
        if (busy) return
        busy = true
        m.run {
            val w = b.wedding
            val batch = newId().take(8)
            var bad = 0
            for (g in groups) if (
                desk.begin(w.id, w.mode.defaultSide, null, g.map(desk::incoming), batch) !is Outcome.Done
            )
                bad++
            desk.read()
            busy = false
            if (bad > 0) shell.say(failed)
            uris = emptyList()
            go.instead(Scr.S323, batch)
        }
    }
    Page(
        Scr.S324,
        bottom = {
            MainButton(
                if (groups.isEmpty()) t(R.string.choose_files_first) else t(R.string.read_n_papers, groups.size),
                ::start,
                icon = Sym.DocumentScanner,
                busy = busy,
                enabled = groups.isNotEmpty(),
            )
        },
    ) {
        block { Figure(t(R.string.multi_file_ingestion), t(R.string.files_n, uris.size), t(R.string.many_note)) }
        block {
            Chips {
                SmallButton(t(R.string.photos), photos, icon = Sym.PhotoLibrary, kind = Kind.OUTLINE)
                SmallButton(t(R.string.files_and_pdf), files, icon = Sym.DriveFolderUpload, kind = Kind.OUTLINE)
                if (uris.isNotEmpty())
                    SmallButton(
                        t(R.string.start_over),
                        {
                            uris = emptyList()
                            joined = emptyList()
                        },
                        kind = Kind.OUTLINE,
                    )
            }
        }
        if (uris.isNotEmpty()) {
            block {
                Rows(
                    { Line("PDF", value = info.values.count { it.second == "application/pdf" }.toString()) },
                    {
                        Line(
                            t(R.string.photos),
                            value = info.values.count { it.second != "application/pdf" }.toString(),
                        )
                    },
                    { Line(t(R.string.papers), value = groups.size.toString()) },
                )
            }
            rows(uris, { it.toString() }) { u ->
                val k = u.toString()
                val x = info[u]
                Line(
                    x?.first?.ifBlank { null } ?: t(R.string.photo),
                    if (k in joined) t(R.string.joined_to_above) else null,
                    plainSub = true,
                    icon = if (x?.second == "application/pdf") Sym.PictureAsPdf else Sym.Image,
                    iconTone = Tone.SOFT,
                    trailing = {
                        if (u != uris.first())
                            RoundButton(
                                if (k in joined) Sym.LinkOff else Sym.Link,
                                t(if (k in joined) R.string.separate_paper else R.string.belongs_to_above),
                                { joined = if (k in joined) joined - k else joined + k },
                                edge = false,
                            )
                        RoundButton(
                            Sym.Close,
                            t(R.string.remove),
                            {
                                uris = uris - u
                                joined = joined - k
                            },
                            edge = false,
                        )
                    },
                )
            }
        } else
            block {
                Empty(
                    Sym.DriveFolderUpload,
                    t(R.string.no_files_chosen),
                    t(R.string.no_files_chosen_note),
                    actionIcon = null,
                )
            }
        block { Note(t(R.string.pick_note), Sym.Info) }
    }
}

/** Papers that couldn't be read, why, and every way out. The photo is never lost. */
@Composable
private fun Trouble(arg: String?) {
    val go = LocalGo.current
    val m = model()
    val desk = scanner().desk
    val p = papers() ?: return Loading(Scr.S325)
    val busy = desk.now.now()
    val all = p.scans
    val l =
        all.filter { it.status == ScanStatus.UNREADABLE && (arg == null || it.id == arg) }
            .ifEmpty { all.filter { it.status == ScanStatus.UNREADABLE } }
    val a = LocalActions.current
    val open = all.count { it.status != ScanStatus.POSTED && it.status != ScanStatus.DISCARDED }
    Page(
        Scr.S325,
        bottom = {
            MainButton(
                t(R.string.read_all_again),
                { m.run { l.forEach { desk.again(it) } } },
                icon = Sym.Refresh,
                kind = Kind.OUTLINE,
                busy = busy != null,
                enabled = l.isNotEmpty(),
            )
        },
    ) {
        block {
            Figure(
                t(R.string.resilient_worker_pipeline),
                if (l.isEmpty()) t(R.string.all_read) else t(R.string.papers_n, l.size),
                t(if (l.isEmpty()) R.string.all_read_note else R.string.trouble_note),
                tone = if (l.isEmpty()) Tone.GOOD else Tone.WARN,
            )
        }
        if (busy != null) block { Reading(busy) }
        if (l.isEmpty())
            block {
                Rows({
                    Line(
                        t(R.string.waiting_for_a_look),
                        value = open.toString(),
                        arrow = true,
                        onClick = { go(Scr.S316) },
                    )
                })
            }
        else
            cards(l, { it.id }) { s ->
                val d = p.document(s.documentIds.firstOrNull())
                val drop =
                    rememberAsk(t(R.string.drop_this_scan), t(R.string.drop_this_scan_note), t(R.string.drop_), true) {
                        m.run { desk.discard(s) }
                    }
                Panel(padding = PaddingValues(12.dp)) {
                    Beside(gap = 12.dp, align = Alignment.Top) {
                        if (d != null) a.Thumbnail(d, androidx.compose.ui.Modifier.size(72.dp, 92.dp), 300)
                        Column(androidx.compose.ui.Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                            Txt(
                                t(
                                    when (s.error) {
                                        "blurred" -> R.string.it_is_blurred
                                        "dark" -> R.string.it_is_too_dark
                                        "empty" -> R.string.no_text_found
                                        "missing" -> R.string.picture_is_missing
                                        "memory" -> R.string.picture_too_large
                                        else -> R.string.reading_failed
                                    }
                                ),
                                Wl.type.labelL,
                            )
                            Txt(
                                t(
                                    when (s.error) {
                                        "blurred",
                                        "dark" -> R.string.better_photo_note
                                        "empty" -> R.string.no_text_note
                                        else -> R.string.try_again_note
                                    }
                                ),
                                Wl.type.body,
                                Wl.color.soft,
                            )
                        }
                    }
                    Chips {
                        SmallButton(t(R.string.crop_and_turn), { go(Scr.S303, s.id) }, icon = Sym.Crop)
                        SmallButton(t(R.string.improve_the_picture), { go(Scr.S304, s.id) }, icon = Sym.AutoFixHigh)
                        SmallButton(t(R.string.photograph_again), { go(Scr.S302, "p:${s.id}") }, icon = Sym.PhotoCamera)
                        SmallButton(t(R.string.type_it), { go(Scr.X04, s.id) }, icon = Sym.Edit)
                        SmallButton(t(R.string.drop_), drop, icon = Sym.Delete, kind = Kind.OUTLINE)
                    }
                }
            }
        block {
            Rows({
                Line(
                    t(R.string.progress_is_kept),
                    t(R.string.progress_is_kept_note),
                    plainSub = true,
                    tag = t(R.string.saved_),
                    tagTone = Tone.GOOD,
                )
            })
        }
        block { Note(t(R.string.urdu_note), Sym.Info) }
    }
}

/**
 * All bills that prove themselves, entered with one tap. Everything with a doubt stays behind and is looked at one by
 * one.
 */
@Composable
private fun Approve(arg: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S326)
    val p = papers() ?: return Loading(Scr.S326)
    val shell = LocalShell.current
    val l =
        remember(p, b, arg) {
            p.scans
                .of(arg)
                .filter { it.status == ScanStatus.REVIEW }
                .sortedBy { it.at }
                .map { s ->
                    val r = s.reading
                    Open(s, r, b, p, Links.of(s, r, b, p))
                }
        }
    fun held(o: Open): Int? =
        when {
            o.s.kind !in BILLS -> R.string.held_other_kind
            o.amount == null -> R.string.held_no_amount
            o.l.twins.any { it.sure >= 60 } -> R.string.held_double
            o.flags > 0 -> R.string.held_unsure
            o.r.value("adds") != "1" -> R.string.held_not_checked
            o.vendorId == null -> R.string.held_no_vendor
            o.categoryId == null -> R.string.held_no_category
            Links.date(o.r) == null -> R.string.held_no_date
            o.s.kind == ScanKind.GROCERY_BILL -> R.string.held_groceries
            else -> null
        }
    val good = l.filter { held(it) == null }
    val rest = l.filter { held(it) != null }
    var off by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val on = good.filter { it.s.id !in off }
    var last by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val learn = prefs().learnFromScans
    fun post() = m.run {
        var ok = 0
        var bad = 0
        val op = newId()
        for (o in on) {
            val w = b.wedding.id
            val e =
                Expense(
                    "scan-" + o.s.id,
                    w,
                    o.r.chosen["side"]?.let { Side.valueOf(it) } ?: b.wedding.mode.defaultSide,
                    b.vendor(o.vendorId)!!.name,
                    o.amount!!,
                    Links.date(o.r)!!,
                    o.categoryId!!,
                    o.ceremonyId,
                    o.vendorId,
                    o.l.contract?.id,
                    invoiceNo = o.r.value("invoice"),
                    tax = money(o.r.value("tax"))?.takeIf { it.isPositive },
                    billed = true,
                )
            if (
                m.ledger.postScan(
                    w,
                    "$op:${o.s.id}",
                    o.s.id,
                    NewExpense(e),
                    if (learn) ScanRule(newId(), w, Links.pattern(o.r), o.vendorId, o.categoryId) else null,
                ) is Outcome.Done
            )
                ok++
            else bad++
        }
        last = ok to bad
    }
    Page(
        Scr.S326,
        bottom = {
            MainButton(
                t(R.string.enter_n_bills, on.size),
                ::post,
                icon = Sym.DoneAll,
                busy = m.busy,
                enabled = on.isNotEmpty(),
            )
        },
    ) {
        block { Figure(t(R.string.verified_batch_total), rs(on.sumMoney { it.amount!! }), t(R.string.approve_note)) }
        last?.let { (ok, bad) ->
            block {
                Note(
                    t(R.string.entered_n, ok) + if (bad > 0) " " + t(R.string.refused_n, bad) else "",
                    if (bad > 0) Sym.Warning else Sym.CheckCircle,
                    if (bad > 0) Tone.WARN else Tone.GOOD,
                )
            }
        }
        if (good.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.ready_to_enter)) }
            rows(good, { it.s.id }) { o ->
                CheckLine(
                    o.name,
                    o.s.id !in off,
                    { x -> off = if (x) off - o.s.id else off + o.s.id },
                    listOf(b.category(o.categoryId).label(), dayMonth(Links.date(o.r))).joinToString(" · "),
                    tag = rs(o.amount),
                    tagTone = Tone.DARK,
                    strike = false,
                )
            }
        }
        if (rest.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.needs_a_look)) }
            rows(rest, { it.s.id }) { o ->
                Line(
                    o.name.ifBlank { o.s.kind.label() },
                    t(held(o)!!),
                    plainSub = true,
                    value = o.amount?.let { rs(it) },
                    onClick = {
                        if (held(o) == R.string.held_double)
                            go(Scr.S330, "${o.s.id}:${o.l.twins.first().kind}:${o.l.twins.first().id}")
                        else go.check(o.s)
                    },
                )
            }
        }
        if (l.isEmpty())
            block { Empty(Sym.DoneAll, t(R.string.all_checked), t(R.string.nothing_to_check_note), actionIcon = null) }
        block { Note(t(R.string.entered_unpaid_note), Sym.Info) }
    }
}

@Composable
private fun Folders() {
    val go = LocalGo.current
    val m = model()
    val a = LocalActions.current
    val watch = scanner().watch
    val prefs = prefs()
    var turn by remember { mutableIntStateOf(0) }
    val l by produceState<List<Watched>>(emptyList(), turn) { value = watch.list() }
    var found by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
            if (u != null) {
                watch.add(u)
                turn++
            }
        }
    Page(
        Scr.S327,
        bottom = {
            ButtonPair(
                {
                    MainButton(
                        t(R.string.add_folder),
                        {
                            a.leavingForPicker()
                            pick.launch(null)
                        },
                        it,
                        Sym.CreateNewFolder,
                        Kind.OUTLINE,
                    )
                },
                {
                    MainButton(
                        t(R.string.look_now),
                        {
                            busy = true
                            m.run {
                                found = watch.look()
                                busy = false
                                turn++
                            }
                        },
                        it,
                        Sym.Refresh,
                        busy = busy,
                        enabled = l.isNotEmpty(),
                    )
                },
            )
        },
    ) {
        block {
            Figure(t(R.string.local_directory_automation), t(R.string.folders_n, l.size), t(R.string.folders_note))
        }
        found?.let { n ->
            block {
                Note(
                    if (n == 0) t(R.string.nothing_new) else t(R.string.new_papers_n, n),
                    if (n == 0) Sym.Info else Sym.CheckCircle,
                    if (n == 0) null else Tone.GOOD,
                    action = if (n == 0) null else ({ SmallButton(t(R.string.look), { go(Scr.S323) }) }),
                )
            }
        }
        if (l.isEmpty())
            block { Empty(Sym.FolderSpecial, t(R.string.no_folder_yet), t(R.string.no_folder_note), actionIcon = null) }
        else
            rows(l, { it.uri.toString() }) { x ->
                Line(
                    x.name,
                    t(if (x.reachable) R.string.found_there_n else R.string.folder_is_gone, x.found),
                    plainSub = true,
                    icon = Sym.Folder,
                    iconTone = Tone.SOFT,
                    tag = t(if (x.reachable) R.string.watching else R.string.off),
                    tagTone = if (x.reachable) Tone.GOOD else Tone.BAD,
                    trailing = {
                        RoundButton(
                            Sym.Close,
                            t(R.string.remove),
                            {
                                watch.remove(x.uri)
                                turn++
                            },
                            edge = false,
                        )
                    },
                )
            }
        block {
            Rows({
                Line(
                    t(R.string.checked_before_entering),
                    t(if (prefs.postSureScans) R.string.sure_ones_enter_note else R.string.always_checked_note),
                    plainSub = true,
                    tag = t(if (prefs.postSureScans) R.string.mostly else R.string.always),
                    tagTone = if (prefs.postSureScans) Tone.WARN else Tone.GOOD,
                    onClick = { go(Scr.S339) },
                )
            })
        }
        block { Note(t(R.string.folder_only_reads), Sym.ShieldLock) }
    }
}

/** What became of a batch, with the fingerprint of every paper, to be kept with the books. */
@Composable
private fun Summary(arg: String?) {
    val go = LocalGo.current
    val a = LocalActions.current
    val p = papers() ?: return Loading(Scr.S328)
    val b = books() ?: return Loading(Scr.S328)
    val batches =
        p.scans
            .filter { it.batch.isNotBlank() }
            .groupBy { it.batch }
            .entries
            .sortedByDescending { e -> e.value.maxOf { it.at } }
    val id = arg ?: batches.firstOrNull()?.key
    val l = p.scans.filter { it.batch == id && id != null }.sortedBy { it.at }
    val done = l.filter { it.status == ScanStatus.POSTED }
    val sum = done.mapNotNull { b.expense(it.resultId)?.amount }.sumMoney { it }
    val lang = LocalLang.current
    val text =
        l.joinToString("\n") { s ->
            val r = s.reading
            listOf(
                    s.status.name,
                    s.kind.name,
                    r.value("vendor"),
                    r.value("invoice"),
                    r.value("date"),
                    Links.amount(r)?.let { rs(it) } ?: "",
                    s.documentIds.joinToString("+") { d -> p.document(d)?.sha256?.take(16).orEmpty() },
                )
                .joinToString(" | ")
        }
    Page(
        Scr.S328,
        bottom = {
            MainButton(
                t(R.string.share_),
                { a.share(text) },
                icon = Sym.Share,
                kind = Kind.OUTLINE,
                enabled = l.isNotEmpty(),
            )
        },
    ) {
        block {
            Figure(
                t(R.string.batch_named, id ?: "—"),
                t(R.string.entered_n, done.size),
                if (l.isEmpty()) t(R.string.no_batch_yet) else rs(sum),
            )
        }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.History,
                    t(R.string.no_batch_yet),
                    t(R.string.nothing_to_check_note),
                    t(R.string.many_papers_at_once),
                    Sym.Add,
                ) {
                    go(Scr.S324)
                }
            }
        else {
            block {
                Rows(
                    {
                        Line(
                            t(R.string.into_the_ledger),
                            value = done.count { it.resultKind == "expense" || it.resultKind == "purchase" }.toString(),
                            valueTone = Tone.GOOD,
                        )
                    },
                    { Line(t(R.string.payments), value = done.count { it.resultKind == "payment" }.toString()) },
                    {
                        Line(
                            t(R.string.into_the_gift_register),
                            value = done.count { it.resultKind == "gift" }.toString(),
                        )
                    },
                    {
                        Line(
                            t(R.string.still_to_check),
                            value =
                                l.count {
                                        it.status == ScanStatus.REVIEW ||
                                            it.status == ScanStatus.UNREADABLE ||
                                            it.status == ScanStatus.NEW
                                    }
                                    .toString(),
                            valueTone = Tone.WARN,
                            onClick = { go(Scr.S323, id) },
                        )
                    },
                    { Line(t(R.string.dropped), value = l.count { it.status == ScanStatus.DISCARDED }.toString()) },
                )
            }
            rows(l, { it.id }) { s ->
                val x = p.document(s.documentIds.firstOrNull())
                Line(
                    s.reading.value("vendor").ifEmpty { s.kind.label() },
                    listOfNotNull(
                            Format.time(
                                java.time.Instant.ofEpochMilli(s.updatedAt)
                                    .atZone(java.time.ZoneId.systemDefault())
                                    .toLocalTime(),
                                lang,
                            ),
                            x?.sha256?.take(12)?.let { "SHA-256 $it…" },
                        )
                        .joinToString(" · "),
                    value = Links.amount(s.reading)?.let { rs(it) },
                    onClick = { go.check(s) },
                )
            }
        }
        if (batches.size > 1) {
            block(gap = 8) { SectionTitle(t(R.string.earlier_batches)) }
            rows(batches.filter { it.key != id }.take(10), { it.key }) { (k, x) ->
                Line(
                    t(R.string.batch_named, k),
                    t(R.string.papers_n, x.size),
                    arrow = true,
                    onClick = { go(Scr.S328, k) },
                )
            }
        }
    }
}
