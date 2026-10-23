package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.GoalContribution
import com.example.expensetracker.domain.model.SavingsGoal
import java.util.Calendar

/** Where a savings goal stands: saved so far and what is still needed. */
data class GoalProgress(
    val goal: SavingsGoal,
    val savedMinor: Long,
    /** Whole months from now until the deadline (at least 1), or null without a deadline. */
    val monthsLeft: Int?,
) {
    val remainingMinor get() = (goal.targetMinor - savedMinor).coerceAtLeast(0)
    val reached get() = savedMinor >= goal.targetMinor
    /** 0..1 for a progress bar. */
    val fraction: Float get() = (savedMinor.toFloat() / goal.targetMinor).coerceIn(0f, 1f)
    /** Amount to put aside each month to reach the target by the deadline, rounded up to the minor unit. */
    val perMonthMinor: Long? get() = monthsLeft?.let { months -> (remainingMinor + months - 1) / months }
    val overdue get() = monthsLeft == 0 && !reached
}

object Goals {
    /** Progress of every goal; [now] decides how many months are left before each deadline. */
    fun progress(goals: List<SavingsGoal>, contributions: List<GoalContribution>, now: Long): List<GoalProgress> {
        val saved = contributions.groupBy { it.goalId }.mapValues { (_, list) -> list.sumOf { it.amountMinor } }
        return goals.map { g -> GoalProgress(g, saved[g.id] ?: 0L, g.deadline?.let { monthsBetween(now, it) }) }
            .sortedWith(compareBy({ it.goal.archived }, { it.reached }, { it.goal.deadline ?: Long.MAX_VALUE }))
    }

    /**
     * Calendar months from [from] to [to], counting the current month: 0 when [to] is already
     * past, otherwise at least 1 (a deadline later this month still leaves this month).
     */
    fun monthsBetween(from: Long, to: Long): Int {
        if (to < from) return 0
        val a = Calendar.getInstance().apply { timeInMillis = from }
        val b = Calendar.getInstance().apply { timeInMillis = to }
        val months = (b.get(Calendar.YEAR) - a.get(Calendar.YEAR)) * 12 + (b.get(Calendar.MONTH) - a.get(Calendar.MONTH))
        return (months + 1).coerceAtLeast(1)
    }
}
