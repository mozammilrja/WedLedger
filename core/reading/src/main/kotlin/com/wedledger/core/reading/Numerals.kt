package com.wedledger.core.reading

import com.wedledger.core.model.latinDigits
import java.math.BigDecimal

/**
 * A number as it was printed. [others] are values it could be instead, when the recognition may have mixed up a sign.
 */
class Num(
    val value: BigDecimal,
    val sure: Int,
    val money: Boolean,
    val raw: String,
    val others: List<BigDecimal> = emptyList(),
    val words: List<Word> = emptyList(),
    /** "Cr" or "Dr" behind it. */
    val side: String = "",
    val percent: Boolean = false,
) {
    val x
        get() = words.first().x

    val right
        get() = words.last().right

    val box
        get() = words.map { it.box }.reduce(Box::with)

    val plain: String
        get() = value.stripTrailingZeros().toPlainString()

    fun with(v: BigDecimal, sure: Int) =
        Num(v, sure, money, raw, (others + value).filter { it.compareTo(v) != 0 }, words, side, percent)
}

/**
 * Reads amounts and quantities the way they are written in India: 1,70,000.00 · ₹45,000/- · Rs. 330 · ४५,००० · 1.5
 * lakh. Letters that look like digits are taken as digits only inside a number, and it then counts as less sure.
 * Something that isn't clearly a number stays text.
 */
object Numerals {
    private val SIGN = Regex("""^(₹|rs\.?|inr|रु०|रु\.?|रू\.?|र\.)\s*""", RegexOption.IGNORE_CASE)
    private val END = Regex("""\s*(/-|/=|/–|/—|-/|/|=|only|मात्र)$""", RegexOption.IGNORE_CASE)
    private val LOOK =
        mapOf(
            'O' to '0',
            'o' to '0',
            'Q' to '0',
            'D' to '0',
            'l' to '1',
            'I' to '1',
            '|' to '1',
            'i' to '1',
            '!' to '1',
            'S' to '5',
            's' to '5',
            'B' to '8',
            'Z' to '2',
            'z' to '2',
            'G' to '6',
            'b' to '6',
            'g' to '9',
            'q' to '9',
        )
    /** The rupee sign is often taken for one of these. */
    private val LIKE_RUPEE =
        setOf('7', '2', '3', '1', 'F', 'T', 'Z', 'z', '?', '%', '*', 'R', 'X', 't', 'E', 'e', '&', '€', '£', '¥', '<')
    /**
     * 1,70,000 and also 1,250,000, but not 745,000: in India that is hardly ever a number and often a rupee sign that
     * was taken for a 7.
     */
    private val GROUPS = Regex("""\d{1,2}(,\d{2})*,\d{3}|\d{1,3}(,\d{3}){2,}""")

