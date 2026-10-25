package com.example.expensetracker.ui.transaction

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.expensetracker.R
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.BillLine
import com.example.expensetracker.domain.report.ItemizedBill
import com.example.expensetracker.theme.TextSize
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.AccountPickerPanel
import com.example.expensetracker.ui.common.BackTopBar
import com.example.expensetracker.ui.common.DateTimeRow
import com.example.expensetracker.ui.common.EmptyState
import com.example.expensetracker.ui.common.ExpenseColor
import com.example.expensetracker.ui.common.FormRow
import com.example.expensetracker.ui.common.FormTextRow
import com.example.expensetracker.ui.common.FormValue
import com.example.expensetracker.ui.common.WithLedger

/** One line while it is being typed: the amount stays text until saving. */
private data class LineInput(val name: String = "", val amount: String = "", val categoryId: String? = null)

/**
 * A personal bill split into lines with their own categories (rice → Groceries, soap →
 * Household). Saves one expense per line, same date and account, linked by a tag.
 */
@Composable
fun ItemizedBillScreen(vm: AppViewModel, onBack: () -> Unit) {
    val res = LocalResources.current
    Scaffold(topBar = { BackTopBar(stringResource(R.string.itemized_bill), onBack) }) { padding ->
        WithLedger(vm, Modifier.padding(padding)) { ledger ->
            val accounts = ledger.accounts.filter { !it.archived }
            if (accounts.isEmpty()) {
                EmptyState(stringResource(R.string.add_account_first), stringResource(R.string.add_account_first_hint))
                return@WithLedger
            }
            var shop by rememberSaveable { mutableStateOf("") }
            var date by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
            var accountId by rememberSaveable { mutableStateOf(accounts.first().id) }
            val lines = remember { mutableStateListOf(LineInput(), LineInput()) }
            var pickingAccount by remember { mutableStateOf(false) }
            var pickingCategoryFor by remember { mutableStateOf<Int?>(null) }
            var error by remember { mutableStateOf<String?>(null) }
            var scannedTotal by remember { mutableStateOf<Long?>(null) }
            val currency = ledger.account(accountId)?.currency ?: "INR"
            // Lines the user left completely empty are ignored.
            // Receipt scan: read on the phone, then every line waits here for review (and a category).
            val scanPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                if (uri != null) vm.scanReceipt(uri, currency) { receipt ->
                    lines.clear()
                    receipt.items.forEach { (name, minor) -> lines.add(LineInput(name, Money.toPlain(minor, currency))) }
                    if (receipt.extraMinor > 0) lines.add(LineInput(res.getString(R.string.bill_tax_extra), Money.toPlain(receipt.extraMinor, currency)))
                    if (lines.isEmpty()) lines.add(LineInput())
                    if (shop.isBlank()) shop = receipt.merchant.orEmpty()
                    scannedTotal = receipt.totalMinor
                }
            }
            val parsed = lines
                .filter { it.name.isNotBlank() || it.amount.isNotBlank() || it.categoryId != null }
                .map { BillLine(it.name, Money.parse(it.amount, currency) ?: 0, it.categoryId) }

            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                OutlinedButton(
                    onClick = { scanPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) { Text("📷 " + stringResource(R.string.scan_receipt)) }
                FormTextRow(stringResource(R.string.bill_shop), shop, { shop = it }, ExpenseColor)
                DateTimeRow(stringResource(R.string.date), date, { date = it }, ExpenseColor)
                FormRow(stringResource(R.string.account), ExpenseColor, onClick = { pickingAccount = true }) {
                    FormValue(ledger.account(accountId)?.name)
                }
                lines.forEachIndexed { i, line ->
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            line.name, { lines[i] = line.copy(name = it) }, Modifier.weight(1.3f),
                            label = { Text(stringResource(R.string.bill_item)) }, singleLine = true,
                        )
                        Spacer(Modifier.width(6.dp))
                        OutlinedTextField(
                            line.amount, { lines[i] = line.copy(amount = it) }, Modifier.weight(1f),
                            label = { Text(stringResource(R.string.amount)) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                        TextButton(onClick = { if (lines.size > 1) lines.removeAt(i) }) { Text("✕") }
                    }
                    val category = ledger.category(line.categoryId)
                    TextButton(onClick = { pickingCategoryFor = i }, modifier = Modifier.padding(start = 8.dp)) {
                        Text(category?.let { "${ledger.rootCategory(it.id)?.icon.orEmpty()} ${it.name}" } ?: stringResource(R.string.choose_category))
                    }
                }
                TextButton(onClick = { lines.add(LineInput()) }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text("+ " + stringResource(R.string.bill_add_line))
                }
                Text(
                    stringResource(R.string.bill_total, Money.format(ItemizedBill.total(parsed), currency)),
                    fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                // After a scan: compare with the total printed on the receipt.
                scannedTotal?.let { printed ->
                    val ok = printed == ItemizedBill.total(parsed)
                    Text(
                        stringResource(if (ok) R.string.receipt_total_matches else R.string.receipt_total_differs, Money.format(printed, currency)),
                        color = if (ok) Color.Gray else ExpenseColor, fontSize = TextSize.body, modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                error?.let { Text(it, color = ExpenseColor, fontSize = TextSize.body, modifier = Modifier.padding(horizontal = 16.dp)) }
                Button(
                    onClick = {
                        val problems = ItemizedBill.problems(parsed)
                        error = when {
                            ItemizedBill.Problem.NO_LINES in problems -> res.getString(R.string.bill_no_lines)
                            ItemizedBill.Problem.AMOUNT in problems -> res.getString(R.string.err_amount)
                            ItemizedBill.Problem.CATEGORY in problems -> res.getString(R.string.err_choose_category)
                            else -> null
                        }
                        if (error == null) {
                            val tag = "bill-" + (System.currentTimeMillis() % 100_000)
                            vm.saveTransactions(ItemizedBill.entries(parsed, shop, date, accountId, currency, tag), onSuccess = onBack)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ExpenseColor),
                ) { Text(stringResource(R.string.save), color = Color.White) }
            }

            if (pickingAccount) {
                AccountPickerPanel(stringResource(R.string.tab_accounts), accounts, accountId, ExpenseColor, { accountId = it.id }, { pickingAccount = false })
            }
            pickingCategoryFor?.let { i ->
                CategoryPicker(
                    vm, ledger, CategoryKind.EXPENSE,
                    onPick = { id -> if (i < lines.size) lines[i] = lines[i].copy(categoryId = id) },
                    onDismiss = { pickingCategoryFor = null }, selectedId = lines.getOrNull(i)?.categoryId,
                )
            }
        }
    }
}
