package com.wedledger.core.reading

import com.wedledger.core.model.ScanKind
import java.time.LocalDate

/**
 * From the words of the recognition to facts. It works without Android and without a network, so every rule in it can
 * be tested on its own.
 */
object Reader {
    class Result(
        val kind: ScanKind,
        val reading: Reading,
        /** There is hardly a readable word on the page. */
        val empty: Boolean,
        val others: List<ScanKind>,
    )

    /** [kind] is what the user said it is; without it, it is guessed. */
    fun read(pages: List<PageText>, today: LocalDate, kind: ScanKind? = null, ms: Long = 0): Result {
        val rows = Row.of(pages)
        val words = rows.flatMap { it.words }
        val letters = words.sumOf { w -> w.t.count(Char::isLetterOrDigit) }
        val guess = Kinds.guess(rows)
        val k = kind ?: guess.kind
        if (letters < 4 || words.count { it.sure >= 30 } == 0)
            return Result(k, Reading(pages, kindSure = 0, ms = ms), true, guess.others)
        val b: Bills.Result? =
            when (k) {
                ScanKind.GROCERY_BILL,
                ScanKind.CATERING_BILL,
                ScanKind.JEWELLERY_BILL,
                ScanKind.CLOTHING_BILL,
                ScanKind.HANDWRITTEN -> Bills.read(rows, today)
                ScanKind.QUOTATION,
                ScanKind.CONTRACT -> Slips.agreement(rows, today, k == ScanKind.CONTRACT)
                else -> null
            }
        val found =
            b?.found
                ?: when (k) {
                    ScanKind.UPI_SCREENSHOT -> Slips.payment(rows, today)
                    ScanKind.PAYMENT_RECEIPT -> Slips.receipt(rows, today)
                    ScanKind.GIFT_ENVELOPE -> Slips.envelope(rows)
                    ScanKind.NIKAHNAMA,
                    ScanKind.MAHR_AGREEMENT -> Slips.marriage(rows)
                    ScanKind.INVITATION -> Slips.marriage(rows).filter { it.key == "date" }
                    else -> emptyList()
                }
        val items =
            b?.items
                ?: when (k) {
                    ScanKind.GROCERY_LIST -> Lists.groceries(rows)
                    ScanKind.GUEST_LIST -> Lists.guests(rows)
                    else -> emptyList()
                }
        return Result(
            k,
            Reading(
                pages,
                found,
                items,
                if (k == ScanKind.BANK_STATEMENT) Statements.read(rows) else emptyList(),
                kindSure = if (kind != null) 100 else guess.sure,
                ms = ms,
            ),
            false,
            guess.others,
        )
    }

    /** The text of all pages, line by line, for searching and copying. */
    fun text(pages: List<PageText>) = Row.of(pages).joinToString("\n") { it.text }

    /**
     * The same bill gives the same print, however it was photographed: its number and total, or without a number its
     * vendor, day and total.
     */
    fun print(r: Reading): String {
        val total =
            r.value("total").ifEmpty { r.value("amount") }.toBigDecimalOrNull()?.movePointRight(2)?.toLong()
                ?: return r.value("ref").let { if (it.length >= 10) "ref:$it" else "" }
        val ref = r.value("ref")
        val no = r.value("invoice").filter(Char::isLetterOrDigit).uppercase()
        val who =
            Names.sound(r.value("gstin").ifEmpty { r.value("vendor").ifEmpty { r.value("payee") } }.replace(" ", ""))
        return if (ref.length >= 10) "ref:$ref"
        else if (no.length >= 2) "no:$no:$total"
        else if (who.isNotEmpty() && r.value("date").isNotEmpty()) "of:$who:${r.value("date")}:$total" else ""
    }
}