    fun parse(text: String, c: Int = 90): Num? {
        var s = text.latinDigits().trim().trim('(', ')', '[', ']', ':', ';', '\'', '"', '~', '_').trim()
        if (s.isEmpty() || s.none(Char::isDigit) && s.length < 3) return null
        // "३31,700" and "२4,50,000": a Hindi digit in front of Latin ones is the rupee sign.
        if (
            text.length > 3 &&
                text[0] in '०'..'९' &&
                text.drop(1).let { r -> r.any { it in '0'..'9' } && r.none { it in '०'..'९' } }
        )
            return parse("₹" + text.drop(1), minOf(c, 82))
        var money = false
        /** A real rupee sign was read in front, so the first digit is a digit. */
        var signed = false
        var side = ""
        var percent = false
        var minus = false
        SIGN.find(s)?.let {
            if (it.value.length < s.length) {
                money = true
                signed = true
                s = s.substring(it.range.last + 1).trim()
            }
        }
        Regex("""\s*(cr|dr)\.?$""", RegexOption.IGNORE_CASE).find(s)?.let {
            side = it.groupValues[1].lowercase()
            s = s.substring(0, it.range.first).trim()
        }
        END.find(s)?.let {
            if (it.range.first > 0) {
                money = true
                s = s.substring(0, it.range.first).trim()
            }
        }
        if (s.endsWith("%")) {
            percent = true
            s = s.dropLast(1).trim()
        }
        if (s.startsWith("-") || s.startsWith("−") || s.startsWith("–")) {
            minus = true
            s = s.drop(1).trim()
        } else if (s.startsWith("+")) s = s.drop(1).trim()
        if (!signed)
            SIGN.find(s)?.let {
                if (it.value.length < s.length) {
                    money = true
                    signed = true
                    s = s.substring(it.range.last + 1).trim()
                }
            }
        s = s.replace(" ", "").trimEnd('.', ',', '-', '_').trimStart(',', '.')
        if (s.isEmpty()) return null
        // "2:150" and "11,.250.00": smeared commas.
        var smeared = false
        if (Regex("""\d[:;']\d{3}(\D|$)""").containsMatchIn(s)) {
            s = s.replace(Regex("""(?<=\d)[:;'](?=\d{3}(\D|$))"""), ",")
            smeared = true
        }
        if (Regex("""[.,]{2,}""").containsMatchIn(s)) {
            s = s.replace(Regex("""[.,]{2,}"""), ",")
            smeared = true
        }
        var sure = if (smeared) minOf(c, 78) else c
        val digits = s.count(Char::isDigit)
        val letters = s.count { !it.isDigit() && it !in ",." }
        val others = ArrayList<BigDecimal>()
        var lost = false
        if (s.length > 4 && s.last() in LOOK && Regex("""[.,]\d\d$""").containsMatchIn(s.dropLast(1))) {
            // "1026.00O": three signs behind the point, and the last one isn't even a figure.
            val v = value(s.dropLast(1).map { LOOK[it] ?: it }.joinToString(""))
            if (
                v != null &&
                    v.second &&
                    s.dropLast(1).endsWith(".00") &&
                    s.last() in "Oo" &&
                    s.dropLast(1).none { it in LOOK }
            ) {
                s = s.dropLast(1)
                sure = minOf(sure, 80)
            } else v?.let { others += it.first }
        } else if (s.length > 4 && s.last() in "Oo" && digits >= 4)
            // "Z89,600O"
            parse(s.dropLast(1), c)?.let { others += listOf(it.value) + it.others }
        else if (s.any { it == 'O' || it == 'o' })
            // "1,57.500O.00": the same nought was read twice.
            value(s.filter { it != 'O' && it != 'o' }.map { LOOK[it] ?: it }.joinToString(""))
                ?.takeIf { it.second }
                ?.let { others += it.first }
        if (letters > 0) {
            // A foreign sign in front of a well-formed number is most likely the rupee sign.
            if (
                letters == 1 &&
                    !s[0].isDigit() &&
                    s[0] in LIKE_RUPEE &&
                    s.length > 1 &&
                    s.drop(1).all { it.isDigit() || it in ",." }
            ) {
                s = s.drop(1)
                money = true
                signed = true
                sure = minOf(sure, 82)
            } else {
                if (letters >= digits || digits == 0 || s.any { !it.isDigit() && it !in ",." && it !in LOOK })
                    return null
                s = s.map { LOOK[it] ?: it }.joinToString("")
                sure = minOf(sure, 85) - 14 * letters
            }
        }
        val value =
            value(s)
                ?.also {
                    if (!it.second) {
                        sure -= 22
                        lost = true
                    }
                }
                ?.first ?: return null
        val first = s.takeWhile { it.isDigit() }
        // "₹45,000" read as "745,000" or "₹1,250" as "71,250": the wrong grouping gives it away, the right one only
        // makes it possible.
        if (!signed && s[0] in LIKE_RUPEE && ',' in s && s.length > 4)
            value(s.drop(1).trimStart(','))?.let { (v, fine) ->
                if (fine && v.signum() > 0 && s.drop(1).firstOrNull()?.isDigit() == true) {
                    if (lost) {
                        others.add(value)
                        return Num(if (minus) v.negate() else v, minOf(sure + 14, 80), true, text, others, side = side)
                    } else others.add(v)
                }
            }
        // "18,0000" has a nought too many.
        if (lost && ',' in s && Regex("""0{4,}$""").containsMatchIn(s))
            value(s.dropLast(1))?.takeIf { it.second }?.let { others.add(it.first) }
        if (',' !in s && s.count { it == '.' } == 1 && s.substringAfter('.').length == 3) {
            BigDecimal(s).let { others.add(it) }
            sure = minOf(sure, 72)
        }
        // Print often loses the point before the paise: 4500000 may be 45,000.00. It is offered, never assumed.
        if (!money && ',' !in s && '.' !in s && first.length in 5..9 && first.endsWith("00"))
            others.add(BigDecimal(first).movePointLeft(2))
        return Num(
            if (minus) value.negate() else value,
            sure.coerceIn(0, 100),
            money || Regex("""[.]\d\d$""").containsMatchIn(s) && ',' in s,
            text,
            others,
            side = side,
            percent = percent,
        )
    }

