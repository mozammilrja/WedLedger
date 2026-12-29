package com.wedledger.feature.scan

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.wedledger.core.data.*
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.reading.*
import com.wedledger.core.scan.*
import com.wedledger.core.ui.*
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class ScanModel
@Inject
constructor(val desk: ScanDesk, val watch: FolderWatch, val reader: TextReader, val voice: VoiceEar) : ViewModel()

/** Tests that draw screens without the whole app put their own here. */
val LocalScanModel = staticCompositionLocalOf<ScanModel?> { null }

@Composable internal fun scanner(): ScanModel = LocalScanModel.current ?: hiltViewModel()

/** One scan with everything that is needed to judge it. */
internal class Open(val s: Scan, val r: Reading, val b: Books, val p: Papers, val l: Links) {
    val done
        get() = s.status == ScanStatus.POSTED

    val amount
        get() = Links.amount(r)

    val flags
        get() = r.doubtful.count { it.key in SHOWN } + r.doubtfulItems.size + if (r.value("adds") == "0") 1 else 0

    val vendorId
        get() = r.chosen["vendor"] ?: l.vendor?.id

    val categoryId
        get() = r.chosen["category"] ?: l.category?.id

    val ceremonyId
        get() =
            if ("ceremony" in r.chosen) r.chosen["ceremony"]!!.ifBlank { null }
            else l.ceremony?.takeIf { it.sure >= 80 }?.id

    val name
        get() = b.vendor(vendorId)?.name ?: r.value("vendor").ifEmpty { r.value("payee").ifEmpty { r.value("person") } }
}

internal val BILLS =
    setOf(
        ScanKind.GROCERY_BILL,
        ScanKind.CATERING_BILL,
        ScanKind.JEWELLERY_BILL,
        ScanKind.CLOTHING_BILL,
        ScanKind.HANDWRITTEN,
    )
internal val SLIPS = setOf(ScanKind.UPI_SCREENSHOT, ScanKind.PAYMENT_RECEIPT)
internal val AMOUNTS = setOf("goods", "less", "tax", "freight", "round", "total", "paid", "open", "amount", "mahr")
internal val SHOWN =
    setOf(
        "vendor",
        "gstin",
        "phone",
        "invoice",
        "date",
        "goods",
        "less",
        "tax",
        "freight",
        "round",
        "total",
        "paid",
        "open",
        "vpa",
        "amount",
        "payee",
        "ref",
        "from",
        "person",
        "place",
        "note",
        "valid",
        "mahr",
        "method",
    )

internal fun fieldName(k: String): Int =
    when (k) {
        "vendor" -> R.string.vendor
        "gstin" -> R.string.gstin
        "phone" -> R.string.phone
        "invoice" -> R.string.invoice_number
        "date" -> R.string.date
        "goods" -> R.string.sum_before_tax
        "less" -> R.string.discount
        "tax" -> R.string.gst_and_cess
        "freight" -> R.string.freight
        "round" -> R.string.round_off
        "total" -> R.string.total_on_the_bill
        "paid" -> R.string.already_paid_
        "open" -> R.string.still_open
        "vpa" -> R.string.upi_address
        "amount" -> R.string.amount
        "payee" -> R.string.paid_to
        "ref" -> R.string.reference
        "from" -> R.string.received_from
        "person" -> R.string.name
        "place" -> R.string.place
        "note" -> R.string.note
        "valid" -> R.string.valid_until
        "mahr" -> R.string.mahr
        "method" -> R.string.payment_mode
        "rate" -> R.string.gst_rate
        else -> R.string.other
    }

@Composable
internal fun shownValue(k: String, v: String): String =
    if (v.isBlank()) "—"
    else if (k in AMOUNTS) v.toBigDecimalOrNull()?.let { rs(money(v)) } ?: v
    else if (k == "date" || k == "valid") runCatching { LocalDate.parse(v) }.getOrNull()?.let { day(it) } ?: v
    else if (k == "rate") pct(v.toIntOrNull())
    else if (k == "method") runCatching { Method.valueOf(v) }.getOrNull()?.label() ?: v else v

