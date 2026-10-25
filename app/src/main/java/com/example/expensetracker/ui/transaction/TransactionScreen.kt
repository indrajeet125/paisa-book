@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.expensetracker.ui.transaction

import com.example.expensetracker.theme.TextSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation3.runtime.NavKey
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracker.R
import com.example.expensetracker.EditTransaction
import com.example.expensetracker.ItemizedBillEntry
import com.example.expensetracker.domain.capture.Captures
import com.example.expensetracker.domain.model.AccountType
import com.example.expensetracker.domain.model.Bookmark
import com.example.expensetracker.domain.model.CapturedAlert
import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.Frequency
import com.example.expensetracker.domain.model.RecurringRule
import com.example.expensetracker.domain.model.RecurringTemplate
import com.example.expensetracker.ui.common.ReceiptField
import com.example.expensetracker.ui.common.RepeatField
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.model.Worth
import com.example.expensetracker.domain.model.newId
import com.example.expensetracker.domain.money.AmountExpression
import com.example.expensetracker.domain.money.Currencies
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.domain.report.NoteSuggestion
import com.example.expensetracker.domain.report.NoteSuggestions
import com.example.expensetracker.domain.report.TransferFees
import com.example.expensetracker.domain.report.Refunds
import com.example.expensetracker.domain.model.Tags
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.BackTopBar
import com.example.expensetracker.ui.common.ChoiceDialog
import com.example.expensetracker.ui.common.ConfirmDialog
import com.example.expensetracker.ui.common.AccountPickerPanel
import com.example.expensetracker.ui.common.AmountInWords
import com.example.expensetracker.ui.common.AmountPad
import com.example.expensetracker.ui.common.DateTimeRow
import com.example.expensetracker.ui.common.FormGap
import com.example.expensetracker.ui.common.FormRow
import com.example.expensetracker.ui.common.FormTextRow
import com.example.expensetracker.ui.common.FormValue
import com.example.expensetracker.ui.common.Dates
import com.example.expensetracker.ui.common.DatePickDialog
import com.example.expensetracker.ui.common.EmptyState
import com.example.expensetracker.ui.common.ExpenseColor
import com.example.expensetracker.ui.common.IncomeColor
import com.example.expensetracker.ui.common.TransferColor
import com.example.expensetracker.ui.common.WithLedger

