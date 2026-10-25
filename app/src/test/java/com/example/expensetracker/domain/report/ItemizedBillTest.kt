package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemizedBillTest {

    private val lines = listOf(BillLine("Rice", 12_000, "groceries"), BillLine("  ", 4_550, "household"))

    @Test
    fun eachLineIsAnExpenseWithTheSameDateAccountAndTag() {
        val saved = ItemizedBill.entries(lines, " Big Bazaar ", date = 7, accountId = "card", currency = "INR", tag = "bill-7")
        assertEquals(2, saved.size)
        assertTrue(saved.all { it.type == TransactionType.EXPENSE && it.date == 7L && it.accountId == "card" && it.tags == listOf("bill-7") })
        assertEquals(listOf("Rice", "Big Bazaar"), saved.map { it.note })
        assertEquals(listOf("groceries", "household"), saved.map { it.categoryId })
        assertEquals(16_550L, ItemizedBill.total(lines))
    }

    @Test
    fun missingAmountOrCategoryIsReported() {
        assertTrue(ItemizedBill.problems(lines).isEmpty())
        assertEquals(listOf(ItemizedBill.Problem.NO_LINES), ItemizedBill.problems(emptyList()))
        val bad = listOf(BillLine("Soap", 0, null))
        assertEquals(listOf(ItemizedBill.Problem.AMOUNT, ItemizedBill.Problem.CATEGORY), ItemizedBill.problems(bad))
    }
}
