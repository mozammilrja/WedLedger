package com.wedledger.feature.scan

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.wedledger.core.camera.CodeScanner
import com.wedledger.core.camera.PaperView
import com.wedledger.core.camera.hasCamera
import com.wedledger.core.camera.rememberPaperCamera
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Outcome
import com.wedledger.core.common.Problem
import com.wedledger.core.common.issues
import com.wedledger.core.data.*
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.reading.*
import com.wedledger.core.scan.*
import com.wedledger.core.ui.*
import kotlin.math.abs

fun Screens.scan() {
    screen(Scr.S301) { Hub() }
    screen(Scr.S302) { Camera(it) }
    screen(Scr.S303) { Crop(it) }
    screen(Scr.S304) { Enhance(it) }
    screen(Scr.S305) { Pages(it) }
    screen(Scr.S306) { Import(it) }
    screen(Scr.S307) { Slip(it) }
    screen(Scr.S308) { Envelope(it) }
    checking()
    batches()
    doubles()
    voice()
    rules()
    fallbacks()
}

@Composable
private fun Hub() {
    val go = LocalGo.current
    val p = papers()
    val desk = scanner().desk
    val busy = desk.now.now()
    val l = p?.scans.orEmpty()
    val open = l.count { it.status == ScanStatus.REVIEW }
    val bad = l.count { it.status == ScanStatus.UNREADABLE }
    val waiting = l.count { it.status == ScanStatus.NEW }
    LaunchedEffect(waiting > 0) { if (waiting > 0) desk.read() }
    Page(
        Scr.S301,
        brand = true,
        back = null,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.choose_a_file), { go(Scr.S306) }, it, Sym.UploadFile, Kind.OUTLINE) },
                { MainButton(t(R.string.open_camera), { go(Scr.S302) }, it, Sym.PhotoCamera) },
            )
        },
    ) {
        block {
            Figure(
                t(R.string.on_device_document_intelligence),
                if (open > 0) t(R.string.to_check_n, open) else "English + हिन्दी",
                t(R.string.scan_hub_note),
                onClick = if (open > 0) ({ go(Scr.S316) }) else null,
            )
        }
        if (busy != null) block { Reading(busy) { go(Scr.S323) } }
        if (open + bad + waiting > 0)
            block {
                Rows(
                    if (open > 0)
                        ({
                            Line(
                                t(R.string.waiting_for_a_look),
                                tag = open.toString(),
                                tagTone = Tone.WARN,
                                icon = Sym.FactCheck,
                                iconTone = Tone.WARN,
                                onClick = { go(Scr.S316) },
                            )
                        })
                    else null,
                    if (bad > 0)
                        ({
                            Line(
                                t(R.string.couldnt_be_read),
                                tag = bad.toString(),
                                tagTone = Tone.BAD,
                                icon = Sym.Error,
                                iconTone = Tone.BAD,
                                onClick = { go(Scr.S325) },
                            )
                        })
                    else null,
                    if (waiting > 0)
                        ({
                            Line(
                                t(R.string.waiting_to_be_read),
                                tag = waiting.toString(),
                                icon = Sym.Schedule,
                                iconTone = Tone.SOFT,
                                onClick = { go(Scr.S323) },
                            )
                        })
                    else null,
                )
            }
        block(gap = 8) { SectionTitle(t(R.string.what_lies_before_you)) }
        block {
            Rows(
                *listOf(
                        Triple("bill", R.string.vendor_bill_and_gst_invoice, Sym.ReceiptLong),
                        Triple("list", R.string.grocery_or_halwai_list, Sym.ShoppingBasket),
                        Triple("note", R.string.handwritten_hindi_note, Sym.EditNote),
                        Triple("upi", R.string.upi_slip_or_receipt, Sym.QrCode2),
                        Triple("envelope", R.string.gift_envelope, Sym.Redeem),
                        Triple("paper", R.string.contract_or_legal_paper, Sym.Contract),
                    )
                    .map { (k, n, i) ->
                        @Composable {
                            Line(
                                t(n),
                                icon = i,
                                iconTone = Tone.SOFT,
                                arrow = true,
                                onClick = {
                                    go(
                                        if (k == "upi") Scr.S307 else if (k == "envelope") Scr.S308 else Scr.S302,
                                        if (k == "upi" || k == "envelope") null else k,
                                    )
                                },
                            )
                        }
                    }
                    .toTypedArray()
            )
        }
        block(gap = 8) { SectionTitle(t(R.string.more_ways)) }
        block {
            Rows(
                *listOf(
                        Triple(Scr.S324, R.string.many_papers_at_once, Sym.DynamicFeed),
                        Triple(Scr.S335, R.string.speak_an_expense, Sym.Mic),
                        Triple(Scr.S312, R.string.paste_a_text, Sym.TextFields),
                        Triple(Scr.S331, R.string.compare_with_the_bank, Sym.AccountBalance),
                        Triple(Scr.S329, R.string.find_double_entries, Sym.ContentCopy),
                        Triple(Scr.S327, R.string.watch_a_folder, Sym.FolderSpecial),
                        Triple(Scr.S333, R.string.what_was_scanned, Sym.History),
                        Triple(Scr.S338, R.string.recognition_and_privacy, Sym.Settings),
                    )
                    .map { (s, n, i) ->
                        @Composable { Line(t(n), icon = i, iconTone = Tone.SOFT, arrow = true, onClick = { go(s) }) }
                    }
                    .toTypedArray()
            )
        }
    }
}

