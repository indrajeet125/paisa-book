package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Settlement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LoansTest {
    private val day = 24L * 60 * 60 * 1000

    private fun loan(id: String, from: String, to: String, amount: Long, date: Long, bp: Int = 0, due: Long? = null) =
        Settlement(id = id, fromPersonId = from, toPersonId = to, amountMinor = amount, currency = "INR", date = date, isLoan = true, interestBp = bp, dueAt = due)

    private fun payment(id: String, from: String, to: String, amount: Long, date: Long) =
        Settlement(id = id, fromPersonId = from, toPersonId = to, amountMinor = amount, currency = "INR", date = date)

    @Test
    fun simpleYearlyInterest() {
        // ₹10,000 at 12 % for 365 days = ₹1,200.
        assertEquals(120_000L, Loans.interest(1_000_000, 1200, 0, 365 * day))
        // 30.5 days: 1,000,000 × 1200 × 30.5 / 3,650,000 = 10,027.39… → 10,027 paise.
        assertEquals(10_027L, Loans.interest(1_000_000, 1200, 0, 30 * day + day / 2))
        assertEquals(0L, Loans.interest(1_000_000, 0, 0, 365 * day))
        assertEquals(0L, Loans.interest(1_000_000, 1200, 10 * day, 5 * day))
        // Large amounts do not overflow: ₹1 crore at 100 % for 10 years.
        assertEquals(10_000_000_000L, Loans.interest(1_000_000_000, 10_000, 0, 3650 * day))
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
            loan("lent", "me", "rahul", 500_000, 0, due = 100 * day),
            loan("late", "rahul", "me", 100_000, 0, bp = 1000, due = 5 * day),
            loan("other", "me", "amit", 1, 0),
        )
        val loans = Loans.withPerson(list, "me", "rahul", now = 10 * day)
        assertEquals(listOf("late", "lent"), loans.map { it.loan.id })
        assertEquals(false, loans[0].lent) // borrowed from Rahul
        assertEquals(LoanStatus.OVERDUE, loans[0].status)
        assertEquals(274L, loans[0].interestMinor) // 100000 × 1000 × 10 / 3,650,000 = 273.97
        assertEquals(100_274L, loans[0].totalDueMinor)
    }

    @Test
    fun repaymentPaysInterestFirstThenPrincipal() {
        val list = listOf(
            loan("l", "me", "rahul", 100_000, 0, bp = 1200),
            payment("p", "rahul", "me", 50_000, 100 * day),
        )
        val info = Loans.withPerson(list, "me", "rahul", now = 200 * day).single()
        // Day 100: interest 100000 × 1200 × 100 / 3,650,000 = 3,287.67 → 3,288 paid first, then 46,712 of principal.
        assertEquals(3_288L, info.interestPaidMinor)
        assertEquals(46_712L, info.repaidMinor)
        assertEquals(53_288L, info.outstandingMinor)
        // Day 100–200 on what is left: 53288 × 1200 × 100 / 3,650,000 = 1,751.93 → 1,752.
        assertEquals(1_752L, info.interestDueMinor)
        assertEquals(55_040L, info.totalDueMinor)
    }

    @Test
    fun repaymentsGoToTheOldestLoanFirst() {
        val list = listOf(
            loan("a", "me", "rahul", 1_000, 0),
            loan("b", "me", "rahul", 2_000, 10 * day),
            payment("early", "rahul", "me", 300, 5 * day), // only loan a exists yet
            payment("p", "rahul", "me", 1_500, 20 * day),
            payment("group", "rahul", "me", 999, 20 * day).copy(groupId = "trip"), // group settle-ups do not count
            payment("mine", "me", "rahul", 999, 20 * day), // wrong direction
        )
        val loans = Loans.withPerson(list, "me", "rahul", now = 30 * day).associateBy { it.loan.id }
        assertEquals(LoanStatus.REPAID, loans.getValue("a").status)
        assertEquals(0L, loans.getValue("a").outstandingMinor)
        assertEquals(1_200L, loans.getValue("b").outstandingMinor) // 300 + 1500 − 1000 went to b
        assertEquals(listOf("b", "a"), Loans.withPerson(list, "me", "rahul", 30 * day).map { it.loan.id }) // repaid last
    }

    @Test
    fun parsesRatesExactly() {
        assertEquals(1250, Loans.parseRateBp("12.5"))
        assertEquals(1250, Loans.parseRateBp("12,50 %"))
        assertEquals(75, Loans.parseRateBp(".75"))
        assertEquals(2400, Loans.parseRateBp("2", perMonth = true)) // 2 % a month = 24 % a year
        assertEquals(0, Loans.parseRateBp(""))
        assertNull(Loans.parseRateBp("12.345"))
        assertNull(Loans.parseRateBp("101"))
        assertNull(Loans.parseRateBp("9", perMonth = true)) // 108 % a year
        assertNull(Loans.parseRateBp("abc"))
        assertEquals("12.5", Loans.formatRate(1250))
        assertEquals("12", Loans.formatRate(1200))
    }
}
