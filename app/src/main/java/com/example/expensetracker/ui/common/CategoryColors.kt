package com.example.expensetracker.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.ui.components.ChartColors

/** Stored colour value meaning "pick automatically from the chart palette". */
const val AUTO_COLOR = 0

/**
 * Colour for each category: the user's own choice when set, otherwise a palette slot fixed by the
 * category's position in its list (so a category keeps its colour as amounts change).
 * Subcategories use their main category's colour.
 */
@Composable
fun rememberCategoryColors(ledger: Ledger): (Category) -> Color {
    val palette = ChartColors.categorical()
    return remember(ledger.categories, palette) {
        val slots = ledger.categories
            .filter { it.parentId == null }
            .groupBy { it.kind }
            .values
            .flatMap { list -> list.mapIndexed { i, c -> c.id to palette[i % palette.size] } }
            .toMap()
        val byId = ledger.categories.associateBy { it.id };
        { category: Category ->
            val root = category.parentId?.let(byId::get) ?: category
            if (root.color != AUTO_COLOR) Color(root.color) else slots[root.id] ?: palette.first()
        }
    }
}
