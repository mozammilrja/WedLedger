package com.wedledger.core.data

import com.wedledger.core.model.*
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What sort of ceremony it is, so a custom is never shown as a religious duty. */
enum class Sort {
    RELIGIOUS,
    CULTURAL,
    LEGAL,
    CELEBRATION,
}

/** A name in both languages. */
@Serializable
data class Named(val en: String, val hi: String = "") {
    fun of(l: Lang) = if (l == Lang.HI && hi.isNotBlank()) hi else en
}

/**
 * Something that usually has to be arranged, and the category its cost belongs to. There is never an amount in a
 * template.
 */
@Serializable data class Hint(val name: Named, val category: String = "ceremony")

/** One ceremony of a template. [days] counts from the main day of the wedding. */
@Serializable
data class Rite(
    val key: String,
    val days: Int,
    val time: String,
    val sort: Sort,
    val name: Named,
    val hints: List<Hint> = emptyList(),
    val optional: Boolean = false,
) {
    val at: LocalTime?
        get() = runCatching { LocalTime.parse(time) }.getOrNull()
}

class Tradition(
    val key: String,
    val name: Named,
    val about: Named,
    val rites: List<Rite>,
    /** Names of schools and denominations, only for those who want to note them. */
    val branches: List<Named> = emptyList(),
    val categories: List<Pair<Named, String>> = emptyList(),
)

/** Customs of a region or a community on top of a tradition. */
class Custom(val key: String, val tradition: String, val name: Named, val about: Named, val rites: List<String>)

/**
 * The library of ceremonies. It is a starting point and nothing more: everything taken from it is an ordinary entry
 * that can be renamed, moved, changed or removed. Nothing in here is a religious or legal ruling, nothing is chosen for
 * anybody, and which tradition somebody picks is used only to propose names.
 */
object Traditions {
    private fun named(t: String) = t.split('|').let { Named(it[0].trim(), it.getOrElse(1) { "" }.trim()) }

    /**
     * "key days time sort name|नाम" and below it the arrangements as "+category name|नाम". An asterisk marks a custom
     * that isn't proposed by itself.
     */
    private fun rites(text: String): List<Rite> {
        val out = ArrayList<Rite>()
        for (l in text.lines().map { it.trim() }.filter { it.isNotEmpty() }) if (l.startsWith("+")) {
            val c = l.drop(1).substringBefore(' ')
            out[out.lastIndex] = out.last().let { it.copy(hints = it.hints + Hint(named(l.substringAfter(' ')), c)) }
        } else {
            val p = l.split(' ', limit = 5)
            out +=
                Rite(
                    p[0].removePrefix("*"),
                    p[1].toInt(),
                    p[2],
                    when (p[3]) {
                        "R" -> Sort.RELIGIOUS
                        "C" -> Sort.CULTURAL
                        "L" -> Sort.LEGAL
                        else -> Sort.CELEBRATION
                    },
                    named(p[4]),
                    optional = p[0].startsWith("*"),
                )
        }
        return out
    }

    private val LEGAL =
        """
        registration 4 11:00 L Marriage registration|विवाह पंजीकरण
        +legal Registrar's fee and forms|रजिस्ट्रार शुल्क व फ़ॉर्म
        +legal Photocopies and affidavits|फ़ोटोकॉपी व शपथपत्र"""
    private val RECEPTION =
        """
        reception 1 19:30 F Reception|रिसेप्शन
        +caterer Dinner|रात का भोजन
        +decor Stage and flowers|स्टेज व फूल
        +music Music and sound|संगीत व साउंड
        +photo Photographer|फ़ोटोग्राफ़र"""

