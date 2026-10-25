package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType

/** An earlier note offered while typing, with the category it was last saved under. */
data class NoteSuggestion(val note: String, val categoryId: String?)

/** Autocomplete for the note of a new entry, from the user's own earlier entries. */
object NoteSuggestions {

    /**
     * Up to [limit] earlier notes of the same [type] matching [typed]: notes that start with it
     * first, then notes that contain it; latest first, each note once. Nothing for blank input or
     * when [typed] is already exactly an earlier note.
     */
    fun find(typed: String, type: TransactionType, transactions: List<Transaction>, limit: Int = 4): List<NoteSuggestion> {
        val key = CategoryMatching.key(typed)
        if (key.isEmpty()) return emptyList()
        val latest = transactions
            .filter { it.type == type && it.deletedAt == null && it.note.isNotBlank() }
            .sortedByDescending { it.date }
            .distinctBy { CategoryMatching.key(it.note) }
        if (latest.any { CategoryMatching.key(it.note) == key }) return emptyList()
        val starts = latest.filter { CategoryMatching.key(it.note).startsWith(key) }
        val contains = latest.filter { key in CategoryMatching.key(it.note) && it !in starts }
        return (starts + contains).take(limit).map { NoteSuggestion(it.note.trim(), it.categoryId) }
    }
}
