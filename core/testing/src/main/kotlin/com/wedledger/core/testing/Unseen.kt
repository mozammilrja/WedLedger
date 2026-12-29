package com.wedledger.core.testing

import com.wedledger.core.model.ScanKind
import com.wedledger.core.reading.Gstin

/**
 * 48 documents nobody tuned the reader on. A separate test agent wrote them one by one from general knowledge of Indian
 * bills, lists and payment screens, without having seen the reader or the other samples. Every shop, person, address,
 * number and UPI id is made up.
 */
object Unseen {
    private fun gst(first14: String) = first14 + Gstin.check(first14)

    private fun paper(title: String, kind: ScanKind, script: Script = Script.ENGLISH, f: Paper.() -> Unit) =
        Paper(title, kind, script).apply(f)

    val ALL: List<Sample> =
        listOf(
                // Groceries
                paper("Supermarket till slip", ScanKind.GROCERY_BILL) {
                    middle("KHUSHBAGH SUPERMART", 38, true)
                    middle("Booth 18, Inner Market, Sector 9, Panchkula 134109", 22)
                    middle("Ph 0172-2016140  Customer Care 67210 44385", 22)
                    middle("GSTIN: " + gst("06AAKFK7316R1Z"), 22)
                    middle("FSSAI 10827004000316", 20)
                    gap(10)
                    middle("TAX INVOICE", 24, true)
                    pair("Bill No: KS2-041877", "14/11/27  18:52", 22)
                    pair("Cashier: Reena", "Counter: 2", 22)
                    left("------------------------------------------------------------------------------", 22)
                    cols(50 to "HSN", -450 to "Qty", -700 to "Rate", -950 to "Amount", size = 22)
                    left("------------------------------------------------------------------------------", 22)
                    left("BASMATI RICE CLASSIC 5KG", 23)
                    cols(50 to "1006", -450 to "4.000", -700 to "612.00", -950 to "2448.00", size = 23)
                    left("SUNFLOWER OIL POUCH 1L", 23)
                    cols(50 to "1512", -450 to "12.000", -700 to "148.00", -950 to "1776.00", size = 23)
                    left("SUGAR LOOSE", 23)
                    cols(50 to "1701", -450 to "7.500", -700 to "46.00", -950 to "345.00", size = 23)
                    left("COW GHEE JAR 1L", 23)
                    cols(50 to "0405", -450 to "3.000", -700 to "655.00", -950 to "1965.00", size = 23)
                    left("TEA LEAF PREMIUM 1KG", 23)
                    cols(50 to "0902", -450 to "2.000", -700 to "513.00", -950 to "1026.00", size = 23)
                    left("PAPER NAPKIN 100 PCS", 23)
                    cols(50 to "4818", -450 to "15.000", -700 to "38.00", -950 to "570.00", size = 23)
                    left("DISHWASH GEL 750ML", 23)
                    cols(50 to "3402", -450 to "2.000", -700 to "187.00", -950 to "374.00", size = 23)
                    left("------------------------------------------------------------------------------", 22)
                    pair("Items: 7   Qty: 45.500", "8504.00", 23)
                    pair("NET PAYABLE", "Rs. 8504.00", 32, true)
                    pair("Paid by UPI", "8504.00", 23)
                    gap(14)
                    cols(50 to "GST %", -380 to "Taxable", -600 to "CGST", -820 to "SGST", size = 20)
                    cols(50 to "5.00", -380 to "7200.00", -600 to "180.00", -820 to "180.00", size = 20)
                    cols(50 to "18.00", -380 to "800.00", -600 to "72.00", -820 to "72.00", size = 20)
                    gap(14)
                    middle("You saved Rs. 596.00 on MRP", 24, true)
                    middle("All prices include GST. Exchange within 7 days with this bill.", 20)
                    middle("Thank you! Visit again", 22)
                    fact(
                        "vendor" to "KHUSHBAGH SUPERMART",
                        "gstin" to gst("06AAKFK7316R1Z"),
                        "invoice" to "KS2-041877",
                        "date" to "2027-11-14",
                        "total" to "8504",
                        "paid" to "8504",
                    )
                    item("BASMATI RICE CLASSIC 5KG", "4", "2448")
                    item("SUNFLOWER OIL POUCH 1L", "12", "1776")
                    item("SUGAR LOOSE", "7.5", "345")
                    item("COW GHEE JAR 1L", "3", "1965")
                    item("TEA LEAF PREMIUM 1KG", "2", "1026")
                    item("PAPER NAPKIN 100 PCS", "15", "570")
                    item("DISHWASH GEL 750ML", "2", "374")
                },
                paper("Wholesaler's computer invoice", ScanKind.GROCERY_BILL) {
                    pair("Tax Invoice", "(ORIGINAL FOR RECIPIENT)", 22, true)
                    gap(10)
                    left("SRI KODANDA TRADERS", 32, true)
                    left("No. 214, APMC Yard, Tumakuru, Karnataka - 572103", 22)
                    left("GSTIN/UIN: " + gst("29ABZFS4820K1Z") + "   State Code: 29", 22)
                    left("Contact: 0816-2014419, 64470 18352", 22)
                    gap(14)
                    pair("Invoice No.: SKT/1186/27-28", "Dated: 05-Nov-2027", 23)
                    left("Buyer: Harshavardhan B., Kyathasandra, Tumakuru", 23)
                    gap(14)
                    cols(
                        50 to "Sl",
                        92 to "Description of Goods",
                        440 to "HSN",
                        -570 to "GST",
                        -690 to "Quantity",
                        -800 to "Rate",
                        -950 to "Amount",
                        size = 21,
                        bold = true,
                    )
                    cols(
                        50 to "1",
                        92 to "Sona Masoori Rice 25 Kg Bag",
                        440 to "1006",
                        -570 to "5%",
                        -690 to "8 Bag",
                        -800 to "1,475.00",
                        -950 to "11,800.00",
                        size = 21,
                    )
                    cols(
                        50 to "2",
                        92 to "Toor Dal Premium",
                        440 to "0713",
                        -570 to "0%",
                        -690 to "30 Kg",
                        -800 to "142.00",
                        -950 to "4,260.00",
                        size = 21,
                    )
                    cols(
                        50 to "3",
                        92 to "Urad Dal Gola",
                        440 to "0713",
                        -570 to "0%",
                        -690 to "15 Kg",
                        -800 to "128.00",
                        -950 to "1,920.00",
                        size = 21,
                    )
                    cols(
                        50 to "4",
                        92 to "Groundnut Oil 15 Kg Tin",
                        440 to "1508",
                        -570 to "5%",
                        -690 to "3 Tin",
                        -800 to "2,840.00",
                        -950 to "8,520.00",
                        size = 21,
                    )
                    cols(
                        50 to "5",
                        92 to "Jaggery Cubes",
                        440 to "1701",
                        -570 to "0%",
                        -690 to "20 Kg",
                        -800 to "62.00",
                        -950 to "1,240.00",
                        size = 21,
                    )
                    cols(
                        50 to "6",
                        92 to "Byadgi Chilli Dry",
                        440 to "0904",
                        -570 to "5%",
                        -690 to "6 Kg",
                        -800 to "315.00",
                        -950 to "1,890.00",
                        size = 21,
                    )
                    gap(8)
                    cols(-950 to "29,630.00", size = 21)
                    cols(-440 to "Output CGST 2.5%", -950 to "555.25", size = 21)
                    cols(-440 to "Output SGST 2.5%", -950 to "555.25", size = 21)
                    cols(-440 to "Round Off", -950 to "0.50", size = 21)
                    cols(92 to "Total", -950 to "₹ 30,741.00", size = 24, bold = true)
                    gap(10)
                    left("Amount Chargeable (in words)", 20)
                    left("INR Thirty Thousand Seven Hundred Forty One Only", 23, true)
                    gap(10)
                    cols(
                        50 to "HSN/SAC",
                        -330 to "Taxable Value",
                        -520 to "CGST 2.5%",
                        -710 to "SGST 2.5%",
                        -950 to "Total Tax",
                        size = 20,
                        bold = true,
                    )
                    cols(
                        50 to "1006",
                        -330 to "11,800.00",
                        -520 to "295.00",
                        -710 to "295.00",
                        -950 to "590.00",
                        size = 20,
                    )
                    cols(50 to "0713", -330 to "6,180.00", size = 20)
                    cols(
                        50 to "1508",
                        -330 to "8,520.00",
                        -520 to "213.00",
                        -710 to "213.00",
                        -950 to "426.00",
                        size = 20,
                    )
                    cols(50 to "1701", -330 to "1,240.00", size = 20)
                    cols(50 to "0904", -330 to "1,890.00", -520 to "47.25", -710 to "47.25", -950 to "94.50", size = 20)
                    cols(
                        50 to "Total",
                        -330 to "29,630.00",
                        -520 to "555.25",
                        -710 to "555.25",
                        -950 to "1,110.50",
                        size = 20,
                        bold = true,
                    )
                    gap(10)
                    left("Bank: Kuntala Co-operative Bank, A/c 004112000386, IFSC KNTL0000041", 20)
                    left("We declare that this invoice shows the actual price of the goods.", 20)
                    pair("Customer's Signature", "for SRI KODANDA TRADERS", 20)
                    fact(
                        "vendor" to "SRI KODANDA TRADERS",
                        "gstin" to gst("29ABZFS4820K1Z"),
                        "invoice" to "SKT/1186/27-28",
                        "date" to "2027-11-05",
                        "total" to "30741",
                    )
                    item("Sona Masoori Rice 25 Kg Bag", "8", "11800")
                    item("Toor Dal Premium", "30", "4260")
                    item("Urad Dal Gola", "15", "1920")
                    item("Groundnut Oil 15 Kg Tin", "3", "8520")
                    item("Jaggery Cubes", "20", "1240")
                    item("Byadgi Chilli Dry", "6", "1890")
                },
                paper("Dry fruit shop cash memo", ScanKind.GROCERY_BILL) {
                    pair("GSTIN " + gst("08CQVPS2964N1Z") + " (Composition)", "Mob. 98765 43210, 66021 38470", 20)
                    gap(6)
                    middle("CASH MEMO", 22, true)
                    middle("Zafrani Mewa Ghar", 46, true)
                    middle("Dry Fruits, Spices & Gift Packs - Since 1974", 24)
                    middle("611, Gali Kesariyan, Old City, Jaipur - 302003", 22)
                    gap(16)
                    pair("No. 3392", "Date 9.10.27", 26, true)
                    left("M/s Rukhsar Siddiqui, Adarsh Nagar", 24)
                    gap(12)
                    cols(50 to "Qty", 200 to "Particulars", -740 to "Rate", -950 to "Amount", bold = true)
                    cols(50 to "5 kg", 200 to "Badam giri", -740 to "860", -950 to "4,300.00")
                    cols(50 to "4 kg", 200 to "Kaju W320", -740 to "920", -950 to "3,680.00")
                    cols(50 to "3 kg", 200 to "Kishmish green long", -740 to "480", -950 to "1,440.00")
                    cols(50 to "1.5 kg", 200 to "Pista salted", -740 to "1,240", -950 to "1,860.00")
                    cols(50 to "500 gm", 200 to "Elaichi 8 mm", -740 to "3,100/kg", -950 to "1,550.00")
                    cols(50 to "10 gm", 200 to "Kesar", -740 to "310/gm", -950 to "3,100.00")
                    cols(50 to "40 pcs", 200 to "Velvet gift box, 4 part", -740 to "135", -950 to "5,400.00")
                    gap(12)
                    cols(-740 to "Total", -950 to "21,330.00")
                    cols(-740 to "Less discount", -950 to "1,330.00")
                    cols(
                        50 to "Rupees Twenty Thousand only",
                        -740 to "Net Rs.",
                        -950 to "20,000.00",
                        size = 25,
                        bold = true,
                    )
                    gap(16)
                    left("Subject to Jaipur jurisdiction. Goods once sold will not be taken back.", 20)
                    pair("E. & O. E.", "For Zafrani Mewa Ghar", 22)
                    fact(
                        "vendor" to "Zafrani Mewa Ghar",
                        "gstin" to gst("08CQVPS2964N1Z"),
                        "invoice" to "3392",
                        "date" to "2027-10-09",
                        "total" to "20000",
                    )
                    item("Badam giri", "5", "4300")
                    item("Kaju W320", "4", "3680")
                    item("Kishmish green long", "3", "1440")
                    item("Pista salted", "1.5", "1860")
                    item("Elaichi 8 mm", "500", "1550")
                    item("Kesar", "10", "3100")
                    item("Velvet gift box, 4 part", "40", "5400")
                },
                paper("Dairy bill for a marriage order", ScanKind.GROCERY_BILL) {
                    left("DHENUPRIYA DAIRY FARM", 36, true)
                    left("Gat No. 77, Makhmalabad Shivar, Nashik 422003", 22)
                    left("Contact 64510 29938 / 65882 70416", 22)
                    gap(16)
                    pair("Bill no. 218", "18 Nov 2027", 26)
                    left("Name: Shinde, order for Swarajya Lawns", 24)
                    gap(12)
                    cols(50 to "Paneer fresh", 360 to "18 kg x 340", -800 to "6,120")
                    cols(50 to "Dahi in matka", 360 to "25 kg x 90", -800 to "2,250")
                    cols(50 to "Full cream milk", 360 to "60 ltr x 72", -800 to "4,320")
                    cols(50 to "White butter", 360 to "4 kg x 560", -800 to "2,240")
                    cols(50 to "Khoya", 360 to "12 kg x 380", -800 to "4,560")
                    cols(50 to "Kesar shrikhand", 360 to "15 kg x 260", -800 to "3,900")
                    gap(12)
                    cols(360 to "Total", -800 to "23,390")
                    cols(360 to "Tempo charges", -800 to "450")
                    cols(360 to "Old balance", -800 to "1,160")
                    cols(360 to "Total payable", -800 to "Rs 25,000/-", size = 28, bold = true)
                    cols(360 to "Cash received", -800 to "Rs 10,000/-")
                    cols(360 to "Balance", -800 to "Rs 15,000/-", size = 28, bold = true)
                    gap(16)
                    left("Empty cans to be returned within 2 days.", 22)
                    pair("Receiver's sign", "For Dhenupriya Dairy Farm", 22)
                    fact(
                        "vendor" to "DHENUPRIYA DAIRY FARM",
                        "invoice" to "218",
                        "date" to "2027-11-18",
                        "total" to "25000",
                        "paid" to "10000",
                        "open" to "15000",
                    )
                    item("Paneer fresh", "18", "6120")
                    item("Dahi in matka", "25", "2250")
                    item("Full cream milk", "60", "4320")
                    item("White butter", "4", "2240")
                    item("Khoya", "12", "4560")
                    item("Kesar shrikhand", "15", "3900")
                },
                paper("Kirana shop bill with Devanagari digits", ScanKind.GROCERY_BILL, Script.HINDI) {
                    pair("नकद / उधार बिल", "मो. ६४२१० ३३८७५", 22)
                    middle("॥ श्री गणेशाय नमः ॥", 22)
                    middle("सत्यवती किराना भंडार", 44, true)
                    middle("गोपालबाग बाज़ार, उज्जैन ४५६००६", 24)
                    gap(16)
                    pair("बिल क्रमांक ५६७", "दिनांक ०७/११/२७", 26)
                    left("श्रीमान दिनेश पाटीदार, चिंतामण रोड", 24)
                    gap(12)
                    cols(50 to "क्र.", 124 to "सामान", -560 to "मात्रा", -720 to "दर", -950 to "रकम", bold = true)
                    cols(50 to "१", 124 to "शक्कर", -560 to "२५ किलो", -720 to "४४", -950 to "१,१००")
                    cols(50 to "२", 124 to "बेसन", -560 to "१० किलो", -720 to "९५", -950 to "९५०")
                    cols(50 to "३", 124 to "चना दाल", -560 to "१५ किलो", -720 to "८२", -950 to "१,२३०")
                    cols(50 to "४", 124 to "मूंगफली तेल डिब्बा", -560 to "२ नग", -720 to "२,६५०", -950 to "५,३००")
                    cols(50 to "५", 124 to "लाल मिर्च पाउडर", -560 to "३ किलो", -720 to "२८०", -950 to "८४०")
                    cols(50 to "६", 124 to "धनिया पाउडर", -560 to "३ किलो", -720 to "१७०", -950 to "५१०")
                    cols(50 to "७", 124 to "काजू टुकड़ी", -560 to "२ किलो", -720 to "७४०", -950 to "१,४८०")
                    cols(50 to "८", 124 to "अगरबत्ती पैकेट", -560 to "१२ नग", -720 to "३५", -950 to "४२०")
                    gap(12)
                    cols(-720 to "कुल योग", -950 to "११,८३०")
                    cols(-720 to "छूट", -950 to "३३०")
                    cols(-720 to "देय राशि", -950 to "₹ ११,५००", size = 30, bold = true)
                    left("अक्षरी: ग्यारह हज़ार पाँच सौ रुपये मात्र", 24)
                    gap(16)
                    pair("भूल-चूक लेनी-देनी", "हस्ताक्षर विक्रेता", 22)
                    fact(
                        "vendor" to "सत्यवती किराना भंडार",
                        "invoice" to "567",
                        "date" to "2027-11-07",
                        "total" to "11500",
                    )
                    item("शक्कर", "25", "1100")
                    item("बेसन", "10", "950")
                    item("चना दाल", "15", "1230")
                    item("मूंगफली तेल डिब्बा", "2", "5300")
                    item("लाल मिर्च पाउडर", "3", "840")
                    item("धनिया पाउडर", "3", "510")
                    item("काजू टुकड़ी", "2", "1480")
                    item("अगरबत्ती पैकेट", "12", "420")
                },
                paper("Grain merchant's bill with old balance", ScanKind.GROCERY_BILL, Script.HINDI) {
                    pair("GSTIN " + gst("23AAJFN5093C1Z"), "फोन 07572-201816", 22)
                    gap(6)
                    middle("बीजक", 24, true)
                    middle("नर्मदांचल अनाज भंडार", 40, true)
                    middle("गेहूँ, चावल एवं दालों के थोक व फुटकर विक्रेता", 24)
                    middle("पुरानी गल्ला मंडी, इटारसी (म.प्र.) 461111", 22)
                    gap(14)
                    pair("खाता: बृजमोहन मालवीय", "बीजक संख्या: 1043", 24)
                    pair("ग्राम सोनतलाई", "दिनांक: 22-10-2027", 24)
                    gap(12)
                    cols(50 to "माल", -520 to "वजन (किलो)", -740 to "भाव/क्विंटल", -950 to "राशि", bold = true)
                    cols(50 to "गेहूँ शरबती", -520 to "200", -740 to "3,450", -950 to "6,900.00")
                    cols(50 to "चावल कालीमूंछ", -520 to "100", -740 to "7,800", -950 to "7,800.00")
                    cols(50 to "अरहर दाल", -520 to "50", -740 to "13,600", -950 to "6,800.00")
                    cols(50 to "मूंग मोगर", -520 to "25", -740 to "11,200", -950 to "2,800.00")
                    cols(50 to "मैदा", -520 to "50", -740 to "3,900", -950 to "1,950.00")
                    cols(50 to "सूजी", -520 to "30", -740 to "4,100", -950 to "1,230.00")
                    gap(12)
                    pair("माल का जोड़", "27,480.00", 24)
                    pair("तुलाई एवं हम्माली", "320.00", 24)
                    pair("बिल राशि", "27,800.00", 26, true)
                    pair("पिछला बकाया", "4,200.00", 24)
                    pair("कुल देय", "32,000.00", 28, true)
                    pair("नकद जमा", "20,000.00", 24)
                    pair("शेष", "12,000.00", 28, true)
                    gap(14)
                    left("माल की शिकायत दो दिन के भीतर ही मान्य होगी।", 22)
                    fact(
                        "vendor" to "नर्मदांचल अनाज भंडार",
                        "gstin" to gst("23AAJFN5093C1Z"),
                        "invoice" to "1043",
                        "date" to "2027-10-22",
                        "total" to "32000",
                        "paid" to "20000",
                        "open" to "12000",
                    )
                    item("गेहूँ शरबती", "200", "6900")
                    item("चावल कालीमूंछ", "100", "7800")
                    item("अरहर दाल", "50", "6800")
                    item("मूंग मोगर", "25", "2800")
                    item("मैदा", "50", "1950")
                    item("सूजी", "30", "1230")
                },
                paper("Provision store bill, goods in Hindi", ScanKind.GROCERY_BILL, Script.MIXED) {
                    left("SUMERGARH PROVISION STORES", 32, true)
                    left("किराना एवं सूखे मेवे के विक्रेता", 24)
                    pair("Ghanta Ghar Road, Jodhpur 342001", "Bill No: 27/9046", 22)
                    pair("Ph. 0291-2018805", "Date: 28-Oct-27", 22)
                    pair("Party: Cash Sale", "Time: 12:36", 22)
                    gap(14)
                    cols(
                        50 to "Sr",
                        100 to "Item Name",
                        -540 to "Qty",
                        -630 to "Unit",
                        -780 to "Rate",
                        -950 to "Amount",
                        size = 23,
                        bold = true,
                    )
                    cols(
                        50 to "1",
                        100 to "साबूदाना",
                        -540 to "5",
                        -630 to "kg",
                        -780 to "78.00",
                        -950 to "390.00",
                        size = 23,
                    )
                    cols(
                        50 to "2",
                        100 to "सेंधा नमक",
                        -540 to "4",
                        -630 to "kg",
                        -780 to "45.00",
                        -950 to "180.00",
                        size = 23,
                    )
                    cols(
                        50 to "3",
                        100 to "देसी घी 1 लीटर",
                        -540 to "10",
                        -630 to "pcs",
                        -780 to "590.00",
                        -950 to "5900.00",
                        size = 23,
                    )
                    cols(
                        50 to "4",
                        100 to "मखाना",
                        -540 to "3",
                        -630 to "kg",
                        -780 to "880.00",
                        -950 to "2640.00",
                        size = 23,
                    )
                    cols(
                        50 to "5",
                        100 to "किशमिश",
                        -540 to "2",
                        -630 to "kg",
                        -780 to "420.00",
                        -950 to "840.00",
                        size = 23,
                    )
                    cols(
                        50 to "6",
                        100 to "हरी इलायची",
                        -540 to "0.5",
                        -630 to "kg",
                        -780 to "2900.00",
                        -950 to "1450.00",
                        size = 23,
                    )
                    cols(
                        50 to "7",
                        100 to "मूंग पापड़",
                        -540 to "20",
                        -630 to "pkt",
                        -780 to "85.00",
                        -950 to "1700.00",
                        size = 23,
                    )
                    gap(10)
                    cols(-780 to "Gross Amt", -950 to "13100.00")
                    cols(-780 to "Disc. 2.5%", -950 to "327.50")
                    cols(-780 to "Net Amt", -950 to "12772.50", size = 28, bold = true)
                    gap(14)
                    left("बिका हुआ माल वापस नहीं होगा।", 22)
                    left("धन्यवाद, फिर पधारें", 22)
                    fact(
                        "vendor" to "SUMERGARH PROVISION STORES",
                        "invoice" to "27/9046",
                        "date" to "2027-10-28",
                        "total" to "12772.5",
                    )
                    item("साबूदाना", "5", "390")
                    item("सेंधा नमक", "4", "180")
                    item("देसी घी 1 लीटर", "10", "5900")
                    item("मखाना", "3", "2640")
                    item("किशमिश", "2", "840")
                    item("हरी इलायची", "0.5", "1450")
                    item("मूंग पापड़", "20", "1700")
                },
                paper("Vegetable supplier's bill", ScanKind.GROCERY_BILL, Script.MIXED) {
                    left("Hariyaali Sabzi Supply", 38, true)
                    left("शादी-पार्टी के लिए ताज़ी सब्ज़ी थोक भाव पर", 24)
                    left("Shed 22, Nai Sabzi Mandi, Rohtak 124001", 22)
                    left("M: 65170 80264", 22)
                    gap(14)
                    pair("Bill 61", "19/11/2027", 26)
                    left("Balwan Dahiya, Model Town", 24)
                    gap(12)
                    cols(50 to "आलू", -470 to "60 kg", -650 to "@ 24", -950 to "1440")
                    cols(50 to "प्याज", -470 to "50 kg", -650 to "@ 32", -950 to "1600")
                    cols(50 to "टमाटर", -470 to "40 kg", -650 to "@ 28", -950 to "1120")
                    cols(50 to "फूलगोभी", -470 to "35 kg", -650 to "@ 30", -950 to "1050")
                    cols(50 to "मटर दाना", -470 to "15 kg", -650 to "@ 110", -950 to "1650")
                    cols(50 to "शिमला मिर्च", -470 to "12 kg", -650 to "@ 60", -950 to "720")
                    cols(50 to "अदरक", -470 to "4 kg", -650 to "@ 95", -950 to "380")
                    cols(50 to "हरा धनिया", -470 to "5 kg", -650 to "@ 70", -950 to "350")
                    cols(50 to "नींबू", -470 to "200 pc", -650 to "@ 4", -950 to "800")
                    gap(12)
                    cols(-650 to "Total", -950 to "9110")
                    cols(-650 to "गाड़ी भाड़ा", -950 to "290")
                    cols(-650 to "Net to pay", -950 to "9400/-", size = 28, bold = true)
                    gap(14)
                    left("सुबह 6 बजे तक डिलीवरी। Payment within 3 days please.", 22)
                    fact(
                        "vendor" to "Hariyaali Sabzi Supply",
                        "invoice" to "61",
                        "date" to "2027-11-19",
                        "total" to "9400",
                    )
                    item("आलू", "60", "1440")
                    item("प्याज", "50", "1600")
                    item("टमाटर", "40", "1120")
                    item("फूलगोभी", "35", "1050")
                    item("मटर दाना", "15", "1650")
                    item("शिमला मिर्च", "12", "720")
                    item("अदरक", "4", "380")
                    item("हरा धनिया", "5", "350")
                    item("नींबू", "200", "800")
                },

                // Catering
                paper("Caterer's bill for four functions", ScanKind.CATERING_BILL) {
                    pair("GSTIN: " + gst("09BMWPT8407D2Z"), "Ph: 91234 56789", 22)
                    gap(6)
                    middle("RASOI TARANG CATERERS", 38, true)
                    middle("Outdoor Catering | Buffet | Live Counters", 22)
                    middle("B-7, Nirala Enclave, Lucknow 226010", 22)
                    middle("FSSAI Lic. No. 12727066001142   SAC 996334", 20)
                    gap(14)
                    middle("TAX INVOICE", 26, true)
                    pair("Date: 23/11/2027", "Invoice No: RTC/2027/158", 24)
                    left("To: Shri Vinayak Shrivastava, Gomti Vihar, Lucknow", 24)
                    gap(12)
                    cols(
                        50 to "S.No",
                        120 to "Function",
                        -570 to "Held on",
                        -680 to "Plates",
                        -790 to "Rate",
                        -950 to "Amount",
                        size = 23,
                        bold = true,
                    )
                    cols(
                        50 to "1",
                        120 to "Haldi lunch, veg",
                        -570 to "19/11",
                        -680 to "120",
                        -790 to "380",
                        -950 to "45,600.00",
                        size = 23,
                    )
                    cols(
                        50 to "2",
                        120 to "Sangeet dinner",
                        -570 to "20/11",
                        -680 to "260",
                        -790 to "720",
                        -950 to "1,87,200.00",
                        size = 23,
                    )
                    cols(
                        50 to "3",
                        120 to "Wedding dinner, live counters",
                        -570 to "21/11",
                        -680 to "450",
                        -790 to "950",
                        -950 to "4,27,500.00",
                        size = 23,
                    )
                    cols(
                        50 to "4",
                        120 to "Vidai breakfast",
                        -570 to "22/11",
                        -680 to "90",
                        -790 to "210",
                        -950 to "18,900.00",
                        size = 23,
                    )
                    gap(12)
                    cols(-760 to "Sub Total", -950 to "6,79,200.00")
                    cols(-760 to "CGST @ 2.5%", -950 to "16,980.00")
                    cols(-760 to "SGST @ 2.5%", -950 to "16,980.00")
                    cols(-760 to "Grand Total", -950 to "7,13,160.00", size = 26, bold = true)
                    cols(-760 to "Advance received", -950 to "3,00,000.00")
                    cols(-760 to "Balance due", -950 to "4,13,160.00", size = 26, bold = true)
                    gap(10)
                    left("Rupees Seven Lakh Thirteen Thousand One Hundred Sixty Only", 22)
                    left("Cheques in favour of RASOI TARANG CATERERS", 20)
                    pair("Client's signature", "Authorised signatory", 22)
                    fact(
                        "vendor" to "RASOI TARANG CATERERS",
                        "gstin" to gst("09BMWPT8407D2Z"),
                        "invoice" to "RTC/2027/158",
                        "date" to "2027-11-23",
                        "total" to "713160",
                        "paid" to "300000",
                        "open" to "413160",
                    )
                    item("Haldi lunch, veg", "120", "45600")
                    item("Sangeet dinner", "260", "187200")
                    item("Wedding dinner, live counters", "450", "427500")
                    item("Vidai breakfast", "90", "18900")
                },
                paper("Marriage cooking bill from Kumbakonam", ScanKind.CATERING_BILL) {
                    middle("SRI VAIKHARI CATERING SERVICES", 34, true)
                    middle("(Pure Vegetarian - Marriage & Seemantham Specialists)", 22)
                    middle("18/4, Thoppu Street, Kumbakonam - 612 001", 22)
                    middle("Cell: 66345 20917, 66345 20918", 22)
                    gap(16)
                    pair("Bill No. 92", "Date: 14.09.2027", 26)
                    left("To  Thiru. R. Govindarajan", 24)
                    left("Function on 12.09.2027 at Vennila Mahal, Darasuram", 24)
                    gap(12)
                    cols(50 to "Particulars", -620 to "Nos.", -760 to "Rate", -950 to "Rs.   Ps.", bold = true)
                    cols(50 to "Evening Tiffin", -620 to "250", -760 to "95.00", -950 to "23,750.00")
                    cols(50 to "Reception Dinner", -620 to "600", -760 to "185.00", -950 to "1,11,000.00")
                    cols(50 to "Morning Tiffin with coffee", -620 to "400", -760 to "90.00", -950 to "36,000.00")
                    cols(50 to "Muhurtham Lunch on banana leaf", -620 to "750", -760 to "210.00", -950 to "1,57,500.00")
                    left("with two payasam", 24)
                    cols(50 to "Thamboolam bag packing", -620 to "700", -760 to "12.00", -950 to "8,400.00")
                    cols(50 to "Water bottle 300 ml", -620 to "1,000", -760 to "7.50", -950 to "7,500.00")
                    cols(50 to "Vessels rent and gas", -950 to "12,850.00")
                    gap(12)
                    pair("TOTAL", "3,57,000.00", 28, true)
                    pair("Less advance 05.08.2027", "1,00,000.00", 24)
                    pair("Less advance 02.09.2027", "75,000.00", 24)
                    pair("Total advance", "1,75,000.00", 24)
                    pair("Balance payable", "1,82,000.00", 28, true)
                    left("(Rupees One Lakh Eighty Two Thousand only)", 24)
                    gap(16)
                    pair("Thank you", "For Sri Vaikhari Catering Services", 22)
                    fact(
                        "vendor" to "SRI VAIKHARI CATERING SERVICES",
                        "invoice" to "92",
                        "date" to "2027-09-14",
                        "total" to "357000",
                        "paid" to "175000",
                        "open" to "182000",
                    )
                    item("Evening Tiffin", "250", "23750")
                    item("Reception Dinner", "600", "111000")
                    item("Morning Tiffin with coffee", "400", "36000")
                    item("Muhurtham Lunch on banana leaf with two payasam", "750", "157500")
                    item("Thamboolam bag packing", "700", "8400")
                    item("Water bottle 300 ml", "1000", "7500")
                    item("Vessels rent and gas", "", "12850")
                },
                paper("Catering company's invoice with due date", ScanKind.CATERING_BILL) {
                    left("INVOICE", 44, true)
                    gap(6)
                    left("Sitaphal Kitchens LLP", 28, true)
                    left("3rd Floor, Zhumbar Chambers, Baner, Pune 411045", 21)
                    left("020-20190046 | accounts@sitaphalkitchens.example", 21)
                    left("GSTIN " + gst("27AEXFS3158L1Z"), 21)
                    gap(20)
                    cols(50 to "Billed to", 420 to "Invoice number", 720 to "Invoice date", size = 20)
                    cols(50 to "Ananya Deshmukh", 420 to "SK-2027-0734", 720 to "30 Nov 2027", bold = true)
                    cols(50 to "Kothrud, Pune 411038", 420 to "Place of supply", 720 to "Due date", size = 20)
                    cols(420 to "Maharashtra", 720 to "10 Dec 2027", bold = true)
                    gap(20)
                    cols(
                        50 to "Description",
                        450 to "SAC",
                        -640 to "Pax",
                        -780 to "Rate",
                        -950 to "Amount (INR)",
                        size = 22,
                        bold = true,
                    )
                    cols(
                        50 to "Wedding reception buffet",
                        450 to "996334",
                        -640 to "320",
                        -780 to "1,150.00",
                        -950 to "3,68,000.00",
                        size = 22,
                    )
                    cols(
                        50 to "Mocktail counter",
                        450 to "996334",
                        -640 to "320",
                        -780 to "110.00",
                        -950 to "35,200.00",
                        size = 22,
                    )
                    cols(
                        50 to "Midnight snacks",
                        450 to "996334",
                        -640 to "80",
                        -780 to "160.00",
                        -950 to "12,800.00",
                        size = 22,
                    )
                    cols(
                        50 to "Service staff in uniform",
                        450 to "998519",
                        -640 to "24",
                        -780 to "900.00",
                        -950 to "21,600.00",
                        size = 22,
                    )
                    cols(
                        50 to "Crockery and cutlery hire",
                        450 to "997329",
                        -640 to "1",
                        -780 to "18,000.00",
                        -950 to "18,000.00",
                        size = 22,
                    )
                    gap(16)
                    cols(-780 to "Subtotal", -950 to "4,55,600.00", size = 22)
                    cols(-780 to "Discount", -950 to "-4,600.00", size = 22)
                    cols(-780 to "Taxable amount", -950 to "4,51,000.00", size = 22)
                    cols(-780 to "CGST 2.5%", -950 to "11,275.00", size = 22)
                    cols(-780 to "SGST 2.5%", -950 to "11,275.00", size = 22)
                    cols(-690 to "Total", -950 to "INR 4,73,550.00", size = 25, bold = true)
                    cols(-780 to "Paid on 18 Oct 2027", -950 to "2,00,000.00", size = 22)
                    cols(-690 to "Amount due", -950 to "INR 2,73,550.00", size = 25, bold = true)
                    gap(20)
                    left("Interest at 18% a year is charged on late payment.", 20)
                    fact(
                        "vendor" to "Sitaphal Kitchens LLP",
                        "gstin" to gst("27AEXFS3158L1Z"),
                        "invoice" to "SK-2027-0734",
                        "date" to "2027-11-30",
                        "total" to "473550",
                        "paid" to "200000",
                        "open" to "273550",
                    )
                    item("Wedding reception buffet", "320", "368000")
                    item("Mocktail counter", "320", "35200")
                    item("Midnight snacks", "80", "12800")
                    item("Service staff in uniform", "24", "21600")
                    item("Crockery and cutlery hire", "1", "18000")
                },
                paper("Halwai's bill", ScanKind.CATERING_BILL, Script.HINDI) {
                    middle("॥ जय माता दी ॥", 22)
                    middle("रसमंजरी हलवाई एवं कैटरर्स", 40, true)
                    middle("प्रो. पुरुषोत्तम दास गुप्ता", 22)
                    middle("मिठाई, नमकीन तथा बारात के भोजन की उत्तम व्यवस्था", 24)
                    middle("गुलमोहर चौराहा, कानपुर 208011, मो. 65430 17289", 22)
                    gap(16)
                    pair("दिनांक: 3 दिसंबर 2027", "बिल नं. 088", 26)
                    left("नाम: श्री अवधेश त्रिवेदी", 24)
                    gap(12)
                    cols(50 to "विवरण", -560 to "संख्या/वजन", -740 to "दर", -950 to "रुपये", bold = true)
                    cols(50 to "बूंदी के लड्डू", -560 to "40 किलो", -740 to "260", -950 to "10,400")
                    cols(50 to "बालूशाही", -560 to "25 किलो", -740 to "240", -950 to "6,000")
                    cols(50 to "गुलाब जामुन", -560 to "600 पीस", -740 to "14", -950 to "8,400")
                    cols(50 to "मठरी नमकीन", -560 to "30 किलो", -740 to "220", -950 to "6,600")
                    cols(50 to "बारात का रात्रि भोज", -560 to "350 थाली", -740 to "280", -950 to "98,000")
                    cols(50 to "कारीगर मजदूरी", -560 to "6 आदमी", -740 to "900", -950 to "5,400")
                    gap(12)
                    pair("कुल योग", "₹ 1,34,800", 30, true)
                    pair("पेशगी", "₹ 50,000", 26)
                    pair("बाकी", "₹ 84,800", 30, true)
                    left("(एक लाख चौंतीस हजार आठ सौ रुपये मात्र)", 24)
                    gap(16)
                    left("बर्तन टूटने या खोने पर कीमत अलग से ली जाएगी।", 22)
                    fact(
                        "vendor" to "रसमंजरी हलवाई एवं कैटरर्स",
                        "invoice" to "088",
                        "date" to "2027-12-03",
                        "total" to "134800",
                        "paid" to "50000",
                        "open" to "84800",
                    )
                    item("बूंदी के लड्डू", "40", "10400")
                    item("बालूशाही", "25", "6000")
                    item("गुलाब जामुन", "600", "8400")
                    item("मठरी नमकीन", "30", "6600")
                    item("बारात का रात्रि भोज", "350", "98000")
                    item("कारीगर मजदूरी", "6", "5400")
                },
                paper("Caterer's bill in two languages", ScanKind.CATERING_BILL, Script.MIXED) {
                    middle("TEENDHARA CATERERS", 40, true)
                    middle("शादी, सगाई एवं जन्मदिन के ऑर्डर लिए जाते हैं", 24)
                    middle("Shop 9, Purani Haat Road, Raipur 492001   Mob. 68120 95547", 22)
                    gap(14)
                    left("Bill No. / बिल सं.  G-316", 24)
                    left("Date / दिनांक  07-12-2027", 24)
                    left("Name / नाम  Toshan Lal Verma", 24)
                    gap(12)
                    cols(
                        50 to "विवरण / Details",
                        -540 to "दर / Rate",
                        -730 to "संख्या / Nos",
                        -950 to "राशि / Amount",
                        size = 22,
                        bold = true,
                    )
                    cols(50 to "Veg buffet dinner", -540 to "450", -730 to "280", -950 to "1,26,000")
                    cols(50 to "चाट स्टॉल", -540 to "14,000", -730 to "1", -950 to "14,000")
                    cols(50 to "Ice cream counter", -540 to "40", -730 to "280", -950 to "11,200")
                    cols(50 to "तंदूरी रोटी काउंटर", -540 to "9,500", -730 to "1", -950 to "9,500")
                    cols(50 to "Water jar 20 ltr", -540 to "60", -730 to "45", -950 to "2,700")
                    gap(12)
                    pair("Total / जोड़", "1,63,400", 24)
                    pair("Discount / छूट", "3,400", 24)
                    pair("Net Amount / कुल देय", "₹1,60,000/-", 28, true)
                    pair("Advance / अग्रिम", "₹60,000/-", 24)
                    pair("Balance / शेष", "₹1,00,000/-", 28, true)
                    gap(16)
                    pair("ग्राहक के हस्ताक्षर", "For Teendhara Caterers", 22)
                    fact(
                        "vendor" to "TEENDHARA CATERERS",
                        "invoice" to "G-316",
                        "date" to "2027-12-07",
                        "total" to "160000",
                        "paid" to "60000",
                        "open" to "100000",
                    )
                    item("Veg buffet dinner", "280", "126000")
                    item("चाट स्टॉल", "1", "14000")
                    item("Ice cream counter", "280", "11200")
                    item("तंदूरी रोटी काउंटर", "1", "9500")
                    item("Water jar 20 ltr", "45", "2700")
                },

                // Jewellery
                paper("Gold purchase with old gold exchange", ScanKind.JEWELLERY_BILL) {
                    middle("PONVEYIL JEWELLERS", 40, true)
                    middle("Hallmarked Gold & Diamond Ornaments", 22)
                    middle("Palliyil Arcade, High Road, Thrissur, Kerala 680001", 22)
                    middle("Phone 0487-2019015   GSTIN " + gst("32AAGCH6642Q1Z"), 22)
                    gap(12)
                    middle("TAX INVOICE", 26, true)
                    pair("Inv No: PJ-T/5520", "Date: 06-Sep-2027", 24)
                    pair("Customer: Sreelakshmi Nambiar", "Gold rate 22K: 13,200", 22)
                    gap(12)
                    cols(
                        50 to "Item",
                        320 to "HSN",
                        -430 to "Pcs",
                        -550 to "Gross g",
                        -670 to "Net g",
                        -790 to "Rate/g",
                        -950 to "Value",
                        size = 22,
                        bold = true,
                    )
                    cols(
                        50 to "Gold Necklace 22K",
                        320 to "7113",
                        -430 to "1",
                        -550 to "42.600",
                        -670 to "41.250",
                        -790 to "13,200",
                        -950 to "5,44,500.00",
                        size = 22,
                    )
                    cols(
                        50 to "Gold Bangles 22K",
                        320 to "7113",
                        -430 to "2",
                        -550 to "24.000",
                        -670 to "24.000",
                        -790 to "13,200",
                        -950 to "3,16,800.00",
                        size = 22,
                    )
                    cols(
                        50 to "Gold Ear Studs 22K",
                        320 to "7113",
                        -430 to "2",
                        -550 to "8.500",
                        -670 to "8.250",
                        -790 to "13,200",
                        -950 to "1,08,900.00",
                        size = 22,
                    )
                    gap(12)
                    pair("Value of gold", "9,70,200.00", 23)
                    pair("Making charges", "85,800.00", 23)
                    pair("Stone charges", "6,000.00", 23)
                    pair("Hallmarking", "180.00", 23)
                    pair("Taxable value", "10,62,180.00", 23)
                    pair("CGST 1.5%", "15,932.70", 23)
                    pair("SGST 1.5%", "15,932.70", 23)
                    pair("Invoice value", "10,94,045.40", 24, true)
                    pair("Less old gold 22.400 g x 12,600", "2,82,240.00", 23)
                    pair("Round off", "-0.40", 23)
                    pair("NET PAYABLE", "Rs. 8,11,805.00", 30, true)
                    left("Rupees Eight Lakh Eleven Thousand Eight Hundred Five Only", 22)
                    gap(12)
                    left("HUID: 7K2M9P, 4RT8XA, 4RT8XB, 9CL2QD, 9CL2QE", 20)
                    pair("Customer signature", "For Ponveyil Jewellers", 22)
                    fact(
                        "vendor" to "PONVEYIL JEWELLERS",
                        "gstin" to gst("32AAGCH6642Q1Z"),
                        "invoice" to "PJ-T/5520",
                        "date" to "2027-09-06",
                        "total" to "811805",
                    )
                    item("Gold Necklace 22K", "1", "544500")
                    item("Gold Bangles 22K", "2", "316800")
                    item("Gold Ear Studs 22K", "2", "108900")
                },
                paper("Silver articles for a buyer in another state", ScanKind.JEWELLERY_BILL) {
                    left("TAX INVOICE", 22, true)
                    left("RAJATKUND SILVER EMPORIUM", 34, true)
                    left("14, Kasera Gali, Udaipur, Rajasthan 313001", 22)
                    left("GSTIN " + gst("08AATFR9275J1Z") + "   Tel 0294-2017730", 22)
                    gap(14)
                    pair("Invoice # RSE-0867", "Dated 01.12.2027", 24, true)
                    left("Sold to: Hetal Vyas, Maninagar, Ahmedabad", 23)
                    left("Place of supply: 24 - Gujarat", 22)
                    gap(12)
                    cols(
                        50 to "Particulars",
                        300 to "HSN",
                        -405 to "Pcs",
                        -535 to "Wt (g)",
                        -645 to "Rate",
                        -780 to "Making",
                        -950 to "Amount",
                        size = 21,
                        bold = true,
                    )
                    cols(
                        50 to "Silver payal, fancy",
                        300 to "7113",
                        -405 to "2",
                        -535 to "184.000",
                        -645 to "232.00",
                        -780 to "3,680.00",
                        -950 to "46,368.00",
                        size = 21,
                    )
                    cols(
                        50 to "Puja thali set",
                        300 to "7114",
                        -405 to "1",
                        -535 to "612.500",
                        -645 to "232.00",
                        -780 to "9,800.00",
                        -950 to "1,51,900.00",
                        size = 21,
                    )
                    cols(
                        50 to "Laxmi coin 10 g",
                        300 to "7118",
                        -405 to "21",
                        -535 to "210.000",
                        -645 to "236.00",
                        -780 to "1,050.00",
                        -950 to "50,610.00",
                        size = 21,
                    )
                    cols(
                        50 to "Kumkum box",
                        300 to "7114",
                        -405 to "5",
                        -535 to "95.000",
                        -645 to "232.00",
                        -780 to "2,375.00",
                        -950 to "24,415.00",
                        size = 21,
                    )
                    cols(
                        50 to "Total",
                        -405 to "29",
                        -535 to "1,101.500",
                        -950 to "2,73,293.00",
                        size = 21,
                        bold = true,
                    )
                    gap(12)
                    pair("IGST @ 3%", "8,198.79", 23)
                    pair("Rounded off", "+0.21", 23)
                    pair("Invoice Value", "₹ 2,81,492.00", 30, true)
                    left("In words: Two Lakh Eighty One Thousand Four Hundred Ninety Two Rupees Only", 20)
                    gap(14)
                    left("Sent by insured courier. Weight checked before the customer on video call.", 20)
                    fact(
                        "vendor" to "RAJATKUND SILVER EMPORIUM",
                        "gstin" to gst("08AATFR9275J1Z"),
                        "invoice" to "RSE-0867",
                        "date" to "2027-12-01",
                        "total" to "281492",
                    )
                    item("Silver payal, fancy", "2", "46368")
                    item("Puja thali set", "1", "151900")
                    item("Laxmi coin 10 g", "21", "50610")
                    item("Kumkum box", "5", "24415")
                },
                paper("Jeweller's bill in Hindi", ScanKind.JEWELLERY_BILL, Script.HINDI) {
                    pair("फोन 0751-2017706", "GSTIN " + gst("23BKJPM1830E1Z"), 22)
                    gap(6)
                    middle("कंचनमृग आभूषण भंडार", 42, true)
                    middle("सोने, चाँदी एवं हीरे के हॉलमार्क गहने", 24)
                    middle("सराफा बाज़ार, लश्कर, ग्वालियर 474001", 22)
                    gap(16)
                    pair("दिनांक 29/10/2027", "बिल संख्या KA/2291", 24)
                    left("ग्राहक: श्रीमती मालती भदौरिया, मुरार", 24)
                    gap(12)
                    cols(50 to "गहना", -400 to "नग", -570 to "वजन ग्राम", -740 to "दर", -950 to "कीमत", bold = true)
                    cols(
                        50 to "मंगलसूत्र 22 कैरेट",
                        -400 to "1",
                        -570 to "16.500",
                        -740 to "13,200",
                        -950 to "2,17,800.00",
                    )
                    cols(50 to "सोने के झुमके", -400 to "2", -570 to "9.750", -740 to "13,200", -950 to "1,28,700.00")
                    cols(50 to "चाँदी की पायल", -400 to "2", -570 to "120.000", -740 to "235", -950 to "28,200.00")
                    gap(12)
                    pair("गहनों की कीमत", "3,74,700.00", 24)
                    pair("बनवाई", "22,300.00", 24)
                    pair("कर योग्य राशि", "3,97,000.00", 24)
                    pair("CGST 1.5%", "5,955.00", 24)
                    pair("SGST 1.5%", "5,955.00", 24)
                    pair("कुल राशि", "₹ 4,08,910.00", 28, true)
                    pair("अग्रिम प्राप्त", "₹ 1,50,000.00", 24)
                    pair("शेष राशि", "₹ 2,58,910.00", 28, true)
                    gap(14)
                    left("वापसी के समय यह बिल साथ लाना आवश्यक है।", 22)
                    fact(
                        "vendor" to "कंचनमृग आभूषण भंडार",
                        "gstin" to gst("23BKJPM1830E1Z"),
                        "invoice" to "KA/2291",
                        "date" to "2027-10-29",
                        "total" to "408910",
                        "paid" to "150000",
                        "open" to "258910",
                    )
                    item("मंगलसूत्र 22 कैरेट", "1", "217800")
                    item("सोने के झुमके", "2", "128700")
                    item("चाँदी की पायल", "2", "28200")
                },
                paper("Jewellery bill with Hindi notes", ScanKind.JEWELLERY_BILL, Script.MIXED) {
                    left("Ratnakosh Jewels", 42, true)
                    left("हीरे, सोने एवं चाँदी के आभूषण", 26)
                    left("Upper Bazaar, Ranchi 834001   Tel. 0651-2019473", 22)
                    left("GSTIN " + gst("20DHGPR5561M1Z"), 22)
                    gap(16)
                    pair("Bill No. 1759", "15 Nov. 2027", 26)
                    left("नाम: Shreya Mahto", 24)
                    gap(12)
                    cols(50 to "Item", 400 to "Purity", -640 to "Nos", -950 to "Amount", bold = true)
                    cols(50 to "Diamond ring", 400 to "18K", -640 to "1", -950 to "68,400.00")
                    cols(50 to "Nath with pearls", 400 to "22K", -640 to "1", -950 to "41,250.00")
                    cols(50 to "चाँदी की बिछिया", 400 to "925", -640 to "4", -950 to "3,360.00")
                    gap(12)
                    pair("Total", "1,13,010.00", 24)
                    pair("बनवाई पर छूट", "2,510.00", 24)
                    pair("Taxable value", "1,10,500.00", 24)
                    pair("CGST 1.5%", "1,657.50", 24)
                    pair("SGST 1.5%", "1,657.50", 24)
                    pair("Net Payable", "Rs. 1,13,815.00", 28, true)
                    pair("Paid by card", "Rs. 1,13,815.00", 24)
                    gap(14)
                    left("नोट: गहना लौटाने पर बनवाई का पैसा वापस नहीं मिलेगा।", 22)
                    left("Certificate of the diamond handed over.", 22)
                    fact(
                        "vendor" to "Ratnakosh Jewels",
                        "gstin" to gst("20DHGPR5561M1Z"),
                        "invoice" to "1759",
                        "date" to "2027-11-15",
                        "total" to "113815",
                        "paid" to "113815",
                    )
                    item("Diamond ring", "1", "68400")
                    item("Nath with pearls", "1", "41250")
                    item("चाँदी की बिछिया", "4", "3360")
                },

                // Clothes
                paper("Silk showroom invoice with line discounts", ScanKind.CLOTHING_BILL) {
                    middle("MAYILTHOGAI SILKS", 42, true)
                    middle("Handloom Silk Sarees from the Weavers of Kanchipuram", 22)
                    middle("46-B, Nesavalar Street, Kanchipuram 631501", 22)
                    middle("Ph: 044-20129361   GSTIN: " + gst("33AAQFM6127H1Z"), 22)
                    gap(14)
                    cols(50 to "Invoice No.", 220 to ": MS/27-28/3305", size = 23)
                    cols(50 to "Invoice Date", 220 to ": 30-08-2027", size = 23)
                    cols(50 to "Customer", 220 to ": Mrs. Bhuvaneswari Ravichandran", size = 23)
                    gap(12)
                    cols(
                        50 to "S.No",
                        120 to "Item",
                        430 to "HSN",
                        -555 to "Qty",
                        -680 to "Price",
                        -790 to "Disc",
                        -950 to "Amount",
                        size = 22,
                        bold = true,
                    )
                    cols(
                        50 to "1",
                        120 to "Kanchipuram Silk Saree",
                        430 to "5007",
                        -555 to "1",
                        -680 to "28,500",
                        -790 to "2,850",
                        -950 to "25,650.00",
                        size = 22,
                    )
                    left("maroon, temple border", 22, x = 120)
                    cols(
                        50 to "2",
                        120 to "Soft Silk Saree",
                        430 to "5007",
                        -555 to "3",
                        -680 to "6,400",
                        -790 to "1,920",
                        -950 to "17,280.00",
                        size = 22,
                    )
                    cols(
                        50 to "3",
                        120 to "Cotton Saree Gift Pack",
                        430 to "5208",
                        -555 to "12",
                        -680 to "950",
                        -790 to "570",
                        -950 to "10,830.00",
                        size = 22,
                    )
                    cols(
                        50 to "4",
                        120 to "Brocade Blouse Bit",
                        430 to "5407",
                        -555 to "6",
                        -680 to "380",
                        -790 to "0",
                        -950 to "2,280.00",
                        size = 22,
                    )
                    gap(8)
                    cols(120 to "Total", -555 to "22", -790 to "5,340", -950 to "56,040.00", size = 22, bold = true)
                    pair("CGST 2.5%", "1,401.00", 22)
                    pair("SGST 2.5%", "1,401.00", 22)
                    pair("Bill Amount", "₹ 58,842.00", 30, true)
                    gap(14)
                    left("Silk sarees: dry wash only. No exchange after fall stitching.", 20)
                    middle("Thank you for shopping with us", 22)
                    fact(
                        "vendor" to "MAYILTHOGAI SILKS",
                        "gstin" to gst("33AAQFM6127H1Z"),
                        "invoice" to "MS/27-28/3305",
                        "date" to "2027-08-30",
                        "total" to "58842",
                    )
                    item("Kanchipuram Silk Saree maroon, temple border", "1", "25650")
                    item("Soft Silk Saree", "3", "17280")
                    item("Cotton Saree Gift Pack", "12", "10830")
                    item("Brocade Blouse Bit", "6", "2280")
                },
                paper("Groom's clothes with tax on every line", ScanKind.CLOTHING_BILL) {
                    middle("Tax Invoice", 24, true)
                    left("BAANKA NAUSHA MENSWEAR", 32, true)
                    left("22-6-114, Panjeshah Road, Hyderabad 500002", 22)
                    left("Phone no.: 040-20171863", 22)
                    left("GSTIN: " + gst("36AHLPN7719B1Z") + ", State: 36-Telangana", 22)
                    gap(16)
                    pair("Bill To", "Invoice Details", 22, true)
                    pair("Syed Imaduddin", "Invoice No.: BN/27/2318", 22)
                    pair("Contact No.: 68330 47215", "Date: 02-11-2027", 22)
                    gap(14)
                    cols(
                        50 to "#",
                        78 to "Item name",
                        335 to "HSN",
                        -440 to "Qty",
                        -580 to "Price/ Unit",
                        -770 to "GST",
                        -950 to "Amount",
                        size = 20,
                        bold = true,
                    )
                    cols(
                        50 to "1",
                        78 to "Zardozi sherwani, cream",
                        335 to "6203",
                        -440 to "1",
                        -580 to "₹ 18,500.00",
                        -770 to "₹ 3,330.00 (18%)",
                        -950 to "₹ 21,830.00",
                        size = 20,
                    )
                    cols(
                        50 to "2",
                        78 to "Jodhpuri suit, navy",
                        335 to "6203",
                        -440 to "2",
                        -580 to "₹ 8,900.00",
                        -770 to "₹ 3,204.00 (18%)",
                        -950 to "₹ 21,004.00",
                        size = 20,
                    )
                    cols(
                        50 to "3",
                        78 to "Bandhej safa for barati",
                        335 to "6505",
                        -440 to "25",
                        -580 to "₹ 240.00",
                        -770 to "₹ 300.00 (5%)",
                        -950 to "₹ 6,300.00",
                        size = 20,
                    )
                    cols(
                        50 to "4",
                        78 to "Gents mojari, size 9",
                        335 to "6403",
                        -440 to "2",
                        -580 to "₹ 1,450.00",
                        -770 to "₹ 145.00 (5%)",
                        -950 to "₹ 3,045.00",
                        size = 20,
                    )
                    cols(
                        78 to "Total",
                        -440 to "30",
                        -770 to "₹ 6,979.00",
                        -950 to "₹ 52,179.00",
                        size = 20,
                        bold = true,
                    )
                    gap(16)
                    cols(50 to "Invoice Amount In Words", 600 to "Amounts", size = 22, bold = true)
                    cols(50 to "Fifty Two Thousand Rupees only", 600 to "Sub Total", -950 to "₹ 52,179.00", size = 22)
                    cols(600 to "Discount", -950 to "₹ 179.00", size = 22)
                    cols(600 to "Total", -950 to "₹ 52,000.00", size = 24, bold = true)
                    cols(600 to "Received", -950 to "₹ 20,000.00", size = 22)
                    cols(600 to "Balance", -950 to "₹ 32,000.00", size = 22)
                    gap(16)
                    left("Terms and conditions", 22, true)
                    left("Free fitting within 15 days. Thanks for doing business with us!", 20)
                    fact(
                        "vendor" to "BAANKA NAUSHA MENSWEAR",
                        "gstin" to gst("36AHLPN7719B1Z"),
                        "invoice" to "BN/27/2318",
                        "date" to "2027-11-02",
                        "total" to "52000",
                        "paid" to "20000",
                        "open" to "32000",
                    )
                    item("Zardozi sherwani, cream", "1", "21830")
                    item("Jodhpuri suit, navy", "2", "21004")
                    item("Bandhej safa for barati", "25", "6300")
                    item("Gents mojari, size 9", "2", "3045")
                },
                paper("Boutique stitching bill", ScanKind.CLOTHING_BILL) {
                    middle("Kalabattu Boutique", 44, true)
                    middle("Prop. Kalyani Bapat", 22)
                    middle("Ladies Tailoring & Hand Embroidery", 24)
                    middle("Flat 2, Vanashree Society, Sadashiv Peth, Pune 411030", 22)
                    middle("WhatsApp 99887 76655", 22)
                    gap(16)
                    pair("Date 16/9/27", "Bill No. 774", 26)
                    pair("Mrs. Gauri Kelkar", "Trial 9/10, Delivery 25/10", 23)
                    gap(12)
                    cols(50 to "Work", -560 to "Pcs", -740 to "Rate", -950 to "Total", bold = true)
                    cols(50 to "Bridal lehenga stitching", -560 to "1", -740 to "7500", -950 to "7500")
                    cols(50 to "Padded blouse with latkan", -560 to "5", -740 to "1250", -950 to "6250")
                    cols(50 to "Fall and pico", -560 to "8", -740 to "120", -950 to "960")
                    cols(50 to "Saree tassels (gonda)", -560 to "4", -740 to "350", -950 to "1400")
                    cols(50 to "Dupatta lace work", -560 to "2", -740 to "900", -950 to "1800")
                    gap(12)
                    cols(-740 to "Total", -950 to "17910/-", size = 28, bold = true)
                    pair("Adv. 8000/-", "Bal. 9910/-", 28, true)
                    gap(16)
                    left("Please bring this bill at the time of delivery.", 22)
                    left("We are not responsible for colour bleeding of the cloth.", 22)
                    fact(
                        "vendor" to "Kalabattu Boutique",
                        "invoice" to "774",
                        "date" to "2027-09-16",
                        "total" to "17910",
                        "paid" to "8000",
                        "open" to "9910",
                    )
                    item("Bridal lehenga stitching", "1", "7500")
                    item("Padded blouse with latkan", "5", "6250")
                    item("Fall and pico", "8", "960")
                    item("Saree tassels (gonda)", "4", "1400")
                    item("Dupatta lace work", "2", "1800")
                },
                paper("Saree shop bill in Hindi", ScanKind.CLOTHING_BILL, Script.HINDI) {
                    middle("रेशमकुंज साड़ी केंद्र", 44, true)
                    middle("बनारसी साड़ियाँ, सूटिंग-शर्टिंग एवं विवाह के वस्त्र", 24)
                    middle("बुनकर गली, वाराणसी २२१००१, फ़ोन ०५४२-२०१५५१८", 22)
                    middle("जीएसटीआईएन " + gst("09AFDPK3372G1Z"), 22)
                    gap(16)
                    pair("क्रमांक १२८४", "तारीख १२/१०/२०२७", 26)
                    left("श्रीमती विमला पांडेय, लंका", 24)
                    gap(12)
                    cols(50 to "कपड़ा", -540 to "नग/मीटर", -730 to "भाव", -950 to "दाम", size = 26, bold = true)
                    cols(50 to "बनारसी साड़ी", -540 to "४", -730 to "५,८००", -950 to "२३,२००", size = 26)
                    cols(50 to "सूट का कपड़ा", -540 to "१५", -730 to "३४०", -950 to "५,१००", size = 26)
                    cols(50 to "गमछा", -540 to "५०", -730 to "९०", -950 to "४,५००", size = 26)
                    cols(50 to "धोती जोड़ा", -540 to "११", -730 to "४६०", -950 to "५,०६०", size = 26)
                    cols(50 to "चुनरी", -540 to "२१", -730 to "१५०", -950 to "३,१५०", size = 26)
                    gap(12)
                    pair("जोड़", "४१,०१०", 26)
                    pair("छूट", "१,०१०", 26)
                    pair("जीएसटी ५%", "२,०००", 26)
                    pair("कुल भुगतान", "₹ ४२,०००", 32, true)
                    gap(16)
                    left("फ़ैशन के इस दौर में रंग की गारंटी नहीं।", 22)
                    fact(
                        "vendor" to "रेशमकुंज साड़ी केंद्र",
                        "gstin" to gst("09AFDPK3372G1Z"),
                        "invoice" to "1284",
                        "date" to "2027-10-12",
                        "total" to "42000",
                    )
                    item("बनारसी साड़ी", "4", "23200")
                    item("सूट का कपड़ा", "15", "5100")
                    item("गमछा", "50", "4500")
                    item("धोती जोड़ा", "11", "5060")
                    item("चुनरी", "21", "3150")
                },

                // Quotations
                paper("Decorator's quotation", ScanKind.QUOTATION) {
                    middle("GULZAARI WEDDING DECOR", 36, true)
                    middle("Flowers - Stage - Lighting", 22)
                    middle("204, Palash Heights, Indore 452001   Call 90123 45678", 22)
                    middle("GSTIN " + gst("23CEWPG4096F1Z"), 22)
                    gap(14)
                    middle("QUOTATION", 30, true)
                    pair("Client: Ritika Chouksey", "Date: 02/08/2027", 24)
                    pair("Event: Wedding, 24/11/2027", "Valid till: 31/08/2027", 24)
                    gap(12)
                    cols(
                        50 to "Sl.",
                        110 to "Description",
                        -620 to "Qty",
                        -770 to "Rate",
                        -950 to "Amount",
                        bold = true,
                    )
                    cols(
                        50 to "1",
                        110 to "Main stage, floral backdrop",
                        -620 to "1",
                        -770 to "1,45,000",
                        -950 to "1,45,000",
                    )
                    left("40 x 24 ft with LED panels", 24, x = 110)
                    cols(50 to "2", 110 to "Entrance gate in marigold", -620 to "2", -770 to "22,500", -950 to "45,000")
                    left("and fabric canopy", 24, x = 110)
                    cols(50 to "3", 110 to "Vedi mandap, four pillars", -620 to "1", -770 to "68,000", -950 to "68,000")
                    cols(50 to "4", 110 to "Aisle flower stands", -620 to "16", -770 to "1,200", -950 to "19,200")
                    cols(50 to "5", 110 to "Table centrepieces", -620 to "45", -770 to "650", -950 to "29,250")
                    cols(50 to "6", 110 to "Photo booth", -620 to "1", -770 to "18,000", -950 to "18,000")
                    gap(12)
                    cols(-770 to "Total", -950 to "3,24,450")
                    cols(-770 to "GST 18%", -950 to "58,401")
                    cols(-770 to "Grand Total", -950 to "₹ 3,82,851", size = 28, bold = true)
                    gap(12)
                    left("Terms: 40% advance with the order, balance two days before the event.", 21)
                    left("Electricity and generator to be arranged by the client.", 21)
                    fact(
                        "vendor" to "GULZAARI WEDDING DECOR",
                        "gstin" to gst("23CEWPG4096F1Z"),
                        "date" to "2027-08-02",
                        "valid" to "2027-08-31",
                        "total" to "382851",
                    )
                    item("Main stage, floral backdrop 40 x 24 ft with LED panels", "1", "145000")
                    item("Entrance gate in marigold and fabric canopy", "2", "45000")
                    item("Vedi mandap, four pillars", "1", "68000")
                    item("Aisle flower stands", "16", "19200")
                    item("Table centrepieces", "45", "29250")
                    item("Photo booth", "1", "18000")
                },
                paper("Photographer's offer by letter", ScanKind.QUOTATION) {
                    left("Kattumaram Films", 42, true)
                    left("Wedding photography and cinema", 24)
                    left("Marine View, Kochi 682011   64980 11725", 22)
                    gap(20)
                    left("28th July 2027", 24)
                    gap(10)
                    left("Dear Neha and Vivek,", 24)
                    left("Thank you for writing to us. This is our price for your wedding", 24)
                    left("in Alappuzha on the 18th and 19th of December.", 24)
                    gap(16)
                    pair("2 x Candid photographer, both days", "64,000", 24)
                    pair("1 x Cinematic film crew", "85,000", 24)
                    pair("1 x Licensed drone pilot", "18,000", 24)
                    pair("3 x Hardbound album, 40 sheets", "39,000", 24)
                    pair("1 x Pre-wedding shoot, half day", "22,000", 24)
                    gap(10)
                    pair("Package price", "2,28,000", 24)
                    pair("Early booking offer, 10% off", "- 22,800", 24)
                    pair("You pay", "Rs. 2,05,200", 30, true)
                    gap(16)
                    left("All taxes are included. Travel within Kerala is free of charge.", 22)
                    left("This price holds until 15th August 2027.", 24)
                    left("To block the dates we need 30% in advance.", 22)
                    gap(16)
                    left("Warm regards,", 24)
                    left("Joel Kurian", 24)
                    fact(
                        "vendor" to "Kattumaram Films",
                        "date" to "2027-07-28",
                        "valid" to "2027-08-15",
                        "total" to "205200",
                    )
                    item("Candid photographer, both days", "2", "64000")
                    item("Cinematic film crew", "1", "85000")
                    item("Licensed drone pilot", "1", "18000")
                    item("Hardbound album, 40 sheets", "3", "39000")
                    item("Pre-wedding shoot, half day", "1", "22000")
                },
                paper("Bus and car hire for the baraat", ScanKind.QUOTATION) {
                    pair("RAHGUZAR BUS & CAB SERVICE", "QUOTATION", 26, true)
                    left("Near Nadra Stand, Bhopal 462001", 22)
                    left("Office 0755-2010316, Mobile 66190 35527", 22)
                    left("GSTIN " + gst("23CHXPR6027A1Z"), 22)
                    gap(16)
                    pair("To: Mrs. Sadhna Khare", "Dated 11-Sep-2027", 24)
                    left("Baraat from Bhopal to Sagar and back, 20 and 21 November", 24)
                    gap(12)
                    cols(50 to "Vehicle", 420 to "Rate, 2 days", 620 to "Nos.", 760 to "Total (Rs.)", bold = true)
                    cols(50 to "52 seater AC bus", 420 to "38,000", 620 to "2", 760 to "76,000.00")
                    cols(50 to "17 seater tempo traveller", 420 to "14,500", 620 to "3", 760 to "43,500.00")
                    cols(50 to "7 seater SUV", 420 to "9,800", 620 to "4", 760 to "39,200.00")
                    cols(50 to "Vintage car for groom", 420 to "25,000", 620 to "1", 760 to "25,000.00")
                    gap(12)
                    cols(420 to "Sub total", 760 to "1,83,700.00")
                    cols(420 to "GST 5%", 760 to "9,185.00")
                    cols(420 to "Total quote", 760 to "1,92,885.00", size = 26, bold = true)
                    gap(12)
                    left("Rates valid up to 30-Sep-2027.", 24)
                    left("Toll, parking and food for drivers extra.", 22)
                    fact(
                        "vendor" to "RAHGUZAR BUS & CAB SERVICE",
                        "gstin" to gst("23CHXPR6027A1Z"),
                        "date" to "2027-09-11",
                        "valid" to "2027-09-30",
                        "total" to "192885",
                    )
                    item("52 seater AC bus", "2", "76000")
                    item("17 seater tempo traveller", "3", "43500")
                    item("7 seater SUV", "4", "39200")
                    item("Vintage car for groom", "1", "25000")
                },
                paper("Tent house estimate in Hindi", ScanKind.QUOTATION, Script.HINDI) {
                    middle("बुरांश टेंट हाउस", 44, true)
                    middle("पंडाल, लाइट, फर्नीचर एवं बर्तन किराये पर मिलते हैं", 24)
                    middle("राजपुर मार्ग, देहरादून 248001, मो. 67890 24316", 22)
                    gap(14)
                    middle("अनुमान पत्र (कोटेशन)", 28, true)
                    pair("सेवा में: श्री गिरीश नौटियाल", "दिनांक 25 सितंबर 2027", 24)
                    gap(12)
                    cols(50 to "सामान", -580 to "मात्रा", -730 to "दर", -950 to "राशि", bold = true)
                    cols(50 to "कवर वाली कुर्सी", -580 to "400", -730 to "14", -950 to "5,600")
                    cols(50 to "गोल मेज", -580 to "40", -730 to "90", -950 to "3,600")
                    cols(50 to "वाटरप्रूफ पंडाल", -580 to "6000 वर्ग फुट", -730 to "11", -950 to "66,000")
                    left("सफेद कपड़े की छत सहित", 24)
                    cols(50 to "सोफा सेट", -580 to "8", -730 to "1,100", -950 to "8,800")
                    cols(50 to "जनरेटर 62 केवीए", -580 to "2", -730 to "9,500", -950 to "19,000")
                    cols(50 to "जंबो कूलर", -580 to "10", -730 to "650", -950 to "6,500")
                    gap(12)
                    cols(-730 to "जोड़", -950 to "1,09,500")
                    cols(-730 to "ढुलाई और मजदूरी", -950 to "10,500")
                    cols(-730 to "कुल अनुमानित खर्च", -950 to "₹ 1,20,000/-", size = 27, bold = true)
                    gap(14)
                    left("ये दरें 10 अक्टूबर 2027 तक मान्य हैं।", 24)
                    left("ऑर्डर के साथ आधी रकम अग्रिम देनी होगी।", 24)
                    fact(
                        "vendor" to "बुरांश टेंट हाउस",
                        "date" to "2027-09-25",
                        "valid" to "2027-10-10",
                        "total" to "120000",
                    )
                    item("कवर वाली कुर्सी", "400", "5600")
                    item("गोल मेज", "40", "3600")
                    item("वाटरप्रूफ पंडाल सफेद कपड़े की छत सहित", "6000", "66000")
                    item("सोफा सेट", "8", "8800")
                    item("जनरेटर 62 केवीए", "2", "19000")
                    item("जंबो कूलर", "10", "6500")
                },

                // Contracts
                paper("Agreement for lawn and hall", ScanKind.CONTRACT) {
                    middle("VENUE HIRE AGREEMENT", 34, true)
                    gap(16)
                    left("This agreement is made at Nagpur on 14th July 2027 between", 24)
                    left("Sagwan Lawns & Banquets, Hingna Road, Nagpur 440016 (Owner)", 24)
                    left("and Mr. Suhas Wankhede, Pratap Nagar, Nagpur (Hirer).", 24)
                    gap(16)
                    left("1. The Owner lets the lawn and Hall A to the Hirer for a wedding", 24)
                    left("on 4th and 5th December 2027, from 9 am to 11.30 pm.", 24, x = 82)
                    left("2. The total hire charge is Rs. 4,25,000/- (Rupees Four Lakh", 24)
                    left("Twenty Five Thousand only), GST included.", 24, x = 82)
                    left("3. The Hirer has paid an advance of Rs. 1,25,000/- by NEFT today.", 24)
                    left("4. The balance of Rs. 3,00,000/- is to be paid by 20th November", 24)
                    left("2027, before the keys are handed over.", 24, x = 82)
                    left("5. If the Hirer cancels less than 60 days before the wedding,", 24)
                    left("the advance will not be refunded.", 24, x = 82)
                    left("6. Music must stop at 10 pm. Decoration may start at 6 am.", 24)
                    gap(16)
                    left("Signed by both parties before two witnesses.", 24)
                    gap(40)
                    pair("(Owner)", "(Hirer)", 24)
                    fact(
                        "vendor" to "Sagwan Lawns & Banquets",
                        "date" to "2027-07-14",
                        "total" to "425000",
                        "paid" to "125000",
                        "open" to "300000",
                    )
                },
                paper("Band and horse contract in Hindi", ScanKind.CONTRACT, Script.HINDI) {
                    middle("रणबांकुरा बैंड एवं घोड़ी सेवा", 38, true)
                    middle("आगरा गेट, अजमेर ३०५००१, मो. ६५७२० ४४१९३", 22)
                    gap(14)
                    middle("इकरारनामा", 32, true)
                    pair("दिनांक: २१/०९/२०२७", "स्थान: अजमेर", 24)
                    gap(12)
                    left("यह इकरार बैंड मालिक और श्री जगदीश टांक, ब्यावर के बीच हुआ।", 24)
                    gap(12)
                    left("१. बैंड १९ नवंबर २०२७ को शाम ६ बजे ब्यावर में बारात के लिए", 24)
                    left("२५ वादक, सजी हुई घोड़ी और रोशनी लेकर पहुँचेगा।", 24, x = 82)
                    left("२. इस काम की कुल राशि ₹ ६८,००० (अड़सठ हजार रुपये) तय हुई।", 24)
                    left("३. आज पेशगी ₹ १८,००० नकद दी गई।", 24)
                    left("४. शेष ₹ ५०,००० बारात के दिन काम पूरा होने पर दिए जाएँगे।", 24)
                    left("५. कार्यक्रम रद्द होने पर पेशगी वापस नहीं होगी।", 24)
                    gap(40)
                    pair("हस्ताक्षर बैंड मालिक", "हस्ताक्षर ग्राहक", 24)
                    fact(
                        "vendor" to "रणबांकुरा बैंड एवं घोड़ी सेवा",
                        "date" to "2027-09-21",
                        "total" to "68000",
                        "paid" to "18000",
                        "open" to "50000",
                    )
                },

                // Receipts
                paper("Florist's receipt for a cheque", ScanKind.PAYMENT_RECEIPT) {
                    pair("PUSHPADHARA FLORISTS", "RECEIPT", 30, true)
                    left("12, Patangiya Complex, Navrangpura, Ahmedabad 380009", 22)
                    left("Ph. 079-20130187", 22)
                    gap(20)
                    pair("No. 0457", "Date 8/10/27", 26)
                    gap(16)
                    left("Received with thanks from Mr. Devansh Kothadiya", 26)
                    left("the sum of Rupees Thirty Five Thousand only", 26)
                    left("by Cheque No. 004127 dated 7/10/27, Udayachal Bank", 26)
                    left("towards advance for mandap flowers.", 26)
                    gap(24)
                    pair("Rs. 35,000/-", "For Pushpadhara Florists", 30, true)
                    gap(20)
                    left("Receipt is valid only after the cheque is cleared.", 20)
                    fact(
                        "vendor" to "PUSHPADHARA FLORISTS",
                        "invoice" to "0457",
                        "date" to "2027-10-08",
                        "amount" to "35000",
                    )
                },
                paper("Hotel advance receipt", ScanKind.PAYMENT_RECEIPT) {
                    middle("HOTEL CORAL ANCHOR", 38, true)
                    middle("Ribandar Road, Panaji, Goa 403006", 22)
                    middle("Tel 0832-2011190   GSTIN " + gst("30AACCH8813P1Z"), 22)
                    gap(16)
                    middle("ADVANCE RECEIPT", 28, true)
                    gap(12)
                    cols(50 to "Receipt No", 340 to ": ADV-22107")
                    cols(50 to "Receipt Date", 340 to ": 26-Oct-2027 16:08")
                    cols(50 to "Guest Name", 340 to ": Ms. Farah Contractor")
                    cols(50 to "Booking", 340 to ": 14 rooms and Sunset Terrace, 11-Dec-2027")
                    cols(50 to "Payment Mode", 340 to ": Credit Card ending 5518")
                    cols(50 to "Amount Received", 340 to ": INR 90,000.00", size = 28, bold = true)
                    cols(50 to "In Words", 340 to ": Ninety Thousand Only")
                    cols(50 to "Balance Payable", 340 to ": INR 1,74,000.00")
                    gap(16)
                    left("The balance is payable at check-in. Computer generated, needs no signature.", 20)
                    fact(
                        "vendor" to "HOTEL CORAL ANCHOR",
                        "gstin" to gst("30AACCH8813P1Z"),
                        "invoice" to "ADV-22107",
                        "date" to "2027-10-26",
                        "amount" to "90000",
                        "open" to "174000",
                    )
                },
                paper("Marriage hall receipt in Hindi", ScanKind.PAYMENT_RECEIPT, Script.HINDI) {
                    middle("सुरसरिता विवाह भवन", 42, true)
                    middle("हरिद्वार मार्ग, ऋषिकेश 249201, दूरभाष 0135-2011907", 22)
                    gap(14)
                    middle("रसीद", 32, true)
                    pair("रसीद क्रमांक 219", "दिनांक 11-08-2027", 26)
                    gap(16)
                    left("श्रीमती कमला रावत से विवाह भवन की बुकिंग हेतु", 26)
                    left("रुपये इक्कीस हजार मात्र नकद प्राप्त हुए।", 26)
                    gap(20)
                    left("₹ 21,000/-", 36, true)
                    gap(10)
                    left("बाकी रकम ₹ 14,000 कार्यक्रम से सात दिन पहले जमा करें।", 24)
                    gap(30)
                    pair("जमाकर्ता", "प्रबंधक के हस्ताक्षर", 24)
                    fact(
                        "vendor" to "सुरसरिता विवाह भवन",
                        "invoice" to "219",
                        "date" to "2027-08-11",
                        "amount" to "21000",
                        "open" to "14000",
                    )
                },
                paper("Mehndi artist's receipt in two languages", ScanKind.PAYMENT_RECEIPT, Script.MIXED) {
                    middle("Rangrezi Mehndi Arts", 42, true)
                    middle("दुल्हन मेहंदी एवं पार्टी मेहंदी", 26)
                    middle("Purani Kothi Road, Bhagalpur 812002   Mob. 64330 81956", 22)
                    gap(16)
                    middle("PAYMENT RECEIPT / भुगतान रसीद", 28, true)
                    gap(12)
                    pair("Receipt No. / रसीद सं.", "RM-141", 24)
                    pair("Date / दिनांक", "17 नवंबर 2027", 24)
                    pair("Received from / श्री/श्रीमती", "Saloni Jaiswal", 24)
                    pair("Amount / राशि", "₹ 7,500.00", 30, true)
                    pair("In words / शब्दों में", "सात हजार पाँच सौ रुपये मात्र", 24)
                    pair("Mode / माध्यम", "UPI", 24)
                    gap(24)
                    left("धन्यवाद! Thank you for choosing us.", 22)
                    fact(
                        "vendor" to "Rangrezi Mehndi Arts",
                        "invoice" to "RM-141",
                        "date" to "2027-11-17",
                        "amount" to "7500",
                    )
                },

                // Payment screens
                paper("Google Pay, name above the amount", ScanKind.UPI_SCREENSHOT) {
                    middle("To Vellamani Flower Mart", 30)
                    middle("₹12,500", 48, true)
                    middle("Stage flowers advance", 24)
                    middle("Completed", 26)
                    middle("5 Nov 2027, 7:42 pm", 24)
                    gap(40)
                    left("Udayachal Bank 4821", 26, true)
                    gap(14)
                    left("UPI transaction ID", 22)
                    left("730919284516", 26)
                    gap(8)
                    left("To: VELLAMANI FLOWER MART", 22)
                    left("Google Pay • vellamaniflowers.27@okicici", 24)
                    gap(8)
                    left("From: ANIRUDH K MENON (Udayachal Bank)", 22)
                    left("Google Pay • anirudhkm.tvm@oksbi", 24)
                    gap(8)
                    left("Google transaction ID", 22)
                    left("CICAgLjQ7tWmPw", 26)
                    gap(40)
                    middle("Google Pay", 28)
                    fact(
                        "payee" to "Vellamani Flower Mart",
                        "vpa" to "vellamaniflowers.27@okicici",
                        "ref" to "730919284516",
                        "date" to "2027-11-05",
                        "amount" to "12500",
                    )
                },
                paper("PhonePe payment to a tent supplier", ScanKind.UPI_SCREENSHOT) {
                    left("PhonePe", 28, true)
                    gap(10)
                    left("Transaction Successful", 34, true)
                    left("06:18 pm on 23 Oct 2027", 24)
                    gap(30)
                    left("Paid to", 24)
                    pair("Nandkishor Tent Suppliers", "₹48,000", 28, true)
                    left("nandkishortents@ybl", 24)
                    gap(30)
                    left("Transfer Details", 28, true)
                    left("Transaction ID", 22)
                    left("T2710231818204417365921", 24)
                    left("Debited from", 22)
                    pair("XXXXXXXX7712", "₹48,000", 24)
                    left("UTR: 729618553071", 24)
                    gap(30)
                    middle("Powered by UPI", 22)
                    fact(
                        "payee" to "Nandkishor Tent Suppliers",
                        "vpa" to "nandkishortents@ybl",
                        "ref" to "729618553071",
                        "date" to "2027-10-23",
                        "amount" to "48000",
                    )
                },
                paper("Paytm payment, amount first", ScanKind.UPI_SCREENSHOT) {
                    middle("Paytm", 34, true)
                    middle("Paid Successfully", 28)
                    middle("₹6,750", 48, true)
                    middle("Rupees Six Thousand Seven Hundred Fifty Only", 22)
                    gap(30)
                    left("To:", 22)
                    left("Jagmag Light Decoration", 30, true)
                    left("UPI ID: jagmaglights@ptsbi", 24)
                    gap(16)
                    left("From:", 22)
                    left("Kinjal Rathva", 28, true)
                    left("Udayachal Bank - 0937", 24)
                    gap(24)
                    left("UPI Ref No: 731711460823", 24)
                    left("13 Nov 2027, 11:05 AM", 24)
                    fact(
                        "payee" to "Jagmag Light Decoration",
                        "vpa" to "jagmaglights@ptsbi",
                        "ref" to "731711460823",
                        "date" to "2027-11-13",
                        "amount" to "6750",
                    )
                },
                paper("Payment that is still pending", ScanKind.UPI_SCREENSHOT) {
                    middle("BHIM UPI", 26, true)
                    middle("Payment Pending", 36, true)
                    middle("Your bank has not confirmed this payment yet.", 22)
                    middle("Please do not pay again for the next 48 hours.", 22)
                    gap(30)
                    pair("Amount", "₹ 20,000.00", 28, true)
                    pair("Paying to", "Ponnambalam Kalyana Mandapam", 24)
                    pair("UPI ID", "ponnambalam.mandapam@upi", 24)
                    pair("UPI Ref ID", "732809117745", 24)
                    pair("Date & Time", "24/11/2027, 09:14 AM", 24)
                    pair("From account", "Kuntala Bank XX0386", 24)
                    pair("Remarks", "Hall booking", 24)
                    gap(30)
                    middle("CHECK STATUS", 26, true)
                    fact(
                        "payee" to "Ponnambalam Kalyana Mandapam",
                        "vpa" to "ponnambalam.mandapam@upi",
                        "ref" to "732809117745",
                        "date" to "2027-11-24",
                        "amount" to "20000",
                    )
                },
                paper("Payment screen in Hindi", ScanKind.UPI_SCREENSHOT, Script.HINDI) {
                    left("लेनदेन सफल रहा", 36, true)
                    left("19 नवंबर 2027, रात 08:55 बजे", 24)
                    gap(30)
                    left("इन्हें भुगतान किया गया", 22)
                    left("मोहनलाल बग्गीवाला", 32, true)
                    left("mohanlal.baggi@ibl", 24)
                    gap(16)
                    left("₹3,500", 46, true)
                    left("संदेश: बग्गी का बयाना", 24)
                    gap(30)
                    left("यूपीआई संदर्भ संख्या", 22)
                    left("732320447719", 26)
                    left("इस खाते से कटे", 22)
                    left("उदयाचल बैंक XX4821", 26)
                    gap(30)
                    pair("स्क्रीनशॉट भेजें", "मदद लें", 24)
                    fact(
                        "payee" to "मोहनलाल बग्गीवाला",
                        "vpa" to "mohanlal.baggi@ibl",
                        "ref" to "732320447719",
                        "date" to "2027-11-19",
                        "amount" to "3500",
                    )
                },

                // Bank statements
                paper("Bank statement with plus and minus", ScanKind.BANK_STATEMENT) {
                    left("Udayachal Bank", 34, true)
                    left("Account statement, 1 Nov 2027 to 30 Nov 2027", 24)
                    left("Pranjal Saikia, Savings A/c XXXXXX4821", 22)
                    left("Branch: Uzan Bazar, Guwahati 781001", 22)
                    gap(16)
                    cols(50 to "Date", 160 to "Details", -740 to "Amount", -950 to "Balance", size = 22, bold = true)
                    cols(160 to "Opening balance", -950 to "3,12,450.00", size = 22)
                    cols(
                        50 to "02 Nov",
                        160 to "UPI Stage decoration",
                        -740 to "-50,000.00",
                        -950 to "2,62,450.00",
                        size = 22,
                    )
                    cols(
                        50 to "04 Nov",
                        160 to "ATM cash withdrawal",
                        -740 to "-10,000.00",
                        -950 to "2,52,450.00",
                        size = 22,
                    )
                    cols(
                        50 to "05 Nov",
                        160 to "NEFT Salary October",
                        -740 to "+84,500.00",
                        -950 to "3,36,950.00",
                        size = 22,
                    )
                    cols(
                        50 to "09 Nov",
                        160 to "Card purchase, footwear",
                        -740 to "-6,480.50",
                        -950 to "3,30,469.50",
                        size = 22,
                    )
                    cols(
                        50 to "11 Nov",
                        160 to "UPI from Nabanita",
                        -740 to "+25,000.00",
                        -950 to "3,55,469.50",
                        size = 22,
                    )
                    cols(
                        50 to "15 Nov",
                        160 to "Cheque 000218 banquet hall",
                        -740 to "-1,20,000.00",
                        -950 to "2,35,469.50",
                        size = 22,
                    )
                    cols(
                        50 to "18 Nov",
                        160 to "UPI Dhol party",
                        -740 to "-11,000.00",
                        -950 to "2,24,469.50",
                        size = 22,
                    )
                    cols(
                        50 to "21 Nov",
                        160 to "Electricity bill autopay",
                        -740 to "-3,264.00",
                        -950 to "2,21,205.50",
                        size = 22,
                    )
                    cols(
                        50 to "23 Nov",
                        160 to "Cash deposit at branch",
                        -740 to "+51,000.00",
                        -950 to "2,72,205.50",
                        size = 22,
                    )
                    cols(
                        50 to "27 Nov",
                        160 to "UPI Sweets for guests",
                        -740 to "-18,750.00",
                        -950 to "2,53,455.50",
                        size = 22,
                    )
                    cols(
                        50 to "30 Nov",
                        160 to "Interest credited",
                        -740 to "+1,812.00",
                        -950 to "2,55,267.50",
                        size = 22,
                    )
                    cols(160 to "Closing balance", -950 to "2,55,267.50", size = 22, bold = true)
                    gap(16)
                    left("Please report any difference within 15 days.", 20)
                    entries = 11
                    fact("out" to "219494.5", "into" to "162312")
                },
                paper("Bank statement with Dr and Cr", ScanKind.BANK_STATEMENT) {
                    middle("KUNTALA CO-OPERATIVE BANK LTD.", 30, true)
                    middle("Branch: Station Road, Karad 415110   IFSC: KNTL0000041", 21)
                    gap(12)
                    pair("A/c Name: SAVITA RAMESH JADHAV", "A/c Type: SB", 22)
                    pair("A/c No: 004112000386", "Period: 01-10-2027 to 31-10-2027", 22)
                    gap(12)
                    cols(
                        50 to "Txn Date",
                        180 to "Particulars",
                        465 to "Chq/Ref No",
                        -770 to "Amount",
                        -950 to "Balance",
                        size = 20,
                        bold = true,
                    )
                    cols(180 to "BY BALANCE B/F", -950 to "1,20,230.00 Cr", size = 20)
                    cols(
                        50 to "04-10-2027",
                        180 to "UPI/BAND ADVANCE",
                        465 to "727711034821",
                        -770 to "15,000.00 Dr",
                        -950 to "1,05,230.00 Cr",
                        size = 20,
                    )
                    cols(
                        50 to "06-10-2027",
                        180 to "NEFT/AUNT SANGLI",
                        -770 to "21,000.00 Cr",
                        -950 to "1,26,230.00 Cr",
                        size = 20,
                    )
                    cols(
                        50 to "08-10-2027",
                        180 to "CHQ PAID/SAREES",
                        465 to "104551",
                        -770 to "47,360.00 Dr",
                        -950 to "78,870.00 Cr",
                        size = 20,
                    )
                    cols(
                        50 to "12-10-2027",
                        180 to "CASH DEPOSIT",
                        -770 to "1,00,000.00 Cr",
                        -950 to "1,78,870.00 Cr",
                        size = 20,
                    )
                    cols(
                        50 to "12-10-2027",
                        180 to "SMS CHARGES",
                        -770 to "17.70 Dr",
                        -950 to "1,78,852.30 Cr",
                        size = 20,
                    )
                    cols(
                        50 to "19-10-2027",
                        180 to "IMPS/CARD PRINTING",
                        465 to "729214380665",
                        -770 to "9,440.00 Dr",
                        -950 to "1,69,412.30 Cr",
                        size = 20,
                    )
                    cols(
                        50 to "22-10-2027",
                        180 to "SELF WITHDRAWAL",
                        465 to "104552",
                        -770 to "40,000.00 Dr",
                        -950 to "1,29,412.30 Cr",
                        size = 20,
                    )
                    cols(
                        50 to "26-10-2027",
                        180 to "UPI/RAMESH MAMA",
                        465 to "729910572238",
                        -770 to "11,000.00 Cr",
                        -950 to "1,40,412.30 Cr",
                        size = 20,
                    )
                    cols(
                        50 to "28-10-2027",
                        180 to "LOAN EMI",
                        -770 to "12,350.00 Dr",
                        -950 to "1,28,062.30 Cr",
                        size = 20,
                    )
                    cols(180 to "BALANCE C/F", -950 to "1,28,062.30 Cr", size = 20, bold = true)
                    gap(12)
                    pair("Total Debits: 6", "1,24,167.70", 21)
                    pair("Total Credits: 3", "1,32,000.00", 21)
                    middle("*** End of statement ***", 20)
                    entries = 9
                    fact("out" to "124167.7", "into" to "132000")
                },

                // Lists
                paper("Shopping list for the sangeet", ScanKind.GROCERY_LIST) {
                    left("Things to buy - Sangeet dinner (150 guests)", 30, true)
                    gap(16)
                    left("Vegetables", 26, true)
                    left("Potato - 30 kg", 26)
                    left("Onion - 25 kg", 26)
                    left("Tomato - 20 kg", 26)
                    left("Green chilli - 2 kg", 26)
                    gap(12)
                    left("From the grocer", 26, true)
                    left("Basmati rice - 20 kg", 26)
                    left("Rajma - 8 kg", 26)
                    left("Maida - 15 kg", 26)
                    left("Refined oil - 2 tins", 26)
                    left("Kasuri methi - 500 g", 26)
                    gap(12)
                    left("Other", 26, true)
                    left("Paper plates - 400", 26)
                    left("Water glasses - 600", 26)
                    left("Gas cylinder - 3", 26)
                    left("Garbage bags - 5 packets", 26)
                    item("Potato", "30", "")
                    item("Onion", "25", "")
                    item("Tomato", "20", "")
                    item("Green chilli", "2", "")
                    item("Basmati rice", "20", "")
                    item("Rajma", "8", "")
                    item("Maida", "15", "")
                    item("Refined oil", "2", "")
                    item("Kasuri methi", "500", "")
                    item("Paper plates", "400", "")
                    item("Water glasses", "600", "")
                    item("Gas cylinder", "3", "")
                    item("Garbage bags", "5", "")
                },
                paper("Halwai's list with Devanagari digits", ScanKind.GROCERY_LIST, Script.HINDI) {
                    middle("हलवाई के सामान की सूची", 34, true)
                    middle("२५० मेहमानों का खाना", 24)
                    gap(16)
                    cols(50 to "१.", 110 to "आटा", 520 to "४० किलो", size = 28)
                    cols(50 to "२.", 110 to "मैदा", 520 to "२५ किलो", size = 28)
                    cols(50 to "३.", 110 to "सूजी", 520 to "१० किलो", size = 28)
                    cols(50 to "४.", 110 to "रिफाइंड तेल", 520 to "३ टीन", size = 28)
                    cols(50 to "५.", 110 to "चीनी", 520 to "३५ किलो", size = 28)
                    cols(50 to "६.", 110 to "मावा", 520 to "१५ किलो", size = 28)
                    cols(50 to "७.", 110 to "पनीर", 520 to "२० किलो", size = 28)
                    cols(50 to "८.", 110 to "दही", 520 to "३० किलो", size = 28)
                    cols(50 to "९.", 110 to "हल्दी", 520 to "५०० ग्राम", size = 28)
                    cols(50 to "१०.", 110 to "गरम मसाला", 520 to "१ किलो", size = 28)
                    cols(50 to "११.", 110 to "नमक", 520 to "६ पैकेट", size = 28)
                    cols(50 to "१२.", 110 to "कोयला", 520 to "४ बोरी", size = 28)
                    gap(16)
                    left("सारा सामान शुक्रवार सुबह तक पहुँचा दें।", 24)
                    item("आटा", "40", "")
                    item("मैदा", "25", "")
                    item("सूजी", "10", "")
                    item("रिफाइंड तेल", "3", "")
                    item("चीनी", "35", "")
                    item("मावा", "15", "")
                    item("पनीर", "20", "")
                    item("दही", "30", "")
                    item("हल्दी", "500", "")
                    item("गरम मसाला", "1", "")
                    item("नमक", "6", "")
                    item("कोयला", "4", "")
                },
                paper("Puja things in two columns", ScanKind.GROCERY_LIST, Script.HINDI) {
                    middle("विवाह पूजन सामग्री", 36, true)
                    middle("पंडित जी की दी हुई सूची", 24)
                    gap(18)
                    cols(50 to "रोली", -440 to "100 ग्राम", 540 to "पान के पत्ते", -950 to "25 नग", size = 26)
                    cols(50 to "मौली", -440 to "5 गोले", 540 to "गंगाजल", -950 to "2 बोतल", size = 26)
                    cols(50 to "सुपारी", -440 to "21 नग", 540 to "लाल कपड़ा", -950 to "3 मीटर", size = 26)
                    cols(50 to "नारियल", -440 to "11 नग", 540 to "हवन सामग्री", -950 to "2 किलो", size = 26)
                    cols(50 to "कपूर", -440 to "50 ग्राम", 540 to "आम की लकड़ी", -950 to "5 किलो", size = 26)
                    cols(50 to "शहद", -440 to "250 ग्राम", 540 to "देसी घी", -950 to "1.5 किलो", size = 26)
                    cols(50 to "मिट्टी के दीये", -440 to "51 नग", 540 to "फूल माला", -950 to "8 नग", size = 26)
                    item("रोली", "100", "")
                    item("पान के पत्ते", "25", "")
                    item("मौली", "5", "")
                    item("गंगाजल", "2", "")
                    item("सुपारी", "21", "")
                    item("लाल कपड़ा", "3", "")
                    item("नारियल", "11", "")
                    item("हवन सामग्री", "2", "")
                    item("कपूर", "50", "")
                    item("आम की लकड़ी", "5", "")
                    item("शहद", "250", "")
                    item("देसी घी", "1.5", "")
                    item("मिट्टी के दीये", "51", "")
                    item("फूल माला", "8", "")
                },
                paper("Breakfast list, quantity first", ScanKind.GROCERY_LIST, Script.MIXED) {
                    left("Haldi के दिन का नाश्ता", 32, true)
                    gap(16)
                    left("8 kg पोहा", 28)
                    left("3 kg मूंगफली दाना", 28)
                    left("5 ltr Mustard oil", 28)
                    left("2 kg चाय पत्ती", 28)
                    left("40 ltr दूध", 28)
                    left("10 kg Sugar", 28)
                    left("24 pkt Biscuit", 28)
                    left("6 kg नमकीन", 28)
                    left("1.5 kg हरी मिर्च", 28)
                    left("300 pcs Paper cup", 28)
                    left("4 box Tissue", 28)
                    item("पोहा", "8", "")
                    item("मूंगफली दाना", "3", "")
                    item("Mustard oil", "5", "")
                    item("चाय पत्ती", "2", "")
                    item("दूध", "40", "")
                    item("Sugar", "10", "")
                    item("Biscuit", "24", "")
                    item("नमकीन", "6", "")
                    item("हरी मिर्च", "1.5", "")
                    item("Paper cup", "300", "")
                    item("Tissue", "4", "")
                },

                // Guests
                paper("Guest list with phone numbers", ScanKind.GUEST_LIST) {
                    middle("GUEST LIST - BRIDE'S SIDE", 32, true)
                    gap(16)
                    cols(
                        50 to "No",
                        110 to "Name",
                        520 to "City",
                        680 to "Mobile",
                        -950 to "Persons",
                        size = 22,
                        bold = true,
                    )
                    cols(
                        50 to "1",
                        110 to "Arvind Bhosale & family",
                        520 to "Satara",
                        680 to "64120 55813",
                        -950 to "5",
                        size = 22,
                    )
                    cols(
                        50 to "2",
                        110 to "Dr. Shalini Karandikar",
                        520 to "Pune",
                        680 to "65013 77240",
                        -950 to "2",
                        size = 22,
                    )
                    cols(
                        50 to "3",
                        110 to "Col. Baldev Singh Gill",
                        520 to "Pathankot",
                        680 to "66731 20954",
                        -950 to "3",
                        size = 22,
                    )
                    cols(
                        50 to "4",
                        110 to "Fernandes Uncle & Aunty",
                        520 to "Vasai",
                        680 to "67402 18836",
                        -950 to "2",
                        size = 22,
                    )
                    cols(
                        50 to "5",
                        110 to "Nusrat Mirza",
                        520 to "Bhopal",
                        680 to "68255 40071",
                        -950 to "4",
                        size = 22,
                    )
                    cols(
                        50 to "6",
                        110 to "Prof. T. K. Raghavan",
                        520 to "Chennai",
                        680 to "64907 63328",
                        -950 to "2",
                        size = 22,
                    )
                    cols(50 to "7", 110 to "Lata Maushi", 520 to "Kolhapur", -950 to "6", size = 22)
                    cols(50 to "8", 110 to "Office friends", 520 to "Mumbai", -950 to "12", size = 22)
                    cols(
                        50 to "9",
                        110 to "Jignesh Patel & family",
                        520 to "Surat",
                        680 to "65548 91307",
                        -950 to "4",
                        size = 22,
                    )
                    cols(
                        50 to "10",
                        110 to "Pallavi Sen",
                        520 to "Siliguri",
                        680 to "66816 02479",
                        -950 to "1",
                        size = 22,
                    )
                    gap(8)
                    cols(110 to "Total", -950 to "41", size = 24, bold = true)
                    item("Arvind Bhosale & family", "5", "")
                    item("Dr. Shalini Karandikar", "2", "")
                    item("Col. Baldev Singh Gill", "3", "")
                    item("Fernandes Uncle & Aunty", "2", "")
                    item("Nusrat Mirza", "4", "")
                    item("Prof. T. K. Raghavan", "2", "")
                    item("Lata Maushi", "6", "")
                    item("Office friends", "12", "")
                    item("Jignesh Patel & family", "4", "")
                    item("Pallavi Sen", "1", "")
                },
                paper("Baraat list in Hindi", ScanKind.GUEST_LIST, Script.HINDI) {
                    middle("बारात में आने वालों की सूची", 34, true)
                    gap(16)
                    pair("नाम", "कितने लोग", 24, true)
                    left("गाँव से", 24, true)
                    pair("रामखिलावन चौधरी", "4", 26)
                    pair("हरदेव प्रजापति", "2", 26)
                    pair("मास्टर शिवचरण जी", "3", 26)
                    left("ननिहाल से", 24, true)
                    pair("बलराम मामा", "7", 26)
                    pair("नाना जी और नानी जी", "2", 26)
                    pair("सरोज मौसी", "5", 26)
                    left("दोस्त", 24, true)
                    pair("अंकुर जैन", "1", 26)
                    pair("इमरान कुरैशी", "2", 26)
                    pair("सुखविंदर सिंह", "3", 26)
                    gap(10)
                    pair("कुल", "29", 28, true)
                    item("रामखिलावन चौधरी", "4", "")
                    item("हरदेव प्रजापति", "2", "")
                    item("मास्टर शिवचरण जी", "3", "")
                    item("बलराम मामा", "7", "")
                    item("नाना जी और नानी जी", "2", "")
                    item("सरोज मौसी", "5", "")
                    item("अंकुर जैन", "1", "")
                    item("इमरान कुरैशी", "2", "")
                    item("सुखविंदर सिंह", "3", "")
                },

                // Invitation, envelopes and a slip
                paper("Wedding invitation", ScanKind.INVITATION) {
                    middle("|| Shree Ganeshaya Namah ||", 22)
                    gap(20)
                    middle("Smt. Vasundhara & Shri Madhav Phadnis", 30, true)
                    middle("request the honour of your presence", 24)
                    middle("at the wedding of their daughter", 24)
                    gap(10)
                    middle("Ketaki", 48, true)
                    middle("with", 24)
                    middle("Aniruddha", 48, true)
                    middle("son of Smt. Rohini & Shri Prakash Gokhale", 24)
                    gap(20)
                    middle("on Sunday, 28th November 2027", 32, true)
                    middle("Muhurat 11:42 am, lunch from 12:30 pm", 24)
                    gap(20)
                    middle("Venue", 22, true)
                    middle("Nakshatraban Karyalaya, Erandwane, Pune 411004", 24)
                    gap(16)
                    middle("Haldi at our home on Saturday, 27th November, 4 pm", 22)
                    gap(16)
                    middle("R.S.V.P. Phadnis family, 64015 92280", 22)
                    middle("Your blessings are the only gift we wish for.", 22)
                    fact("date" to "2027-11-28")
                },
                paper("Gift envelope in English", ScanKind.GIFT_ENVELOPE) {
                    middle("Best Wishes on Your Wedding", 36, true)
                    gap(40)
                    left("To: Kavya & Rohan", 28)
                    left("From: Meenakshi and Sundaram Iyer", 28)
                    gap(24)
                    left("Rs. 5,001/-", 34, true)
                    left("12 Dec 2027", 24)
                    fact("person" to "Meenakshi and Sundaram Iyer", "amount" to "5001", "date" to "2027-12-12")
                },
                paper("Shagun envelope in Hindi", ScanKind.GIFT_ENVELOPE, Script.HINDI) {
                    middle("॥ शुभ विवाह ॥", 34, true)
                    middle("वर-वधू को हार्दिक शुभकामनाएँ", 26)
                    gap(30)
                    middle("शगुन ₹ 2,100", 40, true)
                    middle("दो हजार एक सौ रुपये", 24)
                    gap(30)
                    left("भेंटकर्ता: हरिओम दीक्षित", 28)
                    left("गोविंद नगर, मथुरा", 24)
                    fact("person" to "हरिओम दीक्षित", "amount" to "2100")
                },
                paper("Slip of small expenses", ScanKind.HANDWRITTEN, Script.MIXED) {
                    cols(50 to "छोटा खर्च", -620 to "18/11/27", size = 28)
                    gap(16)
                    cols(50 to "Auto station tak", -620 to "240", size = 28)
                    cols(50 to "चाय नाश्ता", -620 to "380", size = 28)
                    cols(50 to "फूल माला", -620 to "1150", size = 28)
                    cols(50 to "Petrol", -620 to "800", size = 28)
                    cols(50 to "हलवाई को टिप", -620 to "500", size = 28)
                    cols(50 to "Photocopy", -620 to "65", size = 28)
                    gap(10)
                    cols(50 to "Total", -620 to "3135", size = 30, bold = true)
                    fact("date" to "2027-11-18", "total" to "3135")
                    item("Auto station tak", "", "240")
                    item("चाय नाश्ता", "", "380")
                    item("फूल माला", "", "1150")
                    item("Petrol", "", "800")
                    item("हलवाई को टिप", "", "500")
                    item("Photocopy", "", "65")
                },
            )
            .mapIndexed { i, p ->
                Sample(101 + i, p.title, p.kind, p.script, p.y + 50, p.prints, p.facts, p.items, p.entries)
            }
}
