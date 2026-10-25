package com.example.expensetracker.domain.model

/** Monthly spending limit. [categoryId] null = limit for all spending together. */
data class Budget(
    val id: String = newId(),
    val categoryId: String?,
    val amountMinor: Long,
    val currency: String,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

enum class Frequency { DAILY, WEEKLY, MONTHLY, YEARLY }

/** What a recurring rule creates each time it is due. */
sealed interface RecurringTemplate {
    data class OfTransaction(val transaction: Transaction) : RecurringTemplate
    data class OfExpense(val expense: SharedExpense) : RecurringTemplate
}

/**
 * Repeats [template] every [interval] × [frequency] starting at [startAt]. Occurrence n is computed
 * from [startAt] (not from the previous one) so "monthly on the 31st" does not drift.
 * [generatedCount] occurrences have been created so far.
 */
data class RecurringRule(
    val id: String = newId(),
    val template: RecurringTemplate,
    val frequency: Frequency,
    val interval: Int = 1,
    val startAt: Long,
    val endAt: Long? = null,
    val generatedCount: Int = 0,
    val active: Boolean = true,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
) {
    val title: String
        get() = when (val t = template) {
            is RecurringTemplate.OfTransaction -> t.transaction.note.ifBlank { t.transaction.description }.ifBlank { t.transaction.type.name.lowercase() }
            is RecurringTemplate.OfExpense -> t.expense.description
        }
}

/** A saved transaction to re-enter quickly (a template). */
data class Bookmark(
    val id: String = newId(),
    val name: String,
    val template: Transaction,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

/** A note on a shared expense. Only the device owner writes them. */
data class ExpenseComment(
    val id: String = newId(),
    val expenseId: String,
    val text: String,
    val createdAt: Long = 0,
)

/** One line in the local activity feed. */
data class ActivityEntry(
    val id: String = newId(),
    val at: Long,
    val summary: String,
    val entityId: String? = null,
)

/**
 * A saved way of splitting ("Flat 60/40", "Trip group"): who takes part, the split type and each
 * person's value as typed (share, percent or exact amount). EQUAL needs no values.
 */
data class SplitPreset(
    val id: String = newId(),
    val name: String,
    val splitType: SplitType,
    val personIds: List<String>,
    val values: Map<String, String> = emptyMap(),
)

/** A shop's loyalty or membership card, kept to show at the counter. Stays on the phone. */
data class LoyaltyCard(
    val id: String = newId(),
    val store: String,
    val number: String,
    val note: String = "",
)
