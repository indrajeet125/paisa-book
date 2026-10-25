package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType

/** A fee paid on a transfer (bank or ATM charge) is spending, so it is saved as its own expense. */
object TransferFees {
    private val feeNames = listOf("bank charges", "charges", "fees", "fee")

    /**
     * Category for the fee: one named like "Bank charges" or "Fees" if the user has it, else the
     * last main expense category (the default list ends with "Other"). Null if there is none.
     */
    fun category(categories: List<Category>): String? {
        val mains = categories.filter { it.kind == CategoryKind.EXPENSE && it.parentId == null }.sortedBy { it.sortOrder }
        return mains.firstOrNull { CategoryMatching.key(it.name) in feeNames }?.id ?: mains.lastOrNull()?.id
    }

    /** The expense for a fee of [feeMinor] on [transfer], taken from the account the money left. */
    fun expense(transfer: Transaction, feeMinor: Long, categoryId: String, note: String): Transaction {
        require(transfer.type == TransactionType.TRANSFER) { "Only a transfer has a transfer fee" }
        require(feeMinor > 0) { "Fee must be greater than zero" }
        return Transaction(
            type = TransactionType.EXPENSE, amountMinor = feeMinor, currency = transfer.currency, date = transfer.date,
            accountId = transfer.accountId, categoryId = categoryId, note = note,
        )
    }
}
