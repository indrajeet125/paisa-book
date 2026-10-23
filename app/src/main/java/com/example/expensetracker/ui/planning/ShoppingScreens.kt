package com.example.expensetracker.ui.planning

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.example.expensetracker.R
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.expensetracker.domain.report.DeadlineStatus
import com.example.expensetracker.domain.report.ShoppingDeadlines
import com.example.expensetracker.ui.common.DatePickDialog
import com.example.expensetracker.ui.common.Dates
import com.example.expensetracker.ui.common.FieldRow
import com.example.expensetracker.ui.common.TimePickDialog
import com.example.expensetracker.ShoppingListDetail
import com.example.expensetracker.domain.model.ShoppingItem
import com.example.expensetracker.domain.model.ShoppingList
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.Shopping
import com.example.expensetracker.domain.report.ShoppingSummary
import com.example.expensetracker.theme.TextSize
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.BackTopBar
import com.example.expensetracker.ui.common.ConfirmDialog
import com.example.expensetracker.ui.common.EmptyState
import com.example.expensetracker.ui.common.ExpenseColor
import com.example.expensetracker.ui.common.IncomeColor

/** All shopping lists with their totals. */
@Composable
fun ShoppingListsScreen(vm: AppViewModel, open: (NavKey) -> Unit, onBack: () -> Unit) {
    val lists by vm.shoppingLists.collectAsStateWithLifecycle()
    val items by vm.shoppingItems.collectAsStateWithLifecycle()
    val currency by vm.mainCurrency.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    val summaries = remember(lists, items) { lists.map { Shopping.summary(it, items) }.sortedBy { it.allDone } }

    Scaffold(
        topBar = { BackTopBar(stringResource(R.string.shopping_lists), onBack) },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = { adding = true }) { Text("+ " + stringResource(R.string.new_list)) } },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            if (summaries.isEmpty()) item { EmptyState(stringResource(R.string.no_lists), stringResource(R.string.no_lists_hint)) }
            items(summaries, key = { it.list.id }) { s ->
                Column(Modifier.fillMaxWidth().clickable { open(ShoppingListDetail(s.list.id)) }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🛒 " + s.list.name, fontSize = TextSize.item, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text(stringResource(R.string.list_total, Money.format(s.totalMinor, s.list.currency)), fontSize = TextSize.body)
                    }
                    Text(stringResource(R.string.items_done, s.doneCount, s.itemCount), fontSize = TextSize.caption, color = Color.Gray)
                    BudgetLine(s)
                    DeadlineLine(s)
                }
                HorizontalDivider()
            }
            item { Spacer(Modifier.height(88.dp)) }
        }
    }
    if (adding) ListDialog(null, currency, onSave = { vm.saveShoppingList(it) }, onDismiss = { adding = false })
}

/** "₹ 120 left in budget" or, in red, "₹ 40 over budget"; nothing without a budget. */
@Composable
private fun BudgetLine(s: ShoppingSummary) {
    val left = s.budgetLeftMinor ?: return
    Text(
        if (left < 0) stringResource(R.string.list_over_budget, Money.format(-left, s.list.currency))
        else stringResource(R.string.list_budget_left, Money.format(left, s.list.currency)),
        fontSize = TextSize.caption, color = if (left < 0) ExpenseColor else Color.Gray,
    )
}

