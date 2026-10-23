package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Settlement
import org.junit.Assert.assertEquals
import org.junit.Test

class LoansTest {
    private val day = 24L * 60 * 60 * 1000

    @Test
    fun simpleYearlyInterestByWholeDays() {
        // ₹10,000 at 12 % for 365 days = ₹1,200.
        assertEquals(120_000L, Loans.interest(1_000_000, 1200, 0, 365 * day))
        // 30 days: 1,000,000 × 1200 × 30 / 3,650,000 = 9863.01… → 9863 paise.
        assertEquals(9_863L, Loans.interest(1_000_000, 1200, 0, 30 * day + day / 2)) // part days do not count
        assertEquals(0L, Loans.interest(1_000_000, 0, 0, 365 * day))
        assertEquals(0L, Loans.interest(1_000_000, 1200, 10 * day, 5 * day))
    }

    @Test
    fun statusAgainstTheDueDate() {
        assertEquals(LoanStatus.NO_DUE_DATE, Loans.status(null, 0))
        assertEquals(LoanStatus.ON_TIME, Loans.status(30 * day, 0))
        assertEquals(LoanStatus.DUE_SOON, Loans.status(7 * day, 0))
        assertEquals(LoanStatus.OVERDUE, Loans.status(1 * day, 2 * day))
    }

    @Test
    fun loansWithAFriendOnlyAndOverdueFirst() {
        val list = listOf(
            Settlement(id = "lent", fromPersonId = "me", toPersonId = "rahul", amountMinor = 500_000, currency = "INR", date = 0, isLoan = true, dueAt = 100 * day),
            Settlement(id = "late", fromPersonId = "rahul", toPersonId = "me", amountMinor = 100_000, currency = "INR", date = 0, isLoan = true, dueAt = 5 * day, interestBp = 1000),
            Settlement(id = "repay", fromPersonId = "rahul", toPersonId = "me", amountMinor = 100_000, currency = "INR", date = 0),
            Settlement(id = "other", fromPersonId = "me", toPersonId = "amit", amountMinor = 1, currency = "INR", date = 0, isLoan = true),
        )
        val loans = Loans.withPerson(list, "me", "rahul", now = 10 * day)
        assertEquals(listOf("late", "lent"), loans.map { it.loan.id })
        assertEquals(false, loans[0].lent) // borrowed from Rahul
        assertEquals(LoanStatus.OVERDUE, loans[0].status)
        assertEquals(274L, loans[0].interestMinor) // 100000 × 1000 × 10 / 3,650,000 = 273.97
        assertEquals(100_274L, loans[0].totalDueMinor)
    }
}
