package com.example.expensetracker.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.example.expensetracker.CategoryDetail
import com.example.expensetracker.R
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.Insights
import com.example.expensetracker.domain.report.Reports
import com.example.expensetracker.theme.TextSize
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.BackTopBar
import com.example.expensetracker.ui.common.Dates
import com.example.expensetracker.ui.common.EmptyState
import com.example.expensetracker.ui.common.PeriodNavigator
import com.example.expensetracker.ui.common.WithLedger
import com.example.expensetracker.ui.common.rememberCategoryColors
import com.example.expensetracker.ui.components.ChartColors
import com.example.expensetracker.ui.components.LineChart
import com.example.expensetracker.ui.components.LineSeries
import com.example.expensetracker.ui.transaction.DayHeader
import com.example.expensetracker.ui.transaction.EntryRow
import com.example.expensetracker.ui.transaction.entryTarget

/** Months shown in the graph, ending with the selected month. */
private const val GRAPH_MONTHS = 12

/**
 * One category for a month: total, split by subcategory (tap one to focus on it), its total over
 * the past months as a line graph, and the month's entries by day.
 */
@Composable
fun CategoryDetailScreen(vm: AppViewModel, key: CategoryDetail, open: (NavKey) -> Unit, onBack: () -> Unit) {
    val currency by vm.mainCurrency.collectAsStateWithLifecycle()
    val rates by vm.rates.collectAsStateWithLifecycle()
    var month by rememberSaveable { mutableLongStateOf(Dates.monthStart(key.month)) }
    // null = all of the main category; otherwise one subcategory (or the main category itself).
    var subId by rememberSaveable { mutableStateOf<String?>(null) }
    val kind = if (key.income) CategoryKind.INCOME else CategoryKind.EXPENSE

    WithLedger(vm) { ledger ->
        val main = ledger.category(key.categoryId)
        Scaffold(
            topBar = {
                BackTopBar(main?.let { "${it.icon} ${it.name}" }.orEmpty(), onBack) {
                    PeriodNavigator(Dates.periodLabel(month), { month = Dates.addMonths(month, -1) }, { month = Dates.addMonths(month, 1) })
                }
            },
        ) { padding ->
            if (main == null) {
                EmptyState(stringResource(R.string.not_found), stringResource(R.string.not_found_hint), Modifier.padding(padding))
                return@Scaffold
            }
            val monthEntries = remember(ledger, month) { Reports.entries(ledger, month, Dates.addMonths(month, 1)) }
            val split = remember(monthEntries, currency, rates) { Reports.subcategoryTotals(ledger, monthEntries, kind, main.id, currency, rates) }
            val total = split.sumOf { it.amountMinor }
            val shown = remember(monthEntries, subId) { Reports.entriesOfCategory(ledger, monthEntries, kind, main.id, subId) }
            val graphMonths = (GRAPH_MONTHS - 1 downTo 0).map { Dates.addMonths(month, -it) }
            val graph = remember(ledger, month, subId, currency, rates) {
                Reports.categoryPeriodTotals(ledger, kind, main.id, subId, graphMonths + Dates.addMonths(month, 1), currency, rates)
            }
            val lineColor = rememberCategoryColors(ledger)(main)
            val accent = if (key.income) ChartColors.income() else ChartColors.expense()
            val days = remember(shown) { shown.groupBy { Dates.dayStart(it.date) }.toList() }

            LazyColumn(Modifier.padding(padding).fillMaxSize()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(stringResource(R.string.total), fontSize = TextSize.body, color = Color.Gray)
                        Text(Money.format(total, currency), fontSize = TextSize.heading, color = accent)
                    }
                    HorizontalDivider()
                }
                // "All" first, then each subcategory; the chosen row is tinted.
                item(key = "all") { SplitRow(stringResource(R.string.all), 10_000, total, currency, subId == null, accent) { subId = null } }
                items(split, key = { "sub-" + (it.category?.id ?: "") }) { s ->
                    val id = s.category?.id ?: main.id
                    val label = if (id == main.id) stringResource(R.string.no_subcategory, main.name) else s.category?.name.orEmpty()
                    SplitRow(label, s.percentBp, s.amountMinor, currency, subId == id, accent) { subId = if (subId == id) null else id }
                }
                item {
                    // Say which months the graph covers; the ‹ › arrows above move it.
                    Text(
                        Dates.format(graphMonths.first(), "MMM yyyy") + " – " + Dates.format(month, "MMM yyyy"),
                        fontSize = TextSize.caption, color = Color.Gray, modifier = Modifier.padding(start = 16.dp, top = 12.dp),
                    )
                    LineChart(
                        xLabels = graphMonths.map { Dates.format(it, "MMM") },
                        series = listOf(LineSeries(main.name, lineColor, graph)),
                        formatAxis = { Money.compact(it, currency, withSymbol = false) },
                        formatValue = { Money.format(it, currency) },
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        labelEvery = 2,
                    )
                    // Daily average per month (this month: per day so far), to compare months of different length.
                    val now = System.currentTimeMillis()
                    val dailyAverages = graphMonths.mapIndexed { i, m ->
                        val end = Dates.addMonths(m, 1)
                        val days = if (now in m until end) Dates.daysBetween(m, now) + 1 else Dates.daysInMonth(m)
                        Insights.dailyAverage(graph[i], days)
                    }
                    Text(
                        stringResource(R.string.daily_average_per_month), fontSize = TextSize.caption, color = Color.Gray,
                        modifier = Modifier.padding(start = 16.dp),
                    )
                    LineChart(
                        xLabels = graphMonths.map { Dates.format(it, "MMM") },
                        series = listOf(LineSeries(main.name, lineColor, dailyAverages)),
                        formatAxis = { Money.compact(it, currency, withSymbol = false) },
                        formatValue = { Money.format(it, currency) },
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        labelEvery = 2,
                    )
                    HorizontalDivider()
                }
                if (shown.isEmpty()) {
                    item { EmptyState(stringResource(R.string.no_entries_month), "") }
                }
                days.forEach { (day, dayEntries) ->
                    item(key = "day-$day") { DayHeader(day, dayEntries, currency, rates) }
                    items(dayEntries, key = { it.id }) { entry -> EntryRow(ledger, entry, onClick = { entryTarget(ledger, entry)?.let(open) }) }
                }
            }
        }
    }
}

/** "given · 52% · ₹4,200" row of the subcategory table. */
@Composable
private fun SplitRow(label: String, percentBp: Int, amount: Long, currency: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) accent.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = TextSize.item, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text("${(percentBp + 50) / 100}%", fontSize = TextSize.body, color = Color.Gray, textAlign = TextAlign.End, modifier = Modifier.width(64.dp))
        Text(Money.format(amount, currency), fontSize = TextSize.item, textAlign = TextAlign.End, modifier = Modifier.width(130.dp))
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
