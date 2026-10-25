package com.example.expensetracker.domain.money

/**
 * An INR amount in English words, Indian style (lakh, crore), as written on a cheque:
 * 125050 → "One thousand two hundred fifty rupees and fifty paise". Helps spot an extra or
 * missing zero while typing.
 */
object AmountWords {
    private val ones = listOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
    )
    private val tens = listOf("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")

    /** Null when the amount is not positive or the currency is not INR. */
    fun inr(minor: Long, currency: String = "INR"): String? {
        if (currency != "INR" || minor <= 0) return null
        val rupees = minor / 100
        val paise = (minor % 100).toInt()
        val parts = buildList {
            if (rupees > 0) add(words(rupees) + if (rupees == 1L) " rupee" else " rupees")
            if (paise > 0) add(words(paise.toLong()) + if (paise == 1) " paisa" else " paise")
        }
        return parts.joinToString(" and ").replaceFirstChar { it.uppercaseChar() }
    }

    /** 0 < n: "twelve lakh thirty-four thousand five hundred sixty-seven". */
    internal fun words(n: Long): String {
        if (n == 0L) return ones[0]
        val crore = n / 10_000_000
        val lakh = (n / 100_000 % 100).toInt()
        val thousand = (n / 1_000 % 100).toInt()
        val hundred = (n / 100 % 10).toInt()
        val rest = (n % 100).toInt()
        return buildList {
            if (crore > 0) add(words(crore) + " crore")
            if (lakh > 0) add(twoDigits(lakh) + " lakh")
            if (thousand > 0) add(twoDigits(thousand) + " thousand")
            if (hundred > 0) add(ones[hundred] + " hundred")
            if (rest > 0) add(twoDigits(rest))
        }.joinToString(" ")
    }

    private fun twoDigits(n: Int): String = when {
        n < 20 -> ones[n]
        n % 10 == 0 -> tens[n / 10]
        else -> tens[n / 10] + "-" + ones[n % 10]
    }
}
