package com.wedledger.core.reading

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.log10

/** Brightness of a picture, row by row, from 0 (black) to 255 (white). */
class Grey(val w: Int, val h: Int, val px: IntArray) {
    init {
        require(px.size == w * h)
    }

    operator fun get(x: Int, y: Int) = px[y * w + x]

    /** Averages blocks of pixels until the longer side is at most [most]. */
    fun smaller(most: Int): Grey {
        val k = (maxOf(w, h) + most - 1) / most
        if (k <= 1) return this
        val nw = maxOf(1, w / k)
        val nh = maxOf(1, h / k)
        val out = IntArray(nw * nh)
        for (y in 0 until nh) for (x in 0 until nw) {
            var sum = 0
            var n = 0
            for (yy in y * k until minOf(h, (y + 1) * k)) for (xx in x * k until minOf(w, (x + 1) * k)) {
                sum += px[yy * w + xx]
                n++
            }
            out[y * nw + x] = sum / n
        }
        return Grey(nw, nh, out)
    }

    /** A soft picture, in which single dark letters don't cut a sheet into pieces. */
    fun blur(r: Int): Grey {
        val a = IntArray(px.size)
        val out = IntArray(px.size)
        for (y in 0 until h) {
            var sum = 0
            var n = 0
            for (x in -r until w) {
                if (x + r < w) {
                    sum += px[y * w + x + r]
                    n++
                }
                if (x - r - 1 >= 0) {
                    sum -= px[y * w + x - r - 1]
                    n--
                }
                if (x >= 0) a[y * w + x] = sum / n
            }
        }
        for (x in 0 until w) {
            var sum = 0
            var n = 0
            for (y in -r until h) {
                if (y + r < h) {
                    sum += a[(y + r) * w + x]
                    n++
                }
                if (y - r - 1 >= 0) {
                    sum -= a[(y - r - 1) * w + x]
                    n--
                }
                if (y >= 0) out[y * w + x] = sum / n
            }
        }
        return Grey(w, h, out)
    }
}

/** A point as parts of the picture's width and height, from 0 to 1. */
data class Spot(val x: Float, val y: Float)

/** The four corners of a sheet, clockwise from the top left. */
data class Quad(val tl: Spot, val tr: Spot, val br: Spot, val bl: Spot) {
    val corners
        get() = listOf(tl, tr, br, bl)

    fun with(i: Int, s: Spot) =
        Spot(s.x.coerceIn(0f, 1f), s.y.coerceIn(0f, 1f)).let { p ->
            when (i) {
                0 -> copy(tl = p)
                1 -> copy(tr = p)
                2 -> copy(br = p)
                else -> copy(bl = p)
            }
        }

    /** How large the flattened sheet should be, in pixels of a picture of [w] × [h]. */
    fun size(w: Int, h: Int): Pair<Int, Int> {
        fun far(a: Spot, b: Spot) = hypot((a.x - b.x) * w, (a.y - b.y) * h)
        return maxOf(far(tl, tr), far(bl, br)).toInt().coerceAtLeast(1) to
            maxOf(far(tl, bl), far(tr, br)).toInt().coerceAtLeast(1)
    }

    /** How far the upper edge is from level, in degrees. */
    fun tilt(w: Int, h: Int): Double =
        Math.toDegrees(atan2(((tr.y - tl.y) * h).toDouble(), ((tr.x - tl.x) * w).toDouble()))

    /** A sheet can be flattened only when its corners go round once, without crossing. */
    val isSound: Boolean
        get() {
            val c = corners
            val turns =
                c.indices.map { i ->
                    val a = c[i]
                    val b = c[(i + 1) % 4]
                    val d = c[(i + 2) % 4]
                    (b.x - a.x) * (d.y - b.y) - (b.y - a.y) * (d.x - b.x)
                }
            return turns.all { it > 1e-4f }
        }

    fun moved(o: Quad): Float = corners.zip(o.corners).maxOf { (a, b) -> maxOf(abs(a.x - b.x), abs(a.y - b.y)) }

    companion object {
        val FULL = Quad(Spot(0f, 0f), Spot(1f, 0f), Spot(1f, 1f), Spot(0f, 1f))
    }
}

/** A sheet that was found in a picture. [sure] is 0..100. */
class Edges(val quad: Quad, val sure: Int)

