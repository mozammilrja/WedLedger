package com.wedledger.core.reading

import com.wedledger.core.model.latinDigits
import java.math.BigDecimal
import kotlin.math.abs

/** What stands in a column of a bill. */
internal enum class Col(names: String) {
    NO("no sr sl si s.no sno s.no sr.no # क्र"),
    NAME(
        "description particulars particular item items product details name goods work service services vehicle article ltem tem " +
            "विवरण सामान नाम माल गहना गहने कपड़ा वस्तु सामग्री काम"
    ),
    /** Codes and marks that are no quantity, although they look like one. */
    CODE("hsn sac code purity size batch huid एचएसएन शुद्धता"),
    QTY(
        "qty oty aty 0ty gty quantity qnty plates pcs nos pax persons units pieces bags " + "मात्रा नग संख्या अदद थाली"
    ),
    WEIGHT("weight wt gross net वजन वज़न तौल"),
    RATE("rate rates price mrp ratelg दर भाव रेट"),
    /** Part of the amount, but neither the rate nor the amount itself. */
    EXTRA("gst disc discount making cgst sgst igst tax taxable unit छूट बनवाई"),
    AMOUNT("amount amt total value राशि रकम मूल्य कीमत दाम रुपये रुपए rs inr");

    private val names = names.split(' ').toSet()

    companion object {
        private val EDGE = charArrayOf('.', ':', '₹', '*', ',', '-')

        fun of(word: String): Col? {
            val parts = word.lowercase().split('/', '(', ')').map { it.trim(*EDGE) }.filter { it.isNotEmpty() }
            for (p in parts) entries
                .firstOrNull { p in it.names }
                ?.let {
                    return it
                }
            for (p in parts) if (p.length >= 5)
                entries
                    .firstOrNull { c -> c.names.any { it.length >= 5 && Names.distance(it, p) <= 1 } }
                    ?.let {
                        return it
                    }
            return null
        }
    }
}

/** The heading of a table: which column begins and ends where. */
internal class Columns private constructor(private val all: List<Place>, val low: String) {
    class Place(val col: Col, val x: Int, val right: Int)

    fun has(c: Col) = all.any { it.col == c }

    private val name = all.firstOrNull { it.col == Col.NAME }
    /** Where the first column behind the names begins, and where the one in front of them ends. */
    private val end = name?.let { n -> all.filter { it.x > n.x }.minOfOrNull { it.x } } ?: Int.MAX_VALUE
    private val start = name?.let { n -> all.filter { it.x < n.x }.maxOfOrNull { it.right } } ?: -1

    val names
        get() = name != null

    /** Numbers stand under the left edge, the middle or the right edge of their heading. */
    fun of(n: Num): Col =
        all.minBy { p ->
                minOf(abs(p.x - n.x), abs(p.right - n.right), abs((p.x + p.right) - (n.x + n.right)) / 2)
            }
            .col

    fun isLeft(right: Int) = name != null && right <= name.x && start >= 0

    /** In some bills the quantity stands in front of the name. */
    val quantityFirst = name != null && all.any { it.x < name.x && (it.col == Col.QTY || it.col == Col.WEIGHT) }

    /** "52 seater AC bus", "Rice 25 kg bag": such a number stands among the words of the name. */
    fun inName(r: Row, n: Num): Boolean {
        if (name == null || n.right >= end || start >= 0 && n.x < start) return false
        val cell = r.cells.firstOrNull { n.words.first() in it } ?: return false
        return cell.any { w -> w !in n.words && w.t.count(Char::isLetter) >= 2 && Units.of(w.t) == null }
    }

    /** The words of a line that make the name: between the columns beside it, with the figures that belong to it. */
    fun name(r: Row, figures: Set<Word>): String {
        val out = ArrayList<Word>()
        for ((i, w) in r.words.withIndex()) {
            if (w in figures) if (out.isEmpty()) continue else break
            val before = r.words.getOrNull(i - 1)
            if (out.isEmpty()) {
                // The unit of a quantity in front, or a running number that was read as something else.
                if (before != null && before in figures && Units.of(w.t) != null) continue
                if (start >= 0 && w.right <= start + r.gap(r.height) / 2) continue
            } else if (w.x >= end - r.gap(r.height) && before != null && w.x - before.right > r.gap(r.height) * 1.2)
                break
            out += w
        }
        return out.joinToString(" ") { it.t }
    }