@Composable
internal fun Reading(b: Busy, onClick: (() -> Unit)? = null) =
    Panel(onClick = onClick, gap = 8.dp) {
        Txt(t(R.string.reading_page, b.page, b.pages), Wl.type.labelL)
        Meter(b.page / b.pages.coerceAtLeast(1).toFloat() to Tone.DARK)
        if (b.waiting > 0) Txt(t(R.string.papers_behind_it, b.waiting), Wl.type.label, Wl.color.soft)
    }

/**
 * What the camera is for, by the word a screen passes on. The user can leave it open; then the app finds out itself.
 */
internal fun purpose(k: String?): ScanKind? =
    when (k) {
        "list" -> ScanKind.GROCERY_LIST
        "envelope" -> ScanKind.GIFT_ENVELOPE
        "note" -> ScanKind.HANDWRITTEN
        else -> null
    }

private class Shot(val bytes: ByteArray, val turn: Int)

/** [arg]: bill, list, envelope, note, upi or paper; or p:<scan> to add pages to a scan. */
@Composable
private fun Camera(arg: String?) {
    val go = LocalGo.current
    val m = model()
    val desk = scanner().desk
    val b = books() ?: return Loading(Scr.S302)
    val p = papers()
    val more = arg?.takeIf { it.startsWith("p:") }?.let { p?.scan(it.drop(2)) }
    val shots = remember { mutableStateListOf<Shot>() }
    val shell = LocalShell.current
    val failed = t(R.string.photo_failed)
    var saving by remember { mutableStateOf(false) }
    var many by rememberSaveable { mutableStateOf(false) }
    val k = rememberPaperCamera({ shell.say(failed) }) { bytes, turn -> shots += Shot(bytes, turn) }
    fun done() {
        if (saving || shots.isEmpty()) return
        saving = true
        val all = shots.toList()
        m.run {
            val files = all.mapIndexed { i, s ->
                Incoming("Photo ${i + 1}.jpg", "image/jpeg") { s.bytes.inputStream() }
            }
            val w = b.wedding
            val prep = all.map { Prep(turn = it.turn) }
            if (more != null) {
                val old = more.reading
                when (val r = desk.addPages(more.copy(fields = old.copy(prep = old.prep + prep).text()), files)) {
                    is Outcome.Done -> {
                        desk.again(more, prep = old.prep + prep)
                        go.instead(Scr.S305, more.id)
                    }
                    is Outcome.Refused -> {
                        shell.say(failed)
                        saving = false
                    }
                }
            } else if (many) {
                val batch = newId().take(8)
                for ((f, x) in files.zip(prep)) desk.begin(
                    w.id,
                    w.mode.defaultSide,
                    purpose(arg),
                    listOf(f),
                    batch,
                    listOf(x),
                )
                desk.read()
                go.instead(Scr.S323, batch)
            } else
                when (val r = desk.begin(w.id, w.mode.defaultSide, purpose(arg), files, prep = prep)) {
                    is Outcome.Done -> {
                        desk.read()
                        if (arg == "envelope") go.instead(Scr.S308, r.value)
                        else if (files.size > 1) go.instead(Scr.S305, r.value) else go.instead(Scr.S303, r.value)
                    }
                    is Outcome.Refused -> {
                        shell.say(failed)
                        saving = false
                    }
                }
        }
    }
    Frame(
        Scr.S302,
        state = t(R.string.offline),
        back = go::back,
        tabs = false,
        bottom = {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                RoundButton(Sym.PhotoLibrary, t(R.string.choose_a_file), { go(Scr.S306, arg) })
                val say = t(R.string.take_the_photo)
                val able = !k.busy && !saving
                Box(
                    Modifier.size(72.dp)
                        .clip(CircleShape)
                        .border(3.dp, Wl.color.primary, CircleShape)
                        .clickable(able, role = Role.Button) { k.take() }
                        .semantics { contentDescription = say },
                    Alignment.Center,
                ) {
                    Box(Modifier.size(56.dp).background(if (able) Wl.color.primary else Wl.color.outline, CircleShape))
                }
                if (shots.isEmpty())
                    RoundButton(if (k.torch) Sym.FlashOn else Sym.FlashOff, t(R.string.light), { k.torch = !k.torch })
                else
                    MainButton(
                        t(R.string.done_n, shots.size),
                        ::done,
                        Modifier.widthIn(max = 140.dp),
                        Sym.Check,
                        busy = saving,
                    )
            }
        },
    ) { mod ->
        Column(mod.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            if (hasCamera()) PaperView(k, Modifier.fillMaxWidth().weight(1f))
            else
                Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) {
                    Empty(
                        Sym.PhotoCamera,
                        t(R.string.no_camera),
                        t(R.string.no_camera_note),
                        t(R.string.choose_a_file),
                        Sym.UploadFile,
                    ) {
                        go(Scr.S306, arg)
                    }
                }
            val hint =
                when {
                    !hasCamera() -> null
                    k.busy -> R.string.taking_the_photo
                    k.dark && !k.torch -> R.string.too_dark
                    k.edges == null -> R.string.lay_it_on_something_darker
                    k.calm > 0f -> R.string.hold_still
                    else -> R.string.edges_found
                }
            if (hint != null)
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Tag(
                        t(hint),
                        if (hint == R.string.hold_still || hint == R.string.edges_found) Tone.GOOD
                        else if (hint == R.string.too_dark) Tone.WARN else Tone.SOFT,
                    )
                    if (k.calm > 0f) Meter(k.calm to Tone.GOOD, modifier = Modifier.weight(1f))
                }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 4.dp), Arrangement.spacedBy(4.dp)) {
                Chip(t(R.string.by_itself), k.auto, { k.auto = !k.auto })
                if (more == null) {
                    Chip(t(R.string.one_paper), !many, { many = false })
                    Chip(t(R.string.several_papers), many, { many = true })
                }
                if (shots.isNotEmpty()) Chip(t(R.string.drop_last), false, { shots.removeAt(shots.lastIndex) })
            }
        }
    }
}

