package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.money.ExchangeRate
import java.math.BigDecimal
import java.math.RoundingMode

/** One period of the cash-flow table. */
data class CashFlowRow(
    val from: Long,
    val incomeMinor: Long,
    val expenseMinor: Long,
    /** Net of this and all earlier rows in the table. */
    val cumulativeNetMinor: Long,
) {
    val netMinor get() = incomeMinor - expenseMinor
    /** Share of income kept (net ÷ income) in basis points, rounded half-up; null without income. Negative when overspent. */
    val savingsRateBp: Int? get() = Insights.ratioBp(netMinor, incomeMinor)
}

/**
 * Figures for the Trends page. As in [Trends], the caller passes period [boundaries] (n + 1
 * values for n periods) so the calendar stays in the UI. All division is exact decimal
 * arithmetic, rounded half-up once at the end.
 */
object Insights {

    fun cashFlow(ledger: Ledger, boundaries: List<Long>, currency: String, rates: List<ExchangeRate>): List<CashFlowRow> {
        var running = 0L
        return Trends.periodTotals(ledger, boundaries, currency, rates).mapIndexed { i, t ->
            running += t.netMinor
            CashFlowRow(boundaries[i], t.incomeMinor, t.expenseMinor, running)
        }
    }

    /** [part] ÷ [whole] in basis points, half-up (away from zero); null when [whole] is 0. */
    fun ratioBp(part: Long, whole: Long): Int? {
        if (whole == 0L) return null
        return BigDecimal.valueOf(part).multiply(BigDecimal.valueOf(10_000))
            .divide(BigDecimal.valueOf(whole), 0, RoundingMode.HALF_UP).toInt()
    }

    /** [totalMinor] ÷ [days], half-up; 0 for no days. */
    fun dailyAverage(totalMinor: Long, days: Int): Long =
        if (days <= 0) 0 else BigDecimal.valueOf(totalMinor).divide(BigDecimal.valueOf(days.toLong()), 0, RoundingMode.HALF_UP).toLong()

    /**
     * Where spending ends up if it goes on at the same daily rate: total × [daysInPeriod] ÷
     * [daysElapsed], computed in one step so the daily average's rounding is not multiplied.
     */
    fun projected(totalMinor: Long, daysElapsed: Int, daysInPeriod: Int): Long {
        if (daysElapsed <= 0) return 0
        if (daysElapsed >= daysInPeriod) return totalMinor
        return BigDecimal.valueOf(totalMinor).multiply(BigDecimal.valueOf(daysInPeriod.toLong()))
            .divide(BigDecimal.valueOf(daysElapsed.toLong()), 0, RoundingMode.HALF_UP).toLong()
    }

    /** How many of the days that start at [dayBounds] (n + 1 values) have begun by [now]. */
    fun daysStarted(dayBounds: List<Long>, now: Long): Int = dayBounds.dropLast(1).count { it <= now }

    /**
     * Average spending per weekday (index 0 = Sunday … 6 = Saturday) over the days that have
     * begun: each weekday's total ÷ how many times that weekday occurred. [weekdayOf] gives
     * 1 (Sunday) … 7 (Saturday) for a day's start, as java.util.Calendar does.
     */
    fun weekdayAverages(dayBounds: List<Long>, dayTotals: List<Long>, now: Long, weekdayOf: (Long) -> Int): List<Long> {
        require(dayTotals.size == dayBounds.size - 1) { "One total per day" }
        val sums = LongArray(7)
        val counts = IntArray(7)
        dayTotals.forEachIndexed { i, total ->
            if (dayBounds[i] > now) return@forEachIndexed
            val w = weekdayOf(dayBounds[i]) - 1
            sums[w] += total
            counts[w]++
        }
        return (0 until 7).map { dailyAverage(sums[it], counts[it]) }
    }
}
