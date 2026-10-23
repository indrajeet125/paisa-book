package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.GoalContribution
import com.example.expensetracker.domain.model.SavingsGoal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class GoalsTest {
    private fun date(year: Int, month: Int, day: Int) =
        Calendar.getInstance().apply { clear(); set(year, month - 1, day) }.timeInMillis

    private val now = date(2026, 10, 23)

    @Test
    fun savedIsDepositsMinusWithdrawals() {
        val goal = SavingsGoal(id = "bike", name = "Bike", targetMinor = 8_000_000, currency = "INR")
        val p = Goals.progress(
            listOf(goal),
            listOf(
                GoalContribution(goalId = "bike", amountMinor = 3_000_000, date = 1),
                GoalContribution(goalId = "bike", amountMinor = -500_000, date = 2),
                GoalContribution(goalId = "other", amountMinor = 999, date = 3),
            ),
            now,
        ).single()
        assertEquals(2_500_000L, p.savedMinor)
        assertEquals(5_500_000L, p.remainingMinor)
        assertEquals(0.3125f, p.fraction, 0.0001f)
        assertNull(p.perMonthMinor) // no deadline
        assertFalse(p.reached)
    }

    @Test
    fun perMonthIsRoundedUpOverTheMonthsLeft() {
        val goal = SavingsGoal(id = "trip", name = "Trip", targetMinor = 100_000, currency = "INR", deadline = date(2026, 12, 31))
        val p = Goals.progress(listOf(goal), emptyList(), now).single()
        assertEquals(3, p.monthsLeft) // Oct, Nov, Dec
        assertEquals(33_334L, p.perMonthMinor) // 100000 / 3 rounded up, never short
    }

    @Test
    fun pastDeadlineIsOverdueUnlessReached() {
        val late = SavingsGoal(id = "a", name = "A", targetMinor = 1_000, currency = "INR", deadline = date(2026, 9, 1))
        val done = late.copy(id = "b")
        val list = Goals.progress(listOf(late, done), listOf(GoalContribution(goalId = "b", amountMinor = 1_000, date = 1)), now)
        assertTrue(list.single { it.goal.id == "a" }.overdue)
        assertFalse(list.single { it.goal.id == "b" }.overdue)
        assertEquals("a", list.first().goal.id) // goals still to reach come first
    }

    @Test
    fun deadlineLaterThisMonthLeavesOneMonth() {
        assertEquals(1, Goals.monthsBetween(now, date(2026, 10, 30)))
        assertEquals(0, Goals.monthsBetween(now, date(2026, 10, 1)))
    }
}
