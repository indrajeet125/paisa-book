package com.example.expensetracker.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracker.R
import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.AccountType
import com.example.expensetracker.domain.money.Currencies
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.theme.TextSize
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.ChoiceDialog
import com.example.expensetracker.ui.common.FieldRow
import com.example.expensetracker.ui.settings.PinSetupDialog
import com.example.expensetracker.ui.settings.findActivity
import com.example.expensetracker.utils.AppLanguage

/**
 * Shown once on a fresh install: language, main currency, a first account and an optional PIN.
 * Everything here can be changed later in More; Skip goes straight to the app.
 */
@Composable
fun WelcomeScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val language by vm.language.collectAsStateWithLifecycle()
    val currency by vm.mainCurrency.collectAsStateWithLifecycle()
    val pinOn by vm.pinEnabled.collectAsStateWithLifecycle()
    val cashName = stringResource(R.string.type_cash)
    var accountName by rememberSaveable { mutableStateOf(cashName) }
    var opening by rememberSaveable { mutableStateOf("") }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val openingMinor = if (opening.isBlank()) 0L else Money.parse(opening, currency)
    val languageLabel = "🌐 " + stringResource(R.string.language).let { local ->
        val english = stringResource(R.string.language_en)
        if (local == english) local else "$local · $english"
    }
    val systemName = stringResource(R.string.language_system)

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding()
            .verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("💰", fontSize = 56.sp, modifier = Modifier.padding(top = 24.dp))
        Text(stringResource(R.string.app_name), fontSize = TextSize.heading, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        Text(stringResource(R.string.welcome_tagline), fontSize = TextSize.body, color = Color.Gray, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 24.dp))

        FieldRow(languageLabel, if (language == AppLanguage.SYSTEM) systemName else language.displayName, { picking = "language" })
        FieldRow(stringResource(R.string.main_currency), "$currency (${Currencies.symbol(currency)})", { picking = "currency" })

        Text(stringResource(R.string.welcome_first_account), fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp))
        OutlinedTextField(accountName, { accountName = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            opening, { opening = it }, label = { Text(stringResource(R.string.welcome_opening, currency)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = openingMinor == null,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )

        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.welcome_pin), modifier = Modifier.weight(1f))
            Switch(pinOn, { on -> if (on) picking = "pin" else vm.clearPin() })
        }

        Button(
            onClick = {
                val account = accountName.trim().takeIf { it.isNotEmpty() }?.let {
                    Account(name = it, type = AccountType.CASH, currency = currency, openingBalanceMinor = openingMinor ?: 0L)
                }
                vm.finishWelcome(account)
            },
            enabled = openingMinor != null,
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
        ) { Text(stringResource(R.string.welcome_start)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = { vm.finishWelcome(null) }) { Text(stringResource(R.string.welcome_skip), color = Color.Gray) }
        }
    }

    when (picking) {
        "language" -> ChoiceDialog(
            languageLabel, AppLanguage.entries, { if (it == AppLanguage.SYSTEM) systemName else it.displayName },
            { picked -> if (vm.changeDisplay(vm.currentDisplay().copy(language = picked))) context.findActivity()?.recreate() },
            { picking = null },
        )
        "currency" -> ChoiceDialog(stringResource(R.string.main_currency), Currencies.common, { "$it (${Currencies.symbol(it)})" }, vm::setMainCurrency, { picking = null })
        "pin" -> PinSetupDialog(onSave = vm::setPin, onDismiss = { picking = null })
    }
}
