package com.wedledger.feature.scan

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wedledger.core.data.*
import com.wedledger.core.data.Timing
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import java.util.Locale

internal fun Screens.fallbacks() {
    screen(Scr.X02) { Speed() }
    screen(Scr.X04) { ByHand(it) }
}

/** What the phone is busy with. The time to read everything is measured on the spot and not a promise. */
@Composable
private fun Speed() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.X02)
    val desk = scanner().desk
    val busy = desk.now.now()
    val p = papers()
    val waiting = p?.scans?.count { it.status == ScanStatus.NEW } ?: 0
    var turn by remember { mutableIntStateOf(0) }
    val l by
        produceState<List<Timing>?>(null, turn, b.wedding.id) {
            value = null
            value = m.hub.measure(b.wedding.id)
        }
    val all = l?.sumOf { it.micros } ?: 0
    fun ms(us: Long) = if (us < 10_000) "%.1f ms".format(Locale.ROOT, us / 1_000.0) else "${us / 1_000} ms"
    Page(
        Scr.X02,
        bottom = { MainButton(t(R.string.measure_again), { turn++ }, icon = Sym.Refresh, busy = l == null) },
    ) {
        block {
            Figure(
                t(R.string.local_database),
                if (l == null) t(R.string.loading_) else ms(all),
                t(R.string.speed_note),
                tone = if (l != null && all < 500_000) Tone.GOOD else Tone.PLAIN,
            )
        }
        if (l == null)
            block {
                Rows(
                    *Array(5) {
                        {
                            Row(Modifier.padding(12.dp), Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) { Bones(0.5f, 14) }
                                Box(Modifier.width(64.dp)) { Bones(1f, 14) }
                            }
                        }
                    }
                )
            }
        else
            block {
                Rows(
                    *l!!
                        .map { x ->
                            @Composable {
                                Line(
                                    t(
                                        when (x.part) {
                                            Timing.Part.MONEY -> R.string.expenses_and_payments
                                            Timing.Part.KITCHEN -> R.string.groceries_and_stock
                                            Timing.Part.GUESTS -> R.string.guests_and_invitations
                                            Timing.Part.PLANS -> R.string.tasks_and_lists
                                            Timing.Part.PAPERS -> R.string.papers
                                        }
                                    ),
                                    t(R.string.records_n, x.records),
                                    plainSub = true,
                                    value = ms(x.micros),
                                )
                            }
                        }
                        .toTypedArray()
                )
            }
        block(gap = 8) { SectionTitle(t(R.string.reading_papers)) }
        if (busy != null) {
            block { Reading(busy) { go(Scr.S323) } }
            block { MainButton(t(R.string.stop_reading), { desk.stop() }, icon = Sym.Stop, kind = Kind.OUTLINE) }
        } else
            block {
                Rows({
                    Line(
                        t(if (waiting > 0) R.string.waiting_to_be_read else R.string.nothing_is_running),
                        if (waiting > 0) null else t(R.string.nothing_is_running_note),
                        plainSub = true,
                        value = if (waiting > 0) waiting.toString() else null,
                        trailing =
                            if (waiting > 0) ({ SmallButton(t(R.string.go_on), { desk.read() }, icon = Sym.PlayArrow) })
                            else null,
                    )
                })
            }
        block { Note(t(R.string.never_blocks_note), Sym.Info) }
    }
}

/**
 * A paper the app couldn't read: the picture beside the few values that matter, typed by hand. It then goes on like
 * every other scan.
 */
