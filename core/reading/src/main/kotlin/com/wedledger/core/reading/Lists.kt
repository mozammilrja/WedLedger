package com.wedledger.core.reading

import com.wedledger.core.model.latinDigits
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.math.abs

/** Shopping lists and guest lists: one entry on each line. */
object Lists {
    private val FRACTION =
        mapOf(
            "½" to "0.5",
            "¼" to "0.25",
            "¾" to "0.75",
            "1/2" to "0.5",
            "1/4" to "0.25",
            "3/4" to "0.75",
            "आधा" to "0.5",
            "aadha" to "0.5",
            "adha" to "0.5",
            "half" to "0.5",
            "पाव" to "0.25",
            "paav" to "0.25",
            "डेढ़" to "1.5",
            "dedh" to "1.5",
            "ढाई" to "2.5",
            "dhai" to "2.5",
            "सवा" to "1.25",
            "sawa" to "1.25",
        )
    private val HEADS =
        listOf(
            "list",
            "सूची",
            "सामान",
            "halwai",
            "हलवाई",
            "date",
            "दिनांक",
            "total",
            "for",
            "function",
            "श्री",
            "नोट",
            "note",
        )

    /**
     * "चीनी 50 किलो", "5 kg besan", "Tel – 3 tin": a name, how much, and in which unit, wherever they stand on the
     * line.
     */
    fun groceries(rows: List<Row>): List<Item> {
        var no = 0
        // What stands above the first quantity is the heading, when nearly every other line has one.
        val figures = rows.map { r -> r.text.any(Char::isDigit) }
        val from = if (figures.count { it } * 10 >= rows.size * 7) figures.indexOf(true).coerceAtLeast(0) else 0
        // Numbered lines: "1.100 kg Rice" is a hundred kilos on line 1.
        val numbered =
            rows
                .drop(from)
                .mapNotNull { Regex("""^[(\[]?(\d{1,2})[.,)\]]""").find(it.low.trim())?.groupValues?.get(1)?.toInt() }
                .let { l -> l.size >= 3 && l.withIndex().count { (i, n) -> n == i + 1 } * 3 >= l.size * 2 }
        val lines =
            rows.drop(from).filterNot { r ->
                // "For 250 guests" and "Please deliver by Friday." are no goods.
                val units = r.words.any { isUnit(it) }
                !units && PEOPLE.containsMatchIn(r.low) ||
                    r.text.none(Char::isDigit) && r.words.size >= 5 && r.text.trim().last() in ".।!"
            }
        return lines.flatMap(::split).mapNotNull { (r, text) ->
            var t = text.latinDigits().trim()
            // "2.6 tins" behind line 1 is line 2 with 6 tins, but at the beginning "1.5 kg" are one and a half kilos.
            val own =
                Regex(
                        if (no == 0 && !numbered) """^[(\[]?(\d{1,3})\s*[.,)\]](?!\d)"""
                        else """^[(\[]?(\d{1,3})\s*[.,)\]]"""
                    )
                    .find(t)
            if (own != null && own.groupValues[1].toInt() == no + 1) {
                no++
                t = t.substring(own.range.last + 1).trim()
            }
            grocery(t, r)
        }
    }

    private val PEOPLE = Regex("""मेहमान|guests?\b|people|persons|लोगों|व्यक्तियों""")

    /** "kg", but also "35kg" and "३टीन". */
    private fun isUnit(w: Word) =
        Units.of(w.t) != null ||
            Regex("""[\d.,]+([\p{L}\p{M}.]+)""").matchEntire(w.t.latinDigits())?.let {
                Units.of(it.groupValues[1]) != null
            } == true

