package com.wedledger.core.data

import com.wedledger.core.finance.Books
import com.wedledger.core.model.*
import com.wedledger.core.reading.Names
import com.wedledger.core.reading.Reading
import com.wedledger.core.reading.Topics
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What makes the app think so. It is shown with every suggestion. */
enum class Why {
    GSTIN,
    UPI,
    PHONE,
    NAME,
    RULE,
    BEFORE,
    CONTRACT,
    KIND,
    WORDS,
    DAY,
}

class Suggestion(val id: String, val sure: Int, val why: Why, val word: String = "")

/** An entry or paper that may be the same as this one. */
class Twin(
    val kind: String,
    val id: String,
    val title: String,
    val amount: Money?,
    val date: LocalDate?,
    val sure: Int,
    val reason: Reason,
) {
    enum class Reason {
        REFERENCE,
        INVOICE,
        AMOUNT_AND_DAY,
        AMOUNT,
        PAPER,
    }
}

/**
 * How a scan fits into this wedding's books. Worked out anew each time, because the books change while the scan waits.
 * Everything here is a proposal.
 */
class Links(
    val vendors: List<Suggestion>,
    val category: Suggestion?,
    val ceremony: Suggestion?,
    val contract: Contract?,
    val twins: List<Twin>,
    /** Bills of this vendor that are still open: what a payment slip may belong to. */
    val bills: List<Pair<Expense, Money>>,
) {
    val vendor
        get() = vendors.firstOrNull()?.takeIf { it.sure >= 80 }

    companion object {
        fun amount(r: Reading): Money? =
            (r.value("total").ifEmpty { r.value("amount") })
                .toBigDecimalOrNull()
                ?.let {
                    runCatching {
                            Money(it.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact())
                        }
                        .getOrNull()
                }
                ?.takeIf { it.isPositive }

        fun date(r: Reading): LocalDate? = r.value("date").let { runCatching { LocalDate.parse(it) }.getOrNull() }

        private fun digits(t: String) = t.latinDigits().filter(Char::isDigit).takeLast(10)

        /** By this a vendor is recognised again: the GST number if there is one, otherwise the sound of the name. */
        fun pattern(r: Reading): String =
            r["gstin"]?.takeIf { it.sure >= 90 }?.value
                ?: Names.sound(r.value("vendor").ifEmpty { r.value("payee") }.replace(" ", ""))

        fun of(s: Scan, r: Reading, b: Books, p: Papers): Links {
            val w = b.wedding.id
            val name = r.value("vendor").ifEmpty { r.value("payee") }
            val rule = p.rules.find { it.enabled && it.pattern == pattern(r) && it.pattern.length >= 3 }
            val gstin = r.value("gstin")
            val phone = digits(r.value("phone"))
            val found = ArrayList<Suggestion>()
            for (v in b.vendors.filter { !it.archived }) {
                val m = if (name.isEmpty()) 0 else Names.match(name, v.name)
                if (gstin.length == 15 && v.gstin.equals(gstin, true)) found += Suggestion(v.id, 100, Why.GSTIN)
                else if (rule?.vendorId == v.id) found += Suggestion(v.id, 97, Why.RULE)
                else if (v.upi.isNotBlank() && v.upi.equals(r.value("vpa"), true))
                    found += Suggestion(v.id, 97, Why.UPI)
                else if (phone.length == 10 && digits(v.phone) == phone) found += Suggestion(v.id, 95, Why.PHONE)
                else if (m >= 72) found += Suggestion(v.id, minOf(m, 94), Why.NAME)
            }
            val vendors = found.sortedByDescending { it.sure }
            val vendor = r.chosen["vendor"] ?: vendors.firstOrNull()?.takeIf { it.sure >= 80 }?.id
            val deals = b.contracts.filter { it.vendorId == vendor && it.status.binds }
            val contract = deals.singleOrNull() ?: deals.firstOrNull { b.unbilled(it).isPositive }
            val before =
                b.expenses
                    .filter { it.vendorId == vendor && vendor != null }
                    .groupingBy { it.categoryId }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
            val words = Topics.of((listOf(name) + r.items.map { it.name } + r.value("note")).joinToString(" "))
            val byKind =
                when (s.kind) {
                    ScanKind.GROCERY_BILL -> "groceries"
                    ScanKind.JEWELLERY_BILL -> "jewellery"
                    ScanKind.CLOTHING_BILL -> "attire"
                    ScanKind.CATERING_BILL -> "caterer"
                    else -> null
                }
            fun known(id: String?) = id?.takeIf { b.category(it) != null }
            val category =
                known(rule?.categoryId)?.let { Suggestion(it, 95, Why.RULE) }
                    ?: known(contract?.categoryId)?.let { Suggestion(it, 92, Why.CONTRACT) }
                    ?: known(before)?.let { Suggestion(it, 88, Why.BEFORE) }
                    ?: known(byKind?.let { Catalogue.categoryId(w, it) })?.let { Suggestion(it, 84, Why.KIND) }
                    ?: words?.let { h ->
                        known(Catalogue.categoryId(w, h.key))?.let {
                            Suggestion(it, minOf(h.sure, 82), Why.WORDS, h.word)
                        }
                    }
            val day = date(r)
            val sum = amount(r)
            val on = b.ceremonies.filter { it.date != null && it.date == day }
            val ceremony =
                rule?.ceremonyId?.takeIf { b.ceremony(it) != null }?.let { Suggestion(it, 85, Why.RULE) }
                    ?: contract?.ceremonyId?.let { Suggestion(it, 88, Why.CONTRACT) }
                    ?: on.singleOrNull()?.let { Suggestion(it.id, 62, Why.DAY) }
            val open =
                if (vendor == null) emptyList()
                else
                    b.expenses
                        .filter { it.vendorId == vendor }
                        .map { it to b.due(it) }
                        .filter { it.second.isPositive }
                        .sortedBy { (e, d) ->
                            if (sum != null && d == sum) 0L
                            else if (sum != null) kotlin.math.abs((d - sum).paise) + 1 else e.date.toEpochDay()
                        }
            return Links(vendors, category, ceremony, contract, twins(s, r, b, p, vendor, name, sum, day), open)
        }

        private fun twins(
            s: Scan,
            r: Reading,
            b: Books,
            p: Papers,
            vendor: String?,
            name: String,
            sum: Money?,
            day: LocalDate?,
        ): List<Twin> {
            val out = ArrayList<Twin>()
            val slip = s.kind == ScanKind.UPI_SCREENSHOT || s.kind == ScanKind.PAYMENT_RECEIPT
            val no = r.value("invoice").filter(Char::isLetterOrDigit).uppercase()
            val ref = r.value("ref").trim()
            fun near(d: LocalDate) = day?.let { kotlin.math.abs(ChronoUnit.DAYS.between(it, d)) } ?: 99L
            if (ref.length >= 8)
                b.counted
                    .filter { it.reference.filter(Char::isLetterOrDigit).equals(ref, true) }
                    .forEach { out += Twin("payment", it.id, it.payee, it.amount, it.date, 99, Twin.Reason.REFERENCE) }
            if (slip && sum != null)
                b.counted
                    .filter { x ->
                        x.amount == sum &&
                            out.none { it.id == x.id } &&
                            near(x.date) <= 2 &&
                            (vendor != null && x.vendorId == vendor ||
                                name.isNotEmpty() && Names.match(name, x.payee) >= 72)
                    }
                    .forEach {
                        out +=
                            Twin(
                                "payment",
                                it.id,
                                it.payee,
                                it.amount,
                                it.date,
                                if (near(it.date) == 0L) 88 else 78,
                                Twin.Reason.AMOUNT_AND_DAY,
                            )
                    }
            if (!slip)
                for (e in b.expenses) {
                    val same =
                        vendor != null && e.vendorId == vendor ||
                            name.isNotEmpty() && Names.match(name, b.vendor(e.vendorId)?.name ?: e.title) >= 80
                    val number = no.length >= 2 && e.invoiceNo.filter(Char::isLetterOrDigit).equals(no, true)
                    val sure =
                        when {
                            same && number -> 98
                            sum != null && e.amount == sum && same && near(e.date) == 0L -> 95
                            sum != null && e.amount == sum && same && near(e.date) <= 4 -> 84
                            sum != null && e.amount == sum && number -> 90
                            sum != null && e.amount == sum && near(e.date) == 0L -> 60
                            else -> 0
                        }
                    if (sure > 0)
                        out +=
                            Twin(
                                "expense",
                                e.id,
                                b.vendor(e.vendorId)?.name ?: e.title,
                                e.amount,
                                e.date,
                                sure,
                                if (number) Twin.Reason.INVOICE
                                else if (sure >= 84) Twin.Reason.AMOUNT_AND_DAY else Twin.Reason.AMOUNT,
                            )
                }
            if (s.fingerprint.isNotEmpty())
                p.scans
                    .filter {
                        it.id != s.id &&
                            it.fingerprint == s.fingerprint &&
                            it.status != ScanStatus.DISCARDED &&
                            (it.resultId == null || out.none { t -> t.id == it.resultId })
                    }
                    .forEach { x ->
                        out +=
                            Twin(
                                "scan",
                                x.id,
                                x.reading.let { q -> q.value("vendor").ifEmpty { q.value("payee") } },
                                amount(x.reading),
                                date(x.reading),
                                97,
                                Twin.Reason.PAPER,
                            )
                    }
            return out.sortedByDescending { it.sure }
        }
    }
}

