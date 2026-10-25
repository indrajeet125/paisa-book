package com.example.expensetracker.ui.stats

import com.example.expensetracker.theme.TextSize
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracker.R
import com.example.expensetracker.CategoryDetail
import androidx.compose.ui.text.style.TextOverflow
import com.example.expensetracker.ui.transaction.entryTarget
import com.example.expensetracker.ui.transaction.EntryRow
import com.example.expensetracker.ui.components.PercentBadge
import com.example.expensetracker.ui.components.IconRingChart
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.report.CardSpending
import com.example.expensetracker.domain.report.Entry
import androidx.navigation3.runtime.NavKey
import com.example.expensetracker.domain.model.Budget
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.Budgets
import com.example.expensetracker.domain.report.BudgetGroups
import com.example.expensetracker.domain.report.BudgetGroupSection
import com.example.expensetracker.ui.planning.budgetGroupLabel
import com.example.expensetracker.domain.report.BudgetProgress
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
import com.example.expensetracker.ui.common.DateRangeDialog
import com.example.expensetracker.ui.common.rangeLabel
import androidx.compose.ui.platform.LocalResources
import com.example.expensetracker.ui.common.WithLedger
import com.example.expensetracker.ui.common.rememberCategoryColors
import com.example.expensetracker.ui.components.BarSeries
import com.example.expensetracker.ui.components.BudgetBarChart
import com.example.expensetracker.ui.components.BudgetBarItem
import com.example.expensetracker.ui.components.ChartColors
import com.example.expensetracker.ui.components.ChartSlice
import com.example.expensetracker.ui.components.ColorDot
import com.example.expensetracker.ui.components.DonutChart
import com.example.expensetracker.ui.components.GroupedBarChart
import com.example.expensetracker.ui.components.LineChart
import com.example.expensetracker.ui.components.LineSeries
import com.example.expensetracker.domain.report.Trends
import com.example.expensetracker.domain.report.CashFlowRow
import com.example.expensetracker.domain.report.Insights
import com.example.expensetracker.domain.report.WorthScores
import com.example.expensetracker.domain.report.WorthSummary
import com.example.expensetracker.domain.money.allocate
import androidx.compose.ui.text.style.TextAlign


private enum class StatsMode {
    INCOME, EXPENSE, BUDGET, TRENDS;

    /** Budgets and trends are always monthly; the category views can switch to a whole year. */
    val canBeAnnual get() = this == INCOME || this == EXPENSE
}

/** Length of the period the income and expense pages cover. Quarters and half years follow the calendar. */
private enum class StatsPeriod(val title: Int) {
    WEEK(R.string.weekly), MONTH(R.string.monthly), QUARTER(R.string.quarterly), HALF_YEAR(R.string.half_yearly),
    YEAR(R.string.annually), CUSTOM(R.string.custom_range);

    /** [from, to) of the period containing [at] (not used for CUSTOM). */
    fun range(at: Long): Pair<Long, Long> {
        val from = when (this) {
            WEEK -> Dates.weekStart(at)
            QUARTER -> Dates.quarterStart(at)
            HALF_YEAR -> Dates.halfYearStart(at)
            YEAR -> Dates.yearStart(at)
            MONTH, CUSTOM -> Dates.monthStart(at)
        }
        return from to step(from, 1)
    }

    /** The start of the period [n] periods after the one starting at [from]. */
    fun step(from: Long, n: Int): Long = when (this) {
        WEEK -> Dates.addDays(from, 7 * n)
        QUARTER -> Dates.addMonths(from, 3 * n)
        HALF_YEAR -> Dates.addMonths(from, 6 * n)
        YEAR -> Dates.addYears(from, n)
        MONTH, CUSTOM -> Dates.addMonths(from, n)
    }

    /** "Oct 2026", "Jul – Sep 2026", "2026", or a day range for a week. */
    fun label(from: Long, to: Long): String = when (this) {
        MONTH -> Dates.periodLabel(from)
        YEAR -> Dates.format(from, "yyyy")
        QUARTER, HALF_YEAR -> Dates.format(from, "MMM") + " – " + Dates.format(to - 1, "MMM yyyy")
        WEEK, CUSTOM -> rangeLabel(from, to)
    }
}

