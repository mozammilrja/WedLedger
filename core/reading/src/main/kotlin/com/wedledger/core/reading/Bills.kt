package com.wedledger.core.reading

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/**
 * Takes a bill apart: who, when, which number, the lines, taxes and the total. What was read is compared with itself —
 * quantity times rate must give the amount, the lines must give the total — and only what fits counts as clearly read.
 * Nothing is filled in that isn't on the paper: a missing amount stays missing.
 */
object Bills {
    private val TOTAL =
        listOf(
            "grand total" to 5,
            "net payable" to 5,
            "amount payable" to 5,
            "total payable" to 5,
            "net amount" to 4,
            "bill amount" to 4,
            "invoice total" to 5,
            "invoice value" to 4,
            "total amount" to 4,
            "bill total" to 5,
            "net total" to 5,
            "total due" to 3,
            "कुल योग" to 5,
            "कुल राशि" to 5,
            "कुल रकम" to 5,
            "देय राशि" to 5,
            "योग" to 3,
            "कुल" to 3,
            "total" to 3,
            "टोटल" to 3,
        )
    private val GOODS =
        listOf(
            "sub total",
            "subtotal",
            "sub-total",
            "taxable value",
            "taxable amount",
            "taxable",
            "gross amount",
            "goods value",
            "उप योग",
            "उपयोग",
            "कर योग्य",
        )
    private val LESS = listOf("discount", "less", "छूट", "disc")
    private val ROUND = listOf("round off", "rounded off", "roundoff", "rounding", "r/off", "राउंड ऑफ")
    private val FREIGHT =
        listOf(
            "freight",
            "cartage",
            "delivery",
            "transport charges",
            "packing",
            "loading",
            "hamali",
            "भाड़ा",
            "ढुलाई",
            "पैकिंग",
            "हमाली",
        )
    private val PAID =
        listOf(
            "advance paid",
            "advance received",
            "advance",
            "amount paid",
            "paid",
            "received",
            "less advance",
            "अग्रिम",
            "जमा",
            "प्राप्त",
        )
    private val OPEN = listOf("balance due", "balance", "amount due", "outstanding", "due", "बाकी", "बकाया", "शेष")
    private val NUMBER =
        Regex(
            """(?:tax\s+)?(?:invoice|inv|bill|memo|receipt|voucher|बिल|रसीद|चालान|इनवॉइस)\s*[.:#]*\s*(?:no|num|number|#|नं|न|संख्या|क्रमांक|क्र)?\s*[.:#\-]*\s*([a-z0-9][a-z0-9/\-]*\d[a-z0-9/\-]*)"""
        )
    private val ONLY_NUMBER =
        Regex("""(?:^|\s)(?:no|sr no|s no|क्र|क्रमांक|नं)\s*[.:#]+\s*([a-z0-9/\-]*\d[a-z0-9/\-]*)""")
    private val HEAD =
        listOf(
            setOf(
                "description",
                "particulars",
                "particular",
                "item",
                "items",
                "product",
                "details",
                "name",
                "विवरण",
                "सामान",
                "नाम",
            ),
            setOf(
                "qty",
                "oty",
                "aty",
                "0ty",
                "gty",
                "quantity",
                "qnty",
                "plates",
                "pcs",
                "nos",
                "weight",
                "wt",
                "मात्रा",
                "वजन",
                "नग",
            ),
            setOf("rate", "price", "mrp", "दर", "भाव", "रेट"),
            setOf("amount", "amt", "total", "value", "राशि", "रकम", "मूल्य"),
        )
    private val NOT_A_NAME =
        listOf(
            "tax invoice",
            "invoice",
            "cash memo",
            "bill",
            "estimate",
            "quotation",
            "original",
            "duplicate",
            "gstin",
            "gst",
            "phone",
            "mob",
            "mobile",
            "tel",
            "email",
            "date",
            "dated",
            "shop no",
            "address",
            "authorised",
            "signatory",
            "bill to",
            "customer",
            "buyer",
            "copy",
            "recipient",
            "state code",
            "pan",
            "fssai",
            "बिल",
            "रसीद",
            "दिनांक",
            "मोबाइल",
            "फोन",
            "नकद",
            "page",
            "receipt",
            "money receipt",
            "श्री गणेशाय नमः",
            "॥",
        )
    private val TRADE =
        listOf(
            "caterers",
            "catering",
            "traders",
            "jewellers",
            "jewels",
            "sons",
            "bros",
            "brothers",
            "store",
            "stores",
            "enterprises",
            "decorators",
            "decor",
            "tent",
            "house",
            "florist",
            "florists",
            "studio",
            "events",
            "sweets",
            "hotel",
            "banquet",
            "lawn",
            "boutique",
            "textiles",
            "sarees",
            "bhandar",
            "kirana",
            "mart",
            "agency",
            "company",
            "co",
            "pvt",
            "ltd",
            "llp",
            "भंडार",
            "ट्रेडर्स",
            "स्टोर",
            "ज्वेलर्स",
            "कैटरर्स",
            "टेंट",
            "हाउस",
            "एंड",
            "संस",
        )

