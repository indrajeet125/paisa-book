package com.example.expensetracker.domain.money

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * A rate typed in by the user: 1 [from] = [rate] [to]. There are no live rates; the app has no
 * network access, so every conversion is labelled as using a manual rate.
 */
data class ExchangeRate(val from: String, val to: String, val rate: String, val enteredAt: Long)

object CurrencyConverter {

    fun isValidRate(text: String): Boolean =
        text.toBigDecimalOrNull()?.let { it.signum() > 0 } == true

    /** Converts with a known rate, rounding half-even to the target currency's minor units. */
    fun convert(minor: Long, from: String, to: String, rate: BigDecimal): Long {
        if (from == to) return minor
        val major = BigDecimal.valueOf(minor, Currencies.minorDigits(from))
        return major.multiply(rate)
            .setScale(Currencies.minorDigits(to), RoundingMode.HALF_EVEN)
            .movePointRight(Currencies.minorDigits(to))
            .longValueExact()
    }

    /** Uses a direct rate, or the inverse of the opposite rate. Null when no rate is known. */
    fun convert(minor: Long, from: String, to: String, rates: List<ExchangeRate>): Long? {
        if (from == to) return minor
        rates.firstOrNull { it.from == from && it.to == to }?.let {
            return convert(minor, from, to, BigDecimal(it.rate))
        }
        rates.firstOrNull { it.from == to && it.to == from }?.let {
            val inverse = BigDecimal.ONE.divide(BigDecimal(it.rate), 12, RoundingMode.HALF_EVEN)
            return convert(minor, from, to, inverse)
        }
        return null
    }
}
