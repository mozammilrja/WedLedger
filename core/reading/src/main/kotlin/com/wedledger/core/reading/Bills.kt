package com.wedledger.core.reading

import com.wedledger.core.model.latinDigits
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
        ("5:grand total|5:net payable|5:net to pay|5:you pay|5:amount payable|5:total payable|5:invoice total|5:bill total|5:net total|" +
                "5:net rs|5:net amount|5:net amt|5:total quote|5:total hire charge|5:total hire charges|4:bill amount|4:bill amt|4:invoice value|" +
                "4:invoice amount|4:total amount|4:total amt|4:total rs|3:total due|2:package price|3:total|" +
                "5:कुल योग|5:कुल राशि|5:कुल रकम|5:कुल देय|5:कुल भुगतान|5:देय राशि|4:बिल राशि|4:बिलराशि|4:बिल की राशि|3:योग|3:कुल|3:जोड़|3:टोटल")
            .split('|')
            .map { it.substringAfter(':') to it.substringBefore(':').toInt() }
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
            "value of goods",
            "माल का जोड़",
            "items",
            "माल की कीमत",
            "उप योग",
            "उपयोग",
            "कर योग्य",
        )
    private val LESS = listOf("discount", "less", "छूट", "disc", "offer", "rebate", "कटौती")
    /** What somebody still owed from before. It is on the paper but doesn't belong to this bill. */
    private val OLD =
        listOf(
            "old balance",
            "previous balance",
            "last balance",
            "opening balance",
            "previous due",
            "पिछला बकाया",
            "पिछला बाकी",
            "पुराना बकाया",
            "पुराना बाकी",
            "पिछली बाकी",
        )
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
            "हम्माली",
            "तुलाई",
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
            "adv",
            "अग्रिम",
            "पेशगी",
            "बयाना",
            "जमा",
            "प्राप्त",
        )
    private val OPEN =
        listOf(
            "balance due",
            "balance payable",
            "balance",
            "amount due",
            "outstanding",
            "due",
            "bal",
            "बाकी",
            "बाक़ी",
            "बकाया",
            "शेष",
        )
    private const val PAPER = """tax\s+invoice|invoice|inv|bill|memo|receipt|voucher|बिल|बीजक|रसीद|चालान|इनवॉइस"""
    private const val COUNT = """number|num|no|संख्या|क्रमांक|नंबर|नम्बर|नं|सं|न|क्र"""
    /** "Invoice No. : MS/27", "Bill No. / बिल सं. G-316", "Bill 61": the label may be there in both languages. */
    private val NUMBER =
        Regex(
            """(?<![\p{L}\p{M}])(?:$PAPER)(?![\p{L}\p{M}])(?:[\s.:#/|\-]|(?<![\p{L}\p{M}])(?:$PAPER|$COUNT)(?![\p{L}\p{M}]))*?([a-z0-9][a-z0-9/\-]*\d[a-z0-9/\-]*|\d)(?![\p{L}\p{N}])"""
        )
    private val ONLY_NUMBER =
        Regex("""(?:^|\s)(?:(?:no|sr no|s no|क्र|नं)\s*[.:#]+|क्रमांक\s*[.:#]*)\s*([a-z0-9/\-]*\d[a-z0-9/\-]*)""")
    /** A label whose number stands below it. */
    private val NUMBER_LABEL = Regex("""^(?:$PAPER)\s*(?:$COUNT|#)\.?$""")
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
            "बीजक",
            "रसीद",
            "इकरारनामा",
            "अनुबंध",
            "agreement",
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
            "केंद्र",
            "भवन",
            "सेवा",
            "वस्त्रालय",
            "आभूषण",
            "संस",
            "service",
            "services",
            "films",
            "arts",
            "lawns",
            "banquets",
            "kitchens",
            "silks",
            "emporium",
            "supermart",
            "farm",
        )

    /** "Dealers in all kinds of silk" says what a shop sells and not its name. */
    private val TAGLINE =
        Regex(
            """विक्र[ेै]?ता|के व्यापारी|dealers?\b|specialists?\b|all kinds|all types|व्यवस्था|के लिए|के ऑर्डर|wholesale|थोक"""
        )

    class Result(val found: List<Found>, val items: List<Item>)

    private fun Row.has(l: List<String>): String? = l.firstOrNull { w ->
        // "GrandTotal" and "कुलयोग" have lost their space.
        listOf(w, w.replace(" ", "")).distinct().any { x ->
            x in clean &&
                Regex("""(^|[^\p{L}\p{M}])""" + Regex.escape(x) + """($|[^\p{L}\p{M}])""").containsMatchIn(clean)
        }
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

    /** "Adv. 8000/ Bal. 9910/" are two sums. A line is cut only when each number has a label of its own. */
    private fun cut(r: Row): List<Row> {
        val n = r.numbers.filter { !it.percent }
        if (n.size < 2 || n.size > 4) return listOf(r)
        val parts = ArrayList<Row>()
        var from = 0
        for ((i, x) in n.withIndex()) {
            val to = if (i == n.lastIndex) r.words.size else r.words.indexOf(x.words.last()) + 1
            if (to <= from) return listOf(r)
            parts += Row(r.words.subList(from, to), r.page, r.tall)
            from = to
        }
        val labels = parts.map { label(it)?.key ?: return listOf(r) }
        return if (labels.distinct().size > 1 || labels.all { it == "tax" }) parts else listOf(r)
    }

    /** Which lines belong to a table of taxes: its sums are parts of other sums. */
    private fun taxTable(rows: List<Row>): Set<Int> {
        val out = HashSet<Int>()
        for (i in rows.indices) if (i !in out && Columns.isTaxes(rows[i])) {
            out += i
            var k = i + 1
            while (k < rows.size) {
                val x = rows[k]
                val sums = x.plain.none { it.t.count(Char::isLetter) >= 2 } || x.numbers.size >= 3
                if (!sums || x.numbers.isEmpty()) break
                out += k++
            }
        }
        return out
    }

    fun read(all: List<Row>, today: LocalDate): Result {
        val out = ArrayList<Found>()
        if (all.isEmpty()) return Result(out, emptyList())
        val rows = all.flatMap(::cut)
        val gst =
            rows
                .mapNotNull { r -> Gstin.find(r.text)?.let { r to it } }
                .maxByOrNull { (r, g) -> g.second + if (Regex("""gst|जीएसटी""").containsMatchIn(r.low)) 30 else 0 }
        gst?.let { (r, g) -> out += Found("gstin", g.first, g.second, r.page, r.box, r.text) }
        vendor(rows)?.let { out += it }
        number(rows)?.let { out += it }
        date(rows, today)?.let { out += it }
        phone(rows)?.let { out += it }
        Slips.vpa(rows)?.let { out += it }
        val head = rows.indexOfFirst { Columns.of(it) != null }
        val words = Worded.find(rows)
        val apart = taxTable(rows)
        val labels =
            rows
                .mapIndexedNotNull { i, r -> label(r)?.let { i to it } }
                .filter { it.first > head && it.first !in apart }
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
            if (from < stop) lines(rows.subList(from, stop), if (head >= 0) Columns.of(rows[head]) else null)
            else emptyList()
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
        // A sum with a number of pieces beside it closes the lines and isn't the last word.
        val totals =
            labels
                .filter { it.second.key == "total" }
                .mapNotNull { (i, l) ->
                    amount(i)?.let {
                        val many = rows[i].numbers.count { n -> !n.percent } > 1
                        Triple(if (many) minOf(l.weight, 2) else l.weight, i, it)
                    }
                }
                .sortedWith(
                    compareByDescending<Triple<Int, Int, Pair<Row, Num>>> { it.first }.thenByDescending { it.second }
                )
        val taxes = sums["tax"].orEmpty().filter { it.second.value.signum() > 0 }
        val less = sums["less"]?.lastOrNull()
        val freight = sums["freight"].orEmpty()
        val round = sums["round"]?.lastOrNull()
        val total = totals.firstOrNull()?.third
        // "Total 1,63,400 · Discount 3,400 · Net 1,60,000": the first total is what the goods cost.
        val early =
            totals
                .filter { x -> x.third != total && x.second < (totals.firstOrNull()?.second ?: 0) }
                .minByOrNull { it.second }
        val goods = sums["goods"]?.lastOrNull() ?: early?.third
        val old = sums["old"]?.lastOrNull()
        fun at(p: Pair<Row, Num>?) = if (p == null) -1 else rows.indexOf(p.first)
        // A discount above "taxable value" is already taken off there.
        val lessCounts = less == null || goods == null || at(less) > at(goods)
        val lineSum = items.mapNotNull { it.amount.toBigDecimalOrNull() }.fold(BigDecimal.ZERO, BigDecimal::add)
        // Several readings of each sum are tried; the one that adds up is the right one.
        fun choices(n: Num?) = if (n == null) listOf<BigDecimal?>(null) else (listOf(n.value) + n.others).distinct()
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
        val said = total?.second?.let { Worded.confirms(words, it) }
        val totalChoices = if (said != null) listOf(said) else choices(total?.second)
        for (g in choices(goods?.second)) for (t in totalChoices) for (tx in taxSets) for (d in
            choices(less?.second)) for (base in listOfNotNull(g, lineSum.takeIf { it.signum() > 0 }).distinct()) {
            if (t == null) continue
            val counts = lessCounts || base == lineSum && base != g
            val fr =
                freight.fold(BigDecimal.ZERO) { a, x ->
                    if (base != g || at(x) > at(goods)) a + x.second.value else a
                } + (old?.second?.value ?: BigDecimal.ZERO)
            val ro = round?.second?.value ?: BigDecimal.ZERO
            for (taxSum in taxSums(tx, base)) for (sign in listOf(1, -1)) {
                val sum =
                    base - (d?.abs()?.takeIf { counts } ?: BigDecimal.ZERO) +
                        taxSum +
                        fr +
                        ro.multiply(BigDecimal(sign))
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
            put("total", total, f?.total ?: said ?: total.second.value, 80)
            if (totals.first().first < 4 && !good)
                out.replaceAll { if (it.key == "total") it.copy(sure = minOf(it.sure, 72)) else it }
        }
        fun change(key: String, x: (Found) -> Found) = out.replaceAll { if (it.key == key) x(it) else it }
        val paid = paid(sums["paid"].orEmpty())
        val open = sums["open"]?.lastOrNull()
        paid?.let { (r, n) -> out += n.found("paid", r, 78) }
        open?.let { (r, n) -> out += n.found("open", r, 78) }
        if (total != null && paid != null && open != null)
            balance(out, total.second, paid.second, open.second, good || said != null)
        // The sum in words confirms the total, or corrects one that could hardly be read.
        val now = out.find { it.key == "total" }
        if (now != null && words.isNotEmpty()) {
            val v = now.value.toBigDecimalOrNull()
            if (said != null && v?.compareTo(said) == 0) change("total") { it.copy(sure = maxOf(it.sure, 96)) }
            else if (!good && now.sure < 80 && words.size == 1 && total != null && total.second.sure < 80) {
                val w = words[0].second.stripTrailingZeros().toPlainString()
                change("total") { it.copy(value = w, sure = 74, options = (listOf(it.value) + it.options).distinct()) }
            }
        }
        // With an older debt in the sum, somebody has to say which of the two this bill is about.
        if (old != null)
            change("total") { x ->
                val v = x.value.toBigDecimalOrNull() ?: return@change x
                val own = (v - old.second.value).takeIf { it.signum() > 0 }?.stripTrailingZeros()?.toPlainString()
                x.copy(sure = minOf(x.sure, 60), options = (listOfNotNull(own) + x.options).distinct())
            }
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

    /** What a number can be: as it was read, and with a sign that may have been mixed up. */
    private fun choices(n: Num) = (listOf(n.value) + n.others).distinct()

    /**
     * Paid and open must give the total; then all three are certain. A rupee sign that was taken for a digit is found
     * this way. The total stays as it is when it is [firm].
     */
    internal fun balance(out: MutableList<Found>, total: Num?, paid: Num, open: Num, firm: Boolean) {
        val t = out.find { it.key == "total" }?.value?.toBigDecimalOrNull() ?: return
        val whole = if (firm || total == null) listOf(t) else (listOf(t) + choices(total)).distinct()
        val fit =
            whole
                .flatMap { a -> choices(paid).flatMap { b -> choices(open).map { c -> Triple(a, b, c) } } }
                .filter { (a, b, c) -> (b + c - a).abs() < BigDecimal.ONE }
                .minByOrNull { (a, b, c) ->
                    (if (a == t) 0 else 1) + (if (b == paid.value) 0 else 1) + (if (c == open.value) 0 else 1)
                } ?: return
        for ((key, v) in listOf("total" to fit.first, "paid" to fit.second, "open" to fit.third)) out.replaceAll { x ->
            if (x.key != key) return@replaceAll x
            val same = x.value.toBigDecimalOrNull()?.compareTo(v) == 0
            val text = v.stripTrailingZeros().toPlainString()
            x.copy(
                value = text,
                sure = if (same) maxOf(x.sure, 95) else 90,
                options = if (same) x.options else (x.options + x.value).filter { it != text }.distinct(),
            )
        }
    }

    /** Several advances are added, unless the bill has already done so or one of them says "total". */
    private fun paid(l: List<Pair<Row, Num>>): Pair<Row, Num>? {
        if (l.size < 2) return l.firstOrNull()
        val last = l.last()
        if (Regex("""total|कुल""").containsMatchIn(last.first.low)) return last
        val sum = l.dropLast(1).fold(BigDecimal.ZERO) { a, x -> a + x.second.value }
        if (sum.compareTo(last.second.value) == 0) return last
        val dated = l.count {
            Dates.all(it.first.text).isNotEmpty() || Regex("""\b\d(st|nd|rd)\b""").containsMatchIn(it.first.low)
        }
        return if (dated == l.size) last.first to last.second.with(sum + last.second.value, 74) else last
    }

    private class Label(val key: String, val weight: Int = 0)

    /** The part of the line directly in front of its last number. */
    private fun beside(r: Row): Row? {
        val n = r.numbers.lastOrNull() ?: return null
        val c = r.cells.lastOrNull { c -> c.first().x < n.x && c.any { w -> w !in n.words && w.t.any(Char::isLetter) } }
        return c?.let { l -> l.filter { it !in n.words } }?.let { Row(it, r.page, r.tall) }
    }

    private fun label(r: Row): Label? {
        val near = beside(r)
        if (near != null && r.cells.size > 1 && r.plain.size > 5)
            TOTAL.firstOrNull { near.clean.trim(' ', ':', '.') == it.first && it.second >= 4 }
                ?.let {
                    return Label("total", it.second)
                }
        if (r.plain.size > 9) return null
        r.has(OLD)?.let {
            return Label("old")
        }
        r.has(ROUND)?.let {
            return Label("round")
        }
        r.has(GOODS)?.let {
            return Label("goods")
        }
        if (
            Regex("""(^|[^a-z])(cgst|sgst|igst|utgst|gst|vat|cess|tax)([^a-z]|$)|जीएसटी|(?<![\p{L}\p{M}])कर\s""")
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
                    if (TAGLINE.containsMatchIn(r.low)) return@mapIndexedNotNull null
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
        val top = rows.take(rows.size.coerceAtMost(18))
        for (re in listOf(NUMBER, ONLY_NUMBER)) for (r in top) {
            val m =
                re.findAll(r.clean).firstOrNull { m ->
                    val v = m.groupValues[1].trim('-', '/')
                    v.isNotEmpty() && !Dates.IN_TEXT.matches(v) && v.length <= 24 && Gstin.find(v) == null
                } ?: continue
            val v = m.groupValues[1].trim('-', '/')
            val at = r.clean.substring(0, m.groups[1]!!.range.first).count { it == ' ' }
            val w = r.words.getOrNull(at)
            val shown =
                (r.words.firstOrNull { it.t.lowercase().contains(v) }?.t ?: v).let { t ->
                    t.substring(t.lowercase().indexOf(v).coerceAtLeast(0)).take(v.length)
                }
            return numbered(shown, minOf(if (re === NUMBER) 90 else 74, (w?.sure ?: r.sure) + 6), r, w)
        }
        // "Invoice number" as a heading, with the number below it.
        for ((i, r) in top.withIndex()) for (c in r.cells) {
            val t = c.joinToString(" ") { it.t }.lowercase().trim(':', ' ')
            val below = rows.getOrNull(i + 1) ?: continue
            if (!NUMBER_LABEL.matches(t) || below.page != r.page) continue
            val w =
                below.words
                    .filter { it.t.any(Char::isDigit) && Dates.all(it.t).isEmpty() && it.t.length <= 24 }
                    .minByOrNull { kotlin.math.abs(it.x - c.first().x) }
                    ?.takeIf { kotlin.math.abs(it.x - c.first().x) < r.gap(r.height) * 4 } ?: continue
            return numbered(w.t.trim('.', ',', ':', '-'), minOf(84, w.sure + 4), below, w)
        }
        return null
    }

    private fun numbered(t: String, sure: Int, r: Row, w: Word?): Found {
        // An O among figures is a nought.
        val v = t.uppercase().replace(Regex("""(?<=\d)O(?=[\dO]|$)|(?<![A-Z])O(?=\d)"""), "0")
        return Found("invoice", v, if (v == t.uppercase()) sure else minOf(sure, 80), r.page, w?.box ?: r.box, r.text)
    }

    private fun date(rows: List<Row>, today: LocalDate): Found? {
        // Two dates may share a line: "Date 02/08 · Valid till 31/08". The words in front of each say what it is.
        class Hit(val row: Row, val date: Dates.Hit, val before: String)
        val hits = rows.flatMap { r ->
            val l = Dates.all(r.text)
            l.mapIndexed { i, d ->
                val from = if (i == 0) 0 else l[i - 1].let { it.start + it.raw.length }
                val text =
                    r.low.substring(
                        from.coerceIn(0, r.low.length),
                        d.start.coerceIn(from.coerceIn(0, r.low.length), r.low.length),
                    )
                Hit(r, d, text)
            }
        }
        val other =
            Regex(
                """due|valid|till|until|up to|event|function|delivery|trial|wedding|वैध|मान्य|डिलीवरी|advance|अग्रिम|पेशगी"""
            )
        val own = Regex("""(?<!\p{L})(date|dated|dt|दिनांक|तारीख|ता)(?!\p{L})""")
        val hit =
            // "Estimate for wedding   Date 02/10": the word nearest to the date counts.
            hits.firstOrNull { h ->
                val a = own.findAll(h.before).lastOrNull()?.range?.first ?: -1
                a >= 0 && a > (other.findAll(h.before).lastOrNull()?.range?.first ?: -1)
            } ?: hits.firstOrNull { !other.containsMatchIn(it.before) } ?: return null
        val near = hit.row to hit.date
        val (r, d) = near
        // A missing digit in a month can turn October or November into January.
        val shortMonth = Regex("""^\d{1,2}\s*[/.-]\s*\d\s*[/.-]""").containsMatchIn(d.raw)
        val odd = shortMonth || d.date > today.plusDays(7) || d.date < today.minusYears(3)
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
    private fun lines(rows: List<Row>, head: Columns?): List<Item> {
        val out = ArrayList<Item>()
        var loose: Row? = null
        fun name(r: Row) =
            r.plain
                .filter { w -> Units.of(w.t) == null || r.plain.size == 1 || !measures(r, w) }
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
                out[out.lastIndex] = last.copy(name = "${last.name} ${whole(r)}".take(160), box = last.box.with(r.box))
        }
        val counted = counted(rows)
        for ((at, r) in rows.withIndex()) {
            if (r.plain.any { it.t.lowercase() in setOf("page", "continued", "contd") }) continue
            val all = r.numbers.filter { it.value.signum() >= 0 && !it.percent }
            val serial = all.firstOrNull()?.takeIf { isSerial(r, it, all, head, counted) }
            val inside = if (head == null) emptySet() else all.filter { it !== serial && head.inName(r, it) }.toSet()
            val nums = all.filter { it !in inside }
            var name = if (head?.names == true) "" else name(r)
            if (head?.names == true) {
                val figures = (nums + r.numbers.filter { it.percent }).flatMap { it.words }.toSet()
                name = head.name(r, figures).trim(' ', '.', ',', ':', '-', '@', '=', '|', '*').let(::spelled)
            }
            val below = rows.getOrNull(at + 1)
            // On a till receipt "Ghee 1L Pouch" is a name although there is a number in it: the line below has the
            // sums.
            if (
                nums.isEmpty() ||
                    nums.size == 1 &&
                        serial != null &&
                        name.count(Char::isLetter) >= 2 &&
                        below != null &&
                        isSums(below) ||
                    name(r).count(Char::isLetter) >= 2 &&
                        below != null &&
                        isSums(below) &&
                        !isSums(r) &&
                        nums.none { it.money || it.x > 6_000 }
            ) {
                settle()
                if (whole(r).length > 1 && !isHeader(r)) loose = r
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
            val beside =
                r.plain.filter { w ->
                    inside.none { n -> n.words.last().right <= w.x && w.x - n.words.last().right < r.gap(r.height) }
                }
            val unit =
                beside.firstNotNullOfOrNull { Units.of(it.t) }
                    ?: nums.firstNotNullOfOrNull { n ->
                        Units.of(n.raw.lowercase().dropWhile { !it.isLetter() && it !in 'ऀ'..'ॿ' || it in '०'..'९' })
                    }
            val left = nums.filter { it !== serial }.ifEmpty { nums }
            out += item(r, name, left, unit.orEmpty(), head)
        }
        settle()
        return withoutSums(joined(out).filter { it.name.any(Char::isLetter) || it.amount.isNotEmpty() }).take(200)
    }

    /** Whether a unit belongs to a number: it stands beside one or alone in its column. "Both days" isn't one. */
    private fun measures(r: Row, w: Word): Boolean {
        val i = r.words.indexOf(w)
        val number = { x: Word? -> x != null && x.t.latinDigits().any(Char::isDigit) }
        val before = r.words.getOrNull(i - 1)
        return before == null ||
            number(before) ||
            r.cells.any { it.size == 1 && it[0] === w } ||
            number(r.words.getOrNull(i + 1)) && r.words[i + 1].x - w.right < r.gap(r.height)
    }

    /** On a page that lies askew an amount can end up beside its line: "32,000" above "Sherwani 1". */
    private fun joined(l: List<Item>): List<Item> {
        val out = ArrayList<Item>()
        fun near(a: Item, b: Item) =
            a.page == b.page &&
                a.box != null &&
                b.box != null &&
                kotlin.math.abs(a.box.y + a.box.h / 2 - b.box.y - b.box.h / 2) < maxOf(a.box.h, b.box.h)
        fun alone(x: Item) = x.name.none(Char::isLetter) && x.qty.isEmpty() && x.rate.isEmpty() && x.amount.isNotEmpty()
        fun open(x: Item) = x.name.any(Char::isLetter) && x.amount.isEmpty()
        for (x in l) {
            val last = out.lastOrNull()
            if (last != null && near(last, x) && (alone(last) && open(x) || open(last) && alone(x))) {
                val (sum, line) = if (alone(last)) last to x else x to last
                out[out.lastIndex] =
                    line.copy(
                        amount = sum.amount,
                        box = line.box!!.with(sum.box!!),
                        sure = minOf(line.sure, sum.sure, 70),
                    )
            } else out += x
        }
        return out
    }

    /** A line without a sum: all of its words, also the figures among them. */
    private fun whole(r: Row) =
        r.text.trim(' ', '.', ',', ':', '-', '@', '=', '|', '*').replace(Regex("""\s+"""), " ").let(::spelled)

    /** Whether the lines are numbered 1, 2, 3. */
    private fun counted(rows: List<Row>): Boolean {
        val first = rows.mapNotNull { r ->
            r.numbers.firstOrNull()?.takeIf { n -> n.words.first() === r.words.first() && !n.money }?.value
        }
        val steps = first.zipWithNext().count { (a, b) -> b - a == BigDecimal.ONE }
        return first.size >= 2 && steps * 2 >= first.size - 1 || first.size == 1 && first[0] == BigDecimal.ONE
    }

    /** The running number in front isn't a quantity, and "52 seater bus" isn't line 52. */
    private fun isSerial(r: Row, n: Num, all: List<Num>, head: Columns?, counted: Boolean): Boolean {
        if (all.size < 2 || n.value > BigDecimal(200) || n.value.scale() > 0 || r.words.first() !in n.words)
            return false
        if (head?.quantityFirst == true || n.raw.last() in "xX×") return false
        if (head != null && (head.has(Col.NO) || counted) && head.isLeft(n.right)) return true
        val next = r.plain.firstOrNull() ?: return false
        if (next.x <= n.right || next.t.count(Char::isLetter) < 2) return false
        if (Units.of(next.t) != null && head == null && !counted) return false
        return if (head != null && head.names) counted || head.has(Col.NO) else head != null || all.size > 2
    }

    /** "Value of gold 9,70,200" below three lines that make 9,70,200 is their sum and not a fourth line. */
    private fun withoutSums(l: List<Item>): List<Item> {
        var sum = BigDecimal.ZERO
        var n = 0
        return l.filter { x ->
            val a = x.amount.toBigDecimalOrNull() ?: return@filter true
            if (n >= 2 && (x.qty.isEmpty() || x.name.isEmpty()) && a.compareTo(sum) == 0) return@filter false
            sum += a
            n++
            true
        }
    }

    private class Try(
        val q: Num,
        val quantity: BigDecimal,
        val rate: BigDecimal,
        val a: BigDecimal,
        val changed: Int,
        val far: Int,
        val plain: Boolean,
    )

    private val QUINTAL = Regex("""क्विंटल|कुंतल|quintal|qtl|100 ?kg|१०० ?किलो""")
    private val PER_KILO = Regex("""/ ?(kg|kilo|किलो|ltr|litre|लीटर)""")

    /**
     * Quantity times rate gives the amount. Where the heading speaks of a rate for a quintal, a discount, a tax or the
     * making, that is counted too. [near] says how badly a pair fits the heading.
     */
    private fun product(r: Row, l: List<Num>, amount: Num, unit: String, head: Columns?): Try? {
        val rest = l.filter { it !== amount }
        val quintal = head != null && QUINTAL.containsMatchIn(head.low) || QUINTAL.containsMatchIn(r.low)
        val kilo = (unit == "GRAM" || unit == "MILLILITRE") && PER_KILO.containsMatchIn(r.low)
        val shares = buildList {
            add(BigDecimal.ONE)
            if (quintal) add(BigDecimal("0.01"))
            if (kilo) add(BigDecimal("0.001"))
        }
        var best: Try? = null
        for ((i, x) in rest.withIndex()) for ((j, y) in rest.withIndex()) {
            if (i == j) continue
            val cx = head?.of(x)
            val cy = head?.of(y)
            var place = if (i < j) 0 else 2
            if (cx != null && cy != null)
                place =
                    if ((cx == Col.QTY || cx == Col.WEIGHT) && cy == Col.RATE) 0
                    else if ((cy == Col.QTY || cy == Col.WEIGHT) && cx == Col.RATE) 4 else 1 + place
            val extras =
                if (head?.has(Col.EXTRA) == true) rest.filter { it !== x && it !== y && it.value.signum() > 0 }
                else emptyList()
            // "2.000" below "Qty" are two and not two thousand.
            val thousandths = if (cx == Col.QTY || cx == Col.WEIGHT) thousandths(x) else null
            val base = thousandths ?: x.value
            for (q in (listOf(base) + x.value + x.others).distinct()) for (p in listOf(y.value) + y.others) for (a in
                listOf(amount.value) + amount.others) {
                if (q.signum() == 0 || p.signum() == 0 || a.signum() == 0) continue
                val may = maxOf(BigDecimal.ONE, a.multiply(BigDecimal("0.0005")))
                val c = (if (q != base) 1 else 0) + (if (p != y.value) 1 else 0) + (if (a != amount.value) 1 else 0)
                fun offer(far: Int, plain: Boolean) {
                    val d = place + far + if (q.stripTrailingZeros().scale() > 3) 3 else 0
                    val b = best
                    if (b == null || c < b.changed || c == b.changed && d < b.far) best = Try(x, q, p, a, c, d, plain)
                }
                for (s in shares) {
                    val v = q * p * s
                    if ((v - a).abs() <= may) offer(if (s == BigDecimal.ONE) 0 else 1, s == BigDecimal.ONE)
                    // "Z020.00" has the last three figures of 12 times 585.
                    if (
                        s == BigDecimal.ONE &&
                            a == amount.value &&
                            amount.raw.firstOrNull()?.isDigit() == false &&
                            v > a &&
                            Numerals.fits(amount.raw, v)
                    ) {
                        val b = best
                        if (b == null || c + 1 < b.changed) best = Try(x, q, p, v, c + 1, place, true)
                    }
                    for (e in extras) if ((v - e.value - a).abs() <= may || (v + e.value - a).abs() <= may)
                        offer(1, false)
                }
            }
        }
        return best
    }

    private fun thousandths(n: Num): BigDecimal? =
        n.raw.trim().takeIf { Regex("""\d+\.\d{3}""").matches(it) }?.toBigDecimalOrNull()

    private fun item(r: Row, name: String, nums: List<Num>, unit: String, head: Columns?): Item {
        // 7113 and 996334 are codes of the goods.
        val codes =
            if (head?.has(Col.CODE) != true) emptySet()
            else
                nums
                    .dropLast(1)
                    .filterIndexed { i, n ->
                        n.raw.all(Char::isDigit) && (i == 0 && n.raw.length in 4..8 || head.of(n) == Col.CODE)
                    }
                    .toSet()
        val clear = nums.filter { it !in codes }.ifEmpty { nums }
        val amount = nums.last()
        fun t(v: BigDecimal) = v.stripTrailingZeros().toPlainString()
        val b =
            product(r, clear, amount, unit, head) ?: if (codes.isEmpty()) null else product(r, nums, amount, unit, head)
        // Of jewellery the pieces are counted; its price follows from the weight.
        val pieces =
            if (head != null && head.has(Col.QTY) && head.has(Col.WEIGHT))
                clear.firstOrNull { it !== amount && it !== b?.q && head.of(it) == Col.QTY }
                    ?: clear.first().takeIf {
                        it !== amount && it !== b?.q && it.value.stripTrailingZeros().scale() <= 0
                    }
            else null
        if (b != null && pieces != null)
            return Item(
                name,
                pieces.plain,
                "",
                "",
                t(b.a),
                if (b.changed == 0) 92 else 86,
                r.page,
                r.box,
                false,
                r.text,
            )
        if (b != null)
            return Item(
                name,
                t(b.quantity),
                unit,
                t(b.rate),
                t(b.a),
                if (b.changed == 0) 96 else 88,
                r.page,
                r.box,
                b.plain,
                r.text,
            )
        var q = ""
        var p = ""
        var a = ""
        for (n in clear) {
            val near = head?.of(n)
            when {
                near == Col.QTY && q.isEmpty() -> q = (thousandths(n) ?: n.value).stripTrailingZeros().toPlainString()
                near == Col.WEIGHT && q.isEmpty() && !head.has(Col.QTY) ->
                    q = (thousandths(n) ?: n.value).stripTrailingZeros().toPlainString()
                near == Col.RATE && p.isEmpty() -> p = n.plain
                near == Col.AMOUNT -> a = n.plain
                head == null && n === amount && (n.money || clear.size > 1 || unit.isEmpty()) -> a = n.plain
                head == null && q.isEmpty() && (n === clear.first() || unit.isNotEmpty()) -> q = n.plain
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