    class Result(val found: List<Found>, val items: List<Item>)

    private fun Row.has(l: List<String>): String? = l.firstOrNull { w ->
        w in clean && Regex("""(^|[^\p{L}\p{M}])""" + Regex.escape(w) + """($|[^\p{L}\p{M}])""").containsMatchIn(clean)
    }

    /** A label with a letter too many or too few: "Net Amnount". */
    private fun Row.nearly(l: List<String>): String? {
        val w = clean.split(' ')
        return l.firstOrNull { x ->
            if (x.length < 7) false
            else {
                val n = x.count { it == ' ' } + 1
                (0..w.size - n).any { i ->
                    val t = w.subList(i, i + n).joinToString(" ").trim(':', '.', '-')
                    kotlin.math.abs(t.length - x.length) <= 1 &&
                        t != x &&
                        Names.distance(t, x) <= if (x.length >= 11) 2 else 1
                }
            }
        }
    }

    private val Row.clean
        get() = low.replace(Regex("""\s+"""), " ")

    private fun Num.found(key: String, r: Row, base: Int, options: List<BigDecimal> = others) =
        Found(
            key,
            plain,
            minOf(base, sure),
            r.page,
            box,
            raw,
            options.map { it.stripTrailingZeros().toPlainString() }.distinct(),
        )

