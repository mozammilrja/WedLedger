package com.wedledger.core.testing

import com.wedledger.core.model.ScanKind
import com.wedledger.core.reading.Gstin
import com.wedledger.core.reading.PageText
import com.wedledger.core.reading.Word

enum class Script {
    ENGLISH,
    HINDI,
    MIXED,
}

/** One piece of print. With [end], [x] is where it ends instead of where it begins. */
class Print(
    val text: String,
    val x: Int,
    val y: Int,
    val size: Int,
    val bold: Boolean = false,
    val end: Boolean = false,
)

/**
 * A made-up document, described by what is printed where, together with what a careful person would read in it. No
 * name, number or address in it belongs to anybody. The same samples are parsed as text on the computer, and drawn,
 * photographed and read by the text recognition on a phone.
 */
class Sample(
    val id: Int,
    val title: String,
    val kind: ScanKind,
    val script: Script,
    val height: Int,
    val prints: List<Print>,
    val facts: Map<String, String>,
    /** Name, quantity, amount. */
    val items: List<Triple<String, String, String>>,
    val entries: Int = 0,
) {
    override fun toString() = "%02d %s".format(id, title)

    /** What a perfect recognition would deliver. */
    fun page(): PageText =
        PageText(
            prints
                .flatMap { p ->
                    val per = p.size * 0.52
                    val words = p.text.split(' ')
                    val length = p.text.length * per
                    var x = if (p.end) p.x - length else p.x.toDouble()
                    words.map { w ->
                        val r =
                            Word(
                                w,
                                (x * 10).toInt(),
                                (p.y * 10_000L / height).toInt(),
                                (w.length * per * 10).toInt(),
                                (p.size * 10_000L / height).toInt(),
                                95,
                            )
                        x += (w.length + 1) * per
                        r
                    }
                }
                .filter { it.t.isNotBlank() },
            height,
        )

    companion object {
        const val WIDTH = 1000
    }
}

internal class Paper(val title: String, val kind: ScanKind, val script: Script) {
    val prints = ArrayList<Print>()
    val facts = LinkedHashMap<String, String>()
    val items = ArrayList<Triple<String, String, String>>()
    var entries = 0
    var y = 40

    fun middle(t: String, size: Int = 26, bold: Boolean = false) {
        prints += Print(t, ((Sample.WIDTH - t.length * size * 0.52) / 2).toInt().coerceAtLeast(30), y, size, bold)
        y += size * 16 / 10
    }

    fun left(t: String, size: Int = 26, bold: Boolean = false, x: Int = 50) {
        prints += Print(t, x, y, size, bold)
        y += size * 16 / 10
    }

    fun pair(a: String, b: String, size: Int = 26, bold: Boolean = false) {
        prints += Print(a, 50, y, size, bold)
        prints += Print(b, 950, y, size, bold, true)
        y += size * 17 / 10
    }

    /** A line of a table. Columns with a minus end at that place, as numbers do. */
    fun cols(vararg c: Pair<Int, String>, size: Int = 24, bold: Boolean = false) {
        for ((x, t) in c) prints += Print(t, if (x < 0) -x else x, y, size, bold, x < 0)
        y += size * 18 / 10
    }

    fun gap(n: Int = 24) {
        y += n
    }

    fun fact(vararg f: Pair<String, String>) {
        facts += f
    }

    fun item(name: String, qty: String, amount: String) {
        items += Triple(name, qty, amount)
    }
}

object Samples {
    private fun gst(first14: String) = first14 + Gstin.check(first14)

    private fun rs(n: Long): String {
        val s = n.toString()
        if (s.length <= 3) return s
        val h = s.dropLast(3)
        return h.reversed().chunked(2).joinToString(",").reversed() + "," + s.takeLast(3)
    }

    private fun paper(title: String, kind: ScanKind, script: Script = Script.ENGLISH, f: Paper.() -> Unit) =
        Paper(title, kind, script).apply(f)

    private class L(val name: String, val qty: Long, val unit: String, val rate: Long) {
        val sum
            get() = qty * rate
    }

    /** The usual printed tax invoice: a table with heading, then goods, two taxes, rounding and the grand total. */
    private fun invoice(
        title: String,
        kind: ScanKind,
        vendor: String,
        about: String,
        gst: String,
        no: String,
        date: String,
        iso: String,
        lines: List<L>,
        half: Int,
        script: Script = Script.ENGLISH,
    ) =
        paper(title, kind, script) {
            middle(vendor, 44, true)
            middle(about, 22)
            middle("GSTIN: $gst", 24)
            middle("TAX INVOICE", 28, true)
            gap()
            pair("Invoice No: $no", "Date: $date")
            gap()
            cols(50 to "S.No", 130 to "Particulars", -620 to "Qty", -760 to "Rate", -950 to "Amount", bold = true)
            lines.forEachIndexed { i, l ->
                cols(
                    50 to "${i + 1}",
                    130 to l.name,
                    -620 to "${l.qty} ${l.unit}",
                    -760 to rs(l.rate) + ".00",
                    -950 to rs(l.sum) + ".00",
                )
                item(l.name, l.qty.toString(), l.sum.toString())
            }
            val goods = lines.sumOf { it.sum }
            val tax100 = goods * half
            val tax = tax100 / 100
            val paise = tax100 % 100
            val total100 = goods * 100 + tax100 * 2
            val total = (total100 + 50) / 100
            val round = total * 100 - total100
            fun p(v: Long) = rs(v / 100) + "." + "%02d".format(v % 100)
            gap()
            cols(560 to "Sub Total", -950 to rs(goods) + ".00")
            cols(560 to "CGST @ $half%", -950 to rs(tax) + "." + "%02d".format(paise))
            cols(560 to "SGST @ $half%", -950 to rs(tax) + "." + "%02d".format(paise))
            if (round != 0L) cols(560 to "Round Off", -950 to (if (round < 0) "-" else "") + p(kotlin.math.abs(round)))
            cols(560 to "Grand Total", -950 to "₹" + rs(total) + ".00", size = 28, bold = true)
            gap()
            left("E. & O. E.", 20)
            fact("vendor" to vendor, "gstin" to gst, "invoice" to no, "date" to iso, "total" to total.toString())
        }

