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
 * away. The texts are prepared once with [over]; after that every letter that is typed only compares.
 */
class Search private constructor(private val things: List<Thing>) {
    /** Something that can be found, with its texts already folded. */
    private class Thing(
        val hit: Hit,
        val title: String,
        val more: String,
        /** The amount as "18500.00", and all digits of its numbers. */
        val amount: String?,
        val digits: String,
    )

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
        private val digits = number?.filter(Char::isDigit).orEmpty()

        /**
         * 0 if it isn't there, else how well it fits: a name that begins with the word stands above a note that
         * contains it.
         */
        fun fits(x: Thing): Int {
            if (number != null) {
                if (x.amount != null && (x.amount == number || x.amount.removeSuffix(".00") == number)) return 100
                if (digits.length >= 4 && digits in x.digits) return 80
                if (digits.length >= 3 && x.amount != null && x.amount.startsWith(digits)) return 40
            }
            if (words.isEmpty()) return 0
            var sum = 0
            for (w in words) sum +=
                when {
                    x.title.startsWith(w) -> 30
                    x.title.hasWordFrom(w) -> 24
                    w in x.title -> 14
                    w in x.more -> 6
                    else -> return 0
                }
            return minOf(99, 10 + sum / words.size * 2)
        }
    }

    fun find(q: String, most: Int = 200): List<Hit> {
        val x = Query(q)
        if (x.words.isEmpty() && x.number == null) return emptyList()
        val out = ArrayList<Hit>()
        for (t in things) x.fits(t).let { if (it > 0) out += t.hit.copy(sure = it) }
        return out.sortedWith(
                compareByDescending<Hit> { it.sure }.thenByDescending { it.date ?: LocalDate.MIN }.thenBy { it.title }
            )
            .take(most)
    }

    companion object {
        private val GAPS = Regex("[^\\p{L}\\p{M}\\p{N}@#]+")
        private val NUMBER = Regex("[₹+\\s\\d,.-]*\\d[\\s\\d,.-]*")

        /** Small letters, no accents, no nukta, and ordinary digits, so फ़ finds फ and १२ finds 12. */
        fun fold(s: String): String {
            if (s.all { it.code < 128 }) return s.lowercase(Locale.ROOT)
            val t = Normalizer.normalize(s, Normalizer.Form.NFD).lowercase(Locale.ROOT)
            return buildString(t.length) {
                for (c in t) when (c) {
                    in '\u0300'..'\u036F',
                    '\u093C' -> Unit
                    in '०'..'९' -> append('0' + (c - '०'))
                    else -> append(c)
                }
            }
        }

        fun words(q: String): List<String> = fold(q).split(GAPS).filter { it.isNotBlank() }

        private fun String.hasWordFrom(w: String): Boolean {
            var i = indexOf(w)
            while (i >= 0) {
                if (i == 0 || !this[i - 1].isInWord()) return true
                i = indexOf(w, i + 1)
            }
            return false
        }

        private fun Char.isInWord() =
            isLetterOrDigit() ||
                when (category) {
                    CharCategory.NON_SPACING_MARK,
                    CharCategory.COMBINING_SPACING_MARK,
                    CharCategory.ENCLOSING_MARK,
                    CharCategory.LETTER_NUMBER,
                    CharCategory.OTHER_NUMBER -> true
                    else -> false
                }

        private fun Money.toPlain() = java.math.BigDecimal.valueOf(paise, 2).toPlainString()

        private fun list(vararg x: String?) = x.filterNot { it.isNullOrBlank() }.joinToString(" · ")

        /** Everything in these books and lists that may be found. What isn't loaded yet is left out. */
        fun over(b: Books?, g: GuestBook?, k: Kitchen?, pl: Plans?, th: Things?, p: Papers?): Search {
            val out = ArrayList<Thing>()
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
                out +=
                    Thing(
                        Hit(area, id, title, sub, amount, date, 0, section),
                        fold(title),
                        fold("$sub $more"),
                        amount?.toPlain(),
                        digits.filter(Char::isDigit),
                    )
            }
            if (b != null) {
                for (e in b.expenses) add(
                    Area.MONEY,
                    e.id,
                    e.title,
                    list(b.vendor(e.vendorId)?.name?.takeIf { it != e.title }, e.invoiceNo),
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
                    y.note,
                    y.amount,
                    y.date,
                    y.reference,
                )
                for (v in b.vendors) if (!v.archived)
                    add(
                        Area.VENDORS,
                        v.id,
                        v.name,
                        list(v.trade, v.city),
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
                    list(y.item, y.envelopeNo, y.occasion),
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
                    list(h.circle, h.city),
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
                    add(Area.PAPERS, d.id, d.title, d.fileName.takeIf { it != d.title }.orEmpty(), d.text)
            return Search(out)
        }
    }
}
