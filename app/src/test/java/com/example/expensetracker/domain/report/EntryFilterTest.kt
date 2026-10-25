package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.ExpensePayer
import com.example.expensetracker.domain.model.ExpenseShare
import com.example.expensetracker.domain.model.Person
import com.example.expensetracker.domain.model.Settlement
import com.example.expensetracker.domain.model.SharedExpense
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryFilterTest {
    private val ledger = Ledger(
        categories = listOf(
            Category(id = "food", name = "Food", kind = CategoryKind.EXPENSE),
            Category(id = "milk", name = "Milk", kind = CategoryKind.EXPENSE, parentId = "food"),
            Category(id = "travel", name = "Travel", kind = CategoryKind.EXPENSE),
            Category(id = "salary", name = "Salary", kind = CategoryKind.INCOME),
        ),
        people = listOf(Person(id = "me", name = "You", isSelf = true)),
        transactions = listOf(
            Transaction(id = "milk", type = TransactionType.EXPENSE, amountMinor = 3000, currency = "INR", date = 1, accountId = "cash", categoryId = "milk", note = "Milk ", tags = listOf("home", "trip")),
            Transaction(id = "bus", type = TransactionType.EXPENSE, amountMinor = 5000, currency = "INR", date = 2, accountId = "card", categoryId = "travel", note = "bus", tags = listOf("trip")),
            Transaction(id = "bus2", type = TransactionType.EXPENSE, amountMinor = 1000, currency = "INR", date = 3, accountId = "cash", categoryId = "travel", note = "Bus"),
            Transaction(id = "pay", type = TransactionType.INCOME, amountMinor = 100000, currency = "INR", date = 4, accountId = "bank", categoryId = "salary"),
            Transaction(id = "move", type = TransactionType.TRANSFER, amountMinor = 2000, currency = "INR", date = 5, accountId = "bank", toAccountId = "cash"),
        ),
        expenses = listOf(
            SharedExpense(
                id = "dinner", description = "Dinner", totalMinor = 10000, currency = "INR", date = 6, categoryId = "food",
                payers = listOf(ExpensePayer("me", 10000, accountId = "card")),
                shares = listOf(ExpenseShare("me", 5000), ExpenseShare("rahul", 5000)),
            )
        ),
        settlements = listOf(
            Settlement(id = "repay", fromPersonId = "rahul", toPersonId = "me", amountMinor = 5000, currency = "INR", date = 7, accountId = "cash"),
        ),
    )
    private val all = Reports.entries(ledger)

    private fun ids(filter: EntryFilter) = all.filteredBy(ledger, filter).map { it.id }.toSet()

    @Test
    fun emptyFilterShowsEverything() {
        assertFalse(EntryFilter().isActive)
        assertEquals(all.map { it.id }.toSet(), ids(EntryFilter()))
    }

    @Test
    fun accountFilterMatchesSourceTransferTargetSharedPayerAndRepayment() {
        assertEquals(setOf("milk", "bus2", "move", "repay"), ids(EntryFilter(accountIds = setOf("cash"))))
        assertEquals(setOf("bus", "dinner"), ids(EntryFilter(accountIds = setOf("card"))))
    }

    @Test
    fun categoryFilterUsesMainCategoryAndSkipsTransfersAndRepayments() {
        assertEquals(setOf("milk", "dinner"), ids(EntryFilter(categoryIds = setOf("food"))))
        assertEquals(setOf("pay"), ids(EntryFilter(categoryIds = setOf("salary"))))
    }

    @Test
    fun amountRangeIncludesBothEndsAndUsesYourShareOfABill() {
        val filter = EntryFilter(minMinor = 2000, maxMinor = 5000)
        assertTrue(filter.isActive)
        assertEquals(1, filter.selectedCount)
        assertEquals(setOf("milk", "bus", "move", "dinner", "repay"), ids(filter))
        assertEquals(setOf("pay"), ids(EntryFilter(minMinor = 50000)))
        assertEquals(setOf("bus2"), ids(EntryFilter(maxMinor = 1000)))
    }

    @Test
    fun tagFilterMatchesAnyTagOfPersonalEntries() {
        assertEquals(setOf("milk", "bus"), ids(EntryFilter(tags = setOf("trip"))))
        assertEquals(setOf("milk"), ids(EntryFilter(tags = setOf("home", "nothing"))))
    }

    @Test
    fun bothDimensionsMustMatch() {
        val filter = EntryFilter(accountIds = setOf("cash"), categoryIds = setOf("travel"))
        assertTrue(filter.isActive)
        assertEquals(2, filter.selectedCount)
        assertEquals(setOf("bus2"), ids(filter))
    }

    @Test
    fun noteTotalsMergeCaseAndSpacesAndAddUpTo100Percent() {
        val notes = Reports.noteTotals(all, CategoryKind.EXPENSE, "INR", emptyList())
        // Entries are newest first, so the newest spelling ("Bus") labels the merged row.
        assertEquals(listOf("Bus", "Dinner", "Milk"), notes.map { it.note })
        assertEquals(listOf(6000L, 5000L, 3000L), notes.map { it.amountMinor })
        assertEquals(10_000, notes.sumOf { it.percentBp })
        assertEquals(listOf(""), Reports.noteTotals(all, CategoryKind.INCOME, "INR", emptyList()).map { it.note })
    }
}
