package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.CategoryKind
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryMatchingTest {
    private fun cat(id: String, name: String, parent: String? = null, kind: CategoryKind = CategoryKind.EXPENSE, order: Int = 0) =
        Category(id = id, name = name, kind = kind, parentId = parent, sortOrder = order)

    @Test
    fun sameNameIgnoringCaseAndSpacesIsADuplicate() {
        val categories = listOf(
            cat("rent1", "Rent"),
            cat("rent2", " rent  ", order = 5),
            cat("salaryRent", "Rent", kind = CategoryKind.INCOME), // income "Rent" is a different category
            cat("food", "Food"),
        )
        assertEquals(mapOf("rent2" to "rent1"), CategoryMatching.duplicates(categories))
    }

    @Test
    fun subcategoriesOfCombinedCategoriesAreCombinedToo() {
        val categories = listOf(
            cat("bills1", "Bills"), cat("bills2", "Bills", order = 1),
            cat("elec1", "Electricity", parent = "bills1"),
            cat("elec2", "electricity", parent = "bills2"), // same name under the duplicate parent
            cat("water2", "Water", parent = "bills2"), // only under the duplicate: kept, moves over
            cat("milk", "Electricity", parent = "food"), // same name, other parent: not a duplicate
        )
        assertEquals(mapOf("bills2" to "bills1", "elec2" to "elec1"), CategoryMatching.duplicates(categories))
    }
}
