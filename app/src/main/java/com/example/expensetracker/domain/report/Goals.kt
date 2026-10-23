package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.GoalContribution
import com.example.expensetracker.domain.model.SavingsGoal
import java.math.BigInteger
import java.util.Calendar

/** Where a savings goal stands: saved so far, what is still needed, and whether the pace is enough. */
data class GoalProgress(
    val goal: SavingsGoal,
    val savedMinor: Long,
    /** Whole months from now until the deadline (at least 1), or null without a deadline. */
    val monthsLeft: Int?,
    /** What a steady plan from the goal's start to its deadline would have saved by now; null without both dates. */
    val plannedMinor: Long? = null,
    /** Average saved per month since the first contribution; null before anything was saved. */
    val averagePerMonthMinor: Long? = null,
) {
    val remainingMinor get() = (goal.targetMinor - savedMinor).coerceAtLeast(0)
    val reached get() = savedMinor >= goal.targetMinor
    /** 0..1 for a progress bar. */
    val fraction: Float get() = if (goal.targetMinor <= 0) 1f else (savedMinor.toDouble() / goal.targetMinor).toFloat().coerceIn(0f, 1f)
    /** Amount to put aside each month to reach the target by the deadline, rounded up to the minor unit. */
    val perMonthMinor: Long? get() = monthsLeft?.takeIf { it > 0 }?.let { months -> ceilDiv(remainingMinor, months.toLong()) }
    val overdue get() = monthsLeft == 0 && !reached
    /** Saved less than the steady plan says by now. */
    val behindPlan get() = !reached && plannedMinor != null && savedMinor < plannedMinor
    /** Months still needed at the average pace so far (rounded up); null when nothing is being saved. */
    val monthsAtCurrentPace: Int?
        get() = if (reached) 0 else averagePerMonthMinor?.takeIf { it > 0 }?.let { ceilDiv(remainingMinor, it).coerceAtMost(Int.MAX_VALUE.toLong()).toInt() }
}

private val TWO: BigInteger = BigInteger.valueOf(2) // BigInteger.TWO needs Android 13

private fun ceilDiv(a: Long, b: Long): Long = Math.floorDiv(a + b - 1, b)

object Goals {
    /** Progress of every goal; [now] decides how many months are left and where the plan should be. */
    fun progress(goals: List<SavingsGoal>, contributions: List<GoalContribution>, now: Long): List<GoalProgress> {
        val byGoal = contributions.groupBy { it.goalId }
        return goals.map { g ->
            val own = byGoal[g.id].orEmpty()
            val saved = own.sumOf { it.amountMinor }
            val firstDate = own.minOfOrNull { it.date }
            GoalProgress(
                goal = g,
                savedMinor = saved,
                monthsLeft = g.deadline?.let { monthsBetween(now, it) },
                plannedMinor = g.deadline?.let { deadline -> planned(g.targetMinor, g.createdAt, deadline, now) },
                averagePerMonthMinor = firstDate?.let { averagePerMonth(saved, it, now) },
            )
        }.sortedWith(compareBy({ it.goal.archived }, { it.reached }, { it.goal.deadline ?: Long.MAX_VALUE }))
    }

    /**
     * [target] × elapsed / total time between [start] and [deadline], rounded half-up and kept
     * within 0..target. Null when the goal has no start time or the deadline is not after it.
     */
    fun planned(target: Long, start: Long, deadline: Long, now: Long): Long? {
        if (start <= 0 || deadline <= start) return null
        val elapsed = (now - start).coerceIn(0, deadline - start)
        val total = BigInteger.valueOf(deadline - start)
        val scaled = BigInteger.valueOf(target) * BigInteger.valueOf(elapsed) * TWO + total // half-up
        return (scaled / (total * TWO)).toLong()
    }

    /** Net saved ÷ calendar months since [firstDate] (the current month counts), rounded half-up; never negative. */
    fun averagePerMonth(savedMinor: Long, firstDate: Long, now: Long): Long {
        if (savedMinor <= 0) return 0
        val months = monthsBetween(firstDate, now).coerceAtLeast(1).toLong()
        return Math.floorDiv(savedMinor * 2 + months, months * 2)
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