private fun Reading.withPrep(i: Int, n: Int, f: (Prep) -> Prep) =
    copy(
        prep =
            (0 until n).map { k -> (prep.getOrNull(k) ?: Prep()).let { if (k == i) f(it).copy(fixed = true) else it } }
    )

/** The corners of the sheet, to be pulled into place. [arg]: a scan, with :page for one of several. */
@Composable
private fun Crop(arg: String?) =
    Opened(Scr.S303, arg) { o ->
        val go = LocalGo.current
        val m = model()
        val desk = scanner().desk
        val n = arg?.substringAfter(':', "0")?.toIntOrNull() ?: 0
        val pages = o.s.sheets.size
        val now = o.r.prep.getOrNull(n) ?: Prep()
        var q by remember(o.s.id, n, now.quad) { mutableStateOf(now.corners) }
        var turn by remember(o.s.id, n, now.turn) { mutableIntStateOf(now.turn) }
        val image = pageOf(o.s, n, true)
        val busy = desk.now.now()?.scan == o.s.id
        var none by remember { mutableStateOf(false) }
        val tilt = if (image == null || q == Quad.FULL) 0.0 else q.tilt(image.width, image.height)
        val changed = q != now.corners || turn != now.turn
        Page(
            Scr.S303,
            bottom = {
                ButtonPair(
                    {
                        MainButton(
                            t(R.string.improve_the_picture),
                            { go(Scr.S304, "${o.s.id}:$n") },
                            it,
                            Sym.AutoFixHigh,
                            Kind.OUTLINE,
                        )
                    },
                    {
                        MainButton(
                            t(if (changed || o.s.status == ScanStatus.UNREADABLE) R.string.read_it else R.string.go_on),
                            {
                                if (changed || o.s.status == ScanStatus.UNREADABLE) {
                                    val r = o.r.withPrep(n, pages) { it.with(q).copy(turn = turn) }
                                    m.run { desk.again(o.s, prep = r.prep) }
                                } else go.check(o.s)
                            },
                            it,
                            Sym.Check,
                            busy = busy,
                            enabled = !o.done && q.isSound,
                        )
                    },
                )
            },
        ) {
            block {
                Figure(
                    t(R.string.four_corner_geometry_correction),
                    if (q == Quad.FULL) t(R.string.whole_picture) else "%.1f°".format(java.util.Locale.ROOT, abs(tilt)),
                    t(if (q == Quad.FULL) R.string.no_edges_note else R.string.crop_note),
                    unit = if (q == Quad.FULL) null else t(R.string.askew),
                )
            }
            if (busy) desk.now.value?.let { x -> block { Reading(x) } }
            block { CornerEditor(image, q, { q = it }) }
            if (!q.isSound) block { Note(t(R.string.corners_cross), Sym.Warning, Tone.WARN) }
            if (none) block { Note(t(R.string.no_edges_found), Sym.Info) }
            block {
                Chips {
                    SmallButton(
                        t(R.string.find_edges),
                        {
                            val e = image?.let { PaperFinder.find(Pictures.grey(it)) }
                            none = e == null
                            if (e != null) q = e.quad
                        },
                        icon = Sym.Crop,
                        kind = Kind.OUTLINE,
                    )
                    SmallButton(t(R.string.whole_picture), { q = Quad.FULL }, icon = Sym.CropFree, kind = Kind.OUTLINE)
                    SmallButton(
                        t(R.string.turn_left),
                        { turn = (turn + 270) % 360 },
                        icon = Sym.RotateLeft,
                        kind = Kind.OUTLINE,
                    )
                    SmallButton(
                        t(R.string.turn_right),
                        { turn = (turn + 90) % 360 },
                        icon = Sym.RotateRight,
                        kind = Kind.OUTLINE,
                    )
                }
            }
            block {
                Rows(
                    { Line(t(R.string.turned), value = "$turn°") },
                    if (now.sharp >= 0)
                        ({
                            Line(
                                t(R.string.sharpness),
                                value = "${now.sharp} / 100",
                                valueTone = if (now.sharp < 35) Tone.WARN else Tone.GOOD,
                            )
                        })
                    else null,
                    if (pages > 1)
                        ({ Line(t(R.string.page_of, n + 1, pages), arrow = true, onClick = { go(Scr.S305, o.s.id) }) })
                    else null,
                )
            }
            if (now.sharp in 0..34) block { Note(t(R.string.blurred_note), Sym.Warning, Tone.WARN) }
        }
    }

