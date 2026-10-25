@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.expensetracker.ui.common

import com.example.expensetracker.theme.TextSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import com.example.expensetracker.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.theme.MoneyColors
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.LedgerState
import com.example.expensetracker.domain.report.Ledger
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

// Follow the colour set chosen in Appearance (MoneyColors).
val IncomeColor: Color get() = MoneyColors.current.income
val ExpenseColor: Color get() = MoneyColors.current.expense
val TransferColor: Color get() = MoneyColors.current.transfer

/** Colour for a balance: positive (owed to you / asset) blue, negative red. */
fun balanceColor(minor: Long): Color = when {
    minor > 0 -> IncomeColor
    minor < 0 -> ExpenseColor
    else -> Color.Gray
}

@Composable
fun MoneyText(
    minor: Long,
    currency: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: Int = 15,
    bold: Boolean = false,
) {
    Text(
        Money.format(minor, currency),
        modifier = modifier,
        color = color,
        fontSize = fontSize.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    )
}

/** Shows a spinner while loading, an error message on failure, otherwise [content]. */
@Composable
fun WithLedger(vm: AppViewModel, modifier: Modifier = Modifier, content: @Composable (Ledger) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    when (val s = state) {
        LedgerState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is LedgerState.Failed -> EmptyState(stringResource(R.string.load_failed), s.message, modifier)
        is LedgerState.Ready -> content(s.ledger)
    }
}

@Composable
fun EmptyState(title: String, hint: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, fontWeight = FontWeight.Medium, fontSize = TextSize.item, textAlign = TextAlign.Center)
        Text(hint, color = Color.Gray, fontSize = TextSize.body, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
fun BackTopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    val backLabel = stringResource(R.string.back)
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            TextButton(onClick = onBack) { Text("←", fontSize = TextSize.heading, modifier = Modifier.semantics { contentDescription = backLabel }) }
        },
        actions = { actions() },
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirmLabel, color = ExpenseColor) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Simple single-choice list dialog. */
@Composable
fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    label: (T) -> String,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
    footer: (@Composable () -> Unit)? = null,
    closeOnPick: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                if (options.isEmpty()) Text(stringResource(R.string.nothing_here), color = Color.Gray)
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    items(options) { option ->
                        Text(
                            label(option),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) {
                                    onPick(option)
                                    if (closeOnPick) onDismiss()
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            fontSize = TextSize.body,
                        )
                        HorizontalDivider()
                    }
                }
                footer?.invoke()
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun DatePickDialog(initialMillis: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = Dates.toPickerMillis(initialMillis))
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Dates.withPickedDate(initialMillis, it)) }
                onDismiss()
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DatePicker(state = state)
    }
}

/** "‹ Oct 2026 ›" header used on the Transactions and Stats tabs. */
@Composable
fun PeriodNavigator(label: String, onPrevious: () -> Unit, onNext: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onPrevious) { Text("‹", fontSize = TextSize.heading) }
        // One line: a long period name shortens with "…" instead of pushing the › arrow away.
        Text(
            label, fontSize = TextSize.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        TextButton(onClick = onNext) { Text("›", fontSize = TextSize.heading) }
    }
}

/** A labelled value row that opens a picker when tapped. */
@Composable
fun FieldRow(label: String, value: String, onClick: (() -> Unit)?, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.Gray, fontSize = TextSize.body)
        Text(value + if (onClick != null) "  ›" else "", color = valueColor, fontSize = TextSize.body, fontWeight = FontWeight.Medium)
    }
}

/** Header strip with three totals (e.g. Income / Expenses / Total). */
@Composable
fun TotalsStrip(items: List<Triple<String, String, Color>>) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        items.forEach { (label, value, color) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, fontSize = TextSize.body, color = Color.Gray)
                Text(value, fontSize = TextSize.item, color = color, fontWeight = FontWeight.Medium)
            }
        }
    }
    HorizontalDivider()
}

/** Optional second currency for totals (More → Entries & views); null = off. Set from the settings. */
object SecondCurrency {
    var code by mutableStateOf<String?>(null)
}
