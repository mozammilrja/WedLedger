package com.wedledger.core.reading

import com.wedledger.core.model.latinDigits
import java.time.LocalDate

/**
 * Dates as they are written on Indian bills: day before month, in figures or with the month's name in English or Hindi.
 */
object Dates {
    class Hit(
        val date: LocalDate,
        val sure: Int,
        val raw: String,
        val start: Int,
        /** The same figures the American way, when that is possible too. */
        val other: LocalDate? = null,
    )

    private val MONTHS =
        listOf(
                "jan january जनवरी जन",
                "feb february फरवरी फ़रवरी फर",
                "mar march मार्च",
                "apr april अप्रैल",
                "may मई",
                "jun june जून",
                "jul july जुलाई",
                "aug august अगस्त",
                "sep sept september सितंबर सितम्बर सित",
                "oct october अक्टूबर अक्तूबर अक्तू",
                "nov november नवंबर नवम्बर नव",
                "dec december दिसंबर दिसम्बर दिस",
            )
            .flatMapIndexed { i, l -> l.split(' ').map { it to i + 1 } }
            .toMap()
    private const val NAME = """[A-Za-z]{3,9}|[\u0900-\u097F]{2,10}"""
    internal val IN_TEXT =
        Regex(
            """(?<!\d)(\d{1,2})\s?[/.\-]\s?(\d{1,2})\s?[/.\-]\s?(\d{4}|\d{2})(?!\d)|(?<!\d)(\d{1,2})[/.:\-](\d{1,2})[/.:\-](20\d\d)(?!\d)"""
        )
    private val ISO = Regex("""(?<!\d)(20\d\d)-(\d\d)-(\d\d)(?!\d)""")
    private val DAY_FIRST =
        Regex("""(?<!\d)(\d{1,2})(?:st|nd|rd|th)?[\s\-./,]{0,2}($NAME)\.?[\s\-./,']{0,3}(20\d\d|\d\d)(?!\d)""")
    private val MONTH_FIRST = Regex("""($NAME)\.?\s?(\d{1,2})(?:st|nd|rd|th)?,?\s(20\d\d)(?!\d)""")

    fun month(name: String): Int? =
        MONTHS[name.lowercase()]
            ?: if (name.length >= 4)
                MONTHS.entries
                    .firstOrNull { it.key.length >= 4 && Names.distance(it.key, name.lowercase()) <= 1 }
                    ?.value
            else null

    private fun year(t: String) = t.toInt().let { if (it < 100) 2000 + it else it }

    private fun date(y: Int, m: Int, d: Int): LocalDate? =
        if (y in 2000..2099) runCatching { LocalDate.of(y, m, d) }.getOrNull() else null

    fun all(text: String): List<Hit> {
        val s =
            text
                .latinDigits()
                .replace('|', '/')
                .replace(Regex("""(?<=[\d/.\-])[OoQ](?=[\d/.\-]|$)"""), "0")
                .replace(Regex("""(?<=[\d/.\-])[lI](?=[\d/.\-]|$)"""), "1")
        val out = ArrayList<Hit>()
        for (m in ISO.findAll(s)) date(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
            ?.let { out += Hit(it, 96, m.value, m.range.first) }
        for (m in IN_TEXT.findAll(s)) {
            val (a0, b0, c0, a1, b1, c1) = m.destructured
            val a = a0.ifEmpty { a1 }
            val b = b0.ifEmpty { b1 }
            val c = c0.ifEmpty { c1 }
            val y = year(c)
            val d = date(y, b.toInt(), a.toInt())
            val o = date(y, a.toInt(), b.toInt())
            if (d != null) out += Hit(d, 93, m.value, m.range.first, o?.takeIf { it != d })
            else if (o != null) out += Hit(o, 68, m.value, m.range.first)
        }
        for (m in DAY_FIRST.findAll(s)) month(m.groupValues[2])?.let { n ->
            date(year(m.groupValues[3]), n, m.groupValues[1].toInt())?.let {
                out += Hit(it, 96, m.value, m.range.first)
            }
        }
        for (m in MONTH_FIRST.findAll(s)) month(m.groupValues[1])?.let { n ->
            date(m.groupValues[3].toInt(), n, m.groupValues[2].toInt())?.let {
                out += Hit(it, 95, m.value, m.range.first)
            }
        }
        return out.distinctBy { it.start }.sortedBy { it.start }
    }

    private val CLOCK = Regex("""(?<!\d)([01]?\d|2[0-3])[:.]([0-5]\d)(?::[0-5]\d)?\s*([AaPp])?\.?[Mm]?""")

    fun time(text: String): java.time.LocalTime? =
        CLOCK.find(text.latinDigits())?.let { m ->
            val h = m.groupValues[1].toInt()
            val p = m.groupValues[3].lowercase()
            java.time.LocalTime.of(
                if (p == "p" && h < 12) h + 12 else if (p == "a" && h == 12) 0 else h,
                m.groupValues[2].toInt(),
            )
        }
}

/**
 * The 15 characters every registered business prints on its bills. The last one is a checksum, so a misread character
 * is noticed and often put right.
 */
object Gstin {
    private const val ALL = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private val SHAPE = Regex("""[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]""")
    private val DIGIT =
        mapOf(
            'O' to '0',
            'D' to '0',
            'Q' to '0',
            'I' to '1',
            'L' to '1',
            'Z' to '2',
            'S' to '5',
            'B' to '8',
            'G' to '6',
            'T' to '7',
            'A' to '4',
        )
    private val LETTER =
        mapOf('0' to 'O', '1' to 'I', '2' to 'Z', '5' to 'S', '8' to 'B', '6' to 'G', '4' to 'A', '7' to 'T')
    private const val KINDS = "dd" + "lllll" + "dddd" + "l" + "xZx"

