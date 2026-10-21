package com.example.expensetracker.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracker.R
import com.example.expensetracker.domain.model.Budget
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.Budgets
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.domain.report.Reports
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.ChoiceDialog
import com.example.expensetracker.ui.common.Dates
import com.example.expensetracker.ui.common.EmptyState
import com.example.expensetracker.ui.common.ExpenseColor
import com.example.expensetracker.ui.common.FieldRow
import com.example.expensetracker.ui.common.IncomeColor
import com.example.expensetracker.ui.common.PeriodNavigator
import com.example.expensetracker.ui.common.WithLedger
import com.example.expensetracker.ui.common.rememberCategoryColors
import com.example.expensetracker.ui.components.BarSeries
import com.example.expensetracker.ui.components.ChartColors
import com.example.expensetracker.ui.components.ChartSlice
import com.example.expensetracker.ui.components.ColorDot
import com.example.expensetracker.ui.components.DonutChart
import com.example.expensetracker.ui.components.GroupedBarChart
import com.example.expensetracker.ui.components.LineChart
import com.example.expensetracker.ui.components.LineSeries
import com.example.expensetracker.domain.report.Trends


private enum class StatsMode {
    INCOME, EXPENSE, BUDGET, TRENDS;

    /** Budgets and trends are always monthly; the category views can switch to a whole year. */
    val canBeAnnual get() = this == INCOME || this == EXPENSE
}

/**
 * Income or spending by category for a month or a year, and monthly budgets.
 * Shared expenses count only your share.
 */
