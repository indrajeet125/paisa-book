package com.example.expensetracker.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Set of Material typography styles to start with
val Typography =
  Typography(
    bodyLarge =
      TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp,
      )
    /* Other default text styles to override
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    )
    */
  )

/**
 * The app's only text sizes. Screens pick a role instead of a raw number, so the same kind of
 * text (a row title, a hint, an amount) is the same size everywhere.
 */
object TextSize {
    /** Chart axes and the small amounts inside calendar cells. */
    val tiny = 10.sp
    /** Hints, dates, captions and secondary lines under a title. */
    val caption = 12.sp
    /** Labels, secondary values, small buttons and amounts in summary rows. */
    val body = 14.sp
    /** List-row titles and their amounts; the default body text size. */
    val item = 16.sp
    /** Screen titles, the period navigator, dialog-style headings, tab icons. */
    val title = 20.sp
    /** Detail-screen headings (a friend's or group's name) and big header numbers. */
    val heading = 24.sp
    /** The amount being typed on the entry screen and other hero numbers. */
    val display = 30.sp
}
