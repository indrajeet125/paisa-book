@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.expensetracker.ui.transaction

import com.example.expensetracker.theme.TextSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracker.R
import com.example.expensetracker.EditTransaction
import com.example.expensetracker.domain.model.Bookmark
import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.Frequency
import com.example.expensetracker.domain.model.RecurringRule
import com.example.expensetracker.domain.model.RecurringTemplate
import com.example.expensetracker.ui.common.ReceiptField
import com.example.expensetracker.ui.common.RepeatField
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.model.newId
import com.example.expensetracker.domain.money.Currencies
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.BackTopBar
import com.example.expensetracker.ui.common.ChoiceDialog
import com.example.expensetracker.ui.common.ConfirmDialog
import com.example.expensetracker.ui.common.DatePickDialog
import com.example.expensetracker.ui.common.Dates
import com.example.expensetracker.ui.common.EmptyState
import com.example.expensetracker.ui.common.ExpenseColor
import com.example.expensetracker.ui.common.IncomeColor
import com.example.expensetracker.ui.common.TransferColor
import com.example.expensetracker.ui.common.WithLedger

/** Add (id == null, optionally from a template) or edit a personal income, expense or transfer. */
@Composable
fun EditTransactionScreen(vm: AppViewModel, key: EditTransaction, onBack: () -> Unit) {
    val id = key.id
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val prefill = key.templateId?.let { t -> bookmarks.firstOrNull { it.id == t } }?.template
    val title = stringResource(if (id == null) R.string.add_transaction else R.string.edit_transaction)
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            BackTopBar(title, onBack) {
                if (id != null) TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.delete), color = ExpenseColor) }
            }
        }
    ) { padding ->
        WithLedger(vm, Modifier.padding(padding)) { ledger ->
            val existing = id?.let { tid -> ledger.transactions.firstOrNull { it.id == tid } }
            when {
                id != null && existing == null -> EmptyState(stringResource(R.string.not_found), stringResource(R.string.not_found_hint), Modifier.padding(padding))
                ledger.accounts.none { !it.archived } -> EmptyState(
                    stringResource(R.string.add_account_first),
                    stringResource(R.string.add_account_first_hint),
                    Modifier.padding(padding),
                )
                // Wait for the template to load so the form starts with its values.
                key.templateId != null && prefill == null -> EmptyState(stringResource(R.string.loading), "", Modifier.padding(padding))
                else -> TransactionForm(vm, ledger, existing, prefill, onBack, Modifier.padding(padding))
            }
        }
    }
    if (confirmDelete && id != null) {
        ConfirmDialog(
            stringResource(R.string.delete_transaction_q), stringResource(R.string.delete_recalc_hint), stringResource(R.string.delete),
            onConfirm = { vm.deleteTransaction(id, onBack) }, onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun TransactionForm(
    vm: AppViewModel,
    ledger: Ledger,
    existing: Transaction?,
    prefill: Transaction?,
    onDone: () -> Unit,
    modifier: Modifier,
) {
    // Initial values come from the entry being edited, else from a template.
    val res = LocalResources.current
    val start = existing ?: prefill?.takeIf { p -> ledger.account(p.accountId)?.archived == false }
    val activeAccounts = ledger.accounts.filter { !it.archived || it.id == existing?.accountId || it.id == existing?.toAccountId }
    var type by rememberSaveable { mutableStateOf(start?.type ?: TransactionType.EXPENSE) }
    var amount by rememberSaveable { mutableStateOf(start?.let { Money.toPlain(it.amountMinor, it.currency) } ?: "0") }
    var date by rememberSaveable { mutableLongStateOf(existing?.date ?: System.currentTimeMillis()) }
    var accountId by rememberSaveable { mutableStateOf(start?.accountId ?: activeAccounts.first().id) }
    var toAccountId by rememberSaveable { mutableStateOf(start?.toAccountId) }
    var toAmount by rememberSaveable {
        mutableStateOf(
            start?.let { e -> e.toAmountMinor?.let { Money.toPlain(it, ledger.account(e.toAccountId)?.currency ?: "INR") } } ?: ""
        )
    }
    var categoryId by rememberSaveable { mutableStateOf(start?.categoryId) }
    var note by rememberSaveable { mutableStateOf(start?.note.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(start?.description.orEmpty()) }
    var receiptPath by rememberSaveable { mutableStateOf(existing?.receiptPath) }
    var repeat by rememberSaveable { mutableStateOf<Frequency?>(null) }
    var picker by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var templateName by remember { mutableStateOf<String?>(null) }
    // The number pad shows only while the amount is being entered (open at first for a new entry);
    // tapping a text field or a picker row closes it so the phone keyboard never stacks on top.
    var padOpen by rememberSaveable { mutableStateOf(existing == null) }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(picker) { if (picker != null) padOpen = false }

    val account = ledger.account(accountId)
    val currency = account?.currency ?: "INR"
    val toAccount = ledger.account(toAccountId)
    val crossCurrency = type == TransactionType.TRANSFER && toAccount != null && toAccount.currency != currency
    val kind = if (type == TransactionType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
    LaunchedEffect(type) {
        // Switching between income and expense invalidates the chosen category.
        if (categoryId != null && ledger.category(categoryId)?.kind != kind) categoryId = null
    }

    val accentColor by animateColorAsState(
        when (type) {
            TransactionType.INCOME -> IncomeColor
            TransactionType.EXPENSE -> ExpenseColor
            TransactionType.TRANSFER -> TransferColor
        },
        animationSpec = tween(300), label = "accentColor",
    )

    /** Builds the entry from the form, or sets [error] and returns null. */
    fun build(): Transaction? {
        val minor = Money.parse(amount, currency)
        error = when {
            minor == null || minor <= 0 -> res.getString(R.string.err_amount)
            type == TransactionType.TRANSFER && toAccountId == null -> res.getString(R.string.err_choose_to_account)
            type == TransactionType.TRANSFER && toAccountId == accountId -> res.getString(R.string.err_same_account)
            type != TransactionType.TRANSFER && categoryId == null -> res.getString(R.string.err_choose_category)
            crossCurrency && (Money.parse(toAmount, toAccount!!.currency) ?: 0L) <= 0L -> res.getString(R.string.err_received_amount, toAccount.currency)
            else -> null
        }
        if (error != null) return null
        val transfer = type == TransactionType.TRANSFER
        return Transaction(
            id = existing?.id ?: newId(),
            type = type,
            amountMinor = minor!!,
            currency = currency,
            date = date,
            accountId = accountId,
            toAccountId = if (transfer) toAccountId else null,
            toAmountMinor = if (crossCurrency) Money.parse(toAmount, toAccount!!.currency) else null,
            categoryId = if (transfer) null else categoryId,
            note = note.trim(),
            description = description.trim(),
            createdAt = existing?.createdAt ?: 0,
            receiptPath = receiptPath,
        )
    }

    fun save() {
        val t = build() ?: return
        val rule = repeat?.let { RecurringRule(template = RecurringTemplate.OfTransaction(t.copy(receiptPath = null)), frequency = it, startAt = t.date) }
        vm.saveTransaction(t, repeat = rule, onSuccess = onDone)
    }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))) {
        TransactionHeader(selectedType = type, onTypeSelected = { type = it; error = null })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        text = "${Currencies.symbol(currency)} $amount",
                        fontSize = TextSize.display, fontWeight = FontWeight.Bold, color = accentColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) {
                                focusManager.clearFocus() // hides the phone keyboard
                                padOpen = true
                            }
                            .padding(vertical = 8.dp),
                        textAlign = TextAlign.End,
                    )
                    // Underline in the accent colour while the pad is typing into the amount.
                    HorizontalDivider(
                        thickness = if (padOpen) 2.dp else DividerDefaults.Thickness,
                        color = if (padOpen) accentColor else DividerDefaults.color,
                    )
                    TransactionFieldRow(stringResource(R.string.date), Dates.format(date, "yyyy/MM/dd (EEE)"), "📅", accentColor) { picker = "date" }
                    HorizontalDivider()
                    TransactionFieldRow(stringResource(if (type == TransactionType.TRANSFER) R.string.from else R.string.account), account?.name ?: stringResource(R.string.choose), "💳", accentColor) {
                        picker = "account"
                    }
                    HorizontalDivider()
                    if (type == TransactionType.TRANSFER) {
                        // Swap From and To (and, between currencies, the two amounts).
                        val target = toAccountId
                        TextButton(
                            onClick = {
                                if (target != null) {
                                    toAccountId = accountId
                                    accountId = target
                                    if (crossCurrency && toAmount.isNotBlank()) toAmount = amount.also { amount = toAmount }
                                }
                            },
                            enabled = target != null,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) { Text("⇅ " + stringResource(R.string.swap_accounts), fontSize = TextSize.body) }
                        TransactionFieldRow(stringResource(R.string.to), toAccount?.name ?: stringResource(R.string.choose), "🏦", accentColor) { picker = "toAccount" }
                        if (crossCurrency) {
                            OutlinedTextField(
                                value = toAmount, onValueChange = { toAmount = it },
                                label = { Text(stringResource(R.string.amount_received, toAccount!!.currency)) },
                                modifier = Modifier.fillMaxWidth().closesPad { padOpen = false }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            )
                        }
                    } else {
                        val sub = ledger.category(categoryId)
                        val root = ledger.rootCategory(categoryId)
                        val label = when {
                            root == null -> stringResource(R.string.choose)
                            sub != null && sub.id != root.id -> "${root.icon} ${root.name} / ${sub.name}"
                            else -> "${root.icon} ${root.name}"
                        }
                        TransactionFieldRow(stringResource(R.string.category), label, "🏷️", accentColor) { picker = "category" }
                    }
                    HorizontalDivider()
                    OutlinedTextField(
                        value = note, onValueChange = { note = it }, label = { Text(stringResource(R.string.note)) },
                        modifier = Modifier.fillMaxWidth().closesPad { padOpen = false }, singleLine = true,
                    )
                    OutlinedTextField(
                        value = description, onValueChange = { description = it }, label = { Text(stringResource(R.string.description)) },
                        modifier = Modifier.fillMaxWidth().closesPad { padOpen = false },
                    )
                    ReceiptField(vm, receiptPath) { receiptPath = it }
                    if (existing == null) RepeatField(repeat) { repeat = it }
                    TextButton(onClick = { if (build() != null) templateName = note.ifBlank { description } }) {
                        Text("☆ " + stringResource(R.string.save_as_template))
                    }
                    error?.let { Text(it, color = ExpenseColor, fontSize = TextSize.body, modifier = Modifier.padding(top = 8.dp)) }
                }
            }
        }
        // Pinned under the form: the number pad while entering the amount, otherwise just Save.
        if (!padOpen) {
            SaveButton(::save, accentColor, Modifier.padding(16.dp))
        } else {
            val digits = Currencies.minorDigits(currency)
            NumPad(
                onDigit = { digit ->
                    val decimals = amount.substringAfter('.', "")
                    when {
                        amount == "0" -> amount = digit
                        amount.contains('.') && decimals.length >= digits -> Unit
                        amount.replace(".", "").length < 12 -> amount += digit
                    }
                },
                onDot = { if (digits > 0 && !amount.contains(".")) amount += "." },
                onDelete = { amount = if (amount.length > 1) amount.dropLast(1) else "0" },
                onSave = ::save,
                accentColor = accentColor,
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp),
            )
        }
    }

    when (picker) {
        "date" -> DatePickDialog(date, { date = it }, { picker = null })
        "account", "toAccount" -> ChoiceDialog(
            title = stringResource(R.string.select_account),
            options = ledger.accounts.filter { !it.archived },
            label = { "${it.icon} ${it.name} (${it.currency})" },
            onPick = { if (picker == "account") { accountId = it.id } else { toAccountId = it.id } },
            onDismiss = { picker = null },
        )
        "category" -> CategoryPicker(vm, ledger, kind, onPick = { categoryId = it }, onDismiss = { picker = null })
    }

    templateName?.let { initial ->
        var name by remember { mutableStateOf(initial) }
        AlertDialog(
            onDismissRequest = { templateName = null },
            title = { Text(stringResource(R.string.save_as_template)) },
            text = {
                Column {
                    Text(stringResource(R.string.template_hint), fontSize = TextSize.body, color = Color.Gray)
                    OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.template_name)) }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    build()?.let { t ->
                        vm.saveBookmark(Bookmark(name = name.trim(), template = t.copy(id = newId(), receiptPath = null, createdAt = 0)))
                    }
                    templateName = null
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { templateName = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Two-step picker: main category, then (optionally) a subcategory. Allows adding a new category. */
@Composable
fun CategoryPicker(vm: AppViewModel, ledger: Ledger, kind: CategoryKind, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val res = LocalResources.current
    var parent by remember { mutableStateOf<Category?>(null) }
    var adding by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    val mains = ledger.categories.filter { it.kind == kind && it.parentId == null }
    val current = parent

    when {
        adding -> AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(if (current == null) stringResource(R.string.new_category) else stringResource(R.string.new_subcategory_of, current.name)) },
            text = { OutlinedTextField(newName, { newName = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true) },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        val category = Category(name = newName.trim(), kind = kind, parentId = current?.id, icon = current?.icon ?: "🏷️")
                        vm.saveCategory(category) { onPick(category.id); onDismiss() }
                    },
                ) { Text(stringResource(R.string.add)) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(stringResource(R.string.cancel)) } },
        )
        current == null -> ChoiceDialog(
            title = stringResource(R.string.select_category),
            options = mains,
            label = { "${it.icon} ${it.name}" },
            onPick = { main ->
                if (ledger.categories.any { it.parentId == main.id }) {
                    parent = main
                } else {
                    onPick(main.id)
                    onDismiss()
                }
            },
            onDismiss = onDismiss,
            footer = { TextButton(onClick = { adding = true }) { Text("+ " + stringResource(R.string.new_category)) } },
            closeOnPick = false,
        )
        else -> ChoiceDialog(
            title = "${current.icon} ${current.name}",
            options = listOf(current) + ledger.categories.filter { it.parentId == current.id },
            label = { if (it.id == current.id) res.getString(R.string.no_subcategory, it.name) else it.name },
            onPick = { onPick(it.id); onDismiss() },
            onDismiss = onDismiss,
            footer = { TextButton(onClick = { adding = true }) { Text("+ " + stringResource(R.string.new_subcategory)) } },
        )
    }
}

