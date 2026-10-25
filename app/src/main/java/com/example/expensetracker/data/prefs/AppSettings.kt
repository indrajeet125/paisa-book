package com.example.expensetracker.data.prefs

import com.example.expensetracker.data.security.LockoutState
import android.content.Context
import android.content.SharedPreferences
import com.example.expensetracker.data.security.Crypto
import com.example.expensetracker.domain.money.CurrencyConverter
import com.example.expensetracker.domain.money.ExchangeRate
import com.example.expensetracker.domain.model.SplitPreset
import com.example.expensetracker.domain.model.LoyaltyCard
import com.example.expensetracker.domain.model.SplitType
import com.example.expensetracker.theme.ColorTheme
import com.example.expensetracker.theme.TextScale
import com.example.expensetracker.theme.ThemeMode
import com.example.expensetracker.theme.enumByName
import com.example.expensetracker.utils.AppLanguage
import com.example.expensetracker.utils.LocaleUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Small app preferences kept in SharedPreferences (never synced anywhere). */
class AppSettings(private val context: Context, private val clock: () -> Long = System::currentTimeMillis) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _language = MutableStateFlow(LocaleUtils.savedLanguage(context))
    /** App language; the activity is recreated after a change so every screen uses it. */
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    fun setLanguage(language: AppLanguage) {
        LocaleUtils.saveLanguage(context, language)
        _language.value = language
    }

    /** Application context in the selected language, for text built outside the UI. */
    fun localizedContext(): Context = LocaleUtils.applyLocale(context, _language.value)

    private val _mainCurrency = MutableStateFlow(prefs.getString(KEY_CURRENCY, null) ?: "INR")
    /** Currency used for totals, stats and new entries. */
    val mainCurrency: StateFlow<String> = _mainCurrency.asStateFlow()

    private val _rates = MutableStateFlow(readRates())
    /** Manually entered exchange rates. */
    val rates: StateFlow<List<ExchangeRate>> = _rates.asStateFlow()

    fun setMainCurrency(code: String) {
        prefs.edit().putString(KEY_CURRENCY, code).apply()
        _mainCurrency.value = code
    }

    /** Adds or replaces the rate 1 [from] = [rate] [to]. */
    fun setRate(from: String, to: String, rate: String) {
        require(from != to) { "Pick two different currencies" }
        require(CurrencyConverter.isValidRate(rate)) { "Rate must be a positive number" }
        val updated = _rates.value.filterNot { it.matches(from, to) } + ExchangeRate(from, to, rate, clock())
        writeRates(updated)
    }

    fun removeRate(from: String, to: String) = writeRates(_rates.value.filterNot { it.matches(from, to) })

    // --- App lock (PIN). Only a salted PBKDF2 hash is stored, never the PIN itself. ---

    private val _pinEnabled = MutableStateFlow(prefs.getString(KEY_PIN_HASH, null) != null)
    val pinEnabled: StateFlow<Boolean> = _pinEnabled.asStateFlow()

    fun setPin(pin: String) {
        require(pin.length in 4..8 && pin.all { it.isDigit() }) { "PIN must be 4 to 8 digits" }
        val salt = Crypto.randomBytes(16)
        val hash = Crypto.deriveKey(pin.toCharArray(), salt)
        prefs.edit().putString(KEY_PIN_SALT, Crypto.hex(salt)).putString(KEY_PIN_HASH, Crypto.hex(hash)).apply()
        _pinEnabled.value = true
        setPinLockout(LockoutState())
    }

    fun clearPin() {
        prefs.edit().remove(KEY_PIN_SALT).remove(KEY_PIN_HASH).putBoolean(KEY_BIOMETRIC, false).apply()
        _pinEnabled.value = false
        setPinLockout(LockoutState())
        _biometricEnabled.value = false
    }

    private val _biometricEnabled = MutableStateFlow(prefs.getBoolean(KEY_BIOMETRIC, false))
    /** Fingerprint / face unlock as an alternative to the PIN (the PIN stays as fallback). */
    val biometricEnabled: StateFlow<Boolean> = _biometricEnabled.asStateFlow()

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC, enabled && _pinEnabled.value).apply()
        _biometricEnabled.value = enabled && _pinEnabled.value
    }

    private val _pinLockout = MutableStateFlow(
        LockoutState(prefs.getInt(KEY_PIN_FAILS, 0), prefs.getLong(KEY_PIN_LAST_FAIL, 0), prefs.getLong(KEY_PIN_LOCKED_UNTIL, 0))
    )
    /** Wrong PIN tries in a row and any wait they caused; survives restarts. */
    val pinLockout: StateFlow<LockoutState> = _pinLockout.asStateFlow()

    fun setPinLockout(state: LockoutState) {
        prefs.edit().putInt(KEY_PIN_FAILS, state.failures).putLong(KEY_PIN_LAST_FAIL, state.lastFailureAt)
            .putLong(KEY_PIN_LOCKED_UNTIL, state.lockedUntil).apply()
        _pinLockout.value = state
    }

    private val _onboarded = MutableStateFlow(prefs.getBoolean(KEY_ONBOARDED, false))
    /** False until the first-open welcome page was finished or skipped. */
    val onboarded: StateFlow<Boolean> = _onboarded.asStateFlow()

    fun setOnboarded() {
        prefs.edit().putBoolean(KEY_ONBOARDED, true).apply()
        _onboarded.value = true
    }

    /** Slow on purpose (key derivation); call off the main thread. */
    fun verifyPin(pin: String): Boolean {
        val salt = prefs.getString(KEY_PIN_SALT, null) ?: return true
        val hash = prefs.getString(KEY_PIN_HASH, null) ?: return true
        return Crypto.constantTimeEquals(Crypto.deriveKey(pin.toCharArray(), Crypto.unhex(salt)), Crypto.unhex(hash))
    }

    // --- Appearance: light/dark, colour theme and text size ---

    private val _themeMode = MutableStateFlow(enumByName(prefs.getString(KEY_THEME_MODE, null), ThemeMode.SYSTEM))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    private val _colorTheme = MutableStateFlow(enumByName(prefs.getString(KEY_COLOR_THEME, null), ColorTheme.CLASSIC))
    val colorTheme: StateFlow<ColorTheme> = _colorTheme.asStateFlow()

    fun setColorTheme(theme: ColorTheme) {
        prefs.edit().putString(KEY_COLOR_THEME, theme.name).apply()
        _colorTheme.value = theme
    }

    private val _textScale = MutableStateFlow(enumByName(prefs.getString(KEY_TEXT_SCALE, null), TextScale.DEFAULT))
    val textScale: StateFlow<TextScale> = _textScale.asStateFlow()

    fun setTextScale(scale: TextScale) {
        prefs.edit().putString(KEY_TEXT_SCALE, scale.name).apply()
        _textScale.value = scale
    }

    // --- Local reminders ---

    private val _remindersEnabled = MutableStateFlow(prefs.getBoolean(KEY_REMINDERS, false))
    /** Weekly local notification about money friends owe you. */
    val remindersEnabled: StateFlow<Boolean> = _remindersEnabled.asStateFlow()

    fun setRemindersEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REMINDERS, enabled).apply()
        _remindersEnabled.value = enabled
    }

    var lastReminderAt: Long
        get() = prefs.getLong(KEY_LAST_REMINDER, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_REMINDER, value).apply()

    // --- Auto-capture of bank / UPI alerts (off until the user turns it on) ---

    private val _autoCapture = MutableStateFlow(prefs.getBoolean(KEY_AUTO_CAPTURE, false))
    /** Read payment notifications into the review list. Android access is granted separately. */
    val autoCapture: StateFlow<Boolean> = _autoCapture.asStateFlow()

    fun setAutoCapture(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CAPTURE, enabled).apply()
        _autoCapture.value = enabled
    }

    var lastCaptureReminderAt: Long
        get() = prefs.getLong(KEY_LAST_CAPTURE_REMINDER, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_CAPTURE_REMINDER, value).apply()

    // --- Entry and view preferences (More → Entries & views) ---

    /** One saved preference that screens can watch. */
    inner class Pref<T>(private val key: String, initial: T, private val put: SharedPreferences.Editor.(String, T) -> Unit) {
        private val state = MutableStateFlow(initial)
        val flow: StateFlow<T> = state.asStateFlow()
        val value: T get() = state.value

        fun set(value: T) {
            prefs.edit().apply { put(key, value) }.apply()
            state.value = value
        }
    }

    private fun bool(key: String, default: Boolean) = Pref(key, prefs.getBoolean(key, default)) { k, v -> putBoolean(k, v) }
    private fun int(key: String, default: Int) = Pref(key, prefs.getInt(key, default)) { k, v -> putInt(k, v) }
    private fun string(key: String, default: String) = Pref(key, prefs.getString(key, null) ?: default) { k, v -> putString(k, v) }

    /** Transactions view shown first: DAILY, CALENDAR, WEEKLY, MONTHLY or SUMMARY. */
    val startView = string("start_view", "DAILY")
    /** Day of the month a budget month starts on, 1–31 (e.g. 25 for a salary on the 25th). */
    val monthStartDay = int("month_start_day", 1)
    val weekStartsMonday = bool("week_starts_monday", false)
    /** Show what was left from earlier months at the top of a month. */
    val carryOver = bool("carry_over", false)
    /** Name of an income / expense colour set (see theme.MoneyColors). */
    val moneyColors = string("money_colors", "CLASSIC")
    val showTime = bool("show_time", true)
    val showDescription = bool("show_description", true)
    val autocompleteNotes = bool("autocomplete_notes", true)
    val subcategories = bool("subcategories", true)
    /** New entries start with the category list instead of the number pad. */
    val startWithCategory = bool("start_with_category", false)
    /** Also show totals in this currency (empty = off), converted with the manual rates. */
    val secondCurrency = string("second_currency", "")
    /** Short confirmation tones; off by default. */
    val sounds = bool("sounds", false)
    /** Stats count card purchases when the card bill is paid instead of when bought. */
    val cardSpendingWhenPaid = bool("card_when_paid", false)

    // --- Saved split presets (backed up with the settings) ---

    private val _presets = MutableStateFlow(readPresets())
    val splitPresets: StateFlow<List<SplitPreset>> = _presets.asStateFlow()

    /** Adds or replaces (same id) a preset. */
    fun savePreset(preset: SplitPreset) {
        require(preset.name.isNotBlank()) { "Give the preset a name" }
        require(preset.personIds.isNotEmpty()) { "Choose who takes part" }
        writePresets(_presets.value.filterNot { it.id == preset.id } + preset.copy(name = preset.name.trim()))
    }

    fun deletePreset(id: String) = writePresets(_presets.value.filterNot { it.id == id })

    /** Replaces all presets (backup restore). */
    fun setPresets(presets: List<SplitPreset>) = writePresets(presets)

    private fun readPresets(): List<SplitPreset> = try {
        prefs.getString(KEY_PRESETS, null)?.let { json.decodeFromString<List<StoredPreset>>(it) }?.mapNotNull { it.toDomain() }.orEmpty()
    } catch (e: Exception) {
        emptyList()
    }

    private fun writePresets(presets: List<SplitPreset>) {
        prefs.edit().putString(KEY_PRESETS, json.encodeToString(presets.map { StoredPreset.of(it) })).apply()
        _presets.value = presets
    }

    @Serializable
    data class StoredPreset(val id: String, val name: String, val splitType: String, val personIds: List<String>, val values: Map<String, String> = emptyMap()) {
        fun toDomain(): SplitPreset? = runCatching { SplitPreset(id, name, SplitType.valueOf(splitType), personIds, values) }.getOrNull()

        companion object {
            fun of(p: SplitPreset) = StoredPreset(p.id, p.name, p.splitType.name, p.personIds, p.values)
        }
    }

    // --- Loyalty cards (backed up with the settings) ---

    private val _cards = MutableStateFlow(readCards())
    val loyaltyCards: StateFlow<List<LoyaltyCard>> = _cards.asStateFlow()

    fun saveCard(card: LoyaltyCard) {
        require(card.store.isNotBlank()) { "Give the card a shop name" }
        require(card.number.isNotBlank()) { "Type the card number" }
        writeCards(_cards.value.filterNot { it.id == card.id } + card.copy(store = card.store.trim(), number = card.number.trim()))
    }

    fun deleteCard(id: String) = writeCards(_cards.value.filterNot { it.id == id })

    fun setCards(cards: List<LoyaltyCard>) = writeCards(cards)

    private fun readCards(): List<LoyaltyCard> = try {
        prefs.getString(KEY_CARDS, null)?.let { json.decodeFromString<List<StoredCard>>(it) }?.map { it.toDomain() }.orEmpty()
    } catch (e: Exception) {
        emptyList()
    }

    private fun writeCards(cards: List<LoyaltyCard>) {
        prefs.edit().putString(KEY_CARDS, json.encodeToString(cards.map { StoredCard.of(it) })).apply()
        _cards.value = cards
    }

    @Serializable
    data class StoredCard(val id: String, val store: String, val number: String, val note: String = "") {
        fun toDomain() = LoyaltyCard(id, store, number, note)

        companion object {
            fun of(c: LoyaltyCard) = StoredCard(c.id, c.store, c.number, c.note)
        }
    }

    var lastWarrantyReminderAt: Long
        get() = prefs.getLong(KEY_LAST_WARRANTY_REMINDER, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_WARRANTY_REMINDER, value).apply()

    /** Replaces everything at once (used by backup restore). */
    fun restore(mainCurrency: String, rates: List<ExchangeRate>) {
        setMainCurrency(mainCurrency)
        writeRates(rates)
    }

    private fun ExchangeRate.matches(from: String, to: String) =
        (this.from == from && this.to == to) || (this.from == to && this.to == from)

    private fun readRates(): List<ExchangeRate> = try {
        prefs.getString(KEY_RATES, null)
            ?.let { json.decodeFromString<List<StoredRate>>(it) }
            ?.map { ExchangeRate(it.from, it.to, it.rate, it.enteredAt) }
            .orEmpty()
    } catch (e: Exception) {
        emptyList()
    }

    private fun writeRates(rates: List<ExchangeRate>) {
        val stored = rates.map { StoredRate(it.from, it.to, it.rate, it.enteredAt) }
        prefs.edit().putString(KEY_RATES, json.encodeToString(stored)).apply()
        _rates.value = rates
    }

    @Serializable
    private data class StoredRate(val from: String, val to: String, val rate: String, val enteredAt: Long)

    private companion object {
        const val PREFS_NAME = "expense_tracker_prefs"
        const val KEY_CURRENCY = "currency"
        const val KEY_RATES = "manual_rates"
        const val KEY_PIN_SALT = "pin_salt"
        const val KEY_PIN_HASH = "pin_hash"
        const val KEY_REMINDERS = "reminders_enabled"
        const val KEY_LAST_REMINDER = "last_reminder_at"
        const val KEY_BIOMETRIC = "biometric_unlock"
        const val KEY_ONBOARDED = "onboarded"
        const val KEY_PIN_FAILS = "pin_fails"
        const val KEY_PIN_LAST_FAIL = "pin_last_fail"
        const val KEY_PIN_LOCKED_UNTIL = "pin_locked_until"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_COLOR_THEME = "color_theme"
        const val KEY_TEXT_SCALE = "text_scale"
        const val KEY_AUTO_CAPTURE = "auto_capture"
        const val KEY_PRESETS = "split_presets"
        const val KEY_CARDS = "loyalty_cards"
        const val KEY_LAST_WARRANTY_REMINDER = "last_warranty_reminder_at"
        const val KEY_LAST_CAPTURE_REMINDER = "last_capture_reminder_at"
    }
}
