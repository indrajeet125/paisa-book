package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Person
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InsightsTest {
    private fun t(type: TransactionType, amount: Long, date: Long) =
        Transaction(type = type, amountMinor = amount, currency = "INR", date = date, accountId = "a", categoryId = "c")

    @Test
    fun cashFlowWithRunningNetAndSavingsRate() {
        val ledger = Ledger(
            people = listOf(Person(id = "me", name = "You", isSelf = true)),
            transactions = listOf(
                t(TransactionType.INCOME, 50_000, 5), t(TransactionType.EXPENSE, 30_000, 6),
                t(TransactionType.INCOME, 10_000, 15), t(TransactionType.EXPENSE, 25_000, 16),
                t(TransactionType.EXPENSE, 1_000, 25),
            ),
        )
        val rows = Insights.cashFlow(ledger, listOf(0L, 10L, 20L, 30L), "INR", emptyList())
        assertEquals(listOf(20_000L, -15_000L, -1_000L), rows.map { it.netMinor })
        assertEquals(listOf(20_000L, 5_000L, 4_000L), rows.map { it.cumulativeNetMinor })
        assertEquals(4_000, rows[0].savingsRateBp) // kept 40 %
        assertEquals(-15_000, rows[1].savingsRateBp) // spent 150 % of income
        assertNull(rows[2].savingsRateBp) // no income
    }

    @Test
    fun ratiosAndAveragesRoundHalfUp() {
        assertEquals(3_333, Insights.ratioBp(1, 3))
        assertEquals(6_667, Insights.ratioBp(2, 3))
        assertEquals(-6_667, Insights.ratioBp(-2, 3))
        assertEquals(33_333L, Insights.dailyAverage(100_000, 3))
        assertEquals(2L, Insights.dailyAverage(3, 2)) // 1.5 → 2
        assertEquals(0L, Insights.dailyAverage(500, 0))
    }

    @Test
    fun projectionUsesOneDivision() {
        // 100,000 in 7 days of a 31-day month → 100000 × 31 / 7 = 442,857.14 → 442,857,
        // not the rounded daily average 14,286 × 31 = 442,866.
        assertEquals(442_857L, Insights.projected(100_000, 7, 31))
        assertEquals(100_000L, Insights.projected(100_000, 31, 31))
        assertEquals(0L, Insights.projected(100_000, 0, 31))
    }

    @Test
    fun weekdayAveragesCountOnlyDaysThatBegan() {
        // 14 days starting on a Sunday; each day's total is its index; only the first 10 have begun.
        val bounds = (0..14).map { it.toLong() }
        val totals = (0 until 14).map { it.toLong() * 100 }
        val averages = Insights.weekdayAverages(bounds, totals, now = 9) { day -> (day % 7).toInt() + 1 }
        // Sunday: days 0 and 7 → (0 + 700) / 2 = 350; Wednesday: days 3 only (10 not begun) → 300.
        assertEquals(350L, averages[0])
        assertEquals(300L, averages[3])
        assertEquals(10, Insights.daysStarted(bounds, 9))
    }
}
