package com.wedledger.core.data

import com.wedledger.core.model.Category
import com.wedledger.core.model.Dimension
import com.wedledger.core.model.GroceryGroup
import com.wedledger.core.model.GroceryItem
import com.wedledger.core.model.Nature

/**
 * What a new wedding starts with. Names only: no prices, no amounts and no package sizes, because those differ from
 * place to place. Everything can be renamed or removed.
 */
object Catalogue {
    private data class C(
        val key: String,
        val icon: String,
        val en: String,
        val hi: String,
        val parent: String? = null,
        val nature: Nature = Nature.OPERATIONAL,
    )

    private val CATEGORIES =
        listOf(
            C("venue", "location_city", "Venue", "वेन्यू"),
            C("catering", "restaurant", "Catering", "कैटरिंग"),
            C("decor", "local_florist", "Decoration", "सजावट"),
            C("jewellery", "diamond", "Jewellery", "आभूषण"),
            C("attire", "checkroom", "Clothing & attire", "वस्त्र व परिधान"),
            C("beauty", "face", "Makeup & grooming", "मेकअप व ग्रूमिंग"),
            C("photo", "photo_camera", "Photography", "फ़ोटोग्राफ़ी"),
            C("music", "music_note", "Music & lighting", "संगीत व लाइटिंग"),
            C("invites", "mail", "Invitations", "निमंत्रण"),
            C("stay", "hotel", "Accommodation", "ठहरने की व्यवस्था"),
            C("transport", "directions_car", "Transport", "परिवहन"),
            C("gifts", "redeem", "Gifts & return gifts", "उपहार व रिटर्न गिफ़्ट"),
            C("ceremony", "celebration", "Ceremony arrangements", "रस्मों की व्यवस्था"),
            C("legal", "gavel", "Documents & registration", "दस्तावेज़ व पंजीकरण"),
            C("household", "home", "Household purchases", "गृहस्थी का सामान"),
            C("damage", "report_problem", "Damage & penalties", "नुकसान व जुर्माना"),
            C("other", "category", "Other", "अन्य"),
            C("donation", "volunteer_activism", "Donations & charity", "दान व चैरिटी", nature = Nature.DONATION),
            C("groceries", "shopping_basket", "Groceries", "किराना व राशन", "catering"),
            C("caterer", "restaurant", "Full-service caterer", "कैटरर", "catering"),
            C("cooking", "soup_kitchen", "Cooking labour", "रसोई मज़दूरी", "catering"),
            C("serving", "groups", "Serving staff", "परोसने वाले", "catering"),
            C("equipment", "kitchen", "Equipment rental", "बर्तन व उपकरण किराया", "catering"),
            C("fuel", "propane_tank", "Fuel & electricity", "ईंधन व बिजली", "catering"),
            C("water", "water_drop", "Water & disposables", "पानी व डिस्पोज़ेबल", "catering"),
            C("treats", "cake", "Sweets & beverages", "मिठाई व पेय", "catering"),
            C("kitchen_other", "local_shipping", "Kitchen transport & other", "रसोई परिवहन व अन्य", "catering"),
        )

    /**
     * Ids are made from the wedding and the key, so every place in the app finds "groceries" again even after it was
     * renamed.
     */
    fun categoryId(weddingId: String, key: String) = "$weddingId:$key"

    fun categories(w: String) = CATEGORIES.mapIndexed { i, c ->
        Category(
            categoryId(w, c.key),
            w,
            c.en,
            c.hi,
            c.key,
            c.icon,
            c.parent?.let { categoryId(w, it) },
            c.nature,
            position = i,
        )
    }

    private val GROUPS =
        listOf(
            Triple("grain", "Grains, pulses & flour", "अनाज, दाल व आटा"),
            Triple("spice", "Spices & dry fruits", "मसाले व मेवे"),
            Triple("dairy", "Dairy, paneer & khoya", "दूध, पनीर व खोया"),
            Triple("oil", "Oils, ghee & butter", "तेल, घी व मक्खन"),
            Triple("fresh", "Vegetables & fruits", "सब्ज़ी व फल"),
            Triple("meat", "Meat, fish & eggs", "मांस, मछली व अंडे"),
            Triple("sweet", "Sugar, sweets & bakery", "चीनी, मिठाई व बेकरी"),
            Triple("drink", "Beverages, water & ice", "पेय, पानी व बर्फ़"),
            Triple("supply", "Disposables, cleaning & fuel", "डिस्पोज़ेबल, सफ़ाई व ईंधन"),
        )