internal fun money(v: String): Money? = v.toBigDecimalOrNull()?.let { runCatching { Money.of(it) }.getOrNull() }

@Composable
internal fun ScanKind.label() =
    t(
        when (this) {
            ScanKind.GROCERY_BILL -> R.string.grocery_bill
            ScanKind.GROCERY_LIST -> R.string.grocery_list
            ScanKind.CATERING_BILL -> R.string.catering_bill
            ScanKind.JEWELLERY_BILL -> R.string.jewellery_bill
            ScanKind.CLOTHING_BILL -> R.string.clothing_bill
            ScanKind.QUOTATION -> R.string.quote
            ScanKind.CONTRACT -> R.string.contract
            ScanKind.PAYMENT_RECEIPT -> R.string.payment_receipt
            ScanKind.UPI_SCREENSHOT -> R.string.upi_payment
            ScanKind.BANK_STATEMENT -> R.string.bank_statement
            ScanKind.GUEST_LIST -> R.string.guest_list
            ScanKind.INVITATION -> R.string.invitation
            ScanKind.GIFT_ENVELOPE -> R.string.gift_envelope
            ScanKind.NIKAHNAMA -> R.string.nikahnama
            ScanKind.MAHR_AGREEMENT -> R.string.mahr_agreement
            ScanKind.HANDWRITTEN -> R.string.handwritten_note
            ScanKind.OTHER -> R.string.other_paper
        }
    )

internal val ScanKind.icon
    get() =
        when (this) {
            ScanKind.GROCERY_BILL,
            ScanKind.GROCERY_LIST -> Sym.ShoppingBasket
            ScanKind.CATERING_BILL -> Sym.Restaurant
            ScanKind.JEWELLERY_BILL -> Sym.Diamond
            ScanKind.CLOTHING_BILL -> Sym.Checkroom
            ScanKind.QUOTATION,
            ScanKind.CONTRACT -> Sym.Contract
            ScanKind.PAYMENT_RECEIPT -> Sym.Receipt
            ScanKind.UPI_SCREENSHOT -> Sym.QrCode2
            ScanKind.BANK_STATEMENT -> Sym.AccountBalance
            ScanKind.GUEST_LIST -> Sym.Group
            ScanKind.INVITATION -> Sym.Mail
            ScanKind.GIFT_ENVELOPE -> Sym.Redeem
            ScanKind.NIKAHNAMA,
            ScanKind.MAHR_AGREEMENT -> Sym.Lock
            ScanKind.HANDWRITTEN -> Sym.EditNote
            ScanKind.OTHER -> Sym.Description
        }

internal fun tone(sure: Int, fixed: Boolean = false) =
    if (fixed || sure >= Reading.SURE) Tone.GOOD else if (sure >= Reading.POOR) Tone.WARN else Tone.BAD

@Composable
internal fun sureWord(sure: Int, fixed: Boolean) =
    if (fixed) t(R.string.checked_by_you)
    else if (sure >= Reading.SURE) t(R.string.read_clearly)
    else if (sure >= Reading.POOR) t(R.string.please_check) else t(R.string.hard_to_read)

