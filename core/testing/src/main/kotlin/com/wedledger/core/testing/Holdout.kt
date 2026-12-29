package com.wedledger.core.testing

import com.wedledger.core.model.ScanKind

/** Synthetic layouts added after tuning on Samples and Unseen. Keep the first-run scores separately. */
object Holdout {
    val ALL =
        listOf(
                Paper("Produce delivery", ScanKind.GROCERY_BILL, Script.ENGLISH).apply {
                    middle("Riverbend Vegetables", 38, true)
                    left("Wholesale fruit and vegetables")
                    pair("Invoice No: RB-614", "Date 17/09/2027")
                    gap()
                    cols(50 to "Description", -510 to "Qty", -720 to "Rate", -950 to "Amount")
                    cols(50 to "Tomato", -510 to "18 kg", -720 to "32.50", -950 to "585.00")
                    cols(50 to "Onion", -510 to "40 kg", -720 to "26.00", -950 to "1040.00")
                    pair("Grand Total", "1,625.00", 34, true)
                    fact(
                        "vendor" to "Riverbend Vegetables",
                        "invoice" to "RB-614",
                        "date" to "2027-09-17",
                        "total" to "1625",
                    )
                    item("Tomato", "18", "585")
                    item("Onion", "40", "1040")
                },
                Paper("रसोई का बिल", ScanKind.GROCERY_BILL, Script.HINDI).apply {
                    middle("नीलकमल किराना स्टोर", 38, true)
                    pair("बिल नं ७८१", "दिनांक २२/१०/२०२७")
                    gap()
                    cols(50 to "सामान", -490 to "मात्रा", -690 to "दर", -950 to "रकम")
                    cols(50 to "घी", -490 to "८ किलो", -690 to "६१०", -950 to "४८८०")
                    cols(50 to "चावल", -490 to "२० किलो", -690 to "७५", -950 to "१५००")
                    pair("कुल राशि", "६३८०", 34, true)
                    fact(
                        "vendor" to "नीलकमल किराना स्टोर",
                        "invoice" to "781",
                        "date" to "2027-10-22",
                        "total" to "6380",
                    )
                    item("घी", "8", "4880")
                    item("चावल", "20", "1500")
                },
                Paper("Lunch service", ScanKind.CATERING_BILL, Script.MIXED).apply {
                    middle("Bela Catering Services", 36, true)
                    middle("Wedding buffet and live counters")
                    pair("Bill No 914", "28 Nov 2027")
                    left("Venue - गंगा भवन")
                    gap()
                    left("Lunch buffet")
                    pair("125 plates x 440", "55,000")
                    pair("Total", "55,000", 32, true)
                    pair("Advance paid", "12,000")
                    pair("Balance due", "43,000")
                    fact(
                        "vendor" to "Bela Catering Services",
                        "invoice" to "914",
                        "date" to "2027-11-28",
                        "total" to "55000",
                        "paid" to "12000",
                    )
                    item("Lunch buffet", "125", "55000")
                },
                Paper("Deposit", ScanKind.UPI_SCREENSHOT, Script.ENGLISH).apply {
                    middle("Payment successful", 32, true)
                    middle("₹8,750", 54, true)
                    middle("Paid to: Marigold Lights", 32)
                    middle("marigoldlights@upi")
                    gap()
                    middle("16 October 2027, 6:45 pm")
                    left("UPI transaction ID")
                    left("728912344567")
                    fact(
                        "amount" to "8750",
                        "vpa" to "marigoldlights@upi",
                        "ref" to "728912344567",
                        "date" to "2027-10-16",
                    )
                },
                Paper("प्रसाद", ScanKind.GROCERY_LIST, Script.HINDI).apply {
                    middle("किराना सूची", 38, true)
                    gap()
                    for ((name, qty) in listOf("गुड़" to "5", "सूजी" to "8", "बादाम" to "2", "किशमिश" to "3")) {
                        pair(name, "$qty किलो", 32)
                        item(name, qty, "")
                    }
                },
                Paper("Blessings", ScanKind.GIFT_ENVELOPE, Script.ENGLISH).apply {
                    middle("With blessings", 34)
                    gap()
                    middle("From: Ritu and Mohan Verma", 30, true)
                    middle("Shagun Rs. 2,501", 40, true)
                    middle("21/11/2027")
                    fact("amount" to "2501", "person" to "Ritu and Mohan Verma", "date" to "2027-11-21")
                },
            )
            .mapIndexed { i, p ->
                Sample(201 + i, p.title, p.kind, p.script, p.y + 50, p.prints, p.facts, p.items, p.entries)
            }
}