/** The photo with four handles. Each can also be moved with the arrow buttons of a screen reader's custom actions. */
@Composable
private fun CornerEditor(image: android.graphics.Bitmap?, q: Quad, onChange: (Quad) -> Unit) {
    val now by rememberUpdatedState(q)
    val say = t(R.string.pull_the_corners)
    val names = listOf(R.string.top_left, R.string.top_right, R.string.bottom_right, R.string.bottom_left).map { t(it) }
    val left = t(R.string.to_the_left)
    val right = t(R.string.to_the_right)
    val up = t(R.string.up)
    val down = t(R.string.down)
    val line = Wl.color.accent
    if (image == null)
        Box(Modifier.fillMaxWidth().height(320.dp).background(Wl.color.tone, Radius.card), Alignment.Center) {
            Icon(Sym.Image, 32.dp, Wl.color.outline)
        }
    else
        BoxWithConstraints(Modifier.fillMaxWidth(), Alignment.Center) {
            val shape = image.width / image.height.toFloat()
            val h = minOf(maxWidth / shape, 460.dp)
            val w = h * shape
            val i = remember(image) { image.asImageBitmap() }
            var held by remember { mutableIntStateOf(-1) }
            Box(
                Modifier.size(w, h)
                    .semantics {
                        contentDescription = say
                        customActions = names.flatMapIndexed { c, n ->
                            listOf(
                                    left to Offset(-0.02f, 0f),
                                    right to Offset(0.02f, 0f),
                                    up to Offset(0f, -0.02f),
                                    down to Offset(0f, 0.02f),
                                )
                                .map { (d, o) ->
                                    androidx.compose.ui.semantics.CustomAccessibilityAction("$n: $d") {
                                        val s = now.corners[c]
                                        onChange(now.with(c, Spot(s.x + o.x, s.y + o.y)))
                                        true
                                    }
                                }
                        }
                    }
                    .pointerInput(image) {
                        detectDragGestures(
                            { p ->
                                held =
                                    now.corners.indices.minBy { k ->
                                        val s = now.corners[k]
                                        val dx = s.x * size.width - p.x
                                        val dy = s.y * size.height - p.y
                                        dx * dx + dy * dy
                                    }
                            },
                            { held = -1 },
                            { held = -1 },
                        ) { c, d ->
                            c.consume()
                            if (held >= 0) {
                                val s = now.corners[held]
                                onChange(now.with(held, Spot(s.x + d.x / size.width, s.y + d.y / size.height)))
                            }
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawImage(
                        i,
                        IntOffset.Zero,
                        IntSize(i.width, i.height),
                        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                    )
                    val c = q.corners.map { Offset(it.x * size.width, it.y * size.height) }
                    for (k in 0..3) drawLine(line, c[k], c[(k + 1) % 4], 2.dp.toPx())
                    for ((k, p) in c.withIndex()) {
                        drawCircle(Color.White, 12.dp.toPx(), p)
                        drawCircle(line, 12.dp.toPx(), p, style = Stroke((if (k == held) 5 else 3).dp.toPx()))
                    }
                }
            }
        }
}

private var androidx.compose.ui.semantics.SemanticsPropertyReceiver.customActions by
    androidx.compose.ui.semantics.SemanticsActions.CustomActions

/** How the picture is cleaned before it is read. The original stays as it is. */
@Composable
private fun Enhance(arg: String?) =
    Opened(Scr.S304, arg) { o ->
        val go = LocalGo.current
        val m = model()
        val desk = scanner().desk
        val n = arg?.substringAfter(':', "0")?.toIntOrNull() ?: 0
        val now = o.r.prep.getOrNull(n) ?: Prep()
        var f by remember(o.s.id, n, now.filter) { mutableStateOf(now.filter) }
        val raw = pageOf(o.s, n, true)
        val shown by
            produceState<android.graphics.Bitmap?>(null, raw, f, now) {
                value = raw?.let { r ->
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        Pictures.filter(Pictures.turn(Pictures.flatten(r, now.corners, 1_200), now.turn), f)
                    }
                }
            }
        val busy = desk.now.now()?.scan == o.s.id
        Page(
            Scr.S304,
            bottom = {
                MainButton(
                    t(R.string.read_it),
                    {
                        val r = o.r.withPrep(n, o.s.sheets.size) { it.copy(filter = f) }
                        m.run { desk.again(o.s, prep = r.prep) }
                    },
                    icon = Sym.Check,
                    busy = busy,
                    enabled = !o.done,
                )
            },
        ) {
            block { Figure(t(R.string.faded_thermal_and_carbon_slips), t(f.label()), t(R.string.enhance_note)) }
            block {
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                    Filter.entries.forEach { x -> Chip(t(x.label()), x == f, { f = x }) }
                }
            }
            block {
                val i = shown
                if (i == null)
                    Box(
                        Modifier.fillMaxWidth().height(280.dp).background(Wl.color.tone, Radius.card),
                        Alignment.Center,
                    ) {
                        Icon(Sym.Image, 32.dp, Wl.color.outline)
                    }
                else
                    androidx.compose.foundation.Image(
                        i.asImageBitmap(),
                        t(R.string.picture_as_it_is_read),
                        Modifier.fillMaxWidth().heightIn(max = 460.dp).clip(Radius.field).background(Color.White),
                    )
            }
            if (now.light >= 0)
                block {
                    Rows(
                        {
                            Line(
                                t(R.string.brightness),
                                tag = t(if (now.light < 70) R.string.too_dark_ else R.string.good_),
                                tagTone = if (now.light < 70) Tone.WARN else Tone.GOOD,
                            )
                        },
                        {
                            Line(
                                t(R.string.sharpness),
                                value = "${now.sharp} / 100",
                                valueTone = if (now.sharp < 35) Tone.WARN else Tone.GOOD,
                            )
                        },
                        {
                            Line(
                                t(R.string.reflections),
                                tag = t(if (now.glare > 12) R.string.visible_ else R.string.none),
                                tagTone = if (now.glare > 12) Tone.WARN else Tone.GOOD,
                            )
                        },
                    )
                }
            if (now.glare > 12 || now.light in 0..69 || now.sharp in 0..34)
                block {
                    Note(
                        t(R.string.retake_note),
                        Sym.Info,
                        Tone.WARN,
                        action = { SmallButton(t(R.string.open_camera), { go(Scr.S302) }) },
                    )
                }
        }
    }

internal fun Filter.label() =
    when (this) {
        Filter.PLAIN -> R.string.as_photographed
        Filter.CLEAN -> R.string.without_shadows
        Filter.CRISP -> R.string.black_on_white
        Filter.STRONG -> R.string.for_faint_print
    }