    fun read(rows: List<Row>, today: LocalDate): Result {
        val out = ArrayList<Found>()
        if (rows.isEmpty()) return Result(out, emptyList())
        val gst = rows.firstNotNullOfOrNull { r -> Gstin.find(r.text)?.let { r to it } }
        gst?.let { (r, g) -> out += Found("gstin", g.first, g.second, r.page, r.box, r.text) }
        vendor(rows)?.let { out += it }
        number(rows)?.let { out += it }
        date(rows, today)?.let { out += it }
        phone(rows)?.let { out += it }
        Slips.vpa(rows)?.let { out += it }
        val head = rows.indexOfFirst { r ->
            HEAD.count { s ->
                r.words.any { w ->
                    w.t.lowercase().trim('.', ':', '(', ')', '₹').let { x ->
                        x in s || x.length >= 5 && s.any { it.length >= 5 && Names.distance(it, x) <= 1 }
                    }
                }
            } >= 2
        }
        val labels = rows.mapIndexedNotNull { i, r -> label(r)?.let { i to it } }.filter { it.first > head }
        // The lines of the bill stand between the heading of the table and the first sum.
        val stop =
            labels
                .firstOrNull { (i, l) ->
                    l.key in setOf("total", "goods", "tax", "round") &&
                        (head >= 0 || i > rows.size / 4) &&
                        rows[i].numbers.isNotEmpty()
                }
                ?.first ?: rows.size
        val from = if (head >= 0) head + 1 else first(rows)
        var items =
            if (from < stop) lines(rows.subList(from, stop), if (head >= 0) rows[head] else null) else emptyList()
        fun amount(i: Int): Pair<Row, Num>? {
            val r = rows[i]
            r.numbers
                .lastOrNull { !it.percent }
                ?.let {
                    return r to it
                }
            val n = rows.getOrNull(i + 1) ?: return null
            return if (
                n.page == r.page && n.plain.none { w -> w.t.any(Char::isLetter) } && n.top - r.bottom < r.height * 1.5
            )
                n.numbers.lastOrNull()?.let { n to it }
            else null
        }
        val sums = LinkedHashMap<String, MutableList<Pair<Row, Num>>>()
        for ((i, l) in labels) amount(i)?.let { a ->
            if (l.key != "total" || a.second.value.signum() > 0) sums.getOrPut(l.key) { ArrayList() } += a
        }
        val weight = labels.filter { it.second.key == "total" }.associate { (i, l) -> i to l.weight }
        val totals =
            labels
                .filter { it.second.key == "total" }
                .mapNotNull { (i, _) -> amount(i)?.let { Triple(weight.getValue(i), i, it) } }
                .sortedWith(
                    compareByDescending<Triple<Int, Int, Pair<Row, Num>>> { it.first }.thenByDescending { it.second }
                )
        val taxes = sums["tax"].orEmpty().filter { it.second.value.signum() > 0 }
        val less = sums["less"]?.lastOrNull()
        val freight = sums["freight"].orEmpty()
        val round = sums["round"]?.lastOrNull()
        val goods = sums["goods"]?.lastOrNull()
        val lineSum = items.mapNotNull { it.amount.toBigDecimalOrNull() }.fold(BigDecimal.ZERO, BigDecimal::add)
        // Several readings of each sum are tried; the one that adds up is the right one.
        fun choices(n: Num?) = if (n == null) listOf<BigDecimal?>(null) else (listOf(n.value) + n.others).distinct()
        val total = totals.firstOrNull()?.third
        var best: Fit? = null
        val taxSets: List<List<BigDecimal>> =
            when {
                taxes.isEmpty() -> listOf(emptyList())
                taxes.size > 4 -> listOf(taxes.map { it.second.value })
                else ->
                    taxes.fold(listOf(emptyList())) { acc, t ->
                        acc.flatMap { a -> choices(t.second).map { a + it!! } }
                    }
            }
        for (g in choices(goods?.second)) for (t in choices(total?.second)) for (tx in taxSets) for (d in
            choices(less?.second)) for (base in listOfNotNull(g, lineSum.takeIf { it.signum() > 0 }).distinct()) {
            if (t == null) continue
            val fr = freight.fold(BigDecimal.ZERO) { a, x -> a + x.second.value }
            val ro = round?.second?.value ?: BigDecimal.ZERO
            for (taxSum in taxSums(tx, base)) for (sign in listOf(1, -1)) {
                val sum = base - (d?.abs() ?: BigDecimal.ZERO) + taxSum + fr + ro.multiply(BigDecimal(sign))
                val off = (t - sum).abs()
                val changed =
                    (if (g != goods?.second?.value) 1 else 0) +
                        (if (t != total?.second?.value) 1 else 0) +
                        tx.indices.count { tx[it].compareTo(taxes[it].second.value) != 0 } +
                        (if (d != less?.second?.value) 1 else 0)
                val fits = off < BigDecimal.ONE
                val f =
                    Fit(
                        g,
                        t,
                        tx,
                        taxSum,
                        d,
                        base,
                        off,
                        fits,
                        changed,
                        g == null || (g - lineSum).abs() < BigDecimal.ONE,
                    )
                if (
                    fits &&
                        (best == null ||
                            !best.fits ||
                            f.changed < best.changed ||
                            f.changed == best.changed && f.lines && !best.lines)
                )
                    best = f
            }
        }
        // Lines that say the tax is included: the total is the sum of the lines alone.
        if (best == null && total != null && lineSum.signum() > 0)
            choices(total.second)
                .firstOrNull { (it!! - lineSum).abs() < BigDecimal.ONE }
                ?.let { t ->
                    best =
                        Fit(
                            goods?.second?.value,
                            t!!,
                            taxes.map { it.second.value },
                            BigDecimal.ZERO,
                            null,
                            lineSum,
                            BigDecimal.ZERO,
                            true,
                            if (t != total.second.value) 1 else 0,
                            true,
                        )
                }
        val f = best
        val good = f?.fits == true
        fun put(key: String, p: Pair<Row, Num>?, v: BigDecimal?, base: Int = 88) {
            if (p == null || v == null) return
            val changed = v.compareTo(p.second.value) != 0
            val n = if (changed) p.second.with(v, 90) else p.second
            out +=
                n.found(key, p.first, if (good) 97 else base).let {
                    if (good) it.copy(sure = if (changed) 90 else maxOf(it.sure, 94))
                    else it.copy(sure = minOf(it.sure, base))
                }
        }
        put("goods", goods, f?.goods ?: goods?.second?.value)
        put("less", less, (f?.less ?: less?.second?.value)?.abs())
        if (freight.isNotEmpty())
            put("freight", freight.first(), freight.fold(BigDecimal.ZERO) { a, x -> a + x.second.value })
        round?.let { put("round", it, it.second.value) }
        val taxSum =
            f?.taxSum?.takeIf { it.signum() > 0 }
                ?: taxSums(taxes.map { it.second.value }, goods?.second?.value ?: lineSum).firstOrNull()?.takeIf {
                    it.signum() > 0
                }
        if (taxes.isNotEmpty() && taxSum != null)
            out +=
                Found(
                    "tax",
                    taxSum.stripTrailingZeros().toPlainString(),
                    if (good) 95 else minOf(80, taxes.minOf { it.second.sure }),
                    taxes.first().first.page,
                    taxes.map { it.first.box }.reduce(Box::with),
                    taxes.joinToString(" + ") { it.second.raw },
                )
        val percent = taxRate(rows, labels.filter { it.second.key == "tax" }.map { it.first })
        percent?.let { (bp, r) -> out += Found("rate", bp.toString(), if (good) 92 else 74, r.page, r.box, r.text) }
        if (total != null) {
            put("total", total, f?.total ?: total.second.value, 80)
            if (totals.first().first < 4 && !good)
                out.replaceAll { if (it.key == "total") it.copy(sure = minOf(it.sure, 72)) else it }
        }
        sums["paid"]?.lastOrNull()?.let { (r, n) -> out += n.found("paid", r, 78) }
        sums["open"]?.lastOrNull()?.let { (r, n) -> out += n.found("open", r, 78) }
        // Paid and open must give the total; then both are certain.
        val t = out.find { it.key == "total" }?.value?.toBigDecimalOrNull()
        val pd = out.find { it.key == "paid" }?.value?.toBigDecimalOrNull()
        val op = out.find { it.key == "open" }?.value?.toBigDecimalOrNull()
        if (t != null && pd != null && op != null && (pd + op - t).abs() < BigDecimal.ONE)
            out.replaceAll { if (it.key in setOf("total", "paid", "open")) it.copy(sure = maxOf(it.sure, 95)) else it }
        if (good && f!!.lines && items.isNotEmpty() && (lineSum - f.base).abs() < BigDecimal.ONE)
            items = items.map { if (it.amount.isNotEmpty()) it.copy(sure = maxOf(it.sure, 90)) else it }
        out +=
            Found(
                "adds",
                if (good) "1" else if (total != null && (goods != null || items.isNotEmpty())) "0" else "",
                100,
            )
        return Result(out.filter { it.value.isNotEmpty() }, items)
    }