    fun check(first14: String): Char {
        var sum = 0
        first14.forEachIndexed { i, c ->
            val p = ALL.indexOf(c) * if (i % 2 == 0) 1 else 2
            sum += p / 36 + p % 36
        }
        return ALL[(36 - sum % 36) % 36]
    }

    fun isValid(t: String) = SHAPE.matches(t) && t.substring(0, 2).toInt() in STATES && check(t.dropLast(1)) == t.last()

    /** Looks for a number of this shape. The result is certain only when the checksum holds. */
    fun find(text: String): Pair<String, Int>? {
        val s =
            text
                .uppercase()
                .map {
                    if (it.isLetterOrDigit() && it.code < 128) it
                    else if (it.isWhitespace() || it in ":.-/") ' ' else ' '
                }
                .joinToString("")
        val tight = s.split(Regex(" +")).filter { it.isNotEmpty() }
        var best: Pair<String, Int>? = null
        for (i in tight.indices) for (n in 1..3) {
            val c = tight.subList(i, minOf(tight.size, i + n)).joinToString("")
            if (c.length < 15 || c.length > 22) continue
            for (from in 0..c.length - 15) {
                val r = c.substring(from, from + 15)
                var changed = 0
                val f =
                    r.mapIndexed { k, ch ->
                            when (KINDS[k]) {
                                'd' -> if (ch.isDigit()) ch else DIGIT[ch]?.also { changed++ } ?: '?'
                                'l' -> if (ch.isLetter()) ch else LETTER[ch]?.also { changed++ } ?: '?'
                                'Z' ->
                                    if (ch == 'Z') ch else if (ch == '2' || ch == '7') 'Z'.also { changed++ } else '?'
                                else -> ch
                            }
                        }
                        .joinToString("")
                if ('?' in f || !SHAPE.matches(f)) continue
                val sure =
                    if (isValid(f)) 98 - changed
                    else {
                        val last = f.last()
                        val fix = (LETTER[last] ?: DIGIT[last])?.let { f.dropLast(1) + it }
                        if (fix != null && isValid(fix)) {
                            if ((best?.second ?: 0) < 94) best = fix to 94
                            continue
                        }
                        val one = oneAway(f)
                        if (one != null) {
                            if ((best?.second ?: 0) < 70) best = one to 70
                            continue
                        } else 45 - 5 * changed
                    }
                if (sure > (best?.second ?: 0)) best = f to sure
            }
        }
        return best
    }

    private val TWINS = listOf("OQDC0", "ILT1", "S5", "B8", "Z2", "G6")

    /**
     * The one number that differs from [t] in a single, easily confused sign and has the right checksum. With two such
     * numbers nobody can tell, so there is none. By chance one in 36 fits, so it is only a proposal.
     */
    private fun oneAway(t: String): String? {
        val hits = LinkedHashSet<String>()
        for (i in t.indices) for (set in TWINS) if (t[i] in set)
            for (c in set) if (c != t[i]) t.replaceRange(i, i + 1, c.toString()).let { if (isValid(it)) hits += it }
        return hits.singleOrNull()
    }

