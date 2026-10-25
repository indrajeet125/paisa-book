package com.example.expensetracker.ui.settings

import com.example.expensetracker.theme.TextSize
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.example.expensetracker.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import com.example.expensetracker.HelpFaq
import com.example.expensetracker.theme.ThemeMode
import com.example.expensetracker.theme.TextScale
import com.example.expensetracker.theme.ColorTheme
import com.example.expensetracker.theme.MoneyColors
import com.example.expensetracker.theme.enumByName
import com.example.expensetracker.data.prefs.AppSettings
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import com.example.expensetracker.AppFeatures
import com.example.expensetracker.CaptureReview
import com.example.expensetracker.Calculator
import com.example.expensetracker.WarrantiesAndCards
import com.example.expensetracker.ImportCsv
import com.example.expensetracker.ExportReports
import com.example.expensetracker.ManageCategories
import com.example.expensetracker.SavingsGoals
import com.example.expensetracker.ShoppingLists
import androidx.compose.ui.semantics.contentDescription
import com.example.expensetracker.RecurringAndTemplates
import com.example.expensetracker.data.backup.ImportMode
import com.example.expensetracker.domain.money.Currencies
import com.example.expensetracker.domain.money.CurrencyConverter
import com.example.expensetracker.i18n.asString
import com.example.expensetracker.i18n.text
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.ImportState
import com.example.expensetracker.ui.common.BiometricUnlock
import com.example.expensetracker.ui.common.ChoiceDialog
import com.example.expensetracker.ui.common.Dates
import com.example.expensetracker.ui.common.ExpenseColor
import com.example.expensetracker.ui.common.FieldRow
import com.example.expensetracker.utils.AppLanguage
import java.io.File

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** "More" tab: language, currency, rates, lock, reminders, recurring/templates, backup / restore / CSV, privacy. */
@Composable
fun SettingsTab(vm: AppViewModel, open: (NavKey) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val currency by vm.mainCurrency.collectAsStateWithLifecycle()
    val language by vm.language.collectAsStateWithLifecycle()
    val rates by vm.rates.collectAsStateWithLifecycle()
    val pinEnabled by vm.pinEnabled.collectAsStateWithLifecycle()
    val biometricEnabled by vm.biometricEnabled.collectAsStateWithLifecycle()
    val remindersEnabled by vm.remindersEnabled.collectAsStateWithLifecycle()
    val importState by vm.importState.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val colorTheme by vm.colorTheme.collectAsStateWithLifecycle()
    val textScale by vm.textScale.collectAsStateWithLifecycle()
    val prefs = vm.viewPrefs
    val moneyColors = enumByName(prefs.moneyColors.flow.collectAsStateWithLifecycle().value, MoneyColors.CLASSIC)
    val startView by prefs.startView.flow.collectAsStateWithLifecycle()
    val monthStartDay by prefs.monthStartDay.flow.collectAsStateWithLifecycle()
    val weekStartsMonday by prefs.weekStartsMonday.flow.collectAsStateWithLifecycle()
    val secondCurrency by prefs.secondCurrency.flow.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf<String?>(null) }
    var pickCurrency by remember { mutableStateOf(false) }
    var pickLanguage by remember { mutableStateOf(false) }
    var addRate by remember { mutableStateOf(false) }
    var settingPin by remember { mutableStateOf(false) }
    var askExportPassword by remember { mutableStateOf(false) }
    var exportPassword by remember { mutableStateOf<String?>(null) }
    var safetyCopies by remember { mutableStateOf<List<File>>(emptyList()) }
    var showSafetyCopies by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let { vm.exportBackup(it, exportPassword) }
        exportPassword = null
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let(vm::exportCsv)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.readBackup(it) }
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.setRemindersEnabled(granted)
        if (!granted) vm.message(text(R.string.reminders_need_permission))
    }

    fun languageName(l: AppLanguage) = if (l == AppLanguage.SYSTEM) resources.getString(R.string.language_system) else l.displayName

    fun themeName(m: ThemeMode) = resources.getString(
        when (m) { ThemeMode.SYSTEM -> R.string.theme_system; ThemeMode.LIGHT -> R.string.theme_light; ThemeMode.DARK -> R.string.theme_dark }
    )
    fun colorName(t: ColorTheme) = resources.getString(
        when (t) {
            ColorTheme.CLASSIC -> R.string.color_classic; ColorTheme.OCEAN -> R.string.color_ocean; ColorTheme.FOREST -> R.string.color_forest
            ColorTheme.SUNSET -> R.string.color_sunset; ColorTheme.BERRY -> R.string.color_berry
        }
    )
    fun textSizeName(s: TextScale) = resources.getString(
        when (s) {
            TextScale.SMALL -> R.string.text_small; TextScale.DEFAULT -> R.string.text_default
            TextScale.LARGE -> R.string.text_large; TextScale.EXTRA_LARGE -> R.string.text_extra_large
        }
    )
    fun onOff(on: Boolean) = resources.getString(if (on) R.string.state_on else R.string.state_off)
    fun moneyColorsName(m: MoneyColors) = resources.getString(
        when (m) {
            MoneyColors.CLASSIC -> R.string.money_colors_classic; MoneyColors.GREEN_RED -> R.string.money_colors_green_red
            MoneyColors.BLUE_ORANGE -> R.string.money_colors_blue_orange
        }
    )
    // Start screens in the same order as the Transactions tabs.
    val startViews = listOf("DAILY" to R.string.daily, "CALENDAR" to R.string.calendar, "WEEKLY" to R.string.weekly, "MONTHLY" to R.string.monthly, "SUMMARY" to R.string.summary)
    fun weekStartName(monday: Boolean): String =
        java.text.DateFormatSymbols.getInstance().weekdays[if (monday) java.util.Calendar.MONDAY else java.util.Calendar.SUNDAY]

    val languageLabel = "🌐 " + stringResource(R.string.language).let { local ->
        val english = stringResource(R.string.language_en)
        if (local == english) local else "$local · $english"
    }
    /** English and the default look, then a restart if the language changed. Data is not touched. */
    fun resetDisplay() {
        if (vm.resetDisplay()) context.findActivity()?.recreate()
    }

    // The first screen is a grid of tiles; a settings tile opens just that section (back returns
    // to the grid). The open page survives rotation.
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = page != null) { page = null }
    val pageTitle = when (page) {
        "general" -> stringResource(R.string.general)
        "appearance" -> stringResource(R.string.appearance)
        "entries" -> stringResource(R.string.entries_views)
        "security" -> stringResource(R.string.security_reminders)
        "rates" -> stringResource(R.string.manual_rates)
        "backup" -> stringResource(R.string.backup_section)
        "privacy" -> stringResource(R.string.privacy)
        else -> ""
    }
    /** A settings section, shown only on its own page. */
    @Composable
    fun Section(id: String, @Suppress("UNUSED_PARAMETER") title: String, @Suppress("UNUSED_PARAMETER") summary: String, content: @Composable ColumnScope.() -> Unit) {
        if (page == id) Column(content = content)
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        if (page != null) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { page = null }) { Text("←", fontSize = TextSize.heading) }
                Text(pageTitle, fontSize = TextSize.title, fontWeight = FontWeight.Medium)
            }
        } else Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.tab_more), fontSize = TextSize.heading, modifier = Modifier.weight(1f))
            TextButton(onClick = { pickLanguage = true }, modifier = Modifier.semantics { contentDescription = languageLabel }) {
                Text("🌐", fontSize = TextSize.title)
            }
            // ✨ opens the list of everything the app can do.
            val featuresLabel = stringResource(R.string.app_features)
            TextButton(onClick = { open(AppFeatures) }, modifier = Modifier.semantics { contentDescription = featuresLabel }) {
                Text("✨ $featuresLabel", fontSize = TextSize.body)
            }
        }

        if (page == null) {
            TileGrid(
                listOf(
                    Tile("⚙️", stringResource(R.string.general)) { page = "general" },
                    Tile("🎨", stringResource(R.string.appearance)) { page = "appearance" },
                    Tile("📒", stringResource(R.string.entries_views)) { page = "entries" },
                    Tile("🔒", stringResource(R.string.security_reminders)) { page = "security" },
                    Tile("🏷️", stringResource(R.string.categories)) { open(ManageCategories) },
                    Tile("🔁", stringResource(R.string.recurring_and_templates)) { open(RecurringAndTemplates) },
                    Tile("💱", stringResource(R.string.manual_rates)) { page = "rates" },
                    Tile("🎯", stringResource(R.string.savings_goals)) { open(SavingsGoals) },
                    Tile("🛒", stringResource(R.string.shopping_lists)) { open(ShoppingLists) },
                    Tile("📥", stringResource(R.string.capture_title)) { open(CaptureReview()) },
                    Tile("🖩", stringResource(R.string.calculator)) { open(Calculator) },
                    Tile("📜", stringResource(R.string.warranties_cards)) { open(WarrantiesAndCards) },
                    Tile("📄", stringResource(R.string.reports_export)) { open(ExportReports) },
                    Tile("💾", stringResource(R.string.backup_section)) { page = "backup" },
                    Tile("🛡️", stringResource(R.string.privacy)) { page = "privacy" },
                    Tile("❓", stringResource(R.string.help_faq)) { open(HelpFaq) },
                ),
            )
        }

        Section("general", stringResource(R.string.general), "${languageName(language)} · $currency") {
            // "🌐 भाषा · Language": the globe and the English word stay findable in any language.
            FieldRow(languageLabel, languageName(language), { pickLanguage = true })
            FieldRow(stringResource(R.string.main_currency), "$currency (${Currencies.symbol(currency)})", { pickCurrency = true })
            Text(stringResource(R.string.main_currency_hint), fontSize = TextSize.caption, color = Color.Gray)
            FieldRow(stringResource(R.string.categories), "", { open(ManageCategories) })
            FieldRow(stringResource(R.string.recurring_and_templates), "", { open(RecurringAndTemplates) })
        }

        Section("appearance", stringResource(R.string.appearance), "${themeName(themeMode)} · ${colorName(colorTheme)} · ${textSizeName(textScale)}") {
            FieldRow(stringResource(R.string.theme), themeName(themeMode), { picking = "theme" })
            FieldRow(stringResource(R.string.color_theme), colorName(colorTheme), { picking = "color" })
            FieldRow(stringResource(R.string.text_size), textSizeName(textScale), { picking = "text" })
            FieldRow(stringResource(R.string.money_colors), moneyColorsName(moneyColors), { picking = "moneyColors" })
            ResetDisplayButton(::resetDisplay)
        }

        Section("entries", stringResource(R.string.entries_views), "") {
            FieldRow(stringResource(R.string.start_screen), resources.getString(startViews.firstOrNull { it.first == startView }?.second ?: R.string.daily), { picking = "startView" })
            FieldRow(stringResource(R.string.month_start_day), stringResource(R.string.day_n, monthStartDay), { picking = "monthStart" })
            Text(stringResource(R.string.month_start_hint), fontSize = TextSize.caption, color = Color.Gray)
            FieldRow(stringResource(R.string.week_starts_on), weekStartName(weekStartsMonday), { picking = "weekStart" })
            FieldRow(stringResource(R.string.second_currency), secondCurrency.ifBlank { stringResource(R.string.state_off) }, { picking = "secondCurrency" })
            Text(stringResource(R.string.second_currency_hint), fontSize = TextSize.caption, color = Color.Gray)
            PrefSwitch(prefs.carryOver, stringResource(R.string.carry_over), stringResource(R.string.carry_over_hint))
            PrefSwitch(prefs.showTime, stringResource(R.string.show_time))
            PrefSwitch(prefs.showDescription, stringResource(R.string.show_description))
            PrefSwitch(prefs.autocompleteNotes, stringResource(R.string.autocomplete_notes), stringResource(R.string.autocomplete_notes_hint))
            PrefSwitch(prefs.subcategories, stringResource(R.string.use_subcategories))
            PrefSwitch(prefs.startWithCategory, stringResource(R.string.start_with_category), stringResource(R.string.start_with_category_hint))
            PrefSwitch(prefs.cardSpendingWhenPaid, stringResource(R.string.card_when_paid), stringResource(R.string.card_when_paid_hint))
            PrefSwitch(prefs.sounds, stringResource(R.string.sounds), stringResource(R.string.sounds_hint))
        }

        Section("rates", stringResource(R.string.manual_rates), stringResource(R.string.summary_rates, rates.size)) {
            Text(stringResource(R.string.manual_rates_hint), fontSize = TextSize.caption, color = Color.Gray)
            if (rates.isEmpty()) Text(stringResource(R.string.no_rates), color = Color.Gray, modifier = Modifier.padding(vertical = 8.dp))
            rates.forEach { r ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("1 ${r.from} = ${r.rate} ${r.to}")
                        Text(stringResource(R.string.manual_rate_entered, Dates.format(r.enteredAt, "dd MMM yyyy")), fontSize = TextSize.caption, color = Color.Gray)
                    }
                    TextButton(onClick = { vm.removeRate(r.from, r.to) }) { Text(stringResource(R.string.remove), color = ExpenseColor) }
                }
            }
            TextButton(onClick = { addRate = true }) { Text("+ " + stringResource(R.string.add_rate)) }
        }

        val biometricAvailable = pinEnabled && BiometricUnlock.isAvailable(context)
        val securitySummary = listOfNotNull(
            stringResource(R.string.summary_pin, onOff(pinEnabled)),
            if (biometricAvailable) stringResource(R.string.summary_fingerprint, onOff(biometricEnabled)) else null,
            stringResource(R.string.summary_reminder, onOff(remindersEnabled)),
        ).joinToString(" · ")
        Section("security", stringResource(R.string.security_reminders), securitySummary) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.pin_lock))
                    Text(stringResource(R.string.pin_lock_hint), fontSize = TextSize.caption, color = Color.Gray)
                }
                Switch(pinEnabled, { on -> if (on) { settingPin = true } else { vm.clearPin() } })
            }
            if (pinEnabled) TextButton(onClick = { settingPin = true }) { Text(stringResource(R.string.change_pin)) }
            if (biometricAvailable) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.biometric_unlock))
                        Text(stringResource(R.string.biometric_unlock_hint), fontSize = TextSize.caption, color = Color.Gray)
                    }
                    Switch(biometricEnabled, vm::setBiometricEnabled)
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.weekly_reminder))
                    Text(stringResource(R.string.weekly_reminder_hint), fontSize = TextSize.caption, color = Color.Gray)
                }
                Switch(remindersEnabled, { on ->
                    if (on && Build.VERSION.SDK_INT >= 33) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        vm.setRemindersEnabled(on)
                    }
                })
            }
        }

        Section("backup", stringResource(R.string.backup_section), stringResource(R.string.summary_backup)) {
            Text(stringResource(R.string.backup_hint), fontSize = TextSize.caption, color = Color.Gray)
            Button(onClick = { askExportPassword = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text(stringResource(R.string.export_backup))
            }
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.import_backup))
            }
            OutlinedButton(
                onClick = {
                    safetyCopies = vm.safetyCopies()
                    showSafetyCopies = true
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.restore_safety_copy)) }
            OutlinedButton(onClick = { csvLauncher.launch("money-history.csv") }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.export_csv))
            }
            OutlinedButton(onClick = { open(ImportCsv) }, modifier = Modifier.fillMaxWidth()) {
                Text("📥 " + stringResource(R.string.import_csv))
            }
        }

        Section("privacy", stringResource(R.string.privacy), stringResource(R.string.summary_privacy)) {
            Text(stringResource(R.string.privacy_text), fontSize = TextSize.caption, color = Color.Gray)
        }

        val version = remember { appVersion(context) }
        if (page == null) {
            TextButton(onClick = { open(AppFeatures) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text(stringResource(R.string.version_x, version) + " · ✨ " + stringResource(R.string.app_features), color = Color.Gray, fontSize = TextSize.caption)
            }
        }
        Spacer(Modifier.height(32.dp))
    }

    // Every language / look change can be kept or undone for 15 s (see KeepDisplayDialog).
    when (picking) {
        "theme" -> ChoiceDialog(stringResource(R.string.theme), ThemeMode.entries, ::themeName, { vm.changeDisplay(vm.currentDisplay().copy(themeMode = it)) }, { picking = null })
        "color" -> ChoiceDialog(stringResource(R.string.color_theme), ColorTheme.entries, ::colorName, { vm.changeDisplay(vm.currentDisplay().copy(colorTheme = it)) }, { picking = null })
        "text" -> ChoiceDialog(stringResource(R.string.text_size), TextScale.entries, ::textSizeName, { vm.changeDisplay(vm.currentDisplay().copy(textScale = it)) }, { picking = null })
        "moneyColors" -> ChoiceDialog(stringResource(R.string.money_colors), MoneyColors.entries, ::moneyColorsName, { prefs.moneyColors.set(it.name) }, { picking = null })
        "startView" -> ChoiceDialog(stringResource(R.string.start_screen), startViews, { resources.getString(it.second) }, { prefs.startView.set(it.first) }, { picking = null })
        "monthStart" -> ChoiceDialog(stringResource(R.string.month_start_day), (1..31).toList(), { resources.getString(R.string.day_n, it) }, { prefs.monthStartDay.set(it) }, { picking = null })
        "secondCurrency" -> ChoiceDialog(
            stringResource(R.string.second_currency), listOf("") + Currencies.common.filter { it != currency },
            { if (it.isEmpty()) resources.getString(R.string.state_off) else "$it (${Currencies.symbol(it)})" },
            { prefs.secondCurrency.set(it) }, { picking = null },
        )
        "weekStart" -> ChoiceDialog(stringResource(R.string.week_starts_on), listOf(false, true), ::weekStartName, { prefs.weekStartsMonday.set(it) }, { picking = null })
    }

    if (pickLanguage) {
        ChoiceDialog(
            languageLabel, AppLanguage.entries, ::languageName,
            { picked ->
                // Recreate so every screen, date and number picks up the new language.
                if (vm.changeDisplay(vm.currentDisplay().copy(language = picked))) context.findActivity()?.recreate()
            },
            { pickLanguage = false },
            footer = { ResetDisplayButton { pickLanguage = false; resetDisplay() } },
        )
    }
    if (pickCurrency) {
        ChoiceDialog(stringResource(R.string.main_currency), Currencies.common, { "$it (${Currencies.symbol(it)})" }, vm::setMainCurrency, { pickCurrency = false })
    }
    if (addRate) RateDialog(currency, onSave = vm::setRate, onDismiss = { addRate = false })
    if (settingPin) PinSetupDialog(onSave = vm::setPin, onDismiss = { settingPin = false })
    if (askExportPassword) {
        PasswordDialog(
            title = stringResource(R.string.protect_backup_q),
            hint = stringResource(R.string.protect_backup_hint),
            confirmTwice = true,
            confirmLabel = stringResource(R.string.export_with_password),
            skipLabel = stringResource(R.string.no_password),
            onConfirm = { pw ->
                exportPassword = pw
                askExportPassword = false
                exportLauncher.launch(vm.suggestedBackupName())
            },
            onSkip = {
                exportPassword = null
                askExportPassword = false
                exportLauncher.launch(vm.suggestedBackupName())
            },
            onDismiss = { askExportPassword = false },
        )
    }
    if (showSafetyCopies) {
        ChoiceDialog(
            stringResource(R.string.safety_copies), safetyCopies,
            { Dates.format(it.lastModified(), "dd MMM yyyy HH:mm") },
            vm::readSafetyCopy, { showSafetyCopies = false },
        )
    }
    ImportDialogs(vm, importState)
}


