package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.ExpensePayer
import com.example.expensetracker.domain.model.ExpenseShare
import com.example.expensetracker.domain.model.Person
import com.example.expensetracker.domain.model.SharedExpense
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test

/** The figures behind the category detail screen: subcategory split and month-by-month totals. */
class CategoryDetailTest {
    private fun expense(id: String, amount: Long, date: Long, category: String) =
        Transaction(id = id, type = TransactionType.EXPENSE, amountMinor = amount, currency = "INR", date = date, accountId = "a", categoryId = category)

    private val ledger = Ledger(
        categories = listOf(
            Category(id = "loan", name = "Loan", kind = CategoryKind.EXPENSE),
            Category(id = "given", name = "Given", kind = CategoryKind.EXPENSE, parentId = "loan"),
            Category(id = "gov", name = "Bihar gov", kind = CategoryKind.EXPENSE, parentId = "loan"),
            Category(id = "food", name = "Food", kind = CategoryKind.EXPENSE),
        ),
        people = listOf(Person(id = "me", name = "You", isSelf = true)),
        transactions = listOf(
            expense("t1", 420_000, 10, "given"),
            expense("t2", 386_100, 20, "gov"),
            expense("t3", 1_000, 30, "loan"), // filed on the main category itself
            expense("t4", 5_000, 40, "food"),
            expense("t5", 200_000, 110, "given"), // next period
        ),
        expenses = listOf(
            SharedExpense(
                id = "e1", description = "Shared", totalMinor = 2_000, currency = "INR", date = 50, categoryId = "gov",
                payers = listOf(ExpensePayer("me", 2_000)), shares = listOf(ExpenseShare("me", 1_000), ExpenseShare("x", 1_000)),
            ),
        ),
    )
    private val month = Reports.entries(ledger, 0, 100)

    @Test
    fun splitsAMainCategoryBySubcategoryIncludingItself() {
        val split = Reports.subcategoryTotals(ledger, month, CategoryKind.EXPENSE, "loan", "INR", emptyList())
        assertEquals(listOf("given", "gov", "loan"), split.map { it.category?.id })
        assertEquals(listOf(420_000L, 387_100L, 1_000L), split.map { it.amountMinor }) // gov includes my share of e1
        assertEquals(10_000, split.sumOf { it.percentBp })
    }

    @Test
    fun filtersEntriesBySubcategory() {
        assertEquals(setOf("t1", "t2", "t3", "e1"), Reports.entriesOfCategory(ledger, month, CategoryKind.EXPENSE, "loan").map { it.id }.toSet())
        assertEquals(setOf("t2", "e1"), Reports.entriesOfCategory(ledger, month, CategoryKind.EXPENSE, "loan", "gov").map { it.id }.toSet())
        assertEquals(setOf("t3"), Reports.entriesOfCategory(ledger, month, CategoryKind.EXPENSE, "loan", "loan").map { it.id }.toSet())
    }

    @Test
    fun totalsPerPeriodForTheGraph() {
        val boundaries = listOf(0L, 100L, 200L)
        assertEquals(listOf(808_100L, 200_000L), Reports.categoryPeriodTotals(ledger, CategoryKind.EXPENSE, "loan", null, boundaries, "INR", emptyList()))
        assertEquals(listOf(420_000L, 200_000L), Reports.categoryPeriodTotals(ledger, CategoryKind.EXPENSE, "loan", "given", boundaries, "INR", emptyList()))
    }
}
