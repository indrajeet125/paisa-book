package com.example.expensetracker.ui.common

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Local-time calendar helpers (java.time needs API 26; minSdk is 24).
 *
 * A "month" is a budget month that starts on [monthStartDay] (1 = calendar months; 25 = from the
 * 25th to the 24th, for a salary that comes on the 25th). A day past the end of a short month
 * starts on that month's last day (31 → 28 Feb). Weeks start on [firstDayOfWeek].
 */
object Dates {

    /** Day of the month a period starts on, 1–31. Set from the app settings. */
    @Volatile var monthStartDay: Int = 1

    /** [Calendar.SUNDAY] or [Calendar.MONDAY]. Set from the app settings. */
    @Volatile var firstDayOfWeek: Int = Calendar.SUNDAY

    private fun cal(millis: Long) = Calendar.getInstance().apply { timeInMillis = millis }

    /** The start day inside [c]'s calendar month, shortened for short months. */
    private fun startDayIn(c: Calendar) = minOf(monthStartDay, c.getActualMaximum(Calendar.DAY_OF_MONTH))

    /** Start (midnight) of the budget month containing [millis]. */
    fun monthStart(millis: Long): Long {
        val c = cal(dayStart(millis))
        if (c.get(Calendar.DAY_OF_MONTH) < startDayIn(c)) {
            c.set(Calendar.DAY_OF_MONTH, 1)
            c.add(Calendar.MONTH, -1)
        }
        c.set(Calendar.DAY_OF_MONTH, startDayIn(c))
        return c.timeInMillis
    }

    /**
     * [millis] moved by [months]. A budget-month start stays a budget-month start (25 Jan → 25 Feb;
     * with day 31: 31 Jan → 28 Feb → 31 Mar); any other time moves like a calendar date.
     */
    fun addMonths(millis: Long, months: Int): Long {
        val c = cal(millis)
        if (monthStart(millis) != millis) return c.apply { add(Calendar.MONTH, months) }.timeInMillis
        c.set(Calendar.DAY_OF_MONTH, 1)
        c.add(Calendar.MONTH, months)
        c.set(Calendar.DAY_OF_MONTH, startDayIn(c))
        return c.timeInMillis
    }

    fun addDays(millis: Long, days: Int): Long = cal(millis).apply { add(Calendar.DAY_OF_MONTH, days) }.timeInMillis

    /** Start of the budget year: the budget month labelled January of that year. */
    fun yearStart(millis: Long): Long = monthStart(millis).let { addMonths(it, -cal(it).get(Calendar.MONTH)) }

    fun addYears(yearStart: Long, years: Int): Long = addMonths(yearStart, 12 * years)

    fun dayStart(millis: Long): Long = cal(millis).apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun dayOfMonth(millis: Long) = cal(millis).get(Calendar.DAY_OF_MONTH)

    /** Number of days in the budget month starting at [monthStart]. */
    fun daysInMonth(monthStart: Long): Int {
        val end = addMonths(monthStart, 1)
        var days = 0
        var day = monthStart
        while (day < end) { days++; day = addDays(day, 1) }
        return days
    }

    /** Whole days from [from] to the day of [to] (0 on the same day), counted on the calendar. */
    fun daysBetween(from: Long, to: Long): Int {
        val end = dayStart(to)
        var days = 0
        var day = dayStart(from)
        while (day < end) { days++; day = addDays(day, 1) }
        return days
    }

    /** 1 = Sunday … 7 = Saturday. */
    fun dayOfWeek(millis: Long) = cal(millis).get(Calendar.DAY_OF_WEEK)

    /** 0 for the first day of the week ([firstDayOfWeek]) … 6 for the last. */
    fun weekdayIndex(millis: Long) = (dayOfWeek(millis) - firstDayOfWeek + 7) % 7

    /** The seven [Calendar] weekday numbers in display order, starting with [firstDayOfWeek]. */
    fun weekdayOrder(): List<Int> = (0 until 7).map { (firstDayOfWeek - 1 + it) % 7 + 1 }

    /** "Oct 2026" for calendar months, "25 Oct – 24 Nov" when months start on another day. */
    fun periodLabel(monthStart: Long): String =
        if (monthStartDay == 1) format(monthStart, "MMM yyyy")
        else format(monthStart, "d MMM") + " – " + format(addDays(addMonths(monthStart, 1), -1), "d MMM")

    fun hourOfDay(millis: Long) = cal(millis).get(Calendar.HOUR_OF_DAY)
    fun minute(millis: Long) = cal(millis).get(Calendar.MINUTE)

    /** [millis] with its time of day replaced; the date stays the same. */
    fun withTime(millis: Long, hour: Int, minute: Int): Long = cal(millis).apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Start of the quarter (Jan, Apr, Jul or Oct budget month) containing [millis]. */
    fun quarterStart(millis: Long): Long = monthStart(millis).let { addMonths(it, -(cal(it).get(Calendar.MONTH) % 3)) }

    /** Start of the half year (Jan or Jul budget month) containing [millis]. */
    fun halfYearStart(millis: Long): Long = monthStart(millis).let { addMonths(it, -(cal(it).get(Calendar.MONTH) % 6)) }

    /** Start of the week containing [millis] (same weeks as the calendar grid). */
    fun weekStart(millis: Long): Long = addDays(dayStart(millis), -weekdayIndex(millis))

    fun format(millis: Long, pattern: String): String = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))

    /** The date picker works in UTC midnights; convert a local time to that form. */
    fun toPickerMillis(localMillis: Long): Long {
        val local = cal(localMillis)
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    /** Applies the date picked in the UTC-based picker to [localMillis], keeping its time of day. */
    fun withPickedDate(localMillis: Long, pickerMillis: Long): Long {
        val picked = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = pickerMillis }
        return cal(localMillis).apply {
            set(picked.get(Calendar.YEAR), picked.get(Calendar.MONTH), picked.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }
}