    val ALL: List<Tradition> by lazy {
        listOf(
            Tradition(
                "muslim",
                named("Muslim|मुस्लिम"),
                named("Nikah, Mahr, Walima|निकाह, महर, वलीमा"),
                rites(
                    """
            *mangni -45 18:00 C Mangni|मंगनी
            +jewellery Rings|अँगूठियाँ
            +treats Sweets and fruit|मिठाई व फल
            manjha -2 17:00 C Manjha & Mehndi|मांझा व मेहंदी
            +beauty Henna artists|मेहंदी लगाने वाले
            +ceremony Ubtan and mayun kits|उबटन व मायूँ का सामान
            +decor Marigold canopy|गेंदे का शामियाना
            +music Dholak and seating|ढोलक व बैठक
            +caterer Tea and snacks|चाय व नाश्ता
            nikah 0 11:30 R Nikah & Nikahnama|निकाह व निकाहनामा
            +venue Masjid or hall|मस्जिद या हॉल
            +venue Seating for men and women|पुरुषों व महिलाओं की बैठक
            +music Sound for the Khutbah|ख़ुत्बे के लिए साउंड
            +treats Chhuara and dry-fruit packets|छुआरे व मेवे के पैकेट
            +legal Nikahnama forms|निकाहनामा के फ़ॉर्म
            *rukhsati 0 16:00 C Rukhsati|रुख़सती
            +transport Decorated car|सजी हुई गाड़ी
            walima 1 19:30 R Walima|वलीमा
            +caterer Halal catering|हलाल कैटरिंग
            +equipment Dastarkhwan or tables|दस्तरख़्वान या मेज़ें
            +decor Stage and flowers|स्टेज व फूल
            +venue Seating for elders|बुज़ुर्गों की बैठक""" +
                        LEGAL
                ),
                "Sunni|सुन्नी;Shia|शिया;Hanafi|हनफ़ी;Shafi'i|शाफ़ई;Maliki|मालिकी;Hanbali|हंबली;Ja'fari|जाफ़री;Bohra|बोहरा;Ismaili|इस्माइली"
                    .split(';')
                    .map(::named),
                listOf(
                    named("Qazi & Imam arrangements|काज़ी व इमाम की व्यवस्था") to "ceremony",
                    named("Nikahnama documents|निकाहनामा के काग़ज़") to "legal",
                ),
            ),
            Tradition(
                "hindu",
                named("Hindu|हिंदू"),
                named("Regional, Havan, Pheras|क्षेत्रीय, हवन, फेरे"),
                rites(
                    """
            *roka -60 11:00 C Roka & Sagai|रोका व सगाई
            +jewellery Rings|अँगूठियाँ
            +treats Sweets and dry fruit|मिठाई व मेवे
            ganesh -3 09:00 R Ganesh Puja|गणेश पूजा
            +ceremony Puja material|पूजा सामग्री
            +treats Prasad|प्रसाद
            mehndi -2 16:00 C Mehndi|मेहंदी
            +beauty Henna artists|मेहंदी लगाने वाले
            +caterer Snacks|नाश्ता
            haldi -1 10:00 C Haldi|हल्दी
            +decor Marigold and urli decoration|गेंदा व उरली सजावट
            +ceremony Haldi and ubtan|हल्दी व उबटन
            sangeet -1 19:00 C Sangeet|संगीत
            +music DJ, sound and lights|डीजे, साउंड व लाइट
            +music Choreographer|कोरियोग्राफ़र
            +caterer Chaat and drinks counters|चाट व पेय के काउंटर
            baraat 0 19:00 C Baraat & Jaimala|बारात व जयमाला
            +music Brass band and dhol|बैंड व ढोल
            +transport Horse or car|घोड़ी या गाड़ी
            +decor Garlands for the Jaimala|जयमाला की मालाएँ
            +attire Safas and Milni garlands|साफ़े व मिलनी की मालाएँ
            phera 0 21:45 R Vivah & Pheras|विवाह व फेरे
            +decor Mandap|मंडप
            +ceremony Havan kund and samagri|हवन कुंड व सामग्री
            +ceremony Kalash, coconut and mango leaves|कलश, नारियल व आम के पत्ते
            +ceremony Sindoor, Mangalsutra and Gathbandhan|सिंदूर, मंगलसूत्र व गठबंधन
            vidaai 1 05:30 C Vidaai|विदाई
            +transport Decorated car|सजी हुई गाड़ी
            griha 1 11:00 R Griha Pravesh|गृह प्रवेश
            +decor Door and Rangoli|द्वार व रंगोली""" +
                        RECEPTION.replace("reception 1", "reception 2") +
                        LEGAL
                ),
                "Shaiva|शैव;Vaishnava|वैष्णव;Shakta|शाक्त;Smarta|स्मार्त;Arya Samaj|आर्य समाज".split(';').map(::named),
                listOf(
                    named("Pandit & Dakshina|पंडित व दक्षिणा") to "ceremony",
                    named("Puja & Havan material|पूजा व हवन सामग्री") to "ceremony",
                    named("Baraat & procession|बारात") to "transport",
                ),
            ),
            Tradition(
                "buddhist",
                named("Buddhist|बौद्ध"),
                named("Vihara, Vandana, Dana|विहार, वंदना, दान"),
                rites(
                    """
            vihara 0 10:00 R Blessing at the Vihara|विहार में आशीर्वाद
            +venue Prayer hall|प्रार्थना कक्ष
            +decor White flowers, lotus and incense|सफ़ेद फूल, कमल व धूप
            +ceremony Paritta thread|परित्त सूत्र
            +transport Transport and tea for the monks|भिक्खुओं के लिए गाड़ी व चाय
            panchsheel 0 10:30 R Vandana, Trisharana & Panchsheel|वंदना, त्रिशरण व पंचशील
            +ceremony Portraits and stand|तस्वीरें व स्टैंड
            +invites Printed pledge cards|छपे हुए प्रतिज्ञा कार्ड
            +attire White clothes|सफ़ेद वस्त्र
            +decor Garlands|मालाएँ
            dana 0 11:30 R Dana to the Sangha|संघ को दान
            +donation Robes and essentials|चीवर व ज़रूरी सामान
            +donation Meal for the monks|भिक्खुओं का भोजन
            feast 0 13:00 F Community meal|सामूहिक भोज
            +caterer Vegetarian lunch|शाकाहारी भोजन""" +
                        RECEPTION.replace("reception 1", "*reception 0") +
                        LEGAL
                ),
                "Navayana|नवयान;Theravada|थेरवाद;Mahayana|महायान;Vajrayana|वज्रयान".split(';').map(::named),
                listOf(named("Vihara & monks|विहार व भिक्खु") to "ceremony"),
            ),
            Tradition(
                "christian",
                named("Christian|ईसाई"),
                named("Church, Vows, Banns|चर्च, वचन, घोषणा"),
                rites(
                    """
            banns -21 10:30 R Banns & preparation|विवाह घोषणा व तैयारी
            +legal Baptism certificates|बपतिस्मा प्रमाणपत्र
            +ceremony Preparation course|तैयारी पाठ्यक्रम
            *roce -1 18:00 C Roce|रोस
            +ceremony Coconut milk and turmeric|नारियल दूध व हल्दी
            +decor Flower canopy|फूलों का मंडप
            +music Brass band|ब्रास बैंड
            +caterer Family dinner|पारिवारिक भोजन
            rehearsal -1 16:00 R Rehearsal in church|चर्च में पूर्वाभ्यास
            church 0 16:00 R Wedding in church|चर्च में विवाह
            +venue Church or parish hall|चर्च या पैरिश हॉल
            +decor Altar and aisle flowers|वेदी व गलियारे के फूल
            +music Choir and organist|गायक दल व ऑर्गन वादक
            +invites Booklets for the service|प्रार्थना की पुस्तिकाएँ
            cake 0 19:00 F Reception, toast & cake|रिसेप्शन, टोस्ट व केक
            +caterer Dinner|रात का भोजन
            +treats Wedding cake|विवाह केक
            +music Band and host|बैंड व संचालक""" +
                        LEGAL
                ),
                "Roman Catholic|रोमन कैथोलिक;Protestant|प्रोटेस्टेंट;Syrian Christian|सीरियाई ईसाई;Orthodox|ऑर्थोडॉक्स;Pentecostal|पेंटेकोस्टल"
                    .split(';')
                    .map(::named),
                listOf(named("Church, priest & choir|चर्च, पादरी व गायक दल") to "ceremony"),
            ),
            Tradition(
                "sikh",
                named("Sikh|सिख"),
                named("Anand Karaj, Langar|आनंद कारज, लंगर"),
                rites(
                    """
            *kurmai -30 11:00 C Kurmai & Chunni|कुड़माई व चुन्नी
            +jewellery Rings and Kada|अँगूठी व कड़ा
            chooda -1 09:00 C Chooda & Maiyan|चूड़ा व माइयाँ
            +ceremony Chooda and Kalire|चूड़ा व कलीरे
            milni 0 08:30 C Baraat & Milni|बारात व मिलनी
            +decor Milni garlands|मिलनी की मालाएँ
            +attire Turbans and Sehra|पगड़ियाँ व सेहरा
            +music Dhol|ढोल
            anand 0 10:30 R Anand Karaj|आनंद कारज
            +venue Gurdwara Sahib|गुरुद्वारा साहिब
            +ceremony Rumala Sahib|रुमाला साहिब
            +ceremony Ragi Jatha|रागी जत्था
            +treats Karah Prasad|कड़ाह प्रसाद
            langar 0 12:30 R Guru ka Langar|गुरु का लंगर
            +caterer Langar Seva|लंगर सेवा
            *doli 0 15:00 C Doli|डोली
            +transport Decorated car|सजी हुई गाड़ी""" +
                        RECEPTION +
                        LEGAL
                ),
                categories =
                    listOf(
                        named("Gurdwara & Ragi Jatha|गुरुद्वारा व रागी जत्था") to "ceremony",
                        named("Langar|लंगर") to "catering",
                    ),
            ),
            Tradition(
                "jain",
                named("Jain|जैन"),
                named("Digambara, Shvetambara|दिगंबर, श्वेतांबर"),
                rites(
                    """
            *lekhan -30 10:00 R Lagna Lekhan|लग्न लेखन
            +ceremony Puja material|पूजा सामग्री
            vinayak -1 09:00 R Vinayak Puja & Mandap|विनायक पूजा व मंडप
            +decor Mandap|मंडप
            vivah 0 11:00 R Vivah & Pheras|विवाह व फेरे
            +ceremony Puja material|पूजा सामग्री
            +photo Photographer|फ़ोटोग्राफ़र
            chovihar 0 16:30 F Meal before sunset|सूर्यास्त से पहले भोजन
            +caterer Jain meal without root vegetables|बिना कंद-मूल का जैन भोजन
            prabhavna 1 09:00 R Temple visit & Prabhavna|मंदिर दर्शन व प्रभावना
            +donation Prabhavna and Jivdaya|प्रभावना व जीवदया""" +
                        RECEPTION.replace("reception 1", "*reception 1") +
                        LEGAL
                ),
                "Digambara|दिगंबर;Shvetambara|श्वेतांबर".split(';').map(::named),
                listOf(named("Temple & Prabhavna|मंदिर व प्रभावना") to "ceremony"),
            ),
            Tradition(
                "parsi",
                named("Parsi / Zoroastrian|पारसी"),
                named("Adarni, Lagan|आदरणी, लगन"),
                rites(
                    """
            *madhavsaro -4 09:00 C Madhavsaro|माधवसरो
            +decor Planter and torans|गमला व तोरण
            *adarni -3 10:00 C Adarni|आदरणी
            +gifts Gifts for both families|दोनों परिवारों के उपहार
            nahan 0 16:00 R Nahan|नाहन
            lagan 0 18:45 R Lagan & Ashirwad|लगन व आशीर्वाद
            +venue Baug or Agiary|बाग़ या अगियारी
            +ceremony Ses tray|सेस की थाली
            +decor Stage and flowers|स्टेज व फूल
            bhonu 0 20:30 F Lagan nu Bhonu|लगन नु भोणु
            +caterer Meal on banana leaves|केले के पत्ते पर भोजन
            +music Orchestra|ऑर्केस्ट्रा""" +
                        LEGAL
                ),
                categories = listOf(named("Baug & Dasturji|बाग़ व दस्तूरजी") to "ceremony"),
            ),
            Tradition(
                "civil",
                named("Civil / registered|सिविल / पंजीकृत"),
                named("Court, Special Marriage Act|कोर्ट, विशेष विवाह अधिनियम"),
                rites(
                    """
            notice -40 11:00 L Notice to the Marriage Officer|विवाह अधिकारी को सूचना
            +legal Fee and affidavits|शुल्क व शपथपत्र
            civil 0 11:00 L Marriage before the officer|अधिकारी के सामने विवाह
            +legal Certified copies|प्रमाणित प्रतियाँ
            +decor Garlands|मालाएँ
            lunch 0 13:00 F Family lunch|पारिवारिक भोजन
            +caterer Lunch|दोपहर का भोजन"""
                ),
                categories = listOf(named("Court fees & affidavits|कोर्ट शुल्क व शपथपत्र") to "legal"),
            ),
            Tradition(
                "interfaith",
                named("Interfaith|अंतरधार्मिक"),
                named("Two ceremonies side by side|दो रस्में साथ-साथ"),
                rites(
                    """
            first 0 10:00 R First ceremony|पहली रस्म
            +ceremony Officiant and material|पुरोहित व सामग्री
            second 0 15:30 R Second ceremony|दूसरी रस्म
            +ceremony Officiant and material|पुरोहित व सामग्री
            together 0 19:30 F Shared reception|साझा रिसेप्शन
            +caterer Dinner for both families|दोनों परिवारों का भोजन
            +decor Stage and flowers|स्टेज व फूल""" +
                        LEGAL
                ),
            ),
            Tradition(
                "secular",
                named("Secular / custom|धर्मनिरपेक्ष / अपनी"),
                named("Ceremonies of your own|आपकी अपनी रस्में"),
                rites(
                    """
            vows 0 17:30 F Vows & rings|वचन व अँगूठी
            +ceremony Celebrant and sound|संचालक व साउंड
            +decor Flower arch and seating|फूलों की मेहराब व बैठक
            +invites Booklets with the vows|वचनों की पुस्तिका
            +jewellery Rings|अँगूठियाँ
            dinner 0 19:30 F Dinner together|साथ में भोजन
            +caterer Dinner|रात का भोजन""" +
                        LEGAL
                ),
            ),
        )
    }

