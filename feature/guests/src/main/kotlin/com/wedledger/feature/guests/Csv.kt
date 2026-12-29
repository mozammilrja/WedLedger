package com.wedledger.feature.guests

import com.wedledger.core.data.newId
import com.wedledger.core.model.Household
import com.wedledger.core.model.Side
import com.wedledger.core.model.latinDigits

/**
 * Guest lists as spreadsheets save them: commas, semicolons or tabs, quoted cells with line breaks, any of the usual
 * headings in English or Hindi.
 */
internal object Csv {
    fun read(text: String): List<List<String>> {
        if (text.isBlank()) return emptyList()
        val first = text.lineSequence().first()
        val sep = listOf(',', ';', '\t').maxBy { c -> first.count { it == c } }
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun end() {
            row.add(cell.toString().trim())
            cell.clear()
        }
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> {
                    cell.append('"')
                    i++
                }
                c == '"' && (quoted || cell.isBlank()) -> {
                    quoted = !quoted
                    if (quoted) cell.clear()
                }
                !quoted && c == sep -> end()
                !quoted && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && text.getOrNull(i + 1) == '\n') i++
                    end()
                    if (row.any { it.isNotEmpty() }) rows.add(row)
                    row = ArrayList()
                }
                else -> cell.append(c)
            }
            i++
        }
        end()
        if (row.any { it.isNotEmpty() }) rows.add(row)
        return rows
    }

    /** A scanned list in the form this reader understands: name, people, phone. */
    fun of(rows: List<List<String>>): String =
        "Name,Seats,Phone\n" +
            rows.joinToString("\n") { r -> r.joinToString(",") { "\"" + it.replace("\"", "\"\"") + "\"" } }

    private val WORDS =
        mapOf(
            "name" to listOf("name", "family", "guest", "household", "नाम", "परिवार"),
            "phone" to listOf("phone", "mobile", "whatsapp", "contact", "number", "फ़ोन", "फोन", "मोबाइल"),
            "seats" to listOf("seat", "count", "people", "persons", "pax", "members", "guests", "संख्या", "लोग"),
            "city" to listOf("city", "town", "place", "address", "शहर"),
            "circle" to listOf("group", "circle", "category", "relation", "समूह", "रिश्ता"),
        )

    fun guess(heading: List<String>): Map<String, Int> {
        val used = HashSet<Int>()
        val out = LinkedHashMap<String, Int>()
        for ((k, w) in WORDS) heading.indices
            .firstOrNull { it !in used && w.any { x -> heading[it].contains(x, true) } }
            ?.let {
                out[k] = it
                used += it
            }
        if ("name" !in out) out["name"] = heading.indices.firstOrNull { it !in used } ?: 0
        return out
    }

    /** A first row without a phone number and without a single plain number is a heading. */
    fun hasHeading(t: List<List<String>>) =
        t.isNotEmpty() &&
            t.first().none { x -> x.latinDigits().filter(Char::isDigit).length >= 8 || x.toIntOrNull() != null } &&
            (t.size == 1 || t.first().any { h -> WORDS.values.flatten().any { h.contains(it, true) } })

    fun households(rows: List<List<String>>, column: (String) -> Int?, w: String, side: Side): List<Household> =
        rows.mapNotNull { r ->
            fun at(k: String) = column(k)?.let(r::getOrNull).orEmpty().trim()
            val name = at("name")
            if (name.isBlank()) null
            else
                Household(
                    newId(),
                    w,
                    side,
                    0,
                    name.take(120),
                    at("circle").take(60),
                    at("phone").let { p -> p.takeIf { it.latinDigits().any(Char::isDigit) }.orEmpty() }.take(20),
                    city = at("city").take(80),
                    seats = (at("seats").latinDigits().filter(Char::isDigit).toIntOrNull() ?: 1).coerceIn(1, 500),
                )
        }
}