@Composable
private fun ByHand(arg: String?) {
    val go = LocalGo.current
    val m = model()
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.X04)
    val p = papers() ?: return Loading(Scr.X04)
    val bad = p.scans.filter { it.status == ScanStatus.UNREADABLE }
    val s = p.scan(arg) ?: bad.firstOrNull()
    if (s == null)
        return Page(
            Scr.X04,
            bottom = { MainButton(t(R.string.scan_a_paper), { go(Scr.S302) }, icon = Sym.PhotoCamera) },
        ) {
            block {
                Figure(t(R.string.safe_fallback), t(R.string.all_read), t(R.string.fallback_note), tone = Tone.GOOD)
            }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.latin_and_devanagari),
                            t(R.string.read_on_this_phone),
                            plainSub = true,
                            tag = t(R.string.ready),
                            tagTone = Tone.GOOD,
                        )
                    },
                    {
                        Line(
                            t(R.string.urdu_and_arabic),
                            t(R.string.kept_as_a_picture),
                            plainSub = true,
                            tag = t(R.string.by_hand),
                            tagTone = Tone.WARN,
                        )
                    },
                    { Line(t(R.string.damaged_files), t(R.string.damaged_files_note), plainSub = true) },
                )
            }
        }
    val f =
        rememberForm("hand${s.id}") {
            mapOf(
                "kind" to (if (s.kind == ScanKind.OTHER) ScanKind.HANDWRITTEN else s.kind).name,
                "name" to "",
                "amount" to "",
                "date" to "",
                "no" to "",
            )
        }
    val kind = f.enum("kind", ScanKind.HANDWRITTEN)
    val d = p.document(s.documentIds.firstOrNull())
    val slip = kind in SLIPS || kind == ScanKind.GIFT_ENVELOPE
    val kinds =
        listOf(
            ScanKind.HANDWRITTEN,
            ScanKind.CATERING_BILL,
            ScanKind.CLOTHING_BILL,
            ScanKind.JEWELLERY_BILL,
            ScanKind.GROCERY_BILL,
            ScanKind.PAYMENT_RECEIPT,
            ScanKind.UPI_SCREENSHOT,
            ScanKind.GIFT_ENVELOPE,
            ScanKind.QUOTATION,
            ScanKind.OTHER,
        )
    fun take() {
        val money = f.money("amount")
        if (f["amount"].isNotBlank() && money == null) {
            f.issues = listOf(com.wedledger.core.common.Issue(com.wedledger.core.common.Problem.NOT_A_NUMBER, "amount"))
            return
        }
        val sum = money?.toDecimal()?.toPlainString().orEmpty()
        var r =
            s.reading
                .with(
                    if (kind == ScanKind.GIFT_ENVELOPE) "person" else if (slip) "payee" else "vendor",
                    f["name"].trim(),
                )
                .with(if (slip) "amount" else "total", sum)
                .with("date", f["date"])
                .with(if (slip) "ref" else "invoice", f["no"].trim())
        r = r.copy(kindSure = 100)
        val new =
            s.copy(
                kind = kind,
                status = ScanStatus.REVIEW,
                error = "",
                fields = r.text(),
                confidence = 100,
                fingerprint = com.wedledger.core.reading.Reader.print(r),
            )
        m.send(
            f,
            {
                go.back()
                go.check(new)
            },
        ) { w, op ->
            m.registry.save(w, op, new)
        }
    }
    Page(
        Scr.X04,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.read_again), { go(Scr.S303, s.id) }, it, Sym.Crop, Kind.OUTLINE) },
                {
                    MainButton(
                        t(R.string.take_over),
                        ::take,
                        it,
                        Sym.Check,
                        busy = m.busy,
                        enabled = f["name"].isNotBlank() || f["amount"].isNotBlank(),
                    )
                },
            )
        },
    ) {
        block { Figure(t(R.string.safe_fallback), t(R.string.by_hand), t(R.string.fallback_note)) }
        if (d != null) block { a.Thumbnail(d, Modifier.fillMaxWidth().height(220.dp), 1_000) }
        block {
            Rows({
                Line(
                    t(R.string.original_picture),
                    if (s.status != ScanStatus.UNREADABLE) null
                    else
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
                    plainSub = true,
                    tag = t(if (d == null) R.string.missing_ else R.string.kept_),
                    tagTone = if (d == null) Tone.BAD else Tone.GOOD,
                    onClick = d?.let { { go(Scr.S279, it.id) } },
                )
            })
        }
        block {
            Panel(gap = 12.dp) {
                f.Pick("kind", t(R.string.kind_of_paper), kinds.map { Option(it.name, it.label()) })
                f.Text(
                    "name",
                    t(
                        if (kind == ScanKind.GIFT_ENVELOPE) R.string.name
                        else if (slip) R.string.paid_to else R.string.vendor
                    ),
                )
                Beside(align = Alignment.Top) {
                    f.MoneyBox("amount", t(R.string.amount), Modifier.weight(1f))
                    f.Date("date", t(R.string.date), Modifier.weight(1f), optional = true)
                }
                f.Text(
                    "no",
                    t(if (slip) R.string.reference else R.string.invoice_number),
                    hint = t(R.string.optional),
                    last = true,
                )
                f.OtherIssues("amount")
            }
        }
        if (bad.size > 1)
            block {
                Rows({
                    Line(
                        t(R.string.couldnt_be_read),
                        value = bad.size.toString(),
                        arrow = true,
                        onClick = { go(Scr.S325) },
                    )
                })
            }
        block { Note(t(R.string.urdu_note), Sym.Info) }
    }
}