/** The pages of one paper. Lines that are on two photos are counted once, and the page says how many. */
@Composable
private fun Pages(arg: String?) =
    Opened(Scr.S305, arg) { o ->
        val go = LocalGo.current
        val m = model()
        val a = LocalActions.current
        val desk = scanner().desk
        val n = o.s.sheets.size
        val busy = desk.now.now()?.takeIf { it.scan == o.s.id }
        val twice =
            remember(o.r.pages) {
                o.r.pages.indices.drop(1).associateWith { i ->
                    Row.overlap(Row.of(o.r.pages[i - 1], i - 1), Row.of(o.r.pages[i], i))
                }
            }
        val add = pickFiles { l ->
            m.run {
                desk.addPages(o.s, l.map(desk::incoming))
                desk.again(o.s)
            }
        }
        fun move(i: Int, to: Int) {
            val ids = o.s.pages.split(',').toMutableList()
            val prep = o.r.prep.toMutableList()
            if (to !in ids.indices) return
            ids.add(to, ids.removeAt(i))
            if (i in prep.indices && to in prep.indices) prep.add(to, prep.removeAt(i))
            m.send(onDone = { m.run { desk.again(o.s, prep = prep) } }) { w, op ->
                m.registry.save(w, op, o.s.copy(pages = ids.joinToString(","), fields = o.r.copy(prep = prep).text()))
            }
        }
        fun drop(i: Int) {
            val ids = o.s.pages.split(',').filterIndexed { k, _ -> k != i }
            val prep = o.r.prep.filterIndexed { k, _ -> k != i }
            m.send(onDone = { m.run { desk.again(o.s, prep = prep) } }) { w, op ->
                m.registry.save(w, op, o.s.copy(pages = ids.joinToString(","), fields = o.r.copy(prep = prep).text()))
            }
        }
        Page(
            Scr.S305,
            bottom = {
                ButtonPair(
                    {
                        MainButton(
                            t(R.string.next_photo),
                            { go(Scr.S302, "p:${o.s.id}") },
                            it,
                            Sym.AddAPhoto,
                            Kind.OUTLINE,
                            !o.done,
                        )
                    },
                    { MainButton(t(R.string.go_on), { go.check(o.s) }, it, Sym.ArrowForward, busy = busy != null) },
                )
            },
        ) {
            block {
                Figure(t(R.string.continuous_catering_and_tent_bills), t(R.string.pages_n, n), t(R.string.pages_note))
            }
            if (busy != null) block { Reading(busy) }
            rows(o.s.sheets.withIndex().toList(), { "${it.index}${it.value}" }) { (i, sheet) ->
                val d = o.p.document(sheet.first)
                val words = o.r.pages.getOrNull(i)?.words?.size
                Row(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    if (d != null) a.Thumbnail(d, Modifier.size(56.dp, 72.dp), 300, page = sheet.second)
                    else Box(Modifier.size(56.dp, 72.dp).background(Wl.color.tone, Radius.small))
                    Column(
                        Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Button) {
                            go(Scr.S303, "${o.s.id}:$i")
                        },
                        Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    ) {
                        Txt(t(R.string.page_of, i + 1, n), Wl.type.labelL)
                        Txt(
                            if (words == null) t(R.string.not_read_yet) else t(R.string.words_read, words),
                            Wl.type.label,
                            Wl.color.soft,
                        )
                        twice[i]
                            ?.takeIf { it > 0 }
                            ?.let { Txt(t(R.string.lines_seen_twice, it), Wl.type.label, Wl.color.good) }
                    }
                    if (!o.done && n > 1) {
                        RoundButton(Sym.ArrowUpward, t(R.string.move_up), { move(i, i - 1) }, edge = false)
                        RoundButton(Sym.Delete, t(R.string.remove_page), { drop(i) }, edge = false)
                    }
                }
            }
            if (!o.done) block { LinkText(t(R.string.add_from_files), add) }
            block { m.Refusal() }
            block { Note(t(R.string.overlap_note), Sym.Info) }
        }
    }

/** Photos or PDFs, several at once. The app gets only what was picked. */
@Composable
internal fun pickFiles(onPicked: (List<Uri>) -> Unit): () -> Unit {
    val a = LocalActions.current
    val l =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
            if (it.isNotEmpty()) onPicked(it)
        }
    return {
        a.leavingForPicker()
        l.launch(arrayOf("application/pdf", "image/*"))
    }
}

@Composable
internal fun pickPictures(onPicked: (List<Uri>) -> Unit): () -> Unit {
    val a = LocalActions.current
    val l =
        rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) {
            if (it.isNotEmpty()) onPicked(it)
        }
    return {
        a.leavingForPicker()
        l.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
}

