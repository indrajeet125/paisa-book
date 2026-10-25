package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.AccountType
import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.TransactionType

/**
 * Stats option "count card spending when the bill is paid": purchases on card accounts are left
 * out, and each payment into a card (a transfer from another account) counts as one expense in
 * a "Card bills" category on the day it was paid. Only for stats; entries and balances are never
 * changed.
 */
object CardSpending {
    const val CARD_BILLS = "card-bills"

    fun whenPaid(ledger: Ledger, cardBillsName: String): Ledger {
        val cards = ledger.accounts.filter { it.type == AccountType.CARD }.map { it.id }.toSet()
        if (cards.isEmpty()) return ledger
        val transactions = ledger.transactions.mapNotNull { t ->
            when {
                t.type == TransactionType.EXPENSE && t.accountId in cards -> null
                t.type == TransactionType.TRANSFER && t.toAccountId in cards && t.accountId !in cards ->
                    t.copy(type = TransactionType.EXPENSE, categoryId = CARD_BILLS, toAccountId = null, toAmountMinor = null)
                else -> t
            }
        }
        val bills = Category(id = CARD_BILLS, name = cardBillsName, kind = CategoryKind.EXPENSE, icon = "💳", sortOrder = Int.MAX_VALUE)
        return ledger.copy(transactions = transactions, categories = ledger.categories + bills)
    }
}
