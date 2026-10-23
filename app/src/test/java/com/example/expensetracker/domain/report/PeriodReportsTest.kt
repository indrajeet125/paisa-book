package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.Person
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodReportsTest {
    private fun t(type: TransactionType, amount: Long, date: Long, account: String = "cash") =
        Transaction(type = type, amountMinor = amount, currency = "INR", date = date, accountId = account, categoryId = "c")

    private val ledger = Ledger(
        accounts = listOf(Account(id = "cash", name = "Cash", openingBalanceMinor = 1_000)),
        people = listOf(Person(id = "me", name = "You", isSelf = true)),
        transactions = listOf(
            t(TransactionType.INCOME, 10_000, 5),
            t(TransactionType.EXPENSE, 4_000, 25),
            t(TransactionType.EXPENSE, 500, 35),
            t(TransactionType.EXPENSE, 99_999, 60), // after the period
        ),
    )

    @Test
    fun partMonthsAndBalancesAtTheEnd() {
        // Period 0–50 with month starts at 20 and 40 (and one before the period, which is ignored).
        val r = PeriodReports.build(ledger, 0, 50, listOf(-10, 20, 40, 70), "INR", emptyList(), now = 1_000)
        assertEquals(listOf(0L, 20L, 40L), r.months.map { it.from })
        assertEquals(listOf(10_000L, -4_500L, 0L), r.months.map { it.netMinor })
        assertEquals(5_500L, r.months.last().cumulativeNetMinor)
        assertEquals(5_500L, r.totals.netMinor)
        assertEquals(5_500, r.savingsRateBp) // kept 55 % of income
        assertEquals(6_500L, r.accounts.single().balanceMinor) // opening 1,000 + 5,500; the later expense is not counted
        assertEquals(listOf(5L, 25L, 35L), r.entries.map { it.date }) // oldest first
    }

    @Test
    fun balancesStopAtNowForAPeriodStillRunning() {
        val r = PeriodReports.build(ledger, 0, 100, emptyList(), "INR", emptyList(), now = 30)
        assertEquals(7_000L, r.accounts.single().balanceMinor) // entries at 35 and 60 are still in the future
    }
}
