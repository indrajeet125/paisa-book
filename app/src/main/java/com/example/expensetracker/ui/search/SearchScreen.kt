package com.example.expensetracker.ui.search

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavKey
import com.example.expensetracker.R
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.report.Entry
import com.example.expensetracker.domain.report.Reports
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.BackTopBar
import com.example.expensetracker.ui.common.EmptyState
import com.example.expensetracker.ui.common.WithLedger
import com.example.expensetracker.ui.transaction.EntryRow
import com.example.expensetracker.ui.transaction.entryTarget

private enum class SearchFilter(val label: Int, val matches: (Entry) -> Boolean) {
    ALL(R.string.filter_all, { true }),
    INCOME(R.string.income, { it is Entry.Personal && it.transaction.type == TransactionType.INCOME }),
    EXPENSE(R.string.expense, { it is Entry.Personal && it.transaction.type == TransactionType.EXPENSE }),
    TRANSFER(R.string.transfer, { it is Entry.Personal && it.transaction.type == TransactionType.TRANSFER }),
    SHARED(R.string.filter_shared, { it is Entry.Shared }),
    PAYMENTS(R.string.filter_payments, { it is Entry.Payment }),
}

/** Search notes, descriptions, categories, accounts, people and amounts across all history. */
@Composable
fun SearchScreen(vm: AppViewModel, open: (NavKey) -> Unit, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(SearchFilter.ALL) }
    Scaffold(topBar = { BackTopBar(stringResource(R.string.search), onBack) }) { padding ->
        WithLedger(vm, Modifier.padding(padding)) { ledger ->
            val results = remember(ledger, query, filter) { Reports.search(ledger, query).filter(filter.matches) }
            Column(Modifier.padding(padding).fillMaxSize()) {
                OutlinedTextField(
                    query, { query = it }, label = { Text(stringResource(R.string.search_hint)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                    SearchFilter.entries.forEach { f ->
                        FilterChip(filter == f, { filter = f }, label = { Text(stringResource(f.label)) }, modifier = Modifier.padding(4.dp))
                    }
                }
                when {
                    query.isBlank() -> EmptyState(stringResource(R.string.search_title), stringResource(R.string.search_title_hint))
                    results.isEmpty() -> EmptyState(stringResource(R.string.no_matches), stringResource(R.string.no_matches_hint))
                    else -> LazyColumn(Modifier.fillMaxSize()) {
                        items(results, key = { it.id }) { entry ->
                            EntryRow(ledger, entry, onClick = { entryTarget(ledger, entry)?.let(open) }, showDate = true)
                        }
                    }
                }
            }
        }
    }
}
