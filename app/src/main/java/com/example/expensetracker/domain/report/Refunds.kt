package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType

/**
 * A refund is an income entry linked to the expense it gives money back for ([Transaction.refundOfId]).
 * The expense keeps its amount; screens show what came back and what it cost in the end.
 */
object Refunds {

    /** Expense id → total refunded for it (deleted refunds left out). */
    fun byExpense(transactions: List<Transaction>): Map<String, Long> = transactions
        .filter { it.deletedAt == null && it.type == TransactionType.INCOME && it.refundOfId != null }
        .groupBy { it.refundOfId!! }
        .mapValues { (_, refunds) -> refunds.sumOf { it.amountMinor } }

    /** Expenses a refund dated [date] in [currency] can belong to: latest first, up to [limit]. */
    fun candidates(transactions: List<Transaction>, currency: String, date: Long, limit: Int = 40): List<Transaction> = transactions
        .filter { it.deletedAt == null && it.type == TransactionType.EXPENSE && it.currency == currency && it.date <= date }
        .sortedByDescending { it.date }
        .take(limit)
}
