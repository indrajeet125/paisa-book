package com.example.expensetracker.data.db

import com.example.expensetracker.data.db.LegacyMapping.MigratedCategory
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LegacyMappingTest {

    private val categories = listOf(
        MigratedCategory(1, "food", "Food", CategoryKind.EXPENSE, null),
        MigratedCategory(2, "loan", "loan", CategoryKind.EXPENSE, null),
        MigratedCategory(3, "salary", "Salary", CategoryKind.INCOME, null),
        MigratedCategory(7, "groceries", "groceries", CategoryKind.EXPENSE, "food"),
    )

    @Test
    fun toMinor_convertsRupeesToPaiseExactly() {
        assertEquals(43980L, LegacyMapping.toMinor(439.80))
        assertEquals(1847000L, LegacyMapping.toMinor(18470.0))
        assertEquals(30L, LegacyMapping.toMinor(0.1 + 0.2)) // 0.30000000000000004
        assertEquals(1L, LegacyMapping.toMinor(0.005))
        assertEquals(0L, LegacyMapping.toMinor(0.0))
    }

    @Test
    fun categoryPath_resolvesSubcategoryAndClearsDescription() {
        val mapped = LegacyMapping.transaction("EXPENSE", false, null, "Food / groceries", categories)
        assertEquals("groceries", mapped.categoryId)
        assertEquals("", mapped.description)
    }

    @Test
    fun categoryPath_unknownSubcategoryFallsBackToParentAndKeepsText() {
        val mapped = LegacyMapping.transaction("EXPENSE", false, null, "Food / water", categories)
        assertEquals("food", mapped.categoryId)
        assertEquals("Food / water", mapped.description)
    }

    @Test
    fun categoryPath_singleNameIsCaseInsensitive() {
        val mapped = LegacyMapping.transaction("EXPENSE", false, null, "LOAN", categories)
        assertEquals("loan", mapped.categoryId)
    }

    @Test
    fun explicitCategoryIdWins() {
        val mapped = LegacyMapping.transaction("INCOME", false, 3, "bonus", categories)
        assertEquals(TransactionType.INCOME, mapped.type)
        assertEquals("salary", mapped.categoryId)
        assertEquals("bonus", mapped.description)
    }

    @Test
    fun loanTypesBecomeExpenseAndIncomeWithLabel() {
        val given = LegacyMapping.transaction("LOAN_GIVEN", false, null, "Rahul", categories)
        assertEquals(TransactionType.EXPENSE, given.type)
        assertEquals("Loan given · Rahul", given.description)

        val taken = LegacyMapping.transaction("LOAN_TAKEN", false, null, "", categories)
        assertEquals(TransactionType.INCOME, taken.type)
        assertEquals("Loan taken", taken.description)
    }

    @Test
    fun transferWithoutTargetBecomesExpense() {
        assertEquals(TransactionType.TRANSFER, LegacyMapping.transaction("TRANSFER", true, null, "", categories).type)
        assertEquals(TransactionType.EXPENSE, LegacyMapping.transaction("TRANSFER", false, null, "", categories).type)
    }

    @Test
    fun unresolvablePathKeepsDescription() {
        val mapped = LegacyMapping.transaction("EXPENSE", false, null, "a / b / c", categories)
        assertNull(mapped.categoryId)
        assertEquals("a / b / c", mapped.description)
    }
}