    /** 3O is 30 and s60 is 60, but 5l are five litres. */
    private fun straight(t: String) =
        t.split(' ').joinToString(" ") { w ->
            if (
                w.none(Char::isDigit) ||
                    w.all { it.isDigit() || it in ".,/" } ||
                    Regex("""\d+([.,]\d+)?(\p{L}[\p{L}\p{M}.]*)""").matchEntire(w)?.let {
                        Units.of(it.groupValues[2])
                    } != null
            )
                w
            else if (Regex("""[\dOoQlI|]+""").matches(w))
                w.map {
                        when (it) {
                            'O',
                            'o',
                            'Q' -> '0'
                            'l',
                            'I',
                            '|' -> '1'
                            else -> it
                        }
                    }
                    .joinToString("")
            else Regex("""[a-zA-Z](\d{1,4})""").matchEntire(w)?.groupValues?.get(1) ?: w
        }

    /** Two entries side by side are two entries. */
    private fun split(r: Row): List<Pair<Row, String>> {
        val parts = ArrayList<MutableList<Word>>()
        var cur = ArrayList<Word>()
        for (w in r.words) {
            if (
                cur.isNotEmpty() &&
                    w.x - cur.last().right > r.gap(r.height) * 3 &&
                    cur.any { it.t.latinDigits().any(Char::isDigit) } &&
                    cur.any { it.t.any(Char::isLetter) } &&
                    r.words.dropWhile { it !== w }.let { rest -> rest.any { it.t.any(Char::isLetter) && !isUnit(it) } }
            ) {
                parts += cur
                cur = ArrayList()
            }
            cur += w
        }
        if (cur.isNotEmpty()) parts += cur
        return parts.map { l -> Row(l, r.page, r.tall).let { it to it.text } }
    }

    fun grocery(text: String, r: Row? = null): Item? {
        var t =
            text
                .latinDigits()
                .trim()
                .replace(Regex("""^[(\[]?\d{1,3}\s*[.)\]]\s+"""), "")
                .replace(Regex("""^[•\-*·–]\s*"""), "")
                .let(::straight)
        if (t.count { it.isLetter() } < 2) return null
        val low = t.lowercase()
        if (
            HEADS.any { low == it || low.startsWith("$it ") || low.startsWith("$it:") } &&
                Regex("""\d""").find(t) == null
        )
            return null
        var qty: BigDecimal? = null
        var unit = ""
        var sure = r?.sure ?: 80
        for ((w, v) in FRACTION) Regex(
                """(?<![\p{L}\p{N}/])(\d+\s+)?${Regex.escape(w)}(?![\p{L}\p{N}/])""",
                RegexOption.IGNORE_CASE,
            )
            .find(t)
            ?.let { m ->
                if (qty == null) {
                    qty = BigDecimal(v) + (m.groupValues[1].trim().toBigDecimalOrNull() ?: BigDecimal.ZERO)
                    t = t.removeRange(m.range).trim()
                }
            }
        val m = Regex("""(?<![\p{L}\d])(\d+(?:[.,]\d+)*)\s*(?:x|×)?\s*([\p{L}\p{M}.]+)?""").findAll(t).toList()
        val withUnit = m.firstOrNull { Units.of(it.groupValues[2]) != null }
        val hit = withUnit ?: m.firstOrNull()
        if (hit != null) {
            val u = Units.of(hit.groupValues[2])
            if (qty == null || u != null) {
                if (qty == null) qty = number(hit.groupValues[1])
                unit = u.orEmpty()
                val end = if (u != null) hit.range.last + 1 else hit.groups[1]!!.range.last + 1
                t = t.removeRange(hit.groups[1]!!.range.first, end)
            }
        }
        if (unit.isEmpty())
            t.split(' ')
                .firstOrNull { Units.of(it) != null }
                ?.let {
                    unit = Units.of(it)!!
                    t = t.replace(it, "")
                }
        val name =
            t.trim(' ', '-', '–', '—', ':', '.', ',', '=', '|', '@', '*', '(', ')')
                .replace(Regex("""\s+"""), " ")
                .replace(Regex("""\s*[-–—:=]+\s*$"""), "")
        if (name.count { it.isLetter() } < 2) return null
        if (qty == null) sure = minOf(sure, 55) else if (unit.isEmpty()) sure = minOf(sure, 68)
        return Item(
            name.take(80),
            qty?.stripTrailingZeros()?.toPlainString().orEmpty(),
            unit,
            sure = minOf(sure + 4, 95),
            page = r?.page ?: 0,
            box = r?.box,
            raw = text,
        )
    }