    /** The number behind digits, commas and points, and whether it was written in a usual way. */
    private fun value(s: String): Pair<BigDecimal, Boolean>? {
        if (s.isEmpty() || !s[0].isDigit() || s.any { !it.isDigit() && it != ',' && it != '.' }) return null
        val seps = s.filter { !it.isDigit() }
        if (seps.isEmpty()) return if (s.length > 15) null else BigDecimal(s) to (s.length <= 12)
        val at = s.lastIndexOfAny(charArrayOf(',', '.'))
        val tail = s.substring(at + 1)
        val head = s.substring(0, at)
        val last = s[at]
        fun whole(h: String): Pair<String, Boolean> {
            val g = h.replace('.', ',')
            return g.replace(",", "") to (',' !in g || GROUPS.matches(g))
        }
        return when {
            tail.length == 3 -> {
                val (d, ok) = whole(s)
                if (d.length > 13) null else BigDecimal(d) to (ok && ('.' !in seps || seps.length > 1))
            }
            tail.length in 1..2 && last == '.' -> {
                val (d, ok) = whole(head)
                if (d.length > 13) null else BigDecimal("$d.$tail") to ok
            }
            tail.length == 2 && last == ',' && ',' !in head -> {
                val (d, _) = whole(head)
                BigDecimal("$d.$tail") to false
            }
            tail.length == 2 && last == ',' && GROUPS.matches(head) ->
                BigDecimal(head.replace(",", "") + "." + tail) to false
            tail.length > 3 && seps == "." -> BigDecimal(s.replace(',', '.')).let { it to false }
            else -> {
                val (d, _) = whole(s)
                if (d.length > 13) null else BigDecimal(d) to false
            }
        }
    }

    private val SPLIT = Regex("""[\d०-९][\d०-९,.]*""")

