package com.wedledger.core.reading

import com.wedledger.core.model.ScanKind
import com.wedledger.core.model.latinDigits

/** Decides from its words what sort of document lies there. The user sees the guess and can change it. */
object Kinds {
    /** Words and how much they say. "2:upi ref" counts two points once, however often it appears. */
    private val SIGNS: Map<ScanKind, List<Pair<String, Int>>> =
        mapOf(
                ScanKind.UPI_SCREENSHOT to
                    "4:upi transaction id|4:upi ref|3:google pay|3:phonepe|3:paytm|3:bhim|3:gpay|3:paid to|3:payment successful|2:transaction successful|2:utr|2:upi|2:debited from|2:sent to|2:banking name|1:completed|2:money sent|3:भुगतान सफल|3:यूपीआई|2:को भुगतान",
                ScanKind.BANK_STATEMENT to
                    "5:statement of account|5:account statement|4:opening balance|4:closing balance|3:withdrawal|3:narration|2:value date|2:ifsc|2:chq|2:deposits|2:particulars balance|1:branch|4:खाता विवरण",
                ScanKind.JEWELLERY_BILL to
                    "4:huid|4:hallmark|3:jewellers|3:jeweller|3:jewels|3:gross wt|3:net wt|3:making|2:purity|2:22k|2:22ct|2:18k|2:916|2:gold|2:silver|2:diamond|2:7113|1:stone|3:ज्वेलर्स|3:सोना|3:चाँदी|3:हॉलमार्क|2:आभूषण",
                ScanKind.CATERING_BILL to
                    "4:catering|4:caterers|4:caterer|3:per plate|3:plates|3:thali|2:buffet|2:menu|2:live counter|2:starter|2:main course|2:pax|3:कैटरिंग|3:कैटरर्स|3:थाली|2:प्लेट",
                ScanKind.CLOTHING_BILL to
                    "3:saree|3:sarees|3:lehenga|3:sherwani|2:suit|2:suits|2:fabric|2:boutique|2:tailor|2:tailors|2:textile|2:textiles|2:garments|2:kurta|2:stitching|2:dupatta|2:fashion|3:साड़ी|3:लहंगा|3:शेरवानी|2:कपड़ा|2:सिलाई|2:वस्त्र",
                ScanKind.QUOTATION to
                    "5:quotation|4:estimate|4:quote|4:proforma|3:valid until|3:valid till|2:validity|3:rates valid|3:our price|3:package price|3:price holds|2:early booking|4:कोटेशन|4:अनुमानित|3:दरपत्रक",
                ScanKind.CONTRACT to
                    "4:agreement|3:terms and conditions|3:hereby|3:party of the|3:first party|3:second party|3:cancellation|2:witness|2:booking terms|2:force majeure|4:अनुबंध|4:करारनामा|3:शर्तें|2:पक्ष",
                ScanKind.PAYMENT_RECEIPT to
                    "4:received with thanks|4:sum of rupees|4:money receipt|3:payment receipt|3:received from|3:receipt no|3:receipt|2:received|2:towards|4:रसीद|3:प्राप्त हुए|3:प्राप्त किए|2:सधन्यवाद",
                ScanKind.INVITATION to
                    "5:request the pleasure|4:cordially invite|4:save the date|4:wedding of|3:rsvp|3:invite you|3:invitation|3:solemnised|2:auspicious|5:शुभ विवाह|4:निमंत्रण|4:आमंत्रित|3:सादर|3:मंगल|2:परिणय",
                ScanKind.NIKAHNAMA to
                    "6:nikahnama|6:nikah nama|3:qazi|3:kazi|3:wakeel|3:nikah|2:bride's father|2:groom's father|2:mehr|2:mahr|6:निकाहनामा|3:काज़ी|3:काजी|3:निकाह|2:वकील",
                ScanKind.MAHR_AGREEMENT to
                    "5:mahr agreement|4:deed of dower|4:dower|3:muajjal|3:muwajjal|3:mahr|3:mehr|2:prompt|2:deferred|4:महर|3:मुअज्जल|3:मुवज्जल",
                ScanKind.GIFT_ENVELOPE to
                    "4:with best compliments|4:best wishes from|4:shagun|3:best wishes|3:with love|3:blessings|3:congratulations|4:शगुन|4:शुभकामनाओं सहित|3:शुभकामनाएँ|3:आशीर्वाद|3:सप्रेम|3:भेंट",
                ScanKind.GUEST_LIST to
                    "5:guest list|4:list of guests|3:guests|4:कितने लोग|3:आने वालों|2:invitees|2:adults|2:rsvp status|5:मेहमान सूची|4:अतिथि सूची|3:मेहमान",
                ScanKind.GROCERY_LIST to
                    "4:saman list|4:grocery list|4:halwai list|3:halwai|3:ration|2:required|4:सामान की सूची|4:सामान सूची|4:सामान|3:हलवाई|3:राशन|3:सामग्री|2:सूची|2:पूजन",
                ScanKind.GROCERY_BILL to
                    "4:kirana|4:grocery|3:provision store|3:provision|3:general store|3:traders|2:wholesale|2:mandi|4:किराना|3:जनरल स्टोर|2:थोक|2:मंडी",
            )
            .mapValues { (_, s) -> s.split('|').map { it.substringAfter(':') to it.substringBefore(':').toInt() } }
    private val BILL =
        listOf(
            "invoice",
            "bill no",
            "tax invoice",
            "cash memo",
            "gstin",
            "grand total",
            "sub total",
            "subtotal",
            "cgst",
            "sgst",
            "igst",
            "hsn",
            "बिल",
            "कुल योग",
            "नकद मेमो",
        )

