package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType

/** Purchases with a warranty end date ([Transaction.warrantyUntil]). */
object Warranties {
    const val SOON_DAYS = 30
    private const val DAY = 24L * 60 * 60 * 1000

    /** Expenses with a warranty, still covered first (ending soonest on top), then expired (latest first). */
    fun all(transactions: List<Transaction>, now: Long): List<Transaction> {
        val withWarranty = transactions.filter { it.deletedAt == null && it.type == TransactionType.EXPENSE && it.warrantyUntil != null }
        val (active, expired) = withWarranty.partition { it.warrantyUntil!! >= now }
        return active.sortedBy { it.warrantyUntil } + expired.sortedByDescending { it.warrantyUntil }
    }

    /** Still covered, but ending within [SOON_DAYS] days. */
    fun endingSoon(transactions: List<Transaction>, now: Long): List<Transaction> =
        all(transactions, now).filter { it.warrantyUntil!! in now..(now + SOON_DAYS * DAY) }

    /** Whole days of cover left (0 on the last day), or null when it has ended. */
    fun daysLeft(t: Transaction, now: Long): Int? {
        val end = t.warrantyUntil ?: return null
        return if (end < now) null else ((end - now) / DAY).toInt()
    }
}