/**
 * Income or spending by category for a week, month, quarter, half year, year or any range, and monthly budgets.
 * Shared expenses count only your share.
 */
@Composable
fun StatsScreen(vm: AppViewModel, open: (NavKey) -> Unit, modifier: Modifier = Modifier) {
    // Periods start again from today when the month or week start setting changes.
    val monthStartDay by vm.viewPrefs.monthStartDay.flow.collectAsStateWithLifecycle()
    val cardWhenPaid by vm.viewPrefs.cardSpendingWhenPaid.flow.collectAsStateWithLifecycle()
    val weekStartsMonday by vm.viewPrefs.weekStartsMonday.flow.collectAsStateWithLifecycle()
    var start by rememberSaveable(monthStartDay, weekStartsMonday) { mutableLongStateOf(Dates.monthStart(System.currentTimeMillis())) }
    var period by rememberSaveable { mutableStateOf(StatsPeriod.MONTH) }
    // The CUSTOM period is [customFrom, customTo).
    var customFrom by rememberSaveable { mutableLongStateOf(Dates.monthStart(System.currentTimeMillis())) }
    var customTo by rememberSaveable { mutableLongStateOf(Dates.addMonths(Dates.monthStart(System.currentTimeMillis()), 1)) }
    var choosingPeriod by remember { mutableStateOf(false) }
    var pickingRange by remember { mutableStateOf(false) }
    // One page per mode; swipe or tap a tab. Opens on spending, and the page survives rotation.
    val pager = rememberPagerState(initialPage = StatsMode.EXPENSE.ordinal, pageCount = { StatsMode.entries.size })
    val scope = rememberCoroutineScope()
    val mode = StatsMode.entries[pager.currentPage]
    val currency by vm.mainCurrency.collectAsStateWithLifecycle()
    val rates by vm.rates.collectAsStateWithLifecycle()

    WithLedger(vm, modifier) { fullLedger ->
        // Optional: card purchases count when the card bill is paid (stats only; More → Entries & views).
        val cardBillsName = stringResource(R.string.card_bills)
        val ledger = remember(fullLedger, cardWhenPaid, cardBillsName) { if (cardWhenPaid) CardSpending.whenPaid(fullLedger, cardBillsName) else fullLedger }
        // Budgets and trends are always monthly; the category pages use the chosen period.
        fun periodOf(m: StatsMode) = if (m.canBeAnnual) period else StatsPeriod.MONTH
        fun periodFor(m: StatsMode): Pair<Long, Long> =
            if (periodOf(m) == StatsPeriod.CUSTOM) customFrom to customTo else periodOf(m).range(start)
        val shown = periodOf(mode)
        // Whole days in the custom range, so the arrows move it by its own length.
        val rangeDays = ((customTo - customFrom + 12 * 3_600_000L) / 86_400_000L).toInt().coerceAtLeast(1)
        val (from, to) = periodFor(mode)
        val entries = remember(ledger, from, to) { Reports.entries(ledger, from, to) }
        val totals = Reports.totals(entries, currency, rates)

        Column(modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (shown == StatsPeriod.CUSTOM) {
                    PeriodNavigator(
                        rangeLabel(customFrom, customTo),
                        { customFrom = Dates.addDays(customFrom, -rangeDays); customTo = Dates.addDays(customTo, -rangeDays) },
                        { customFrom = Dates.addDays(customFrom, rangeDays); customTo = Dates.addDays(customTo, rangeDays) },
                        Modifier.weight(1f),
                    )
                } else {
                    PeriodNavigator(
                        shown.label(from, to),
                        { start = shown.step(from, -1) },
                        { start = shown.step(from, 1) },
                        Modifier.weight(1f),
                    )
                }
                if (mode.canBeAnnual) {
                    OutlinedButton(onClick = { choosingPeriod = true }, modifier = Modifier.padding(end = 12.dp)) {
                        Text(stringResource(period.title) + " ▾")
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
                            Text(label, color = if (mode == m) MaterialTheme.colorScheme.onSurface else Color.Gray, fontSize = TextSize.body)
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
                            currency, Reports.totals(pageEntries, currency, rates).unconverted, vm, open,
                        )
                    }
                }
            }
        }
    }

    if (choosingPeriod) {
        val res = LocalResources.current
        ChoiceDialog(
            stringResource(R.string.period), StatsPeriod.entries, { res.getString(it.title) },
            { choice -> if (choice == StatsPeriod.CUSTOM) pickingRange = true else period = choice },
            { choosingPeriod = false },
        )
    }
    if (pickingRange) {
        DateRangeDialog(customFrom, customTo, { a, b -> customFrom = a; customTo = b; period = StatsPeriod.CUSTOM }, { pickingRange = false })
    }
}