    /** The state whose code a number begins with. */
    fun state(gstin: String): Pair<String, String>? = gstin.take(2).toIntOrNull()?.let { STATES[it] }

    val STATES: Map<Int, Pair<String, String>> =
        """1 Jammu & Kashmir|जम्मू-कश्मीर;2 Himachal Pradesh|हिमाचल प्रदेश;3 Punjab|पंजाब;4 Chandigarh|चंडीगढ़;5 Uttarakhand|उत्तराखंड;6 Haryana|हरियाणा;7 Delhi|दिल्ली;8 Rajasthan|राजस्थान;9 Uttar Pradesh|उत्तर प्रदेश;10 Bihar|बिहार;11 Sikkim|सिक्किम;12 Arunachal Pradesh|अरुणाचल प्रदेश;13 Nagaland|नागालैंड;14 Manipur|मणिपुर;15 Mizoram|मिज़ोरम;16 Tripura|त्रिपुरा;17 Meghalaya|मेघालय;18 Assam|असम;19 West Bengal|पश्चिम बंगाल;20 Jharkhand|झारखंड;21 Odisha|ओडिशा;22 Chhattisgarh|छत्तीसगढ़;23 Madhya Pradesh|मध्य प्रदेश;24 Gujarat|गुजरात;25 Daman & Diu|दमन व दीव;26 Dadra & Nagar Haveli and Daman & Diu|दादरा व नगर हवेली और दमन व दीव;27 Maharashtra|महाराष्ट्र;28 Andhra Pradesh (old)|आंध्र प्रदेश (पुराना);29 Karnataka|कर्नाटक;30 Goa|गोवा;31 Lakshadweep|लक्षद्वीप;32 Kerala|केरल;33 Tamil Nadu|तमिलनाडु;34 Puducherry|पुडुचेरी;35 Andaman & Nicobar|अंडमान व निकोबार;36 Telangana|तेलंगाना;37 Andhra Pradesh|आंध्र प्रदेश;38 Ladakh|लद्दाख;97 Other territory|अन्य क्षेत्र"""
            .split(';')
            .associate { x ->
                val n = x.substringBefore(' ').toInt()
                n to x.substringAfter(' ').split('|').let { it[0] to it[1] }
            }
}

/** Compares names across spellings and across the two scripts, so "Cheeni" finds "चीनी". */
object Names {
    fun distance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty() || b.isEmpty()) return maxOf(a.length, b.length)
        var p = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val c = IntArray(b.length + 1)
            c[0] = i
            for (j in 1..b.length) c[j] = minOf(c[j - 1] + 1, p[j] + 1, p[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            p = c
        }
        return p[b.length]
    }

    /** The same for sounds, where e and i, or o and u, are nearly the same: Elaichi and इलायची. */
    private fun apart(a: String, b: String): Double {
        var p = DoubleArray(b.length + 1) { it.toDouble() }
        for (i in 1..a.length) {
            val c = DoubleArray(b.length + 1)
            c[0] = i.toDouble()
            for (j in 1..b.length) {
                val x = a[i - 1]
                val y = b[j - 1]
                val s =
                    if (x == y) 0.0
                    else if (x in "ei" && y in "ei" || x in "ou" && y in "ou") 0.4
                    else if (x in "aeiou" && y in "aeiou") 0.8 else 1.0
                c[j] = minOf(c[j - 1] + 1, p[j] + 1, p[j - 1] + s)
            }
            p = c
        }
        return p[b.length]
    }

    private fun same(a: String, b: String): Double =
        if (a == b) 1.0 else if (a.isEmpty() || b.isEmpty()) 0.0 else 1 - apart(a, b) / maxOf(a.length, b.length)

    /** From 0 (nothing in common) to 1 (the same). */
    fun alike(a: String, b: String): Double =
        if (a.isEmpty() && b.isEmpty()) 1.0 else 1 - distance(a, b).toDouble() / maxOf(a.length, b.length)

    fun near(a: String, b: String, least: Double) =
        a == b ||
            kotlin.math.abs(a.length - b.length) <= maxOf(a.length, b.length) * (1 - least) + 1 && alike(a, b) >= least