    private fun number(t: String): BigDecimal? =
        (if (Regex("""\d+,\d{3}""").matches(t)) t.replace(",", "") else t.replace(',', '.')).toBigDecimalOrNull()

    /** A family on each line: its name, how many people, and a telephone number if there is one. */
    fun guests(rows: List<Row>): List<Item> {
        val head = rows.indexOfFirst { r ->
            r.words.count { w -> w.t.lowercase().trim('.', ':', ',') in COLUMNS } >= 2 && r.numbers.isEmpty()
        }
        val place = rows.getOrNull(head)?.let { r -> PLACE.containsMatchIn(r.low) } == true
        return rows.withIndex().mapNotNull { (i, r) -> if (i <= head) null else guest(r, head >= 0, place) }
    }

    private val COLUMNS =
        "no sno s.no sr name names guest guests family city place village mobile phone contact persons person pax members adults total नाम परिवार शहर गाँव स्थान मोबाइल फोन संख्या व्यक्ति सदस्य लोग"
            .split(' ')
            .toSet()
    private val PLACE = Regex("""\b(city|place|village|town|address)\b|शहर|गाँव|स्थान|पता""")

    private fun guest(r: Row, table: Boolean, place: Boolean): Item? {
        val number = Regex("""^[(\[]?\d{1,4}\s*[.)\]]\s*""")
        var t = r.text.latinDigits().replace(number, "")
        val phone =
            Regex("""(?:\+?91[\s\-]?|0)?([6-9]\d{4}[\s\-]?\d{5})(?!\d)""")
                .find(t)
                ?.also { t = t.removeRange(it.range) }
                ?.groupValues
                ?.get(1)
                ?.filter(Char::isDigit)
                .orEmpty()
        val small = Regex("""(?<!\d)(\d{1,3})(?!\d)""")
        // In a table the running number stands in front and the number of people behind the name.
        val all = small.findAll(t).toList()
        val first = all.firstOrNull()?.takeIf { table && it.range.first == 0 && all.size > 1 }
        val n = (if (table) all.lastOrNull { it !== first } else all.firstOrNull())
        val name =
            if (place)
                r.cells
                    .firstOrNull { c -> c.sumOf { w -> w.t.count(Char::isLetter) } >= 3 }
                    ?.joinToString(" ") { it.t }
                    .orEmpty()
                    .replace(Regex("""^[\d.)\]\s]+"""), "")
            else
                listOfNotNull(n, first).sortedByDescending { it.range.first }.fold(t) { a, m -> a.removeRange(m.range) }
        val clean =
            name
                .replace(
                    Regex("""\b(pax|persons?|members?|people|log)\b|लोग|व्यक्ति|सदस्य""", RegexOption.IGNORE_CASE),
                    "",
                )
                .trim(' ', '-', '–', ':', '.', ',', '|', '(', ')')
                .replace(Regex("""\s+"""), " ")
        return if (
            clean.count(Char::isLetter) < 3 ||
                Regex("""guest list|मेहमान सूची|की सूची|^name|^नाम|^s\.?\s?no|total|कुल""")
                    .containsMatchIn(clean.lowercase())
        )
            null
        else
            Item(
                clean.take(80),
                n?.value.orEmpty(),
                "",
                phone,
                "",
                minOf(if (n == null) 66 else 84, r.sure),
                r.page,
                r.box,
                false,
                r.text,
            )
    }
}

/**
 * Bank statements, from paper or from the file the bank offers. Whether a line went out or came in is taken from the
 * running balance, not from its place alone.
 */
object Statements {
    private val OUT = listOf("withdrawal", "withdrawals", "debit", "dr", "paid out", "निकासी", "नामे")
    private val IN = listOf("deposit", "deposits", "credit", "cr", "paid in", "जमा")
    private val BAL = listOf("balance", "शेष")
    private val ONE = listOf("amount", "राशि", "रकम")
    private val REF = Regex("""(?<![\d])(\d{12})(?!\d)|\b([A-Z]{4}[A-Z0-9]?\d{10,18})\b""")

