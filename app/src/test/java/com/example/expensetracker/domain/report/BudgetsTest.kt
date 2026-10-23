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

    @Test
    fun budgetVsSpentByCategoryAndBySubcategory() {
        val ledger = Ledger(
            categories = listOf(
                Category(id = "food", name = "Food", kind = CategoryKind.EXPENSE),
                Category(id = "milk", name = "Milk", kind = CategoryKind.EXPENSE, parentId = "food"),
                Category(id = "fruit", name = "Fruit", kind = CategoryKind.EXPENSE, parentId = "food"),
                Category(id = "rent", name = "Rent", kind = CategoryKind.EXPENSE),
            ),
            people = listOf(Person(id = "me", name = "You", isSelf = true)),
            transactions = listOf(
                Transaction(type = TransactionType.EXPENSE, amountMinor = 3_000, currency = "INR", date = 1, accountId = "a", categoryId = "milk"),
                Transaction(type = TransactionType.EXPENSE, amountMinor = 500, currency = "INR", date = 1, accountId = "a", categoryId = "food"),
            ),
        )
        val entries = Reports.entries(ledger)
        val budgets = listOf(
            Budget(id = "b1", categoryId = "food", amountMinor = 2_000, currency = "INR"),
            Budget(id = "b2", categoryId = "milk", amountMinor = 2_500, currency = "INR"),
            Budget(id = "b3", categoryId = "rent", amountMinor = 9_000, currency = "INR"),
        )
        // By category: food (all of it) and rent (budget, nothing spent yet).
        val mains = Budgets.vsSpent(ledger, entries, budgets, "INR", emptyList(), bySubcategory = false)
        assertEquals(listOf("food" to 3_500L, "rent" to 0L), mains.map { it.category.id to it.spentMinor })
        assertEquals(1_500L, mains[0].overMinor)
        assertEquals(9_000L, mains[1].budgetMinor)
        // By subcategory: milk with its own budget, and what was filed on Food itself without a line.
        val subs = Budgets.vsSpent(ledger, entries, budgets, "INR", emptyList(), bySubcategory = true)
        assertEquals(listOf("milk" to 2_500L, "food" to null), subs.map { it.category.id to it.budgetMinor })
        assertEquals(500L, subs[0].overMinor)
        // A subcategory budget counts only that subcategory.
        assertEquals(3_000L, Budgets.progress(ledger, entries, budgets, emptyList()).single { it.budget.id == "b2" }.spentMinor)
    }
}
