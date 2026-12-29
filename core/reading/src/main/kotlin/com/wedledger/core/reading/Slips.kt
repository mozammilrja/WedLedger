package com.wedledger.core.reading

import com.wedledger.core.model.latinDigits
import java.math.BigDecimal
import java.time.LocalDate

/** Payment slips, receipts, envelopes and agreements: documents with a few facts instead of a table. */
object Slips {
    private val VPA =
        Regex(
            """(?<![\w.])([a-z0-9][a-z0-9.\-_]{1,60}@[a-z][a-z0-9]{1,30})(?![\w.]*\.[a-z]{2,4}\b)(?!\w)""",
            RegexOption.IGNORE_CASE,
        )
    private val BANKED =
        setOf(
            "ybl",
            "ibl",
            "axl",
            "okaxis",
            "okhdfcbank",
            "okicici",
            "oksbi",
            "paytm",
            "upi",
            "apl",
            "sbi",
            "icici",
            "hdfcbank",
            "axisbank",
            "kotak",
            "ptyes",
            "ptsbi",
            "pthdfc",
            "ptaxis",
            "yapl",
            "waaxis",
            "wahdfcbank",
            "waicici",
            "wasbi",
            "barodampay",
            "pnb",
            "cnrb",
            "idfcbank",
            "fbl",
            "indus",
            "jupiteraxis",
            "freecharge",
            "airtel",
            "postbank",
        )

    internal fun vpa(rows: List<Row>): Found? = rows.firstNotNullOfOrNull { r ->
        VPA.find(r.text.replace(" @", "@").replace("@ ", "@"))?.let { m ->
            val v = m.groupValues[1].lowercase()
            Found("vpa", v, minOf(if (v.substringAfter('@') in BANKED) 94 else 70, r.sure + 10), r.page, r.box, r.text)
        }
    }

    /** The text of a UPI code: upi://pay?pa=…&pn=…&am=…. Nothing is paid by reading it. */
    fun upiCode(text: String): Map<String, String>? {
        if (!text.startsWith("upi://pay", true)) return null
        val q =
            text
                .substringAfter('?', "")
                .split('&')
                .mapNotNull { p ->
                    p.split('=', limit = 2)
                        .takeIf { it.size == 2 }
                        ?.let { (k, v) ->
                            k.lowercase() to runCatching { java.net.URLDecoder.decode(v, "UTF-8") }.getOrDefault(v)
                        }
                }
                .toMap()
        val pa = q["pa"]?.takeIf { '@' in it } ?: return null
        return buildMap {
            put("vpa", pa)
            q["pn"]?.trim()?.takeIf { it.isNotEmpty() }?.let { put("payee", it) }
            q["am"]
                ?.toBigDecimalOrNull()
                ?.takeIf { it.signum() > 0 }
                ?.let { put("amount", it.stripTrailingZeros().toPlainString()) }
            q["tn"]?.trim()?.takeIf { it.isNotEmpty() }?.let { put("note", it) }
            q["tr"]?.trim()?.takeIf { it.isNotEmpty() }?.let { put("ref", it) }
        }
    }

    private val DONE =
        listOf(
            "payment successful",
            "transaction successful",
            "successful",
            "success",
            "completed",
            "paid successfully",
            "money sent",
            "सफल",
            "पूरा हुआ",
        )
    private val FAILED =
        listOf("failed", "declined", "unsuccessful", "not successful", "reversed", "refunded", "असफल", "विफल")
    private val WAITING = listOf("pending", "processing", "in progress", "लंबित")
    private val TO =
        Regex(
            """^(?:paid to|sent to|payment to|money sent to|to|payee|banking name|को भुगतान|प्राप्तकर्ता)\s*[:\-]?\s*(.*)$""",
            RegexOption.IGNORE_CASE,
        )
    private val UTR =
        Regex(
            """(?:upi\s*(?:transaction|txn|ref(?:erence)?)?\s*(?:id|no|number)?|utr(?:\s*(?:no|number))?|ref(?:erence)?\s*(?:no|number|id)?|यूटीआर)\s*[.:#\-]*\s*(\d[\d ]{10,14}\d)""",
            RegexOption.IGNORE_CASE,
        )

