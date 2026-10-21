package com.example.expensetracker.domain.recurring

import com.example.expensetracker.domain.model.Frequency
import com.example.expensetracker.domain.model.RecurringRule
import com.example.expensetracker.domain.model.RecurringTemplate
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RecurrenceTest {
    private val utc = TimeZone.getTimeZone("UTC")

    private fun at(y: Int, m: Int, d: Int): Long = Calendar.getInstance(utc).apply {
        clear()
        set(y, m - 1, d, 9, 0)
    }.timeInMillis

    private fun rule(start: Long, frequency: Frequency, generated: Int = 0, end: Long? = null, active: Boolean = true) = RecurringRule(
        template = RecurringTemplate.OfTransaction(
            Transaction(type = TransactionType.EXPENSE, amountMinor = 100, currency = "INR", date = start, accountId = "a")
        ),
        frequency = frequency, startAt = start, endAt = end, generatedCount = generated, active = active,
    )

    @Test
    fun monthlyOn31stClampsWithoutDrifting() {
        val start = at(2026, 1, 31)
        val dates = (0..3).map { Recurrence.occurrence(start, Frequency.MONTHLY, 1, it, utc) }
        assertEquals(listOf(at(2026, 1, 31), at(2026, 2, 28), at(2026, 3, 31), at(2026, 4, 30)), dates)
    }

    @Test
    fun dueReturnsOnlyMissingOccurrencesUpToNow() {
        val r = rule(at(2026, 10, 1), Frequency.WEEKLY, generated = 1)
        assertEquals(listOf(at(2026, 10, 8), at(2026, 10, 15)), Recurrence.due(r, at(2026, 10, 20), utc))
    }

    @Test
    fun respectsEndDatePauseAndCap() {
        val start = at(2026, 1, 1)
        assertEquals(3, Recurrence.due(rule(start, Frequency.DAILY, end = at(2026, 1, 3)), at(2026, 2, 1), utc).size)
        assertTrue(Recurrence.due(rule(start, Frequency.DAILY, active = false), at(2026, 2, 1), utc).isEmpty())
        assertEquals(Recurrence.MAX_CATCH_UP, Recurrence.due(rule(at(2000, 1, 1), Frequency.DAILY), at(2026, 1, 1), utc).size)
        assertNull(Recurrence.next(rule(start, Frequency.DAILY, generated = 3, end = at(2026, 1, 3)), utc))
    }

    @Test
    fun yearlyAndInterval() {
        val start = at(2024, 2, 29)
        assertEquals(at(2025, 2, 28), Recurrence.occurrence(start, Frequency.YEARLY, 1, 1, utc))
        assertEquals(at(2024, 3, 14), Recurrence.occurrence(start, Frequency.WEEKLY, 2, 1, utc))
    }
}
