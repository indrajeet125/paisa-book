package com.example.expensetracker.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/** True when the app is drawn dark (chosen in the app or following the phone). Use instead of isSystemInDarkTheme(). */
val LocalDarkTheme = staticCompositionLocalOf { false }

private val DarkColorScheme = darkColorScheme(primary = Purple80, secondary = PurpleGrey80, tertiary = Pink80)
private val LightColorScheme = lightColorScheme(primary = Purple40, secondary = PurpleGrey40, tertiary = Pink40)

/** Primary, secondary, tertiary for light, then the same for dark. */
private class Palette(val light: Triple<Long, Long, Long>, val dark: Triple<Long, Long, Long>)

private val palettes = mapOf(
    ColorTheme.OCEAN to Palette(Triple(0xFF00639B, 0xFF4F616E, 0xFF65587B), Triple(0xFF91CDFF, 0xFFB7C9D8, 0xFFD0BFE7)),
    ColorTheme.FOREST to Palette(Triple(0xFF2E6A35, 0xFF52634F, 0xFF39656B), Triple(0xFF94D795, 0xFFB9CCB4, 0xFFA1CED5)),
    ColorTheme.SUNSET to Palette(Triple(0xFF9A4521, 0xFF77574A, 0xFF695E2F), Triple(0xFFFFB596, 0xFFE7BDAD, 0xFFD5C78E)),
    ColorTheme.BERRY to Palette(Triple(0xFF8E4A78, 0xFF6F5866, 0xFF815343), Triple(0xFFFFADE3, 0xFFDDBFD0, 0xFFF4B8A4)),
)

@Composable
private fun colorScheme(theme: ColorTheme, dark: Boolean): ColorScheme {
    val palette = palettes[theme]
    if (palette == null) { // CLASSIC
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (dark) dynamicDarkColorScheme(LocalContext.current) else dynamicLightColorScheme(LocalContext.current)
            dark -> DarkColorScheme
            else -> LightColorScheme
        }
    }
    val (p, s, t) = if (dark) palette.dark else palette.light
    return if (dark) darkColorScheme(primary = Color(p), secondary = Color(s), tertiary = Color(t))
    else lightColorScheme(primary = Color(p), secondary = Color(s), tertiary = Color(t))
}

@Composable
fun ExpenseTrackerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    colorTheme: ColorTheme = ColorTheme.CLASSIC,
    textScale: TextScale = TextScale.DEFAULT,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDarkTheme provides dark,
        // Scales every sp size (all of TextSize) on top of the phone's own font size.
        LocalDensity provides Density(density.density, density.fontScale * textScale.factor),
    ) {
        MaterialTheme(colorScheme = colorScheme(colorTheme, dark), typography = Typography, content = content)
    }
}
