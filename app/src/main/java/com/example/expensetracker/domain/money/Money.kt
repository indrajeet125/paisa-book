package com.example.expensetracker.domain.money

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

/** Currency metadata needed for exact minor-unit arithmetic. */
object Currencies {
    private val zeroDecimal = setOf("JPY", "KRW", "VND", "CLP", "ISK", "UGX", "XAF", "XOF")

    val common = listOf("INR", "USD", "EUR", "GBP", "AED", "SGD", "JPY", "CAD", "AUD")

    fun minorDigits(code: String): Int = if (code in zeroDecimal) 0 else 2

    fun symbol(code: String): String = when (code) {
        "INR" -> "₹"
        "USD" -> "$"
        "EUR" -> "€"
        "GBP" -> "£"
        "JPY" -> "¥"
        "AED" -> "د.إ"
        "SGD" -> "S$"
        "CAD" -> "CA$"
        "AUD" -> "A$"
        else -> code
    }
}

/** Parsing and formatting of integer minor-unit amounts. No floating point anywhere. */
object Money {

    /**
     * Parses user input such as "1,234.5" into minor units. Returns null for empty, negative,
     * malformed input or more decimals than the currency allows.
     */
    fun parse(text: String, currency: String): Long? {
        val cleaned = text.trim().replace(",", "").replace(" ", "")
        if (cleaned.isEmpty() || !cleaned.matches(Regex("""\d*\.?\d*""")) || cleaned == ".") return null
        val value = try {
            BigDecimal(if (cleaned.startsWith(".")) "0$cleaned" else cleaned)
        } catch (e: NumberFormatException) {
            return null
        }
        val digits = Currencies.minorDigits(currency)
        if (value.stripTrailingZeros().scale() > digits) return null
        return try {
            value.movePointRight(digits).setScale(0, RoundingMode.UNNECESSARY).longValueExact()
        } catch (e: ArithmeticException) {
            null
        }
    }

    /** Plain decimal text, e.g. 123450 INR → "1234.50". Used to prefill editable fields. */
    fun toPlain(minor: Long, currency: String): String =
        BigDecimal.valueOf(minor, Currencies.minorDigits(currency)).toPlainString()

    /** Display text with symbol and grouping, e.g. "₹ 1,23,456.50" or "-$ 12.00". */
    fun format(minor: Long, currency: String, withSymbol: Boolean = true): String {
        val digits = Currencies.minorDigits(currency)
        val abs = BigInteger.valueOf(minor).abs()
        val divisor = BigInteger.TEN.pow(digits)
        val whole = abs.divide(divisor).toString()
        val fraction = if (digits == 0) "" else "." + abs.mod(divisor).toString().padStart(digits, '0')
        val grouped = if (currency == "INR") groupIndian(whole) else groupThousands(whole)
        val sign = if (minor < 0) "-" else ""
        val symbol = if (withSymbol) Currencies.symbol(currency) + " " else ""
        return "$sign$symbol$grouped$fraction"
    }

    /**
     * Short label for chart axes and tooltips: "₹ 950", "₹ 12.5k", "₹ 3.2L", "₹ 1.1Cr" for INR,
     * "$ 12.5k", "$ 3.2M" otherwise. Display only; never parse it back.
     */
    fun compact(minor: Long, currency: String, withSymbol: Boolean = true): String {
        val major = BigDecimal.valueOf(minor, Currencies.minorDigits(currency)).abs()
        val units = if (currency == "INR") {
            listOf(BigDecimal("10000000") to "Cr", BigDecimal("100000") to "L", BigDecimal("1000") to "k")
        } else {
            listOf(BigDecimal("1000000000") to "B", BigDecimal("1000000") to "M", BigDecimal("1000") to "k")
        }
        val (divisor, suffix) = units.firstOrNull { major >= it.first } ?: (BigDecimal.ONE to "")
        val scaled = major.divide(divisor, if (suffix.isEmpty()) 0 else 1, RoundingMode.HALF_UP).stripTrailingZeros()
        val sign = if (minor < 0) "-" else ""
        val symbol = if (withSymbol) Currencies.symbol(currency) + " " else ""
        return "$sign$symbol${scaled.toPlainString()}$suffix"
    }

    internal fun groupThousands(digits: String): String =
        digits.reversed().chunked(3).joinToString(",").reversed()

    /** Indian grouping: last three digits, then groups of two (12,34,567). */
    internal fun groupIndian(digits: String): String {
        if (digits.length <= 3) return digits
        val head = digits.dropLast(3)
        val tail = digits.takeLast(3)
        return head.reversed().chunked(2).joinToString(",").reversed() + "," + tail
    }
}

/**
 * Largest-remainder allocation: splits [total] minor units in proportion to [weights] so the
 * parts always add up to exactly [total]. Leftover units go to the largest fractional remainders,
 * ties broken by position (earlier first), so the result is deterministic.
 */
fun allocate(total: Long, weights: List<Long>): List<Long> {
    require(total >= 0) { "Total must not be negative" }
    require(weights.all { it >= 0 }) { "Weights must not be negative" }
    val sum = weights.fold(BigInteger.ZERO) { acc, w -> acc + BigInteger.valueOf(w) }
    require(sum.signum() > 0) { "At least one weight must be positive" }
    val bigTotal = BigInteger.valueOf(total)
    val parts = LongArray(weights.size)
    val remainders = ArrayList<Pair<Int, BigInteger>>(weights.size)
    var assigned = 0L
    weights.forEachIndexed { i, w ->
        val product = bigTotal * BigInteger.valueOf(w)
        val (quotient, remainder) = product.divideAndRemainder(sum).let { it[0] to it[1] }
        parts[i] = quotient.toLong()
        assigned += parts[i]
        remainders += i to remainder
    }
    val leftover = (total - assigned).toInt()
    remainders.sortedWith(compareByDescending<Pair<Int, BigInteger>> { it.second }.thenBy { it.first })
        .take(leftover)
        .forEach { parts[it.first]++ }
    return parts.toList()
}