    fun groups(w: String) = GROUPS.mapIndexed { i, (k, en, hi) -> GroceryGroup("$w:g:$k", w, k, en, hi, position = i) }

    /** English | Hindi | other names, also as cooks write them | W, V or C for weight, volume or count */
    private val ITEMS =
        mapOf(
            "grain" to
                """
            Basmati rice|बासमती चावल|basmati, chawal, biryani chawal, बासमती|W
            Rice|चावल|chawal, sona masoori, kolam, चाँवल|W
            Wheat flour|गेहूँ का आटा|atta, aata, gehu atta, आटा|W
            Maida|मैदा|refined flour, maida flour|W
            Suji|सूजी|rava, rawa, semolina, रवा|W
            Besan|बेसन|gram flour, chickpea flour|W
            Cornflour|कॉर्नफ्लोर|corn flour, corn starch, मक्के का आटा|W
            Rice flour|चावल का आटा|chawal atta|W
            Poha|पोहा|chivda, flattened rice, चिवड़ा|W
            Vermicelli|सेवई|sevai, seviyan, semiya, सेवइयाँ|W
            Toor dal|तूर दाल|arhar dal, tuvar dal, अरहर दाल|W
            Moong dal|मूंग दाल|mung dal, green gram|W
            Chana dal|चना दाल|split chickpeas|W
            Urad dal|उड़द दाल|urad, black gram, उड़द|W
            Masoor dal|मसूर दाल|red lentils|W
            Kabuli chana|काबुली चना|chole, white chickpeas, छोले|W
            Kala chana|काला चना|black chickpeas, desi chana|W
            Rajma|राजमा|kidney beans|W
            Green peas, dried|सूखी मटर|sukhi matar, vatana|W
            Sabudana|साबूदाना|sago, tapioca pearls|W
            Papad|पापड़|appalam|C
        """,
            "spice" to
                """
            Salt|नमक|namak, tata salt|W
            Turmeric powder|हल्दी पाउडर|haldi, हल्दी|W
            Red chilli powder|लाल मिर्च पाउडर|lal mirch, mirchi powder, लाल मिर्च|W
            Whole red chilli|साबुत लाल मिर्च|sabut mirch, sukhi mirch|W
            Kashmiri chilli|कश्मीरी मिर्च|kashmiri mirch|W
            Coriander powder|धनिया पाउडर|dhania powder, dhaniya|W
            Coriander seeds|साबुत धनिया|sabut dhania|W
            Cumin seeds|जीरा|jeera, zeera, jira|W
            Mustard seeds|राई|rai, sarson, सरसों|W
            Fenugreek seeds|मेथी दाना|methi dana|W
            Carom seeds|अजवाइन|ajwain|W
            Fennel seeds|सौंफ|saunf, sonf|W
            Black pepper|काली मिर्च|kali mirch, peppercorn|W
            Cloves|लौंग|laung, long|W
            Green cardamom|हरी इलायची|elaichi, choti elaichi, इलायची|W
            Black cardamom|बड़ी इलायची|badi elaichi, moti elaichi|W
            Cinnamon|दालचीनी|dalchini|W
            Bay leaf|तेज पत्ता|tej patta, tejpatta|W
            Star anise|चक्र फूल|chakra phool, badiyan|W
            Mace|जावित्री|javitri|W
            Nutmeg|जायफल|jaiphal|W
            Asafoetida|हींग|hing|W
            Garam masala|गरम मसाला|garam masala powder|W
            Biryani masala|बिरयानी मसाला|biryani powder|W
            Chaat masala|चाट मसाला|chat masala|W
            Kasuri methi|कसूरी मेथी|dried fenugreek leaves|W
            Dry mango powder|अमचूर|amchur, aamchur|W
            Tamarind|इमली|imli|W
            Poppy seeds|खसखस|khas khas, khus khus|W
            Sesame seeds|तिल|til, safed til|W
            Saffron|केसर|kesar, zafran|W
            Kewra water|केवड़ा जल|kewda, kevda|V
            Rose water|गुलाब जल|gulab jal|V
            Food colour|खाने का रंग|food color, khane ka rang|W
            Vinegar|सिरका|sirka|V
            Soy sauce|सोया सॉस|soya sauce|V
            Cashew nuts|काजू|kaju, cashew|W
            Almonds|बादाम|badam|W
            Pistachios|पिस्ता|pista|W
            Raisins|किशमिश|kishmish|W
            Walnuts|अखरोट|akhrot|W
            Dates|खजूर|khajoor, chhuara, छुहारा|W
            Melon seeds|मगज़|magaz, magaj, char magaz|W
            Dry coconut|सूखा नारियल|copra, khopra, nariyal bura, खोपरा|W
            Makhana|मखाना|fox nuts, phool makhana|W
        """,
            "dairy" to
                """
            Milk|दूध|doodh, dudh|V
            Curd|दही|dahi, yoghurt|W
            Paneer|पनीर|cottage cheese|W
            Khoya|खोया|mawa, khoa, मावा|W
            Cream|क्रीम|malai, fresh cream, मलाई|V
            Condensed milk|कंडेंस्ड मिल्क|milkmaid|W
            Cheese|चीज़|processed cheese|W
            Milk powder|दूध पाउडर|dairy whitener|W
        """,
            "oil" to
                """
            Refined oil|रिफाइंड तेल|tel, cooking oil, sunflower oil, soyabean oil, तेल|V
            Mustard oil|सरसों का तेल|sarson tel, kachi ghani|V
            Groundnut oil|मूंगफली का तेल|peanut oil, singdana tel|V
            Desi ghee|देसी घी|ghee, shudh ghee, घी|W
            Vanaspati|वनस्पति घी|dalda, vanaspati ghee|W
            Butter|मक्खन|makkhan, amul butter|W
        """,
            "fresh" to
                """
            Onions|प्याज|pyaz, pyaaz, kanda, कांदा|W
            Potatoes|आलू|aloo, alu, batata|W
            Tomatoes|टमाटर|tamatar|W
            Ginger|अदरक|adrak|W
            Garlic|लहसुन|lahsun, lehsun|W
            Green chillies|हरी मिर्च|hari mirch|W
            Coriander leaves|हरा धनिया|hara dhania, kothmir|W
            Mint leaves|पुदीना|pudina|W
            Curry leaves|कड़ी पत्ता|kadi patta|W
            Lemons|नींबू|nimbu, nimboo|C
            Cauliflower|फूलगोभी|gobhi, phool gobi, गोभी|W
            Cabbage|पत्तागोभी|patta gobhi, band gobi|W
            Carrots|गाजर|gajar|W
            Green peas|हरी मटर|matar, mattar, मटर|W
            Capsicum|शिमला मिर्च|shimla mirch, bell pepper|W
            Brinjal|बैंगन|baingan, eggplant|W
            Okra|भिंडी|bhindi, lady finger|W
            Bottle gourd|लौकी|lauki, doodhi, ghiya|W
            Pumpkin|कद्दू|kaddu, sitaphal|W
            Spinach|पालक|palak|W
            French beans|फ्रेंच बीन्स|beans, farasbi|W
            Mushrooms|मशरूम|khumb|W
            Cucumber|खीरा|kheera, kakdi|W
            Radish|मूली|mooli|W
            Beetroot|चुकंदर|chukandar|W
            Raw banana|कच्चा केला|kaccha kela|C
            Raw mango|कच्चा आम|kairi, kaccha aam|W
            Coconuts|नारियल|nariyal, coconut|C
            Bananas|केले|kela, केला|C
            Apples|सेब|seb|W
            Oranges|संतरे|santra|W
            Grapes|अंगूर|angoor|W
            Pomegranates|अनार|anaar|W
            Watermelon|तरबूज|tarbuj|W
            Papaya|पपीता|papita|W
            Pineapple|अनानास|ananas|C
            Betel leaves|पान के पत्ते|paan, pan patta, पान|C
        """,
            "meat" to
                """
            Chicken|चिकन|murga, murgi, मुर्गा|W
            Mutton|मटन|goat meat, bakra, gosht, गोश्त|W
            Minced meat|कीमा|keema, qeema|W
            Fish|मछली|machhli, machli|W
            Prawns|झींगा|jhinga, shrimp|W
            Eggs|अंडे|anda, ande, अंडा|C
        """,
            "sweet" to
                """
            Sugar|चीनी|chini, shakkar, cheeni, शक्कर|W
            Jaggery|गुड़|gud, gur|W
            Bura sugar|बूरा|boora, powdered sugar|W
            Mishri|मिश्री|rock sugar|W
            Honey|शहद|shahad|W
            Silver leaf|चाँदी का वर्क|vark, chandi warq|C
            Boondi|बूंदी|bundi|W
            Ladoo|लड्डू|laddu, laddoo|W
            Gulab jamun mix|गुलाब जामुन मिक्स|jamun mix|W
            Bread|ब्रेड|double roti, pav, पाव|C
            Rusk|रस्क|toast, papey|W
            Biscuits|बिस्कुट|biscuit, cookies|C
            Baking powder|बेकिंग पाउडर|baking soda, meetha soda, खाने का सोडा|W
            Yeast|यीस्ट|khameer, ख़मीर|W
        """,
            "drink" to
                """
            Tea leaves|चाय पत्ती|chai patti, tea|W
            Coffee|कॉफ़ी|coffee powder|W
            Drinking water|पीने का पानी|pani, water jar, bisleri, पानी|V
            Water bottles|पानी की बोतलें|pani bottle, mineral water|C
            Soft drinks|कोल्ड ड्रिंक|cold drink, thanda|V
            Fruit juice|फलों का रस|juice|V
            Sherbet syrup|शरबत|rooh afza, sharbat, रूह अफ़ज़ा|V
            Lassi|लस्सी|chaas, buttermilk, छाछ|V
            Ice|बर्फ़|baraf, ice block, बर्फ|W
            Ice cream|आइसक्रीम|kulfi, कुल्फ़ी|V
        """,
            "supply" to
                """
            Plates|प्लेट|thali, disposable plate, pattal, पत्तल|C
            Bowls|कटोरी|donga, dona, katori, दोना|C
            Glasses|गिलास|glass, disposable glass|C
            Spoons|चम्मच|chammach, disposable spoon|C
            Tissue paper|टिश्यू पेपर|napkin, paper napkin|C
            Aluminium foil|एल्युमिनियम फॉयल|silver foil|C
            Garbage bags|कचरा बैग|dustbin bag|C
            Dish soap|बर्तन धोने का साबुन|vim, bartan bar, dishwash|C
            Phenyl|फिनाइल|floor cleaner, finyl|V
            Broom|झाड़ू|jhadu|C
            Gloves and caps|दस्ताने व टोपी|gloves, head cap|C
            LPG|एलपीजी गैस|gas, cylinder, gas cylinder, सिलेंडर|W
            Coal|कोयला|koyla|W
            Firewood|लकड़ी|lakdi, wood|W
            Diesel|डीज़ल|generator diesel|V
            Matchboxes|माचिस|machis|C
        """,
        )

    fun items(w: String): List<GroceryItem> = ITEMS.flatMap { (g, t) ->
        t.trimIndent()
            .lines()
            .filter { it.isNotBlank() }
            .map { l ->
                val (en, hi, also, d) = l.split('|')
                GroceryItem(
                    "$w:i:${en.lowercase().filter { it.isLetterOrDigit() }}",
                    w,
                    en,
                    hi,
                    also,
                    g,
                    when (d) {
                        "W" -> Dimension.WEIGHT
                        "V" -> Dimension.VOLUME
                        else -> Dimension.COUNT
                    },
                )
            }
    }
}