    class Guess(
        val kind: ScanKind,
        val sure: Int,
        /** How well the other kinds fit, best first. */
        val others: List<ScanKind> = emptyList(),
    )

    fun guess(rows: List<Row>, isGrocery: (String) -> Boolean = Topics::isGrocery): Guess {
        val all = " " + rows.joinToString(" \n ") { it.low }.replace(Regex("""[^\p{L}\p{M}\p{N}'\n]+"""), " ") + " "
        val points = HashMap<ScanKind, Int>()
        for ((k, l) in SIGNS) points[k] = l.sumOf { (w, p) ->
            if (
                " $w " in all ||
                    (w.length >= 7 &&
                        ' ' !in w &&
                        Regex("""\p{L}[\p{L}\p{M}]{5,}""").findAll(all).any { m ->
                            kotlin.math.abs(m.value.length - w.length) <= 1 && Names.distance(m.value, w) <= 1
                        })
            )
                p
            else 0
        }
        val bill = BILL.count { " $it " in all }
        val priced = rows.count { r -> r.plain.isNotEmpty() && r.numbers.any { it.value.signum() > 0 } }
        val food = rows.count { r -> r.plain.isNotEmpty() && isGrocery(r.plain.joinToString(" ") { it.t }) }
        fun add(k: ScanKind, n: Int) {
            points[k] = (points[k] ?: 0) + n
        }
        // Food with prices is a shop's bill, food with only quantities is a shopping list.
        if (food >= 2) {
            val sums = rows.count { r -> r.numbers.any { it.money } || r.bare.size >= 2 }
            if (bill > 0 || sums >= food / 2 + 1) add(ScanKind.GROCERY_BILL, 2 + minOf(food, 4))
            else add(ScanKind.GROCERY_LIST, 3 + minOf(food, 4))
        }
        // Names with a sum below them and no kilo or litre anywhere: somebody wrote down what was spent.
        val sum = rows.any { r ->
            Regex("""(^|\s)(total|कुल|जोड़|टोटल)""").containsMatchIn(r.low) && r.numbers.isNotEmpty()
        }
        val units = rows.count { r ->
            r.numbers.isNotEmpty() &&
                r.words.any { w -> Units.of(w.t.latinDigits().dropWhile { !it.isLetter() }) != null }
        }
        val spent =
            " खर्च " in all || " ख़र्च " in all || " kharch " in all || " kharcha " in all || " expenses " in all
        val other = listOf(ScanKind.QUOTATION, ScanKind.GUEST_LIST, ScanKind.CONTRACT).any { (points[it] ?: 0) >= 3 }
        if (bill == 0 && sum && units == 0 && priced >= 2 && !other && (food >= 2 || spent))
            add(ScanKind.HANDWRITTEN, if (spent) 12 else 6)
        if (bill > 0)
            for (k in
                listOf(
                    ScanKind.GROCERY_BILL,
                    ScanKind.CATERING_BILL,
                    ScanKind.JEWELLERY_BILL,
                    ScanKind.CLOTHING_BILL,
                )) if ((points[k] ?: 0) > 0) add(k, minOf(bill, 3))
        // Conditions on the back of a bill don't make it a contract, and a UPI address printed on it doesn't make it a
        // payment.
        if (bill >= 2) {
            points[ScanKind.CONTRACT] = (points[ScanKind.CONTRACT] ?: 0) / 2
            points[ScanKind.UPI_SCREENSHOT] = (points[ScanKind.UPI_SCREENSHOT] ?: 0) / 2
        }
        if ((points[ScanKind.MAHR_AGREEMENT] ?: 0) > 0 && (points[ScanKind.NIKAHNAMA] ?: 0) >= 5)
            points[ScanKind.MAHR_AGREEMENT] = 1
        val best =
            points.entries
                .filter { it.value > 0 }
                .sortedWith(compareByDescending<Map.Entry<ScanKind, Int>> { it.value }.thenBy { it.key.ordinal })
        val first = best.firstOrNull()
        val next = best.getOrNull(1)?.value ?: 0
        return if (first == null || first.value < 3)
            Guess(
                if (bill > 0) ScanKind.HANDWRITTEN
                else if (priced >= 1 && rows.size <= 25) ScanKind.HANDWRITTEN else ScanKind.OTHER,
                if (bill > 0) 55 else 35,
                best.map { it.key },
            )
        else
            Guess(
                first.key,
                (50 + (first.value - 3) * 6 + (first.value - next) * 5).coerceIn(50, 97),
                best.drop(1).map { it.key },
            )
    }
}

