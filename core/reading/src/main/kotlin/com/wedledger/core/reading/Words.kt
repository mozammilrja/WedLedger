package com.wedledger.core.reading

import com.wedledger.core.model.latinDigits
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One word as the text recognition found it. Places are in ten-thousandths of the page's width and height, so they fit
 * the picture in every size.
 */
@Serializable
data class Word(
    val t: String,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
    /** How sure the recognition is, 0..100, or -1 when it doesn't say. */
    val c: Int = -1,
) {
    val right
        get() = x + w

    val bottom
        get() = y + h

    val middle
        get() = y + h / 2

    val sure
        get() = if (c < 0) 75 else c

    val box
        get() = Box(x, y, w, h)
}

@Serializable
data class Box(val x: Int, val y: Int, val w: Int, val h: Int) {
    fun with(o: Box): Box {
        val l = minOf(x, o.x)
        val t = minOf(y, o.y)
        return Box(l, t, maxOf(x + w, o.x + o.w) - l, maxOf(y + h, o.y + o.h) - t)
    }
}

/** The words of one page. [tall] is a thousand times its height divided by its width. */
@Serializable data class PageText(val words: List<Word> = emptyList(), val tall: Int = 1414)

/** A value that was found, where it stood, and what else it could be. [fixed] is set once the user looked at it. */
@Serializable
data class Found(
    val key: String,
    val value: String,
    val sure: Int,
    val page: Int = 0,
    val box: Box? = null,
    val raw: String = "",
    val options: List<String> = emptyList(),
    val fixed: Boolean = false,
)

/**
 * One line of a bill or list. Quantities and amounts are plain numbers as text; empty means that nothing was found,
 * never zero.
 */
@Serializable
data class Item(
    val name: String,
    val qty: String = "",
    val unit: String = "",
    val rate: String = "",
    val amount: String = "",
    val sure: Int = 0,
    val page: Int = 0,
    val box: Box? = null,
    /** Quantity times rate gives the amount. */
    val adds: Boolean = false,
    val raw: String = "",
    val gone: Boolean = false,
    val fixed: Boolean = false,
)

/** One line of a bank statement. */
@Serializable
data class Entry(
    val date: String,
    val text: String,
    val out: String = "",
    val into: String = "",
    val balance: String = "",
    val ref: String = "",
    val sure: Int = 0,
    val page: Int = 0,
    val box: Box? = null,
)

/**
 * What was done with a page before it was read. The corners are in ten-thousandths; without them the whole picture is
 * used.
 */
@Serializable
data class Prep(
    val quad: List<Int> = emptyList(),
    val turn: Int = 0,
    val filter: Filter = Filter.CLEAN,
    /** Set by hand, so nothing is looked for again. */
    val fixed: Boolean = false,
    val light: Int = -1,
    val sharp: Int = -1,
    val glare: Int = 0,
) {
    val corners: Quad
        get() =
            if (quad.size != 8) Quad.FULL
            else
                quad
                    .map { it / 10_000f }
                    .let { Quad(Spot(it[0], it[1]), Spot(it[2], it[3]), Spot(it[4], it[5]), Spot(it[6], it[7])) }

    fun with(q: Quad) =
        copy(
            quad =
                if (q == Quad.FULL) emptyList()
                else q.corners.flatMap { listOf((it.x * 10_000).toInt(), (it.y * 10_000).toInt()) }
        )
}

/**
 * Everything that was read from one document. It is stored with the scan, so the check can be continued at any time.
 */
@Serializable
data class Reading(
    val pages: List<PageText> = emptyList(),
    val found: List<Found> = emptyList(),
    val items: List<Item> = emptyList(),
    val entries: List<Entry> = emptyList(),
    val prep: List<Prep> = emptyList(),
    /** Which vendor, category, ceremony… the user chose while checking. */
    val chosen: Map<String, String> = emptyMap(),
    /** How sure the kind of document is. */
    val kindSure: Int = 0,
    val ms: Long = 0,
) {
    operator fun get(key: String): Found? = found.find { it.key == key }

    fun value(key: String): String = get(key)?.value.orEmpty()

    /** With a value set by hand. An empty value takes the field away. */
    fun with(key: String, value: String): Reading =
        copy(
            found =
                found.filter { it.key != key } +
                    if (value.isBlank()) emptyList()
                    else listOf((get(key) ?: Found(key, "", 0)).copy(value = value, sure = 100, fixed = true))
        )

    /** What still has to be looked at. */
    val doubtful
        get() = found.filter { !it.fixed && it.sure < SURE }

    val doubtfulItems
        get() = items.filter { !it.gone && !it.fixed && it.sure < SURE }

    val sure: Int
        get() =
            (found.map { it.sure } + items.filter { !it.gone }.map { it.sure }).let {
                if (it.isEmpty()) 0 else (it.average() * 0.5 + it.min() * 0.5).toInt()
            }

    fun text() = json.encodeToString(serializer(), this)

    companion object {
        /** From here on a value counts as clearly read. */
        const val SURE = 85
        const val POOR = 60
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = false
        }

        /** Null for texts that aren't a reading. */
        fun of(text: String): Reading? =
            if (!text.startsWith("{")) null else runCatching { json.decodeFromString(serializer(), text) }.getOrNull()
    }
}

