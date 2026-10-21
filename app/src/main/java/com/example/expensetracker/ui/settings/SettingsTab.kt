package com.example.expensetracker.ui.settings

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
import com.example.expensetracker.ManageCategories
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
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

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(stringResource(R.string.tab_more), fontSize = 22.sp)

        Section(stringResource(R.string.general))
        FieldRow(stringResource(R.string.language), languageName(language), { pickLanguage = true })
        FieldRow(stringResource(R.string.main_currency), "$currency (${Currencies.symbol(currency)})", { pickCurrency = true })
        Text(stringResource(R.string.main_currency_hint), fontSize = 12.sp, color = Color.Gray)
        FieldRow(stringResource(R.string.categories), "", { open(ManageCategories) })
        FieldRow(stringResource(R.string.recurring_and_templates), "", { open(RecurringAndTemplates) })

        Section(stringResource(R.string.manual_rates))
        Text(stringResource(R.string.manual_rates_hint), fontSize = 12.sp, color = Color.Gray)
        if (rates.isEmpty()) Text(stringResource(R.string.no_rates), color = Color.Gray, modifier = Modifier.padding(vertical = 8.dp))
        rates.forEach { r ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("1 ${r.from} = ${r.rate} ${r.to}")
                    Text(stringResource(R.string.manual_rate_entered, Dates.format(r.enteredAt, "dd MMM yyyy")), fontSize = 12.sp, color = Color.Gray)
                }
                TextButton(onClick = { vm.removeRate(r.from, r.to) }) { Text(stringResource(R.string.remove), color = ExpenseColor) }
            }
        }
        TextButton(onClick = { addRate = true }) { Text("+ " + stringResource(R.string.add_rate)) }

        Section(stringResource(R.string.security_reminders))
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.pin_lock))
                Text(stringResource(R.string.pin_lock_hint), fontSize = 12.sp, color = Color.Gray)
            }
            Switch(pinEnabled, { on -> if (on) { settingPin = true } else { vm.clearPin() } })
        }
        if (pinEnabled) TextButton(onClick = { settingPin = true }) { Text(stringResource(R.string.change_pin)) }
        if (pinEnabled && BiometricUnlock.isAvailable(context)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.biometric_unlock))
                    Text(stringResource(R.string.biometric_unlock_hint), fontSize = 12.sp, color = Color.Gray)
                }
                Switch(biometricEnabled, vm::setBiometricEnabled)
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.weekly_reminder))
                Text(stringResource(R.string.weekly_reminder_hint), fontSize = 12.sp, color = Color.Gray)
            }
            Switch(remindersEnabled, { on ->
                if (on && Build.VERSION.SDK_INT >= 33) {
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    vm.setRemindersEnabled(on)
                }
            })
        }

        Section(stringResource(R.string.backup_section))
        Text(stringResource(R.string.backup_hint), fontSize = 12.sp, color = Color.Gray)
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

        Section(stringResource(R.string.privacy))
        Text(stringResource(R.string.privacy_text), fontSize = 12.sp, color = Color.Gray)
        Spacer(Modifier.height(32.dp))
    }

    if (pickLanguage) {
        ChoiceDialog(stringResource(R.string.language), AppLanguage.entries, ::languageName, { picked ->
            if (picked != language) {
                vm.setLanguage(picked)
                // Recreate so every screen, date and number picks up the new language.
                context.findActivity()?.recreate()
            }
        }, { pickLanguage = false })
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
private fun Section(title: String) {
    Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 24.dp, bottom = 4.dp))
    HorizontalDivider()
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
                OutlinedTextField(rate, { rate = it }, label = { Text("1 $from = ? $to") }, singleLine = true)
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
private fun PinSetupDialog(onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val valid = pin.length in 4..8 && pin.all { it.isDigit() } && pin == again
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_pin)) },
        text = {
            Column {
                Text(stringResource(R.string.set_pin_hint), fontSize = 12.sp, color = Color.Gray)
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
                Text(hint, fontSize = 12.sp, color = Color.Gray)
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
                            fontSize = 12.sp, color = Color.Gray,
                        )
                        Spacer(Modifier.height(8.dp))
                        m.counts.forEach { (name, count) -> Text("$count ${countLabel(name)}") }
                        if (m.receiptCount > 0) Text("${m.receiptCount} ${stringResource(R.string.count_receipts)}")
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.import_modes_hint), fontSize = 12.sp, color = Color.Gray)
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
