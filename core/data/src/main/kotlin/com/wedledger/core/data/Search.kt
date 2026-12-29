package com.wedledger.core.data

import com.wedledger.core.finance.Books
import com.wedledger.core.inventory.Kitchen
import com.wedledger.core.model.*
import java.text.Normalizer
import java.time.LocalDate
import java.util.Locale

enum class Area {
    MONEY,
    PAYMENTS,
    VENDORS,
    GUESTS,
    EVENTS,
    TASKS,
    GROCERIES,
    SHOPPING,
    GIFTS,
    PAPERS,
}

/**
 * Something that was found. [id] is what its own page is opened with; [section] says where a thing without a page of
 * its own is listed.
 */
data class Hit(
    val area: Area,
    val id: String,
    val title: String,
    val sub: String,
    val amount: Money? = null,
    val date: LocalDate? = null,
    val sure: Int = 0,
    val section: String = "",
)

/**
 * One search over the whole wedding, in both languages and by numbers. It reads what is in memory anyway and asks
 * nobody else. Mahr and papers marked as private are never found here: a search on a shared phone must not give them
 * away.
 */
object Search {
    private val MARKS = Regex("[\\u0300-\\u036F\\u093C]")
    private val GAPS = Regex("[^\\p{L}\\p{M}\\p{N}@#]+")
    private val NUMBER = Regex("[₹+\\s\\d,.-]*\\d[\\s\\d,.-]*")

    /** Small letters, no accents, no nukta, and ordinary digits, so फ़ finds फ and १२ finds 12. */
    fun fold(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(MARKS, "")
            .lowercase(Locale.ROOT)
            .map { if (it in '०'..'९') '0' + (it - '०') else it }
            .joinToString("")

    fun words(q: String): List<String> = fold(q).split(GAPS).filter { it.isNotBlank() }

    private class Query(q: String) {
        val words = words(q)
        /** "18,500", "₹18500" and "18500.50" are amounts, "98100 22" is part of a phone number. */
        val number: String? =
            fold(q)
                .trim()
                .takeIf { NUMBER.matches(it) }
                ?.filter { it.isDigit() || it == '.' }
                ?.removeSuffix(".")
                ?.ifEmpty { null }

        /**
         * 0 if it isn't there, else how well it fits: a name that begins with the word stands above a note that
         * contains it.
         */
        fun fits(title: String, more: String, amount: Money?, digits: String = ""): Int {
            if (number != null) {
                val plain = amount?.toPlain()
                if (plain != null && (plain == number || plain.removeSuffix(".00") == number)) return 100
                val d = number.filter(Char::isDigit)
                if (d.length >= 4 && digits.isNotEmpty() && digits.filter(Char::isDigit).contains(d)) return 80
                if (d.length >= 3 && plain != null && plain.startsWith(d)) return 40
            }
            if (words.isEmpty()) return 0
            val t = fold(title)
            val m = fold(more)
            var sum = 0
            for (w in words) sum +=
                when {
                    t.startsWith(w) -> 30
                    Regex("(^|[^\\p{L}\\p{M}\\p{N}])" + Regex.escape(w)).containsMatchIn(t) -> 24
                    w in t -> 14
                    w in m -> 6
                    else -> return 0
                }
            return minOf(99, 10 + sum / words.size * 2)
        }
    }

    private fun Money.toPlain() = java.math.BigDecimal.valueOf(paise, 2).toPlainString()

    fun find(
        q: String,
        b: Books?,
        g: GuestBook?,
        k: Kitchen?,
        pl: Plans?,
        th: Things?,
        p: Papers?,
        most: Int = 200,
    ): List<Hit> {
        val x = Query(q)
        if (x.words.isEmpty() && x.number == null) return emptyList()
        val out = ArrayList<Hit>()
        fun add(
            area: Area,
            id: String,
            title: String,
            sub: String,
            more: String = "",
            amount: Money? = null,
            date: LocalDate? = null,
            digits: String = "",
            section: String = "",
        ) {
            val s = x.fits(title, "$sub $more", amount, digits)
            if (s > 0) out += Hit(area, id, title, sub, amount, date, s, section)
        }
        if (b != null) {
            for (e in b.expenses) add(
                Area.MONEY,
                e.id,
                e.title,
                listOfNotNull(b.vendor(e.vendorId)?.name?.takeIf { it != e.title }, e.invoiceNo.ifBlank { null })
                    .joinToString(" · "),
                e.tags + " " + e.note + " " + b.category(e.categoryId)?.let { it.name + " " + it.nameHi }.orEmpty(),
                b.net(e),
                e.date,
                e.invoiceNo,
            )
            for (y in b.payments) add(
                Area.PAYMENTS,
                y.id,
                y.payee,
                y.reference,
                y.note + " " + y.chequeNo(),
                y.amount,
                y.date,
                y.reference,
            )
            for (v in b.vendors) if (!v.archived)
                add(
                    Area.VENDORS,
                    v.id,
                    v.name,
                    listOf(v.trade, v.city).filter { it.isNotBlank() }.joinToString(" · "),
                    listOf(v.contact, v.email, v.gstin, v.upi, v.note, v.address).joinToString(" "),
                    digits = v.phone + " " + v.altPhone,
                    section = v.kind.name,
                )
            for (c in b.ceremonies) add(
                Area.EVENTS,
                c.id,
                c.name,
                c.venue,
                c.nameHi + " " + c.address + " " + c.note,
                date = c.date,
            )
            for (y in b.gifts) add(
                Area.GIFTS,
                y.id,
                y.person,
                listOf(y.item, y.envelopeNo, y.occasion).filter { it.isNotBlank() }.joinToString(" · "),
                y.note,
                y.value,
                y.date,
            )
        }
        if (g != null)
            for (h in g.households) add(
                Area.GUESTS,
                h.id,
                h.name,
                listOf(h.circle, h.city).filter { it.isNotBlank() }.joinToString(" · "),
                g.people(h).joinToString(" ") { it.name + " " + it.allergy } + " " + h.email + " " + h.note,
                digits = h.phone,
            )
        if (k != null) for (i in k.items) if (!i.archived) add(Area.GROCERIES, i.id, i.name, i.nameHi, i.aliases)
        if (pl != null)
            for (y in pl.top) add(
                Area.TASKS,
                y.id,
                y.title,
                y.area,
                y.note + " " + pl.parts(y).joinToString(" ") { it.title },
                date = y.dueOn,
            )
        if (th != null) {
            for (s in th.shopping) add(
                Area.SHOPPING,
                s.id,
                s.name,
                s.detail,
                s.note,
                s.price ?: s.estimate,
                section = s.forWhom.name,
            )
            for (j in th.jewellery) add(Area.SHOPPING, j.id, j.name, j.note, section = "JEWELLERY")
        }
        if (p != null)
            for (d in p.documents) if (!d.private && d.kind != DocKind.NIKAHNAMA)
                add(Area.PAPERS, d.id, d.title, d.fileName.takeIf { it != d.title }.orEmpty(), d.text, digits = "")
        return out.sortedWith(
                compareByDescending<Hit> { it.sure }.thenByDescending { it.date ?: LocalDate.MIN }.thenBy { it.title }
            )
            .take(most)
    }

    private fun Payment.chequeNo() = if (method == Method.CHEQUE) reference else ""
}