    /**
     * A payment app's receipt. That it says "successful" is noted, but it proves nothing about the bank: the payment is
     * entered as not verified.
     */
    fun payment(rows: List<Row>, today: LocalDate): List<Found> {
        val out = ArrayList<Found>()
        val all = rows.joinToString("\n") { it.low }
        val big = rows.flatMap { r ->
            r.numbers
                .filter { it.value.signum() > 0 && it.value < BigDecimal(100_000_000) && !it.percent }
                .map { r to it }
        }
        val tall = big.maxOfOrNull { (_, n) -> n.words.maxOf { it.h } } ?: 0
        val amounts =
            big.filter { (r, n) -> n.money || n.words.maxOf { it.h } >= tall * 0.8 }
                .filter { (_, n) -> n.raw.count(Char::isDigit) < 10 }
        val best = amounts.maxByOrNull { (r, n) -> n.words.maxOf { it.h } * (if (n.money) 1.5 else 1.0) }
        best?.let { (r, n) ->
            val same = amounts.count { it.second.value.compareTo(n.value) == 0 } > 1
            val options =
                (n.others + amounts.map { it.second.value })
                    .filter { it.compareTo(n.value) != 0 }
                    .map { it.stripTrailingZeros().toPlainString() }
                    .distinct()
                    .take(3)
            out +=
                Found(
                    "amount",
                    n.plain,
                    minOf(if (same) 97 else if (n.money) 92 else 66, n.sure + if (same) 8 else 0),
                    r.page,
                    n.box,
                    n.raw,
                    options,
                )
        }
        rows
            .firstNotNullOfOrNull { r ->
                UTR.find(r.text.latinDigits())
                    ?.let { r to it.groupValues[1].filter(Char::isDigit) }
                    ?.takeIf { it.second.length == 12 }
            }
            ?.let { (r, v) -> out += Found("ref", v, minOf(96, r.sure + 12), r.page, r.box, r.text) }
            ?: rows
                .withIndex()
                .firstNotNullOfOrNull { (i, r) ->
                    if (Regex("""upi|utr|ref|transaction""").containsMatchIn(r.low))
                        (listOf(r) + listOfNotNull(rows.getOrNull(i + 1))).firstNotNullOfOrNull { x ->
                            Regex("""(?<!\d)\d{12}(?!\d)""").find(x.low.replace(" ", ""))?.let { x to it.value }
                        }
                    else null
                }
                ?.let { (r, v) -> out += Found("ref", v, minOf(88, r.sure + 8), r.page, r.box, r.text) }
        // A reference has twelve digits. One that was read with eleven or thirteen is shown, so it can be put right,
        // but never taken as it is.
        if (out.none { it.key == "ref" })
            rows
                .withIndex()
                .firstNotNullOfOrNull { (i, r) ->
                    if (Regex("""upi|utr|ref|transaction""").containsMatchIn(r.low))
                        (listOf(r) + listOfNotNull(rows.getOrNull(i + 1))).firstNotNullOfOrNull { x ->
                            Regex("""(?<!\d)\d{10,14}(?!\d)""").find(x.low.replace(" ", ""))?.let { x to it.value }
                        }
                    else null
                }
                ?.let { (r, v) -> out += Found("ref", v, 40, r.page, r.box, r.text) }
        vpa(rows)?.let { out += it }
        rows
            .withIndex()
            .firstNotNullOfOrNull { (i, r) ->
                TO.find(r.text.trim())?.let { m ->
                    val rest = m.groupValues[1].trim()
                    if (rest.count(Char::isLetter) >= 3 && '@' !in rest) r to rest
                    else
                        rows
                            .getOrNull(i + 1)
                            ?.takeIf { x -> x.text.count(Char::isLetter) >= 3 && '@' !in x.text && x.numbers.isEmpty() }
                            ?.let { it to it.text }
                }
            }
            ?.let { (r, n) ->
                out += Found("payee", n.trim(' ', ':', '-', '.').take(80), minOf(88, r.sure + 6), r.page, r.box, r.text)
            }
        rows
            .firstNotNullOfOrNull { r -> Dates.all(r.text).firstOrNull()?.let { r to it } }
            ?.let { (r, d) ->
                out +=
                    Found(
                        "date",
                        d.date.toString(),
                        if (d.date > today) 50 else minOf(d.sure, r.sure + 12),
                        r.page,
                        r.box,
                        d.raw,
                    )
            }
        rows
            .firstNotNullOfOrNull { r ->
                if (Regex("""\d[:.]\d\d\s*[ap]m""").containsMatchIn(r.low)) Dates.time(r.text)?.let { r to it }
                else null
            }
            ?.let { (r, t) -> out += Found("time", t.toString(), minOf(90, r.sure + 8), r.page, r.box, r.text) }
        val state =
            if (FAILED.any { it in all }) "failed"
            else if (WAITING.any { it in all }) "waiting" else if (DONE.any { it in all }) "done" else ""
        if (state.isNotEmpty()) out += Found("state", state, 90)
        listOf(
                "google pay" to "Google Pay",
                "gpay" to "Google Pay",
                "phonepe" to "PhonePe",
                "paytm" to "Paytm",
                "bhim" to "BHIM",
                "amazon pay" to "Amazon Pay",
                "whatsapp" to "WhatsApp",
            )
            .firstOrNull { it.first in all }
            ?.let { out += Found("app", it.second, 90) }
        return out
    }

