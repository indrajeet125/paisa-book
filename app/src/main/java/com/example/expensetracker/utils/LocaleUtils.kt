package com.example.expensetracker.utils

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

object LocaleUtils {
    private const val PREFS_NAME = "expense_tracker_prefs"
    private const val KEY_LANGUAGE = "language"

    /** The phone's own locale, captured before the app changes the default. */
    private val systemLocale: Locale = Locale.getDefault()

    /** Reads the saved choice directly (used in attachBaseContext, before any object graph exists). */
    fun savedLanguage(context: Context): AppLanguage =
        AppLanguage.fromCode(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_LANGUAGE, null))

    fun saveLanguage(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_LANGUAGE, language.code).apply()
    }

    /**
     * Wraps [context] with the selected locale. Call from MainActivity.attachBaseContext, and use it
     * to get correctly translated strings outside the UI (notifications, view model labels).
     */
    fun applyLocale(context: Context, language: AppLanguage): Context {
        val locale = if (language == AppLanguage.SYSTEM) systemLocale else Locale.forLanguageTag(language.code)
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        return context.createConfigurationContext(config)
    }

    /** [context] wrapped in the language the user picked in the app. */
    fun localized(context: Context): Context = applyLocale(context, savedLanguage(context))
}