    private class Fit(
        val goods: BigDecimal?,
        val total: BigDecimal,
        val taxes: List<BigDecimal>,
        val taxSum: BigDecimal,
        val less: BigDecimal?,
        val base: BigDecimal,
        val off: BigDecimal,
        val fits: Boolean,
        val changed: Int,
        val lines: Boolean,
    )

    /** CGST and SGST are added; a line "GST 18 %" that repeats their sum isn't counted twice. */
    private fun taxSums(t: List<BigDecimal>, base: BigDecimal): List<BigDecimal> {
        val all = t.fold(BigDecimal.ZERO, BigDecimal::add)
        if (t.size < 2) return listOf(all)
        val top = t.max()
        val rest = all - top
        return if ((top - rest).abs() < BigDecimal.ONE) listOf(top, all) else listOf(all, top)
    }

    private class Label(val key: String, val weight: Int = 0)

    private fun label(r: Row): Label? {
        if (r.plain.size > 9) return null
        r.has(ROUND)?.let {
            return Label("round")
        }
        r.has(GOODS)?.let {
            return Label("goods")
        }
        if (
            Regex("""(^|[^a-z])(cgst|sgst|igst|utgst|gst|vat|cess|tax)([^a-z]|$)|जीएसटी|कर\s""")
                .containsMatchIn(r.low) &&
                r.numbers.any { !it.percent } &&
                "gstin" !in r.low &&
                !r.low.contains("invoice") &&
                r.has(listOf("grand total", "total amount", "net payable")) == null
        )
            return Label("tax")
        r.has(LESS)?.let { if (!r.low.contains("advance")) return Label("less") }
        r.has(OPEN)?.let {
            return Label("open")
        }
        r.has(PAID)?.let {
            return Label("paid")
        }
        r.has(FREIGHT)?.let {
            return Label("freight")
        }
        TOTAL.firstOrNull { r.has(listOf(it.first)) != null }
            ?.let { if (r.plain.count { w -> w.t.any(Char::isLetter) } <= 6) return Label("total", it.second) }
        if (r.numbers.isNotEmpty() && r.plain.size <= 6) {
            r.nearly(GOODS)?.let {
                return Label("goods")
            }
            r.nearly(TOTAL.map { it.first })?.let { x ->
                return Label("total", TOTAL.first { it.first == x }.second)
            }
        }
        return null
    }

