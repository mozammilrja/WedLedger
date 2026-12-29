package com.wedledger.core.common

/** What went wrong, as a code: the screens turn it into a sentence in the user's language. */
enum class Problem {
    REQUIRED,
    NOT_A_NUMBER,
    NOT_POSITIVE,
    TOO_LARGE,
    DATE_ORDER,
    PIN_WEAK,
    PIN_MISMATCH,
    DUPLICATE,
    NOT_FOUND,
    OTHER_WEDDING,
    WEDDING_LOCKED,
    CATEGORY_LOCKED,
    PERIOD_LOCKED,
    ALREADY_RECORDED,
    ALREADY_REVERSED,
    MORE_THAN_DUE,
    MORE_THAN_UNALLOCATED,
    MORE_THAN_HELD,
    MORE_THAN_AVAILABLE,
    MORE_THAN_BOUGHT,
    MORE_THAN_RECEIVED,
    MORE_THAN_PLEDGED,
    SPLIT_MISMATCH,
    TOTAL_MISMATCH,
    PACK_SIZE_UNKNOWN,
    WRONG_UNIT,
    INCLUDED_IN_CONTRACT,
    STILL_IN_USE,
    FAILED,
}

/**
 * One reason why something can't be saved. [field] is the form field it belongs to, [detail] an amount or name to show
 * with it.
 */
data class Issue(val problem: Problem, val field: String = "", val detail: String = "")

/**
 * The result of something the user asked for: done, or the reasons why not. Nothing was changed when it isn't [Done].
 */
sealed interface Outcome<out T> {
    data class Done<T>(val value: T) : Outcome<T>

    data class Refused(val issues: List<Issue>) : Outcome<Nothing> {
        constructor(
            problem: Problem,
            field: String = "",
            detail: String = "",
        ) : this(listOf(Issue(problem, field, detail)))
    }
}

val Outcome<*>.isDone
    get() = this is Outcome.Done

fun <T> Outcome<T>.valueOrNull(): T? = (this as? Outcome.Done)?.value

fun Outcome<*>.issues(): List<Issue> = (this as? Outcome.Refused)?.issues.orEmpty()

/** Thrown inside a database transaction to undo it; repositories turn it into [Outcome.Refused]. */
class RefusedException(val issues: List<Issue>) :
    RuntimeException(issues.joinToString { "${it.field}: ${it.problem} ${it.detail}" }) {
    constructor(problem: Problem, field: String = "", detail: String = "") : this(listOf(Issue(problem, field, detail)))
}

fun refuse(problem: Problem, field: String = "", detail: String = ""): Nothing =
    throw RefusedException(problem, field, detail)