    private val GIVER =
        Regex(
            """(?:received\s+(?:with\s+thanks\s+)?from|from|श्री(?:मती)?|से प्राप्त)\s*[:\-]?\s*(.+)""",
            RegexOption.IGNORE_CASE,
        )
    private val FOR = Regex("""(?:towards|on account of|for|के लिए|बाबत)\s*[:\-]?\s*(.+)""", RegexOption.IGNORE_CASE)

    /** A receipt somebody wrote for money they were given. */
    fun receipt(rows: List<Row>, today: LocalDate): List<Found> {
        val b = Bills.read(rows, today)
        val out =
            b.found.filter { it.key in setOf("vendor", "gstin", "invoice", "date", "phone", "vpa") }.toMutableList()
        val total = b.found.find { it.key == "total" }
        val nums =
            rows
                .filter { Dates.all(it.text).isEmpty() }
                .flatMap { r ->
                    r.numbers
                        .filter { it.value.signum() > 0 && !it.percent && it.raw.count(Char::isDigit) < 10 }
                        .map { r to it }
                }
        val n = nums.filter { it.second.money }.maxByOrNull { it.second.value } ?: nums.maxByOrNull { it.second.value }
        val words = rows.firstNotNullOfOrNull { r ->
            if (r.low.contains("rupees") || r.low.contains("रुपये") || r.low.contains("रुपए"))
                Spoken.number(
                        r.low.substringAfter("rupees").substringAfter("रुपये").substringAfter("रुपए").ifBlank {
                            r.low.substringBefore("rupees")
                        }
                    )
                    ?.let { r to it }
            else null
        }
        // Figures and words saying the same is as good as it gets.
        if (n != null || words != null || total != null) {
            val spoken = words?.second
            val v =
                (if (spoken != null) n?.second?.others?.firstOrNull { it.compareTo(spoken) == 0 } else null)
                    ?: n?.second?.value
                    ?: total?.value?.toBigDecimalOrNull()
                    ?: words!!.second
            val agree = words != null && words.second.compareTo(v) == 0
            val at = n?.first ?: words?.first
            out +=
                Found(
                    "amount",
                    v.stripTrailingZeros().toPlainString(),
                    if (agree) 97 else if (words != null) 55 else minOf(80, n?.second?.sure ?: total?.sure ?: 60),
                    at?.page ?: 0,
                    n?.second?.box ?: at?.box,
                    n?.second?.raw.orEmpty(),
                    listOfNotNull(words?.second?.takeIf { !agree }?.stripTrailingZeros()?.toPlainString()) +
                        (n?.second?.others.orEmpty() + listOfNotNull(n?.second?.value))
                            .filter { it.compareTo(v) != 0 }
                            .map { it.stripTrailingZeros().toPlainString() },
                )
        }
        rows
            .firstNotNullOfOrNull { r -> GIVER.find(r.text)?.let { r to it.groupValues[1] } }
            ?.let { (r, t) ->
                out += Found("from", t.trim(' ', '.', ':', '_').take(80), minOf(74, r.sure), r.page, r.box, r.text)
            }
        rows
            .firstNotNullOfOrNull { r ->
                FOR.find(r.text)?.let { r to it.groupValues[1] }?.takeIf { it.second.count(Char::isLetter) >= 4 }
            }
            ?.let { (r, t) ->
                out += Found("note", t.trim(' ', '.', ':', '_').take(160), minOf(72, r.sure), r.page, r.box, r.text)
            }
        val low = rows.joinToString(" ") { it.low }
        val how =
            when {
                Regex("""\bupi\b|gpay|phonepe|paytm""").containsMatchIn(low) -> "UPI"
                Regex("""cheque|chq|चेक""").containsMatchIn(low) -> "CHEQUE"
                Regex("""neft|rtgs|imps|bank transfer""").containsMatchIn(low) -> "BANK"
                Regex("""\bcash\b|नकद|नक़द""").containsMatchIn(low) -> "CASH"
                else -> ""
            }
        if (how.isNotEmpty()) out += Found("method", how, 72)
        return out
    }