@Composable
fun TransactionHeader(selectedType: TransactionType, onTypeSelected: (TransactionType) -> Unit) {
    val types = listOf(
        Triple(TransactionType.INCOME, stringResource(R.string.income), IncomeColor),
        Triple(TransactionType.EXPENSE, stringResource(R.string.expense), ExpenseColor),
        Triple(TransactionType.TRANSFER, stringResource(R.string.transfer), TransferColor),
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        types.forEach { (type, label, color) ->
            val isSelected = selectedType == type
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (isSelected) color else color.copy(alpha = 0.1f))
                    .clickable(role = Role.Tab) { onTypeSelected(type) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = label, color = if (isSelected) Color.White else color, fontWeight = FontWeight.Bold, fontSize = TextSize.body)
            }
        }
    }
}

@Composable
fun TransactionFieldRow(label: String, value: String, icon: String, accentColor: Color, onClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button) { onClick() } else Modifier)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(icon, fontSize = TextSize.title)
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, fontSize = TextSize.body, color = Color.Gray)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value, fontSize = TextSize.body, fontWeight = FontWeight.Medium, color = accentColor)
            if (onClick != null) Text(" ›", fontSize = TextSize.title, color = Color.LightGray)
        }
    }
}

@Composable
fun NumPad(
    onDigit: (String) -> Unit,
    onDot: () -> Unit,
    onDelete: () -> Unit,
    onSave: () -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val keys = listOf(
        listOf("7", "8", "9"),
        listOf("4", "5", "6"),
        listOf("1", "2", "3"),
        listOf(".", "0", "⌫"),
    )
    Card(shape = RoundedCornerShape(16.dp), modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            keys.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { key ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(2f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (key == "⌫") ExpenseColor.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable(role = Role.Button) {
                                    when (key) {
                                        "⌫" -> onDelete()
                                        "." -> onDot()
                                        else -> onDigit(key)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(text = key, fontSize = TextSize.title, fontWeight = FontWeight.Medium, color = if (key == "⌫") ExpenseColor else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            SaveButton(onSave, accentColor)
        }
    }
}

@Composable
private fun SaveButton(onSave: () -> Unit, accentColor: Color, modifier: Modifier = Modifier) {
    Button(
        onClick = onSave,
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
    ) {
        Text("✓  " + stringResource(R.string.save), fontSize = TextSize.title, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

/** A text field with this modifier closes the number pad when it gets focus. */
private fun Modifier.closesPad(close: () -> Unit) = onFocusChanged { if (it.isFocused) close() }
