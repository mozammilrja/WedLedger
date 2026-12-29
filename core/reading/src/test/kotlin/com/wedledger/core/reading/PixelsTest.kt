package com.wedledger.core.reading

import java.util.Random
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pictures are painted here: a light sheet with lines of print on a darker table, seen at an angle, with shadow, noise
 * and blur.
 */
class PixelsTest {
    private val w = 600
    private val h = 800

    private fun inside(q: Quad, x: Float, y: Float): Boolean =
        q.corners.indices.all { i ->
            val a = q.corners[i]
            val b = q.corners[(i + 1) % 4]
            (b.x - a.x) * (y - a.y) - (b.y - a.y) * (x - a.x) >= 0
        }

    private fun photo(
        q: Quad?,
        paper: Int = 215,
        table: Int = 90,
        noise: Int = 14,
        shadow: Double = 0.0,
        print: Boolean = true,
        seed: Long = 1,
    ): Grey {
        val r = Random(seed)
        return Grey(
            w,
            h,
            IntArray(w * h) { i ->
                val x = i % w
                val y = i / w
                val fx = x / (w - 1f)
                val fy = y / (h - 1f)
                val on = q != null && inside(q, fx, fy)
                val ink =
                    on &&
                        print &&
                        y % 26 in 8..15 &&
                        x % 9 < 6 &&
                        inside(q!!, fx - 0.06f, fy - 0.04f) &&
                        inside(q, fx + 0.06f, fy + 0.04f)
                val v = (if (ink) 45 else if (on) paper else table) * (1 - shadow * fx)
                (v + r.nextInt(noise * 2 + 1) - noise).toInt().coerceIn(0, 255)
            },
        )
    }

    private val sheet = Quad(Spot(0.17f, 0.12f), Spot(0.86f, 0.16f), Spot(0.82f, 0.91f), Spot(0.12f, 0.86f))

    private fun near(a: Quad, b: Quad, most: Float) =
        a.corners.zip(b.corners).all { (p, q) -> abs(p.x - q.x) <= most && abs(p.y - q.y) <= most }

    @Test
    fun `a sheet on a table is found, askew and in shadow`() {
        for ((name, g) in
            listOf(
                "plain" to photo(sheet),
                "noisy" to photo(sheet, noise = 30),
                "in shadow" to photo(sheet, shadow = 0.35),
                "grey paper" to photo(sheet, paper = 170, table = 70),
                "without print" to photo(sheet, print = false),
            )) {
            val e = PaperFinder.find(g)
            assertNotNull(name, e)
            assertTrue("$name: ${e!!.quad}", near(sheet, e.quad, 0.025f))
            assertTrue("$name ${e.sure}", e.sure >= 60)
        }
    }

    @Test
    fun `no sheet, no guess`() {
        assertNull(PaperFinder.find(photo(null)))
        assertNull("a table without contrast", PaperFinder.find(photo(sheet, paper = 120, table = 112, print = false)))
        val r = Random(3)
        assertNull("only noise", PaperFinder.find(Grey(w, h, IntArray(w * h) { r.nextInt(256) })))
    }

    @Test
    fun `a bright round plate is no sheet`() =
        assertNull(
            PaperFinder.find(
                Grey(
                    w,
                    h,
                    IntArray(w * h) { i ->
                        val dx = i % w - 300
                        val dy = i / w - 400
                        if (dx * dx + dy * dy < 220 * 220) 220 else 80
                    },
                )
            )
        )

    @Test
    fun `corners, size and tilt`() {
        val q = Quad(Spot(0f, 0f), Spot(1f, 0.1f), Spot(1f, 1f), Spot(0f, 0.9f))
        assertTrue(q.isSound)
        assertEquals(11.3, q.tilt(500, 1000), 0.2)
        val (a, b) = Quad.FULL.size(1000, 1400)
        assertEquals(1000, a)
        assertEquals(1400, b)
        assertFalse("crossed", Quad(Spot(0f, 0f), Spot(1f, 1f), Spot(1f, 0f), Spot(0f, 1f)).isSound)
        assertEquals(Spot(1f, 0f), Quad.FULL.with(1, Spot(3f, -1f)).tr)
    }

