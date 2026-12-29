package com.wedledger.core.reporting

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.text.LineBreaker
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import java.io.OutputStream

/**
 * Draws a report on A4 pages. Android shapes the text itself, so Devanagari comes out with its conjuncts, and the fonts
 * go into the file. Where the drawing goes, onto the page of a PDF or a picture, makes no difference; that is how the
 * pages are looked at in tests.
 */
class Paper(
    private val report: Report,
    private val plain: Typeface,
    private val bold: Typeface,
    private val page: (Int, Int) -> String,
) {
    companion object {
        /** Several reports in one file, each beginning on a new page and counting its own pages. */
        fun writePdf(papers: List<Paper>, out: OutputStream) {
            val pdf = PdfDocument()
            try {
                var n = 0
                for (x in papers) for (i in 0 until x.count) {
                    val p = pdf.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, ++n).create())
                    x.draw(p.canvas, i)
                    pdf.finishPage(p)
                }
                pdf.writeTo(out)
            } finally {
                pdf.close()
            }
        }

        const val WIDTH = 595
        const val HEIGHT = 842
        private const val EDGE = 40f
        private const val TOP = 44f
        private const val FOOT = 40f
        private const val PAD = 4f
        private const val INK = 0xFF111114.toInt()
        private const val SOFT = 0xFF5C5C66.toInt()
        private const val LINE = 0xFFD9D9DE.toInt()
        private const val SHADE = 0xFFF1F1F4.toInt()
        private const val RED = 0xFFAE0011.toInt()
    }

    private val wide = WIDTH - 2 * EDGE
    private val steps = ArrayList<Step>()

    /** Something that is drawn as a whole: a row isn't cut in two between pages. */
    private class Step(
        val height: Float,
        /** Drawn again on top of a new page while its table goes on. */
        val head: Step? = null,
        val keep: Boolean = false,
        val draw: (Canvas, Float) -> Unit,
    )

    private fun paint(size: Float, face: Typeface = plain, color: Int = INK) =
        TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textSize = size
            typeface = face
            this.color = color
            /* Digits of one width, so amounts stand under each other. */ fontFeatureSettings = "tnum"
        }

    private val normal = paint(9f)
    private val strong = paint(9f, bold)
    private val small = paint(8f, plain, SOFT)
    private val title = paint(18f, bold)
    private val heading = paint(11.5f, bold)

    private fun lay(t: String, p: TextPaint, w: Float, right: Boolean = false, lines: Int = 6) =
        StaticLayout.Builder.obtain(t, 0, t.length, p, w.toInt().coerceAtLeast(8))
            .setAlignment(if (right) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .setMaxLines(lines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
            .build()

    private fun Canvas.at(x: Float, y: Float, l: StaticLayout) {
        save()
        translate(x, y)
        l.draw(this)
        restore()
    }

    private val rule =
        Paint().apply {
            color = LINE
            strokeWidth = 0.7f
        }
    private val shade = Paint().apply { color = SHADE }

    private val pages: List<List<Pair<Float, Step>>> by lazy {
        build()
        val out = ArrayList<MutableList<Pair<Float, Step>>>()
        var y = TOP
        var now = ArrayList<Pair<Float, Step>>().also { out += it }
        val end = HEIGHT - FOOT
        steps.forEachIndexed { i, s ->
            val with =
                s.height +
                    if (s.keep)
                        steps.getOrNull(i + 1)?.let { n ->
                            n.height + if (n.keep) steps.getOrNull(i + 2)?.height ?: 0f else 0f
                        } ?: 0f
                    else 0f
            if (y + with > end && now.isNotEmpty()) {
                now = ArrayList<Pair<Float, Step>>().also { out += it }
                y = TOP
                s.head?.let { h ->
                    now += y to h
                    y += h.height
                }
            }
            now += y to s
            y += s.height
        }
        out
    }
    val count
        get() = pages.size

    fun draw(canvas: Canvas, number: Int) {
        for ((y, s) in pages[number]) s.draw(canvas, y)
        val foot = lay("WedLedger · ${report.title} · ${report.made}", small, wide * .8f, lines = 1)
        canvas.drawLine(EDGE, HEIGHT - FOOT + 8, WIDTH - EDGE, HEIGHT - FOOT + 8, rule)
        canvas.at(EDGE, HEIGHT - FOOT + 13, foot)
        canvas.at(EDGE + wide * .8f, HEIGHT - FOOT + 13, lay(page(number + 1, count), small, wide * .2f, true))
    }

    fun writePdf(out: OutputStream) = writePdf(listOf(this), out)

    private fun gap(h: Float) {
        steps += Step(h) { _, _ -> }
    }

    private fun text(t: String, p: TextPaint, after: Float, keep: Boolean = false) {
        val l = lay(t, p, wide, lines = 40)
        steps += Step(l.height + after, keep = keep) { c, y -> c.at(EDGE, y, l) }
    }

    private fun build() {
        steps += Step(10f) { c, y -> c.drawRect(EDGE, y, EDGE + 28, y + 3, Paint().apply { color = RED }) }
        text(report.title, title, 4f)
        report.about.filter { it.isNotBlank() }.forEach { text(it, small, 2f) }
        gap(8f)
        for (p in report.parts) {
            when (p) {
                is Part.Text -> text(p.text, normal, 8f)
                is Part.Facts -> {
                    text(p.title, heading, 5f, true)
                    for ((n, v) in p.rows) {
                        val a = lay(n, normal, wide * .6f)
                        val b = lay(v.text(report.lang), strong, wide * .4f, true)
                        val h = maxOf(a.height, b.height) + 2 * PAD
                        steps +=
                            Step(h) { c, y ->
                                c.at(EDGE, y + PAD, a)
                                c.at(EDGE + wide * .6f, y + PAD, b)
                                c.drawLine(EDGE, y + h, WIDTH - EDGE, y + h, rule)
                            }
                    }
                    gap(14f)
                }
                is Part.Table -> table(p)
            }
        }
    }

    private fun table(t: Part.Table) {
        text(t.title, heading, 5f, true)
        val sum = t.columns.sumOf { it.weight.toDouble() }.toFloat()
        val w = t.columns.map { wide * it.weight / sum }
        fun row(cells: List<String>, p: TextPaint, head: Step?, fill: Boolean, keep: Boolean): Step {
            val l = cells.mapIndexed { i, s -> lay(s, p, w[i] - 2 * PAD, t.columns[i].number) }
            val h = l.maxOf { it.height } + 2 * PAD + 1
            return Step(h, head, keep) { c, y ->
                if (fill) c.drawRect(EDGE, y, WIDTH - EDGE, y + h, shade)
                var x = EDGE
                l.forEachIndexed { i, s ->
                    c.at(x + PAD, y + PAD, s)
                    x += w[i]
                }
                c.drawLine(EDGE, y + h, WIDTH - EDGE, y + h, rule)
            }
        }
        val head = row(t.columns.map { it.title }, strong, null, true, true)
        steps += head
        for (r in t.rows) steps += row(r.map { it.text(report.lang) }, normal, head, false, false)
        t.total?.let { r -> steps += row(r.map { it.text(report.lang) }, strong, head, true, false) }
        gap(14f)
    }
}
