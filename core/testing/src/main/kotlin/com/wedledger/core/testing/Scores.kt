package com.wedledger.core.testing

import com.wedledger.core.reading.Names
import com.wedledger.core.reading.Reader
import com.wedledger.core.reading.Reading
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Compares what was read with what stands on a sample. Money, dates and numbers must be exact; a name may differ in a
 * letter.
 */
class Score(
    val sample: Sample,
    val kindOk: Boolean,
    val right: Map<String, Boolean>,
    val items: Int,
    val itemsRight: Int,
    /** Wrong values that were marked as certain: the only mistakes nobody would notice. */
    val falselySure: List<String>,
    val notes: List<String>,
) {
    val fields
        get() = right.size

    val fieldsRight
        get() = right.values.count { it }

    companion object {
        val TODAY: LocalDate = LocalDate.of(2027, 12, 20)

        private fun amount(t: String) = t.toBigDecimalOrNull()

        fun of(s: Sample, r: Reader.Result): Score {
            val g = r.reading
            val right = LinkedHashMap<String, Boolean>()
            val sure = ArrayList<String>()
            val notes = ArrayList<String>()
            if (r.kind != s.kind) notes += "kind ${r.kind} instead of ${s.kind}"
            for ((k, want) in s.facts) {
                val f = g[k]
                val got =
                    when (k) {
                        "out" -> g.entries.sumOf { amount(it.out) ?: BigDecimal.ZERO }.toPlainString()
                        "into" -> g.entries.sumOf { amount(it.into) ?: BigDecimal.ZERO }.toPlainString()
                        else -> f?.value.orEmpty()
                    }
                val ok =
                    when (k) {
                        "vendor",
                        "payee",
                        "person" -> Names.match(got, want) >= 82
                        "total",
                        "amount",
                        "paid",
                        "open",
                        "out",
                        "into" -> amount(got)?.compareTo(amount(want)) == 0
                        "invoice" ->
                            got.uppercase().filter(Char::isLetterOrDigit) ==
                                want.uppercase().filter(Char::isLetterOrDigit)
                        else -> got.equals(want, true)
                    }
                right[k] = ok
                if (!ok) {
                    notes += "$k '$got' instead of '$want'"
                    if (f != null && f.sure >= Reading.SURE) sure += k
                }
            }
            var n = 0
            for ((name, q, a) in s.items) {
                val hit =
                    g.items.any { i ->
                        Names.match(i.name, name) >= 74 &&
                            (q.isEmpty() || amount(i.qty)?.compareTo(amount(q)) == 0) &&
                            (a.isEmpty() || amount(i.amount)?.compareTo(amount(a)) == 0)
                    }
                if (hit) n++
                else notes += "line '$name' $q $a missing among ${g.items.map { "${it.name}|${it.qty}|${it.amount}" }}"
            }
            return Score(s, r.kind == s.kind, right, s.items.size, n, sure, notes)
        }

        /** One line for a report. */
        fun summary(l: List<Score>): String {
            val f = l.sumOf { it.fields }
            val fr = l.sumOf { it.fieldsRight }
            val i = l.sumOf { it.items }
            val ir = l.sumOf { it.itemsRight }
            return "%d documents · kind %.1f %% · fields %d of %d = %.1f %% · lines %d of %d = %.1f %% · wrong but marked as certain: %d"
                .format(
                    java.util.Locale.ROOT,
                    l.size,
                    l.count { it.kindOk } * 100.0 / l.size,
                    fr,
                    f,
                    fr * 100.0 / f,
                    ir,
                    i,
                    if (i == 0) 100.0 else ir * 100.0 / i,
                    l.sumOf { it.falselySure.size },
                )
        }
    }
}
