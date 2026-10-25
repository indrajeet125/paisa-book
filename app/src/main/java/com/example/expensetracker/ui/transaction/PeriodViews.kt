package com.example.expensetracker.ui.transaction

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracker.R
import com.example.expensetracker.domain.model.Budget
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.money.ExchangeRate
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.Budgets
import com.example.expensetracker.domain.report.Entry
import com.example.expensetracker.domain.report.EntryFilter
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.domain.report.Reports
import com.example.expensetracker.domain.report.filteredBy
import com.example.expensetracker.theme.TextSize
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.Dates
import com.example.expensetracker.ui.common.EmptyState
import com.example.expensetracker.ui.common.ExpenseColor
import com.example.expensetracker.ui.common.IncomeColor
import com.example.expensetracker.ui.common.balanceColor
import com.example.expensetracker.ui.common.rememberCategoryColors
import com.example.expensetracker.ui.components.ChartColors
import com.example.expensetracker.ui.components.PercentBadge
import com.example.expensetracker.ui.stats.BudgetDialog
import com.example.expensetracker.ui.stats.BudgetRow

/** Sunday-to-Saturday weeks of the month (clipped to the month), newest first, with their totals. */
@Composable
internal fun WeeklyView(ledger: Ledger, month: Long, filter: EntryFilter, currency: String, rates: List<ExchangeRate>) {
    val monthEnd = Dates.addMonths(month, 1)
    val entries = remember(ledger, month, filter) { Reports.entries(ledger, month, monthEnd).filteredBy(ledger, filter) }
    PeriodTotals(entries, currency, rates)
    val weeks = remember(month) {
        generateSequence(Dates.weekStart(month)) { Dates.addDays(it, 7) }.takeWhile { it < monthEnd }
            .map { maxOf(it, month) to minOf(Dates.addDays(it, 7), monthEnd) }.toList().reversed()
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(weeks) { (from, to) ->
            val totals = Reports.totals(entries.filter { it.date >= from && it.date < to }, currency, rates)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Dates.format(from, "dd.MM") + " ~ " + Dates.format(Dates.addDays(to, -1), "dd.MM"),
                    fontSize = TextSize.body, modifier = Modifier.width(110.dp),
                )
                Text(Money.format(totals.incomeMinor, currency), color = IncomeColor, fontSize = TextSize.body, modifier = Modifier.weight(1f))
                Text(Money.format(totals.expenseMinor, currency), color = ExpenseColor, fontSize = TextSize.body, modifier = Modifier.weight(1f))
                Text(Money.format(totals.netMinor, currency), color = balanceColor(totals.netMinor), fontSize = TextSize.body)
            }
            HorizontalDivider()
        }
    }
}

/**
 * One page for the month: totals, goals (monthly and per category), totals per account and the
 * top spending categories. Goals always use the whole month; the rest follow the filter.
 */
@Composable
internal fun SummaryView(vm: AppViewModel, ledger: Ledger, month: Long, filter: EntryFilter, currency: String, rates: List<ExchangeRate>) {
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val monthAll = remember(ledger, month) { Reports.entries(ledger, month, Dates.addMonths(month, 1)) }
    val entries = remember(monthAll, filter) { monthAll.filteredBy(ledger, filter) }
    val goals = remember(ledger, monthAll, budgets, rates) { Budgets.progress(ledger, monthAll, budgets, rates) }
    val top = remember(entries, currency, rates) { Reports.categoryTotals(ledger, entries, CategoryKind.EXPENSE, currency, rates).take(5) }
    val byAccount = remember(entries, currency, rates) {
        entries.filterIsInstance<Entry.Personal>()
            .filter { it.transaction.type != TransactionType.TRANSFER }
            .groupBy { it.transaction.accountId }
            .mapNotNull { (id, list) -> ledger.account(id)?.let { it to Reports.totals(list, currency, rates) } }
            .sortedByDescending { (_, t) -> t.expenseMinor + t.incomeMinor }
    }
    val colorOf = rememberCategoryColors(ledger)
    var editing by remember { mutableStateOf<Budget?>(null) }
    var adding by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize()) {
        item { PeriodTotals(entries, currency, rates) }

        item { SummaryHeading(stringResource(R.string.goals)) }
        if (goals.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.goals_hint), fontSize = TextSize.caption, color = Color.Gray,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
        items(goals, key = { "goal-" + it.budget.id }) { p -> BudgetRow(ledger, p) { editing = p.budget } }
        item { TextButton(onClick = { adding = true }, modifier = Modifier.padding(start = 8.dp)) { Text("+ " + stringResource(R.string.set_goal)) } }

        if (byAccount.isNotEmpty()) {
            item { SummaryHeading(stringResource(R.string.by_account)) }
            items(byAccount, key = { "acc-" + it.first.id }) { (account, totals) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${account.icon} ${account.name}", fontSize = TextSize.item, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        if (totals.incomeMinor > 0) Text(Money.format(totals.incomeMinor, currency), color = IncomeColor, fontSize = TextSize.body)
                        if (totals.expenseMinor > 0) Text(Money.format(totals.expenseMinor, currency), color = ExpenseColor, fontSize = TextSize.body)
                    }
                }
                HorizontalDivider()
            }
        }

        if (top.isNotEmpty()) {
            item { SummaryHeading(stringResource(R.string.top_spending)) }
            items(top, key = { "top-" + (it.category?.id ?: "none") }) { c ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    PercentBadge(c.percentBp, c.category?.let(colorOf) ?: ChartColors.neutral())
                    Text(
                        c.category?.let { "${it.icon} ${it.name}" } ?: stringResource(R.string.uncategorised),
                        fontSize = TextSize.item, modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    )
                    Text(Money.format(c.amountMinor, currency), fontSize = TextSize.item)
                }
                HorizontalDivider()
            }
        }
        if (entries.isEmpty() && goals.isEmpty()) {
            item { EmptyState(stringResource(R.string.no_entries_month), stringResource(R.string.no_entries_month_hint)) }
        }
        item { Spacer(Modifier.heightIn(min = 88.dp)) } // room above the + button
    }

    if (adding || editing != null) {
        BudgetDialog(
            ledger = ledger,
            existing = editing,
            currency = editing?.currency ?: currency,
            usedCategories = budgets.map { it.categoryId }.toSet(),
            onSave = { vm.saveBudget(it) },
            onDelete = { vm.deleteBudget(it) },
            onDismiss = { adding = false; editing = null },
        )
    }
}

