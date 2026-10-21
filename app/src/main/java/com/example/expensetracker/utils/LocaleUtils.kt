package com.example.expensetracker.utils

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

object LocaleUtils {
    /**
     * Wrap the context with the selected locale.
     * Call this in attachBaseContext of MainActivity.
     */
    fun applyLocale(context: Context, language: AppLanguage): Context {
        val locale = Locale(language.code)
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        return context.createConfigurationContext(config)
    }
}
