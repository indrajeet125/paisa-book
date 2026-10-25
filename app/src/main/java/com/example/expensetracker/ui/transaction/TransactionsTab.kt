package com.example.expensetracker.ui.transaction

import com.example.expensetracker.theme.TextSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavKey
import com.example.expensetracker.R
import kotlinx.coroutines.launch
import com.example.expensetracker.EditTransaction
import com.example.expensetracker.CaptureReview
import com.example.expensetracker.Search
import com.example.expensetracker.domain.money.ExchangeRate
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.money.CurrencyConverter
import com.example.expensetracker.ui.common.SecondCurrency
import com.example.expensetracker.domain.report.Entry
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.domain.report.Reports
import com.example.expensetracker.domain.report.EntryFilter
import com.example.expensetracker.domain.report.filteredBy
import com.example.expensetracker.ui.common.rememberSaveableStringList
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.ChoiceDialog
import com.example.expensetracker.ui.common.Dates
import com.example.expensetracker.ui.common.EmptyState
import com.example.expensetracker.ui.common.ExpenseColor
import com.example.expensetracker.ui.common.IncomeColor
import com.example.expensetracker.ui.common.PeriodNavigator
import com.example.expensetracker.ui.common.TotalsStrip
import com.example.expensetracker.ui.common.WithLedger
import com.example.expensetracker.ui.common.balanceColor

private enum class TransView(val label: Int) {
    DAILY(R.string.daily), CALENDAR(R.string.calendar), WEEKLY(R.string.weekly), MONTHLY(R.string.monthly), SUMMARY(R.string.summary)
}

