package com.example.expensetracker.ui.tools

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.expensetracker.R
import com.example.expensetracker.domain.csv.CsvColumns
import com.example.expensetracker.domain.csv.CsvImport
import com.example.expensetracker.domain.csv.CsvRow
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.theme.TextSize
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.AccountPickerPanel
import com.example.expensetracker.ui.common.BackTopBar
import com.example.expensetracker.ui.common.ChoiceDialog
import com.example.expensetracker.ui.common.Dates
import com.example.expensetracker.ui.common.EmptyState
import com.example.expensetracker.ui.common.ExpenseColor
import com.example.expensetracker.ui.common.FieldRow
import com.example.expensetracker.ui.common.IncomeColor
import com.example.expensetracker.ui.common.WithLedger
import com.example.expensetracker.ui.transaction.CategoryPicker

/**
 * Import a bank statement or another app's export (CSV): pick the file, check the guessed
 * columns, choose the account and categories, see what will be added, then import all at once.
 * Rows already in the app and rows that cannot be read are skipped. Nothing leaves the phone.
 */
@Composable
fun ImportCsvScreen(vm: AppViewModel, onBack: () -> Unit) {
    val res = LocalResources.current
    var table by remember { mutableStateOf<List<List<String>>?>(null) }
    var columns by remember { mutableStateOf(CsvColumns()) }
    var unreadable by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.readCsvFile(uri) { text ->
            val parsed = text?.let { CsvImport.parse(it) }?.takeIf { it.size >= 2 }
            unreadable = parsed == null
            table = parsed
            columns = parsed?.let { CsvImport.guessColumns(it[0]) } ?: CsvColumns()
        }
    }

    Scaffold(topBar = { BackTopBar(stringResource(R.string.import_csv), onBack) }) { padding ->
        WithLedger(vm, Modifier.padding(padding)) { ledger ->
            val accounts = ledger.accounts.filter { !it.archived }
            var accountId by remember { mutableStateOf(accounts.firstOrNull()?.id) }
            val currency = ledger.account(accountId)?.currency ?: "INR"
            fun lastMain(kind: CategoryKind) = ledger.categories.filter { it.kind == kind && it.parentId == null }.maxByOrNull { it.sortOrder }?.id
            var expenseCategory by remember { mutableStateOf(lastMain(CategoryKind.EXPENSE)) }
            var incomeCategory by remember { mutableStateOf(lastMain(CategoryKind.INCOME)) }
            var choosing by remember { mutableStateOf<String?>(null) }
            val rows = remember(table, columns, currency, ledger) {
                table?.let { CsvImport.rows(it, columns, currency, ledger.transactions) }.orEmpty()
            }
            val toImport = rows.count { it.importable }

            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.import_csv_hint), fontSize = TextSize.caption, color = Color.Gray, modifier = Modifier.padding(top = 8.dp))
                OutlinedButton(
                    onClick = { picker.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel", "*/*")) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                ) { Text("📂 " + stringResource(R.string.choose_file)) }
                if (unreadable) Text(stringResource(R.string.import_unreadable), color = ExpenseColor)
                val header = table?.firstOrNull()
                if (header == null) {
                    EmptyState(stringResource(R.string.import_csv), stringResource(R.string.import_csv_empty))
                    return@Column
                }
                fun columnName(i: Int?) = i?.let { header.getOrNull(it) } ?: res.getString(R.string.none)
                FieldRow(stringResource(R.string.col_date), columnName(columns.date), { choosing = "date" })
                FieldRow(stringResource(R.string.col_description), columnName(columns.description), { choosing = "description" })
                if (columns.debit != null || columns.credit != null) {
                    FieldRow(stringResource(R.string.col_money_out), columnName(columns.debit), { choosing = "debit" })
                    FieldRow(stringResource(R.string.col_money_in), columnName(columns.credit), { choosing = "credit" })
                } else {
                    FieldRow(stringResource(R.string.col_amount), columnName(columns.amount), { choosing = "amount" })
                }
                FieldRow(stringResource(R.string.account), ledger.account(accountId)?.name ?: stringResource(R.string.choose), { choosing = "account" })
                FieldRow(stringResource(R.string.expenses), ledger.category(expenseCategory)?.let { "${it.icon} ${it.name}" } ?: stringResource(R.string.choose), { choosing = "expenseCategory" })
                FieldRow(stringResource(R.string.income), ledger.category(incomeCategory)?.let { "${it.icon} ${it.name}" } ?: stringResource(R.string.choose), { choosing = "incomeCategory" })
                Text(
                    stringResource(R.string.import_summary, toImport, rows.count { it.duplicate }, rows.count { it.problem != null }),
                    fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp),
                )
                Button(
                    enabled = toImport > 0 && accountId != null && expenseCategory != null && incomeCategory != null,
                    onClick = {
                        vm.saveTransactions(
                            CsvImport.entries(rows, accountId!!, currency, expenseCategory!!, incomeCategory!!),
                            onSuccess = { vm.message(com.example.expensetracker.i18n.text(R.string.csv_import_done, toImport)); onBack() },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.import_n, toImport)) }
                LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
                    items(rows.take(200), key = { it.line }) { row -> PreviewRow(row, currency) }
                }
            }

            when (choosing) {
                "date", "description", "amount", "debit", "credit" -> {
                    val header = table?.firstOrNull().orEmpty()
                    ChoiceDialog(
                        stringResource(R.string.choose_column), listOf(-1) + header.indices.toList(),
                        { if (it < 0) res.getString(R.string.none) else header[it] },
                        { i ->
                            val v = i.takeIf { it >= 0 }
                            columns = when (choosing) {
                                "date" -> columns.copy(date = v)
                                "description" -> columns.copy(description = v)
                                "amount" -> columns.copy(amount = v)
                                "debit" -> columns.copy(debit = v)
                                else -> columns.copy(credit = v)
                            }
                        },
                        { choosing = null },
                    )
                }
                "account" -> AccountPickerPanel(stringResource(R.string.tab_accounts), accounts, accountId, ExpenseColor, { accountId = it.id }, { choosing = null })
                "expenseCategory" -> CategoryPicker(vm, ledger, CategoryKind.EXPENSE, onPick = { expenseCategory = it }, onDismiss = { choosing = null }, selectedId = expenseCategory)
                "incomeCategory" -> CategoryPicker(vm, ledger, CategoryKind.INCOME, onPick = { incomeCategory = it }, onDismiss = { choosing = null }, selectedId = incomeCategory)
            }
        }
    }
}

@Composable
private fun PreviewRow(row: CsvRow, currency: String) {
    val status = when {
        row.problem == CsvRow.Problem.DATE -> stringResource(R.string.import_bad_date)
        row.problem == CsvRow.Problem.AMOUNT -> stringResource(R.string.import_bad_amount)
        row.duplicate -> stringResource(R.string.import_already_there)
        else -> null
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(row.description.ifBlank { "—" }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = TextSize.body)
            Text(
                listOfNotNull(row.date?.let { Dates.format(it, "dd MMM yyyy") }, status, "#${row.line}").joinToString(" · "),
                fontSize = TextSize.caption, color = if (status != null) Color.Gray else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        row.amountMinor?.let {
            val out = row.type == TransactionType.EXPENSE
            Text(
                (if (out) "−" else "+") + Money.format(it, currency), fontSize = TextSize.body,
                color = if (status != null) Color.Gray else if (out) ExpenseColor else IncomeColor,
            )
        }
    }
    HorizontalDivider()
}