    private val VOWEL =
        mapOf(
            'अ' to "a",
            'आ' to "a",
            'इ' to "i",
            'ई' to "i",
            'उ' to "u",
            'ऊ' to "u",
            'ऋ' to "ri",
            'ए' to "e",
            'ऐ' to "e",
            'ओ' to "o",
            'औ' to "o",
            'ऑ' to "o",
        )
    private val SIGN =
        mapOf(
            'ा' to "a",
            'ि' to "i",
            'ी' to "i",
            'ु' to "u",
            'ू' to "u",
            'ृ' to "ri",
            'े' to "e",
            'ै' to "e",
            'ो' to "o",
            'ौ' to "o",
            'ॉ' to "o",
        )
    private val CONSONANT =
        "क:k ख:k ग:g घ:g ङ:n च:c छ:c ज:j झ:j ञ:n ट:t ठ:t ड:d ढ:d ण:n त:t थ:t द:d ध:d न:n प:p फ:f ब:b भ:b म:m य:y र:r ल:l व:v श:s ष:s स:s ह:h ळ:l"
            .split(' ')
            .associate { it[0] to it.substring(2) }

    /** How a word sounds, in few letters: the same for "Dhaniya", "dhania" and "धनिया". */
    fun sound(word: String): String {
        val s =
            word
                .lowercase()
                .latinDigits()
                .replace("\u093c", "")
                .replace("क़", "क")
                .replace("ख़", "ख")
                .replace("ग़", "ग")
                .replace("ज़", "ज")
                .replace("ड़", "र")
                .replace("ढ़", "र")
                .replace("फ़", "फ")
                .replace("य़", "य")
        val b = StringBuilder()
        var i = 0
        if (s.any { it in 'ऀ'..'ॿ' }) {
            while (i < s.length) {
                val c = s[i]
                val k = CONSONANT[c]
                if (k != null) {
                    b.append(k)
                    val n = s.getOrNull(i + 1)
                    if (n != null && n in SIGN) {
                        b.append(SIGN[n])
                        i++
                    } else if (n == '्') i++ else if (n != null && n in CONSONANT || n == 'ं' || n == 'ँ') b.append('a')
                } else if (c in VOWEL) b.append(VOWEL[c])
                else if (c == 'ं' || c == 'ँ') b.append('n') else if (c.isLetterOrDigit() && c.code < 128) b.append(c)
                i++
            }
        } else b.append(s.filter { it.isLetterOrDigit() })
        var r = b.toString().replace(Regex("""aya?(?=[^aeiouy])"""), "e")
        for ((x, y) in
            listOf(
                "chh" to "c",
                "ch" to "c",
                "sh" to "s",
                "ph" to "f",
                "kh" to "k",
                "gh" to "g",
                "th" to "t",
                "dh" to "d",
                "bh" to "b",
                "jh" to "j",
                "rh" to "r",
                "ck" to "k",
                "ee" to "i",
                "ea" to "i",
                "oo" to "u",
                "ou" to "o",
                "au" to "o",
                "ai" to "e",
                "aa" to "a",
                "w" to "v",
                "z" to "j",
                "x" to "ks",
                "q" to "k",
                "mb" to "nb",
            )) r = r.replace(x, y)
        r = r.replace(Regex("""([aeiou])y([aeiou])"""), "$1$2").replace(Regex("""iy|ia"""), "ia")
        return buildString { for (c in r) if (isEmpty() || last() != c) append(c) }.trimEnd('a').ifEmpty { r }
    }

    private fun parts(t: String) =
        t.split(Regex("""[^\p{L}\p{M}\p{N}]+""")).filter { it.length > 1 || it.any(Char::isDigit) }

    /** How well two names fit each other, 0..100: by sound, word by word, and not by the order of the words. */
    fun match(a: String, b: String): Int {
        val x = parts(a).map(::sound).filter { it.isNotEmpty() }
        val y = parts(b).map(::sound).filter { it.isNotEmpty() }
        if (x.isEmpty() || y.isEmpty()) return 0
        val (s, l) = if (x.sumOf { it.length } <= y.sumOf { it.length }) x to y else y to x
        val whole = same(x.joinToString(""), y.joinToString(""))
        var got = 0.0
        var all = 0.0
        for (w in s) {
            val best = l.maxOf { same(w, it) }
            got += w.length * if (best < 0.6) 0.0 else best
            all += w.length
        }
        val part = got / all
        val cover = s.sumOf { it.length }.toDouble() / l.sumOf { it.length }
        return (maxOf(whole, part * (0.72 + 0.28 * cover)) * 100).toInt()
    }
}
