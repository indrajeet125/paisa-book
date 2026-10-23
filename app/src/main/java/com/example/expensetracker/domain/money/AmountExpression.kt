package com.example.expensetracker.domain.money

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * The amount typed on the number pad, which may be a sum such as "120+45.5×2". Worked out with
 * exact decimals (never Double): × and ÷ before + and −, the result rounded half-up to the
 * currency's minor digits.
 */
object AmountExpression {
    const val OPERATORS = "+−×÷"

    fun hasOperator(text: String) = text.drop(1).any { it in OPERATORS }

    /** The result as plain text ("285.5"), or null when the sum is incomplete or divides by zero. */
    fun evaluate(text: String, decimals: Int): String? {
        val tokens = tokenize(text) ?: return null
        // First pass: × and ÷ into terms; second pass: add the terms.
        val terms = mutableListOf<BigDecimal>()
        var sign = BigDecimal.ONE
        var current = tokens[0] as BigDecimal
        var i = 1
        while (i < tokens.size) {
            val op = tokens[i] as Char
            val number = tokens[i + 1] as BigDecimal
            when (op) {
                '×' -> current = current.multiply(number)
                '÷' -> {
                    if (number.signum() == 0) return null
                    current = current.divide(number, decimals + 6, RoundingMode.HALF_UP)
                }
                else -> {
                    terms += current.multiply(sign)
                    sign = if (op == '−') BigDecimal.ONE.negate() else BigDecimal.ONE
                    current = number
                }
            }
            i += 2
        }
        terms += current.multiply(sign)
        val result = terms.fold(BigDecimal.ZERO, BigDecimal::add).setScale(decimals, RoundingMode.HALF_UP)
        return result.stripTrailingZeros().toPlainString().let { if (it == "-0") "0" else it }
    }

    /** Alternating numbers and operators, starting and ending with a number; null if malformed. */
    private fun tokenize(text: String): List<Any>? {
        if (text.isEmpty()) return null
        val tokens = mutableListOf<Any>()
        val number = StringBuilder()
        fun flush(): Boolean {
            val value = number.toString().toBigDecimalOrNull() ?: return false
            tokens += value
            number.clear()
            return true
        }
        for (c in text) {
            if (c in OPERATORS) {
                if (!flush()) return null
                tokens += c
            } else {
                number.append(c)
            }
        }
        return if (flush()) tokens else null
    }
}