    @Test
    fun `the picture is taken when the hand is calm`() {
        val c = Calm(900)
        val e = Edges(sheet, 90)
        assertEquals(0f, c.next(e, 1_000))
        assertTrue(c.next(e, 1_450) in 0.4f..0.6f)
        val moved = Edges(sheet.with(0, Spot(0.25f, 0.2f)), 90)
        assertEquals("moving starts it again", 0f, c.next(moved, 1_600))
        assertEquals(1f, c.next(moved, 2_600))
        assertEquals("the sheet was lost", 0f, c.next(null, 2_700))
        assertEquals(0f, c.next(Edges(sheet, 30), 2_800))
    }

    @Test
    fun `sharp, smeared, dark`() {
        val sharp = Look.of(photo(Quad.FULL, noise = 4))
        val soft = Look.of(photo(Quad.FULL, noise = 4).blur(5))
        assertTrue("sharp ${sharp.sharp}", !sharp.isBlurred)
        assertTrue("soft ${soft.sharp}", soft.isBlurred)
        assertTrue(sharp.sharp > soft.sharp + 25)
        assertTrue(Look.of(photo(Quad.FULL, paper = 60, noise = 3)).isDark)
        assertTrue(sharp.isFine)
    }

    @Test
    fun `glare is noticed, white paper isn't glare`() {
        val p = photo(Quad.FULL, paper = 200, noise = 4)
        val g =
            Grey(w, h, p.px.copyOf().also { a -> for (y in 200 until 520) for (x in 150 until 480) a[y * w + x] = 255 })
        assertTrue(Look.of(g).hasGlare)
        assertFalse(Look.of(p).hasGlare)
        assertFalse(Look.of(photo(Quad.FULL, paper = 250, noise = 2)).hasGlare)
    }

    private fun clean(g: Grey, f: Filter): Grey {
        val i = Ink(g.w, g.h)
        val row = IntArray(g.w)
        fun load(y: Int) {
            for (x in 0 until g.w) row[x] = (0xFF shl 24) or (g[x, y] * 0x010101)
        }
        for (y in 0 until g.h) {
            load(y)
            i.measure(y, row)
        }
        i.measured()
        val out = IntArray(g.w * g.h)
        for (y in 0 until g.h) {
            load(y)
            i.apply(y, row, f)
            for (x in 0 until g.w) out[y * g.w + x] = Ink.light(row[x])
        }
        return Grey(g.w, g.h, out)
    }

    @Test
    fun `shadows go, print stays`() {
        val g = photo(Quad.FULL, paper = 210, noise = 5, shadow = 0.6)
        fun paper(p: Grey, x: Int) = p[x, 390]
        fun ink(p: Grey, x: Int): Int {
            val from = x - x % 9
            return (0 until 6).minOf { p[from + it, 400 - 400 % 26 + 11] }
        }
        assertTrue("the shadow is there", paper(g, 60) - paper(g, 540) > 90)
        for (f in listOf(Filter.CLEAN, Filter.CRISP, Filter.STRONG)) {
            val c = clean(g, f)
            assertTrue("$f left ${paper(c, 60)} right ${paper(c, 540)}", paper(c, 60) > 225 && paper(c, 540) > 225)
            assertTrue("$f ink ${ink(c, 60)} ${ink(c, 540)}", ink(c, 60) < 110 && ink(c, 540) < 110)
        }
        assertEquals(g.px.toList(), clean(g, Filter.PLAIN).px.toList())
    }

    @Test
    fun `faded print becomes readable`() {
        val faint = Grey(w, h, IntArray(w * h) { i -> if (i / w % 26 in 8..15 && i % w % 9 < 6) 178 else 205 })
        val c = clean(faint, Filter.STRONG)
        assertTrue(
            "ink ${c[2, 400 - 400 % 26 + 11]} paper ${c[300, 390]}",
            c[2, 400 - 400 % 26 + 11] < 190 && c[300, 390] > 240,
        )
    }
}
