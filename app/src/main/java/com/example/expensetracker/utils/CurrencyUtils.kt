package com.example.expensetracker.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.NumberFormat
import java.util.Locale

// Supported currencies with conversion rates relative to INR
enum class AppCurrency(
    val code: String,
    val symbol: String,
    val nameEn: String,
    val nameHi: String,
    val rateFromInr: Double // 1 INR = X of this currency
) {
    INR("INR", "₹", "Indian Rupee", "भारतीय रुपया", 1.0),
    USD("USD", "$", "US Dollar", "अमेरिकी डॉलर", 0.012),
    EUR("EUR", "€", "Euro", "यूरो", 0.011),
    GBP("GBP", "£", "British Pound", "ब्रिटिश पाउंड", 0.0094),
    AED("AED", "د.إ", "UAE Dirham", "यूएई दिरहम", 0.044),
    SGD("SGD", "S$", "Singapore Dollar", "सिंगापुर डॉलर", 0.016),
    JPY("JPY", "¥", "Japanese Yen", "जापानी येन", 1.82),
    CAD("CAD", "CA$", "Canadian Dollar", "कनाडाई डॉलर", 0.016),
    AUD("AUD", "A$", "Australian Dollar", "ऑस्ट्रेलियाई डॉलर", 0.018),
}

enum class AppLanguage(val code: String, val displayName: String) {
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी")
}

object AppPreferences {
    private const val PREFS_NAME = "expense_tracker_prefs"
    private const val KEY_CURRENCY = "currency"
    private const val KEY_LANGUAGE = "language"

    var currentCurrency by mutableStateOf(AppCurrency.INR)
        private set

    var currentLanguage by mutableStateOf(AppLanguage.ENGLISH)
        private set

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedCurrency = prefs.getString(KEY_CURRENCY, AppCurrency.INR.code)
        currentCurrency = AppCurrency.values().find { it.code == savedCurrency } ?: AppCurrency.INR

        val savedLang = prefs.getString(KEY_LANGUAGE, AppLanguage.ENGLISH.code)
        currentLanguage = AppLanguage.values().find { it.code == savedLang } ?: AppLanguage.ENGLISH
    }

    fun setCurrency(context: Context, currency: AppCurrency) {
        currentCurrency = currency
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_CURRENCY, currency.code).apply()
    }

    fun setLanguage(context: Context, language: AppLanguage) {
        currentLanguage = language
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_LANGUAGE, language.code).apply()
    }
}

object CurrencyUtils {
    /**
     * Format an INR amount into the currently selected display currency.
     * Base storage is always in INR (paise as Double).
     */
    fun format(amountInInr: Double, currency: AppCurrency = AppPreferences.currentCurrency): String {
        val converted = amountInInr * currency.rateFromInr
        return when (currency) {
            AppCurrency.INR -> "${currency.symbol} ${formatNumber(converted)}"
            else -> "${currency.symbol} ${formatNumber(converted)}"
        }
    }

    fun formatINR(amount: Double): String = "₹ ${formatNumber(amount)}"

    private fun formatNumber(amount: Double): String {
        return if (amount >= 1_00_000.0) {
            // Indian numbering: show in Lakhs
            val lakhs = amount / 1_00_000.0
            if (lakhs >= 100) "%.2f Cr".format(lakhs / 100)
            else "%.2f L".format(lakhs)
        } else {
            // Use Indian locale for thousand separators
            val nf = NumberFormat.getNumberInstance(Locale("en", "IN"))
            nf.minimumFractionDigits = 2
            nf.maximumFractionDigits = 2
            nf.format(amount)
        }
    }

    fun convertFromInr(amountInr: Double, to: AppCurrency): Double = amountInr * to.rateFromInr
    fun convertToInr(amount: Double, from: AppCurrency): Double = amount / from.rateFromInr
}