@Composable
fun TransactionsTab(vm: AppViewModel, open: (NavKey) -> Unit, modifier: Modifier = Modifier) {
    val monthStartDay by vm.viewPrefs.monthStartDay.flow.collectAsStateWithLifecycle()
    val weekStartsMonday by vm.viewPrefs.weekStartsMonday.flow.collectAsStateWithLifecycle()
    val carryOver by vm.viewPrefs.carryOver.flow.collectAsStateWithLifecycle()
    // Starts again on the current month when the month start day changes.
    var month by rememberSaveable(monthStartDay) { mutableLongStateOf(Dates.monthStart(System.currentTimeMillis())) }
    // One page per view, opening on the chosen start view; swipe or tap a tab. Survives rotation.
    val startPage = remember { TransView.entries.indexOfFirst { it.name == vm.viewPrefs.startView.value }.coerceAtLeast(0) }
    val pager = rememberPagerState(initialPage = startPage, pageCount = { TransView.entries.size })
    val scope = rememberCoroutineScope()
    val view = TransView.entries[pager.currentPage]
    val currency by vm.mainCurrency.collectAsStateWithLifecycle()
    val rates by vm.rates.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val pendingCaptures = vm.pendingCaptures.collectAsStateWithLifecycle().value.size
    var showTemplates by remember { mutableStateOf(false) }
    // Account / category filter, applied to every view; empty lists mean "show everything".
    val filterAccounts = rememberSaveableStringList { emptyList() }
    val filterCategories = rememberSaveableStringList { emptyList() }
    val filterTags = rememberSaveableStringList { emptyList() }
    var filterMin by rememberSaveable { mutableStateOf<Long?>(null) }
    var filterMax by rememberSaveable { mutableStateOf<Long?>(null) }
    val filter = EntryFilter(filterAccounts.toSet(), filterCategories.toSet(), filterMin, filterMax, filterTags.toSet())
    var editingFilter by remember { mutableStateOf(false) }
    fun setFilter(f: EntryFilter) {
        filterAccounts.clear(); filterAccounts.addAll(f.accountIds)
        filterCategories.clear(); filterCategories.addAll(f.categoryIds)
        filterMin = f.minMinor; filterMax = f.maxMinor
        filterTags.clear(); filterTags.addAll(f.tags)
    }

    if (showTemplates) {
        ChoiceDialog(
            stringResource(R.string.templates), bookmarks, { it.name }, { open(EditTransaction(templateId = it.id)) }, { showTemplates = false },
            footer = {
                if (bookmarks.isEmpty()) {
                    Text(stringResource(R.string.templates_empty_hint), fontSize = TextSize.caption, color = Color.Gray)
                }
            },
        )
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            FloatingActionButton(onClick = { open(EditTransaction()) }, containerColor = ExpenseColor) {
                Text("+", fontSize = TextSize.display, color = Color.White)
            }
        },
    ) { padding ->
        WithLedger(vm, Modifier.padding(padding)) { ledger ->
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val label = if (view == TransView.MONTHLY) Dates.format(month, "yyyy") else Dates.periodLabel(month)
                    val step = if (view == TransView.MONTHLY) 12 else 1
                    // The period takes the free space and shortens with "…", so the buttons never wrap.
                    PeriodNavigator(label, { month = Dates.addMonths(month, -step) }, { month = Dates.addMonths(month, step) }, Modifier.weight(1f))
                    TextButton(onClick = { showTemplates = true }) { Text("☆", fontSize = TextSize.heading) }
                    TextButton(onClick = { open(Search) }) { Text("🔍", fontSize = TextSize.title) }
                    TextButton(onClick = { editingFilter = true }) {
                        Text(stringResource(R.string.filter), color = if (filter.isActive) ExpenseColor else MaterialTheme.colorScheme.primary, maxLines = 1)
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    TransView.entries.forEach { v ->
                        TextButton(
                            onClick = { scope.launch { pager.animateScrollToPage(v.ordinal) } },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 2.dp),
                        ) {
                            Text(
                                stringResource(v.label),
                                color = if (v == view) ExpenseColor else Color.Gray,
                                fontWeight = if (v == view) FontWeight.Bold else FontWeight.Normal,
                                fontSize = TextSize.body, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                HorizontalDivider()
                // Auto-captured payments waiting: one tap to the review list.
                if (pendingCaptures > 0) {
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.tertiaryContainer)
                            .clickable { open(CaptureReview()) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "📥 " + stringResource(R.string.capture_daily_title, pendingCaptures), fontSize = TextSize.body,
                            color = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.weight(1f),
                        )
                        Text("›", fontSize = TextSize.title, color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                }
                if (filter.isActive) {
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer).padding(start = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.filter_on, filter.selectedCount), fontSize = TextSize.body,
                            modifier = Modifier.weight(1f).clickable { editingFilter = true },
                        )
                        TextButton(onClick = { setFilter(EntryFilter()) }) { Text(stringResource(R.string.clear_filter)) }
                    }
                }
                HorizontalPager(pager, Modifier.fillMaxSize(), key = { it }) { page ->
                    Column(Modifier.fillMaxSize()) {
                        when (TransView.entries[page]) {
                            TransView.DAILY -> DailyView(ledger, month, filter, currency, rates, open, carryOver)
                            TransView.CALENDAR -> CalendarView(ledger, month, filter, currency, rates, open, carryOver, weekStartsMonday)
                            TransView.WEEKLY -> WeeklyView(ledger, month, filter, currency, rates)
                            TransView.MONTHLY -> MonthlyView(ledger, month, filter, currency, rates) {
                                month = it
                                scope.launch { pager.animateScrollToPage(TransView.DAILY.ordinal) }
                            }
                            TransView.SUMMARY -> SummaryView(vm, ledger, month, filter, currency, rates)
                        }
                    }
                }
                if (editingFilter) {
                    FilterDialog(ledger, filter, onApply = ::setFilter, onDismiss = { editingFilter = false })
                }
            }
        }
    }
}

private fun monthEntries(ledger: Ledger, month: Long, filter: EntryFilter) =
    Reports.entries(ledger, month, Dates.addMonths(month, 1)).filteredBy(ledger, filter)

