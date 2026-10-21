package com.example.expensetracker.domain.receipt

import com.example.expensetracker.domain.money.Money

/** What could be read from a receipt. Every field is a suggestion the user reviews before saving. */
data class ParsedReceipt(
    val merchant: String?,
    val items: List<Pair<String, Long>>,
    /** Taxes, service charge and tips minus discounts. */
    val extraMinor: Long,
    val totalMinor: Long?,
) {
    val itemsMinor: Long get() = items.sumOf { it.second }
}

/**
 * Turns recognised receipt lines ("Paneer Tikka   2 x 180.00   360.00") into items, extras and a
 * total. Pure text rules, no network: it only sees the text recognised on the phone.
 */
object ReceiptParser {

    // A price at the end of the line: "360", "360.00", "1,250.50", "₹ 99", "Rs. 120".
    // The number must stand on its own (so "GSTIN …Z5" is not read as a price of 5).
    private val trailingAmount = Regex(
        """(?:^|\s|₹|rs\.?\s*|inr\s*)(\d{1,3}(?:,\d{2,3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)\s*$""",
        RegexOption.IGNORE_CASE,
    )
    // Quantity notes left in the item name: "2 x 180.00", "2 @ 90", "x2", "qty 3".
    private val quantityNote = Regex("""(\s+\d+(\.\d+)?\s*[x@×*]\s*[\d.,]+|\s+[x×]\s*\d+|\s+qty\s*\d+|\s+\d+\s*(nos?|pcs?))\s*$""", RegexOption.IGNORE_CASE)

    private val totalWords = listOf("grand total", "net total", "net amount", "total amount", "amount payable", "bill amount", "total")
    private val subtotalWords = listOf("subtotal", "sub total", "sub-total", "item total")
    private val extraWords = listOf("gst", "cgst", "sgst", "igst", "vat", "tax", "service", "tip", "cess", "packing", "delivery", "round off", "rounding")
    private val discountWords = listOf("discount", "disc", "savings", "you saved", "coupon", "offer")
    private val ignoreWords = listOf(
        "cash", "change", "balance", "card", "upi", "paid", "tender", "phone", "tel", "gstin", "invoice", "bill no",
        "table", "date", "time", "qty", "items", "token", "order", "fssai",
    )

    fun parse(lines: List<String>, currency: String = "INR"): ParsedReceipt {
        val merchant = lines.map { it.trim() }.firstOrNull { line -> line.length >= 3 && line.none { it.isDigit() } }
        val items = mutableListOf<Pair<String, Long>>()
        var extra = 0L
        var total: Long? = null

        for (raw in lines) {
            val line = raw.trim()
            val match = trailingAmount.find(line) ?: continue
            val amount = Money.parse(match.groupValues[1].replace(",", ""), currency) ?: continue
            if (amount <= 0) continue
            val label = line.substring(0, match.range.first).trim().trimEnd(':', '-', '.', ' ')
            val lower = label.lowercase()
            when {
                subtotalWords.any { it in lower } -> Unit
                totalWords.any { it in lower } -> total = maxOf(total ?: 0L, amount)
                ignoreWords.any { Regex("""\b${Regex.escape(it)}\b""").containsMatchIn(lower) } -> Unit
                discountWords.any { it in lower } -> extra -= amount
                extraWords.any { it in lower } -> extra += amount
                label.count { it.isLetter() } >= 2 -> {
                    val name = label.replace(quantityNote, "").trim().trimEnd(':', '-', '.')
                    items += (name.ifEmpty { label }) to amount
                }
            }
        }

        // Unlabelled charges: when the printed total is a little more than items + extras,
        // treat the gap as extra charges (common for "incl. taxes" receipts).
        val itemsMinor = items.sumOf { it.second }
        total?.let { t ->
            val gap = t - (itemsMinor + extra)
            if (gap > 0 && itemsMinor > 0 && gap <= itemsMinor * 3 / 10) extra += gap
        }
        return ParsedReceipt(merchant, items, extra, total)
    }
}