@Composable
private fun Import(arg: String?) {
    val go = LocalGo.current
    val m = model()
    val desk = scanner().desk
    val b = books() ?: return Loading(Scr.S306)
    val shell = LocalShell.current
    val c = androidx.compose.ui.platform.LocalContext.current
    var uris by rememberSaveable { mutableStateOf<List<Uri>>(emptyList()) }
    var one by rememberSaveable { mutableStateOf(false) }
    val f = rememberForm("import") { mapOf("kind" to (purpose(arg)?.name ?: "")) }
    var busy by remember { mutableStateOf(false) }
    val files = pickFiles { uris = (uris + it).distinct() }
    val photos = pickPictures { uris = (uris + it).distinct() }
    val sizes =
        remember(uris) {
            uris.associateWith { u ->
                runCatching {
                        c.contentResolver
                            .query(
                                u,
                                arrayOf(
                                    android.provider.OpenableColumns.DISPLAY_NAME,
                                    android.provider.OpenableColumns.SIZE,
                                ),
                                null,
                                null,
                                null,
                            )
                            ?.use { if (it.moveToFirst()) (it.getString(0) ?: "") to it.getLong(1) else null }
                    }
                    .getOrNull()
            }
        }
    val failed = t(R.string.document_failed)
    fun start() {
        if (busy) return
        busy = true
        m.run {
            val w = b.wedding
            val kind = f.or("kind")?.let { ScanKind.valueOf(it) }
            val batch = if (one || uris.size == 1) "" else newId().take(8)
            val groups = if (one) listOf(uris) else uris.map { listOf(it) }
            var last: String? = null
            var bad = 0
            for (g in groups) when (val r = desk.begin(w.id, w.mode.defaultSide, kind, g.map(desk::incoming), batch)) {
                is Outcome.Done -> last = r.value
                is Outcome.Refused -> bad++
            }
            desk.read()
            busy = false
            if (bad > 0) shell.say(failed)
            if (last != null) {
                uris = emptyList()
                if (batch.isNotEmpty()) go.instead(Scr.S323, batch)
                else if (kind == ScanKind.GIFT_ENVELOPE) go.instead(Scr.S308, last) else go.instead(Scr.S303, last)
            }
        }
    }
    Page(
        Scr.S306,
        bottom = {
            MainButton(
                t(R.string.start_reading),
                ::start,
                icon = Sym.DocumentScanner,
                busy = busy,
                enabled = uris.isNotEmpty(),
            )
        },
    ) {
        block { Figure(t(R.string.whatsapp_and_device_files), t(R.string.chosen_n, uris.size), t(R.string.pick_note)) }
        block {
            Chips {
                SmallButton(t(R.string.photos), photos, icon = Sym.PhotoLibrary, kind = Kind.OUTLINE)
                SmallButton(t(R.string.files_and_pdf), files, icon = Sym.UploadFile, kind = Kind.OUTLINE)
            }
        }
        if (uris.isNotEmpty())
            rows(uris, { it.toString() }) { u ->
                val i = sizes[u]
                Line(
                    i?.first?.ifBlank { null } ?: t(R.string.photo),
                    i?.second?.takeIf { it > 0 }?.let { Actions.size(it) },
                    icon = if (c.contentResolver.getType(u) == "application/pdf") Sym.PictureAsPdf else Sym.Image,
                    iconTone = Tone.SOFT,
                    trailing = { RoundButton(Sym.Close, t(R.string.remove), { uris = uris - u }, edge = false) },
                )
            }
        block {
            Panel(gap = 12.dp) {
                f.Pick(
                    "kind",
                    t(R.string.what_is_it_),
                    ScanKind.entries.map { Option(it.name, it.label(), icon = it.icon) },
                    none = t(R.string.find_out_yourself),
                )
            }
        }
        if (uris.size > 1)
            block { Rows({ SwitchLine(t(R.string.all_one_paper), one, { one = it }, t(R.string.all_one_paper_note)) }) }
        block { Rows({ Line(t(R.string.supported_formats), value = "PDF · JPG · PNG · WEBP") }) }
        block { Note(t(R.string.urdu_note), Sym.Info) }
    }
}

/** A payment slip: from the camera's QR code, or read from a screenshot. */
@Composable
private fun Slip(arg: String?) {
    if (arg != null && !arg.startsWith("upi://")) Opened(Scr.S307, arg, SLIPS) { SlipCheck(it) } else SlipStart(arg)
}

@Composable
private fun SlipStart(arg: String?) {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S307)
    val p = papers()
    var code by rememberSaveable { mutableStateOf(arg) }
    var other by rememberSaveable { mutableStateOf(false) }
    val x = remember(code) { code?.let(Slips::upiCode) }
    val open = p?.scans.orEmpty().filter { it.kind in SLIPS && it.status == ScanStatus.REVIEW }
    val v = x?.let { m ->
        b.vendors.find { it.upi.equals(m["vpa"], true) }
            ?: b.vendors
                .maxByOrNull { Names.match(it.name, m["payee"].orEmpty()) }
                ?.takeIf { Names.match(it.name, m["payee"].orEmpty()) >= 80 }
    }
    Page(
        Scr.S307,
        bottom = {
            if (x != null)
                MainButton(t(R.string.enter_a_payment), { go(Scr.S092, v?.let { "v:${it.id}" }) }, icon = Sym.Payments)
            else
                ButtonPair(
                    {
                        MainButton(t(R.string.choose_a_file), { go(Scr.S306, "upi") }, it, Sym.UploadFile, Kind.OUTLINE)
                    },
                    { MainButton(t(R.string.photograph_slip), { go(Scr.S302, "upi") }, it, Sym.PhotoCamera) },
                )
        },
    ) {
        block { Heading(t(R.string.utr_and_merchant_qr_parser), note = t(R.string.qr_note), small = true) }
        if (x == null) {
            block {
                if (hasCamera())
                    CodeScanner(Modifier.fillMaxWidth().height(260.dp)) { s ->
                        if (Slips.upiCode(s) != null) code = s else other = true
                    }
                else Empty(Sym.QrCode2, t(R.string.no_camera), t(R.string.no_camera_note), actionIcon = null)
            }
            if (other) block { Note(t(R.string.not_a_upi_code), Sym.Info, Tone.WARN) }
        } else {
            block {
                Rows(
                    { Line(t(R.string.paid_to), value = x["payee"] ?: "—") },
                    { Line(t(R.string.upi_address), value = x["vpa"]) },
                    x["amount"]?.let { a -> { Line(t(R.string.amount_asked), value = rs(money(a))) } },
                    v?.let { { Line(t(R.string.your_vendor), value = it.name, onClick = { go(Scr.S119, it.id) }) } },
                )
            }
            block { Note(t(R.string.code_pays_nothing), Sym.Info) }
            block { LinkText(t(R.string.another_code), { code = null }) }
        }
        if (open.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.waiting_for_a_look)) }
            rows(open, { it.id }) { ScanLine(it) }
        }
    }
}