    private fun taxRate(rows: List<Row>, at: List<Int>): Pair<Int, Row>? {
        val p = at.mapNotNull { i ->
            Regex("""(\d{1,2}(?:\.\d{1,2})?)\s*%""").find(rows[i].low)?.let { m ->
                rows[i] to BigDecimal(m.groupValues[1])
            }
        }
        if (p.isEmpty()) return null
        val half = p.filter { it.first.low.contains("cgst") || it.first.low.contains("sgst") }
        val v = if (half.size >= 2) half[0].second + half[1].second else p.first().second
        return v.movePointRight(2).toInt().takeIf { it in 1..4000 }?.let { it to p.first().first }
    }

    /** Only figures, perhaps with a unit or an x between them. */
    private fun isSums(r: Row) =
        r.numbers.size >= 2 && r.plain.none { w -> w.t.count(Char::isLetter) >= 2 && Units.of(w.t) == null }

    /** Where the lines of a bill without a table heading begin. */
    private fun first(rows: List<Row>): Int {
        for ((i, r) in rows.withIndex()) {
            if (isHeader(r) || r.numbers.none { it.value.signum() > 0 }) continue
            if (r.plain.any { w -> w.t.count(Char::isLetter) >= 2 && Units.of(w.t) == null }) return i
            if (i > 0 && isSums(r) && !isHeader(rows[i - 1])) return i - 1
        }
        return rows.size
    }

    private fun isHeader(r: Row) =
        r.has(NOT_A_NAME) != null ||
            Gstin.find(r.text) != null ||
            Dates.all(r.text).isNotEmpty() ||
            Regex("""\d{10}""").containsMatchIn(r.low.replace(" ", "")) && r.numbers.size <= 1

