package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.ExpensePayer
import com.example.expensetracker.domain.model.ExpenseShare
import com.example.expensetracker.domain.model.Person
import com.example.expensetracker.domain.model.SharedExpense
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Test

class TrendsTest {

    private val ledger = Ledger(
        accounts = listOf(
            Account(id = "cash", name = "Cash", openingBalanceMinor = 100000),
            Account(id = "hidden", name = "Hidden", openingBalanceMinor = 999999, includeInTotals = false),
        ),
        people = listOf(Person(id = "me", name = "You", isSelf = true)),
        transactions = listOf(
            Transaction(type = TransactionType.INCOME, amountMinor = 50000, currency = "INR", date = 5, accountId = "cash"),
            Transaction(type = TransactionType.EXPENSE, amountMinor = 2000, currency = "INR", date = 15, accountId = "cash"),
            Transaction(type = TransactionType.EXPENSE, amountMinor = 3000, currency = "INR", date = 25, accountId = "cash"),
        ),
        expenses = listOf(
            SharedExpense(
                description = "Dinner", totalMinor = 10000, currency = "INR", date = 16,
                payers = listOf(ExpensePayer("me", 10000, accountId = "cash")),
                shares = listOf(ExpenseShare("me", 5000), ExpenseShare("rahul", 5000)),
            )
        ),
    )

    @Test
    fun periodTotalsSplitIncomeAndSpendingByPeriod() {
        val totals = Trends.periodTotals(ledger, listOf(0, 10, 20, 30), "INR", emptyList())
        assertEquals(listOf(50000L, 0L, 0L), totals.map { it.incomeMinor })
        // Shared dinner counts only my share (5000) as spending.
        assertEquals(listOf(0L, 7000L, 3000L), totals.map { it.expenseMinor })
    }

    @Test
    fun cumulativeSpendingIsRunningTotal() {
        assertEquals(listOf(0L, 7000L, 10000L), Trends.cumulativeSpending(ledger, listOf(0, 10, 20, 30), "INR", emptyList()))
    }

    @Test
    fun balanceAtUsesOnlyEarlierEntriesAndIncludedAccounts() {
        assertEquals(100000L, Trends.balanceAt(ledger, 0, "INR", emptyList()))
        assertEquals(150000L, Trends.balanceAt(ledger, 10, "INR", emptyList()))
        // The dinner paid from cash takes the full 100.00 off the account.
        assertEquals(138000L, Trends.balanceAt(ledger, 20, "INR", emptyList()))
        assertEquals(135000L, Trends.balanceAt(ledger, 30, "INR", emptyList()))
    }

    @Test
    fun compactMoneyLabels() {
        assertEquals("₹ 950", Money.compact(95000, "INR"))
        assertEquals("₹ 12.5k", Money.compact(1250000, "INR"))
        assertEquals("₹ 3.2L", Money.compact(32000000, "INR"))
        assertEquals("₹ 1.1Cr", Money.compact(1100000000, "INR"))
        assertEquals("-$ 2M", Money.compact(-200000000, "USD"))
        assertEquals("12k", Money.compact(1200000, "USD", withSymbol = false))
    }
}