/** One list: add items, tick them off, see the total against the budget. */
@Composable
fun ShoppingListScreen(vm: AppViewModel, id: String, onBack: () -> Unit) {
    val lists by vm.shoppingLists.collectAsStateWithLifecycle()
    val allItems by vm.shoppingItems.collectAsStateWithLifecycle()
    val list = lists.firstOrNull { it.id == id }
    val items = remember(allItems, id) { Shopping.ordered(allItems.filter { it.listId == id }) }
    var editingList by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<ShoppingItem?>(null) }

    Scaffold(
        topBar = {
            BackTopBar(list?.name.orEmpty(), onBack) {
                if (list != null) {
                    TextButton(onClick = { editingList = true }) { Text(stringResource(R.string.edit)) }
                    TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.delete), color = ExpenseColor) }
                }
            }
        },
    ) { padding ->
        if (list == null) {
            EmptyState(stringResource(R.string.not_found), stringResource(R.string.not_found_hint), Modifier.padding(padding))
            return@Scaffold
        }
        val s = remember(list, allItems) { Shopping.summary(list, allItems) }
        val cur = list.currency
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(stringResource(R.string.list_total, Money.format(s.totalMinor, cur)), fontSize = TextSize.title, fontWeight = FontWeight.Medium)
                    list.budgetMinor?.let { budget ->
                        LinearProgressIndicator(
                            progress = { if (budget <= 0) 1f else (s.totalMinor.toDouble() / budget).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).height(8.dp).clip(RoundedCornerShape(4.dp)),
                            color = if (s.overBudget) ExpenseColor else IncomeColor,
                        )
                    }
                    BudgetLine(s)
                    DeadlineLine(s)
                    Text(
                        listOfNotNull(
                            stringResource(R.string.bought_x, Money.format(s.boughtMinor, cur)),
                            stringResource(R.string.to_buy, Money.format(s.toBuyMinor, cur)),
                            if (s.unpriced > 0) stringResource(R.string.unpriced_items, s.unpriced) else null,
                        ).joinToString(" · "),
                        fontSize = TextSize.caption, color = Color.Gray,
                    )
                }
                AddItemRow(cur) { name, qty, price ->
                    vm.saveShoppingItem(ShoppingItem(listId = id, name = name, quantity = qty, priceMinor = price, position = (items.maxOfOrNull { it.position } ?: -1) + 1))
                }
                HorizontalDivider()
            }
            items(items, key = { it.id }) { item ->
                Row(
                    Modifier.fillMaxWidth().clickable { vm.saveShoppingItem(item.copy(done = !item.done)) }.padding(end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(item.done, { vm.saveShoppingItem(item.copy(done = it)) })
                    Column(Modifier.weight(1f)) {
                        Text(
                            item.name, fontSize = TextSize.item, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            textDecoration = if (item.done) TextDecoration.LineThrough else null,
                            color = if (item.done) Color.Gray else Color.Unspecified,
                        )
                        val price = item.priceMinor
                        when {
                            price != null -> Text("${item.quantity} × ${Money.format(price, cur)}", fontSize = TextSize.caption, color = Color.Gray)
                            item.quantity > 1 -> Text("× ${item.quantity}", fontSize = TextSize.caption, color = Color.Gray)
                        }
                    }
                    Shopping.lineTotal(item)?.let { Text(Money.format(it, cur), fontSize = TextSize.body) }
                    TextButton(onClick = { editingItem = item }) { Text("✎") }
                }
                HorizontalDivider()
            }
            if (items.any { it.done }) {
                item {
                    TextButton(onClick = { items.filter { it.done }.forEach { vm.deleteShoppingItem(it.id) } }, modifier = Modifier.padding(8.dp)) {
                        Text(stringResource(R.string.clear_bought), color = ExpenseColor)
                    }
                }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }

    if (list != null && editingList) ListDialog(list, list.currency, onSave = { vm.saveShoppingList(it) }, onDismiss = { editingList = false })
    if (list != null && confirmDelete) {
        ConfirmDialog(
            stringResource(R.string.delete_list_q), stringResource(R.string.delete_list_hint), stringResource(R.string.delete),
            onConfirm = { vm.deleteShoppingList(list.id, onBack) }, onDismiss = { confirmDelete = false },
        )
    }
    editingItem?.let { item ->
        ItemDialog(item, list?.currency ?: "INR", onSave = { vm.saveShoppingItem(it) }, onDelete = { vm.deleteShoppingItem(item.id) }, onDismiss = { editingItem = null })
    }
}