    private fun vendor(rows: List<Row>): Found? {
        val first = rows.filter { it.page == 0 }.take(9)
        val big = first.maxOfOrNull { it.height } ?: return null
        val best =
            first
                .mapIndexedNotNull { i, r ->
                    val letters = r.text.count(Char::isLetter)
                    if (letters < 3 || r.text.count(Char::isDigit) > letters / 2) return@mapIndexedNotNull null
                    val trade = r.words.any { it.t.lowercase().trim('.', ',', '&') in TRADE }
                    if (!trade && r.numbers.isNotEmpty()) return@mapIndexedNotNull null
                    val generic =
                        NOT_A_NAME.any { n ->
                            r.clean == n || r.clean.startsWith("$n ") && !trade || r.clean.startsWith("$n:")
                        } || r.clean.startsWith("bill to")
                    if (generic) return@mapIndexedNotNull null
                    Triple(r, (if (trade) 64.0 else 34.0) * r.height / big - i * 5, trade)
                }
                .maxByOrNull { it.second } ?: return null
        val (r, score, trade) = best
        val tall = r.height >= big * 0.85
        return Found(
                "vendor",
                tidy(r.text),
                minOf(r.sure + 5, if (trade && tall) 93 else if (trade || tall) 82 else 58).coerceAtLeast(20),
                r.page,
                r.box,
                r.text,
                first
                    .filter { it !== r && it.text.count(Char::isLetter) > 4 && !isHeader(it) }
                    .take(3)
                    .map { tidy(it.text) },
            )
            .takeIf { score > 10 }
    }

    private fun tidy(t: String) =
        t.replace(Regex("""^(m/s\.?|मे\.?|मैसर्स|from|to)[\s:]+""", RegexOption.IGNORE_CASE), "")
            .trim(' ', '.', ',', ':', '-', '*', '|', '॥')
            .replace(Regex("""\s+"""), " ")
            .let(::spelled)
            .let { s ->
                if (s.length > 3 && s == s.uppercase() && s.any { it in 'A'..'Z' })
                    s.lowercase().split(' ').joinToString(" ") { w ->
                        if (w.length <= 3 && w.none { it in "aeiou" }) w.uppercase()
                        else w.replaceFirstChar(Char::uppercase)
                    }
                else s
            }
            .take(80)

    /** "lce" at the beginning of a word is "Ice": an l before a consonant is a capital I. */
    private fun spelled(t: String) = t.replace(Regex("""(?<![\p{L}\p{N}])l(?=[bcdfghjkmnpqrstvwxz])"""), "I")

    private fun number(rows: List<Row>): Found? {
        for (re in listOf(NUMBER, ONLY_NUMBER)) for (r in rows.take(rows.size.coerceAtMost(18))) {
            val m = re.find(r.clean) ?: continue
            val v = m.groupValues[1].trim('-', '/')
            if (Dates.IN_TEXT.matches(v) || v.length > 24 || Gstin.find(v) != null) continue
            val at = r.clean.substring(0, m.groups[1]!!.range.first).count { it == ' ' }
            val w = r.words.getOrNull(at)
            val shown =
                (r.words.firstOrNull { it.t.lowercase().contains(v) }?.t ?: v).let { t ->
                    t.substring(t.lowercase().indexOf(v).coerceAtLeast(0)).take(v.length)
                }
            return Found(
                "invoice",
                shown.uppercase(),
                minOf(if (re === NUMBER) 90 else 74, (w?.sure ?: r.sure) + 6),
                r.page,
                w?.box ?: r.box,
                r.text,
            )
        }
        return null
    }

    private fun date(rows: List<Row>, today: LocalDate): Found? {
        val hits = rows.flatMap { r -> Dates.all(r.text).map { r to it } }
        val near =
            hits.firstOrNull { (r, _) ->
                r.has(listOf("date", "dated", "dt", "दिनांक", "तारीख", "ता")) != null &&
                    !r.low.contains("due") &&
                    !r.low.contains("valid")
            } ?: hits.firstOrNull { !it.first.low.contains("due") && !it.first.low.contains("valid") } ?: return null
        val (r, d) = near
        val odd = d.date > today.plusDays(7) || d.date < today.minusYears(3)
        val w = r.words.firstOrNull { it.t.any(Char::isDigit) && d.raw.contains(it.t.take(4)) }
        return Found(
            "date",
            d.date.toString(),
            minOf(d.sure, r.sure + 12).let { if (odd) minOf(it, 60) else it },
            r.page,
            w?.box ?: r.box,
            d.raw,
            listOfNotNull(d.other?.toString()),
        )
    }

