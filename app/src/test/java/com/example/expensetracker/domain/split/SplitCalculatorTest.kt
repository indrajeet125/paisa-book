package com.example.expensetracker.domain.split

import com.example.expensetracker.domain.model.ExpensePayer
import com.example.expensetracker.domain.model.ExpenseShare
import com.example.expensetracker.domain.model.SharedExpense
import com.example.expensetracker.domain.model.SplitType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitCalculatorTest {

    private fun amounts(result: SplitResult) = (result as SplitResult.Ok).shares.map { it.amountMinor }

    @Test
    fun equal_hundredRupeesByThree() {
        assertEquals(listOf(3334L, 3333L, 3333L), amounts(SplitCalculator.split(10000, SplitInput.Equal(listOf("a", "b", "c")))))
    }

    @Test
    fun equal_onePaisaAmongThree() {
        assertEquals(listOf(1L, 0L, 0L), amounts(SplitCalculator.split(1, SplitInput.Equal(listOf("a", "b", "c")))))
    }

    @Test
    fun exact_mustMatchTotal() {
        val ok = SplitCalculator.split(1000, SplitInput.Exact(listOf("a" to 600L, "b" to 400L)))
        assertEquals(listOf(600L, 400L), amounts(ok))
        val bad = SplitCalculator.split(1000, SplitInput.Exact(listOf("a" to 600L, "b" to 300L)))
        assertEquals(SplitResult.Error(SplitError.EXACT_SUM_MISMATCH, 100), bad)
        val negative = SplitCalculator.split(1000, SplitInput.Exact(listOf("a" to 1100L, "b" to -100L)))
        assertEquals(SplitResult.Error(SplitError.NEGATIVE_AMOUNT), negative)
    }

    @Test
    fun percent_thirdsRoundExactly() {
        val result = SplitCalculator.split(10000, SplitInput.Percent(listOf("a" to 3333, "b" to 3333, "c" to 3334)))
        assertEquals(listOf(3333L, 3333L, 3334L), amounts(result))
        assertEquals(3334, (result as SplitResult.Ok).shares[2].percentBp)
    }

    @Test
    fun percent_mustAddUpTo100() {
        val result = SplitCalculator.split(10000, SplitInput.Percent(listOf("a" to 5000, "b" to 4000)))
        assertEquals(SplitResult.Error(SplitError.PERCENT_NOT_100, 1000), result)
    }

    @Test
    fun shares_weighted() {
        assertEquals(listOf(2000L, 4000L, 4000L), amounts(SplitCalculator.split(10000, SplitInput.Shares(listOf("a" to 1, "b" to 2, "c" to 2)))))
        assertEquals(
            SplitResult.Error(SplitError.NON_POSITIVE_WEIGHT),
            SplitCalculator.split(100, SplitInput.Shares(listOf("a" to 0, "b" to 1))),
        )
    }

    @Test
    fun adjustment_addsExtraOnTopOfEqualSplit() {
        // ₹1000, Amit had an extra ₹100 drink: remaining ₹900 split 3 ways.
        val result = SplitCalculator.split(100000, SplitInput.Adjustment(listOf("a" to 10000L, "b" to 0L, "c" to 0L)))
        assertEquals(listOf(40000L, 30000L, 30000L), amounts(result))
        assertEquals(
            SplitResult.Error(SplitError.ADJUSTMENTS_EXCEED_TOTAL, -100),
            SplitCalculator.split(1000, SplitInput.Adjustment(listOf("a" to 1100L))),
        )
    }

    @Test
    fun itemized_itemsSharedByTheirPeopleAndTaxProportional() {
        // Pizza 600 for a+b, Beer 300 for b only, Salad 100 for c; 10% tax = 100.
        val input = SplitInput.Itemized(
            listOf(
                com.example.expensetracker.domain.model.SplitItem("Pizza", 60000, listOf("a", "b")),
                com.example.expensetracker.domain.model.SplitItem("Beer", 30000, listOf("b")),
                com.example.expensetracker.domain.model.SplitItem("Salad", 10000, listOf("c")),
            ),
            extraMinor = 10000,
            participants = listOf("a", "b", "c"),
        )
        // Subtotals 300 / 600 / 100 → tax 30 / 60 / 10.
        assertEquals(listOf(33000L, 66000L, 11000L), amounts(SplitCalculator.split(110000, input)))
    }

    @Test
    fun itemized_discountAndMismatch() {
        val items = listOf(com.example.expensetracker.domain.model.SplitItem("Meal", 1001, listOf("a", "b")))
        val discounted = SplitCalculator.split(901, SplitInput.Itemized(items, -100, listOf("a", "b")))
        assertEquals(901L, amounts(discounted).sum())
        assertEquals(
            SplitResult.Error(SplitError.ITEMS_SUM_MISMATCH, 99),
            SplitCalculator.split(1000, SplitInput.Itemized(items, -100, listOf("a", "b"))),
        )
        assertEquals(
            SplitResult.Error(SplitError.INVALID_ITEM),
            SplitCalculator.split(1001, SplitInput.Itemized(listOf(items[0].copy(personIds = emptyList())), 0, listOf("a"))),
        )
    }

    @Test
    fun rejectsInvalidInput() {
        assertEquals(SplitResult.Error(SplitError.NON_POSITIVE_TOTAL), SplitCalculator.split(0, SplitInput.Equal(listOf("a"))))
        assertEquals(SplitResult.Error(SplitError.NO_PARTICIPANTS), SplitCalculator.split(100, SplitInput.Equal(emptyList())))
        assertEquals(SplitResult.Error(SplitError.DUPLICATE_PARTICIPANT), SplitCalculator.split(100, SplitInput.Equal(listOf("a", "a"))))
    }

    @Test
    fun everySplitTypeSumsToTotal() {
        val total = 98765L
        val inputs = listOf(
            SplitInput.Equal(listOf("a", "b", "c", "d", "e", "f", "g")),
            SplitInput.Percent(listOf("a" to 1, "b" to 9999)),
            SplitInput.Shares(listOf("a" to 3, "b" to 7, "c" to 13)),
            SplitInput.Adjustment(listOf("a" to 1L, "b" to 2L, "c" to 3L)),
        )
        inputs.forEach { assertEquals(total, amounts(SplitCalculator.split(total, it)).sum()) }
    }

    @Test
    fun inputFrom_reopensSavedExpense() {
        val expense = SharedExpense(
            description = "x", totalMinor = 300, currency = "INR", date = 0, splitType = SplitType.SHARES,
            payers = listOf(ExpensePayer("a", 300)),
            shares = listOf(ExpenseShare("a", 100, weight = 1), ExpenseShare("b", 200, weight = 2)),
        )
        assertEquals(SplitInput.Shares(listOf("a" to 1, "b" to 2)), SplitCalculator.inputFrom(expense))
    }

    @Test
    fun validator_reportsMismatches() {
        val expense = SharedExpense(
            description = " ", totalMinor = 1000, currency = "INR", date = 0,
            payers = listOf(ExpensePayer("friend", 900, accountId = "acc")),
            shares = listOf(ExpenseShare("me", 500), ExpenseShare("friend", 400)),
        )
        val errors = ExpenseValidator.validate(expense, selfId = "me", groupMemberIds = listOf("me"))
        assertTrue(ExpenseError.EMPTY_DESCRIPTION in errors)
        assertTrue(ExpenseError.PAYER_SUM_MISMATCH in errors)
        assertTrue(ExpenseError.SHARE_SUM_MISMATCH in errors)
        assertTrue(ExpenseError.ACCOUNT_ON_OTHER_PAYER in errors)
        assertTrue(ExpenseError.NOT_A_GROUP_MEMBER in errors)
    }

    @Test
    fun equalPayers_splitsPaymentExactly() {
        assertEquals(listOf(ExpensePayer("a", 501), ExpensePayer("b", 500)), ExpenseValidator.equalPayers(1001, listOf("a", "b")))
    }
}
