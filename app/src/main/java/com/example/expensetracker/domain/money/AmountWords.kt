package com.example.expensetracker.domain.money

/**
 * An INR amount in words, Indian style (lakh, crore), as written on a cheque:
 * 125050 → "One thousand two hundred fifty rupees and fifty paise", or in Hindi
 * "एक हज़ार दो सौ पचास रुपये और पचास पैसे". Helps spot an extra or missing zero while typing.
 */
object AmountWords {

    /** The words one language needs: 0–99, the place names and the currency units. */
    private class Words(
        val upTo99: (Int) -> String,
        val hundred: String, val thousand: String, val lakh: String, val crore: String,
        val rupee: String, val rupees: String, val paisa: String, val paise: String, val and: String,
    )

    private val englishOnes = listOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
    )
    private val englishTens = listOf("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")

    private val english = Words(
        upTo99 = { n ->
            when {
                n < 20 -> englishOnes[n]
                n % 10 == 0 -> englishTens[n / 10]
                else -> englishTens[n / 10] + "-" + englishOnes[n % 10]
            }
        },
        hundred = "hundred", thousand = "thousand", lakh = "lakh", crore = "crore",
        rupee = "rupee", rupees = "rupees", paisa = "paisa", paise = "paise", and = "and",
    )

    /** Hindi has its own word for every number from 0 to 99. */
    private val hindiUpTo99 = listOf(
        "शून्य", "एक", "दो", "तीन", "चार", "पाँच", "छह", "सात", "आठ", "नौ",
        "दस", "ग्यारह", "बारह", "तेरह", "चौदह", "पंद्रह", "सोलह", "सत्रह", "अठारह", "उन्नीस",
        "बीस", "इक्कीस", "बाईस", "तेईस", "चौबीस", "पच्चीस", "छब्बीस", "सत्ताईस", "अट्ठाईस", "उनतीस",
        "तीस", "इकतीस", "बत्तीस", "तैंतीस", "चौंतीस", "पैंतीस", "छत्तीस", "सैंतीस", "अड़तीस", "उनतालीस",
        "चालीस", "इकतालीस", "बयालीस", "तैंतालीस", "चवालीस", "पैंतालीस", "छियालीस", "सैंतालीस", "अड़तालीस", "उनचास",
        "पचास", "इक्यावन", "बावन", "तिरपन", "चौवन", "पचपन", "छप्पन", "सत्तावन", "अट्ठावन", "उनसठ",
        "साठ", "इकसठ", "बासठ", "तिरसठ", "चौंसठ", "पैंसठ", "छियासठ", "सड़सठ", "अड़सठ", "उनहत्तर",
        "सत्तर", "इकहत्तर", "बहत्तर", "तिहत्तर", "चौहत्तर", "पचहत्तर", "छिहत्तर", "सतहत्तर", "अठहत्तर", "उन्यासी",
        "अस्सी", "इक्यासी", "बयासी", "तिरासी", "चौरासी", "पचासी", "छियासी", "सत्तासी", "अट्ठासी", "नवासी",
        "नब्बे", "इक्यानवे", "बानवे", "तिरानवे", "चौरानवे", "पचानवे", "छियानवे", "सत्तानवे", "अट्ठानवे", "निन्यानवे",
    )

    private val hindi = Words(
        upTo99 = { hindiUpTo99[it] },
        hundred = "सौ", thousand = "हज़ार", lakh = "लाख", crore = "करोड़",
        rupee = "रुपया", rupees = "रुपये", paisa = "पैसा", paise = "पैसे", and = "और",
    )

    /** English words; null when the amount is not positive or the currency is not INR. */
    fun inr(minor: Long, currency: String = "INR"): String? =
        inWords(minor, currency, english)?.replaceFirstChar { it.uppercaseChar() }

    /** Hindi words; null when the amount is not positive or the currency is not INR. */
    fun inrHindi(minor: Long, currency: String = "INR"): String? = inWords(minor, currency, hindi)

    private fun inWords(minor: Long, currency: String, w: Words): String? {
        if (currency != "INR" || minor <= 0) return null
        val rupees = minor / 100
        val paise = (minor % 100).toInt()
        val parts = buildList {
            if (rupees > 0) add(words(rupees, w) + " " + if (rupees == 1L) w.rupee else w.rupees)
            if (paise > 0) add(w.upTo99(paise) + " " + if (paise == 1) w.paisa else w.paise)
        }
        return parts.joinToString(" ${w.and} ")
    }

    /** 0 < n: "twelve lakh thirty-four thousand five hundred sixty-seven". */
    internal fun words(n: Long): String = words(n, english)

    private fun words(n: Long, w: Words): String {
        if (n == 0L) return w.upTo99(0)
        val crore = n / 10_000_000
        val lakh = (n / 100_000 % 100).toInt()
        val thousand = (n / 1_000 % 100).toInt()
        val hundred = (n / 100 % 10).toInt()
        val rest = (n % 100).toInt()
        return buildList {
            if (crore > 0) add(words(crore, w) + " " + w.crore)
            if (lakh > 0) add(w.upTo99(lakh) + " " + w.lakh)
            if (thousand > 0) add(w.upTo99(thousand) + " " + w.thousand)
            if (hundred > 0) add(w.upTo99(hundred) + " " + w.hundred)
            if (rest > 0) add(w.upTo99(rest))
        }.joinToString(" ")
    }
}
