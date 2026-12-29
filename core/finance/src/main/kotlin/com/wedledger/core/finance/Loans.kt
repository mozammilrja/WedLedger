package com.wedledger.core.finance

import com.wedledger.core.model.Money
import com.wedledger.core.model.sumMoney
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Equal monthly instalments on the reducing balance, exact to the paisa: the last instalment settles whatever rounding
 * left.
 */
object LoanMath {
    data class Month(val number: Int, val payment: Money, val interest: Money, val principal: Money, val balance: Money)

    fun emi(principal: Money, yearlyBp: Int, months: Int): Money {
        require(months > 0 && yearlyBp >= 0 && !principal.isNegative)
        if (yearlyBp == 0)
            return Money(
                BigDecimal(principal.paise).divide(BigDecimal(months), 0, RoundingMode.CEILING).longValueExact()
            )
        val r = rate(yearlyBp)
        val f = (BigDecimal.ONE + r).pow(months, MathContext.DECIMAL128)
        return Money(
            BigDecimal(principal.paise)
                .multiply(r)
                .multiply(f)
                .divide(f - BigDecimal.ONE, 0, RoundingMode.HALF_UP)
                .longValueExact()
        )
    }

    private fun rate(yearlyBp: Int) = BigDecimal(yearlyBp).divide(BigDecimal(120_000), MathContext.DECIMAL128)

    fun schedule(principal: Money, yearlyBp: Int, months: Int): List<Month> {
        val emi = emi(principal, yearlyBp, months)
        val r = rate(yearlyBp)
        var left = principal
        return (1..months).map { n ->
            val interest = Money(BigDecimal(left.paise).multiply(r).setScale(0, RoundingMode.HALF_UP).longValueExact())
            val pay = if (n == months) left + interest else minOf(emi, left + interest)
            left = left + interest - pay
            Month(n, pay, interest, pay - interest, left)
        }
    }

    fun interest(principal: Money, yearlyBp: Int, months: Int): Money =
        schedule(principal, yearlyBp, months).sumMoney { it.interest }
}