/** Add (id == null, optionally from a template) or edit a personal income, expense or transfer. */
@Composable
fun EditTransactionScreen(vm: AppViewModel, key: EditTransaction, open: (NavKey) -> Unit, onBack: () -> Unit) {
    val id = key.id
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val prefill = key.templateId?.let { t -> bookmarks.firstOrNull { it.id == t } }?.template
    val pendingCaptures by vm.pendingCaptures.collectAsStateWithLifecycle()
    val captured = key.captureId?.let { c -> pendingCaptures.firstOrNull { it.id == c } }
    val title = stringResource(if (id == null) R.string.add_transaction else R.string.edit_transaction)
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            BackTopBar(title, onBack) {
                // A new plain entry can instead be one bill split into lines with their own categories.
                if (id == null && key.templateId == null && key.copyOf == null && key.captureId == null && key.transferTo == null) {
                    TextButton(onClick = { onBack(); open(ItemizedBillEntry) }) { Text("🧾 " + stringResource(R.string.itemized_bill_short)) }
                }
            }
        },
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
                key.captureId != null && captured == null -> EmptyState(stringResource(R.string.loading), "", Modifier.padding(padding))
                else -> TransactionForm(
                    vm, ledger, existing,
                    // A copy starts from the original's values but gets a new id and today's date.
                    prefill ?: captured?.let { fromCapture(it, ledger) } ?: key.copyOf?.let { c -> ledger.transactions.firstOrNull { it.id == c } },
                    // A captured payment leaves the review list once its entry is saved.
                    captured?.let { a -> { vm.captureAdded(a.id); onBack() } } ?: onBack, Modifier.padding(padding),
                    startDate = captured?.postedAt,
                    startAmount = key.amount,
                    transferTo = key.transferTo,
                    onDelete = id?.let { { confirmDelete = true } },
                    onCopy = id?.let { original -> { onBack(); open(EditTransaction(copyOf = original)) } },
                )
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
    onDelete: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    /** Date of a new entry when not now, e.g. when a captured payment was made. */
    startDate: Long? = null,
    /** Amount of a new entry when given, e.g. from the calculator. */
    startAmount: String? = null,
    /** A new transfer into this account (card bill): the money comes from a bank account. */
    transferTo: String? = null,
) {
    // Initial values come from the entry being edited, else from a template or the copied entry.
    val res = LocalResources.current
    // Entry preferences (More → Entries & views).
    val showTime by vm.viewPrefs.showTime.flow.collectAsStateWithLifecycle()
    val showDescription by vm.viewPrefs.showDescription.flow.collectAsStateWithLifecycle()
    val autocomplete by vm.viewPrefs.autocompleteNotes.flow.collectAsStateWithLifecycle()
    val categoryFirst = existing == null && prefill == null && vm.viewPrefs.startWithCategory.value
    val start = existing ?: prefill?.takeIf { p -> ledger.account(p.accountId)?.archived == false }
    val activeAccounts = ledger.accounts.filter { !it.archived || it.id == existing?.accountId || it.id == existing?.toAccountId }
    val payingInto = transferTo?.takeIf { start == null }
    var type by rememberSaveable { mutableStateOf(start?.type ?: if (payingInto != null) TransactionType.TRANSFER else TransactionType.EXPENSE) }
    var amount by rememberSaveable { mutableStateOf(start?.let { Money.toPlain(it.amountMinor, it.currency) } ?: startAmount ?: "0") }
    var date by rememberSaveable { mutableLongStateOf(existing?.date ?: startDate ?: System.currentTimeMillis()) }
    var accountId by rememberSaveable {
        mutableStateOf(
            start?.accountId
                ?: payingInto?.let { to -> activeAccounts.firstOrNull { it.id != to && it.type == AccountType.BANK }?.id ?: activeAccounts.firstOrNull { it.id != to }?.id }
                ?: activeAccounts.first().id
        )
    }
    var toAccountId by rememberSaveable { mutableStateOf(start?.toAccountId ?: payingInto) }
    var toAmount by rememberSaveable {
        mutableStateOf(
            start?.let { e -> e.toAmountMinor?.let { Money.toPlain(it, ledger.account(e.toAccountId)?.currency ?: "INR") } } ?: ""
        )
    }
    var categoryId by rememberSaveable { mutableStateOf(start?.categoryId) }
    var note by rememberSaveable { mutableStateOf(start?.note.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(start?.description.orEmpty()) }
    var receiptPath by rememberSaveable { mutableStateOf(existing?.receiptPath) }
    var worth by rememberSaveable { mutableStateOf(existing?.worth) }
    var repeat by rememberSaveable { mutableStateOf<Frequency?>(null) }
    // Fee charged on a new transfer (bank or ATM charge); saved as a separate expense.
    var fee by rememberSaveable { mutableStateOf("") }
    var tagsText by rememberSaveable { mutableStateOf(Tags.display(start?.tags.orEmpty())) }
    // For an income: the expense it refunds.
    var refundOfId by rememberSaveable { mutableStateOf(existing?.refundOfId) }
    // For an expense: last day of its warranty (optional).
    var warrantyUntil by rememberSaveable { mutableStateOf(existing?.warrantyUntil) }
    var picker by remember { mutableStateOf(if (categoryFirst) "category" else null) }
    var error by remember { mutableStateOf<String?>(null) }
    var templateName by remember { mutableStateOf<String?>(null) }
    // The number pad shows only while the amount is being entered (open at first for a new entry);
    // tapping a text field or a picker row closes it so the phone keyboard never stacks on top.
    var padOpen by rememberSaveable { mutableStateOf(existing == null && !categoryFirst) }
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
        // A sum left on the pad ("120+45") is worked out first.
        if (AmountExpression.hasOperator(amount)) AmountExpression.evaluate(amount, Currencies.minorDigits(currency))?.let { amount = it }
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
            worth = if (type == TransactionType.EXPENSE) worth else null,
            tags = Tags.fromInput(tagsText),
            refundOfId = if (type == TransactionType.INCOME) refundOfId?.takeIf { id -> ledger.transactions.any { it.id == id } } else null,
            warrantyUntil = if (type == TransactionType.EXPENSE) warrantyUntil else null,
        )
    }

    fun save() {
        val t = build() ?: return
        val rule = repeat?.let { RecurringRule(template = RecurringTemplate.OfTransaction(t.copy(receiptPath = null)), frequency = it, startAt = t.date) }
        val feeMinor = if (t.type == TransactionType.TRANSFER && existing == null) Money.parse(fee, t.currency)?.takeIf { it > 0 } else null
        val feeCategory = feeMinor?.let { TransferFees.category(ledger.categories) }
        if (feeMinor != null && feeCategory != null) {
            val feeEntry = TransferFees.expense(t, feeMinor, feeCategory, res.getString(R.string.transfer_fee_note))
            vm.saveTransaction(t, repeat = rule, onSuccess = { vm.saveTransaction(feeEntry, onSuccess = onDone) })
        } else {
            vm.saveTransaction(t, repeat = rule, onSuccess = onDone)
        }
    }

    val transfer = type == TransactionType.TRANSFER
    val decimals = Currencies.minorDigits(currency)

    /** After Done on the pad, go straight to the next field that is still empty. */
    fun nextAfterAmount() {
        if (AmountExpression.hasOperator(amount)) {
            amount = AmountExpression.evaluate(amount, decimals) ?: return // incomplete sum: stay on the pad
        }
        padOpen = false
        picker = when {
            transfer && toAccountId == null -> "toAccount"
            !transfer && categoryId == null -> "category"
            else -> null
        }
    }

    Column(modifier.fillMaxSize()) {
        TransactionHeader(selectedType = type, onTypeSelected = { type = it; error = null })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            DateTimeRow(stringResource(R.string.date), date, { date = it }, accentColor, onOpen = { padOpen = false; focusManager.clearFocus() }, showTime = showTime)
            FormRow(
                stringResource(R.string.amount), accentColor, active = padOpen,
                onClick = { focusManager.clearFocus(); padOpen = true },
            ) {
                FormValue("${Currencies.symbol(currency)} $amount")
            }
            AmountInWords(amount, currency, Modifier.padding(horizontal = 16.dp))
            if (transfer) {
                // From / To with a swap button between them (between currencies the amounts swap too).
                Box {
                    Column {
                        FormRow(
                            stringResource(R.string.from), accentColor, active = picker == "account", onClick = { picker = "account" },
                            underlineEndGap = 40.dp, // the ⇅ sits at the end of this line
                        ) {
                            FormValue(account?.name, Modifier.padding(end = 40.dp))
                        }
                        FormRow(stringResource(R.string.to), accentColor, active = picker == "toAccount", onClick = { picker = "toAccount" }) {
                            FormValue(toAccount?.name)
                        }
                    }
                    // Plain grey ⇅ at the end of the From line, between From and To: no extra height.
                    val target = toAccountId
                    Box(
                        Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).size(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(enabled = target != null, role = Role.Button) {
                                if (target != null) {
                                    toAccountId = accountId
                                    accountId = target
                                    if (crossCurrency && toAmount.isNotBlank()) toAmount = amount.also { amount = toAmount }
                                }
                            }
                            .semantics { contentDescription = res.getString(R.string.swap_accounts) },
                        contentAlignment = Alignment.Center,
                    ) { Text("⇅", fontSize = TextSize.title, color = if (target != null) MaterialTheme.colorScheme.onSurfaceVariant else Color.LightGray) }
                }
                if (crossCurrency) {
                    FormTextRow(
                        stringResource(R.string.amount_received, toAccount!!.currency), toAmount, { toAmount = it }, accentColor,
                        keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal), onFocused = { padOpen = false },
                    )
                }
                if (existing == null) {
                    FormTextRow(
                        stringResource(R.string.transfer_fee), fee, { fee = it }, accentColor,
                        keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal), onFocused = { padOpen = false },
                    )
                }
            } else {
                val sub = ledger.category(categoryId)
                val root = ledger.rootCategory(categoryId)
                FormRow(stringResource(R.string.category), accentColor, active = picker == "category", onClick = { picker = "category" }) {
                    FormValue(
                        when {
                            root == null -> null
                            sub != null && sub.id != root.id -> "${root.icon} ${root.name} / ${sub.name}"
                            else -> "${root.icon} ${root.name}"
                        }
                    )
                }
                FormRow(stringResource(R.string.account), accentColor, active = picker == "account", onClick = { picker = "account" }) {
                    FormValue(account?.name)
                }
            }
            FormTextRow(stringResource(R.string.note), note, { note = it }, accentColor, onFocused = { padOpen = false })
            if (autocomplete) NoteChips(note, type, ledger) { s ->
                note = s.note
                if (categoryId == null && type != TransactionType.TRANSFER) categoryId = s.categoryId?.takeIf { ledger.category(it)?.kind == kind }
            }
            FormGap()
            if (showDescription || description.isNotBlank()) FormTextRow(stringResource(R.string.description), description, { description = it }, accentColor, singleLine = false, onFocused = { padOpen = false })
            FormTextRow(stringResource(R.string.tags), tagsText, { tagsText = it }, accentColor, onFocused = { padOpen = false })
            if (type == TransactionType.EXPENSE) {
                FormRow(stringResource(R.string.warranty_until), accentColor, active = picker == "warranty", onClick = { picker = "warranty" }) {
                    FormValue(warrantyUntil?.let { Dates.format(it, "dd MMM yyyy") })
                    if (warrantyUntil != null) TextButton(onClick = { warrantyUntil = null }) { Text("✕") }
                }
            }
            if (type == TransactionType.INCOME) {
                val refunded = ledger.transactions.firstOrNull { it.id == refundOfId }
                FormRow(stringResource(R.string.refund_of), accentColor, active = picker == "refund", onClick = { picker = "refund" }) {
                    FormValue(refunded?.let { "${it.note.ifBlank { it.description }} · ${Money.format(it.amountMinor, it.currency)}" })
                }
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (type == TransactionType.EXPENSE) WorthField(worth) { worth = it }
                ReceiptField(vm, receiptPath) { receiptPath = it }
                if (existing == null) RepeatField(repeat) { repeat = it }
                error?.let { Text(it, color = ExpenseColor, fontSize = TextSize.body, modifier = Modifier.padding(top = 4.dp)) }
            }
            SaveButton(::save, accentColor, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp))
            // Small icon buttons: Delete and Copy only when editing an entry.
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                onDelete?.let { ActionButton("🗑", stringResource(R.string.delete), it, Modifier.weight(1f)) }
                onCopy?.let { ActionButton("⧉", stringResource(R.string.copy), it, Modifier.weight(1f)) }
                ActionButton("☆", stringResource(R.string.template_short), { if (build() != null) templateName = note.ifBlank { description } }, Modifier.weight(1f))
            }
        }
        if (padOpen) {
            AmountPad(
                title = stringResource(R.string.amount),
                accent = accentColor,
                amount = amount,
                decimals = decimals,
                onAmountChange = { amount = it },
                onDone = ::nextAfterAmount,
                onClose = { padOpen = false },
            )
        }
    }

    when (picker) {
        "warranty" -> DatePickDialog(warrantyUntil ?: Dates.addMonths(date, 12), { warrantyUntil = Dates.addDays(Dates.dayStart(it), 1) - 1 }, { picker = null })
        "refund" -> ChoiceDialog(
            stringResource(R.string.refund_of), Refunds.candidates(ledger.transactions, currency, date),
            { "${Dates.format(it.date, "dd MMM")} · ${it.note.ifBlank { it.description }} · ${Money.format(it.amountMinor, it.currency)}" },
            { refundOfId = it.id }, { picker = null },
            footer = { TextButton(onClick = { refundOfId = null; picker = null }) { Text(stringResource(R.string.not_a_refund)) } },
        )
        "account", "toAccount" -> AccountPickerPanel(
            title = stringResource(R.string.tab_accounts),
            accounts = ledger.accounts.filter { !it.archived },
            selectedId = if (picker == "account") accountId else toAccountId,
            accent = accentColor,
            onPick = { if (picker == "account") { accountId = it.id } else { toAccountId = it.id } },
            onDismiss = { picker = null },
        )
        "category" -> CategoryPicker(
            vm, ledger, kind,
            // Category first: the number pad opens once the category is chosen.
            onPick = { categoryId = it; if (categoryFirst && amount == "0") padOpen = true }, onDismiss = { picker = null }, selectedId = categoryId)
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

/** Income / Expense / Transfer as three boxes; the chosen one is outlined in its colour. */
@Composable
fun TransactionHeader(selectedType: TransactionType, onTypeSelected: (TransactionType) -> Unit) {
    val types = listOf(
        Triple(TransactionType.INCOME, stringResource(R.string.income), IncomeColor),
        Triple(TransactionType.EXPENSE, stringResource(R.string.expense), ExpenseColor),
        Triple(TransactionType.TRANSFER, stringResource(R.string.transfer), TransferColor),
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        types.forEach { (type, label, color) ->
            val isSelected = selectedType == type
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant)
                    .border(if (isSelected) 1.5.dp else 1.dp, if (isSelected) color else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                    .clickable(role = Role.Tab) { onTypeSelected(type) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = label, color = if (isSelected) color else Color.Gray, fontSize = TextSize.item)
            }
        }
    }
}