    internal fun phone(rows: List<Row>): Found? {
        for (r in rows.take(14)) Regex("""(?<!\d)(?:\+?91[\s\-]?|0)?([6-9]\d{4}[\s\-]?\d{5})(?!\d)""")
            .find(r.low)
            ?.let { m ->
                return Found(
                    "phone",
                    m.groupValues[1].filter(Char::isDigit),
                    minOf(90, r.sure + 5),
                    r.page,
                    r.box,
                    r.text,
                )
            }
        return null
    }

    /**
     * The lines between heading and sums. Which number is what follows from the arithmetic, and from the columns of the
     * heading where that leaves it open. A line without numbers is either the rest of the name above it, or, on narrow
     * till receipts, the name of the numbers below it.
     */
    private fun lines(rows: List<Row>, head: Row?): List<Item> {
        val out = ArrayList<Item>()
        var loose: Row? = null
        fun name(r: Row) =
            r.plain
                .filter { w -> Units.of(w.t) == null || r.plain.size == 1 }
                .joinToString(" ") { it.t }
                .replace(Regex("""^[\s\d.)\]|:\-]+"""), "")
                .trim(' ', '.', ',', ':', '-', '@', '=', '|', '*', 'x', '×')
                .replace(Regex("""\s+"""), " ")
                .let(::spelled)
        fun settle() {
            val r = loose ?: return
            loose = null
            val last = out.lastOrNull() ?: return
            if (last.page == r.page && last.box != null && r.top - (last.box.y + last.box.h) < r.height)
                out[out.lastIndex] = last.copy(name = "${last.name} ${name(r)}".take(160), box = last.box.with(r.box))
        }
        for (r in rows) {
            if (r.plain.any { it.t.lowercase() in setOf("page", "continued", "contd") }) continue
            val nums = r.numbers.filter { it.value.signum() >= 0 && !it.percent }
            var name = name(r)
            val below = rows.getOrNull(rows.indexOf(r) + 1)
            // On a till receipt "Ghee 1L Pouch" is a name although there is a number in it: the line below has the
            // sums.
            if (
                nums.isEmpty() ||
                    name.count(Char::isLetter) >= 2 &&
                        below != null &&
                        isSums(below) &&
                        !isSums(r) &&
                        nums.none { it.money || it.x > 6_000 }
            ) {
                settle()
                if (name.length > 1 && !isHeader(r)) loose = r
                continue
            }
            val above = loose
            if (
                name.count(Char::isLetter) < 2 &&
                    above != null &&
                    above.page == r.page &&
                    r.top - above.bottom < r.height * 1.6
            ) {
                name = above.text.trim(' ', '.', ',', ':', '-', '*')
                loose = null
            } else settle()
            if (name.count(Char::isLetter) < 2 && head == null) continue
            val unit =
                r.plain.firstNotNullOfOrNull { Units.of(it.t) }
                    ?: nums.firstNotNullOfOrNull { n ->
                        Units.of(n.raw.lowercase().dropWhile { !it.isLetter() && it !in 'ऀ'..'ॿ' || it in '०'..'९' })
                    }
            out += item(r, name, nums, unit.orEmpty(), head)
        }
        settle()
        return out.filter { it.name.any(Char::isLetter) || it.amount.isNotEmpty() }.take(200)
    }

