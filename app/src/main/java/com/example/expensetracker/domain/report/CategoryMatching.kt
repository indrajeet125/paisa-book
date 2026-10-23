package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Category

/** Which categories are "the same" by name, e.g. two "Rent" categories made on different phones. */
object CategoryMatching {
    /** Names compared without case or extra spaces: "Rent", " rent" and "RENT" match. */
    fun key(name: String): String = name.trim().replace(Regex("\\s+"), " ").lowercase()

    /**
     * Duplicate category id → the category to keep. Main categories of the same kind and name
     * are duplicates; the first in [categories] order (sort order, then as listed) is kept. A
     * subcategory is a duplicate of one with the same name under the same (kept) parent, so the
     * subcategories of merged main categories are combined too. Main categories come first in
     * the result, then subcategories.
     */
    fun duplicates(categories: List<Category>): Map<String, String> {
        val result = linkedMapOf<String, String>()
        categories.filter { it.parentId == null }.sortedBy { it.sortOrder }
            .groupBy { it.kind to key(it.name) }.values
            .forEach { same -> same.drop(1).forEach { result[it.id] = same.first().id } }
        categories.filter { it.parentId != null }.sortedBy { it.sortOrder }
            .groupBy { Triple(it.kind, result[it.parentId] ?: it.parentId, key(it.name)) }.values
            .forEach { same -> same.drop(1).forEach { result[it.id] = same.first().id } }
        return result
    }
}