    companion object {
        /** Null when the line is no heading: at least two different kinds of columns that a table of goods has. */
        fun of(r: Row): Columns? {
            val l = places(r)
            val goods = l.map { if (it.col == Col.WEIGHT) Col.QTY else it.col }.toSet()
            if (goods.count { it == Col.NAME || it == Col.QTY || it == Col.RATE || it == Col.AMOUNT } < 2) return null
            return if (r.numbers.any { it.money }) null else Columns(l, r.low)
        }

        private fun places(r: Row): List<Place> {
            val l = ArrayList<Place>()
            for ((i, w) in r.words.withIndex()) {
                val c = Col.of(w.t)
                val last = l.lastOrNull()
                val close = last != null && w.x - last.right < r.gap(r.height) * 1.2
                val joined = r.words.getOrNull(i - 1)?.t?.endsWith("/") == true
                if (c != null && !(close && (c == last!!.col || joined))) l += Place(c, w.x, w.right)
                // The same heading in the other language, or a unit behind it.
                else if (last != null && close) l[l.lastIndex] = Place(last.col, last.x, w.right)
            }
            return l
        }

        /** The heading of a table of taxes below a bill. Its sums belong to other sums and not to the bill. */
        fun isTaxes(r: Row): Boolean {
            val l = places(r)
            return r.numbers.none { !it.percent } &&
                l.count { it.col == Col.EXTRA || it.col == Col.CODE } >= 2 &&
                l.size >= 3 &&
                l.none { it.col == Col.NAME || it.col == Col.RATE || it.col == Col.QTY }
        }
    }
}

/** The sum that is written out in words on most bills: the best witness for a figure that was hard to read. */
internal object Worded {
    private val HINT =
        Regex(
            """rupees?|words|only|thousand|lakh|hundred|रुपये|रुपए|रुपयें|रुपर्ये|शब्दों|अक्षरी|मात्र|हजार|हज़ार|लाख|(?<!\p{L})सौ"""
        )

    /** Each sum in words with the line it begins on. It may go on in the next line. */
    fun find(rows: List<Row>): List<Pair<Row, BigDecimal>> {
        val out = ArrayList<Pair<Row, BigDecimal>>()
        for ((i, r) in rows.withIndex()) {
            if (!HINT.containsMatchIn(r.low)) continue
            val next = rows.getOrNull(i + 1)?.takeIf { it.page == r.page }
            for (t in listOfNotNull(r.low, next?.let { r.low + " " + it.low })) Spoken.inWords(t)
                ?.takeIf { it >= BigDecimal(100) }
                ?.let { out += r to it }
        }
        return out.distinctBy { it.second }
    }

    /** The reading of [n] that one of the sums in words confirms. */
    fun confirms(all: List<Pair<Row, BigDecimal>>, n: Num): BigDecimal? =
        (listOf(n.value) + n.others).firstOrNull { v -> all.any { it.second.compareTo(v) == 0 } }
}

/** Signs that the recognition takes from neighbouring scripts, put back before anything else looks at them. */
internal fun Word.own(): Word {
    var s = t
    if ('০' in s) s = s.replace('০', '०')
    if (s == "৪") s = "8"
    if (s.length > 3 && s.endsWith('ः') && s !in WITH_VISARGA) s = s.dropLast(1) + ":"
    s = s.replace("ुू", "ू").replace("ॉँ", "ाँ")
    // "O1.12.2027" and "26-0ct-2027"
    s = s.replace(Regex("""^[OoQ](?=\d[/.\-]\d)"""), "0").replace(Regex("""(?<=[\-/. ]|^)0(?=ct\b)"""), "O")
    return if (s == t) this else copy(t = s)
}

private val WITH_VISARGA = setOf("प्रायः", "अन्ततः", "अंततः", "स्वतः", "विशेषतः", "नमः", "पुनः", "अतः", "शुभमः")

internal fun digits(t: String) = t.latinDigits().filter(Char::isDigit)