/** Name, quantity and price in one line, so items go in quickly while shopping. */
@Composable
private fun AddItemRow(currency: String, onAdd: (String, Int, Long?) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var qty by rememberSaveable { mutableStateOf("1") }
    var price by rememberSaveable { mutableStateOf("") }
    val quantity = qty.trim().toIntOrNull()
    val priceMinor = if (price.isBlank()) null else parseAmount(price, currency)
    val valid = name.isNotBlank() && quantity != null && quantity >= 1 && (price.isBlank() || priceMinor != null)
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.item_name)) }, singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(
            qty, { qty = it.filter(Char::isDigit).take(4) }, label = { Text(stringResource(R.string.quantity)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(64.dp).padding(start = 4.dp),
        )
        OutlinedTextField(
            price, { price = it }, label = { Text(stringResource(R.string.price_each)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.width(100.dp).padding(start = 4.dp),
            isError = price.isNotBlank() && priceMinor == null,
        )
        FilledTonalButton(
            onClick = { onAdd(name.trim(), quantity!!, priceMinor); name = ""; qty = "1"; price = "" },
            enabled = valid, modifier = Modifier.padding(start = 4.dp),
        ) { Text("+") }
    }
}

@Composable
private fun ItemDialog(item: ShoppingItem, currency: String, onSave: (ShoppingItem) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(item.name) }
    var qty by remember { mutableStateOf(item.quantity.toString()) }
    var price by remember { mutableStateOf(item.priceMinor?.let { Money.toPlain(it, currency) }.orEmpty()) }
    val quantity = qty.trim().toIntOrNull()
    val priceMinor = if (price.isBlank()) null else parseAmount(price, currency)
    val valid = name.isNotBlank() && quantity != null && quantity >= 1 && (price.isBlank() || priceMinor != null)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit)) },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.item_name)) }, singleLine = true)
                OutlinedTextField(
                    qty, { qty = it.filter(Char::isDigit).take(4) }, label = { Text(stringResource(R.string.quantity)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.padding(top = 8.dp),
                    isError = quantity == null || quantity < 1,
                    supportingText = if (quantity == null || quantity < 1) ({ Text(stringResource(R.string.err_quantity)) }) else null,
                )
                OutlinedTextField(
                    price, { price = it }, label = { Text(stringResource(R.string.price_each) + " ($currency)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.padding(top = 8.dp),
                    isError = price.isNotBlank() && priceMinor == null,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onSave(item.copy(name = name.trim(), quantity = quantity!!, priceMinor = priceMinor)); onDismiss() }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onDelete(); onDismiss() }) { Text(stringResource(R.string.delete), color = ExpenseColor) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

@Composable
private fun ListDialog(existing: ShoppingList?, currency: String, onSave: (ShoppingList) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var budget by remember { mutableStateOf(existing?.budgetMinor?.let { Money.toPlain(it, existing.currency) }.orEmpty()) }
    val cur = existing?.currency ?: currency
    val budgetMinor = if (budget.isBlank()) null else parseAmount(budget, cur)
    val budgetOk = budget.isBlank() || (budgetMinor != null && budgetMinor > 0)
    // Buy-by time: pick the day, then the time. A reminder comes 5 minutes before and when missed.
    var deadline by remember { mutableStateOf(existing?.deadline) }
    var picking by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.new_list else R.string.edit_list)) },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true)
                OutlinedTextField(
                    budget, { budget = it }, label = { Text(stringResource(R.string.list_budget, cur)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.padding(top = 8.dp),
                    isError = !budgetOk,
                )
                FieldRow(
                    stringResource(R.string.buy_by),
                    deadline?.let { Dates.format(it, "dd MMM yyyy, HH:mm") } ?: stringResource(R.string.no_date),
                    { picking = "date" },
                )
                if (deadline != null) TextButton(onClick = { deadline = null }) { Text(stringResource(R.string.no_date)) }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && budgetOk, onClick = {
                val base = existing ?: ShoppingList(name = name, currency = cur)
                onSave(base.copy(name = name.trim(), budgetMinor = budgetMinor, deadline = deadline))
                // Reminders need the notification permission (Android 13 and later ask for it).
                if (deadline != null && Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                onDismiss()
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    val start = deadline ?: Dates.withTime(Dates.addDays(System.currentTimeMillis(), 1), 18, 0)
    when (picking) {
        "date" -> DatePickDialog(start, { deadline = it; picking = "time" }, { if (picking == "date") picking = null })
        "time" -> TimePickDialog(deadline ?: start, { deadline = it }, { picking = null })
    }
}

/** "Buy by 25 Oct, 18:00"; amber within a day, red once missed, green when everything is bought. */
@Composable
private fun DeadlineLine(s: ShoppingSummary) {
    val deadline = s.list.deadline ?: return
    val now = remember { System.currentTimeMillis() }
    val time = Dates.format(deadline, "dd MMM, HH:mm")
    val (text, color) = when (ShoppingDeadlines.status(s, now)) {
        DeadlineStatus.MISSED -> stringResource(R.string.deadline_missed, time) to ExpenseColor
        DeadlineStatus.DUE_SOON -> stringResource(R.string.deadline_soon, time) to Color(0xFFE08A00)
        DeadlineStatus.DONE -> stringResource(R.string.deadline_done) to IncomeColor
        else -> stringResource(R.string.buy_by_x, time) to Color.Gray
    }
    Text(text, fontSize = TextSize.caption, color = color)
}
