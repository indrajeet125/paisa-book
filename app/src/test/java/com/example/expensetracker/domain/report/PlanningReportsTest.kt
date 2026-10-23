package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Budget
import com.example.expensetracker.domain.model.BudgetGroup
import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.Person
import com.example.expensetracker.domain.model.ShoppingItem
import com.example.expensetracker.domain.model.ShoppingList
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.model.Worth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Budget groups, shopping list totals and the "worth it" score. */
class PlanningReportsTest {
    private fun expense(amount: Long, category: String, worth: Worth? = null) =
        Transaction(type = TransactionType.EXPENSE, amountMinor = amount, currency = "INR", date = 1, accountId = "a", categoryId = category, worth = worth)

    private val ledger = Ledger(
        categories = listOf(
            Category(id = "rent", name = "Rent", kind = CategoryKind.EXPENSE, budgetGroup = BudgetGroup.OBLIGATIONS),
            Category(id = "fun", name = "Fun", kind = CategoryKind.EXPENSE, budgetGroup = BudgetGroup.FUN),
            Category(id = "movies", name = "Movies", kind = CategoryKind.EXPENSE, parentId = "fun"), // follows its main category
            Category(id = "misc", name = "Misc", kind = CategoryKind.EXPENSE),
        ),
        people = listOf(Person(id = "me", name = "You", isSelf = true)),
        transactions = listOf(
            expense(60_000, "rent", Worth.WORTH_IT),
            expense(20_000, "movies", Worth.REGRET),
            expense(10_000, "fun", Worth.OKAY),
            expense(10_000, "misc"),
        ),
    )
    private val entries = Reports.entries(ledger)

    @Test
    fun spendingPerBudgetGroupAddsUpToAHundredPercent() {
        val totals = BudgetGroups.totals(ledger, entries, "INR", emptyList())
        assertEquals(listOf(BudgetGroup.OBLIGATIONS, BudgetGroup.FUN, null), totals.map { it.group })
        assertEquals(listOf(60_000L, 30_000L, 10_000L), totals.map { it.amountMinor })
        assertEquals(listOf(6_000, 3_000, 1_000), totals.map { it.percentBp })
    }

    @Test
    fun budgetsAreSortedIntoGroupsInFixedOrder() {
        val progress = Budgets.progress(
            ledger, entries,
            listOf(
                Budget(id = "all", categoryId = null, amountMinor = 200_000, currency = "INR"),
                Budget(id = "m", categoryId = "misc", amountMinor = 5_000, currency = "INR"),
                Budget(id = "f", categoryId = "fun", amountMinor = 40_000, currency = "INR"),
                Budget(id = "r", categoryId = "rent", amountMinor = 60_000, currency = "INR"),
            ),
            emptyList(),
        )
        val sections = BudgetGroups.sections(ledger, progress)
        assertEquals(listOf(BudgetGroup.OBLIGATIONS, BudgetGroup.FUN, null), sections.map { it.group })
        assertEquals(listOf("m"), sections.last().budgets.map { it.budget.id }) // overall budget is not in a group
        assertEquals(40_000L, sections[1].limitMinor)
        assertEquals(30_000L, sections[1].spentMinor)
        assertEquals("INR", sections[1].currency)
    }

    @Test
    fun shoppingListTotals() {
        val list = ShoppingList(id = "l", name = "Groceries", budgetMinor = 50_000, currency = "INR")
        val items = listOf(
            ShoppingItem(listId = "l", name = "Rice", quantity = 2, priceMinor = 12_050, done = true),
            ShoppingItem(listId = "l", name = "Oil", quantity = 3, priceMinor = 9_999),
            ShoppingItem(listId = "l", name = "Salt", priceMinor = null),
            ShoppingItem(listId = "other", name = "Pen", priceMinor = 1_000),
        )
        val s = Shopping.summary(list, items)
        assertEquals(3, s.itemCount)
        assertEquals(1, s.doneCount)
        assertEquals(1, s.unpriced)
        assertEquals(24_100L + 29_997L, s.totalMinor)
        assertEquals(24_100L, s.boughtMinor)
        assertEquals(29_997L, s.toBuyMinor)
        assertEquals(50_000L - 54_097L, s.budgetLeftMinor)
        assertTrue(s.overBudget)
        assertFalse(s.allDone)
        assertEquals(listOf("Oil", "Salt", "Rice"), Shopping.ordered(items.take(3)).map { it.name })
    }

    @Test(expected = ArithmeticException::class)
    fun absurdPricesFailInsteadOfWrappingAround() {
        Shopping.lineTotal(ShoppingItem(listId = "l", name = "X", quantity = 1_000, priceMinor = Long.MAX_VALUE / 10))
    }

    @Test
    fun worthScoreIsWeightedByMoney() {
        val w = WorthScores.of(entries, "INR", emptyList())
        assertEquals(60_000L, w.worthItMinor)
        assertEquals(10_000L, w.okayMinor)
        assertEquals(20_000L, w.regretMinor)
        assertEquals(1, w.unrated)
        // (60,000 + 10,000 / 2) / 90,000 = 72.22 % → 7,222 bp.
        assertEquals(7_222, w.scoreBp)
        assertNull(WorthSummary(0, 0, 0, 3).scoreBp)
        assertEquals(5_000, WorthSummary(0, 1, 0, 0).scoreBp) // exactly half
        assertEquals(6_667, WorthSummary(2, 0, 1, 0).scoreBp) // 66.666… % rounds up
    }

    @Test
    fun shoppingDeadlineStatusAndReminders() {
        val list = ShoppingList(id = "l", name = "Diwali", currency = "INR", deadline = 100_000_000)
        val left = Shopping.summary(list, listOf(ShoppingItem(listId = "l", name = "Diya")))
        val bought = Shopping.summary(list, listOf(ShoppingItem(listId = "l", name = "Diya", done = true)))
        assertEquals(DeadlineStatus.ON_TIME, ShoppingDeadlines.status(left, 0))
        assertEquals(DeadlineStatus.DUE_SOON, ShoppingDeadlines.status(left, 100_000_000 - 60_000))
        assertEquals(DeadlineStatus.MISSED, ShoppingDeadlines.status(left, 100_000_001))
        assertEquals(DeadlineStatus.DONE, ShoppingDeadlines.status(bought, 100_000_001))
        assertEquals(DeadlineStatus.NONE, ShoppingDeadlines.status(Shopping.summary(list.copy(deadline = null), emptyList()), 0))
        assertEquals(listOf(100_000_000L - 300_000, 100_000_000L), ShoppingDeadlines.reminderTimes(100_000_000))
        assertTrue(ShoppingDeadlines.needsReminder(left))
        assertFalse(ShoppingDeadlines.needsReminder(bought)) // everything bought: no reminder
    }
}