    /** A till receipt: the name in one line, quantity, rate and amount below it. */
    private fun till(
        title: String,
        kind: ScanKind,
        vendor: String,
        about: String,
        no: String,
        date: String,
        iso: String,
        lines: List<L>,
        less: Long = 0,
    ) =
        paper(title, kind) {
            middle(vendor, 40, true)
            middle(about, 22)
            gap()
            pair("Bill No: $no", date, 24)
            gap()
            for (l in lines) {
                left(l.name, 24)
                cols(110 to "${l.qty} x ${rs(l.rate)}.00", -950 to rs(l.sum) + ".00")
                item(l.name, l.qty.toString(), l.sum.toString())
            }
            gap()
            val goods = lines.sumOf { it.sum }
            if (less > 0) {
                pair("Sub Total", rs(goods) + ".00", 24)
                pair("Discount", rs(less) + ".00", 24)
            }
            pair("TOTAL", "₹ " + rs(goods - less) + ".00", 32, true)
            middle("Thank you! Visit again", 22)
            fact("vendor" to vendor, "invoice" to no, "date" to iso, "total" to (goods - less).toString())
        }

    /** A bill in Hindi with Devanagari figures or Latin ones. */
    private fun hindi(
        title: String,
        kind: ScanKind,
        vendor: String,
        about: String,
        no: String,
        date: String,
        iso: String,
        lines: List<L>,
        deva: Boolean = false,
        paid: Long = 0,
    ) =
        paper(title, kind, Script.HINDI) {
            fun d(t: String) = if (deva) t.map { if (it in '0'..'9') '०' + (it - '0') else it }.joinToString("") else t
            middle(vendor, 44, true)
            middle(about, 24)
            gap()
            pair("बिल नं. " + d(no), "दिनांक: " + d(date))
            gap()
            cols(50 to "विवरण", -600 to "मात्रा", -760 to "दर", -950 to "राशि", bold = true)
            for (l in lines) {
                cols(50 to l.name, -600 to d("${l.qty}") + " " + l.unit, -760 to d(rs(l.rate)), -950 to d(rs(l.sum)))
                item(l.name, l.qty.toString(), l.sum.toString())
            }
            gap()
            val total = lines.sumOf { it.sum }
            pair("कुल योग", "₹" + d(rs(total)), 30, true)
            if (paid > 0) {
                pair("जमा", d(rs(paid)))
                pair("बाकी", d(rs(total - paid)))
                fact("paid" to paid.toString(), "open" to (total - paid).toString())
            }
            fact("vendor" to vendor, "invoice" to no, "date" to iso, "total" to total.toString())
        }

    private fun upi(
        title: String,
        app: String,
        amount: Long,
        payee: String,
        vpa: String,
        ref: String,
        date: String,
        iso: String,
        state: String = "Payment successful",
        hindi: Boolean = false,
    ) =
        paper(title, ScanKind.UPI_SCREENSHOT, if (hindi) Script.HINDI else Script.ENGLISH) {
            gap(60)
            middle(app, 30, true)
            gap(30)
            middle("₹" + rs(amount), 88, true)
            middle(state, 30)
            gap(20)
            left(if (hindi) "को भुगतान" else "Paid to", 24)
            left(payee, 34, true)
            left(vpa, 26)
            gap(20)
            left(if (hindi) "यूपीआई ref no: $ref" else "UPI transaction ID", 24)
            if (!hindi) left(ref, 28)
            gap(20)
            left(date, 26)
            left("Debited from XXXX4812", 24)
            fact("amount" to amount.toString(), "ref" to ref, "vpa" to vpa, "payee" to payee, "date" to iso)
        }

    private fun receipt(
        title: String,
        vendor: String,
        no: String,
        date: String,
        iso: String,
        from: String,
        amount: Long,
        words: String,
        note: String,
        how: String,
    ) =
        paper(title, ScanKind.PAYMENT_RECEIPT) {
            middle(vendor, 40, true)
            middle("MONEY RECEIPT", 30, true)
            gap()
            pair("Receipt No: $no", "Date: $date")
            gap()
            left("Received with thanks from $from")
            left("the sum of rupees $words only")
            left("towards $note by $how")
            gap()
            left("₹ ${rs(amount)}/-", 40, true)
            gap()
            prints += Print("Authorised Signatory", 950, y, 22, false, true)
            y += 40
            fact("vendor" to vendor, "invoice" to no, "date" to iso, "amount" to amount.toString())
        }

    private fun envelope(
        title: String,
        script: Script,
        wish: String,
        name: String,
        place: String,
        amount: Long,
        sign: String = "₹",
    ) =
        paper(title, ScanKind.GIFT_ENVELOPE, script) {
            gap(60)
            middle(wish, 34)
            gap(30)
            middle(name, 40, true)
            middle(place, 28)
            gap(40)
            middle("$sign${rs(amount)}/-", 44, true)
            gap(60)
            fact("person" to name, "amount" to amount.toString())
        }