@Composable
private fun SlipCheck(o: Open) {
    val go = LocalGo.current
    val m = model()
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val b = o.b
    val image = pageOf(o.s, 0)
    var fix by rememberSaveable { mutableStateOf<String?>(null) }
    val state = o.r.value("state")
    val twin = o.l.twins.firstOrNull { it.kind == "payment" }
    val sum = o.amount
    val asks = b.accounts.filter { !it.archived }
    val f =
        rememberForm("slip${o.s.id}") {
            b.payStart(true) +
                mapOf(
                    "vendor" to (o.vendorId ?: ""),
                    "bill" to (o.l.bills.firstOrNull { it.second == sum }?.first?.id ?: ""),
                    "method" to
                        (o.r.value("method").ifEmpty {
                            if (o.s.kind == ScanKind.UPI_SCREENSHOT) Method.UPI.name else Method.CASH.name
                        }),
                    "payer" to b.defaultPayer(),
                    "seen" to "0",
                )
        }
    val bills =
        b.expenses
            .filter { it.vendorId == f["vendor"] && f["vendor"].isNotBlank() }
            .map { it to b.due(it) }
            .filter { it.second.isPositive }
    val desk = scanner().desk
    val drop =
        rememberAsk(t(R.string.drop_this_scan), t(R.string.drop_this_scan_note), t(R.string.drop_), true) {
            m.run { desk.discard(o.s) }
            go.back()
        }
    fun send(double: Boolean = false) {
        val a = sum
        if (a == null) {
            f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount"))
            return
        }
        val date = Links.date(o.r) ?: b.today
        val bill = bills.find { it.first.id == f["bill"] }
        val on = bill?.let { (e, due) -> listOf(e.id to minOf(due, a)) }
        m.send(
            f,
            {
                shell.say(saved)
                go.instead(Scr.S322, o.s.id)
            },
        ) { w, op ->
            m.ledger.postScanPayment(
                w,
                op,
                o.s.id,
                NewPayment(
                    Payment(
                            newId(),
                            w,
                            bill?.first?.side ?: b.wedding.mode.defaultSide,
                            a,
                            date,
                            f.enum("method", Method.UPI),
                            b.vendor(f.or("vendor"))?.name ?: o.name.ifBlank { "UPI" },
                            vendorId = f.or("vendor"),
                            reference = o.r.value("ref"),
                            status = if (f.flag("seen")) PaymentStatus.CLEARED else PaymentStatus.UNVERIFIED,
                        )
                        .paidFrom(f["payer"]),
                    on,
                    double,
                ),
            )
        }
    }
    Page(
        Scr.S307,
        bottom =
            if (o.done)
                ({
                    MainButton(
                        t(R.string.open_entry),
                        { go(Scr.S322, o.s.id) },
                        icon = Sym.ArrowForward,
                        kind = Kind.OUTLINE,
                    )
                })
            else
                ({
                    if (f.issues.any { it.problem == Problem.DUPLICATE })
                        MainButton(
                            t(R.string.save_anyway),
                            { send(true) },
                            icon = Sym.Warning,
                            kind = Kind.OUTLINE,
                            busy = m.busy,
                        )
                    ButtonPair(
                        { MainButton(t(R.string.drop_), drop, it, Sym.Delete, Kind.OUTLINE) },
                        {
                            MainButton(
                                t(R.string.enter_payment),
                                { send() },
                                it,
                                Sym.Check,
                                busy = m.busy,
                                enabled = state != "failed" && sum != null,
                            )
                        },
                    )
                }),
    ) {
        block {
            Figure(
                t(R.string.utr_and_merchant_qr_parser),
                sum?.let { rs(it) } ?: "—",
                listOf(o.r.value("app"), o.name).filter { it.isNotBlank() }.joinToString(" · "),
                tag =
                    when (state) {
                        "failed" -> t(R.string.payment_failed)
                        "waiting" -> t(R.string.payment_waiting)
                        "done" -> t(R.string.says_paid)
                        else -> null
                    },
                tagTone =
                    when (state) {
                        "failed" -> Tone.BAD
                        "done" -> Tone.GOOD
                        else -> Tone.WARN
                    },
            )
        }
        if (state == "failed") block { Note(t(R.string.failed_slip_note), Sym.Error, Tone.BAD) }
        if (twin != null)
            block {
                Note(
                    t(R.string.maybe_entered_already, twin.title, rs(twin.amount), dayMonth(twin.date)),
                    Sym.ContentCopy,
                    Tone.WARN,
                    action = { SmallButton(t(R.string.compare), { go(Scr.S330, "${o.s.id}:payment:${twin.id}") }) },
                )
            }
        block { Crop(image, o.r["amount"]?.box, onClick = { go(Scr.S315, o.s.id) }) }
        block {
            Rows(
                *listOf("amount", "payee", "vpa", "ref", "date")
                    .map { k -> @Composable { FoundLine(k, o.r[k], if (o.done) null else ({ fix = k })) } }
                    .toTypedArray(),
                {
                    Line(
                        t(R.string.this_reference),
                        tag =
                            t(
                                if (o.r.value("ref").isBlank()) R.string.none
                                else if (twin?.reason == Twin.Reason.REFERENCE) R.string.there_already
                                else R.string.new_
                            ),
                        tagTone = if (twin?.reason == Twin.Reason.REFERENCE) Tone.BAD else Tone.GOOD,
                    )
                },
            )
        }
        if (!o.done) {
            block {
                Panel(gap = 12.dp) {
                    f.Pick(
                        "vendor",
                        t(R.string.vendor),
                        b.vendors.filter { !it.archived }.map { Option(it.id, it.name, it.trade) },
                        none = t(R.string.not_on_the_list),
                    ) {
                        f["bill"] = ""
                    }
                    if (bills.isNotEmpty())
                        f.Pick(
                            "bill",
                            t(R.string.for_which_bill),
                            bills.map { (e, d) ->
                                Option(e.id, e.title, t(R.string.due_amount, rs(d)) + " · " + dayMonth(e.date))
                            },
                            none = t(R.string.advance_without_bill),
                        )
                    Beside(align = Alignment.Top) {
                        f.Pick(
                            "method",
                            t(R.string.payment_mode),
                            Method.entries.map { Option(it.name, it.label()) },
                            Modifier.weight(1f),
                        )
                        f.Pick("payer", t(R.string.paid_by), payerOptions(b), Modifier.weight(1f))
                    }
                    f.Toggle("seen", t(R.string.seen_in_the_bank), t(R.string.seen_in_the_bank_note))
                }
            }
            block { f.OtherIssues() }
        }
        block { Note(t(R.string.slip_proves_nothing), Sym.Info) }
    }
    fix?.let { FixSheet(o, it, image, m) { fix = null } }
}