    /** Customs that belong to a region. They are offered, never presented as something everybody has to do. */
    private val MORE: List<Rite> by lazy {
        rites(
            """
        sanchaq -1 19:00 C Sanchaq|सांचक़
        +gifts Trays with clothes and sweets|कपड़ों व मिठाई के थाल
        joda 1 11:00 C Joda|जोड़ा
        mayun -3 17:00 C Mayun|मायूँ
        sehra 0 10:00 C Sehra Bandi|सेहरा बंदी
        chauthi 3 12:00 C Chauthi|चौथी
        +caterer Family lunch|पारिवारिक भोजन
        oppana -1 19:00 C Oppana|ओप्पना
        +music Singers|गायिकाएँ
        virunnu 2 13:00 C Virunnu|विरुन्नु
        misaaq -1 10:00 R Misaaq|मीसाक़
        thaal 1 13:00 C Meal in thaals|थाल में भोज
        +caterer Thaal service|थाल सेवा
        tilak -10 11:00 C Tilak|तिलक
        +gifts Fruit, sweets and clothes|फल, मिठाई व कपड़े
        pithi -1 10:00 C Pithi|पीठी
        garba -1 20:00 C Garba night|गरबा रात
        +music Singers and dhol|गायक व ढोल
        mameru -1 11:00 C Mameru|मामेरु
        kelvan -7 13:00 C Kelvan|केळवण
        sakharpuda -30 11:00 C Sakharpuda|साखरपुडा
        halad -1 10:00 C Halad|हळद
        ashirbaad -7 11:00 C Ashirbaad|आशीर्वाद
        gaye -1 10:00 C Gaye Holud|गाये होलुद
        boubhat 2 19:30 C Bou Bhaat|बौ भात
        +caterer Dinner|रात का भोजन
        nichayam -30 10:00 C Nichayathartham|निश्चयतार्थम
        nalangu -1 16:00 C Nalangu|नलंगु
        muhurtham 0 07:30 R Muhurtham|मुहूर्तम
        +ceremony Thali and garlands|ताली व मालाएँ
        madhuram -1 18:00 C Madhuram Veppu|मधुरम वेप्पु
        minnukettu 0 11:00 R Minnukettu|मिन्नुकेट्टु
        +attire Manthrakodi|मंत्रकोडि
        aryasamaj 0 10:00 R Vivah Sanskar|विवाह संस्कार
        +ceremony Havan material|हवन सामग्री"""
        )
    }