/**
 * Words that stand on one line of the paper, from left to right. Tables come out of the recognition column by column;
 * this puts their rows together again.
 */
class Row(val words: List<Word>, val page: Int, val tall: Int) {
    val text = words.joinToString(" ") { it.t }
    val low = text.lowercase().latinDigits().replace(Regex("""\bup[l1|]\b"""), "upi")
    val top = words.minOf { it.y }
    val bottom = words.maxOf { it.bottom }
    val left = words.minOf { it.x }
    val right = words.maxOf { it.right }
    val height = words.map { it.h }.sorted()[words.size / 2]
    val sure = words.map { it.sure }.average().toInt()
    val box
        get() = words.map { it.box }.reduce(Box::with)

    val numbers: List<Num> by lazy { Numerals.of(this) }
    /** Numbers that stand for themselves: neither the running number in front nor a quantity with its unit. */
    val bare: List<Num> by lazy {
        numbers.filterIndexed { i, n ->
            val last = n.words.last()
            val next = words.getOrNull(words.indexOf(last) + 1)
            !(i == 0 &&
                n.words.first() === words.first() &&
                Regex("""[(\[]?\d{1,3}[.)\]]""").matches(n.raw.latinDigits())) &&
                Units.of(n.raw.latinDigits().dropWhile { !it.isLetter() }) == null &&
                (next == null || Units.of(next.t) == null)
        }
    }
    /** Words that aren't part of a number. */
    val plain: List<Word> by lazy {
        val used = numbers.flatMap { it.words }.toSet()
        words.filter { it !in used }
    }

    /** The words between wide gaps: what a table has in one of its fields. */
    val cells: List<List<Word>> by lazy {
        val out = ArrayList<ArrayList<Word>>()
        for (w in words) {
            val last = out.lastOrNull()?.last()
            if (last == null || w.x - last.right > gap(height) * 1.2) out += arrayListOf(w) else out.last() += w
        }
        out
    }

    /** The width of a letter's height: heights and widths are measured against different sides of the page. */
    fun gap(h: Int) = h.toLong() * tall / 1000

    companion object {
        fun of(p: PageText, page: Int): List<Row> {
            val open = ArrayList<ArrayList<Word>>()
            // From left to right, each word joins the line whose last word stands at the same height. A page that is
            // slightly askew doesn't matter that way.
            val all = p.words.filter { it.t.isNotBlank() && it.w > 0 && it.h > 0 }.map(Word::own)
            for (w in once(all).sortedBy { it.x }) {
                val fit =
                    open
                        .filter { l ->
                            val o = l.last()
                            val step = kotlin.math.abs(o.middle - w.middle)
                            step < 0.55 * minOf(o.h, w.h) || step < 0.35 * maxOf(o.h, w.h)
                        }
                        .minByOrNull { kotlin.math.abs(it.last().middle - w.middle) }
                if (fit != null && fit.last().right <= w.x + w.w / 2) fit += w else open += arrayListOf(w)
            }
            return open.map { Row(it, page, p.tall) }.sortedBy { r -> r.words.map { it.middle }.average() }
        }

        /**
         * The recognition sometimes gives the same word twice, once on its own and once as part of a line, or two
         * readings of one place. The surer one stays.
         */
        private fun once(l: List<Word>): List<Word> {
            val out = ArrayList<Word>()
            for (w in l.sortedByDescending { it.sure }) if (
                out.none { o ->
                    val wide = minOf(o.right, w.right) - maxOf(o.x, w.x)
                    val high = minOf(o.bottom, w.bottom) - maxOf(o.y, w.y)
                    high > 0.5 * w.h &&
                        wide > 0.6 * w.w &&
                        (o.t == w.t || o.t.contains(w.t) && w.t.length <= 2 || wide > 0.6 * o.w)
                }
            )
                out += w
            return out
        }

        /**
         * All pages in order. A long bill photographed in parts repeats some lines: what ends one page and begins the
         * next in the same words is taken once.
         */
        fun of(pages: List<PageText>): List<Row> {
            val out = ArrayList<Row>()
            var before: List<Row> = emptyList()
            for ((i, p) in pages.withIndex()) {
                val now = of(p, i)
                val twice = overlap(before, now)
                out += now.drop(twice)
                before = now
            }
            return out
        }

        /**
         * How many lines at the start of [b] are the last lines of [a] again. At least two, or one long one, so an
         * equal word by chance doesn't swallow a line.
         */
        fun overlap(a: List<Row>, b: List<Row>): Int {
            for (n in minOf(a.size, b.size, 40) downTo 1) {
                val x = a.takeLast(n)
                val y = b.take(n)
                val same = x.indices.count { Names.near(x[it].low, y[it].low, 0.84) }
                if (same == n || (n >= 4 && same >= n * 0.8 && Names.near(x[0].low, y[0].low, 0.7))) {
                    if (n >= 2 || (x[0].low.length >= 12 && x[0].numbers.isNotEmpty())) return n
                }
            }
            return 0
        }
    }
}