/** A gift envelope. What is read goes into the gift register, never into the expenses. */
@Composable
private fun Envelope(arg: String?) {
    if (arg == null) {
        val go = LocalGo.current
        val l =
            papers()?.scans.orEmpty().filter {
                it.kind == ScanKind.GIFT_ENVELOPE && it.status != ScanStatus.DISCARDED && it.status != ScanStatus.POSTED
            }
        Page(
            Scr.S308,
            bottom = {
                ButtonPair(
                    {
                        MainButton(
                            t(R.string.choose_photos),
                            { go(Scr.S306, "envelope") },
                            it,
                            Sym.PhotoLibrary,
                            Kind.OUTLINE,
                        )
                    },
                    { MainButton(t(R.string.photograph), { go(Scr.S302, "envelope") }, it, Sym.PhotoCamera) },
                )
            },
        ) {
            block {
                Heading(
                    t(R.string.gift_ledger_separate_from_expenses),
                    note = t(R.string.envelope_scan_note),
                    small = true,
                )
            }
            if (l.isEmpty())
                block {
                    Empty(
                        Sym.Redeem,
                        t(R.string.no_envelopes),
                        t(R.string.no_envelopes_note),
                        t(R.string.type_instead),
                        Sym.EditNote,
                    ) {
                        go(Scr.S226)
                    }
                }
            else rows(l, { it.id }) { ScanLine(it) }
        }
    } else
        Opened(Scr.S308, arg, setOf(ScanKind.GIFT_ENVELOPE)) { o ->
            val go = LocalGo.current
            val m = model()
            val image = pageOf(o.s, 0)
            var fix by rememberSaveable { mutableStateOf<String?>(null) }
            val busy = scanner().desk.now.now()?.takeIf { it.scan == o.s.id }
            Page(
                Scr.S308,
                bottom = {
                    MainButton(
                        t(if (o.done) R.string.open_entry else R.string.enter_as_gift),
                        { if (o.done) go(Scr.S225, o.s.resultId) else go(Scr.S224, "s:${o.s.id}") },
                        icon = Sym.Redeem,
                        busy = busy != null,
                    )
                },
            ) {
                block {
                    Figure(
                        t(R.string.gift_ledger_separate_from_expenses),
                        o.amount?.let { rs(it) } ?: "—",
                        o.r.value("person").ifBlank { t(R.string.name_not_readable) },
                    )
                }
                if (busy != null) block { Reading(busy) }
                block { Crop(image, null, Modifier.height(180.dp)) }
                block {
                    Rows(
                        *listOf("person", "amount", "place", "note")
                            .map { k -> @Composable { FoundLine(k, o.r[k], if (o.done) null else ({ fix = k })) } }
                            .toTypedArray()
                    )
                }
                block { Rows({ Line(t(R.string.goes_into), tag = t(R.string.gifts_received), tagTone = Tone.GOOD) }) }
                block { m.Refusal() }
                block { Note(t(R.string.names_by_hand_note), Sym.Info) }
            }
            fix?.let { FixSheet(o, it, image, m) { fix = null } }
        }
}

/** A scan in a list: what it is, how much, and what is still to do. */
@Composable
internal fun ScanLine(s: Scan) {
    val go = LocalGo.current
    val r = s.reading
    val sum = Links.amount(r)
    val flags = r.doubtful.count { it.key in SHOWN } + r.doubtfulItems.size + if (r.value("adds") == "0") 1 else 0
    val name = r.value("vendor").ifEmpty { r.value("payee").ifEmpty { r.value("person") } }.ifEmpty { s.kind.label() }
    Line(
        name,
        listOfNotNull(s.kind.label().takeIf { it != name }, Links.date(r)?.let { dayMonth(it) }).joinToString(" · "),
        value = sum?.let { rs(it) },
        icon = s.kind.icon,
        iconTone = Tone.SOFT,
        tag =
            when (s.status) {
                ScanStatus.NEW -> t(R.string.waiting_)
                ScanStatus.UNREADABLE -> t(R.string.not_readable)
                ScanStatus.POSTED -> t(R.string.posted)
                ScanStatus.DISCARDED -> t(R.string.dropped)
                ScanStatus.REVIEW -> if (flags == 0) t(R.string.ready) else t(R.string.flags_n, flags)
            },
        tagTone =
            when (s.status) {
                ScanStatus.UNREADABLE -> Tone.BAD
                ScanStatus.POSTED -> Tone.GOOD
                ScanStatus.REVIEW -> if (flags == 0) Tone.GOOD else Tone.WARN
                else -> Tone.SOFT
            },
        onClick = { go.check(s) },
    )
}
