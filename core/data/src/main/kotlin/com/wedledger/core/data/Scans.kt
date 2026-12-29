package com.wedledger.core.data

import com.wedledger.core.common.Problem
import com.wedledger.core.common.refuse
import com.wedledger.core.model.*
import com.wedledger.core.reading.Names
import com.wedledger.core.reading.Reading

/** The papers a scan was read from: the id of a document, and for a PDF the page in it. */
val Scan.sheets: List<Pair<String, Int>>
    get() =
        pages
            .split(',')
            .filter { it.isNotBlank() }
            .map { p -> p.substringBefore('#') to (p.substringAfter('#', "0").toIntOrNull() ?: 0) }
val Scan.documentIds: List<String>
    get() = sheets.map { it.first }.distinct()
val Scan.reading: Reading
    get() = Reading.of(fields) ?: Reading()

/** The scan must still be open: the same bill can't be entered twice, whoever taps first. */
internal suspend fun Entry.openScan(id: String): List<String> {
    val s = dao.getScan(w, id) ?: refuse(Problem.NOT_FOUND)
    if (s.status == ScanStatus.POSTED) refuse(Problem.ALREADY_RECORDED)
    return s.documentIds
}

internal suspend fun Entry.scanDone(id: String, kind: String, record: String) {
    val s = dao.getScan(w, id) ?: refuse(Problem.NOT_FOUND)
    if (s.status == ScanStatus.POSTED && s.resultId != record) refuse(Problem.ALREADY_RECORDED)
    for (d in s.documentIds) dao.getDocument(w, d)?.let { dao.change(it.copy(linkKind = kind, linkId = record)) }
    dao.change(s.copy(status = ScanStatus.POSTED, resultKind = kind, resultId = record, updatedAt = now))
    log("scan", id, "posted", s.kind.name.lowercase(), after = mapOf("as" to kind))
}

/** Counts how often a rule was right, so the surest ones come first. */
internal suspend fun Entry.learn(r: ScanRule) {
    val old = dao.listScanRule(w).find { it.pattern == r.pattern }
    if (old == null) dao.add(r.copy(weddingId = w, uses = 1, at = now))
    else if (old.enabled) {
        val same = old.vendorId == r.vendorId && old.categoryId == r.categoryId
        dao.change(
            old.copy(
                vendorId = r.vendorId ?: old.vendorId,
                categoryId = r.categoryId ?: old.categoryId,
                ceremonyId = r.ceremonyId ?: old.ceremonyId,
                uses = if (same) old.uses + 1 else 1,
                at = now,
            )
        )
    }
}

/** A name the user has matched by hand once is known from then on: "Tur dal loose" is toor dal the next time too. */
internal suspend fun Entry.learnName(itemId: String, printed: String) {
    val i = dao.getGroceryItem(w, itemId) ?: return
    val name = printed.trim().take(60)
    if (
        name.length < 3 ||
            name.any { it == ',' } ||
            (listOf(i.name, i.nameHi) + i.aliases.split(',')).any { it.isNotBlank() && Names.match(it, name) >= 88 }
    )
        return
    if (i.aliases.split(',').size < 25)
        dao.change(i.copy(aliases = listOf(i.aliases, name).filter { it.isNotBlank() }.joinToString(", ")))
}

/**
 * The grocery item a written name most likely means, with how sure that is. Names in either script and the kitchen's
 * own names are compared by their sound.
 */
fun com.wedledger.core.inventory.Kitchen.guess(name: String): Pair<GroceryItem, Int>? {
    val bare =
        name
            .replace(Regex("""\d+([.,]\d+)?\s*(kg|g|gm|l|ltr|ml|pcs|tin|pkt)?\b""", RegexOption.IGNORE_CASE), " ")
            .trim()
    if (bare.length < 2) return null
    return records.items
        .filter { !it.archived }
        .map { i ->
            i to
                (listOf(i.name, i.nameHi) + i.aliases.split(','))
                    .filter { it.isNotBlank() }
                    .maxOf { Names.match(it, bare) }
        }
        .maxByOrNull { it.second }
        ?.takeIf { it.second >= 74 }
}
