package com.wedledger.core.reading

import com.wedledger.core.model.latinDigits
import java.math.BigDecimal
import java.time.LocalDate

/** What somebody said about an expense. Empty fields weren't mentioned; they are asked for and never assumed. */
data class Spoken(
    val amount: BigDecimal? = null,
    val method: String = "",
    val paid: Boolean = false,
    val category: String = "",
    val word: String = "",
    val date: LocalDate? = null,
    val title: String = "",
    val sure: Int = 0,
) {
    companion object {
        private val SMALL: Map<String, Int> =
            HashMap<String, Int>().apply {
                "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen"
                    .split(' ')
                    .forEachIndexed { i, w -> put(w, i) }
                "twenty thirty forty fifty sixty seventy eighty ninety".split(' ').forEachIndexed { i, w ->
                    put(w, (i + 2) * 10)
                }
                put("fourty", 40)
                """1 ek एक;2 do दो;3 teen tin तीन;4 char chaar चार;5 paanch panch पाँच पांच;6 chhe chhah che cheh छह छः छे छ;7 saat सात;8 aath आठ;9 nau नौ;10 das दस;11 gyarah gyara ग्यारह;12 barah bara बारह;13 terah tera तेरह;14 chaudah chauda चौदह;15 pandrah pandra पंद्रह पन्द्रह;16 solah sola सोलह;17 satrah satra सत्रह;18 atharah athara अठारह;19 unnis उन्नीस;20 bees bis बीस;21 ikkis इक्कीस;22 bais बाईस;23 teis तेईस;24 chaubis चौबीस;25 pachchis pachis pacchis पच्चीस;26 chhabbis छब्बीस;27 sattais सत्ताईस;28 atthais अट्ठाईस;29 untis उनतीस;30 tees tis तीस;31 ikattis इकतीस;32 battis बत्तीस;33 taintis तैंतीस;34 chauntis चौंतीस;35 paintis पैंतीस;36 chhattis छत्तीस;37 saintis सैंतीस;38 adtis अड़तीस;39 untalis उनतालीस;40 chalis chaalis चालीस;41 iktalis इकतालीस;42 bayalis बयालीस;43 taintalis तैंतालीस;44 chavalis चवालीस;45 paintalis पैंतालीस;46 chhiyalis छियालीस;47 saintalis सैंतालीस;48 adtalis अड़तालीस;49 unchas उनचास;50 pachas pachaas पचास;51 ikyavan इक्यावन;52 bavan बावन;53 tirpan तिरपन;54 chauvan चौवन;55 pachpan पचपन;56 chhappan छप्पन;57 sattavan सत्तावन;58 atthavan अट्ठावन;59 unsath उनसठ;60 saath sath साठ;61 iksath इकसठ;62 basath बासठ;63 tirsath तिरसठ;64 chausath चौंसठ;65 painsath पैंसठ;66 chhiyasath छियासठ;67 sadsath सड़सठ;68 adsath अड़सठ;69 unhattar उनहत्तर;70 sattar सत्तर;71 ikhattar इकहत्तर;72 bahattar बहत्तर;73 tihattar तिहत्तर;74 chauhattar चौहत्तर;75 pachhattar पचहत्तर;76 chhihattar छिहत्तर;77 satattar सतहत्तर;78 athattar अठहत्तर;79 unasi उन्यासी;80 assi अस्सी;81 ikyasi इक्यासी;82 bayasi बयासी;83 tirasi तिरासी;84 chaurasi चौरासी;85 pachasi पचासी;86 chhiyasi छियासी;87 sattasi सत्तासी;88 atthasi अट्ठासी;89 navasi नवासी;90 nabbe नब्बे;91 ikyanve इक्यानवे;92 banve बानवे;93 tiranve तिरानवे;94 chauranve चौरानवे;95 pachanve पचानवे;96 chhiyanve छियानवे;97 sattanve सत्तानवे;98 atthanve अट्ठानवे;99 ninyanve निन्यानवे"""
                    .split(';')
                    .forEach { x ->
                        val p = x.trim().split(' ')
                        p.drop(1).forEach { put(it, p[0].toInt()) }
                    }
            }
        private val SCALE =
            mapOf(
                "hundred" to 100,
                "sau" to 100,
                "सौ" to 100,
                "so" to 100,
                "thousand" to 1_000,
                "hazar" to 1_000,
                "hazaar" to 1_000,
                "hajar" to 1_000,
                "hajaar" to 1_000,
                "k" to 1_000,
                "हज़ार" to 1_000,
                "हजार" to 1_000,
                "lakh" to 100_000,
                "lakhs" to 100_000,
                "lac" to 100_000,
                "lacs" to 100_000,
                "laakh" to 100_000,
                "लाख" to 100_000,
                "crore" to 10_000_000,
                "crores" to 10_000_000,
                "karod" to 10_000_000,
                "cr" to 10_000_000,
                "करोड़" to 10_000_000,
                "करोड" to 10_000_000,
            )
        /**
         * Parts that change the number behind them: sawa do lakh is 2.25 lakh, paune do is 1.75, saadhe teen is 3.5.
         */
        private val PART =
            mapOf(
                "sawa" to "0.25",
                "sava" to "0.25",
                "savaa" to "0.25",
                "सवा" to "0.25",
                "saadhe" to "0.5",
                "sadhe" to "0.5",
                "sade" to "0.5",
                "साढ़े" to "0.5",
                "साढे" to "0.5",
                "paune" to "-0.25",
                "pone" to "-0.25",
                "पौने" to "-0.25",
            )
        private val FIXED =
            mapOf(
                "dedh" to "1.5",
                "deadh" to "1.5",
                "derh" to "1.5",
                "डेढ़" to "1.5",
                "डेढ" to "1.5",
                "dhai" to "2.5",
                "dhaai" to "2.5",
                "adhai" to "2.5",
                "ढाई" to "2.5",
                "अढ़ाई" to "2.5",
                "half" to "0.5",
                "aadha" to "0.5",
                "आधा" to "0.5",
            )

        fun scale(w: String): BigDecimal? =
            w.lowercase().trim('.', ',').let {
                if (it == "k" || it == "so" || it == "cr") null else SCALE[it]?.takeIf { v -> v > 100 }?.toBigDecimal()
            }

        /**
         * The number a run of words stands for, or null. Every word of [text] up to the first that isn't part of a
         * number is used.
         */
        fun number(text: String): BigDecimal? = run(words(text), 0)?.first

        /**
         * The longest number written in words, however many other words stand around it. Figures don't count. A word
         * with one wrong letter is still understood, because the result only confirms what stands there in figures.
         */
        fun inWords(text: String): BigDecimal? {
            val w = words(text.latinDigits().replace(Regex("""\d[\d,.:/\-]*"""), " | ")).map(::known)
            var best: Pair<BigDecimal, Int>? = null
            var i = 0
            while (i < w.size) {
                val n = run(w, i)
                if (n != null && n.second > (best?.second ?: 0)) best = n
                i += n?.second ?: 1
            }
            return best?.takeIf { it.second >= 2 }?.first
        }

        private fun known(x: String): String {
            if (x.length < 4 || x in SMALL || x in SCALE || x in FIXED || x in PART) return x
            val near = (SMALL.keys + SCALE.keys).filter { it.length >= 4 && Names.distance(it, x) <= 1 }
            return if (near.map { SMALL[it] ?: SCALE[it] }.distinct().size == 1) near.first() else x
        }

        private fun words(t: String) =
            t.lowercase()
                .latinDigits()
                .replace("ड़", "ड़")
                .replace("ढ़", "ढ़")
                .replace("ज़", "ज़")
                .replace(Regex("""(\d)[,](?=\d)"""), "$1")
                .replace(Regex("""(\d)\s*([a-z\u0900-\u097f])"""), "$1 $2")
                .replace('₹', ' ')
                .split(Regex("""[\s\-]+"""))
                .map { it.trim('.', ',', '!', '?', ':', ';', '"', '\'', '(', ')') }
                .filter { it.isNotEmpty() }

        /** The value and how many words it took. */
        private fun run(w: List<String>, from: Int): Pair<BigDecimal, Int>? {
            var sum = BigDecimal.ZERO
            var cur: BigDecimal? = null
            var part: BigDecimal? = null
            var i = from
            var any = false
            var lastScale = Int.MAX_VALUE
            loop@ while (i < w.size) {
                val x = w[i]
                val d = x.toBigDecimalOrNull()
                val s = SMALL[x]
                val k = SCALE[x]?.takeIf { x != "so" && x != "cr" || cur != null }
                when {
                    d != null -> {
                        if (
                            cur != null &&
                                !(cur!! >= BigDecimal(100) &&
                                    cur!!.toBigInteger().mod(100.toBigInteger()).signum() == 0 &&
                                    d < BigDecimal(100))
                        )
                            break@loop
                        cur = (cur ?: BigDecimal.ZERO) + d
                    }
                    x in FIXED -> {
                        if (cur != null) break@loop
                        cur = BigDecimal(FIXED.getValue(x))
                    }
                    x in PART -> {
                        if (cur != null && cur!!.signum() != 0) break@loop
                        part = BigDecimal(PART.getValue(x))
                    }
                    s != null -> {
                        val c = cur
                        if (c != null) {
                            val tens = c.toBigInteger().mod(100.toBigInteger()).toInt()
                            if (!(tens == 0 && c >= BigDecimal(100) || tens in 20..90 && tens % 10 == 0 && s in 1..9))
                                break@loop
                        }
                        cur = (cur ?: BigDecimal.ZERO) + s.toBigDecimal()
                    }
                    k == 100 -> {
                        val base = (cur ?: BigDecimal.ONE) + (part ?: BigDecimal.ZERO)
                        part = null
                        cur = base * BigDecimal(100)
                    }
                    k != null -> {
                        if (k >= lastScale && sum.signum() != 0) break@loop
                        val base = (cur ?: BigDecimal.ONE) + (part ?: BigDecimal.ZERO)
                        part = null
                        sum += base * k.toBigDecimal()
                        cur = null
                        lastScale = k
                    }
                    x == "and" || x == "aur" || x == "और" -> {
                        if (
                            !any ||
                                i + 1 >= w.size ||
                                w[i + 1].let { n ->
                                    n.toBigDecimalOrNull() == null && n !in SMALL && n !in FIXED && n !in PART
                                } ||
                                (w[i + 1] in SMALL && cur == null && sum.signum() == 0)
                        )
                            break@loop
                        i++
                        continue@loop
                    }
                    else -> break@loop
                }
                any = true
                i++
            }
            if (!any) return null
            part?.let { p -> if (cur != null) cur = cur!! + p else return null }
            val v = sum + (cur ?: BigDecimal.ZERO)
            return if (v.signum() <= 0) null else v to i - from
        }

        private val HOW =
            listOf(
                    "UPI" to "upi gpay googlepay phonepe paytm bhim यूपीआई पेटीएम फोनपे",
                    "CASH" to "cash nakad nagad naqad कैश नकद नक़द नगद",
                    "CARD" to "card credit debit कार्ड",
                    "CHEQUE" to "cheque check chek चेक",
                    "BANK" to "bank neft rtgs imps transfer बैंक",
                )
                .flatMap { (k, l) -> l.split(' ').map { it to k } }
                .toMap()
        private val GAVE =
            "paid pay gave given spent diya diye di de dee kharch kharcha chukaya chuka bheja bheje दिया दिए दिये दी खर्च ख़र्च चुकाया चुकाए भेजा भेजे"
                .split(' ')
                .toSet()
        private val LATER = "baki baaki due later udhaar udhar unpaid बाकी बाक़ी उधार बकाया".split(' ').toSet()
        private val FILL =
            "ko ka ki ke se me mein ne hai hain tha the thi ho gaya gaye rupee rupees rupaye rupay rupya rupaiya rs inr for to of by in on at a an the with from और को का की के से में ने है हैं था थे थी हो गया गए रुपये रुपए रुपया रु पर liye लिए wale wala वाले वाला aaj today kal yesterday आज कल parso परसों"
                .split(' ')
                .toSet()

        /** "Halwai ko 15 hazar cash diya", "Paid 4,500 UPI for flower garlands", "फूल वाले को ढाई हज़ार नकद दिए". */
        fun parse(text: String, today: LocalDate): Spoken {
            val w = words(text)
            if (w.isEmpty()) return Spoken()
            val found = ArrayList<Triple<BigDecimal, Int, Int>>()
            var i = 0
            while (i < w.size) {
                val r = run(w, i)
                if (r != null) {
                    found += Triple(r.first, i, r.second)
                    i += r.second
                } else i++
            }
            // A count like "200 thali" isn't the amount. Money comes with a scale, a word for money, or is simply the
            // largest number.
            fun isMoney(t: Triple<BigDecimal, Int, Int>) =
                w.subList(t.second, t.second + t.third).any { it in SCALE } ||
                    w.getOrNull(t.second + t.third)?.let {
                        it.startsWith("rup") || it == "rs" || it.startsWith("रु")
                    } == true ||
                    w.getOrNull(t.second - 1)?.let { it == "rs" || it == "inr" || it == "₹" } == true
            val money = found.filter(::isMoney).maxByOrNull { it.first } ?: found.maxByOrNull { it.first }
            val how = w.firstNotNullOfOrNull { HOW[it] }.orEmpty()
            val hint =
                Topics.of(
                    w.filterIndexed { k, x ->
                            x !in HOW && (money == null || k !in money.second until money.second + money.third)
                        }
                        .joinToString(" ")
                )
            val day =
                if (w.any { it == "kal" || it == "yesterday" || it == "कल" }) today.minusDays(1)
                else if (w.any { it == "parso" || it == "parson" || it == "परसों" }) today.minusDays(2)
                else if (w.any { it == "aaj" || it == "today" || it == "आज" }) today
                else Dates.all(text).firstOrNull()?.date
            val rest = w.filterIndexed { k, x ->
                (money == null || k !in money.second until money.second + money.third) &&
                    x !in HOW &&
                    x !in GAVE &&
                    x !in LATER &&
                    x !in FILL
            }
            val paid = w.any { it in GAVE } && w.none { it in LATER }
            val sure =
                (if (money == null) 0 else if (found.size == 1) 60 else 45) +
                    (if (hint != null) 14 else 0) +
                    (if (how.isNotEmpty()) 12 else 0) +
                    (if (rest.isNotEmpty()) 8 else 0)
            return Spoken(
                money?.first,
                how,
                paid,
                hint?.key.orEmpty(),
                hint?.word.orEmpty(),
                day,
                rest.joinToString(" ").replaceFirstChar(Char::uppercase).take(80),
                minOf(sure, 94),
            )
        }
    }
}