    fun rite(key: String): Rite? = (ALL.flatMap { it.rites } + MORE).find { it.key == key }

    fun of(key: String) = ALL.find { it.key == key }

    /**
     * Which tradition a ceremony of the library belongs to. Customs of a region belong to the one they were listed
     * under.
     */
    fun traditionOf(rite: String): String? =
        if (rite == "registration" || rite == "reception") null
        else
            ALL.find { t -> t.rites.any { it.key == rite } }?.key
                ?: (REGIONS + COMMUNITIES).find { rite in it.rites }?.tradition

    private fun customs(text: String) =
        text
            .trimIndent()
            .lines()
            .filter { it.isNotBlank() }
            .map { l ->
                val p = l.split(';').map { it.trim() }
                Custom(p[0], p[1], named(p[2]), named(p[3]), p[4].split(' '))
            }

    val REGIONS: List<Custom> by lazy {
        customs(
            """
        hyderabadi; muslim; Hyderabadi Muslim|हैदराबादी मुस्लिम; Sanchaq, Manjha, Joda|सांचक़, मांझा, जोड़ा; sanchaq manjha nikah joda walima
        northmuslim; muslim; North Indian Muslim|उत्तर भारतीय मुस्लिम; Mayun, Sehra, Chauthi|मायूँ, सेहरा, चौथी; mayun manjha sehra nikah rukhsati walima chauthi
        mappila; muslim; Kerala Mappila|केरल मापिल्ला; Oppana, Nikah, Virunnu|ओप्पना, निकाह, विरुन्नु; oppana nikah walima virunnu
        punjabi; hindu; Punjabi Hindu|पंजाबी हिंदू; Roka, Milni, Pheras|रोका, मिलनी, फेरे; roka mehndi haldi sangeet baraat phera vidaai reception
        gujarati; hindu; Gujarati|गुजराती; Pithi, Garba, Mameru|पीठी, गरबा, मामेरु; ganesh pithi mameru garba phera vidaai reception
        marathi; hindu; Marathi|मराठी; Sakharpuda, Kelvan, Halad|साखरपुडा, केळवण, हळद; sakharpuda kelvan halad phera reception
        bengali; hindu; Bengali|बंगाली; Ashirbaad, Gaye Holud, Bou Bhaat|आशीर्वाद, गाये होलुद, बौ भात; ashirbaad gaye phera vidaai boubhat
        tamil; hindu; Tamil|तमिल; Nichayathartham, Nalangu, Muhurtham|निश्चयतार्थम, नलंगु, मुहूर्तम; nichayam nalangu muhurtham reception
        eastup; hindu; Eastern UP & Bihar|पूर्वी उ.प्र. व बिहार; Tilak, Haldi, Pheras|तिलक, हल्दी, फेरे; tilak haldi baraat phera vidaai reception
        goan; christian; Goan & Mangalorean|गोवा व मंगलूरु; Roce, Nuptial Mass|रोस, विवाह मिस्सा; banns roce church cake
        keralachristian; christian; Kerala Christian|केरल ईसाई; Madhuram Veppu, Minnukettu|मधुरम वेप्पु, मिन्नुकेट्टु; banns madhuram minnukettu cake
        punjabisikh; sikh; Punjabi Sikh|पंजाबी सिख; Chunni, Chooda, Anand Karaj|चुन्नी, चूड़ा, आनंद कारज; kurmai chooda milni anand langar doli reception"""
        )
    }
    val COMMUNITIES: List<Custom> by lazy {
        customs(
            """
        nikahwalima; muslim; Nikah & Walima|निकाह व वलीमा; Nikah, Nikahnama, Walima. Customs only if you add them.|निकाह, निकाहनामा, वलीमा। रस्में तभी जब आप जोड़ें।; nikah walima registration
        bohra; muslim; Memon & Bohra|मेमन व बोहरा; Misaaq, Nikah, Jamaat, meal in thaals|मीसाक़, निकाह, जमात, थाल में भोज; misaaq nikah thaal registration
        navayana; buddhist; Ambedkarite Buddhist|अंबेडकरी बौद्ध; Vandana, Trisharana, Panchsheel, vows, Dana|वंदना, त्रिशरण, पंचशील, वचन, दान; panchsheel dana feast registration
        goancatholic; christian; Goan & Mangalorean Catholic|गोवा व मंगलूरु कैथोलिक; Banns, Roce, Nuptial Mass, reception|घोषणा, रोस, विवाह मिस्सा, रिसेप्शन; banns roce rehearsal church cake registration
        aryasamaj; hindu; Arya Samaj|आर्य समाज; Short Vivah Sanskar with Havan|हवन के साथ संक्षिप्त विवाह संस्कार; aryasamaj reception registration
        gurmat; sikh; Simple Anand Karaj|सादा आनंद कारज; Anand Karaj and Langar in the morning|सुबह आनंद कारज व लंगर; anand langar registration
        court; civil; Court marriage|कोर्ट मैरिज; Notice, signing, lunch|सूचना, हस्ताक्षर, भोजन; notice civil lunch"""
        )
    }

