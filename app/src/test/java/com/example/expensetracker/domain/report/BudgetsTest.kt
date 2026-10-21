package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Budget
import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.ExpensePayer
import com.example.expensetracker.domain.model.ExpenseShare
import com.example.expensetracker.domain.model.Person
import com.example.expensetracker.domain.model.SharedExpense
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetsTest {
    @Test
    fun countsSubcategoriesAndOnlyMyShare() {
        val ledger = Ledger(
            categories = listOf(
                Category(id = "food", name = "Food", kind = CategoryKind.EXPENSE),
                Category(id = "milk", name = "Milk", kind = CategoryKind.EXPENSE, parentId = "food"),
                Category(id = "bus", name = "Bus", kind = CategoryKind.EXPENSE),
            ),
            people = listOf(Person(id = "me", name = "You", isSelf = true)),
            transactions = listOf(
                Transaction(type = TransactionType.EXPENSE, amountMinor = 3000, currency = "INR", date = 1, accountId = "a", categoryId = "milk"),
                Transaction(type = TransactionType.EXPENSE, amountMinor = 5000, currency = "INR", date = 1, accountId = "a", categoryId = "bus"),
            ),
            expenses = listOf(
                SharedExpense(
                    description = "Dinner", totalMinor = 10000, currency = "INR", date = 1, categoryId = "food",
                    payers = listOf(ExpensePayer("me", 10000)),
                    shares = listOf(ExpenseShare("me", 5000), ExpenseShare("rahul", 5000)),
                )
            ),
        )
        val budgets = listOf(
            Budget(id = "total", categoryId = null, amountMinor = 10000, currency = "INR"),
            Budget(id = "food", categoryId = "food", amountMinor = 10000, currency = "INR"),
        )
        val progress = Budgets.progress(ledger, Reports.entries(ledger), budgets, emptyList())
        val total = progress.single { it.budget.id == "total" }
        val food = progress.single { it.budget.id == "food" }
        assertEquals(13000L, total.spentMinor)
        assertTrue(total.over)
        assertEquals(-3000L, total.remainingMinor)
        assertEquals(8000L, food.spentMinor) // 30 milk + 50 my share of dinner
        assertEquals(0.8f, food.fraction, 0.001f)
        assertEquals("total", progress.first().budget.id) // total budget listed first
    }
}