/**
 * A new entry from a captured payment: its amount, date and merchant (as the note), with the
 * category and account used last time for that merchant when there is one.
 */
private fun fromCapture(alert: CapturedAlert, ledger: Ledger): Transaction {
    val sameCurrency = ledger.accounts.filter { !it.archived && it.currency == alert.currency }
    val accountId = Captures.suggestAccount(alert, sameCurrency, ledger.transactions)
        ?: sameCurrency.firstOrNull()?.id
        ?: ledger.accounts.first { !it.archived }.id
    return Transaction(
        type = alert.type,
        amountMinor = alert.amountMinor,
        currency = alert.currency,
        date = alert.postedAt,
        accountId = accountId,
        categoryId = Captures.suggestCategory(alert.merchant, alert.type, ledger.transactions),
        note = alert.merchant,
    )
}

/** Compact outlined button with an icon, e.g. "🗑 Delete". */
@Composable
private fun ActionButton(icon: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick, modifier = modifier.height(44.dp), shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        Text("$icon  $label", fontSize = TextSize.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SaveButton(onSave: () -> Unit, accentColor: Color, modifier: Modifier = Modifier) {
    Button(
        onClick = onSave,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
    ) {
        Text(stringResource(R.string.save), fontSize = TextSize.item, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

/** "Was it worth it?" with three small choices; tapping the chosen one again clears it. */
@Composable
private fun WorthField(value: Worth?, onChange: (Worth?) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(stringResource(R.string.worth_question), fontSize = TextSize.body, color = Color.Gray)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(Worth.WORTH_IT to ("👍" to R.string.worth_it), Worth.OKAY to ("😐" to R.string.worth_okay), Worth.REGRET to ("👎" to R.string.worth_regret))
                .forEach { (w, label) ->
                    FilterChip(
                        selected = value == w,
                        onClick = { onChange(if (value == w) null else w) },
                        label = { Text("${label.first} ${stringResource(label.second)}", fontSize = TextSize.caption) },
                    )
                }
        }
    }
}

/** Earlier notes matching what is typed; tapping one fills the note (and its category if none yet). */
@Composable
private fun NoteChips(typed: String, type: TransactionType, ledger: Ledger, onPick: (NoteSuggestion) -> Unit) {
    if (type == TransactionType.TRANSFER) return
    val suggestions = remember(typed, type, ledger) { NoteSuggestions.find(typed, type, ledger.transactions) }
    if (suggestions.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        suggestions.forEach { s ->
            SuggestionChip(onClick = { onPick(s) }, label = { Text(s.note, fontSize = TextSize.caption, maxLines = 1) })
        }
    }
}
