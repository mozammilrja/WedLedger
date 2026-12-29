package com.wedledger.feature.stay

/**
 * "101-104, 201, A1-A3" as single room numbers. Null when a part can't be understood or would make more than [most]
 * rooms.
 */
fun roomNumbers(text: String, most: Int = 200): List<String>? {
    val out = LinkedHashSet<String>()
    val range = Regex("""(\D*)(\d+)\s*[-–]\s*(\D*)(\d+)""")
    for (part in text.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }) {
        val m = range.matchEntire(part)
        if (m == null) {
            if (part.length > 12) return null
            out += part
            continue
        }
        val (a, from, b, to) = m.destructured
        if ((b.isNotBlank() && b.trim() != a.trim()) || from.length > 6 || to.length > 6) return null
        val x = from.toInt()
        val y = to.toInt()
        if (y < x || y - x >= most) return null
        for (n in x..y) out += a.trim() + n.toString().padStart(from.length, '0')
        if (out.size > most) return null
    }
    return out.toList().takeIf { it.isNotEmpty() && it.size <= most }
}
