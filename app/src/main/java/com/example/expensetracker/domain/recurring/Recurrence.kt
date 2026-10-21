package com.example.expensetracker.domain.recurring

import com.example.expensetracker.domain.model.Frequency
import com.example.expensetracker.domain.model.RecurringRule
import java.util.Calendar
import java.util.TimeZone

object Recurrence {

    /** Safety cap so a rule left alone for years cannot create an unbounded burst at once. */
    const val MAX_CATCH_UP = 366

    /** Time of occurrence number [n] (0 = [startAt]) in the device's time zone. */
    fun occurrence(
        startAt: Long,
        frequency: Frequency,
        interval: Int,
        n: Int,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Long {
        require(interval >= 1) { "Interval must be at least 1" }
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = startAt }
        val steps = interval * n
        when (frequency) {
            Frequency.DAILY -> cal.add(Calendar.DAY_OF_MONTH, steps)
            Frequency.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, steps)
            // Calendar clamps to the last day of shorter months (Jan 31 → Feb 28 → Mar 31).
            Frequency.MONTHLY -> cal.add(Calendar.MONTH, steps)
            Frequency.YEARLY -> cal.add(Calendar.YEAR, steps)
        }
        return cal.timeInMillis
    }

    /** Occurrence times that are due at [now] and not generated yet, oldest first. */
    fun due(rule: RecurringRule, now: Long, timeZone: TimeZone = TimeZone.getDefault()): List<Long> {
        if (!rule.active) return emptyList()
        val result = mutableListOf<Long>()
        var n = rule.generatedCount
        while (result.size < MAX_CATCH_UP) {
            val at = occurrence(rule.startAt, rule.frequency, rule.interval, n, timeZone)
            if (at > now || (rule.endAt != null && at > rule.endAt)) break
            result += at
            n++
        }
        return result
    }

    fun next(rule: RecurringRule, timeZone: TimeZone = TimeZone.getDefault()): Long? {
        if (!rule.active) return null
        val at = occurrence(rule.startAt, rule.frequency, rule.interval, rule.generatedCount, timeZone)
        return if (rule.endAt != null && at > rule.endAt) null else at
    }
}
