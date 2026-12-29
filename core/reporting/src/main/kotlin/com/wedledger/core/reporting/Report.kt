package com.wedledger.core.reporting

import com.wedledger.core.model.*
import java.math.BigDecimal
import java.time.LocalDate

/** What stands in one field of a table. Numbers stay numbers, so a spreadsheet can go on calculating with them. */
sealed interface Cell {
    data class Words(val text: String) : Cell

    /** Null means not known, which is written as a dash and never as zero. */
    data class Cash(val money: Money?) : Cell

    data class Day(val date: LocalDate?) : Cell

    data class Count(val n: Long?) : Cell

    /** A quantity in its item's own unit. */
    data class Much(val quantity: Qty, val dimension: Dimension) : Cell

    data class Rate(val bp: Int?) : Cell
}

fun String?.cell(): Cell = Cell.Words(this.orEmpty())

fun Money?.cell(): Cell = Cell.Cash(this)

fun LocalDate?.cell(): Cell = Cell.Day(this)

fun Int?.cell(): Cell = Cell.Count(this?.toLong())

/** [weight] is how much of the page's width a column gets compared with the others. */
data class Column(val title: String, val weight: Float = 1f, val number: Boolean = false)

sealed interface Part {
    data class Text(val text: String) : Part

    data class Facts(val title: String, val rows: List<Pair<String, Cell>>) : Part

    /**
     * [total] is the last line. [agrees] is the sum the ledger itself has for the money column [sumOf]; a report that
     * comes to another sum is never handed out.
     */
    data class Table(
        val title: String,
        val columns: List<Column>,
        val rows: List<List<Cell>>,
        val total: List<Cell>? = null,
        val sumOf: Int? = null,
        val agrees: Money? = null,
    ) : Part {
        init {
            require(rows.all { it.size == columns.size } && (total == null || total.size == columns.size)) {
                "$title: a row doesn't fit the columns"
            }
        }

        val sum: Money?
            get() = sumOf?.let { i -> rows.sumMoney { (it[i] as? Cell.Cash)?.money ?: Money.ZERO } }

        val isSound
            get() = agrees == null || sum == agrees
    }
}

/** A report before it becomes a file. PDF, XLSX and CSV are made from the same one, so their figures can't differ. */
data class Report(val title: String, val about: List<String>, val lang: Lang, val made: String, val parts: List<Part>) {
    val problems
        get() = parts.filterIsInstance<Part.Table>().filter { !it.isSound }.map { it.title }

    val isSound
        get() = problems.isEmpty()
}

/** The same text for every kind of file that has no number formats of its own. */
fun Cell.text(lang: Lang): String =
    when (this) {
        is Cell.Words -> text
        is Cell.Cash -> Format.money(money)
        is Cell.Day -> if (date == null) "" else Format.date(date, lang)
        is Cell.Count -> n?.let(Format::group) ?: Format.UNKNOWN
        is Cell.Much -> Format.qty(quantity, dimension, lang)
        is Cell.Rate -> Format.percent(bp)
    }

internal fun Money.plain(): BigDecimal = toDecimal()