    private val TITLE =
        Regex("""^(mr|mrs|ms|dr|prof|er|adv|shri|smt|sri|km|श्री|श्रीमती|डॉ|सुश्री|कु)\.?\s""", RegexOption.IGNORE_CASE)
    private val WISH =
        listOf(
            "best wishes",
            "with best",
            "compliments",
            "congratulations",
            "happy",
            "blessings",
            "with love",
            "shagun",
            "wedding",
            "marriage",
            "शगुन",
            "शुभकामना",
            "आशीर्वाद",
            "सप्रेम",
            "भेंट",
            "विवाह",
            "बधाई",
            "शुभ",
        )

    /**
     * A gift envelope. Names on envelopes are handwritten and often hard to read, so nothing here ever counts as
     * certain without a look.
     */
    fun envelope(rows: List<Row>): List<Found> {
        val out = ArrayList<Found>()
        val nums = rows.flatMap { r ->
            r.numbers
                .filter {
                    it.value >= BigDecimal(10) &&
                        it.value <= BigDecimal(10_000_000) &&
                        !it.percent &&
                        it.raw.count(Char::isDigit) < 9
                }
                .map { r to it }
        }
        val n = nums.firstOrNull { it.second.money } ?: nums.maxByOrNull { x -> x.second.words.maxOf { it.h } }
        n?.let { (r, x) ->
            val round = x.value.toLong() % 10 == 1L || x.value.toLong() % 100 == 0L
            out +=
                Found(
                    "amount",
                    x.plain,
                    minOf(if (round) 84 else 70, x.sure),
                    r.page,
                    x.box,
                    x.raw,
                    x.others.map { it.stripTrailingZeros().toPlainString() },
                )
        }
        val text = rows.filter { r -> r.text.count(Char::isLetter) >= 3 && r.numbers.none { it.money } }
        val wish = text.filter { r -> WISH.any { it in r.low } }.toSet()
        val names = text - wish
        val from =
            text.withIndex().firstNotNullOfOrNull { (i, r) ->
                Regex("""(?:from|by|से|की ओर से)\s*[:\-]\s*(.{3,})""", RegexOption.IGNORE_CASE).find(r.text)?.let {
                    r to it.groupValues[1]
                }
                    ?: if (Regex("""(from|wishes|compliments)\s*[:\-]?$""").containsMatchIn(r.low.trim()))
                        text.getOrNull(i + 1)?.let { it to it.text }
                    else null
            }
        val person =
            from
                ?: names
                    .maxByOrNull { r ->
                        (if (TITLE.containsMatchIn(r.text.trim())) 40 else 0) +
                            (if (Regex("""family|parivar|परिवार|&|and\b|एवं|व\s""").containsMatchIn(r.low)) 25 else 0) +
                            r.height / 10
                    }
                    ?.let { it to it.text }
        person?.let { (r, t) ->
            out +=
                Found(
                    "person",
                    t.trim(' ', '.', ',', ':', '-', '_').take(80),
                    minOf(80, r.sure),
                    r.page,
                    r.box,
                    r.text,
                    names.filter { it !== r }.take(3).map { it.text.take(80) },
                )
        }
        names
            .filter { it !== person?.first }
            .lastOrNull { r -> r.text.trim().count { it == ' ' } <= 3 && r.numbers.isEmpty() }
            ?.let {
                out +=
                    Found(
                        "place",
                        it.text.trim(' ', '.', ',', ':', '-').take(60),
                        minOf(60, it.sure),
                        it.page,
                        it.box,
                        it.text,
                    )
            }
        wish.firstOrNull()?.let {
            out += Found("note", it.text.take(120), minOf(78, it.sure), it.page, it.box, it.text)
        }
        return out
    }