@Composable
private fun RateDialog(mainCurrency: String, onSave: (String, String, String) -> Unit, onDismiss: () -> Unit) {
    var from by remember { mutableStateOf(Currencies.common.first { it != mainCurrency }) }
    var to by remember { mutableStateOf(mainCurrency) }
    var rate by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.manual_rate_title)) },
        text = {
            Column {
                FieldRow(stringResource(R.string.from), from, { picking = "from" })
                FieldRow(stringResource(R.string.to), to, { picking = "to" })
                OutlinedTextField(rate, { rate = it }, label = { Text("1 $from = ? $to") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),)
            }
        },
        confirmButton = {
            TextButton(
                enabled = from != to && CurrencyConverter.isValidRate(rate),
                onClick = { onSave(from, to, rate.trim()); onDismiss() },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    picking?.let { which ->
        ChoiceDialog(stringResource(R.string.currency), Currencies.common, { it }, { if (which == "from") { from = it } else { to = it } }, { picking = null })
    }
}

@Composable
internal fun PinSetupDialog(onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val valid = pin.length in 4..8 && pin.all { it.isDigit() } && pin == again
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_pin)) },
        text = {
            Column {
                Text(stringResource(R.string.set_pin_hint), fontSize = TextSize.caption, color = Color.Gray)
                OutlinedTextField(
                    pin, { pin = it.filter(Char::isDigit).take(8) }, label = { Text(stringResource(R.string.pin)) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
                OutlinedTextField(
                    again, { again = it.filter(Char::isDigit).take(8) }, label = { Text(stringResource(R.string.repeat_pin)) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onSave(pin); onDismiss() }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun PasswordDialog(
    title: String,
    hint: String,
    confirmTwice: Boolean,
    confirmLabel: String,
    skipLabel: String?,
    onConfirm: (String) -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
    error: String? = null,
) {
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val valid = password.length >= 6 && (!confirmTwice || password == again)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(hint, fontSize = TextSize.caption, color = Color.Gray)
                error?.let { Text(it, color = ExpenseColor) }
                OutlinedTextField(
                    password, { password = it }, label = { Text(stringResource(R.string.password_min)) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                if (confirmTwice) {
                    OutlinedTextField(
                        again, { again = it }, label = { Text(stringResource(R.string.repeat_password)) }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                }
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onConfirm(password) }) { Text(confirmLabel) } },
        dismissButton = {
            Row {
                if (skipLabel != null) TextButton(onClick = onSkip) { Text(skipLabel) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

@Composable
private fun ImportDialogs(vm: AppViewModel, state: ImportState) {
    var confirmReplace by remember { mutableStateOf(false) }
    when (state) {
        ImportState.Idle -> Unit
        ImportState.Working -> AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.working)) },
            text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
            confirmButton = {},
        )
        is ImportState.NeedsPassword -> PasswordDialog(
            title = stringResource(R.string.backup_password),
            hint = stringResource(R.string.backup_password_hint),
            confirmTwice = false,
            confirmLabel = stringResource(R.string.open),
            skipLabel = null,
            onConfirm = { vm.readBackup(state.uri, it) },
            onSkip = {},
            onDismiss = vm::dismissImport,
            error = if (state.wrongPassword) stringResource(R.string.backup_wrong_password) else null,
        )
        is ImportState.Preview -> {
            val m = state.pending.manifest
            AlertDialog(
                onDismissRequest = vm::dismissImport,
                title = { Text(stringResource(R.string.import_q)) },
                text = {
                    Column {
                        Text(stringResource(R.string.made_on, Dates.format(m.createdAt, "dd MMM yyyy HH:mm"), m.deviceLabel))
                        Text(
                            stringResource(R.string.app_data_version, m.appVersion, m.schemaVersion) +
                                if (m.encrypted) " · " + stringResource(R.string.password_protected) else "",
                            fontSize = TextSize.caption, color = Color.Gray,
                        )
                        Spacer(Modifier.height(8.dp))
                        m.counts.forEach { (name, count) -> Text("$count ${countLabel(name)}") }
                        if (m.receiptCount > 0) Text("${m.receiptCount} ${stringResource(R.string.count_receipts)}")
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.import_modes_hint), fontSize = TextSize.caption, color = Color.Gray)
                    }
                },
                confirmButton = {
                    Row {
                        TextButton(onClick = { confirmReplace = true }) { Text(stringResource(R.string.replace_all), color = ExpenseColor) }
                        TextButton(onClick = { vm.applyImport(ImportMode.MERGE) }) { Text(stringResource(R.string.merge)) }
                    }
                },
                dismissButton = { TextButton(onClick = vm::dismissImport) { Text(stringResource(R.string.cancel)) } },
            )
            if (confirmReplace) {
                AlertDialog(
                    onDismissRequest = { confirmReplace = false },
                    title = { Text(stringResource(R.string.replace_all_q)) },
                    text = { Text(stringResource(R.string.replace_all_hint)) },
                    confirmButton = {
                        TextButton(onClick = { confirmReplace = false; vm.applyImport(ImportMode.REPLACE) }) {
                            Text(stringResource(R.string.replace), color = ExpenseColor)
                        }
                    },
                    dismissButton = { TextButton(onClick = { confirmReplace = false }) { Text(stringResource(R.string.cancel)) } },
                )
            }
        }
        is ImportState.Done -> AlertDialog(
            onDismissRequest = vm::dismissImport,
            title = { Text(stringResource(R.string.import_complete)) },
            text = { Text(state.summary.asString()) },
            confirmButton = { TextButton(onClick = vm::dismissImport) { Text(stringResource(R.string.ok)) } },
        )
        is ImportState.Error -> AlertDialog(
            onDismissRequest = vm::dismissImport,
            title = { Text(stringResource(R.string.could_not_import)) },
            text = { Text(state.message.asString()) },
            confirmButton = { TextButton(onClick = vm::dismissImport) { Text(stringResource(R.string.ok)) } },
        )
    }
}

/** Names of the record counts shown in the import preview (keys come from the backup manifest). */
@Composable
private fun countLabel(key: String): String = when (key) {
    "accounts" -> stringResource(R.string.count_accounts)
    "categories" -> stringResource(R.string.count_categories)
    "people" -> stringResource(R.string.count_people)
    "groups" -> stringResource(R.string.count_groups)
    "transactions" -> stringResource(R.string.count_transactions)
    "sharedExpenses" -> stringResource(R.string.count_shared_expenses)
    "settlements" -> stringResource(R.string.count_settlements)
    "budgets" -> stringResource(R.string.count_budgets)
    "recurringRules" -> stringResource(R.string.count_recurring)
    "templates" -> stringResource(R.string.count_templates)
    else -> key
}

/** "↺ Reset display (English)": always written in English so it can be found from any language. */
@Composable
private fun ResetDisplayButton(onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text("↺ " + stringResource(R.string.reset_display_en))
    }
}

/** One tile of the More grid: an icon over a short label. */
private class Tile(val icon: String, val label: String, val onClick: () -> Unit)

/** Three tiles per row on phones, four from 600 dp (tablets, landscape). */
@Composable
private fun TileGrid(tiles: List<Tile>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 600.dp) 4 else 3
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tiles.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { t ->
                        Column(
                            Modifier.weight(1f).heightIn(min = 96.dp).clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                .clickable(role = Role.Button, onClick = t.onClick).padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(t.icon, fontSize = 28.sp)
                            Text(t.label, fontSize = TextSize.caption, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                    // Keep the last row aligned with the others.
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** An on/off preference row: title, optional hint, switch. */
@Composable
private fun PrefSwitch(pref: AppSettings.Pref<Boolean>, title: String, hint: String? = null) {
    val on by pref.flow.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            hint?.let { Text(it, fontSize = TextSize.caption, color = Color.Gray) }
        }
        Switch(on, pref::set)
    }
}