/**
 * Entering without a look, for those who switched it on: only bills whose sums prove themselves, of a vendor that was
 * confirmed before, without a double, and up to a limit. They are entered as unpaid.
 */
object SureScans {
    const val LIMIT = "scan.auto.most"
    val MOST = 10_000.rupees

    fun fits(s: Scan, r: Reading, l: Links, most: Money): Boolean {
        val sum = Links.amount(r) ?: return false
        fun sure(k: String, n: Int) = (r[k]?.sure ?: 0) >= n
        return s.status == ScanStatus.REVIEW &&
            s.kind in
                setOf(ScanKind.GROCERY_BILL, ScanKind.CATERING_BILL, ScanKind.JEWELLERY_BILL, ScanKind.CLOTHING_BILL) &&
            r.value("adds") == "1" &&
            sure("total", 94) &&
            sure("date", 88) &&
            r.doubtful.isEmpty() &&
            sum <= most &&
            l.twins.isEmpty() &&
            l.vendor?.why in setOf(Why.GSTIN, Why.RULE) &&
            l.category?.why == Why.RULE
    }

    suspend fun expense(s: Scan, hub: Hub): NewExpense? {
        val (b, p) = hub.of(s.weddingId) ?: return null
        val r = s.reading
        val l = Links.of(s, r, b, p)
        val most = p.setting(LIMIT)?.toLongOrNull()?.let { Money(it) } ?: MOST
        if (!fits(s, r, l, most)) return null
        return NewExpense(
            Expense(
                "scan-" + s.id,
                s.weddingId,
                s.side,
                b.vendor(l.vendor!!.id)!!.name,
                Links.amount(r)!!,
                Links.date(r)!!,
                l.category!!.id,
                l.ceremony?.takeIf { it.sure >= 85 }?.id,
                l.vendor!!.id,
                l.contract?.id,
                invoiceNo = r.value("invoice"),
                tax = r.value("tax").toBigDecimalOrNull()?.let { Money(it.movePointRight(2).toLong()) },
                billed = true,
                tags = "#auto",
            )
        )
    }
}
