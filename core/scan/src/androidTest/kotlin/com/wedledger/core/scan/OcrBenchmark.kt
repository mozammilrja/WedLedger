package com.wedledger.core.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wedledger.core.designsystem.R
import com.wedledger.core.designsystem.WlFonts
import com.wedledger.core.reading.Filter
import com.wedledger.core.reading.PaperFinder
import com.wedledger.core.reading.Quad
import com.wedledger.core.reading.Reader
import com.wedledger.core.reading.Reading
import com.wedledger.core.testing.Holdout
import com.wedledger.core.testing.Sample
import com.wedledger.core.testing.Samples
import com.wedledger.core.testing.Score
import com.wedledger.core.testing.Unseen
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Made-up documents, drawn as pictures, spoiled in different ways and read by the real text recognition. The pictures
 * are painted, not photographed: the numbers say how the whole chain copes with print, angle, shadow and noise, but not
 * how it copes with handwriting or with a certain camera. Without an option these are the 65 documents the reading
 * rules were written with; "-e set unseen" takes the ones they were not. "-e print roboto" and "-e print jakarta" print
 * them in another typeface. That matters a lot: see docs/OCR_BENCHMARK.md.
 */
@RunWith(AndroidJUnit4::class)
class OcrBenchmark {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val out =
        File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "ocr").apply { mkdirs() }
    private val print = InstrumentationRegistry.getArguments().getString("print") ?: "instrument"
    private val plain by lazy { face(400) }
    private val strong by lazy { face(600) }

    /** The typeface of the papers must not follow the app's own: when that changed, so did every result. */
    private fun face(weight: Int): Typeface {
        fun font(id: Int) =
            FontFamily.Builder(
                    Font.Builder(context.resources, id)
                        .setWeight(weight)
                        .setFontVariationSettings("'wght' $weight")
                        .build()
                )
                .build()
        return when (print) {
            "roboto" -> Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), weight, false)
            "jakarta" -> WlFonts(context).let { if (weight == 400) it.plain else it.strong }
            "instrument" ->
                Typeface.CustomFallbackBuilder(font(R.font.instrument_sans))
                    .addCustomFallback(font(R.font.wix_madefor_display))
                    .addCustomFallback(font(R.font.noto_sans_devanagari))
                    .setSystemFallback("sans-serif")
                    .build()
            else -> error("Unknown typeface $print")
        }
    }

    private val reader = TextReader()
    private val corpus = InstrumentationRegistry.getArguments().getString("set")
    private val samples =
        when (corpus) {
            "holdout" -> Holdout.ALL
            "unseen" -> Unseen.ALL
            null -> Samples.ALL
            else -> error("Unknown OCR corpus $corpus")
        }
    private val mark = corpus?.let { "${it}_" }.orEmpty() + if (print == "instrument") "" else "${print}_"

    enum class Look {
        SCAN,
        PHOTO,
        THERMAL,
    }

    private fun draw(s: Sample, ink: Int = Color.BLACK, paper: Int = Color.WHITE, k: Float = 1.7f): Bitmap {
        val b = Bitmap.createBitmap((Sample.WIDTH * k).toInt(), (s.height * k).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(paper)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
        for (x in s.prints) {
            p.typeface = if (x.bold) strong else plain
            p.textSize = x.size * k
            p.textAlign = if (x.end) Paint.Align.RIGHT else Paint.Align.LEFT
            c.drawText(x.text, x.x * k, (x.y + x.size) * k, p)
        }
        return b
    }

    /**
     * The sheet in its own proportions on a dark table, seen at an angle, half in shadow, with the noise of a small
     * camera and saved as JPEG.
     */
    private fun photograph(sheet: Bitmap, seed: Long): Bitmap {
        val r = Random(seed)
        val w = 1_800
        val h = maxOf(500, (w * 0.82f * sheet.height / sheet.width / 0.86f).toInt())
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.rgb(70 + r.nextInt(40), 55 + r.nextInt(30), 45))
        fun j() = (r.nextFloat() - 0.5f) * 0.07f
        val to =
            floatArrayOf(
                (0.09f + j()) * w,
                (0.07f + j()) * h,
                (0.91f + j()) * w,
                (0.07f + j()) * h,
                (0.92f + j()) * w,
                (0.93f + j()) * h,
                (0.08f + j()) * w,
                (0.93f + j()) * h,
            )
        val m =
            Matrix().apply {
                setPolyToPoly(
                    floatArrayOf(
                        0f,
                        0f,
                        sheet.width.toFloat(),
                        0f,
                        sheet.width.toFloat(),
                        sheet.height.toFloat(),
                        0f,
                        sheet.height.toFloat(),
                    ),
                    0,
                    to,
                    0,
                    4,
                )
            }
        c.drawBitmap(sheet, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        c.drawRect(
            0f,
            0f,
            w.toFloat(),
            h.toFloat(),
            Paint().apply {
                shader =
                    LinearGradient(
                        0f,
                        0f,
                        w.toFloat(),
                        h * 0.6f,
                        Color.argb(0, 0, 0, 0),
                        Color.argb(120, 0, 0, 0),
                        Shader.TileMode.CLAMP,
                    )
            },
        )
        noise(b, r, 14)
        return jpeg(b, 78)
    }

    private fun noise(b: Bitmap, r: Random, most: Int) {
        val row = IntArray(b.width)
        for (y in 0 until b.height) {
            b.getPixels(row, 0, b.width, 0, y, b.width, 1)
            for (x in row.indices) {
                val n = (r.nextGaussian() * most / 2).toInt()
                val v = row[x]
                row[x] =
                    Color.rgb(
                        (Color.red(v) + n).coerceIn(0, 255),
                        (Color.green(v) + n).coerceIn(0, 255),
                        (Color.blue(v) + n).coerceIn(0, 255),
                    )
            }
            b.setPixels(row, 0, b.width, 0, y, b.width, 1)
        }
    }

    private fun jpeg(b: Bitmap, q: Int): Bitmap =
        ByteArrayOutputStream()
            .also { b.compress(Bitmap.CompressFormat.JPEG, q, it) }
            .toByteArray()
            .let { BitmapFactory.decodeByteArray(it, 0, it.size) }

    /**
     * Every page is written down as soon as it was read. The words are kept too: the parsers can then be measured again
     * on a computer, without a phone.
     */
    private fun run(look: Look) {
        val words = File(out, "${mark}words_${look.name.lowercase()}.tsv").apply { delete() }
        runBlocking { reader.read(draw(Samples.ALL.first())) }
        val scores = ArrayList<Score>()
        for (s in samples) {
            val picture =
                when (look) {
                    Look.SCAN -> draw(s)
                    Look.PHOTO -> photograph(draw(s), s.id.toLong())
                    Look.THERMAL ->
                        draw(s, Color.rgb(128, 128, 134), Color.rgb(226, 224, 218)).also {
                            noise(it, Random(s.id.toLong()), 16)
                        }
                }
            val from = System.nanoTime()
            var edges: Quad? = null
            val ready =
                if (look == Look.PHOTO) {
                    edges = PaperFinder.find(Pictures.grey(picture, 480))?.quad
                    Pictures.flatten(picture, edges ?: Quad.FULL)
                } else picture
            val good =
                Pictures.enlarge(
                    Pictures.filter(
                        ready,
                        when (look) {
                            Look.SCAN -> Filter.PLAIN
                            Look.PHOTO -> Filter.CLEAN
                            Look.THERMAL -> Filter.STRONG
                        },
                    )
                )
            val prepared = System.nanoTime()
            val page = runBlocking { reader.read(good) }
            val done = System.nanoTime()
            words.appendText(
                "${s.id}\t${(prepared - from) / 1_000_000}\t${(done - prepared) / 1_000_000}\t${if (look != Look.PHOTO) "-" else if (edges != null) "found" else "missed"}\t${Reading(listOf(page)).text()}\n"
            )
            scores += Score.of(s, Reader.read(listOf(page), Score.TODAY))
            if (s.id % 20 == 5)
                File(out, "$mark${look.name.lowercase()}_${s.id}.jpg").outputStream().use {
                    picture.compress(Bitmap.CompressFormat.JPEG, 80, it)
                }
        }
        val text = "$mark$look: ${Score.summary(scores)}"
        android.util.Log.i("WLBENCH", text)
        File(out, "${mark}summary_${look.name.lowercase()}.txt").writeText(text)
        // Nothing is demanded of the unseen ones or of another typeface: what comes out is the result.
        if (corpus == null && print == "instrument")
            assertTrue(text, scores.sumOf { it.fieldsRight } >= scores.sumOf { it.fields } * 0.9)
    }

    @Test fun scan() = run(Look.SCAN)

    @Test fun photo() = run(Look.PHOTO)

    @Test fun thermal() = run(Look.THERMAL)
}