    private val food =
        listOf(
            L("Sugar", 50, "kg", 44),
            L("Basmati Rice", 100, "kg", 95),
            L("Refined Oil 15L tin", 6, "tin", 2150),
            L("Toor Dal", 25, "kg", 138),
            L("Tea Leaf", 5, "kg", 420),
        )
    val ALL: List<Sample> =
        listOf(
                // ---- grocery bills
                invoice(
                    "grocery tax invoice",
                    ScanKind.GROCERY_BILL,
                    "Agarwal Traders",
                    "Wholesale Kirana Merchants, Mandi Road",
                    gst("09AABCA1234K1Z"),
                    "AT-2418",
                    "03/11/2027",
                    "2027-11-03",
                    food,
                    0,
                ),
                invoice(
                    "grocery invoice with tax",
                    ScanKind.GROCERY_BILL,
                    "Shree Balaji Provision Store",
                    "Grain Market, Kanpur",
                    gst("09AAKCS7788L1Z"),
                    "SB/118",
                    "14-11-2027",
                    "2027-11-14",
                    listOf(
                        L("Kaju W240", 12, "kg", 780),
                        L("Badam Giri", 10, "kg", 690),
                        L("Kishmish", 8, "kg", 260),
                        L("Elaichi Green", 2, "kg", 2650),
                    ),
                    6,
                ),
                till(
                    "till receipt of a supermarket",
                    ScanKind.GROCERY_BILL,
                    "FRESH MART",
                    "Grocery & General Store",
                    "77120",
                    "21/11/2027",
                    "2027-11-21",
                    listOf(
                        L("Aata Chakki 10kg", 6, "", 420),
                        L("Tata Salt 1kg", 10, "", 28),
                        L("Ghee 1L Pouch", 12, "", 585),
                        L("Besan 1kg", 15, "", 96),
                    ),
                ),
                hindi(
                    "किराना बिल",
                    ScanKind.GROCERY_BILL,
                    "गुप्ता किराना भंडार",
                    "थोक व खुदरा विक्रेता, चौक बाज़ार",
                    "512",
                    "05/11/2027",
                    "2027-11-05",
                    listOf(
                        L("चीनी", 50, "किलो", 43),
                        L("मैदा", 40, "किलो", 34),
                        L("सूजी", 20, "किलो", 38),
                        L("रिफाइंड तेल", 4, "टिन", 2180),
                    ),
                ),
                hindi(
                    "किराना बिल देवनागरी अंक",
                    ScanKind.GROCERY_BILL,
                    "श्री राम ट्रेडर्स",
                    "किराना व राशन",
                    "९०३".map { '0' + (it - '०') }.joinToString(""),
                    "18/11/2027",
                    "2027-11-18",
                    listOf(L("चना दाल", 25, "किलो", 88), L("राजमा", 15, "किलो", 142), L("धनिया पाउडर", 5, "किलो", 190)),
                    true,
                ),
                till(
                    "till receipt with discount",
                    ScanKind.GROCERY_BILL,
                    "Metro Provision Store",
                    "Rice, Dal, Oil & Spices",
                    "A-3391",
                    "25/11/2027",
                    "2027-11-25",
                    listOf(L("Paneer Fresh", 20, "", 340), L("Curd Bucket", 5, "", 410), L("Butter 500g", 16, "", 275)),
                    450,
                ),
                paper("mixed Hindi and English grocery bill", ScanKind.GROCERY_BILL, Script.MIXED) {
                    middle("Verma Kirana Store", 42, true)
                    middle("वर्मा किराना स्टोर", 30)
                    gap()
                    pair("Bill No. 88", "Date 09/11/27")
                    gap()
                    cols(50 to "Item", -600 to "Qty", -760 to "Rate", -950 to "Amount", bold = true)
                    for (l in
                        listOf(
                            L("Cheeni चीनी", 25, "kg", 44),
                            L("Chawal चावल", 50, "kg", 72),
                            L("Haldi हल्दी", 3, "kg", 210),
                        )) {
                        cols(50 to l.name, -600 to "${l.qty} ${l.unit}", -760 to rs(l.rate), -950 to rs(l.sum))
                        item(l.name, l.qty.toString(), l.sum.toString())
                    }
                    gap()
                    pair("Total / कुल", "₹5,330", 30, true)
                    fact("vendor" to "Verma Kirana Store", "invoice" to "88", "date" to "2027-11-09", "total" to "5330")
                },
                // ---- catering
                invoice(
                    "catering tax invoice",
                    ScanKind.CATERING_BILL,
                    "Royal Spice Caterers",
                    "Outdoor Catering & Live Counters",
                    gst("07AABCR4512K1Z"),
                    "RS/2027/418",
                    "14/12/2027",
                    "2027-12-14",
                    listOf(
                        L("Buffet dinner, per plate", 500, "plates", 330),
                        L("Live counter chaat", 2, "nos", 12_500),
                        L("Tea and coffee service", 1, "nos", 8_000),
                    ),
                    0,
                ),
                invoice(
                    "catering with GST",
                    ScanKind.CATERING_BILL,
                    "Annapurna Catering Services",
                    "Marriage & Party Orders",
                    gst("27AAECA9087M1Z"),
                    "ACS-77",
                    "13 Dec 2027",
                    "2027-12-13",
                    listOf(L("Lunch thali", 220, "plates", 285), L("Welcome drinks", 220, "nos", 45)),
                    9,
                ),
                hindi(
                    "कैटरिंग बिल",
                    ScanKind.CATERING_BILL,
                    "शर्मा कैटरर्स",
                    "शादी व पार्टी के ऑर्डर",
                    "64",
                    "12/12/2027",
                    "2027-12-12",
                    listOf(L("भोजन थाली", 300, "प्लेट", 260), L("नाश्ता", 150, "प्लेट", 80)),
                    paid = 40_000,
                ),
                paper("catering bill with advance", ScanKind.CATERING_BILL) {
                    middle("Zaika Caterers", 44, true)
                    middle("Mughlai & Awadhi Menu", 24)
                    gap()
                    pair("Bill No: Z-209", "Date: 15/12/2027")
                    gap()
                    cols(50 to "Description", -600 to "Plates", -760 to "Rate", -950 to "Amount", bold = true)
                    cols(50 to "Reception dinner menu", -600 to "350", -760 to "420", -950 to "1,47,000")
                    cols(50 to "Sweet counter", -600 to "350", -760 to "60", -950 to "21,000")
                    item("Reception dinner menu", "350", "147000")
                    item("Sweet counter", "350", "21000")
                    gap()
                    pair("Total Amount", "1,68,000", 28, true)
                    pair("Advance Paid", "50,000")
                    pair("Balance Due", "1,18,000", 28, true)
                    fact(
                        "vendor" to "Zaika Caterers",
                        "invoice" to "Z-209",
                        "date" to "2027-12-15",
                        "total" to "168000",
                        "paid" to "50000",
                        "open" to "118000",
                    )
                },
                paper("short catering bill without a table heading", ScanKind.CATERING_BILL) {
                    middle("Lucknow Caterers", 42, true)
                    middle("Ph 98390 55512", 24)
                    gap()
                    pair("No. 31", "Dt 11.12.2027")
                    gap()
                    pair("Veg thali 180 x 240", "43,200")
                    pair("Mineral water 20 x 160", "3,200")
                    item("Veg thali", "180", "43200")
                    item("Mineral water", "20", "3200")
                    gap()
                    pair("Net Amount", "Rs. 46,400/-", 30, true)
                    fact("vendor" to "Lucknow Caterers", "date" to "2027-12-11", "total" to "46400")
                },
                till(
                    "tea stall slip",
                    ScanKind.CATERING_BILL,
                    "CHAI POINT CATERING",
                    "Tea, Snacks & Buffet",
                    "1190",
                    "12/12/2027",
                    "2027-12-12",
                    listOf(L("Masala tea", 240, "", 15), L("Samosa plate", 200, "", 30)),
                ),
                // ---- jewellery
                paper("gold bill with making charges", ScanKind.JEWELLERY_BILL) {
                    val g = gst("09AAACZ5566P1Z")
                    middle("Zaveri Heritage Jewels", 44, true)
                    middle("BIS Hallmarked Gold & Diamond Jewellery", 22)
                    middle("GSTIN $g", 24)
                    gap()
                    pair("Invoice No: ZH-1021", "Date: 09/10/2027")
                    gap()
                    cols(50 to "Description", -560 to "Net Wt", -740 to "Rate", -950 to "Amount", bold = true)
                    cols(50 to "Gold necklace 22K 916", -560 to "24.500", -740 to "7,140.00", -950 to "1,74,930.00")
                    cols(50 to "Making charges", -950 to "17,500.00")
                    cols(50 to "HUID 9A4K21", -950 to "45.00")
                    item("Gold necklace 22K 916", "24.5", "174930")
                    item("Making charges", "", "17500")
                    gap()
                    cols(560 to "Taxable Value", -950 to "1,92,475.00")
                    cols(560 to "GST 3%", -950 to "5,774.25")
                    cols(560 to "Round Off", -950 to "-0.25")
                    cols(560 to "Net Payable", -950 to "₹1,98,249.00", size = 28, bold = true)
                    fact(
                        "vendor" to "Zaveri Heritage Jewels",
                        "gstin" to g,
                        "invoice" to "ZH-1021",
                        "date" to "2027-10-09",
                        "total" to "198249",
                    )
                },
                invoice(
                    "silver ware",
                    ScanKind.JEWELLERY_BILL,
                    "Chandni Jewellers",
                    "Silver Articles & Coins",
                    gst("08AAFFC3321Q1Z"),
                    "CJ-55",
                    "02/12/2027",
                    "2027-12-02",
                    listOf(L("Silver coin 10 g 999", 40, "pcs", 1_150), L("Pooja thali silver", 1, "pcs", 18_600)),
                    1,
                ),
                hindi(
                    "सोने का बिल",
                    ScanKind.JEWELLERY_BILL,
                    "सोनी ज्वेलर्स",
                    "हॉलमार्क सोना व चाँदी के आभूषण",
                    "207",
                    "20/11/2027",
                    "2027-11-20",
                    listOf(L("सोने की अंगूठी", 2, "नग", 38_500), L("चाँदी की पायल", 3, "नग", 4_200)),
                ),
                till(
                    "jewellery repair slip",
                    ScanKind.JEWELLERY_BILL,
                    "Kalash Jewellers",
                    "Gold · Silver · Diamond",
                    "R-18",
                    "28/11/2027",
                    "2027-11-28",
                    listOf(L("Ring polish gold", 2, "", 650), L("Chain repair silver", 1, "", 480)),
                ),
                paper("diamond ring invoice", ScanKind.JEWELLERY_BILL) {
                    middle("Noor Diamonds & Jewellers", 42, true)
                    gap()
                    pair("Invoice # ND-900", "24 Oct 2027")
                    gap()
                    cols(50 to "Item", -620 to "Qty", -950 to "Amount", bold = true)
                    cols(50 to "Solitaire ring 18K gold", -620 to "1", -950 to "85,000")
                    cols(50 to "Certificate and hallmark", -620 to "1", -950 to "1,500")
                    item("Solitaire ring 18K gold", "1", "85000")
                    item("Certificate and hallmark", "1", "1500")
                    gap()
                    pair("Grand Total", "₹86,500", 30, true)
                    fact(
                        "vendor" to "Noor Diamonds & Jewellers",
                        "invoice" to "ND-900",
                        "date" to "2027-10-24",
                        "total" to "86500",
                    )
                },
                // ---- clothing
                invoice(
                    "wedding clothes",
                    ScanKind.CLOTHING_BILL,
                    "Zardozi Atelier",
                    "Bridal Lehenga & Sherwani Boutique",
                    gst("09AAGFZ2211R1Z"),
                    "ZA-341",
                    "07/10/2027",
                    "2027-10-07",
                    listOf(
                        L("Bridal lehenga red", 1, "pcs", 68_000),
                        L("Dupatta zari", 2, "pcs", 4_500),
                        L("Sherwani ivory", 1, "pcs", 32_000),
                    ),
                    6,
                ),
                till(
                    "sarees from the market",
                    ScanKind.CLOTHING_BILL,
                    "Kala Niketan Sarees",
                    "Silk · Cotton · Fancy Sarees",
                    "4471",
                    "30/10/2027",
                    "2027-10-30",
                    listOf(L("Banarasi silk saree", 4, "", 6_800), L("Cotton suit piece", 6, "", 950)),
                    1_200,
                ),
                hindi(
                    "कपड़ों का बिल",
                    ScanKind.CLOTHING_BILL,
                    "लक्ष्मी वस्त्र भंडार",
                    "साड़ी, लहंगा व सूट",
                    "1288",
                    "02/11/2027",
                    "2027-11-02",
                    listOf(L("साड़ी सिल्क", 5, "नग", 4_200), L("शेरवानी कपड़ा", 12, "मीटर", 850)),
                ),
                paper("tailor's slip", ScanKind.CLOTHING_BILL) {
                    middle("Perfect Tailors", 40, true)
                    middle("Suits & Sherwani Specialist", 24)
                    gap()
                    pair("Bill No 676", "Date: 19/11/2027")
                    gap()
                    pair("Suit stitching 3 x 4,500", "13,500")
                    pair("Kurta stitching 5 x 700", "3,500")
                    item("Suit stitching", "3", "13500")
                    item("Kurta stitching", "5", "3500")
                    gap()
                    pair("Total", "17,000", 30, true)
                    pair("Advance", "7,000")
                    pair("Balance", "10,000")
                    fact(
                        "vendor" to "Perfect Tailors",
                        "invoice" to "676",
                        "date" to "2027-11-19",
                        "total" to "17000",
                        "paid" to "7000",
                        "open" to "10000",
                    )
                },
                invoice(
                    "shoes and turbans",
                    ScanKind.CLOTHING_BILL,
                    "Rajwada Fashion House",
                    "Safa, Juttis & Accessories",
                    gst("08AADCR6001S1Z"),
                    "RF/27/19",
                    "05.12.2027",
                    "2027-12-05",
                    listOf(L("Safa turban set", 25, "pcs", 450), L("Embroidered juttis", 12, "pair", 1_100)),
                    6,
                ),
                // ---- quotations
                paper("decorator's quotation", ScanKind.QUOTATION) {
                    middle("Noor Floral & Mandap", 42, true)
                    middle("QUOTATION", 32, true)
                    gap()
                    pair("Quote No: Q-88", "Date: 12/09/2027")
                    left("Valid until 30/09/2027")
                    gap()
                    cols(50 to "Particulars", -950 to "Amount", bold = true)
                    cols(50 to "Mandap with marigold", -950 to "85,000")
                    cols(50 to "Stage backdrop", -950 to "42,000")
                    cols(50 to "Entrance gate flowers", -950 to "18,000")
                    item("Mandap with marigold", "", "85000")
                    item("Stage backdrop", "", "42000")
                    item("Entrance gate flowers", "", "18000")
                    gap()
                    pair("Total", "₹1,45,000", 30, true)
                    fact(
                        "vendor" to "Noor Floral & Mandap",
                        "date" to "2027-09-12",
                        "valid" to "2027-09-30",
                        "total" to "145000",
                    )
                },
                paper("tent house estimate", ScanKind.QUOTATION) {
                    middle("Royal Tent House", 42, true)
                    middle("ESTIMATE", 30, true)
                    gap()
                    pair("Estimate for wedding", "Date 02/10/2027")
                    gap()
                    cols(50 to "Item", -560 to "Qty", -740 to "Rate", -950 to "Amount", bold = true)
                    cols(50 to "Shamiana 40 x 60", -560 to "2", -740 to "28,000", -950 to "56,000")
                    cols(50 to "Chairs with cover", -560 to "400", -740 to "22", -950 to "8,800")
                    cols(50 to "Generator 62 kVA", -560 to "2", -740 to "14,000", -950 to "28,000")
                    item("Chairs with cover", "400", "8800")
                    item("Generator 62 kVA", "2", "28000")
                    gap()
                    pair("Total Amount", "92,800", 28, true)
                    fact("vendor" to "Royal Tent House", "date" to "2027-10-02", "total" to "92800")
                },
                paper("photographer's quote", ScanKind.QUOTATION) {
                    middle("Frame Story Studio", 42, true)
                    middle("Quotation for photography", 28)
                    gap()
                    left("Date: 5 Sep 2027")
                    gap()
                    pair("Candid photography 3 days", "90,000")
                    pair("Cinematic video", "75,000")
                    pair("Album 40 sheets", "18,000")
                    item("Cinematic video", "", "75000")
                    gap()
                    pair("Grand Total", "Rs. 1,83,000", 30, true)
                    left("Advance 40% on booking")
                    fact("vendor" to "Frame Story Studio", "date" to "2027-09-05", "total" to "183000")
                },
                paper("कोटेशन", ScanKind.QUOTATION, Script.HINDI) {
                    middle("मधुर साउंड एंड लाइट", 42, true)
                    middle("कोटेशन", 32, true)
                    gap()
                    left("दिनांक: 15/09/2027")
                    gap()
                    cols(50 to "विवरण", -950 to "राशि", bold = true)
                    cols(50 to "डीजे साउंड दो रात", -950 to "36,000")
                    cols(50 to "स्टेज लाइट", -950 to "22,000")
                    item("डीजे साउंड दो रात", "", "36000")
                    item("स्टेज लाइट", "", "22000")
                    gap()
                    pair("कुल योग", "₹58,000", 30, true)
                    fact("vendor" to "मधुर साउंड एंड लाइट", "date" to "2027-09-15", "total" to "58000")
                },
                // ---- contracts
                paper("banquet agreement", ScanKind.CONTRACT) {
                    middle("AGREEMENT", 40, true)
                    middle("Gomti Banquet Lawn", 34, true)
                    gap()
                    left("Date: 14/08/2027")
                    left("This agreement is made between the first party and the")
                    left("second party on the terms and conditions given below.")
                    gap()
                    pair("Total Amount", "₹4,50,000", 28, true)
                    pair("Advance on booking", "1,50,000")
                    pair("Second instalment before the event", "2,00,000")
                    pair("Balance on the day", "1,00,000")
                    gap()
                    left("Cancellation: advance is not refundable within 30 days.")
                    fact("date" to "2027-08-14", "total" to "450000")
                },
                paper("caterer's contract", ScanKind.CONTRACT) {
                    middle("Royal Marquee Catering", 40, true)
                    middle("Terms and Conditions of Agreement", 28)
                    gap()
                    left("Date 20 Aug 2027")
                    left("1. The first party shall serve 500 plates at ₹330 per plate.")
                    left("2. Cancellation charges apply as agreed hereby.")
                    gap()
                    pair("Contract value total", "₹1,65,000", 28, true)
                    pair("Advance", "50,000")
                    fact("vendor" to "Royal Marquee Catering", "date" to "2027-08-20", "total" to "165000")
                },
                paper("अनुबंध", ScanKind.CONTRACT, Script.HINDI) {
                    middle("अनुबंध", 40, true)
                    middle("आनंद मैरिज लॉन", 34, true)
                    gap()
                    left("दिनांक: 01/09/2027")
                    left("दोनों पक्ष नीचे लिखी शर्तें मानते हैं।")
                    gap()
                    pair("कुल राशि", "₹3,25,000", 28, true)
                    pair("अग्रिम", "1,00,000")
                    fact("date" to "2027-09-01", "total" to "325000")
                },
                // ---- receipts
                receipt(
                    "money receipt of the caterer",
                    "Royal Spice Caterers",
                    "R-1204",
                    "02/11/2027",
                    "2027-11-02",
                    "Rohan Sharma",
                    50_000,
                    "fifty thousand",
                    "advance for catering",
                    "cheque",
                ),
                receipt(
                    "money receipt of the lawn",
                    "Gomti Banquet Lawn",
                    "771",
                    "16/08/2027",
                    "2027-08-16",
                    "Aarav Sharma",
                    150_000,
                    "one lakh fifty thousand",
                    "booking of lawn",
                    "NEFT",
                ),
                receipt(
                    "small receipt",
                    "Perfect Tailors",
                    "94",
                    "11/11/2027",
                    "2027-11-11",
                    "Meera Nair",
                    7_000,
                    "seven thousand",
                    "stitching advance",
                    "cash",
                ),
                paper("रसीद", ScanKind.PAYMENT_RECEIPT, Script.HINDI) {
                    middle("शर्मा कैटरर्स", 42, true)
                    middle("रसीद", 32, true)
                    gap()
                    pair("रसीद नं. 45", "दिनांक 25/11/2027")
                    gap()
                    left("श्री रोहन शर्मा से प्राप्त हुए")
                    left("रुपये चालीस हज़ार मात्र")
                    gap()
                    left("₹40,000/-", 40, true)
                    fact("vendor" to "शर्मा कैटरर्स", "invoice" to "45", "date" to "2027-11-25", "amount" to "40000")
                },
                receipt(
                    "receipt of the band",
                    "Punjab Brass Band",
                    "B-52",
                    "20-11-2027",
                    "2027-11-20",
                    "Family Mehta",
                    21_500,
                    "twenty one thousand five hundred",
                    "baraat music",
                    "UPI",
                ),
                // ---- payment apps
                upi(
                    "payment to the caterer",
                    "Google Pay",
                    45_000,
                    "Royal Spice Hospitality",
                    "royalspice@okicici",
                    "436289104412",
                    "27 Nov 2027, 7:42 pm",
                    "2027-11-27",
                    "Completed",
                ),
                upi(
                    "payment to the florist",
                    "PhonePe",
                    12_500,
                    "Noor Floral",
                    "noorfloral@ybl",
                    "430811902241",
                    "21/11/2027 11:05 am",
                    "2027-11-21",
                ),
                upi(
                    "payment to the tent house",
                    "Paytm",
                    125_000,
                    "Royal Tent House",
                    "royaltent@paytm",
                    "436190821445",
                    "03 Dec 2027, 4:18 PM",
                    "2027-12-03",
                    "Paid successfully",
                ),
                upi(
                    "small payment",
                    "BHIM",
                    851,
                    "Metro Provision Store",
                    "metrostore@upi",
                    "431902774410",
                    "08-11-2027 09:31 AM",
                    "2027-11-08",
                ),
                upi(
                    "a payment that failed",
                    "PhonePe",
                    30_000,
                    "Zaika Caterers",
                    "zaika@ybl",
                    "439900112233",
                    "10 Dec 2027, 1:20 pm",
                    "2027-12-10",
                    "Payment failed",
                ),
                upi(
                    "हिन्दी भुगतान पर्ची",
                    "PhonePe",
                    18_500,
                    "शर्मा कैटरर्स",
                    "sharmacater@ybl",
                    "432211009876",
                    "28/11/2027 06:15 pm",
                    "2027-11-28",
                    "भुगतान सफल",
                    true,
                ),
                upi(
                    "payment to the photographer",
                    "Google Pay",
                    73_200,
                    "Frame Story Studio",
                    "framestory@okhdfcbank",
                    "437755661122",
                    "30 Nov 2027, 10:00 am",
                    "2027-11-30",
                    "Completed",
                ),
                // ---- bank statements
                statement(
                    "bank statement with debit and credit",
                    listOf(
                        Triple("01/11/2027", "UPI/430811902241/Noor Floral", -12_500),
                        Triple("03/11/2027", "NEFT HDFCN27110398 Salary", 85_000),
                        Triple("08/11/2027", "UPI/431902774410/Metro Provision", -851),
                        Triple("16/11/2027", "ATM WDL Hazratganj", -20_000),
                        Triple("27/11/2027", "UPI/436289104412/Royal Spice", -45_000),
                    ),
                    210_000,
                ),
                statement(
                    "statement of the joint account",
                    listOf(
                        Triple("02/12/2027", "IMPS 433300221144 Family transfer", 200_000),
                        Triple("03/12/2027", "UPI/436190821445/Royal Tent", -125_000),
                        Triple("05/12/2027", "CHQ PAID 000124 Lawn", -150_000),
                    ),
                    340_500,
                ),
                statement(
                    "short statement",
                    listOf(
                        Triple("20/11/2027", "UPI/437755661122/Frame Story", -73_200),
                        Triple("21/11/2027", "INT CREDIT", 412),
                    ),
                    98_000,
                ),
                // ---- shopping lists
                paper("halwai's list", ScanKind.GROCERY_LIST, Script.MIXED) {
                    middle("Halwai list - Reception", 32, true)
                    gap()
                    for ((n, q, u) in
                        listOf(
                            Triple("Maida", "40", "kg"),
                            Triple("Besan", "15", "kg"),
                            Triple("Desi ghee", "2", "tin"),
                            Triple("Paneer", "35", "kg"),
                            Triple("Khoya", "20", "kg"),
                            Triple("Haldi", "2", "kg"),
                        )) {
                        left("$n - $q $u", 28)
                        item(n, q, "")
                    }
                },
                paper("सामान की सूची", ScanKind.GROCERY_LIST, Script.HINDI) {
                    middle("सामान की सूची", 36, true)
                    gap()
                    for ((n, q, u) in
                        listOf(
                            Triple("चीनी", "50", "किलो"),
                            Triple("बासमती चावल", "80", "किलो"),
                            Triple("आलू", "100", "किलो"),
                            Triple("प्याज", "60", "किलो"),
                            Triple("सरसों तेल", "3", "टिन"),
                            Triple("दूध", "120", "लीटर"),
                        )) {
                        left("$n $q $u", 30)
                        item(n, q, "")
                    }
                },
                paper("grocery list in English", ScanKind.GROCERY_LIST) {
                    middle("Grocery list", 34, true)
                    gap()
                    listOf(
                            Triple("Basmati rice", "100", "kg"),
                            Triple("Refined oil", "6", "tins"),
                            Triple("Tomato", "45", "kg"),
                            Triple("Green peas", "25", "kg"),
                            Triple("Milk", "80", "litre"),
                        )
                        .forEachIndexed { i, (n, q, u) ->
                            left("${i + 1}. $q $u $n", 28)
                            item(n, q, "")
                        }
                },
                paper("देवनागरी अंकों की सूची", ScanKind.GROCERY_LIST, Script.HINDI) {
                    middle("हलवाई का सामान", 34, true)
                    gap()
                    for ((n, q, u) in
                        listOf(
                            Triple("मैदा", "२५", "किलो"),
                            Triple("काजू", "५", "किलो"),
                            Triple("इलायची", "५००", "ग्राम"),
                        )) {
                        left("$n $q $u", 30)
                        item(n, q.map { '0' + (it - '०') }.joinToString(""), "")
                    }
                },
                paper("two columns of vegetables", ScanKind.GROCERY_LIST) {
                    middle("Sabzi list", 34, true)
                    gap()
                    for ((a, b) in
                        listOf(
                            "Aloo 80 kg" to "Tamatar 50 kg",
                            "Pyaaz 60 kg" to "Matar 30 kg",
                            "Gobhi 40 kg" to "Adrak 5 kg",
                        )) {
                        cols(60 to a, 560 to b, size = 28)
                        for (t in listOf(a, b)) t.split(' ').let { item(it[0], it[1], "") }
                    }
                },
                // ---- guests
                paper("guest list", ScanKind.GUEST_LIST) {
                    middle("Guest list", 34, true)
                    gap()
                    for ((n, c, p) in
                        listOf(
                            Triple("Sharma family", "4", "98390 11223"),
                            Triple("Dr. Kulkarni", "2", "94150 33445"),
                            Triple("Siddiqui family", "5", "99350 55667"),
                            Triple("Mr. Thomas George", "3", "97210 77889"),
                        )) {
                        cols(50 to n, 520 to c, 640 to p, size = 26)
                        item(n, c, "")
                    }
                },
                paper("मेहमान सूची", ScanKind.GUEST_LIST, Script.HINDI) {
                    middle("मेहमान सूची", 36, true)
                    gap()
                    for ((n, c) in listOf("वर्मा परिवार" to "6", "मामा जी" to "4", "पड़ोसी गुप्ता जी" to "3")) {
                        cols(50 to n, 600 to c, size = 30)
                        item(n, c, "")
                    }
                },
                paper("numbered guest list", ScanKind.GUEST_LIST) {
                    middle("List of guests - Sangeet", 32, true)
                    gap()
                    listOf("Kapoor family" to "5", "Anita Desai" to "2", "College friends" to "12").forEachIndexed {
                        i,
                        (n, c) ->
                        cols(50 to "${i + 1}. $n", 620 to c, size = 26)
                        item(n, c, "")
                    }
                },
                // ---- invitations
                paper("wedding invitation", ScanKind.INVITATION) {
                    gap(40)
                    middle("Wedding Invitation", 40, true)
                    middle("We cordially invite you to the wedding of", 26)
                    middle("Aarav & Meera", 44, true)
                    gap()
                    middle("12 December 2027", 32)
                    middle("Heritage Palace, Lucknow", 26)
                    middle("RSVP Sharma Family", 24)
                    fact("date" to "2027-12-12")
                },
                paper("शुभ विवाह", ScanKind.INVITATION, Script.HINDI) {
                    gap(40)
                    middle("शुभ विवाह", 48, true)
                    middle("आप सादर आमंत्रित हैं", 30)
                    gap()
                    middle("राहुल एवं प्रिया", 42, true)
                    middle("14 दिसंबर 2027", 32)
                    middle("आनंद लॉन, कानपुर", 26)
                    fact("date" to "2027-12-14")
                },
                // ---- envelopes
                envelope(
                    "envelope in English",
                    Script.ENGLISH,
                    "With best compliments from",
                    "Sharma Family",
                    "Kanpur",
                    5_100,
                ),
                envelope(
                    "envelope in Hindi",
                    Script.HINDI,
                    "शुभकामनाओं सहित",
                    "श्रीमती कमला वर्मा",
                    "प्रयागराज",
                    2_100,
                ),
                envelope(
                    "envelope of an uncle",
                    Script.ENGLISH,
                    "Best wishes from",
                    "Dr. Suresh Kulkarni",
                    "Pune",
                    11_000,
                    "Rs. ",
                ),
                envelope("shagun envelope", Script.MIXED, "Shagun शगुन", "Mehta Parivar", "Delhi", 1_100),
                // ---- marriage papers
                paper("nikahnama", ScanKind.NIKAHNAMA) {
                    middle("NIKAHNAMA", 44, true)
                    gap()
                    pair("Serial No: 2027/318", "Date: 12/12/2027")
                    gap()
                    left("Name of the groom ____________")
                    left("Name of the bride ____________")
                    left("Name of the Qazi ____________")
                    left("Wakeel ____________")
                    fact("date" to "2027-12-12")
                },
                paper("निकाहनामा", ScanKind.NIKAHNAMA, Script.HINDI) {
                    middle("निकाहनामा", 46, true)
                    gap()
                    left("दिनांक: 13/12/2027", 28)
                    left("दूल्हे का नाम ____________", 28)
                    left("काज़ी ____________", 28)
                    left("वकील ____________", 28)
                    fact("date" to "2027-12-13")
                },
                paper("mahr agreement", ScanKind.MAHR_AGREEMENT) {
                    middle("Mahr Agreement", 40, true)
                    middle("Deed of dower", 28)
                    gap()
                    left("Date: 12/12/2027")
                    left("Mahr agreed ₹2,00,000 of which prompt ₹75,000")
                    left("and deferred as stated between both.")
                    fact("date" to "2027-12-12")
                },
                // ---- loose notes
                paper("note of small expenses", ScanKind.HANDWRITTEN) {
                    left("Milkman 1,250", 32)
                    left("Driver Raju 800", 32)
                    left("Decoration lights 6,500", 32)
                    pair("Total", "8,550", 34, true)
                    item("Milkman", "", "1250")
                    item("Decoration lights", "", "6500")
                    fact("total" to "8550")
                },
                paper("कच्ची पर्ची", ScanKind.HANDWRITTEN, Script.HINDI) {
                    left("बिल 12/11/2027", 30)
                    left("ढोल वाला 4,000", 32)
                    left("गाड़ी भाड़ा 1,800", 32)
                    pair("कुल", "5,800", 34, true)
                    fact("total" to "5800", "date" to "2027-11-12")
                },
                paper("counter slip", ScanKind.HANDWRITTEN) {
                    left("Bill 3 Dec 2027", 30)
                    pair("Ice 10 x 60", "600", 30)
                    pair("Paper cups 5 x 120", "600", 30)
                    pair("Total", "1,200", 34, true)
                    item("Ice", "10", "600")
                    fact("total" to "1200", "date" to "2027-12-03")
                },
            )
            .mapIndexed { i, p ->
                Sample(i + 1, p.title, p.kind, p.script, p.y + 50, p.prints, p.facts, p.items, p.entries)
            }

    private fun statement(title: String, moves: List<Triple<String, String, Int>>, opening: Long) =
        paper(title, ScanKind.BANK_STATEMENT) {
            middle("Statement of Account", 36, true)
            left("Account No XXXXXX4812", 24)
            gap()
            cols(
                50 to "Date",
                210 to "Narration",
                -620 to "Withdrawal",
                -780 to "Deposit",
                -950 to "Balance",
                size = 22,
                bold = true,
            )
            cols(210 to "Opening Balance", -950 to rs(opening) + ".00", size = 20)
            var b = opening
            for ((d, n, v) in moves) {
                b += v
                cols(
                    50 to d,
                    210 to n,
                    (if (v < 0) -620 else -780) to rs(kotlin.math.abs(v.toLong())) + ".00",
                    -950 to rs(b) + ".00",
                    size = 20,
                )
            }
            cols(210 to "Closing Balance", -950 to rs(b) + ".00", size = 20)
            entries = moves.size
            fact(
                "out" to moves.filter { it.third < 0 }.sumOf { -it.third }.toString(),
                "into" to moves.filter { it.third > 0 }.sumOf { it.third }.toString(),
            )
        }
}