    /** A ceremony for the plan, on the day the template says, or without a day while the wedding has none. */
    fun ceremony(r: Rite, w: Wedding, tradition: String, position: Int): Ceremony {
        val main = w.endDate ?: w.startDate
        return Ceremony(
            newId(),
            w.id,
            w.mode.defaultSide,
            r.name.en,
            r.name.hi,
            r.key,
            tradition,
            main?.plusDays(r.days.toLong()),
            r.at,
            position = position,
        )
    }
}

/**
 * A template that is passed on as a file: names, days and lists, but no dates, amounts, people or places of the wedding
 * it came from.
 */
@Serializable
data class TemplateFile(
    val format: String = FORMAT,
    val version: Int = 1,
    val name: String,
    val rites: List<Rite>,
    val categories: List<Named> = emptyList(),
    val sha256: String = "",
) {
    private fun body() = json.encodeToString(serializer(), copy(sha256 = ""))

    fun sealed() = copy(sha256 = sum(body()))

    fun text() = pretty.encodeToString(serializer(), sealed())

    val isWhole
        get() = sha256.isNotEmpty() && sha256 == sum(body())

    companion object {
        const val FORMAT = "wedledger-template"
        const val MOST = 500_000
        private val json = Json { encodeDefaults = true }
        private val pretty = Json {
            encodeDefaults = true
            prettyPrint = true
        }
        private val loose = Json { ignoreUnknownKeys = true }

        private fun sum(t: String) =
            MessageDigest.getInstance("SHA-256").digest(t.toByteArray()).joinToString("") { "%02x".format(it) }

        /** Null for anything that isn't an unchanged template of a version this app knows. */
        fun of(text: String): TemplateFile? =
            if (text.length > MOST) null
            else
                runCatching { loose.decodeFromString(serializer(), text) }
                    .getOrNull()
                    ?.takeIf {
                        it.format == FORMAT &&
                            it.version == 1 &&
                            it.isWhole &&
                            it.rites.size in 1..200 &&
                            it.rites.all { r ->
                                r.name.en.isNotBlank() &&
                                    r.name.en.length <= 120 &&
                                    r.days in -730..730 &&
                                    r.hints.size <= 100
                            }
                    }

        fun from(b: com.wedledger.core.finance.Books, name: String): TemplateFile {
            val main: LocalDate? = b.wedding.endDate ?: b.wedding.startDate
            return TemplateFile(
                name = name,
                rites =
                    b.ceremonies
                        .filter { it.status != CeremonyStatus.CANCELLED }
                        .map { c ->
                            val known = Traditions.rite(c.templateKey)
                            Rite(
                                c.templateKey.ifBlank { "own-" + c.position },
                                if (main != null && c.date != null)
                                    java.time.temporal.ChronoUnit.DAYS.between(main, c.date).toInt()
                                else known?.days ?: 0,
                                c.startTime?.toString() ?: known?.time ?: "",
                                known?.sort ?: Sort.CELEBRATION,
                                Named(c.name, c.nameHi),
                                known?.hints.orEmpty(),
                            )
                        },
                categories = b.categories.filter { it.key.isBlank() && !it.archived }.map { Named(it.name, it.nameHi) },
            )
        }
    }
}
