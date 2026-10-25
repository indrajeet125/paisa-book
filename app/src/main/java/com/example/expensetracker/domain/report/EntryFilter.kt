package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.TransactionType

/**
 * Which entries to show. An empty set means "no restriction" for that dimension, so the default
 * filter shows everything. Categories match on the main category (a subcategory's entries count
 * for its parent, as in the stats). [minMinor] and [maxMinor] bound the entry's own amount (your share
 * of a shared bill), in its own currency, both ends included.
 */
data class EntryFilter(
    val accountIds: Set<String> = emptySet(),
    val categoryIds: Set<String> = emptySet(),
    val minMinor: Long? = null,
    val maxMinor: Long? = null,
    /** Entries with any of these tags (only personal entries have tags). */
    val tags: Set<String> = emptySet(),
) {
    val isActive get() = accountIds.isNotEmpty() || categoryIds.isNotEmpty() || minMinor != null || maxMinor != null || tags.isNotEmpty()
    val selectedCount get() = accountIds.size + categoryIds.size + tags.size + (if (minMinor != null || maxMinor != null) 1 else 0)

    fun matches(ledger: Ledger, entry: Entry): Boolean =
        matchesAccount(entry) && matchesCategory(ledger, entry) && matchesAmount(entry) && matchesTags(entry)

    private fun matchesTags(entry: Entry): Boolean =
        tags.isEmpty() || (entry is Entry.Personal && entry.transaction.tags.any { it in tags })

    private fun matchesAmount(entry: Entry): Boolean {
        if (minMinor == null && maxMinor == null) return true
        val amount = when (entry) {
            is Entry.Personal -> entry.transaction.amountMinor
            is Entry.Shared -> entry.selfShareMinor
            is Entry.Payment -> entry.settlement.amountMinor
        }
        return (minMinor == null || amount >= minMinor) && (maxMinor == null || amount <= maxMinor)
    }

    private fun matchesAccount(entry: Entry): Boolean {
        if (accountIds.isEmpty()) return true
        return when (entry) {
            is Entry.Personal -> entry.transaction.accountId in accountIds || entry.transaction.toAccountId in accountIds
            // Only the owner's payment carries an account; a share someone else paid has none.
            is Entry.Shared -> entry.expense.payers.any { it.accountId in accountIds }
            is Entry.Payment -> entry.settlement.accountId in accountIds
        }
    }

    private fun matchesCategory(ledger: Ledger, entry: Entry): Boolean {
        if (categoryIds.isEmpty()) return true
        val categoryId = when (entry) {
            is Entry.Personal -> entry.transaction.categoryId.takeIf { entry.transaction.type != TransactionType.TRANSFER }
            is Entry.Shared -> entry.expense.categoryId
            is Entry.Payment -> null // repayments have no category
        } ?: return false
        return ledger.rootCategory(categoryId)?.id in categoryIds
    }
}

fun List<Entry>.filteredBy(ledger: Ledger, filter: EntryFilter): List<Entry> =
    if (filter.isActive) filter { filter.matches(ledger, it) } else this
