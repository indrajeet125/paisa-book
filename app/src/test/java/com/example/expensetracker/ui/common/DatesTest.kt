package com.example.expensetracker.ui.common

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** Budget months that start on another day than the 1st, and weeks that start on Monday. */
class DatesTest {

    private val zone = TimeZone.getDefault()

    @Before
    fun setUp() = TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))

    @After
    fun tearDown() {
        TimeZone.setDefault(zone)
        Dates.monthStartDay = 1
        Dates.firstDayOfWeek = Calendar.SUNDAY
    }

    private fun day(y: Int, m: Int, d: Int, h: Int = 0) =
        Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, 0) }.timeInMillis

    @Test
    fun calendarMonthsAreUnchanged() {
        assertEquals(day(2026, 10, 1), Dates.monthStart(day(2026, 10, 24, 15)))
        assertEquals(day(2026, 11, 1), Dates.addMonths(day(2026, 10, 1), 1))
        assertEquals(31, Dates.daysInMonth(day(2026, 10, 1)))
        assertEquals("Oct 2026", Dates.periodLabel(day(2026, 10, 1)).replace(".", ""))
    }

    @Test
    fun salaryMonthRunsFrom25thTo24th() {
        Dates.monthStartDay = 25
        assertEquals(day(2026, 10, 25), Dates.monthStart(day(2026, 10, 25, 9)))
        assertEquals(day(2026, 9, 25), Dates.monthStart(day(2026, 10, 24, 23)))
        assertEquals(day(2026, 11, 25), Dates.addMonths(day(2026, 10, 25), 1))
        assertEquals(day(2025, 12, 25), Dates.addMonths(day(2026, 1, 25), -1))
        assertEquals(31, Dates.daysInMonth(day(2026, 10, 25)))
        // Any other time still moves like a normal date.
        assertEquals(day(2027, 4, 10, 12), Dates.addMonths(day(2026, 10, 10, 12), 6))
    }

    @Test
    fun day31ShortensInShortMonthsWithoutDrifting() {
        Dates.monthStartDay = 31
        val feb = Dates.addMonths(day(2026, 1, 31), 1)
        assertEquals(day(2026, 2, 28), feb)
        assertEquals(day(2026, 3, 31), Dates.addMonths(feb, 1))
        assertEquals(day(2026, 2, 28), Dates.monthStart(day(2026, 3, 15)))
    }

    @Test
    fun yearAndQuarterFollowTheStartDay() {
        Dates.monthStartDay = 25
        assertEquals(day(2026, 1, 25), Dates.yearStart(day(2026, 10, 30)))
        assertEquals(day(2026, 10, 25), Dates.quarterStart(day(2026, 11, 3)))
    }

    @Test
    fun weeksCanStartOnMonday() {
        val saturday = day(2026, 10, 24, 18)
        assertEquals(day(2026, 10, 18), Dates.weekStart(saturday))
        Dates.firstDayOfWeek = Calendar.MONDAY
        assertEquals(day(2026, 10, 19), Dates.weekStart(saturday))
        assertEquals(5, Dates.weekdayIndex(saturday))
        assertEquals(Calendar.MONDAY, Dates.weekdayOrder().first())
        assertEquals(Calendar.SUNDAY, Dates.weekdayOrder().last())
    }
}
