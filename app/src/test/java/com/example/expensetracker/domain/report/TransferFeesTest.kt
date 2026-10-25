package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransferFeesTest {

    private val defaults = listOf(
        Category(id = "food", name = "Food", kind = CategoryKind.EXPENSE, sortOrder = 0),
        Category(id = "other", name = "Other", kind = CategoryKind.EXPENSE, sortOrder = 8),
        Category(id = "sub", name = "Fees", kind = CategoryKind.EXPENSE, parentId = "food", sortOrder = 9),
        Category(id = "in", name = "Other", kind = CategoryKind.INCOME, sortOrder = 9),
    )

    @Test
    fun usesAFeeCategoryElseTheLastMainExpenseCategory() {
        assertEquals("other", TransferFees.category(defaults))
        val withFees = defaults + Category(id = "bank", name = " Bank  Charges", kind = CategoryKind.EXPENSE, sortOrder = 3)
        assertEquals("bank", TransferFees.category(withFees))
        assertNull(TransferFees.category(defaults.filter { it.kind == CategoryKind.INCOME }))
    }

    @Test
    fun feeIsAnExpenseFromTheSourceAccount() {
        val transfer = Transaction(type = TransactionType.TRANSFER, amountMinor = 500_000, currency = "INR", date = 42, accountId = "bank", toAccountId = "cash")
        val fee = TransferFees.expense(transfer, 2_000, "other", "Transfer fee")
        assertEquals(TransactionType.EXPENSE, fee.type)
        assertEquals(2_000L, fee.amountMinor)
        assertEquals("bank", fee.accountId)
        assertEquals(42L, fee.date)
        assertNull(fee.toAccountId)
    }
}
