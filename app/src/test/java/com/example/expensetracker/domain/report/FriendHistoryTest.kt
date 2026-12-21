package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.ExpensePayer
import com.example.expensetracker.domain.model.ExpenseShare
import com.example.expensetracker.domain.model.FriendGroup
import com.example.expensetracker.domain.model.Person
import com.example.expensetracker.domain.model.Settlement
import com.example.expensetracker.domain.model.SharedExpense
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendHistoryTest {

    private val people = listOf(Person(id = "me", name = "You", isSelf = true), Person(id = "asha", name = "Asha"), Person(id = "ravi", name = "Ravi"))

    @Test
    fun friendWithNothingSharedHasNoHistory() {
        assertFalse(Ledger(people = people).hasHistoryWith("asha"))
    }

    @Test
    fun settledPaymentsCountAsHistoryEitherWay() {
        val paidMe = Settlement(fromPersonId = "asha", toPersonId = "me", amountMinor = 500, currency = "INR", date = 1)
        assertTrue(Ledger(people = people, settlements = listOf(paidMe)).hasHistoryWith("asha"))
        assertTrue(Ledger(people = people, settlements = listOf(paidMe.copy(fromPersonId = "me", toPersonId = "asha"))).hasHistoryWith("asha"))
        assertFalse(Ledger(people = people, settlements = listOf(paidMe)).hasHistoryWith("ravi"))
    }

    @Test
    fun payingOrSharingAnExpenseCountsAsHistory() {
        val expense = SharedExpense(
            description = "Dinner", totalMinor = 1_000, currency = "INR", date = 1,
            payers = listOf(ExpensePayer("me", 1_000)), shares = listOf(ExpenseShare("me", 500), ExpenseShare("asha", 500)),
        )
        assertTrue(Ledger(people = people, expenses = listOf(expense)).hasHistoryWith("asha"))
        val paidByRavi = expense.copy(payers = listOf(ExpensePayer("ravi", 1_000)), shares = listOf(ExpenseShare("me", 1_000)))
        assertTrue(Ledger(people = people, expenses = listOf(paidByRavi)).hasHistoryWith("ravi"))
        assertFalse(Ledger(people = people, expenses = listOf(paidByRavi)).hasHistoryWith("asha"))
    }

    @Test
    fun groupMembershipCountsAsHistory() {
        val trip = FriendGroup(name = "Trip", memberIds = listOf("me", "ravi"))
        assertTrue(Ledger(people = people, groups = listOf(trip)).hasHistoryWith("ravi"))
        assertFalse(Ledger(people = people, groups = listOf(trip)).hasHistoryWith("asha"))
    }
}