@Composable
internal fun PeriodTotals(entries: List<Entry>, currency: String, rates: List<ExchangeRate>, carried: Long? = null) {
    val totals = Reports.totals(entries, currency, rates)
    TotalsStrip(
        listOf(
            Triple(stringResource(R.string.income), Money.format(totals.incomeMinor, currency, withSymbol = false), IncomeColor),
            Triple(stringResource(R.string.expenses), Money.format(totals.expenseMinor, currency, withSymbol = false), ExpenseColor),
            Triple(stringResource(R.string.total), Money.format(totals.netMinor, currency, withSymbol = false), MaterialTheme.colorScheme.onSurface),
        )
    )
    // Second currency: the same totals converted with the manual rates.
    SecondCurrency.code?.takeIf { it != currency }?.let { second ->
        val parts = listOf(totals.incomeMinor, totals.expenseMinor, totals.netMinor).map { CurrencyConverter.convert(it, currency, second, rates) }
        Text(
            if (parts.any { it == null }) stringResource(R.string.second_currency_no_rate, currency, second)
            else "≈ " + parts.joinToString(" · ") { Money.format(it!!, second) },
            fontSize = TextSize.caption, color = Color.Gray, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
        )
    }
    // Carry-over: what was left from all earlier months, and the balance including this month.
    carried?.let { before ->
        Text(
            stringResource(R.string.carried_over, Money.format(before, currency), Money.format(before + totals.netMinor, currency)),
            fontSize = TextSize.caption, color = Color.Gray, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
    if (totals.unconverted > 0) {
        Text(
            stringResource(R.string.unconverted_hint, totals.unconverted),
            fontSize = TextSize.caption, color = Color.Gray, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
}

/** Net of everything before [month] (same filter), or null when carry-over is off. */
private fun carriedInto(ledger: Ledger, month: Long, filter: EntryFilter, currency: String, rates: List<ExchangeRate>, on: Boolean): Long? =
    if (!on) null else Reports.totals(Reports.entries(ledger, to = month).filteredBy(ledger, filter), currency, rates).netMinor

@Composable
private fun DailyView(
    ledger: Ledger, month: Long, filter: EntryFilter, currency: String, rates: List<ExchangeRate>, open: (NavKey) -> Unit, carryOver: Boolean,
) {
    val entries = remember(ledger, month, filter) { monthEntries(ledger, month, filter) }
    val carried = remember(ledger, month, filter, currency, rates, carryOver) { carriedInto(ledger, month, filter, currency, rates, carryOver) }
    PeriodTotals(entries, currency, rates, carried)
    if (entries.isEmpty()) {
        EmptyState(stringResource(R.string.no_entries_month), stringResource(R.string.no_entries_month_hint))
        return
    }
    val days = remember(entries) { entries.groupBy { Dates.dayStart(it.date) }.toList() }
    LazyColumn(Modifier.fillMaxSize()) {
        days.forEach { (day, dayEntries) ->
            item(key = "day-$day") { DayHeader(day, dayEntries, currency, rates) }
            items(dayEntries, key = { it.id }) { entry ->
                EntryRow(ledger, entry, onClick = { entryTarget(ledger, entry)?.let(open) })
            }
        }
    }
}

@Composable
internal fun DayHeader(day: Long, entries: List<Entry>, currency: String, rates: List<ExchangeRate>) {
    val totals = Reports.totals(entries, currency, rates)
    val weekday = Dates.dayOfWeek(day)
    val badge = when (weekday) {
        java.util.Calendar.SATURDAY -> IncomeColor
        java.util.Calendar.SUNDAY -> ExpenseColor
        else -> Color.Gray
    }
    Column {
        HorizontalDivider(thickness = 6.dp, color = MaterialTheme.colorScheme.surfaceVariant)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Dates.format(day, "dd"), fontSize = TextSize.heading, fontWeight = FontWeight.Bold)
            Text(
                Dates.format(day, "EEE"),
                color = Color.White,
                fontSize = TextSize.caption,
                modifier = Modifier.padding(horizontal = 6.dp).clip(RoundedCornerShape(4.dp)).background(badge)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
            Text(Dates.format(day, "MM.yyyy"), fontSize = TextSize.caption, color = Color.Gray)
            Spacer(Modifier.weight(1f))
            Text(Money.format(totals.incomeMinor, currency), color = IncomeColor, fontSize = TextSize.body)
            Spacer(Modifier.width(12.dp))
            Text(Money.format(totals.expenseMinor, currency), color = ExpenseColor, fontSize = TextSize.body)
        }
        HorizontalDivider()
    }
}

@Composable
private fun CalendarView(
    ledger: Ledger, month: Long, filter: EntryFilter, currency: String, rates: List<ExchangeRate>, open: (NavKey) -> Unit,
    carryOver: Boolean, @Suppress("UNUSED_PARAMETER") weekStartsMonday: Boolean, // a change redraws the grid
) {
    val entries = remember(ledger, month, filter) { monthEntries(ledger, month, filter) }
    var selectedDay by remember(month) { mutableStateOf<Long?>(null) }
    val carried = remember(ledger, month, filter, currency, rates, carryOver) { carriedInto(ledger, month, filter, currency, rates, carryOver) }
    PeriodTotals(entries, currency, rates, carried)
    // Cells are real dates, so a month that starts on the 25th runs 25 … 24; null = blank before day one.
    val byDay = remember(entries) { entries.groupBy { Dates.dayStart(it.date) } }
    val cells: List<Long?> = List(Dates.weekdayIndex(month)) { null } + (0 until Dates.daysInMonth(month)).map { Dates.addDays(month, it) }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth()) {
                val names = java.text.DateFormatSymbols.getInstance().shortWeekdays
                Dates.weekdayOrder().map { names[it] }.forEach {
                    Text(it, Modifier.weight(1f).padding(4.dp), fontSize = TextSize.caption, color = Color.Gray)
                }
            }
        }
        items(cells.chunked(7)) { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { dayMillis ->
                    val totals = byDay[dayMillis]?.let { Reports.totals(it, currency, rates) }
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(0.8f)
                            .padding(1.dp)
                            .background(
                                if (dayMillis != null && dayMillis == selectedDay) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            )
                            .clickable(enabled = dayMillis != null) { selectedDay = dayMillis },
                    ) {
                        if (dayMillis != null) {
                            Column(Modifier.padding(3.dp)) {
                                Text("${Dates.dayOfMonth(dayMillis)}", fontSize = TextSize.caption)
                                if (totals != null && totals.incomeMinor > 0) {
                                    Text(Money.format(totals.incomeMinor, currency, false), fontSize = TextSize.tiny, color = IncomeColor, maxLines = 1)
                                }
                                if (totals != null && totals.expenseMinor > 0) {
                                    Text(Money.format(totals.expenseMinor, currency, false), fontSize = TextSize.tiny, color = ExpenseColor, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        val dayEntries = selectedDay?.let { d -> entries.filter { Dates.dayStart(it.date) == d } }.orEmpty()
        items(dayEntries, key = { it.id }) { entry ->
            EntryRow(ledger, entry, onClick = { entryTarget(ledger, entry)?.let(open) })
        }
    }
}

@Composable
private fun MonthlyView(ledger: Ledger, month: Long, filter: EntryFilter, currency: String, rates: List<ExchangeRate>, onOpenMonth: (Long) -> Unit) {
    val year = Dates.yearStart(month)
    val yearEntries = remember(ledger, year, filter) { Reports.entries(ledger, year, Dates.addYears(year, 1)).filteredBy(ledger, filter) }
    PeriodTotals(yearEntries, currency, rates)
    LazyColumn(Modifier.fillMaxSize()) {
        items((0 until 12).map { Dates.addMonths(year, it) }) { m ->
            val totals = Reports.totals(yearEntries.filter { it.date >= m && it.date < Dates.addMonths(m, 1) }, currency, rates)
            Row(
                Modifier.fillMaxWidth().clickable { onOpenMonth(m) }.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Dates.format(m, "MMM"), fontSize = TextSize.item, modifier = Modifier.width(60.dp))
                Text(Money.format(totals.incomeMinor, currency), color = IncomeColor, fontSize = TextSize.body, modifier = Modifier.weight(1f))
                Text(Money.format(totals.expenseMinor, currency), color = ExpenseColor, fontSize = TextSize.body, modifier = Modifier.weight(1f))
                Text(Money.format(totals.netMinor, currency), color = balanceColor(totals.netMinor), fontSize = TextSize.body)
            }
            HorizontalDivider()
        }
    }
}
