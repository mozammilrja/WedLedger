package com.wedledger.core.scan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Debug
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wedledger.core.data.DocumentStore
import com.wedledger.core.designsystem.WlFonts
import com.wedledger.core.reading.Filter
import com.wedledger.core.reading.Look
import com.wedledger.core.reading.PaperFinder
import com.wedledger.core.reading.Quad
import com.wedledger.core.testing.Sample
import com.wedledger.core.testing.Samples
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Where the time of reading one page goes, step by step as [ScanDesk] does them. It demands nothing: an emulator is not
 * a phone. The number of processor cores decides more than anything the app does (docs/PERFORMANCE_REPORT.md): start it
 * with CORES=8 scripts/phone.sh. The result is written to files/ocr/timing.tsv.
 */
@RunWith(AndroidJUnit4::class)
class OcrTiming {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val fonts by lazy { WlFonts(context) }
    private val file = File(File(context.filesDir, "ocr").apply { mkdirs() }, "timing.tsv")

    private fun line(vararg a: Any) {
        val s = a.joinToString("\t")
        file.appendText(s + "\n")
        android.util.Log.i("WLTIME", s)
    }

    private fun ms(from: Long) = (System.nanoTime() - from) / 1_000_000

    /** A sheet of the proportions and size a 12-megapixel camera delivers, as JPEG. */
    private fun photo(s: Sample): ByteArray {
        val b = Bitmap.createBitmap(3_000, 4_000, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.rgb(90, 70, 45))
        val k = minOf(2_600f / Sample.WIDTH, 3_600f / s.height)
        c.translate((3_000 - Sample.WIDTH * k) / 2, (4_000 - s.height * k) / 2)
        c.scale(k, k)
        c.drawRect(
            0f,
            0f,
            Sample.WIDTH.toFloat(),
            s.height.toFloat(),
            Paint().apply { color = Color.rgb(236, 234, 228) },
        )
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (x in s.prints) {
            p.typeface = if (x.bold) fonts.strong else fonts.plain
            p.textSize = x.size.toFloat()
            p.textAlign = if (x.end) Paint.Align.RIGHT else Paint.Align.LEFT
            c.drawText(x.text, x.x.toFloat(), (x.y + x.size).toFloat(), p)
        }
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    @Test
    fun steps() {
        file.delete()
        val reader = TextReader()
        val all = Samples.ALL.filterIndexed { i, _ -> i % 16 == 0 }
        line(
            "id",
            "decode",
            "look",
            "edges",
            "flatten",
            "filter",
            "enlarge",
            "size",
            "latin",
            "devanagari",
            "both",
            "PSS MB",
        )
        for (s in all) {
            val jpeg = photo(s)
            var t = System.nanoTime()
            val raw = DocumentStore.photo({ jpeg.inputStream() }, ScanDesk.SIDE)!!
            val decode = ms(t)
            t = System.nanoTime()
            val g = Pictures.grey(raw)
            Look.of(g)
            val look = ms(t)
            t = System.nanoTime()
            val q = PaperFinder.find(g)?.takeIf { it.sure >= 45 }?.quad ?: Quad.FULL
            val edges = ms(t)
            t = System.nanoTime()
            val flat = Pictures.flatten(raw, q)
            val flatten = ms(t)
            t = System.nanoTime()
            val clean = Pictures.filter(flat, Filter.CLEAN)
            val filter = ms(t)
            t = System.nanoTime()
            val ready = Pictures.enlarge(clean)
            val enlarge = ms(t)
            t = System.nanoTime()
            runBlocking { reader.read(ready, Letters.LATIN) }
            val latin = ms(t)
            t = System.nanoTime()
            runBlocking { reader.read(ready, Letters.DEVANAGARI) }
            val devanagari = ms(t)
            val size = "${ready.width}x${ready.height}"
            val pss = Debug.getPss() / 1024
            line(s.id, decode, look, edges, flatten, filter, enlarge, size, latin, devanagari, latin + devanagari, pss)
        }
    }
}
