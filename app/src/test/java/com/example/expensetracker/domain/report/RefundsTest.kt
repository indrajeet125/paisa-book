package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Tags
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType.EXPENSE
import com.example.expensetracker.domain.model.TransactionType.INCOME
import org.junit.Assert.assertEquals
import org.junit.Test

class RefundsTest {

    private fun txn(id: String, type: com.example.expensetracker.domain.model.TransactionType, amount: Long, date: Long, refundOf: String? = null, currency: String = "INR", deleted: Boolean = false) =
        Transaction(id = id, type = type, amountMinor = amount, currency = currency, date = date, accountId = "a", categoryId = "c", refundOfId = refundOf, deletedAt = if (deleted) 1 else null)

    @Test
    fun refundsAddUpPerExpenseAndDeletedOnesDoNotCount() {
        val list = listOf(
            txn("shoes", EXPENSE, 200_000, 1), txn("r1", INCOME, 50_000, 2, "shoes"), txn("r2", INCOME, 25_000, 3, "shoes"),
            txn("r3", INCOME, 99_900, 4, "shoes", deleted = true), txn("salary", INCOME, 1, 5),
        )
        assertEquals(mapOf("shoes" to 75_000L), Refunds.byExpense(list))
        assertEquals(75_000L, Ledger(transactions = list).refunds["shoes"])
    }

    @Test
    fun candidatesAreEarlierExpensesInTheSameCurrencyLatestFirst() {
        val list = listOf(txn("a", EXPENSE, 1, 1), txn("b", EXPENSE, 1, 5), txn("usd", EXPENSE, 1, 2, currency = "USD"), txn("later", EXPENSE, 1, 9), txn("in", INCOME, 1, 3))
        assertEquals(listOf("b", "a"), Refunds.candidates(list, "INR", date = 6).map { it.id })
    }

    @Test
    fun tagsAreCleanedAndStoredForTextSearch() {
        assertEquals(listOf("trip", "office", "goa-2026"), Tags.fromInput("#Trip, office  #trip,#Goa-2026"))
        assertEquals(",trip,office,", Tags.join(listOf("Trip", "#office", "trip")))
        assertEquals(listOf("trip", "office"), Tags.parse(",trip,office,"))
        assertEquals("", Tags.join(emptyList()))
        assertEquals("#trip #office", Tags.display(listOf("trip", "office")))
    }
}