/**
 * Finds a light sheet of paper on something darker. It works on a small grey copy: the picture is divided into light
 * and dark, the largest light area is taken, and the four-cornered shape that fits best around it is the sheet. When
 * nothing fits, it says so instead of guessing; the corners can always be set by hand.
 */
object PaperFinder {
    fun find(picture: Grey): Edges? {
        val g = picture.smaller(240).blur(2)
        val n = g.w * g.h
        val cut = otsu(g.px)
        var lightSum = 0L
        var light = 0
        var darkSum = 0L
        for (v in g.px) if (v > cut) {
            lightSum += v
            light++
        } else darkSum += v
        if (light == 0 || light == n) return null
        val contrast = lightSum / light - darkSum / (n - light)
        if (contrast < 22) return null
        val area = largest(g, cut) ?: return null
        if (area.size < n * 0.12) return null
        val hull = hull(area.outline)
        if (hull.size < 4) return null
        val round = area(hull)
        val q = widest(hull)
        val inside = area(q)
        val fit = inside / round
        val solid = area.size / round
        val quad = order(q.map { Spot(it.x.toFloat() / (g.w - 1), it.y.toFloat() / (g.h - 1)) })
        if (!quad.isSound || fit < 0.84 || solid < 0.5) return null
        val sure =
            100 *
                ((fit - 0.80) / 0.17).coerceIn(0.0, 1.0) *
                ((solid - 0.40) / 0.45).coerceIn(0.0, 1.0) *
                (contrast / 60.0).coerceIn(0.4, 1.0)
        return Edges(quad, sure.toInt())
    }

    private class P(val x: Int, val y: Int)

    private class Area(val size: Int, val outline: List<P>)

    /** The threshold that separates light from dark best. */
    internal fun otsu(px: IntArray): Int {
        val hist = IntArray(256)
        for (v in px) hist[v.coerceIn(0, 255)]++
        var sum = 0L
        for (i in 0..255) sum += i.toLong() * hist[i]
        var b = 0L
        var wb = 0
        var best = 0.0
        var at = 127
        for (i in 0..255) {
            wb += hist[i]
            if (wb == 0) continue
            val wf = px.size - wb
            if (wf == 0) break
            b += i.toLong() * hist[i]
            val d = b.toDouble() / wb - (sum - b).toDouble() / wf
            val v = wb.toDouble() * wf * d * d
            if (v > best) {
                best = v
                at = i
            }
        }
        return at
    }

    private fun largest(g: Grey, cut: Int): Area? {
        val seen = BooleanArray(g.px.size)
        val queue = IntArray(g.px.size)
        var best: Area? = null
        for (s in g.px.indices) {
            if (seen[s] || g.px[s] <= cut) continue
            var head = 0
            var tail = 0
            queue[tail++] = s
            seen[s] = true
            val left = IntArray(g.h) { Int.MAX_VALUE }
            val right = IntArray(g.h) { -1 }
            while (head < tail) {
                val i = queue[head++]
                val x = i % g.w
                val y = i / g.w
                if (x < left[y]) left[y] = x
                if (x > right[y]) right[y] = x
                if (x > 0 && !seen[i - 1] && g.px[i - 1] > cut) {
                    seen[i - 1] = true
                    queue[tail++] = i - 1
                }
                if (x < g.w - 1 && !seen[i + 1] && g.px[i + 1] > cut) {
                    seen[i + 1] = true
                    queue[tail++] = i + 1
                }
                if (y > 0 && !seen[i - g.w] && g.px[i - g.w] > cut) {
                    seen[i - g.w] = true
                    queue[tail++] = i - g.w
                }
                if (y < g.h - 1 && !seen[i + g.w] && g.px[i + g.w] > cut) {
                    seen[i + g.w] = true
                    queue[tail++] = i + g.w
                }
            }
            if (tail > (best?.size ?: 0))
                best =
                    Area(
                        tail,
                        (0 until g.h).filter { right[it] >= 0 }.flatMap { listOf(P(left[it], it), P(right[it], it)) },
                    )
        }
        return best
    }

    private fun cross(o: P, a: P, b: P) = (a.x - o.x).toLong() * (b.y - o.y) - (a.y - o.y).toLong() * (b.x - o.x)

