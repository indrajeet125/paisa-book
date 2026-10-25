package com.example.expensetracker.domain.split

import com.example.expensetracker.domain.money.AmountExpression
import com.example.expensetracker.domain.money.Currencies
import com.example.expensetracker.domain.money.Money
import java.math.BigDecimal
import java.math.RoundingMode

/** Item amounts and tax / tip / discount for an itemized bill. Exact decimals, no floating point. */
object BillMath {

    /**
     * "120", "2x45", "2*45" or "3 × 12.50" (quantity × price) → minor units; null when it is not a
     * positive amount.
     */
    fun itemAmount(text: String, currency: String): Long? {
        val t = text.trim().replace(" ", "").replace('x', '×').replace('X', '×').replace('*', '×')
        if (t.isEmpty()) return null
        val plain = if (AmountExpression.hasOperator(t)) AmountExpression.evaluate(t, Currencies.minorDigits(currency)) ?: return null else t
        return Money.parse(plain, currency)?.takeIf { it > 0 }
    }

    /**
     * The extra shared on top of the items: [taxPercent] and [tipPercent] of [itemsMinor] (each
     * rounded half-up to the minor unit) minus [discount]. Blank inputs count as zero; null when one
     * of them is not a valid number.
     */
    fun extra(itemsMinor: Long, taxPercent: String, tipPercent: String, discount: String, currency: String): Long? {
        fun percentOf(text: String): Long? {
            if (text.isBlank()) return 0
            val p = text.trim().removeSuffix("%").toBigDecimalOrNull()?.takeIf { it.signum() >= 0 } ?: return null
            return BigDecimal.valueOf(itemsMinor).multiply(p).divide(BigDecimal(100), 0, RoundingMode.HALF_UP).toLong()
        }
        val tax = percentOf(taxPercent) ?: return null
        val tip = percentOf(tipPercent) ?: return null
        val off = if (discount.isBlank()) 0 else Money.parse(discount, currency) ?: return null
        return tax + tip - off
    }
}
