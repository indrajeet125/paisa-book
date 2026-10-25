package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType.EXPENSE
import com.example.expensetracker.domain.model.TransactionType.INCOME
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteSuggestionsTest {

    private fun txn(note: String, date: Long, category: String? = "c", type: com.example.expensetracker.domain.model.TransactionType = EXPENSE, deleted: Boolean = false) =
        Transaction(type = type, amountMinor = 100, currency = "INR", date = date, accountId = "a", categoryId = category, note = note, deletedAt = if (deleted) 1 else null)

    private val history = listOf(
        txn("Milk", 1, "food"),
        txn("milk ", 5, "groceries"),
        txn("Mobile recharge", 3, "bills"),
        txn("Almond milk", 4, "food"),
        txn("Movie", 9, "fun", deleted = true),
        txn("Salary", 2, "pay", type = INCOME),
    )

    @Test
    fun startsWithFirstThenContainsLatestFirst() {
        val found = NoteSuggestions.find("mi", EXPENSE, history)
        assertEquals(listOf("milk", "Almond milk"), found.map { it.note })
        // The latest "milk" was saved under groceries.
        assertEquals("groceries", found.first().categoryId)
    }

    @Test
    fun otherTypeDeletedAndExactMatchesAreLeftOut() {
        assertEquals(listOf("Mobile recharge"), NoteSuggestions.find("mob", EXPENSE, history).map { it.note })
        assertTrue(NoteSuggestions.find("sal", EXPENSE, history).isEmpty())
        assertTrue(NoteSuggestions.find("Milk", EXPENSE, history).isEmpty())
        assertTrue(NoteSuggestions.find("  ", EXPENSE, history).isEmpty())
    }
}
