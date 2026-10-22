package com.example.expensetracker.theme

/** Light or dark: follow the phone, or force one. Stored by name in the app settings. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Colour themes. CLASSIC uses the phone's wallpaper colours on Android 12+ (and the original
 * purple before that); the others are fixed palettes. Income blue / expense red never change.
 */
enum class ColorTheme { CLASSIC, OCEAN, FOREST, SUNSET, BERRY }

/** Extra text size on top of the phone's own font size setting. */
enum class TextScale(val factor: Float) { SMALL(0.9f), DEFAULT(1f), LARGE(1.15f), EXTRA_LARGE(1.3f) }

inline fun <reified T : Enum<T>> enumByName(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default