@Composable
private fun CategoryView(
    ledger: Ledger,
    entries: List<Entry>,
    kind: CategoryKind,
    currency: String,
    unconverted: Int,
    vm: AppViewModel,
    open: (NavKey) -> Unit,
) {
    val rates by vm.rates.collectAsStateWithLifecycle()
    var byNote by rememberSaveable(kind) { mutableStateOf(false) }
    var iconRing by rememberSaveable { mutableStateOf(true) }
    val byCategory = remember(entries, kind, currency, rates) { Reports.categoryTotals(ledger, entries, kind, currency, rates) }
    val byNoteText = remember(entries, kind, currency, rates) { Reports.noteTotals(entries, kind, currency, rates) }
    val uncategorised = stringResource(R.string.uncategorised)
    val noNote = stringResource(R.string.no_note)
    if (byCategory.isEmpty()) {
        EmptyState(stringResource(R.string.nothing_to_show), stringResource(if (kind == CategoryKind.INCOME) R.string.no_income_period else R.string.no_spending_period))
        return
    }
    val colorOf = rememberCategoryColors(ledger)
    val neutral = ChartColors.neutral()
    val palette = ChartColors.categorical()
    // Up to 7 slices keep their own colour; the rest fold into a neutral "Other" slice.
    val otherLabel = stringResource(R.string.other_slices)
    val slices = if (byNote) {
        byNoteText.take(MAX_SLICES).mapIndexed { i, n -> ChartSlice(n.note.ifEmpty { noNote }, n.amountMinor, palette[i % palette.size]) } +
            byNoteText.drop(MAX_SLICES).takeIf { it.isNotEmpty() }?.let { rest -> listOf(ChartSlice(otherLabel, rest.sumOf { it.amountMinor }, neutral)) }.orEmpty()
    } else {
        byCategory.take(MAX_SLICES).map { c ->
            ChartSlice(c.category?.name ?: uncategorised, c.amountMinor, c.category?.let(colorOf) ?: neutral, c.category?.icon.orEmpty())
        } + byCategory.drop(MAX_SLICES).takeIf { it.isNotEmpty() }?.let { rest ->
            listOf(ChartSlice(otherLabel, rest.sumOf { it.amountMinor }, neutral, "⋯"))
        }.orEmpty()
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(false to R.string.by_category, true to R.string.by_note).forEach { (note, label) ->
                    TextButton(onClick = { byNote = note }) {
                        Text(
                            stringResource(label), fontSize = TextSize.body,
                            color = if (byNote == note) ExpenseColor else Color.Gray,
                            fontWeight = if (byNote == note) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                // Chart style: icons around the ring, or the plain donut.
                if (!byNote) TextButton(onClick = { iconRing = !iconRing }) { Text(if (iconRing) "◯" else "◎", fontSize = TextSize.title) }
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                if (iconRing && !byNote) {
                    IconRingChart(slices, stringResource(R.string.total), { Money.format(it, currency) }, Modifier.fillMaxWidth().height(330.dp))
                } else {
                    DonutChart(slices, stringResource(R.string.total), { Money.format(it, currency) }, Modifier.size(220.dp).padding(vertical = 8.dp))
                }
            }
            Text(
                stringResource(R.string.tap_slice_hint), fontSize = TextSize.caption, color = Color.Gray,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            HorizontalDivider()
        }
        // The list below is the chart's table view: every row with its share and amount.
        if (byNote) {
            items(byNoteText.indices.toList()) { i ->
                val n = byNoteText[i]
                ShareRow(n.percentBp, if (i < MAX_SLICES) palette[i % palette.size] else neutral, n.note.ifEmpty { noNote }, Money.format(n.amountMinor, currency))
                HorizontalDivider()
            }
        } else {
            byCategory.forEach { c ->
                val key = c.category?.id ?: ""
                item(key = "cat-$key") {
                    ShareRow(
                        c.percentBp, c.category?.let(colorOf) ?: neutral,
                        c.category?.let { "${it.icon} ${it.name}" } ?: uncategorised, Money.format(c.amountMinor, currency),
                        // Opens the category: subcategories, past months graph, entries.
                        onClick = c.category?.let { cat ->
                            { open(CategoryDetail(cat.id, kind == CategoryKind.INCOME, entries.firstOrNull()?.date ?: System.currentTimeMillis())) }
                        },
                    )
                    HorizontalDivider()
                }
            }
        }
        if (unconverted > 0) {
            item {
                Text(
                    stringResource(R.string.unconverted_hint, unconverted),
                    fontSize = TextSize.caption, color = Color.Gray, modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

/** "42% · 🍔 Food · ₹315" row; with "›" when tapping it opens the category. */
@Composable
private fun ShareRow(percentBp: Int, color: Color, label: String, amount: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PercentBadge(percentBp, color)
        Text(label, fontSize = TextSize.item, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
        Text(amount, fontSize = TextSize.item)
        if (onClick != null) Text("  ›", color = Color.Gray, fontSize = TextSize.title)
    }
}

@Composable
private fun BudgetView(vm: AppViewModel, ledger: Ledger, entries: List<com.example.expensetracker.domain.report.Entry>, currency: String) {
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val rates by vm.rates.collectAsStateWithLifecycle()
    val progress = remember(ledger, entries, budgets, rates) { Budgets.progress(ledger, entries, budgets, rates) }
    val sections = remember(ledger, progress) { BudgetGroups.sections(ledger, progress) }
    val groupTotals = remember(ledger, entries, currency, rates) { BudgetGroups.totals(ledger, entries, currency, rates) }
    // Group headings only make sense once at least one category has a group.
    val grouped = ledger.categories.any { it.budgetGroup != null }
    var editing by remember { mutableStateOf<Budget?>(null) }
    var adding by remember { mutableStateOf(false) }

    var bySub by rememberSaveable { mutableStateOf(false) }
    val bars = remember(ledger, entries, budgets, currency, rates, bySub) { Budgets.vsSpent(ledger, entries, budgets, currency, rates, bySub) }
    val colorOf = rememberCategoryColors(ledger)

    LazyColumn(Modifier.fillMaxSize()) {
        if (bars.isNotEmpty()) {
            item(key = "budget-chart") {
                ChartCard(
                    stringResource(R.string.budget_vs_spent), stringResource(R.string.budget_vs_spent_hint),
                    bars.map { b ->
                        "${b.category.icon} ${b.category.name}" to Money.format(b.spentMinor, currency) + (b.budgetMinor?.let { " / " + Money.format(it, currency) } ?: "")
                    },
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!bySub, { bySub = false }, label = { Text(stringResource(R.string.category)) })
                        FilterChip(bySub, { bySub = true }, label = { Text(stringResource(R.string.report_subcategory)) })
                    }
                    BudgetBarChart(
                        bars.map { b -> BudgetBarItem(b.category.name, b.category.icon, b.spentMinor, b.budgetMinor, colorOf(ledger.rootCategory(b.category.id) ?: b.category)) },
                        formatAxis = { Money.compact(it, currency, withSymbol = false) },
                        formatValue = { Money.format(it, currency) },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        if (progress.isEmpty()) item { EmptyState(stringResource(R.string.no_budgets), stringResource(R.string.no_budgets_hint)) }
        items(progress.filter { it.budget.categoryId == null }, key = { it.budget.id }) { p -> BudgetRow(ledger, p) { editing = p.budget } }
        sections.forEach { section ->
            if (grouped) item(key = "group-${section.group}") { BudgetGroupHeader(section) }
            items(section.budgets, key = { it.budget.id }) { p -> BudgetRow(ledger, p) { editing = p.budget } }
        }
        item { TextButton(onClick = { adding = true }, modifier = Modifier.padding(8.dp)) { Text("+ " + stringResource(R.string.set_budget)) } }
        if (grouped && groupTotals.isNotEmpty()) {
            item {
                Text(
                    stringResource(R.string.spending_by_group), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp),
                )
            }
            items(groupTotals, key = { "total-${it.group}" }) { t ->
                ShareRow(t.percentBp, ChartColors.categorical().let { it[(t.group?.ordinal ?: 5) % it.size] }, stringResource(budgetGroupLabel(t.group)), Money.format(t.amountMinor, currency))
            }
        }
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

/** "Bills & obligations   ₹ 8,000 of ₹ 10,000" above the budgets of one group. */
@Composable
private fun BudgetGroupHeader(section: BudgetGroupSection) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(budgetGroupLabel(section.group)), fontWeight = FontWeight.Bold, fontSize = TextSize.body, modifier = Modifier.weight(1f))
        section.currency?.let { cur ->
            Text(
                stringResource(R.string.amount_of_amount, Money.format(section.spentMinor, cur), Money.format(section.limitMinor, cur)),
                fontSize = TextSize.caption, color = if (section.spentMinor > section.limitMinor) ExpenseColor else Color.Gray,
            )
        }
    }
}

/** One budget (goal) with spent / left and a progress bar; red once it is exceeded. */
@Composable
internal fun BudgetRow(ledger: Ledger, p: BudgetProgress, onClick: () -> Unit) {
    val name = budgetCategoryName(ledger, p.budget.categoryId) ?: stringResource(R.string.all_spending)
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row {
            Text(name, fontSize = TextSize.item, modifier = Modifier.weight(1f))
            Text(
                if (p.over) stringResource(R.string.budget_over, Money.format(-p.remainingMinor, p.budget.currency))
                else stringResource(R.string.budget_left, Money.format(p.remainingMinor, p.budget.currency)),
                color = if (p.over) ExpenseColor else Color.Gray, fontSize = TextSize.body,
            )
        }
        LinearProgressIndicator(
            progress = { p.fraction },
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).height(8.dp).clip(RoundedCornerShape(4.dp)),
            color = if (p.over) ExpenseColor else IncomeColor,
        )
        Text(
            stringResource(R.string.amount_of_amount, Money.format(p.spentMinor, p.budget.currency), Money.format(p.budget.amountMinor, p.budget.currency)),
            fontSize = TextSize.caption, color = Color.Gray,
        )
    }
    HorizontalDivider()
}

@Composable
internal fun BudgetDialog(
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
    // Main categories, each followed by its subcategories, so a budget can be set at either level.
    val choices = listOf<String?>(null) + ledger.categories.filter { it.kind == CategoryKind.EXPENSE && it.parentId == null }
        .flatMap { main -> listOf(main.id) + ledger.categories.filter { it.parentId == main.id }.map { it.id } }
    val available = choices.filter { it == existing?.categoryId || it !in usedCategories }
    val minor = Money.parse(amount, currency)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.monthly_budget else R.string.edit_budget)) },
        text = {
            Column {
                FieldRow(
                    stringResource(R.string.budget_for), budgetCategoryName(ledger, categoryId) ?: stringResource(R.string.all_spending),
                    if (existing == null) ({ picking = true }) else null,
                )
                OutlinedTextField(amount, { amount = it }, label = { Text(stringResource(R.string.limit_per_month, currency)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),)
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
        ChoiceDialog(stringResource(R.string.budget_for), available, { id -> budgetCategoryName(ledger, id)?.let { n -> if (ledger.category(id)?.parentId != null) "      $n" else n } ?: allSpending }, { categoryId = it }, { picking = false })
    }
}

private const val MAX_SLICES = 7

/** Card with a title, the chart, and a "show as table" toggle listing the same numbers. */
@Composable
private fun ChartCard(title: String, subtitle: String?, table: List<Pair<String, String>>, chart: @Composable () -> Unit) {
    var showTable by rememberSaveable(title) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = TextSize.item)
            subtitle?.let { Text(it, fontSize = TextSize.caption, color = Color.Gray) }
            Spacer(Modifier.height(8.dp))
            chart()
            TextButton(onClick = { showTable = !showTable }, contentPadding = PaddingValues(0.dp)) {
                Text(stringResource(if (showTable) R.string.hide_table else R.string.show_table), fontSize = TextSize.body)
            }
            if (showTable) {
                table.forEach { (label, value) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(label, fontSize = TextSize.body, modifier = Modifier.weight(1f))
                        Text(value, fontSize = TextSize.body)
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

    // 1. Twelve months ending with the selected one (the ‹ › arrows move the window).
    val monthStarts = (11 downTo 0).map { Dates.addMonths(month, -it) }
    val windowLabel = Dates.format(monthStarts.first(), "MMM yyyy") + " – " + Dates.format(month, "MMM yyyy")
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

    // 4. Daily average per month (only days that have begun count) and where this month is heading.
    val dailyAverages = remember(ledger, month, currency, rates) {
        monthStarts.mapIndexed { i, m ->
            val bounds = (0..Dates.daysInMonth(m)).map { Dates.addDays(m, it) }
            Insights.dailyAverage(monthly[i].expenseMinor, Insights.daysStarted(bounds, now))
        }
    }
    val elapsedDays = Insights.daysStarted(dayBounds, now)
    val projected = if (elapsedDays in 1 until days) Insights.projected(monthly.last().expenseMinor, elapsedDays, days) else null

    // 5. Average spending per weekday this month.
    val weekdays = remember(ledger, month, currency, rates) {
        val dayTotals = Trends.periodTotals(ledger, dayBounds, currency, rates).map { it.expenseMinor }
        Insights.weekdayAverages(dayBounds, dayTotals, now) { Dates.weekdayIndex(it) + 1 }
    }
    val firstDay = Dates.weekStart(month)
    val weekdayLabels = (0 until 7).map { Dates.format(Dates.addDays(firstDay, it), "EEE") }

    // 6. Cash flow for the last 12 months, and 7. how worthwhile this month's spending felt.
    val cashFlow = remember(ledger, month, currency, rates) { Insights.cashFlow(ledger, yearMonths + Dates.addMonths(month, 1), currency, rates) }
    val worth = remember(ledger, month, currency, rates) { WorthScores.of(Reports.entries(ledger, month, Dates.addMonths(month, 1)), currency, rates) }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            ChartCard(
                stringResource(R.string.chart_income_vs_expense),
                windowLabel,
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
        item {
            ChartCard(
                stringResource(R.string.daily_average),
                stringResource(R.string.daily_average_hint),
                monthLabels.indices.map { i -> monthLabels[i] to format(dailyAverages[i]) },
            ) {
                GroupedBarChart(
                    labels = monthLabels,
                    series = listOf(BarSeries(stringResource(R.string.daily_average), expenseColor, dailyAverages)),
                    formatAxis = compact,
                    formatValue = format,
                )
                projected?.let { Text(stringResource(R.string.projected_month, format(it)), fontSize = TextSize.body, modifier = Modifier.padding(top = 8.dp)) }
            }
        }
        item {
            ChartCard(
                stringResource(R.string.by_weekday),
                stringResource(R.string.by_weekday_hint),
                weekdayLabels.indices.map { i -> weekdayLabels[i] to format(weekdays[i]) },
            ) {
                GroupedBarChart(
                    labels = weekdayLabels,
                    series = listOf(BarSeries(stringResource(R.string.daily_average), expenseColor, weekdays)),
                    formatAxis = compact,
                    formatValue = format,
                )
            }
        }
        item { CashFlowCard(cashFlow, currency) }
        if (worth.ratedMinor > 0 || worth.unrated > 0) item { WorthCard(worth, currency) }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/** Month | income | spent | net | kept %, newest month first, with a total row; compact amounts fit a phone. */
@Composable
private fun CashFlowCard(rows: List<CashFlowRow>, currency: String) {
    val short: (Long) -> String = { Money.compact(it, currency, withSymbol = false) }
    @Composable
    fun Line(cells: List<String>, bold: Boolean = false, colors: List<Color> = emptyList()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
            cells.forEachIndexed { i, text ->
                Text(
                    text, fontSize = TextSize.caption, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                    color = colors.getOrNull(i) ?: Color.Unspecified, maxLines = 1,
                    textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
                    modifier = Modifier.weight(if (i == 0) 1.2f else 1f),
                )
            }
        }
    }
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.cash_flow), fontWeight = FontWeight.Bold, fontSize = TextSize.item)
            Text(stringResource(R.string.cash_flow_hint), fontSize = TextSize.caption, color = Color.Gray)
            Spacer(Modifier.height(8.dp))
            Line(listOf(stringResource(R.string.report_month), stringResource(R.string.income), stringResource(R.string.expenses), stringResource(R.string.report_net), "%"), bold = true)
            HorizontalDivider()
            rows.asReversed().forEach { r ->
                Line(
                    listOf(Dates.format(r.from, "MMM yy"), short(r.incomeMinor), short(r.expenseMinor), short(r.netMinor), r.savingsRateBp?.let { "${(it + if (it >= 0) 50 else -50) / 100}%" } ?: "—"),
                    colors = listOf(Color.Unspecified, IncomeColor, ExpenseColor, if (r.netMinor < 0) ExpenseColor else Color.Unspecified),
                )
            }
            HorizontalDivider()
            val income = rows.sumOf { it.incomeMinor }
            val spent = rows.sumOf { it.expenseMinor }
            val kept = Insights.ratioBp(income - spent, income)
            Line(
                listOf(stringResource(R.string.total), short(income), short(spent), short(income - spent), kept?.let { "${(it + if (it >= 0) 50 else -50) / 100}%" } ?: "—"),
                bold = true,
            )
            Text(stringResource(R.string.savings_rate) + " = " + stringResource(R.string.report_net) + " ÷ " + stringResource(R.string.income), fontSize = TextSize.tiny, color = Color.Gray)
        }
    }
}

/** This month's worth-it score with the money behind each answer. */
@Composable
private fun WorthCard(w: WorthSummary, currency: String) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.worth_score), fontWeight = FontWeight.Bold, fontSize = TextSize.item)
            Text(stringResource(R.string.worth_score_hint), fontSize = TextSize.caption, color = Color.Gray)
            w.scoreBp?.let { bp ->
                Text(
                    "${(bp + 50) / 100} %", fontSize = TextSize.display, fontWeight = FontWeight.Medium,
                    color = when { bp >= 7_000 -> IncomeColor; bp >= 4_000 -> Color(0xFFE08A00); else -> ExpenseColor },
                    modifier = Modifier.padding(vertical = 4.dp),
                )
                val parts = listOf(w.worthItMinor, w.okayMinor, w.regretMinor)
                val percents = if (w.ratedMinor > 0) allocate(10_000, parts) else listOf(0L, 0L, 0L)
                listOf("👍 " + stringResource(R.string.worth_it), "😐 " + stringResource(R.string.worth_okay), "👎 " + stringResource(R.string.worth_regret))
                    .forEachIndexed { i, label ->
                        ShareRow(percents[i].toInt(), listOf(IncomeColor, Color(0xFFE08A00), ExpenseColor)[i], label, Money.format(parts[i], currency))
                    }
            }
            if (w.unrated > 0) Text(stringResource(R.string.worth_unrated, w.unrated), fontSize = TextSize.caption, color = Color.Gray)
        }
    }
}

/** "🍔 Food" for a main category, "🍔 Food / Milk" for a subcategory; null for none. */
private fun budgetCategoryName(ledger: Ledger, id: String?): String? {
    val c = ledger.category(id) ?: return null
    val root = ledger.rootCategory(id)
    return if (c.parentId != null && root != null) "${root.icon} ${root.name} / ${c.name}" else "${c.icon} ${c.name}"
}
