package com.example.expensetracker.domain.capture

import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.money.Money

/**
 * A payment read from a bank / UPI alert. Only these fields are kept; the alert text itself is
 * never stored or logged.
 */
data class ParsedAlert(
    /** [TransactionType.EXPENSE] for money out, [TransactionType.INCOME] for money in. */
    val type: TransactionType,
    val amountMinor: Long,
    val currency: String,
    /** Who was paid or who paid; empty when the alert does not say. */
    val merchant: String,
    /** UPI / UTR / bank reference, used to spot the same payment reported twice. */
    val reference: String?,
    /** Last digits of the account or card, e.g. "1234". */
    val accountHint: String?,
)

/**
 * Reads Indian bank SMS and payment-app notifications ("Rs.250.00 debited from A/c XX1234 to
 * VPA swiggy@icici…", "₹500 received from Ravi"). Pure text rules, no network, no learning.
 * Returns null for anything that is not a finished payment: OTPs, offers, failed or declined
 * payments, payment requests, bills and reminders.
 */
object AlertParser {

    private val rejectPhrases = listOf(
        // Codes and security messages.
        "otp", "one time password", "one-time password", "verification code", "do not share",
        // Not finished, or did not happen.
        "failed", "declined", "rejected", "unsuccessful", "could not be", "will be debited", "will be credited",
        "is due", "due on", "due date", "due by", "minimum due", "min due", "amount due", "overdue",
        "bill generated", "statement", "requested", "request from", "collect request", "has requested",
        "reminder", "scheduled",
        // Offers and marketing.
        "offer", "coupon", "voucher", "congratulations", "pre-approved", "preapproved", "pre approved",
        "eligible", "apply now", "win ", "lucky",
    )

    private val debitWords = listOf(
        "debited", "spent", "paid", "sent", "withdrawn", "deducted", "purchase", "transferred to", "txn of", "payment of",
    )
    private val creditWords = listOf("credited", "received", "deposited", "refund", "added to", "reversed")

    // "Rs", "INR" or "₹" as a word of its own; at most 2 decimals and nothing glued after them.
    private val amountRegex = Regex("""(?<![a-z])(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)(?!\.?[0-9])""", RegexOption.IGNORE_CASE)
    private val referenceRegex = Regex(
        """(?:upi\s*ref(?:erence)?|utr|rrn|ref(?:erence)?|txn\s*id|transaction\s*id)\s*(?:no\.?|number|id)?\s*[:#.\-]?\s*([a-z0-9]{6,22})""",
        RegexOption.IGNORE_CASE,
    )
    private val twelveDigits = Regex("""(?<!\d)\d{12}(?!\d)""")
    private val accountRegex = Regex("""(?:a/c|acct|account|card)\s*(?:no\.?)?\s*(?:ending\s*(?:with|in)?)?\s*[x*.]*\s*(\d{3,6})(?!\d)""", RegexOption.IGNORE_CASE)

    /** Words that end a merchant name, e.g. "Swiggy on 12-05" → "Swiggy". */
    private const val STOP = """(?=\s+(?:on|via|ref|upi|using|for|thru|through|avl|avbl|a/c|acct|bal|txn|from|at|dated|to|has|have|is|was|and|with|towards)\b|\s*[.,;:()|]|\s*$)"""
    private const val NAME = """([A-Za-z0-9&@._' \-]{2,40}?)"""
    private val debitMerchant = listOf(
        Regex("""\bto\s+vpa\s+$NAME$STOP""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:paid|sent|transferred|payment)\s+to\s+$NAME$STOP""", RegexOption.IGNORE_CASE),
        Regex("""\bat\s+$NAME$STOP""", RegexOption.IGNORE_CASE),
        Regex("""\bto\s+$NAME$STOP""", RegexOption.IGNORE_CASE),
    )
    private val creditMerchant = listOf(
        Regex("""\bfrom\s+vpa\s+$NAME$STOP""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:received|credited|refund)\s+from\s+$NAME$STOP""", RegexOption.IGNORE_CASE),
        Regex("""\bfrom\s+$NAME$STOP""", RegexOption.IGNORE_CASE),
        Regex("""\bby\s+$NAME$STOP""", RegexOption.IGNORE_CASE),
    )
    /** First words that mean the "name" is really an account, card or the bank itself. */
    private val notAName = setOf(
        "a/c", "ac", "acct", "account", "your", "you", "card", "bank", "upi", "vpa", "xx", "no", "number", "the",
        "saving", "savings", "wallet", "self", "rs", "inr", "mobile", "net", "imps", "neft", "rtgs",
    )

    fun parse(text: String): ParsedAlert? {
        val flat = text.replace(Regex("""\s+"""), " ").trim()
        if (flat.isEmpty()) return null
        val lower = flat.lowercase()
        if (rejectPhrases.any { it in lower }) return null

        // When an alert has both ("debited from your account and credited to Swiggy"), the
        // first word decides: that is how the bank describes it from your side.
        val debitAt = debitWords.mapNotNull { w -> lower.indexOf(w).takeIf { it >= 0 } }.minOrNull()
        val creditAt = creditWords.mapNotNull { w -> lower.indexOf(w).takeIf { it >= 0 } }.minOrNull()
        val type = when {
            debitAt == null && creditAt == null -> return null
            creditAt == null -> TransactionType.EXPENSE
            debitAt == null -> TransactionType.INCOME
            debitAt < creditAt -> TransactionType.EXPENSE
            else -> TransactionType.INCOME
        }

        val amountMinor = amount(flat) ?: return null
        return ParsedAlert(
            type = type,
            amountMinor = amountMinor,
            currency = "INR",
            merchant = merchant(flat, type),
            reference = reference(flat),
            accountHint = accountRegex.find(flat)?.groupValues?.get(1)?.takeLast(4),
        )
    }

    /** The first amount that is not a balance or a limit ("Avl Bal Rs 1,200" is skipped). */
    private fun amount(text: String): Long? {
        for (match in amountRegex.findAll(text)) {
            val before = text.substring(maxOf(0, match.range.first - 16), match.range.first).lowercase()
            if ("bal" in before || "limit" in before) continue
            val minor = Money.parse(match.groupValues[1], "INR") ?: continue
            if (minor > 0) return minor
        }
        return null
    }

    private fun reference(text: String): String? {
        referenceRegex.findAll(text).forEach { m ->
            val value = m.groupValues[1]
            // A reference has digits; "Ref to" or "UTR is" are words, not references.
            if (value.any { it.isDigit() }) return value
        }
        return twelveDigits.find(text)?.value
    }

    private fun merchant(text: String, type: TransactionType): String {
        val patterns = if (type == TransactionType.EXPENSE) debitMerchant else creditMerchant
        for (pattern in patterns) {
            for (match in pattern.findAll(text)) {
                clean(match.groupValues[1])?.let { return it }
            }
        }
        return ""
    }

    /** "swiggy@icici" → "Swiggy", "RAVI KUMAR" → "Ravi Kumar"; null when it is not a name. */
    internal fun clean(raw: String): String? {
        var name = raw.trim().substringBefore('@').trim().trimEnd('.', '-', '_', '\'')
        if (name.length < 2 || name.none { it.isLetter() }) return null
        val words = name.lowercase().split(' ').filter { it.isNotBlank() }
        if (words.first() in notAName) return null
        if (Regex("""x{2,}\d*""").containsMatchIn(words.first())) return null
        name = words.joinToString(" ") { w -> w.replaceFirstChar { it.uppercaseChar() } }
        return name
    }
}