@Composable
private fun SummaryHeading(title: String) {
    HorizontalDivider(thickness = 6.dp, color = MaterialTheme.colorScheme.surfaceVariant)
    Text(
        title, fontWeight = FontWeight.Bold, fontSize = TextSize.body, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
    )
    HorizontalDivider()
}

/** Tick accounts and main categories to show only their entries. */
@Composable
internal fun FilterDialog(ledger: Ledger, current: EntryFilter, onApply: (EntryFilter) -> Unit, onDismiss: () -> Unit) {
    var accounts by remember { mutableStateOf(current.accountIds) }
    var categories by remember { mutableStateOf(current.categoryIds) }
    var min by remember { mutableStateOf(current.minMinor?.let { Money.toPlain(it, "INR") }.orEmpty()) }
    var max by remember { mutableStateOf(current.maxMinor?.let { Money.toPlain(it, "INR") }.orEmpty()) }
    var tags by remember { mutableStateOf(current.tags) }
    val allTags = remember(ledger) { ledger.transactions.filter { it.deletedAt == null }.flatMap { it.tags }.distinct().sorted() }
    val activeAccounts = ledger.accounts.filter { !it.archived }
    val mainCategories = ledger.categories.filter { it.parentId == null }.sortedBy { it.kind != CategoryKind.EXPENSE }

    @Composable
    fun CheckRow(label: String, checked: Boolean, onToggle: () -> Unit) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked, { onToggle() })
            Text(label, fontSize = TextSize.item, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.filter_title)) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.filter_hint), fontSize = TextSize.caption, color = Color.Gray)
                Text(stringResource(R.string.tab_accounts), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                activeAccounts.groupBy { it.groupName }.forEach { (group, list) ->
                    Text(group, fontSize = TextSize.caption, color = Color.Gray, modifier = Modifier.padding(top = 4.dp))
                    list.forEach { a ->
                        CheckRow("${a.icon} ${a.name}", a.id in accounts) { accounts = if (a.id in accounts) accounts - a.id else accounts + a.id }
                    }
                }
                Text(stringResource(R.string.categories), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                mainCategories.forEach { c ->
                    CheckRow("${c.icon} ${c.name}", c.id in categories) { categories = if (c.id in categories) categories - c.id else categories + c.id }
                }
                if (allTags.isNotEmpty()) {
                    Text(stringResource(R.string.tags), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                    allTags.forEach { tag -> CheckRow("#$tag", tag in tags) { tags = if (tag in tags) tags - tag else tags + tag } }
                }
                Text(stringResource(R.string.amount), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        min, { min = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.amount_from)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    OutlinedTextField(
                        max, { max = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.amount_to)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(EntryFilter(accounts, categories, Money.parse(min, "INR"), Money.parse(max, "INR"), tags)); onDismiss() }) { Text(stringResource(R.string.apply)) }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { onApply(EntryFilter()); onDismiss() }) { Text(stringResource(R.string.clear_filter)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}