    private fun item(r: Row, name: String, all: List<Num>, unit: String, head: Row?): Item {
        // The running number in front isn't a quantity.
        val serial =
            all.first().let { n ->
                all.size > 1 &&
                    n.value <= BigDecimal(200) &&
                    n.value.scale() <= 0 &&
                    r.words.first() in n.words &&
                    r.plain.firstOrNull()?.let { it.x > n.right && it.t.count(Char::isLetter) >= 2 } == true
            }
        val nums = if (serial && all.size > 2 || serial && head != null && all.size > 1) all.drop(1) else all
        val amount = nums.last()
        class Try(val q: BigDecimal, val rate: BigDecimal, val a: BigDecimal, val changed: Int, val far: Int)
        var best: Try? = null
        for ((i, x) in nums.dropLast(1).withIndex()) for ((j, y) in nums.dropLast(1).withIndex()) {
            if (i == j) continue
            for (q in listOf(x.value) + x.others) for (p in listOf(y.value) + y.others) for (a in
                listOf(amount.value) + amount.others) {
                if (q.signum() == 0 || p.signum() == 0 || a.signum() == 0) continue
                if ((q * p - a).abs() <= maxOf(BigDecimal.ONE, a.multiply(BigDecimal("0.0005")))) {
                    val c =
                        (if (q != x.value) 1 else 0) + (if (p != y.value) 1 else 0) + (if (a != amount.value) 1 else 0)
                    val far = (if (i < j) 0 else 2) + (if (q.stripTrailingZeros().scale() > 3) 3 else 0)
                    val b = best
                    if (b == null || c < b.changed || c == b.changed && far < b.far) best = Try(q, p, a, c, far)
                }
            }
        }
        fun t(v: BigDecimal) = v.stripTrailingZeros().toPlainString()
        val b = best
        if (b != null)
            return Item(
                name,
                t(b.q),
                unit,
                t(b.rate),
                t(b.a),
                if (b.changed == 0) 96 else 88,
                r.page,
                r.box,
                true,
                r.text,
            )
        val col = head?.let { h ->
            fun at(s: Set<String>) =
                h.words.firstOrNull { it.t.lowercase().trim('.', ':', '(', ')', '₹') in s }?.let { it.x + it.w / 2 }
            Triple(at(HEAD[1]), at(HEAD[2]), at(HEAD[3]))
        }
        var q = ""
        var p = ""
        var a = ""
        for (n in nums) {
            val mid = (n.x + n.right) / 2
            val near = col?.let {
                listOf(it.first, it.second, it.third)
                    .withIndex()
                    .filter { c -> c.value != null }
                    .minByOrNull { c -> kotlin.math.abs(c.value!! - mid) }
                    ?.index
            }
            when {
                near == 0 && q.isEmpty() -> q = n.plain
                near == 1 && p.isEmpty() -> p = n.plain
                near == 2 -> a = n.plain
                col == null && n === amount && (n.money || nums.size > 1 || unit.isEmpty()) -> a = n.plain
                col == null && q.isEmpty() && (n === nums.first() || unit.isNotEmpty()) -> q = n.plain
            }
        }
        // A smudged amount: when quantity times rate has the digits that can still be read, it is that number. It stays
        // marked for a look.
        if (a.isEmpty() && q.isNotEmpty() && p.isNotEmpty()) {
            val product = BigDecimal(q) * BigDecimal(p)
            val w = r.plain.lastOrNull()
            if (w != null && product.signum() > 0 && w.x > nums.last().right && Numerals.fits(w.t, product))
                return Item(name.removeSuffix(w.t).trim(), q, unit, p, t(product), 80, r.page, r.box, true, r.text)
        }
        // Two numbers and a unit without a product: the amount alone is clear.
        if (a.isEmpty() && q.isEmpty() && p.isEmpty()) a = amount.plain
        return Item(
            name,
            q,
            unit,
            p,
            a,
            minOf(if (q.isNotEmpty() && p.isNotEmpty()) 52 else 72, nums.minOf { it.sure }, r.sure + 8),
            r.page,
            r.box,
            false,
            r.text,
        )
    }

    fun rounded(v: BigDecimal): BigDecimal = v.setScale(2, RoundingMode.HALF_UP)
}
