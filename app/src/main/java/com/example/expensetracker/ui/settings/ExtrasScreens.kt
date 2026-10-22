package com.example.expensetracker.ui.settings

import com.example.expensetracker.theme.TextSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavKey
import com.example.expensetracker.R
import com.example.expensetracker.EditTransaction
import com.example.expensetracker.domain.model.RecurringRule
import com.example.expensetracker.domain.model.RecurringTemplate
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.recurring.Recurrence
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.BackTopBar
import com.example.expensetracker.ui.common.ConfirmDialog
import com.example.expensetracker.ui.common.Dates
import com.example.expensetracker.ui.common.EmptyState
import com.example.expensetracker.ui.common.ExpenseColor
import com.example.expensetracker.ui.common.frequencyLabel

/** Local log of what was added, edited or deleted on this phone. */
@Composable
fun ActivityScreen(vm: AppViewModel, onBack: () -> Unit) {
    val entries by vm.activity.collectAsStateWithLifecycle()
    Scaffold(topBar = { BackTopBar(stringResource(R.string.activity_feed), onBack) }) { padding ->
        if (entries.isEmpty()) {
            EmptyState(stringResource(R.string.no_activity), stringResource(R.string.no_activity_hint), Modifier.padding(padding))
        } else {
            LazyColumn(Modifier.padding(padding).fillMaxSize()) {
                items(entries, key = { it.id }) { e ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(e.summary)
                        Text(Dates.format(e.at, "dd MMM yyyy HH:mm"), fontSize = TextSize.caption, color = Color.Gray)
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

/** Manage recurring rules (pause, resume, delete) and transaction templates. */
@Composable
fun RecurringScreen(vm: AppViewModel, open: (NavKey) -> Unit, onBack: () -> Unit) {
    val res = LocalResources.current
    val rules by vm.recurringRules.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    var deletingRule by remember { mutableStateOf<RecurringRule?>(null) }
    var deletingTemplate by remember { mutableStateOf<String?>(null) }

    Scaffold(topBar = { BackTopBar(stringResource(R.string.recurring_and_templates), onBack) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            item { Title(stringResource(R.string.recurring_entries)) }
            item {
                Text(
                    stringResource(R.string.recurring_hint),
                    fontSize = TextSize.caption, color = Color.Gray, modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            if (rules.isEmpty()) item { EmptyState(stringResource(R.string.no_recurring), stringResource(R.string.no_recurring_hint)) }
            items(rules, key = { it.id }) { rule ->
                val (amount, currency) = when (val t = rule.template) {
                    is RecurringTemplate.OfTransaction -> t.transaction.amountMinor to t.transaction.currency
                    is RecurringTemplate.OfExpense -> t.expense.totalMinor to t.expense.currency
                }
                val next = Recurrence.next(rule)
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${rule.title} · ${Money.format(amount, currency)}")
                        Text(
                            frequencyLabel(res, rule.frequency) + " · " + when {
                                !rule.active -> res.getString(R.string.paused)
                                next == null -> res.getString(R.string.finished)
                                else -> res.getString(R.string.next_on, Dates.format(next, "dd MMM yyyy"))
                            },
                            fontSize = TextSize.caption, color = Color.Gray,
                        )
                    }
                    Switch(rule.active, { vm.saveRule(rule.copy(active = it)) })
                    TextButton(onClick = { deletingRule = rule }) { Text(stringResource(R.string.delete), color = ExpenseColor) }
                }
                HorizontalDivider()
            }

            item { Title(stringResource(R.string.templates)) }
            if (bookmarks.isEmpty()) item { EmptyState(stringResource(R.string.no_templates), stringResource(R.string.templates_empty_hint)) }
            items(bookmarks, key = { it.id }) { b ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(b.name)
                        Text(Money.format(b.template.amountMinor, b.template.currency), fontSize = TextSize.caption, color = Color.Gray)
                    }
                    TextButton(onClick = { open(EditTransaction(templateId = b.id)) }) { Text(stringResource(R.string.use)) }
                    TextButton(onClick = { deletingTemplate = b.id }) { Text(stringResource(R.string.delete), color = ExpenseColor) }
                }
                HorizontalDivider()
            }
        }
    }
    deletingRule?.let { rule ->
        ConfirmDialog(
            stringResource(R.string.stop_repeating_q), stringResource(R.string.stop_repeating_hint), stringResource(R.string.delete),
            onConfirm = { vm.deleteRule(rule.id) }, onDismiss = { deletingRule = null },
        )
    }
    deletingTemplate?.let { id ->
        ConfirmDialog(stringResource(R.string.delete_template_q), stringResource(R.string.delete_template_hint), stringResource(R.string.delete),
            onConfirm = { vm.deleteBookmark(id) }, onDismiss = { deletingTemplate = null })
    }
}

@Composable
private fun Title(text: String) {
    Text(text, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
}