/**
 * Which part of the wedding a line is about, by its words: "200 thali" is catering, "DJ + dhol" is music. Only
 * suggestions, never taken from a person's name.
 */
object Topics {
    private val WORDS: Map<String, List<String>> =
        mapOf(
                "caterer" to
                    "catering caterer caterers thali thalis plate plates buffet menu khana bhojan dinner lunch breakfast nashta snacks starter starters biryani counter कैटरिंग कैटरर थाली प्लेट खाना भोजन नाश्ता बुफे",
                "groceries" to "kirana grocery ration sabzi vegetables provision किराना राशन सब्ज़ी सब्जी",
                "cooking" to "halwai cook cooks chef bawarchi khansama rasoiya हलवाई रसोइया बावर्ची",
                "serving" to "waiter waiters steward server bearer वेटर परोसने",
                "equipment" to "bartan utensils crockery cutlery bhagona kadhai बर्तन क्रॉकरी भगोना कड़ाही",
                "fuel" to "gas cylinder generator diesel lpg गैस सिलेंडर जनरेटर डीज़ल",
                "water" to "water bisleri ice disposable disposables पानी बर्फ डिस्पोज़ेबल",
                "treats" to "mithai sweets sweet laddu barfi cake dessert icecream juice drinks मिठाई लड्डू बर्फी केक",
                "venue" to
                    "venue hall lawn banquet marriage palace garden resort hotel tent shamiana hall rent लॉन बैंक्वेट मैरिज हॉल टेंट शामियाना",
                "decor" to
                    "decor decoration decorator flowers flower floral florist florals garland garlands gajra marigold mandap stage backdrop phool mala सजावट फूल माला गजरा गेंदा मंडप स्टेज",
                "music" to
                    "dj dhol band sound light lights lighting truss singer orchestra speaker baraat dhol ढोल बैंड साउंड लाइट डीजे गायक",
                "photo" to
                    "photo photos photographer photography video videography album drone shoot फोटो फ़ोटो फोटोग्राफर वीडियो एल्बम",
                "attire" to
                    "saree sarees lehenga sherwani suit suits dress kurta dupatta tailor stitching shoes juttis turban safa pagdi साड़ी लहंगा शेरवानी सूट कपड़े सिलाई साफा पगड़ी जूते",
                "jewellery" to
                    "gold silver ring rings necklace bangles jewellery jewels jeweller jewellers diamond mangalsutra सोना चाँदी अंगूठी हार चूड़ी मंगलसूत्र आभूषण",
                "beauty" to "makeup mehndi mehendi henna parlour salon hair beautician मेकअप मेहंदी पार्लर",
                "invites" to "invitation invitations card cards printing envelope print कार्ड निमंत्रण छपाई",
                "stay" to "room rooms hotel guesthouse lodge accommodation कमरा कमरे होटल धर्मशाला",
                "transport" to
                    "taxi car cab bus van tempo ghodi horse driver fuel petrol transport travels flight train ticket गाड़ी बस टैक्सी घोड़ी ड्राइवर पेट्रोल टिकट",
                "gifts" to "gift gifts hamper hampers return favour favours shagun उपहार भेंट गिफ्ट",
                "ceremony" to
                    "pandit pandits priest qazi granthi dakshina puja pooja samagri havan nikah पंडित काज़ी ग्रंथी दक्षिणा पूजा सामग्री हवन",
                "legal" to
                    "registration registrar affidavit notary certificate court पंजीकरण रजिस्ट्रार शपथ प्रमाणपत्र",
            )
            .mapValues { (_, w) -> w.split(' ').distinct() }
    private val FOOD =
        "atta aata maida besan suji rava chawal rice basmati dal daal chana rajma chole sugar cheeni chini gur namak salt haldi mirch mirchi dhaniya jeera zeera elaichi laung kaju badam kishmish pista oil tel ghee makhan butter paneer khoya mawa milk doodh dahi curd aloo potato pyaz pyaaz onion tamatar tomato adrak ginger lehsun garlic matar peas gobhi palak bhindi nimbu lemon tea chai coffee masala salt chicken mutton fish egg eggs anda sooji poha " +
            "आटा मैदा बेसन सूजी रवा चावल बासमती दाल चना राजमा छोले चीनी शक्कर गुड़ नमक हल्दी मिर्च धनिया जीरा इलायची लौंग काजू बादाम किशमिश पिस्ता तेल घी मक्खन पनीर खोया मावा दूध दही आलू प्याज प्याज़ टमाटर अदरक लहसुन मटर गोभी पालक भिंडी नींबू चाय कॉफी मसाला मुर्गा मटन मछली अंडा अंडे"
    private val food = FOOD.split(' ').toSet()
    private val foodSounds = food.filter { it.length >= 4 }.map(Names::sound).toSet()
    private val index: Map<String, String> = WORDS.entries.reversed().flatMap { (k, l) -> l.map { it to k } }.toMap()

    private fun words(t: String) = t.lowercase().split(Regex("""[^\p{L}\p{M}]+""")).filter { it.length >= 2 }

    fun isGrocery(t: String) = words(t).any { it in food || it.length >= 5 && Names.sound(it) in foodSounds }

    class Hint(val key: String, val word: String, val sure: Int)

    /** The key of a category of the catalogue, with the word that gave it away. */
    fun of(text: String): Hint? {
        val hits =
            words(text).mapNotNull { w ->
                index[w]?.let { it to w }
                    ?: if (w in food) "groceries" to w
                    else if (w.length >= 6)
                        index.entries
                            .firstOrNull { it.key.length >= 6 && Names.distance(it.key, w) <= 1 }
                            ?.let { it.value to w }
                    else null
            }
        val best = hits.groupBy { it.first }.maxByOrNull { it.value.size } ?: return null
        val rest = hits.size - best.value.size
        return Hint(best.key, best.value.first().second, (78 + 7 * (best.value.size - 1) - 9 * rest).coerceIn(40, 95))
    }
}
