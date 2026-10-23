package com.example.expensetracker.ui.common

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Local-time calendar helpers (java.time needs API 26; minSdk is 24). */
object Dates {

    private fun cal(millis: Long) = Calendar.getInstance().apply { timeInMillis = millis }

    fun monthStart(millis: Long): Long = cal(millis).apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun addMonths(monthStart: Long, months: Int): Long =
        cal(monthStart).apply { add(Calendar.MONTH, months) }.timeInMillis

    fun addDays(millis: Long, days: Int): Long = cal(millis).apply { add(Calendar.DAY_OF_MONTH, days) }.timeInMillis

    fun yearStart(millis: Long): Long = cal(monthStart(millis)).apply { set(Calendar.MONTH, Calendar.JANUARY) }.timeInMillis

    fun addYears(yearStart: Long, years: Int): Long = cal(yearStart).apply { add(Calendar.YEAR, years) }.timeInMillis

    fun dayStart(millis: Long): Long = cal(millis).apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun dayOfMonth(millis: Long) = cal(millis).get(Calendar.DAY_OF_MONTH)
    fun daysInMonth(monthStart: Long) = cal(monthStart).getActualMaximum(Calendar.DAY_OF_MONTH)

    /** 1 = Sunday … 7 = Saturday. */
    fun dayOfWeek(millis: Long) = cal(millis).get(Calendar.DAY_OF_WEEK)

    fun hourOfDay(millis: Long) = cal(millis).get(Calendar.HOUR_OF_DAY)
    fun minute(millis: Long) = cal(millis).get(Calendar.MINUTE)

    /** [millis] with its time of day replaced; the date stays the same. */
    fun withTime(millis: Long, hour: Int, minute: Int): Long = cal(millis).apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Start of the calendar quarter (Jan, Apr, Jul or Oct) containing [millis]. */
    fun quarterStart(millis: Long): Long = addMonths(monthStart(millis), -(cal(millis).get(Calendar.MONTH) % 3))

    /** Start of the half year (1 Jan or 1 Jul) containing [millis]. */
    fun halfYearStart(millis: Long): Long = addMonths(monthStart(millis), -(cal(millis).get(Calendar.MONTH) % 6))

    /** Start of the Sunday-to-Saturday week containing [millis] (same weeks as the calendar grid). */
    fun weekStart(millis: Long): Long = addDays(dayStart(millis), 1 - dayOfWeek(millis))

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