    fun reference(text: String): String =
        REF.find(text.uppercase().latinDigits())?.let { m -> m.groupValues[1].ifEmpty { m.groupValues[2] } }.orEmpty()

    fun read(rows: List<Row>): List<Entry> {
        val head = rows.indexOfFirst { r ->
            listOf(OUT, IN, BAL, ONE).count { l -> r.words.any { it.t.lowercase().trim('.', '(', ')') in l } } >= 2
        }
        fun at(l: List<String>) =
            rows
                .getOrNull(head)
                ?.words
                ?.firstOrNull { it.t.lowercase().trim('.', '(', ')') in l }
                ?.let { it.x + it.w / 2 }
        // "-50,000.00" and "+84,500.00" in a single column: the sign says where the money went.
        val single =
            rows.getOrNull(head)?.let { r -> r.words.any { it.t.lowercase().trim('.', '(', ')') in ONE } } == true
        val xo = at(OUT)
        val xi = at(IN)
        val xb = at(BAL)
        class Raw(val row: Row, val date: LocalDate, val nums: List<Num>, var text: String)
        val raw = ArrayList<Raw>()
        // "02 Nov" without a year is of the last year named above.
        val year = rows.take(head + 1).flatMap { r -> Dates.all(r.text) }.maxOfOrNull { it.date }?.year
        for (r in rows.drop(head + 1)) {
            val short = year?.let { y ->
                Regex("""^(\d{1,2})[\s\-]([\p{L}\p{M}]{3,9})(?!\s*[\d\-']{2,})""").find(r.text.latinDigits())?.let { m
                    ->
                    Dates.all("${m.value} $y").firstOrNull()
                }
            }
            val d = Dates.all(r.text).firstOrNull() ?: short
            val nums =
                r.numbers.filter {
                    (single || it.value.signum() >= 0) &&
                        !it.percent &&
                        (it.money ||
                            Regex("""\.\d\d(\s*[cd]r\.?)?$""", RegexOption.IGNORE_CASE).containsMatchIn(it.raw) ||
                            ',' in it.raw)
                }
            if (d != null && d.start < 8 && nums.isNotEmpty())
                raw +=
                    Raw(
                        r,
                        d.date,
                        nums,
                        r.words
                            .filter { w -> nums.none { w in it.words } }
                            .joinToString(" ") { it.t }
                            .replace(Dates.IN_TEXT, "")
                            .removePrefix(if (short != null) short.raw.substringBeforeLast(' ') else "")
                            .trim(),
                    )
            else if (
                raw.isNotEmpty() &&
                    nums.isEmpty() &&
                    d == null &&
                    r.page == raw.last().row.page &&
                    r.top - raw.last().row.bottom < r.height * 2
            )
                raw.last().text += " " + r.text
        }
        val out = ArrayList<Entry>()
        var last: BigDecimal? =
            rows.take(maxOf(head + 1, 0) + 6).firstOrNull { "opening balance" in it.low }?.numbers?.lastOrNull()?.value
        for (x in raw) {
            val n = x.nums
            val balance =
                if (n.size >= 2 || xb != null && n.size == 1 && abs((n[0].x + n[0].right) / 2 - xb) < 700) n.last()
                else null
            val moved = (if (balance != null) n.dropLast(1) else n).filter { it.value.signum() != 0 }
            val m = moved.lastOrNull()
            if (m == null) {
                balance?.let { last = it.value }
                continue
            }
            val b = balance?.value
            val before = last
            val mid = (m.x + m.right) / 2
            val byBalance =
                if (b != null && before != null) {
                    val v =
                        (listOf(m.value) + m.others)
                            .map { it.abs() }
                            .firstOrNull {
                                (before - it - b).abs() < BigDecimal.ONE || (before + it - b).abs() < BigDecimal.ONE
                            }
                    v?.let { it to ((before - it - b).abs() < BigDecimal.ONE) }
                } else null
            val goes =
                byBalance?.second
                    ?: if (m.value.signum() < 0) true
                    else if (single && m.raw.trim().startsWith("+")) false
                    else if (m.side.isNotEmpty()) m.side == "dr"
                    else if (xo != null && xi != null) abs(mid - xo) < abs(mid - xi) else null
            val v = (byBalance?.first ?: m.value.abs()).stripTrailingZeros().toPlainString()
            val sure = if (byBalance != null) 97 else if (goes != null) minOf(80, m.sure) else 45
            out +=
                Entry(
                    x.date.toString(),
                    x.text.replace(Regex("""\s+"""), " ").take(200),
                    if (goes == true) v else "",
                    if (goes == false) v else if (goes == null) v else "",
                    b?.stripTrailingZeros()?.toPlainString().orEmpty(),
                    reference(x.text),
                    sure,
                    x.row.page,
                    x.row.box,
                )
            if (b != null) last = b
        }
        return out
    }

