package com.example.expensetracker.ui.transaction

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavKey
import com.example.expensetracker.R
import kotlinx.coroutines.launch
import com.example.expensetracker.EditTransaction
import com.example.expensetracker.Search
import com.example.expensetracker.domain.money.ExchangeRate
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.Entry
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.domain.report.Reports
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

private enum class TransView(val label: Int) { DAILY(R.string.daily), CALENDAR(R.string.calendar), MONTHLY(R.string.monthly) }

@Composable
fun TransactionsTab(vm: AppViewModel, open: (NavKey) -> Unit, modifier: Modifier = Modifier) {
    var month by rememberSaveable { mutableLongStateOf(Dates.monthStart(System.currentTimeMillis())) }
    // One page per view; swipe or tap a tab. The pager state survives rotation.
    val pager = rememberPagerState(pageCount = { TransView.entries.size })
    val scope = rememberCoroutineScope()
    val view = TransView.entries[pager.currentPage]
    val currency by vm.mainCurrency.collectAsStateWithLifecycle()
    val rates by vm.rates.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    var showTemplates by remember { mutableStateOf(false) }

    if (showTemplates) {
        ChoiceDialog(
            stringResource(R.string.templates), bookmarks, { it.name }, { open(EditTransaction(templateId = it.id)) }, { showTemplates = false },
            footer = {
                if (bookmarks.isEmpty()) {
                    Text(stringResource(R.string.templates_empty_hint), fontSize = 12.sp, color = Color.Gray)
                }
            },
        )
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            FloatingActionButton(onClick = { open(EditTransaction()) }, containerColor = ExpenseColor) {
                Text("+", fontSize = 28.sp, color = Color.White)
            }
        },
    ) { padding ->
        WithLedger(vm, Modifier.padding(padding)) { ledger ->
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val label = if (view == TransView.MONTHLY) Dates.format(month, "yyyy") else Dates.format(month, "MMM yyyy")
                    val step = if (view == TransView.MONTHLY) 12 else 1
                    PeriodNavigator(label, { month = Dates.addMonths(month, -step) }, { month = Dates.addMonths(month, step) })
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { showTemplates = true }) { Text("☆", fontSize = 22.sp) }
                    TextButton(onClick = { open(Search) }) { Text("🔍", fontSize = 20.sp) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TransView.entries.forEach { v ->
                        TextButton(onClick = { scope.launch { pager.animateScrollToPage(v.ordinal) } }) {
                            Text(
                                stringResource(v.label),
                                color = if (v == view) ExpenseColor else Color.Gray,
                                fontWeight = if (v == view) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
                HorizontalDivider()
                HorizontalPager(pager, Modifier.fillMaxSize(), key = { it }) { page ->
                    Column(Modifier.fillMaxSize()) {
                        when (TransView.entries[page]) {
                            TransView.DAILY -> DailyView(ledger, month, currency, rates, open)
                            TransView.CALENDAR -> CalendarView(ledger, month, currency, rates, open)
                            TransView.MONTHLY -> MonthlyView(ledger, month, currency, rates) {
                                month = it
                                scope.launch { pager.animateScrollToPage(TransView.DAILY.ordinal) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodTotals(entries: List<Entry>, currency: String, rates: List<ExchangeRate>) {
    val totals = Reports.totals(entries, currency, rates)
    TotalsStrip(
        listOf(
            Triple(stringResource(R.string.income), Money.format(totals.incomeMinor, currency, withSymbol = false), IncomeColor),
            Triple(stringResource(R.string.expenses), Money.format(totals.expenseMinor, currency, withSymbol = false), ExpenseColor),
            Triple(stringResource(R.string.total), Money.format(totals.netMinor, currency, withSymbol = false), MaterialTheme.colorScheme.onSurface),
        )
    )
    if (totals.unconverted > 0) {
        Text(
            stringResource(R.string.unconverted_hint, totals.unconverted),
            fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun DailyView(ledger: Ledger, month: Long, currency: String, rates: List<ExchangeRate>, open: (NavKey) -> Unit) {
    val entries = remember(ledger, month) { Reports.entries(ledger, month, Dates.addMonths(month, 1)) }
    PeriodTotals(entries, currency, rates)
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
private fun DayHeader(day: Long, entries: List<Entry>, currency: String, rates: List<ExchangeRate>) {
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
            Text(Dates.format(day, "dd"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(
                Dates.format(day, "EEE"),
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 6.dp).clip(RoundedCornerShape(4.dp)).background(badge)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
            Text(Dates.format(day, "MM.yyyy"), fontSize = 12.sp, color = Color.Gray)
            Spacer(Modifier.weight(1f))
            Text(Money.format(totals.incomeMinor, currency), color = IncomeColor, fontSize = 13.sp)
            Spacer(Modifier.width(12.dp))
            Text(Money.format(totals.expenseMinor, currency), color = ExpenseColor, fontSize = 13.sp)
        }
        HorizontalDivider()
    }
}

@Composable
private fun CalendarView(ledger: Ledger, month: Long, currency: String, rates: List<ExchangeRate>, open: (NavKey) -> Unit) {
    val entries = remember(ledger, month) { Reports.entries(ledger, month, Dates.addMonths(month, 1)) }
    var selectedDay by remember(month) { mutableStateOf<Long?>(null) }
    PeriodTotals(entries, currency, rates)
    val byDay = remember(entries) { entries.groupBy { Dates.dayOfMonth(it.date) } }
    val leadingBlanks = Dates.dayOfWeek(month) - 1
    val cells = List(leadingBlanks) { 0 } + (1..Dates.daysInMonth(month)).toList()

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth()) {
                java.text.DateFormatSymbols.getInstance().shortWeekdays.drop(1).take(7).forEach {
                    Text(it, Modifier.weight(1f).padding(4.dp), fontSize = 12.sp, color = Color.Gray)
                }
            }
        }
        items(cells.chunked(7)) { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    val dayMillis = if (day == 0) null else Dates.addDays(month, day - 1)
                    val totals = byDay[day]?.let { Reports.totals(it, currency, rates) }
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
                        if (day != 0) {
                            Column(Modifier.padding(3.dp)) {
                                Text("$day", fontSize = 12.sp)
                                if (totals != null && totals.incomeMinor > 0) {
                                    Text(Money.format(totals.incomeMinor, currency, false), fontSize = 9.sp, color = IncomeColor, maxLines = 1)
                                }
                                if (totals != null && totals.expenseMinor > 0) {
                                    Text(Money.format(totals.expenseMinor, currency, false), fontSize = 9.sp, color = ExpenseColor, maxLines = 1)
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
private fun MonthlyView(ledger: Ledger, month: Long, currency: String, rates: List<ExchangeRate>, onOpenMonth: (Long) -> Unit) {
    val year = Dates.yearStart(month)
    val yearEntries = remember(ledger, year) { Reports.entries(ledger, year, Dates.addYears(year, 1)) }
    PeriodTotals(yearEntries, currency, rates)
    LazyColumn(Modifier.fillMaxSize()) {
        items((0 until 12).map { Dates.addMonths(year, it) }) { m ->
            val totals = Reports.totals(yearEntries.filter { it.date >= m && it.date < Dates.addMonths(m, 1) }, currency, rates)
            Row(
                Modifier.fillMaxWidth().clickable { onOpenMonth(m) }.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Dates.format(m, "MMM"), fontSize = 16.sp, modifier = Modifier.width(60.dp))
                Text(Money.format(totals.incomeMinor, currency), color = IncomeColor, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(Money.format(totals.expenseMinor, currency), color = ExpenseColor, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(Money.format(totals.netMinor, currency), color = balanceColor(totals.netMinor), fontSize = 13.sp)
            }
            HorizontalDivider()
        }
    }
}