/** Opens a scan by its id, or the oldest one of [kinds] that still waits. Without one it says what to do. */
@Composable
internal fun Opened(
    scr: Scr,
    arg: String?,
    kinds: Set<ScanKind>? = null,
    evenDone: Boolean = true,
    content: @Composable (Open) -> Unit,
) {
    val go = LocalGo.current
    val b = books() ?: return Loading(scr)
    val p = papers() ?: return Loading(scr)
    val s =
        p.scan(arg?.substringBefore(':'))
            ?: p.scans.lastOrNull { it.status == ScanStatus.REVIEW && (kinds == null || it.kind in kinds) }
    if (s == null || !evenDone && s.status == ScanStatus.POSTED)
        Page(
            scr,
            bottom = {
                MainButton(
                    t(R.string.scan_a_paper),
                    { go(Scr.S302, if (kinds == SLIPS) "upi" else null) },
                    icon = Sym.PhotoCamera,
                )
            },
        ) {
            block {
                Empty(
                    Sym.DocumentScanner,
                    t(R.string.nothing_to_check),
                    t(R.string.nothing_to_check_note),
                    t(R.string.choose_a_file),
                    Sym.UploadFile,
                ) {
                    go(Scr.S306)
                }
            }
        }
    else
        content(
            remember(s, b, p) {
                val r = s.reading
                Open(s, r, b, p, Links.of(s, r, b, p))
            }
        )
}

/** Changes what was read. The sums are compared again each time. */
internal fun ScreenModel.edit(s: Scan, change: (Reading) -> Reading) = send { w, op ->
    val r = change(s.reading).let(::recheck)
    registry.save(w, op, s.copy(fields = r.text(), confidence = r.sure, fingerprint = Reader.print(r)))
}

/**
 * After a correction the bill is added up anew: goods, less discount, plus tax, freight and rounding must give the
 * total.
 */
internal fun recheck(r: Reading): Reading {
    val total = money(r.value("total")) ?: return r
    val lines = r.items.filter { !it.gone }
    val sum = lines.mapNotNull { money(it.amount) }.sumMoney { it }
    val goods = money(r.value("goods"))
    fun v(k: String) = money(r.value(k)) ?: Money.ZERO
    val base = goods ?: sum
    if (!base.isPositive) return r
    val off = total - (base - v("less") + v("tax") + v("freight"))
    val fits =
        off.paise in -99..99 || (off - v("round")).paise in -1..1 || (total - sum).paise in -99..99 && sum.isPositive
    val linesFit = !sum.isPositive || goods == null || (goods - sum).paise in -99..99
    return r.copy(found = r.found.filter { it.key != "adds" } + Found("adds", if (fits && linesFit) "1" else "0", 100))
}

/** The page of a scan, prepared the way it was read. Loaded once for all crops on a screen. */
@Composable
internal fun pageOf(s: Scan, page: Int, plain: Boolean = false): Bitmap? {
    val desk = scanner().desk
    val b by
        produceState<Bitmap?>(null, s.id, s.pages, page, s.reading.prep.getOrNull(page), plain) {
            value = desk.shown(s, page, plain = plain)
        }
    return b
}

/** The strip of the paper on which a value stands, enlarged. */
@Composable
internal fun Crop(image: Bitmap?, box: Box?, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val say = t(R.string.this_place_on_the_paper)
    val mark = Wl.color.accent
    Box(
        modifier
            .fillMaxWidth()
            .height(96.dp)
            .clip(Radius.field)
            .background(Color.White)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics { contentDescription = say },
        Alignment.Center,
    ) {
        if (image == null) Icon(Sym.Image, 24.dp, Wl.color.outline)
        else {
            val i = remember(image) { image.asImageBitmap() }
            Canvas(Modifier.fillMaxSize()) {
                val b = box ?: Box(0, 0, 10_000, 3_000)
                val cx = (b.x + b.w / 2) / 10_000f * i.width
                val cy = (b.y + b.h / 2) / 10_000f * i.height
                val need =
                    maxOf(b.w / 10_000f * i.width * 1.25f, b.h / 10_000f * i.height * 2.6f * size.width / size.height)
                        .coerceIn(80f, i.width.toFloat())
                val w = need
                val h = w * size.height / size.width
                val x = (cx - w / 2).coerceIn(0f, maxOf(0f, i.width - w))
                val y = (cy - h / 2).coerceIn(0f, maxOf(0f, i.height - h))
                val k = size.width / w
                drawImage(
                    i,
                    IntOffset(x.toInt(), y.toInt()),
                    IntSize(w.toInt().coerceAtLeast(1), h.toInt().coerceIn(1, i.height)),
                    dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                )
                if (box != null)
                    drawRoundRect(
                        mark,
                        androidx.compose.ui.geometry.Offset(
                            (b.x / 10_000f * i.width - x) * k - 6,
                            (b.y / 10_000f * i.height - y) * k - 6,
                        ),
                        androidx.compose.ui.geometry.Size(
                            b.w / 10_000f * i.width * k + 12,
                            b.h / 10_000f * i.height * k + 12,
                        ),
                        androidx.compose.ui.geometry.CornerRadius(8f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()),
                    )
            }
        }
    }
}

