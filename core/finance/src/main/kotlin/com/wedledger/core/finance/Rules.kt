package com.wedledger.core.finance

import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.model.*

/**
 * What may be written. The repositories check these inside the transaction, against the figures the database holds at
 * that moment.
 */
object Rules {
    fun amount(m: Money?, field: String = "amount"): Issue? =
        when {
            m == null -> Issue(Problem.NOT_A_NUMBER, field)
            !m.isPositive -> Issue(Problem.NOT_POSITIVE, field)
            m > Money.MAX_ENTRY -> Issue(Problem.TOO_LARGE, field, Format.money(Money.MAX_ENTRY))
            else -> null
        }

    fun text(s: String, field: String): Issue? = if (s.isBlank()) Issue(Problem.REQUIRED, field) else null

    /** A payment can only cover what is still due on the bill and what is still free of the payment. */
    fun allocation(amount: Money, due: Money, free: Money): Issue? =
        when {
            !amount.isPositive -> Issue(Problem.NOT_POSITIVE, "allocation")
            amount > due -> Issue(Problem.MORE_THAN_DUE, "allocation", Format.money(due))
            amount > free -> Issue(Problem.MORE_THAN_UNALLOCATED, "allocation", Format.money(free))
            else -> null
        }

    /** The parts must add up to the whole; the app doesn't round or fill in the rest. */
    fun split(whole: Money, parts: Collection<Money>): Issue? =
        when {
            parts.any { it.isNegative } -> Issue(Problem.NOT_POSITIVE, "split")
            parts.isNotEmpty() && parts.total() != whole ->
                Issue(Problem.SPLIT_MISMATCH, "split", Format.money(whole - parts.total(), plus = true))
            else -> null
        }

    fun atMost(amount: Money, limit: Money, problem: Problem, field: String = "amount"): Issue? =
        if (amount > limit) Issue(problem, field, Format.money(limit)) else null

    /** Pays the oldest bills first. The rest, if any, stays an advance. */
    fun oldestFirst(amount: Money, dues: List<Pair<String, Money>>): List<Pair<String, Money>> {
        var left = amount
        return buildList {
            for ((id, due) in dues) {
                if (!left.isPositive) break
                val take = minOf(left, due)
                if (take.isPositive) {
                    add(id to take)
                    left -= take
                }
            }
        }
    }

    /**
     * When a bill gets smaller after it was paid, the payments are more than the bill. The newest are loosened until
     * they fit, and that money shows up as an advance with the vendor, to be used for another bill or paid back.
     * Returns the new amount per allocation, only for those that change.
     */
    fun loosen(net: Money, live: List<Allocation>): Map<String, Money> {
        var over = live.sumMoney { it.amount } - net
        return buildMap {
            for (a in live.sortedByDescending { it.at }) {
                if (!over.isPositive) break
                val cut = minOf(over, a.amount)
                put(a.id, a.amount - cut)
                over -= cut
            }
        }
    }
}