    /** The CSV file a bank offers. Which column holds what is taken from its heading. */
    fun csv(text: String): List<Entry> {
        val lines = text.removePrefix("\uFEFF").lines().filter { it.isNotBlank() }
        val sep = listOf(',', ';', '\t', '|').maxBy { s -> lines.take(40).sumOf { l -> l.count { it == s } } }
        val cells = lines.map { cut(it, sep) }
        fun col(h: List<String>, vararg names: String) = h.indexOfFirst { c ->
            names.any { n -> c.lowercase().contains(n) }
        }
        val head = cells.indexOfFirst { h ->
            col(h, "date", "दिनांक") >= 0 && (col(h, "debit", "withdraw", "amount", "नामे") >= 0)
        }
        if (head < 0) return emptyList()
        val h = cells[head]
        val d = col(h, "date", "दिनांक")
        val txt = col(h, "narration", "description", "particular", "remark", "details", "विवरण")
        val o = col(h, "debit", "withdraw", "नामे")
        val i =
            h.withIndex()
                .firstOrNull { (k, c) -> k != o && listOf("credit", "deposit", "जमा").any { it in c.lowercase() } }
                ?.index ?: -1
        val b = col(h, "balance", "शेष")
        val a = if (o < 0) col(h, "amount") else -1
        val type =
            h.withIndex()
                .firstOrNull { (_, c) ->
                    c.lowercase().let { it == "type" || it.contains("dr/cr") || it.contains("cr/dr") }
                }
                ?.index ?: -1
        val ref = col(h, "ref", "utr", "chq", "cheque")
        fun num(r: List<String>, k: Int) = r.getOrNull(k)?.let { Numerals.parse(it) }?.takeIf { it.value.signum() != 0 }
        return cells.drop(head + 1).mapNotNull { r ->
            val date = r.getOrNull(d)?.let { Dates.all(it).firstOrNull()?.date } ?: return@mapNotNull null
            val x = r.getOrNull(txt).orEmpty().trim()
            val one = if (a >= 0) num(r, a) else null
            val goes =
                one != null &&
                    (one.value.signum() < 0 ||
                        r.getOrNull(type).orEmpty().lowercase().startsWith("d") ||
                        one.side == "dr")
            val out = if (one != null) (if (goes) one else null) else num(r, o)
            val into = if (one != null) (if (goes) null else one) else num(r, i)
            if (out == null && into == null) return@mapNotNull null
            Entry(
                date.toString(),
                x.take(200),
                out?.value?.abs()?.stripTrailingZeros()?.toPlainString().orEmpty(),
                into?.value?.abs()?.stripTrailingZeros()?.toPlainString().orEmpty(),
                num(r, b)?.plain.orEmpty(),
                reference(r.getOrNull(ref).orEmpty()).ifEmpty { reference(x) },
                97,
            )
        }
    }

    private fun cut(l: String, sep: Char): List<String> {
        val out = ArrayList<String>()
        val b = StringBuilder()
        var q = false
        for (c in l) {
            if (c == '"') q = !q
            else if (c == sep && !q) {
                out += b.toString().trim()
                b.clear()
            } else b.append(c)
        }
        out += b.toString().trim()
        return out
    }
}