    private fun hull(l: List<P>): List<P> {
        val p = l.sortedWith(compareBy({ it.x }, { it.y }))
        if (p.size < 3) return p
        val out = ArrayList<P>()
        fun half(s: List<P>) {
            val from = out.size
            for (x in s) {
                while (out.size >= from + 2 && cross(out[out.size - 2], out.last(), x) <= 0) out.removeAt(out.size - 1)
                out += x
            }
            out.removeAt(out.size - 1)
        }
        half(p)
        half(p.asReversed())
        return out
    }

    private fun area(p: List<P>): Double =
        abs(
            p.indices.sumOf { i ->
                val a = p[i]
                val b = p[(i + 1) % p.size]
                a.x.toLong() * b.y - b.x.toLong() * a.y
            }
        ) / 2.0

    /**
     * The four points of the hull that enclose the largest area: for each diagonal, the farthest point on either side.
     */
    private fun widest(h: List<P>): List<P> {
        var best = -1L
        var q = h.take(4)
        for (i in h.indices) for (j in i + 2 until h.size) {
            var up = 0L
            var a = -1
            var down = 0L
            var b = -1
            for (k in h.indices) {
                if (k == i || k == j) continue
                val c = cross(h[i], h[j], h[k])
                if (c > up) {
                    up = c
                    a = k
                } else if (-c > down) {
                    down = -c
                    b = k
                }
            }
            if (a >= 0 && b >= 0 && up + down > best) {
                best = up + down
                q = listOf(h[i], h[a], h[j], h[b])
            }
        }
        return q
    }

    private fun order(p: List<Spot>): Quad {
        val cx = p.map { it.x }.average()
        val cy = p.map { it.y }.average()
        val round = p.sortedBy { atan2(it.y - cy, it.x - cx) }
        val first = round.indices.minBy { round[it].x + round[it].y }
        return Quad(round[first], round[(first + 1) % 4], round[(first + 2) % 4], round[(first + 3) % 4])
    }
}

/** Decides when a hand is still enough: the sheet must be found, lie calm and stay so for a moment. */
class Calm(private val holdMs: Long = 900, private val most: Float = 0.02f, private val sure: Int = 60) {
    private var last: Quad? = null
    private var since = 0L

    /** How far the wait has got, from 0 to 1. At 1 the picture is taken. */
    fun next(e: Edges?, now: Long): Float {
        val before = last
        if (e == null || e.sure < sure) {
            last = null
            return 0f
        }
        if (before == null || before.moved(e.quad) > most) {
            since = now
            last = e.quad
            return 0f
        }
        return ((now - since).toFloat() / holdMs).coerceIn(0f, 1f)
    }

    fun reset() {
        last = null
    }
}

/** What a photo is like before it is read. [sharp] and [glare] are 0..100. */
class Look(val light: Int, val sharp: Int, val glare: Int) {
    val isDark
        get() = light < 70

    val isBlurred
        get() = sharp < 35

    val hasGlare
        get() = glare > 12

    val isFine
        get() = !isDark && !isBlurred && !hasGlare

    companion object {
        fun of(picture: Grey): Look {
            val g = picture.smaller(900)
            var sum = 0L
            var sum2 = 0.0
            var n = 0
            var strong = 0
            for (v in g.px) sum += v
            // Edges of letters: the second difference is large where print is sharp and small where it is smeared.
            for (y in 1 until g.h - 1) for (x in 1 until g.w - 1) {
                val i = y * g.w + x
                val d = 4 * g.px[i] - g.px[i - 1] - g.px[i + 1] - g.px[i - g.w] - g.px[i + g.w]
                if (abs(d) > 24) {
                    sum2 += d.toDouble() * d
                    strong++
                }
                n++
            }
            val edge = if (strong < n / 2000 + 1) 0.0 else sum2 / strong
            val sharp = if (edge <= 0) 0 else ((log10(edge) - 2.9) / 1.5 * 100).toInt().coerceIn(0, 100)
            // Glare: patches that are burnt out completely beside paper that isn't.
            val cell = 24
            var burnt = 0
            var cells = 0
            val means = ArrayList<Int>()
            for (y in 0 until g.h / cell) for (x in 0 until g.w / cell) {
                var s = 0
                for (yy in 0 until cell) for (xx in 0 until cell) s += g.px[(y * cell + yy) * g.w + x * cell + xx]
                val m = s / (cell * cell)
                means += m
                if (m >= 252) burnt++
                cells++
            }
            val normal = means.filter { it < 252 }.sorted().let { if (it.isEmpty()) 255 else it[it.size * 3 / 4] }
            return Look((sum / g.px.size).toInt(), sharp, if (cells == 0 || normal > 225) 0 else burnt * 100 / cells)
        }
    }
}