    /** All numbers of a line. Parts that were torn apart, like a rupee sign and its amount, are put together again. */
    fun of(r: Row): List<Num> {
        val out = ArrayList<Num>()
        var i = 0
        val l = r.words
        fun numeric(w: Word) =
            w.t.latinDigits().let { t -> t.any(Char::isDigit) && t.all { it.isDigit() || it in ",.₹/-=%Oo" } }
        // "1,65,0" and "00.00" make a proper number only together.
        fun torn(a: String, b: String): Boolean {
            val x = a.latinDigits().removePrefix("₹")
            val y = b.latinDigits().map { LOOK[it] ?: it }.joinToString("")
            return ',' in x &&
                y.firstOrNull()?.isDigit() == true &&
                value(x)?.second == false &&
                value(x + y)?.second == true
        }
        while (i < l.size) {
            val w = l[i]
            val t = w.t.trim()
            var j = i + 1
            var text = t
            if (
                SIGN.matchEntire(t.trimEnd(':')) != null ||
                    t.length == 1 && !t[0].isDigit() && t[0] in LIKE_RUPEE && t != "X" ||
                    // A single Hindi digit in front of Latin ones.
                    t.length == 1 &&
                        t[0] in '०'..'९' &&
                        l.getOrNull(j)?.t?.let { n -> n.count { it in '0'..'9' } >= 4 && n.none { it in '०'..'९' } } ==
                            true ||
                    t == "Rs:" ||
                    t == "Rs.:"
            ) {
                val next = l.getOrNull(j)
                if (next != null && parse(next.t) != null && next.x - w.right < r.gap(w.h) * 2) {
                    text = "₹" + next.t.removePrefix("₹")
                    j++
                } else {
                    i++
                    continue
                }
            }
            // "1,25," and "000", or "45,000" and ".00"
            while (j < l.size) {
                val n = l[j]
                val gap = n.x - l[j - 1].right
                val close = gap < r.gap(w.h) * 45 / 100 || gap < r.gap(w.h) && torn(text, n.t)
                val joins =
                    text.isNotEmpty() &&
                        (torn(text, n.t) ||
                            text.last() in ",." && n.t.latinDigits().first().isDigit() ||
                            n.t.first() in ",." && n.t.length > 1)
                if (close && joins && numeric(n) && text.latinDigits().any(Char::isDigit)) {
                    text += n.t
                    j++
                } else break
            }
            if (j < l.size && l[j].t.trim() in setOf("/-", "/=", "/", "-/") && l[j].x - l[j - 1].right < r.gap(w.h)) {
                text += "/-"
                j++
            } else if (
                j < l.size &&
                    l[j].t.lowercase().trimEnd('.') in setOf("cr", "dr") &&
                    l[j].x - l[j - 1].right < r.gap(w.h) * 2
            ) {
                text += " " + l[j].t
                j++
            } else if (j < l.size && l[j].t == "%") {
                text += "%"
                j++
            }
            // "500g" is a size and not 5009.
            if (j == i + 1) {
                val size = sized(w)
                if (size != null) {
                    out += size
                    i = j
                    continue
                }
                val two = pair(w)
                if (two != null) {
                    out += two
                    i = j
                    continue
                }
            }
            val used = l.subList(i, j)
            val n = parse(text, used.minOf { it.sure }.let { minOf(98, it + 8) })
            if (n != null && !(looksLikeCode(text))) {
                // "2.5 lakh", "15 hazar"
                val big = l.getOrNull(j)?.let { Spoken.scale(it.t) }
                if (big != null) {
                    out +=
                        Num(
                            n.value * big,
                            minOf(n.sure, 92),
                            true,
                            text + " " + l[j].t,
                            emptyList(),
                            used + l[j],
                            n.side,
                        )
                    j++
                } else out += Num(n.value, n.sure, n.money, n.raw, n.others, used, n.side, n.percent)
            } else if (n == null && used.size == 1) inside(w)?.let { out += it }
            i = maxOf(j, i + 1)
        }
        return out
    }

    /** "50kg", "120x", "@330": the number inside such a word is clear, and what is around it is a unit or a sign. */
    private fun inside(w: Word): Num? {
        val t = w.t.latinDigits()
        val m = SPLIT.find(t) ?: return null
        val before = t.substring(0, m.range.first).lowercase()
        val after = t.substring(m.range.last + 1).lowercase().trimEnd('.')
        return if (
            (before.isEmpty() ||
                before.endsWith("₹") ||
                before == "@" ||
                before == "x" ||
                before == "×" ||
                before == "=") && (after.isEmpty() || Units.of(after) != null || after == "x" || after == "×")
        )
            parse(m.value, w.sure)?.let { Num(it.value, minOf(it.sure, 92), it.money, w.t, it.others, listOf(w)) }
        else null
    }

    /** "5x410.00" is five times 410. */
    private fun pair(w: Word): List<Num>? {
        val m = Regex("""(\d[\d,.]*)[xX×*](\d[\dOolISB,.:]*)""").matchEntire(w.t.latinDigits()) ?: return null
        val a = parse(m.groupValues[1], w.sure) ?: return null
        val b = parse(m.groupValues[2], w.sure) ?: return null
        val cut = w.w * m.groupValues[1].length / w.t.length
        return listOf(
            Num(a.value, minOf(a.sure, 90), a.money, a.raw, a.others, listOf(w.copy(w = cut))),
            Num(b.value, minOf(b.sure, 90), b.money, b.raw, b.others, listOf(w.copy(x = w.x + cut, w = w.w - cut))),
        )
    }

