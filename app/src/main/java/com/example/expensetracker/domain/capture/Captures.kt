package com.example.expensetracker.domain.capture

import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.CapturedAlert
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.report.CategoryMatching

/** Rules for the auto-capture review list. */
object Captures {

    /** A bank SMS and the UPI app usually report the same payment within a minute or two. */
    const val SAME_PAYMENT_WINDOW = 3L * 60 * 1000

    /** Handled (added / ignored) alerts are kept this long, only so a late copy is still spotted. */
    const val KEEP_HANDLED = 30L * 24 * 60 * 60 * 1000

    /**
     * True when [alert] is a payment already in [recent]: the same reference, or the same
     * direction and amount within [SAME_PAYMENT_WINDOW]. The bank and the UPI app often use
     * different reference numbers for one payment, so the time rule applies even then.
     */
    fun isDuplicate(alert: ParsedAlert, postedAt: Long, recent: List<CapturedAlert>): Boolean = recent.any { old ->
        val sameReference = alert.reference != null && alert.reference.equals(old.reference, ignoreCase = true)
        sameReference || (
            old.type == alert.type && old.amountMinor == alert.amountMinor && old.currency == alert.currency &&
                kotlin.math.abs(old.postedAt - postedAt) <= SAME_PAYMENT_WINDOW
            )
    }

    /**
     * The category of the latest entry of the same kind with the same note ("Swiggy" → Food last
     * time, so Food again). Null when this merchant is new.
     */
    fun suggestCategory(merchant: String, type: TransactionType, transactions: List<Transaction>): String? {
        if (merchant.isBlank()) return null
        val key = CategoryMatching.key(merchant)
        return transactions
            .filter { it.type == type && it.deletedAt == null && it.categoryId != null && CategoryMatching.key(it.note) == key }
            .maxByOrNull { it.date }
            ?.categoryId
    }

    /**
     * The account whose name contains the alert's last digits ("HDFC 1234"), else the account
     * used most recently for this merchant, else null (the form then picks its default).
     */
    fun suggestAccount(alert: CapturedAlert, accounts: List<Account>, transactions: List<Transaction>): String? {
        val active = accounts.filter { !it.archived }
        alert.accountHint?.let { hint -> active.firstOrNull { hint in it.name }?.let { return it.id } }
        if (alert.merchant.isBlank()) return null
        val key = CategoryMatching.key(alert.merchant)
        val ids = active.map { it.id }.toSet()
        return transactions
            .filter { it.deletedAt == null && it.accountId in ids && CategoryMatching.key(it.note) == key }
            .maxByOrNull { it.date }
            ?.accountId
    }
}

/** What happened to a message given to auto-capture. */
sealed interface CaptureResult {
    data class Added(val alert: ParsedAlert) : CaptureResult
    /** The same payment is already in the list (or was added / ignored before). */
    data object Duplicate : CaptureResult
    /** Not a finished payment: an OTP, offer, bill, failed payment or no amount. */
    data object NotPayment : CaptureResult
}