@Composable
fun StatsScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    var start by rememberSaveable { mutableLongStateOf(Dates.monthStart(System.currentTimeMillis())) }
    var yearly by rememberSaveable { mutableStateOf(false) }
    // One page per mode; swipe or tap a tab. Opens on spending, and the page survives rotation.
    val pager = rememberPagerState(initialPage = StatsMode.EXPENSE.ordinal, pageCount = { StatsMode.entries.size })
    val scope = rememberCoroutineScope()
    val mode = StatsMode.entries[pager.currentPage]
    val currency by vm.mainCurrency.collectAsStateWithLifecycle()
    val rates by vm.rates.collectAsStateWithLifecycle()

    WithLedger(vm, modifier) { ledger ->
        fun periodFor(m: StatsMode): Pair<Long, Long> {
            val annual = yearly && m.canBeAnnual
            val from = if (annual) Dates.yearStart(start) else Dates.monthStart(start)
            return from to (if (annual) Dates.addYears(from, 1) else Dates.addMonths(from, 1))
        }
        val annual = yearly && mode.canBeAnnual
        val (from, to) = periodFor(mode)
        val entries = remember(ledger, from, to) { Reports.entries(ledger, from, to) }
        val totals = Reports.totals(entries, currency, rates)

        Column(modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PeriodNavigator(
                    if (annual) Dates.format(from, "yyyy") else Dates.format(from, "MMM yyyy"),
                    { start = if (annual) Dates.addYears(from, -1) else Dates.addMonths(from, -1) },
                    { start = if (annual) Dates.addYears(from, 1) else Dates.addMonths(from, 1) },
                )
                Spacer(Modifier.weight(1f))
                if (mode.canBeAnnual) {
                    OutlinedButton(onClick = { yearly = !yearly }, modifier = Modifier.padding(end = 12.dp)) {
                        Text(stringResource(if (yearly) R.string.annually else R.string.monthly))
                    }
                }
            }
            Row(Modifier.fillMaxWidth()) {
                listOf(
                    Triple(StatsMode.INCOME, stringResource(R.string.income) + "\n" + Money.format(totals.incomeMinor, currency), IncomeColor),
                    Triple(StatsMode.EXPENSE, stringResource(R.string.expenses) + "\n" + Money.format(totals.expenseMinor, currency), ExpenseColor),
                    Triple(StatsMode.BUDGET, stringResource(R.string.budget), MaterialTheme.colorScheme.primary),
                    Triple(StatsMode.TRENDS, stringResource(R.string.trends), MaterialTheme.colorScheme.primary),
                ).forEach { (m, label, color) ->
                    Column(Modifier.weight(1f)) {
                        TextButton(onClick = { scope.launch { pager.animateScrollToPage(m.ordinal) } }, modifier = Modifier.fillMaxWidth()) {
                            Text(label, color = if (mode == m) MaterialTheme.colorScheme.onSurface else Color.Gray, fontSize = 13.sp)
                        }
                        HorizontalDivider(thickness = 3.dp, color = if (mode == m) color else Color.Transparent)
                    }
                }
            }
            HorizontalPager(pager, Modifier.fillMaxSize(), key = { it }) { page ->
                // Each page uses its own period, so a page sliding in shows the right data.
                val pageMode = StatsMode.entries[page]
                val (pageFrom, pageTo) = periodFor(pageMode)
                val pageEntries = remember(ledger, pageFrom, pageTo) { Reports.entries(ledger, pageFrom, pageTo) }
                Column(Modifier.fillMaxSize()) {
                    when (pageMode) {
                        StatsMode.BUDGET -> BudgetView(vm, ledger, pageEntries, currency)
                        StatsMode.TRENDS -> TrendsView(vm, ledger, pageFrom, currency)
                        else -> CategoryView(
                            ledger, pageEntries, if (pageMode == StatsMode.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE,
                            currency, Reports.totals(pageEntries, currency, rates).unconverted, vm,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryView(
    ledger: Ledger,
    entries: List<com.example.expensetracker.domain.report.Entry>,
    kind: CategoryKind,
    currency: String,
    unconverted: Int,
    vm: AppViewModel,
) {
    val rates by vm.rates.collectAsStateWithLifecycle()
    val byCategory = remember(entries, kind, currency, rates) { Reports.categoryTotals(ledger, entries, kind, currency, rates) }
    val uncategorised = stringResource(R.string.uncategorised)
    if (byCategory.isEmpty()) {
        EmptyState(stringResource(R.string.nothing_to_show), stringResource(if (kind == CategoryKind.INCOME) R.string.no_income_period else R.string.no_spending_period))
        return
    }
    val colorOf = rememberCategoryColors(ledger)
    val neutral = ChartColors.neutral()
    // Up to 7 slices keep their own colour; the rest fold into a neutral "Other" slice.
    val otherLabel = stringResource(R.string.other_slices)
    val slices = byCategory.take(MAX_SLICES).map { c ->
        ChartSlice(c.category?.name ?: uncategorised, c.amountMinor, c.category?.let(colorOf) ?: neutral)
    } + byCategory.drop(MAX_SLICES).takeIf { it.isNotEmpty() }?.let { rest ->
        listOf(ChartSlice(otherLabel, rest.sumOf { it.amountMinor }, neutral))
    }.orEmpty()
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                DonutChart(
                    slices,
                    centerTitle = stringResource(R.string.total),
                    formatValue = { Money.format(it, currency) },
                    modifier = Modifier.size(220.dp),
                )
            }
            Text(
                stringResource(R.string.tap_slice_hint), fontSize = 12.sp, color = Color.Gray,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            HorizontalDivider()
        }
        // The list below is the chart's table view: every category with amount and share.
        items(byCategory.indices.toList()) { i ->
            val c = byCategory[i]
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                ColorDot(c.category?.let(colorOf) ?: neutral)
                Text(
                    "${(c.percentBp + 50) / 100}%",
                    fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.width(52.dp).padding(start = 8.dp),
                )
                Text(
                    c.category?.let { "${it.icon} ${it.name}" } ?: uncategorised,
                    fontSize = 16.sp, modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                Text(Money.format(c.amountMinor, currency), fontSize = 16.sp)
            }
            HorizontalDivider()
        }
        if (unconverted > 0) {
            item {
                Text(
                    stringResource(R.string.unconverted_hint, unconverted),
                    fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun BudgetView(vm: AppViewModel, ledger: Ledger, entries: List<com.example.expensetracker.domain.report.Entry>, currency: String) {
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val rates by vm.rates.collectAsStateWithLifecycle()
    val progress = remember(ledger, entries, budgets, rates) { Budgets.progress(ledger, entries, budgets, rates) }
    var editing by remember { mutableStateOf<Budget?>(null) }
    var adding by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize()) {
        if (progress.isEmpty()) item { EmptyState(stringResource(R.string.no_budgets), stringResource(R.string.no_budgets_hint)) }
        items(progress, key = { it.budget.id }) { p ->
            val name = p.budget.categoryId?.let { id -> ledger.category(id)?.let { "${it.icon} ${it.name}" } } ?: stringResource(R.string.all_spending)
            Column(Modifier.fillMaxWidth().clickable { editing = p.budget }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row {
                    Text(name, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text(
                        if (p.over) stringResource(R.string.budget_over, Money.format(-p.remainingMinor, p.budget.currency))
                        else stringResource(R.string.budget_left, Money.format(p.remainingMinor, p.budget.currency)),
                        color = if (p.over) ExpenseColor else Color.Gray, fontSize = 14.sp,
                    )
                }
                LinearProgressIndicator(
                    progress = { p.fraction },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = if (p.over) ExpenseColor else IncomeColor,
                )
                Text(
                    stringResource(R.string.amount_of_amount, Money.format(p.spentMinor, p.budget.currency), Money.format(p.budget.amountMinor, p.budget.currency)),
                    fontSize = 12.sp, color = Color.Gray,
                )
            }
            HorizontalDivider()
        }
        item { TextButton(onClick = { adding = true }, modifier = Modifier.padding(8.dp)) { Text("+ " + stringResource(R.string.set_budget)) } }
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
private fun BudgetDialog(
    ledger: Ledger,
    existing: Budget?,
    currency: String,
    usedCategories: Set<String?>,
    onSave: (Budget) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var categoryId by remember { mutableStateOf(existing?.categoryId) }
    var amount by remember { mutableStateOf(existing?.let { Money.toPlain(it.amountMinor, it.currency) }.orEmpty()) }
    var picking by remember { mutableStateOf(false) }
    val allSpending = stringResource(R.string.all_spending)
    val choices = listOf<String?>(null) + ledger.categories.filter { it.kind == CategoryKind.EXPENSE && it.parentId == null }.map { it.id }
    val available = choices.filter { it == existing?.categoryId || it !in usedCategories }
    val minor = Money.parse(amount, currency)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.monthly_budget else R.string.edit_budget)) },
        text = {
            Column {
                FieldRow(
                    stringResource(R.string.budget_for), categoryId?.let { ledger.category(it)?.name } ?: stringResource(R.string.all_spending),
                    if (existing == null) ({ picking = true }) else null,
                )
                OutlinedTextField(amount, { amount = it }, label = { Text(stringResource(R.string.limit_per_month, currency)) }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = minor != null && minor > 0, onClick = {
                val base = existing ?: Budget(categoryId = categoryId, amountMinor = minor!!, currency = currency)
                onSave(base.copy(categoryId = categoryId, amountMinor = minor!!))
                onDismiss()
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            Row {
                if (existing != null) TextButton(onClick = { onDelete(existing.id); onDismiss() }) { Text(stringResource(R.string.delete), color = ExpenseColor) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
    if (picking) {
        ChoiceDialog(stringResource(R.string.budget_for), available, { id -> id?.let { ledger.category(it)?.name } ?: allSpending }, { categoryId = it }, { picking = false })
    }
}

private const val MAX_SLICES = 7

/** Card with a title, the chart, and a "show as table" toggle listing the same numbers. */
@Composable
private fun ChartCard(title: String, subtitle: String?, table: List<Pair<String, String>>, chart: @Composable () -> Unit) {
    var showTable by rememberSaveable(title) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            subtitle?.let { Text(it, fontSize = 12.sp, color = Color.Gray) }
            Spacer(Modifier.height(8.dp))
            chart()
            TextButton(onClick = { showTable = !showTable }, contentPadding = PaddingValues(0.dp)) {
                Text(stringResource(if (showTable) R.string.hide_table else R.string.show_table), fontSize = 13.sp)
            }
            if (showTable) {
                table.forEach { (label, value) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(value, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/** Income vs spending by month, spending pace this month, and account balances over a year. */
@Composable
private fun TrendsView(vm: AppViewModel, ledger: Ledger, month: Long, currency: String) {
    val rates by vm.rates.collectAsStateWithLifecycle()
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val incomeColor = ChartColors.income()
    val expenseColor = ChartColors.expense()
    val now = System.currentTimeMillis()
    val format: (Long) -> String = { Money.format(it, currency) }
    val compact: (Long) -> String = { Money.compact(it, currency, withSymbol = false) }

    // 1. Six months ending with the selected one.
    val monthStarts = (5 downTo 0).map { Dates.addMonths(month, -it) }
    val monthly = remember(ledger, month, currency, rates) {
        Trends.periodTotals(ledger, monthStarts + Dates.addMonths(month, 1), currency, rates)
    }
    val monthLabels = monthStarts.map { Dates.format(it, "MMM") }
    val incomeName = stringResource(R.string.income)
    val expenseName = stringResource(R.string.expenses)

    // 2. Cumulative spending by day: this month against last month.
    val days = Dates.daysInMonth(month)
    val dayBounds = (0..days).map { Dates.addDays(month, it) }
    val previous = Dates.addMonths(month, -1)
    val previousDays = Dates.daysInMonth(previous)
    val pace = remember(ledger, month, currency, rates) {
        val current = Trends.cumulativeSpending(ledger, dayBounds, currency, rates)
        val before = Trends.cumulativeSpending(ledger, (0..previousDays).map { Dates.addDays(previous, it) }, currency, rates)
        current to before
    }
    // Days that have not started yet are left empty instead of drawn as flat.
    val thisMonth = pace.first.mapIndexed { i, v -> if (dayBounds[i] <= now) v else null }
    val lastMonth = List(days) { i -> pace.second.getOrNull(i) ?: pace.second.lastOrNull() }
    val totalBudget = budgets.firstOrNull { it.categoryId == null && it.currency == currency }?.amountMinor
    val dayLabels = (1..days).map { it.toString() }

    // 3. Account balances at the end of each of the last 12 months.
    val yearMonths = (11 downTo 0).map { Dates.addMonths(month, -it) }
    val balances = remember(ledger, month, currency, rates) {
        yearMonths.map { Trends.balanceAt(ledger, minOf(Dates.addMonths(it, 1), now), currency, rates) }
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            ChartCard(
                stringResource(R.string.chart_income_vs_expense),
                stringResource(R.string.chart_last_6_months),
                monthLabels.indices.map { i ->
                    monthLabels[i] to "${format(monthly[i].incomeMinor)} / ${format(monthly[i].expenseMinor)}"
                },
            ) {
                GroupedBarChart(
                    labels = monthLabels,
                    series = listOf(
                        BarSeries(incomeName, incomeColor, monthly.map { it.incomeMinor }),
                        BarSeries(expenseName, expenseColor, monthly.map { it.expenseMinor }),
                    ),
                    formatAxis = compact,
                    formatValue = format,
                )
            }
        }
        item {
            ChartCard(
                stringResource(R.string.chart_spending_pace),
                stringResource(R.string.chart_spending_pace_hint),
                (0 until days).filter { thisMonth[it] != null }.map { i ->
                    "${dayLabels[i]} ${Dates.format(month, "MMM")}" to format(thisMonth[i]!!)
                },
            ) {
                LineChart(
                    xLabels = dayLabels,
                    series = listOf(
                        LineSeries(Dates.format(month, "MMM"), expenseColor, thisMonth),
                        LineSeries(Dates.format(previous, "MMM"), ChartColors.neutral(), lastMonth, dashed = true),
                    ),
                    formatAxis = compact,
                    formatValue = format,
                    reference = totalBudget?.let { stringResource(R.string.budget) to it },
                    labelEvery = 5,
                )
            }
        }
        item {
            ChartCard(
                stringResource(R.string.chart_balances),
                stringResource(R.string.chart_balances_hint),
                yearMonths.indices.map { i -> Dates.format(yearMonths[i], "MMM yyyy") to format(balances[i]) },
            ) {
                LineChart(
                    xLabels = yearMonths.map { Dates.format(it, "MMM") },
                    series = listOf(LineSeries(stringResource(R.string.chart_balances), incomeColor, balances.map { it })),
                    formatAxis = compact,
                    formatValue = format,
                    labelEvery = 2,
                )
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