enum class Filter {
    /** As photographed. */
    PLAIN,
    /** Shadows and yellow light are taken out, colours stay. */
    CLEAN,
    /** Black print on white. */
    CRISP,
    /** For faded thermal paper and carbon copies. */
    STRONG,
}

/**
 * Takes shadows out of a photo of paper. The brightness of the empty paper is measured in small squares, and every
 * pixel is compared with the paper around it, so a grey corner becomes as white as the rest. Works row by row, because
 * a photo of many megapixels doesn't fit into memory twice.
 */
class Ink(private val w: Int, private val h: Int) {
    private val cell = (maxOf(w, h) / 48).coerceAtLeast(8)
    private val cw = (w + cell - 1) / cell
    private val ch = (h + cell - 1) / cell
    private val hist = IntArray(cw * ch * 32)
    private var paper = FloatArray(0)

    fun measure(y: Int, row: IntArray) {
        val cy = y / cell
        for (x in 0 until w step 2) hist[(cy * cw + x / cell) * 32 + (light(row[x]) shr 3)]++
    }

    fun measured() {
        var g =
            FloatArray(cw * ch) { c ->
                var all = 0
                for (i in 0 until 32) all += hist[c * 32 + i]
                var above = all / 8
                var b = 31
                while (b > 0 && above >= hist[c * 32 + b]) {
                    above -= hist[c * 32 + b]
                    b--
                }
                b * 8f + 4f
            }
        // A square that is full of print has no empty paper; its neighbours know better.
        g =
            FloatArray(g.size) { c ->
                val x = c % cw
                val y = c / cw
                var m = 0f
                for (yy in maxOf(0, y - 1)..minOf(ch - 1, y + 1)) for (xx in maxOf(0, x - 1)..minOf(cw - 1, x + 1)) m =
                    maxOf(m, g[yy * cw + xx])
                m
            }
        paper =
            FloatArray(g.size) { c ->
                val x = c % cw
                val y = c / cw
                var s = 0f
                var n = 0
                for (yy in maxOf(0, y - 1)..minOf(ch - 1, y + 1)) for (xx in maxOf(0, x - 1)..minOf(cw - 1, x + 1)) {
                    s += g[yy * cw + xx]
                    n++
                }
                (s / n).coerceAtLeast(40f)
            }
    }

    fun apply(y: Int, row: IntArray, f: Filter) {
        if (f == Filter.PLAIN) return
        val fy = ((y + 0.5f) / cell - 0.5f).coerceIn(0f, (ch - 1).toFloat())
        val y0 = fy.toInt()
        val y1 = minOf(ch - 1, y0 + 1)
        val ty = fy - y0
        for (x in 0 until w) {
            val fx = ((x + 0.5f) / cell - 0.5f).coerceIn(0f, (cw - 1).toFloat())
            val x0 = fx.toInt()
            val x1 = minOf(cw - 1, x0 + 1)
            val tx = fx - x0
            val p =
                (paper[y0 * cw + x0] * (1 - tx) + paper[y0 * cw + x1] * tx) * (1 - ty) +
                    (paper[y1 * cw + x0] * (1 - tx) + paper[y1 * cw + x1] * tx) * ty
            val k = 250f / p
            val c = row[x]
            row[x] =
                if (f == Filter.CLEAN)
                    (0xFF shl 24) or (part(c shr 16, k) shl 16) or (part(c shr 8, k) shl 8) or part(c, k)
                else {
                    val v = light(c) * k
                    val lo = if (f == Filter.CRISP) 105f else 190f
                    val hi = if (f == Filter.CRISP) 200f else 242f
                    val t = ((v - lo) / (hi - lo)).coerceIn(0f, 1f)
                    val o = (t * t * (3 - 2 * t) * 255).toInt()
                    (0xFF shl 24) or (o * 0x010101)
                }
        }
    }

    private fun part(c: Int, k: Float) = ((c and 0xFF) * k).toInt().coerceAtMost(255)

    companion object {
        fun light(c: Int) = ((c shr 16 and 0xFF) * 77 + (c shr 8 and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
    }
}