/** One value as it was read, with how sure that is. */
@Composable
internal fun FoundLine(k: String, f: Found?, onClick: (() -> Unit)?) =
    Line(
        t(fieldName(k)),
        if (f == null || f.value.isBlank()) t(R.string.not_found_on_paper) else shownValue(k, f.value),
        plainSub = true,
        tag = if (f == null || f.value.isBlank()) null else sureWord(f.sure, f.fixed),
        tagTone = f?.let { tone(it.sure, it.fixed) } ?: Tone.SOFT,
        onClick = onClick,
    )

/** Correcting one value: the place on the paper above, what else it could be, and a field to type in. */
@Composable
internal fun FixSheet(o: Open, key: String, image: Bitmap?, m: ScreenModel, onClose: () -> Unit) {
    val f = o.r[key]
    val x = rememberForm("fix${o.s.id}$key") { mapOf(key to f?.value.orEmpty()) }
    fun take(v: String) {
        m.edit(o.s) { it.with(key, v) }
        onClose()
    }
    Sheet(t(fieldName(key)), onClose) {
        if (f?.box != null) Crop(image, f.box)
        if (!f?.options.isNullOrEmpty()) {
            Txt(t(R.string.could_also_be), Wl.type.label, Wl.color.soft)
            Chips {
                (listOf(f!!.value) + f.options)
                    .distinct()
                    .filter { it.isNotBlank() }
                    .take(5)
                    .forEach { v -> Chip(shownValue(key, v), x[key] == v, { take(v) }) }
            }
        }
        when {
            key in AMOUNTS -> x.MoneyBox(key, t(fieldName(key)), last = true)
            key == "date" || key == "valid" -> x.Date(key, t(fieldName(key)), optional = true)
            key == "phone" -> x.Phone(key, t(fieldName(key)))
            else -> x.Text(key, t(fieldName(key)), last = true, max = 160)
        }
        MainButton(t(R.string.take_over), { take(x[key].trim()) }, icon = Sym.Check, kind = Kind.DARK, busy = m.busy)
        if (f != null && !f.fixed) LinkText(t(R.string.its_right_as_it_is), { take(f.value) }, Modifier.fillMaxWidth())
    }
}

/** Where to go on with a scan of this kind. */
internal fun Go.check(s: Scan) =
    when {
        s.status == ScanStatus.UNREADABLE -> invoke(Scr.S325, s.id)
        s.status == ScanStatus.POSTED -> invoke(Scr.S322, s.id)
        s.kind == ScanKind.GROCERY_BILL -> invoke(Scr.G17, s.id)
        s.kind == ScanKind.GROCERY_LIST -> invoke(Scr.G07, s.id)
        s.kind in SLIPS -> invoke(Scr.S307, s.id)
        s.kind == ScanKind.GIFT_ENVELOPE -> invoke(Scr.S308, s.id)
        s.kind == ScanKind.BANK_STATEMENT -> invoke(Scr.S331, s.id)
        s.kind == ScanKind.HANDWRITTEN && s.reading.items.size > 1 -> invoke(Scr.S311, s.id)
        s.kind in BILLS -> invoke(Scr.S317, s.id)
        else -> invoke(Scr.S315, s.id)
    }
