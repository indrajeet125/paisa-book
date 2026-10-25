package com.example.expensetracker.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** Colours for income, expense and transfer amounts; the user picks a set in More → Appearance. */
enum class MoneyColors(val income: Color, val expense: Color, val transfer: Color) {
    /** Blue in, red out (as before). */
    CLASSIC(Color(0xFF2196F3), Color(0xFFE53935), Color(0xFF4CAF50)),
    /** Green in, red out. Transfers turn blue so they don't look like income. */
    GREEN_RED(Color(0xFF2E7D32), Color(0xFFE53935), Color(0xFF1E88E5)),
    /** Blue in, orange out: easy to tell apart with red-green colour blindness. */
    BLUE_ORANGE(Color(0xFF1E88E5), Color(0xFFE65100), Color(0xFF00897B));

    companion object {
        /** The set in use. Compose state, so every amount recolours at once when it changes. */
        var current by mutableStateOf(CLASSIC)
    }
}