    private val PART =
        Regex(
            """(advance|booking|token|first|second|third|1st|2nd|3rd|final|balance|on the day|before the event|after the event|अग्रिम|पहली|दूसरी|अंतिम|शेष)""",
            RegexOption.IGNORE_CASE,
        )

    /** An offer or an agreement: with whom, how much altogether, and the parts in which it is to be paid. */
    fun agreement(rows: List<Row>, today: LocalDate): Bills.Result {
        val b = Bills.read(rows, today)
        val out = b.found.filter { it.key !in setOf("paid", "open") }.toMutableList()
        rows
            .firstNotNullOfOrNull { r ->
                if (Regex("""valid|वैध|मान्य""").containsMatchIn(r.low))
                    Dates.all(r.text).firstOrNull()?.let { r to it }
                else null
            }
            ?.let { (r, d) ->
                out += Found("valid", d.date.toString(), minOf(d.sure, r.sure + 8), r.page, r.box, d.raw)
            }
        val parts =
            rows
                .filter { r ->
                    PART.containsMatchIn(r.low) && r.numbers.any { it.value.signum() > 0 } && r.plain.size <= 14
                }
                .mapNotNull { r ->
                    val n =
                        r.numbers.lastOrNull {
                            !it.percent && it.value.signum() > 0 && (it.money || it.value >= BigDecimal(100))
                        }
                    val p = r.numbers.firstOrNull { it.percent }
                    if (n == null && p == null) null
                    else
                        Item(
                            r.plain.joinToString(" ") { it.t }.take(80),
                            p?.plain.orEmpty(),
                            if (p != null) "%" else "",
                            "",
                            n?.plain.orEmpty(),
                            minOf(70, r.sure),
                            r.page,
                            r.box,
                            false,
                            r.text,
                        )
                }
        if (out.none { it.key == "total" })
            rows
                .flatMap { r -> r.numbers.filter { it.money }.map { r to it } }
                .maxByOrNull { it.second.value }
                ?.let { (r, n) -> out += Found("total", n.plain, minOf(58, n.sure), r.page, n.box, n.raw) }
        return Bills.Result(out, b.items.ifEmpty { parts })
    }

    /**
     * Marriage papers: only what is printed clearly and matters for finding the paper again. Nothing about Mahr is
     * filled in for the user.
     */
    fun marriage(rows: List<Row>): List<Found> {
        val out = ArrayList<Found>()
        rows
            .firstNotNullOfOrNull { r -> Dates.all(r.text).firstOrNull()?.let { r to it } }
            ?.let { (r, d) ->
                out += Found("date", d.date.toString(), minOf(80, d.sure, r.sure + 8), r.page, r.box, d.raw)
            }
        rows
            .firstNotNullOfOrNull { r ->
                if (
                    Regex("""(reg|serial|certificate|क्रमांक|पंजीकरण).{0,12}(no|number|नं|संख्या)?""")
                        .containsMatchIn(r.low)
                )
                    Regex("""[a-z0-9/\-]*\d{2,}[a-z0-9/\-]*""").find(r.low)?.let { r to it.value.uppercase() }
                else null
            }
            ?.let { (r, v) -> out += Found("invoice", v, minOf(70, r.sure), r.page, r.box, r.text) }
        val m =
            rows
                .filter { Regex("""mahr|mehr|dower|महर""").containsMatchIn(it.low) }
                .firstNotNullOfOrNull { r ->
                    r.numbers.filter { it.value >= BigDecimal(51) }.maxByOrNull { it.value }?.let { r to it }
                }
        m?.let { (r, n) -> out += Found("mahr", n.plain, minOf(60, n.sure), r.page, n.box, n.raw) }
        return out
    }
}