    /**
     * Whether a smudged number like "R,200" can be [v]: as many digits, and every digit that can be read is the same.
     */
    fun fits(raw: String, v: BigDecimal): Boolean {
        val whole = raw.latinDigits().trim().removePrefix("₹").trimEnd('/', '-', '=')
        val t = whole.replace(Regex("""[.,:]\d\d$"""), "").filter { it !in ",.: " }
        val d = v.setScale(0, java.math.RoundingMode.DOWN).toPlainString()
        val same = { a: String ->
            a.length == d.length &&
                a.count(Char::isDigit) >= maxOf(2, d.length / 2) &&
                a.indices.all { !a[it].isDigit() || a[it] == d[it] }
        }
        return same(t) || same(t.drop(1))
    }

    /** A number and its unit in one word. */
    private fun sized(w: Word): Num? {
        val t = w.t.latinDigits().trim('(', ')', ',', '.')
        val m = Regex("""(\d+(?:[.,]\d+)*)([a-zA-Z\u0900-\u097F.]+)""").matchEntire(t) ?: return null
        return if (Units.of(m.groupValues[2]) == null) null
        else
            parse(m.groupValues[1], w.sure)?.let { Num(it.value, minOf(it.sure, 92), false, w.t, it.others, listOf(w)) }
    }

    /** Dates, telephone numbers and codes aren't amounts. */
    private fun looksLikeCode(t: String): Boolean {
        val s = t.latinDigits()
        return Dates.IN_TEXT.containsMatchIn(s) ||
            s.count(Char::isDigit) >= 10 && ',' !in s && '.' !in s && '₹' !in s ||
            Regex("""\d+[/-]\d+([/-]\d+)?""").matches(s)
    }
}

/** Units as they stand on bills and shopping lists. */
object Units {
    private val NAMES =
        mapOf(
                "KILOGRAM" to
                    "kg kgs kilo kilos kilogram kilograms kg. kgm किलो कि.ग्रा कि.ग्रा. किग्रा किलोग्राम केजी के.जी",
                "GRAM" to "g gm gms gram grams gr ग्राम ग्रा ग्रा.",
                "QUINTAL" to "qtl quintal quintals qntl क्विंटल कुंतल कुंटल",
                "LITRE" to "l lt ltr ltrs itr itrs litre litres liter liters lit लीटर ली ली. लि लि.",
                "MILLILITRE" to "ml मिली मि.ली",
                "PIECE" to "pc pcs piece pieces nos no no. nos. each ea unit units नग पीस अदद",
                "DOZEN" to "dz doz dozen dozens dzn दर्जन",
                "PACKET" to "pkt pkts packet packets pack packs पैकेट पुड़िया",
                "BOX" to "box boxes bx ctn carton डिब्बा डिब्बे पेटी",
                "BAG" to "bag bags थैला थैली कट्टा कट्टे",
                "SACK" to "sack sacks bori boriyan बोरी बोरियाँ बोरा",
                "TIN" to "tin tins peepa kanastar टिन टीन पीपा कनस्तर",
                "BOTTLE" to "btl bottle bottles बोतल",
                "CRATE" to "crate crates क्रेट",
                "CYLINDER" to "cyl cylinder cylinders सिलेंडर सिलिंडर",
                "CUSTOM" to
                    "pair pairs जोड़ी plate plates thali thalis प्लेट थाली bunch bunches गड्डी mtr meter meters metre metres मीटर day days दिन hr hrs hour hours sqft sq ft feet वर्ग वर्गफुट फुट set sets सेट",
            )
            .flatMap { (k, v) -> v.split(' ').map { it to k } }
            .toMap()

    /** The name of the [com.wedledger.core.model.MeasureUnit], or null. */
    fun of(t: String): String? = t.lowercase().trim('.', ',', ')', '(', ':').let { NAMES[it] ?: NAMES["$it."] }
}
