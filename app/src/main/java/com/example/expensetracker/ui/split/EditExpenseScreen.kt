@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.expensetracker.ui.split

import com.example.expensetracker.theme.TextSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import android.content.Context
import android.content.res.Resources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracker.R
import com.example.expensetracker.EditExpense
import com.example.expensetracker.domain.model.SplitPreset
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.ExpensePayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.example.expensetracker.domain.model.Frequency
import com.example.expensetracker.domain.model.SplitItem
import com.example.expensetracker.domain.model.RecurringRule
import com.example.expensetracker.domain.model.RecurringTemplate
import com.example.expensetracker.domain.model.SharedExpense
import com.example.expensetracker.domain.model.SplitType
import com.example.expensetracker.domain.model.newId
import com.example.expensetracker.domain.money.Currencies
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.domain.split.ExpenseError
import com.example.expensetracker.domain.split.ExpenseValidator
import com.example.expensetracker.domain.split.SplitCalculator
import com.example.expensetracker.domain.split.BillMath
import com.example.expensetracker.domain.split.SplitError
import com.example.expensetracker.domain.split.SplitInput
import com.example.expensetracker.domain.split.SplitResult
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.*
import com.example.expensetracker.ui.transaction.CategoryPicker

/** Add or edit a shared expense. [key] carries the expense id or a group / friend to prefill. */
@Composable
fun EditExpenseScreen(vm: AppViewModel, key: EditExpense, onBack: () -> Unit) {
    Scaffold(topBar = { BackTopBar(stringResource(if (key.id == null) R.string.add_expense else R.string.edit_expense), onBack) }) { padding ->
        WithLedger(vm, Modifier.padding(padding)) { ledger ->
            val existing = key.id?.let { id -> ledger.expenses.firstOrNull { it.id == id } }
            if (key.id != null && existing == null) {
                EmptyState(stringResource(R.string.not_found), stringResource(R.string.not_found_hint), Modifier.padding(padding))
            } else {
                ExpenseForm(vm, ledger, key, existing, onBack, Modifier.padding(padding))
            }
        }
    }
}

private fun splitErrorText(res: Resources, error: SplitError, diff: Long, currency: String): String = when (error) {
    SplitError.NON_POSITIVE_TOTAL -> res.getString(R.string.err_amount)
    SplitError.NO_PARTICIPANTS -> res.getString(R.string.err_no_participants)
    SplitError.DUPLICATE_PARTICIPANT -> res.getString(R.string.err_duplicate_person)
    SplitError.NEGATIVE_AMOUNT -> res.getString(R.string.err_negative)
    SplitError.EXACT_SUM_MISMATCH ->
        if (diff > 0) res.getString(R.string.left_to_assign, Money.format(diff, currency))
        else res.getString(R.string.too_much_assigned, Money.format(-diff, currency))
    SplitError.PERCENT_NOT_100 ->
        if (diff > 0) res.getString(R.string.left_to_assign, "${diff / 100.0}%")
        else res.getString(R.string.too_much_assigned, "${-diff / 100.0}%")
    SplitError.NON_POSITIVE_WEIGHT -> res.getString(R.string.err_share_min)
    SplitError.ADJUSTMENTS_EXCEED_TOTAL -> res.getString(R.string.err_adjustments)
    SplitError.INVALID_ITEM -> res.getString(R.string.err_invalid_item)
    SplitError.ITEMS_SUM_MISMATCH ->
        if (diff > 0) res.getString(R.string.left_to_assign, Money.format(diff, currency))
        else res.getString(R.string.too_much_assigned, Money.format(-diff, currency))
}

private fun expenseErrorText(res: Resources, error: ExpenseError): String = res.getString(
    when (error) {
        ExpenseError.EMPTY_DESCRIPTION -> R.string.err_description
        ExpenseError.NON_POSITIVE_TOTAL -> R.string.err_amount
        ExpenseError.NO_PAYER -> R.string.err_no_payer
        ExpenseError.PAYER_SUM_MISMATCH -> R.string.err_paid_sum
        ExpenseError.SHARE_SUM_MISMATCH -> R.string.err_share_sum
        ExpenseError.NO_PARTICIPANTS -> R.string.err_no_participants
        ExpenseError.DUPLICATE_PERSON -> R.string.err_duplicate_person
        ExpenseError.ACCOUNT_ON_OTHER_PAYER -> R.string.err_account_other_payer
        ExpenseError.NOT_A_GROUP_MEMBER -> R.string.err_not_member
    }
)

@Composable
private fun ExpenseForm(vm: AppViewModel, ledger: Ledger, key: EditExpense, existing: SharedExpense?, onDone: () -> Unit, modifier: Modifier) {
    val res = LocalResources.current
    val mainCurrency by vm.mainCurrency.collectAsStateWithLifecycle()
    val selfId = ledger.selfId
    val initialGroup = existing?.groupId ?: key.groupId

    var description by rememberSaveable { mutableStateOf(existing?.description.orEmpty()) }
    var currency by rememberSaveable { mutableStateOf(existing?.currency ?: ledger.group(initialGroup)?.defaultCurrency ?: mainCurrency) }
    var amount by rememberSaveable { mutableStateOf(existing?.let { Money.toPlain(it.totalMinor, it.currency) }.orEmpty()) }
    var date by rememberSaveable { mutableLongStateOf(existing?.date ?: System.currentTimeMillis()) }
    var categoryId by rememberSaveable { mutableStateOf(existing?.categoryId) }
    var groupId by rememberSaveable { mutableStateOf(initialGroup) }
    var notes by rememberSaveable { mutableStateOf(existing?.notes.orEmpty()) }
    var splitType by rememberSaveable { mutableStateOf(existing?.splitType ?: SplitType.EQUAL) }
    var multiplePayers by rememberSaveable { mutableStateOf((existing?.payers?.size ?: 1) > 1) }
    var singlePayer by rememberSaveable { mutableStateOf(existing?.payers?.singleOrNull()?.personId ?: selfId) }
    var accountId by rememberSaveable { mutableStateOf(existing?.payers?.firstOrNull { it.personId == selfId }?.accountId) }
    var receiptPath by rememberSaveable { mutableStateOf(existing?.receiptPath) }
    var repeat by rememberSaveable { mutableStateOf<Frequency?>(null) }

    // All form state below is saveable so rotation or a window resize keeps a half-filled form.
    val participants = rememberSaveableStringList {
        when {
            existing != null -> existing.shares.map { it.personId }
            initialGroup != null -> ledger.group(initialGroup)?.memberIds.orEmpty()
            key.friendId != null -> listOf(selfId, key.friendId.orEmpty())
            else -> listOf(selfId)
        }
    }
    // Per-person text inputs: paid amounts (multiple payers) and split values.
    val paidInputs = rememberSaveableStringMap {
        existing?.let { e -> e.payers.associate { it.personId to Money.toPlain(it.amountMinor, e.currency) } }.orEmpty()
    }
    val splitInputs = rememberSaveableStringMap {
        existing?.let { e ->
            e.shares.associate { s ->
                s.personId to when (e.splitType) {
                    SplitType.EQUAL -> ""
                    SplitType.EXACT -> Money.toPlain(s.amountMinor, e.currency)
                    SplitType.PERCENT -> java.math.BigDecimal.valueOf((s.percentBp ?: 0).toLong(), 2).stripTrailingZeros().toPlainString()
                    SplitType.SHARES -> (s.weight ?: 1).toString()
                    SplitType.ADJUSTMENT -> Money.toPlain(s.adjustmentMinor ?: 0, e.currency)
                    SplitType.ITEMIZED -> ""
                }
            }
        }.orEmpty()
    }
    var picker by remember { mutableStateOf<String?>(null) }
    var presetName by remember { mutableStateOf<String?>(null) }
    val presets by vm.splitPresets.collectAsStateWithLifecycle()
    var errors by remember { mutableStateOf<List<String>>(emptyList()) }

    // Itemized bills: one row per item, shared by the people ticked on it.
    val items = rememberSaveableRowList(
        fieldsPerRow = 3,
        toFields = { row: ItemRow -> listOf(row.name, row.amount, row.people.joinToString(PEOPLE_SEPARATOR)) },
        fromFields = { f -> ItemRow(f[0], f[1], f[2].split(PEOPLE_SEPARATOR).filter { it.isNotEmpty() }) },
    ) {
        existing?.let { e -> e.items.map { ItemRow(it.name, Money.toPlain(it.amountMinor, e.currency), it.personIds) } }.orEmpty()
    }
    var extraText by rememberSaveable {
        mutableStateOf(existing?.takeIf { it.extraMinor != 0L }?.let { Money.toPlain(it.extraMinor, it.currency) }.orEmpty())
    }
    val itemized = splitType == SplitType.ITEMIZED
    // An item can be typed as quantity × price ("2x45").
    val itemAmounts = items.map { BillMath.itemAmount(it.amount, currency) }
    val extraMinor = parseSigned(extraText, currency)
    // For itemized bills the total is the items plus extras; otherwise the amount typed in.
    val total = if (itemized) itemAmounts.sumOf { it ?: 0L } + (extraMinor ?: 0L) else Money.parse(amount, currency) ?: 0L
    // Receipt scan: read on the phone, then fill the items for review. The photo is attached too.
    val scanPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            vm.scanReceipt(uri, currency) { parsed ->
                items.clear()
                parsed.items.forEach { (name, minor) -> items.add(ItemRow(name, Money.toPlain(minor, currency), participants.toList())) }
                extraText = if (parsed.extraMinor != 0L) Money.toPlain(parsed.extraMinor, currency) else ""
                if (description.isBlank()) description = parsed.merchant.orEmpty()
                splitType = SplitType.ITEMIZED
            }
            if (receiptPath == null) vm.importReceipt(uri) { receiptPath = it }
        }
    }
    val groupMembers = ledger.group(groupId)?.memberIds
    val candidates = if (groupMembers != null) groupMembers.mapNotNull(ledger::person) else ledger.people.filter { !it.archived || it.id in participants }

    fun splitInput(): SplitInput? {
        return when (splitType) {
            SplitType.EQUAL -> SplitInput.Equal(participants.toList())
            SplitType.EXACT -> SplitInput.Exact(participants.map { it to (Money.parse(splitInputs[it].orEmpty().ifBlank { "0" }, currency) ?: return null) })
            SplitType.PERCENT -> SplitInput.Percent(participants.map { p ->
                val bp = splitInputs[p].orEmpty().ifBlank { "0" }.toBigDecimalOrNull()?.movePointRight(2)
                if (bp == null || bp.stripTrailingZeros().scale() > 0) return null
                p to bp.toInt()
            })
            SplitType.SHARES -> SplitInput.Shares(participants.map { it to (splitInputs[it].orEmpty().ifBlank { "1" }.toIntOrNull() ?: return null) })
            SplitType.ADJUSTMENT -> SplitInput.Adjustment(participants.map { it to (Money.parse(splitInputs[it].orEmpty().ifBlank { "0" }, currency) ?: return null) })
            SplitType.ITEMIZED -> SplitInput.Itemized(
                items.mapIndexed { i, row -> SplitItem(row.name.trim(), itemAmounts[i] ?: return null, row.people.filter { it in participants }) },
                extraMinor ?: return null,
                participants.toList(),
            )
        }
    }
    val input = splitInput()
    val preview = input?.let { SplitCalculator.split(total, it) }

    fun payers(): List<ExpensePayer>? = if (multiplePayers) {
        participants.mapNotNull { p ->
            val text = paidInputs[p].orEmpty()
            if (text.isBlank()) null else (Money.parse(text, currency) ?: return null).takeIf { it > 0 }?.let {
                ExpensePayer(p, it, if (p == selfId) accountId else null)
            }
        }
    } else {
        listOf(ExpensePayer(singlePayer, total, if (singlePayer == selfId) accountId else null))
    }

    fun save() {
        val problems = mutableListOf<String>()
        if (!itemized && Money.parse(amount, currency) == null) problems += res.getString(R.string.err_amount)
        if (accountId != null && ledger.account(accountId)?.currency != currency) problems += res.getString(R.string.err_account_currency)
        val paid = payers()
        if (paid == null) problems += res.getString(R.string.err_paid_invalid)
        val shares = when (preview) {
            is SplitResult.Ok -> preview.shares
            is SplitResult.Error -> { problems += splitErrorText(res, preview.error, preview.differenceMinor, currency); null }
            null -> { problems += res.getString(R.string.err_split_invalid); null }
        }
        if (problems.isEmpty() && paid != null && shares != null) {
            val expense = SharedExpense(
                id = existing?.id ?: newId(),
                description = description.trim(),
                totalMinor = total,
                currency = currency,
                date = date,
                groupId = groupId,
                categoryId = categoryId,
                notes = notes.trim(),
                splitType = splitType,
                receiptPath = receiptPath,
                payers = paid,
                shares = shares.filter { it.amountMinor > 0 || splitType != SplitType.EQUAL },
                items = if (itemized) (input as SplitInput.Itemized).items else emptyList(),
                extraMinor = if (itemized) extraMinor ?: 0L else 0L,
                createdAt = existing?.createdAt ?: 0,
            )
            problems += ExpenseValidator.validate(expense, selfId, groupMembers).map { expenseErrorText(res, it) }
            if (problems.isEmpty()) {
                val rule = repeat?.let {
                    RecurringRule(template = RecurringTemplate.OfExpense(expense.copy(receiptPath = null)), frequency = it, startAt = expense.date)
                }
                vm.saveExpense(expense, repeat = rule, onSuccess = onDone)
            }
        }
        errors = problems.distinct()
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        OutlinedTextField(description, { description = it }, label = { Text(stringResource(R.string.description)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { picker = "currency" }) { Text(Currencies.symbol(currency) + " " + currency) }
            OutlinedTextField(
                if (itemized) Money.toPlain(total, currency) else amount, { amount = it },
                label = { Text(stringResource(R.string.amount)) }, singleLine = true, enabled = !itemized, modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
        AmountInWords(if (itemized) Money.toPlain(total, currency) else amount, currency, Modifier.padding(start = 8.dp))
        DateTimeRow(stringResource(R.string.date), date, { date = it }, ExpenseColor)
        FieldRow(stringResource(R.string.category), ledger.category(categoryId)?.let { "${it.icon} ${it.name}" } ?: stringResource(R.string.none), { picker = "category" })
        FieldRow(stringResource(R.string.group), ledger.group(groupId)?.name ?: stringResource(R.string.no_group), if (existing == null || groupId == null) ({ picker = "group" }) else null)

        Section(stringResource(R.string.with))
        candidates.forEach { person ->
            Row(
                Modifier.fillMaxWidth().clickable {
                    if (person.id in participants) participants.remove(person.id) else participants.add(person.id)
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(person.id in participants, { if (it) participants.add(person.id) else participants.remove(person.id) })
                Text(person.name)
            }
        }
        if (groupMembers == null) TextButton(onClick = { picker = "newFriend" }) { Text("+ " + stringResource(R.string.add_new_friend)) }

        Section(stringResource(R.string.paid_by))
        Row {
            FilterChip(!multiplePayers, { multiplePayers = false }, label = { Text(stringResource(R.string.one_person)) })
            Spacer(Modifier.width(8.dp))
            FilterChip(multiplePayers, { multiplePayers = true }, label = { Text(stringResource(R.string.multiple_people)) })
        }
        if (!multiplePayers) {
            FieldRow(stringResource(R.string.paid_by), ledger.person(singlePayer)?.name ?: "?", { picker = "payer" })
        } else {
            participants.forEach { p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ledger.person(p)?.name.orEmpty(), Modifier.weight(1f))
                    OutlinedTextField(paidInputs[p].orEmpty(), { paidInputs[p] = it }, singleLine = true, modifier = Modifier.width(140.dp), placeholder = { Text("0") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),)
                }
            }
            val paidSum = participants.sumOf { Money.parse(paidInputs[it].orEmpty(), currency) ?: 0L }
            if (paidSum != total) Text(stringResource(R.string.paid_so_far, Money.format(paidSum, currency), Money.format(total, currency)), fontSize = TextSize.caption, color = ExpenseColor)
        }
        val selfPays = if (multiplePayers) (paidInputs[selfId].orEmpty().isNotBlank()) else singlePayer == selfId
        if (selfPays) {
            FieldRow(stringResource(R.string.payment_came_from), ledger.account(accountId)?.name ?: stringResource(R.string.not_tracked), { picker = "account" })
        }

        Section(stringResource(R.string.split))
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            listOf(
                SplitType.EQUAL to stringResource(R.string.split_equal), SplitType.EXACT to stringResource(R.string.split_exact), SplitType.PERCENT to "%",
                SplitType.SHARES to stringResource(R.string.split_shares), SplitType.ADJUSTMENT to "+/−",
                SplitType.ITEMIZED to stringResource(R.string.split_itemized),
            ).forEach { (type, label) ->
                FilterChip(splitType == type, { splitType = type }, label = { Text(label) }, modifier = Modifier.padding(end = 6.dp))
            }
        }
        // Saved splits ("Flat 60/40"): apply one, or save the current people and values as a new one.
        Row {
            TextButton(onClick = { picker = "presets" }) { Text("⭐ " + stringResource(R.string.split_presets)) }
            if (!itemized) TextButton(onClick = { presetName = "" }) { Text(stringResource(R.string.save_as_preset)) }
        }
        val computed = (preview as? SplitResult.Ok)?.shares?.associate { it.personId to it.amountMinor }.orEmpty()
        participants.forEach { p ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(ledger.person(p)?.name.orEmpty(), Modifier.weight(1f))
                if (splitType != SplitType.EQUAL && !itemized) {
                    OutlinedTextField(
                        splitInputs[p].orEmpty(), { splitInputs[p] = it }, singleLine = true, modifier = Modifier.width(110.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = if (splitType == SplitType.ADJUSTMENT) KeyboardType.Text else KeyboardType.Decimal),
                        placeholder = { Text(if (splitType == SplitType.SHARES) "1" else "0") },
                        suffix = { if (splitType == SplitType.PERCENT) Text("%") },
                    )
                }
                Text(computed[p]?.let { Money.format(it, currency) } ?: "—", Modifier.width(110.dp).padding(start = 8.dp), fontSize = TextSize.body)
            }
        }
        if (itemized) {
            ItemsEditor(
                items = items,
                participants = participants.toList(),
                nameOf = { ledger.person(it)?.name.orEmpty() },
                extraText = extraText,
                onExtraChange = { extraText = it },
                currency = currency,
            )
            Text(
                stringResource(
                    R.string.items_total_line,
                    Money.format(itemAmounts.sumOf { it ?: 0L }, currency),
                    Money.format(extraMinor ?: 0L, currency),
                    Money.format(total, currency),
                ),
                fontSize = TextSize.caption, color = Color.Gray,
            )
        }
        if (vm.canScanReceipts) {
            OutlinedButton(onClick = { scanPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Text("📷 " + stringResource(R.string.scan_receipt))
            }
        }
        if (preview is SplitResult.Error && total > 0) {
            Text(splitErrorText(res, preview.error, preview.differenceMinor, currency), color = ExpenseColor, fontSize = TextSize.body)
        }

        OutlinedTextField(notes, { notes = it }, label = { Text(stringResource(R.string.notes)) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        ReceiptField(vm, receiptPath) { receiptPath = it }
        if (existing == null) RepeatField(repeat) { repeat = it }
        errors.forEach { Text(it, color = ExpenseColor, fontSize = TextSize.body) }
        Button(onClick = ::save, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) { Text(stringResource(R.string.save)) }
    }

    presetName?.let { initial ->
        var name by remember { mutableStateOf(initial) }
        AlertDialog(
            onDismissRequest = { presetName = null },
            title = { Text(stringResource(R.string.save_as_preset)) },
            text = { OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.preset_name)) }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    val people = participants.toList()
                    val values = if (splitType == SplitType.EQUAL) emptyMap() else splitInputs.filterKeys { it in people }
                    vm.saveSplitPreset(SplitPreset(name = name, splitType = splitType, personIds = people, values = values))
                    presetName = null
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { presetName = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    when (picker) {
        "presets" -> PresetsDialog(
            presets,
            onApply = { p ->
                val people = p.personIds.filter { ledger.person(it) != null }
                if (people.isNotEmpty()) {
                    participants.clear(); participants.addAll(people)
                    splitType = p.splitType
                    splitInputs.clear(); splitInputs.putAll(p.values.filterKeys { it in people })
                }
                picker = null
            },
            onDelete = vm::deleteSplitPreset,
            onDismiss = { picker = null },
        )
        "currency" -> ChoiceDialog(stringResource(R.string.currency), Currencies.common, { it }, { currency = it; accountId = null }, { picker = null })
        "category" -> CategoryPicker(vm, ledger, CategoryKind.EXPENSE, onPick = { categoryId = it }, onDismiss = { picker = null }, selectedId = categoryId)
        "group" -> ChoiceDialog(
            stringResource(R.string.group), listOf<String?>(null) + ledger.groups.filter { !it.archived }.map { it.id },
            { ledger.group(it)?.name ?: res.getString(R.string.no_group) },
            { g ->
                groupId = g
                if (g != null) {
                    participants.clear()
                    participants.addAll(ledger.group(g)?.memberIds.orEmpty())
                    ledger.group(g)?.defaultCurrency?.let { currency = it }
                }
            },
            { picker = null },
        )
        "payer" -> ChoiceDialog(stringResource(R.string.paid_by), participants.mapNotNull(ledger::person), { it.name }, { singlePayer = it.id }, { picker = null })
        "account" -> ChoiceDialog(
            stringResource(R.string.account), listOf<String?>(null) + ledger.accounts.filter { !it.archived && it.currency == currency }.map { it.id },
            { ledger.account(it)?.let { a -> "${a.icon} ${a.name}" } ?: res.getString(R.string.not_tracked) }, { accountId = it }, { picker = null },
        )
        "newFriend" -> PersonDialog(null, onSave = { person -> vm.savePerson(person) { participants.add(person.id) } }, onDismiss = { picker = null })
    }
}

@Composable
private fun Section(title: String) {
    Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
    HorizontalDivider(color = Color.LightGray.copy(alpha = 0.4f))
}

/** Separator for saving an item's people as one string (ids are UUIDs, so it never appears in them). */
private const val PEOPLE_SEPARATOR = ","

/** Editable line of an itemized bill (text fields kept as typed). */
private data class ItemRow(val name: String, val amount: String, val people: List<String>)

/** Parses an amount that may start with "-" (a discount). Blank means zero; null means invalid. */
private fun parseSigned(text: String, currency: String): Long? {
    val t = text.trim()
    if (t.isEmpty()) return 0L
    val negative = t.startsWith("-") || t.startsWith("−")
    val value = Money.parse(t.trimStart('-', '−'), currency) ?: return null
    return if (negative) -value else value
}

@Composable
private fun ItemsEditor(
    items: MutableList<ItemRow>,
    participants: List<String>,
    nameOf: (String) -> String,
    extraText: String,
    onExtraChange: (String) -> Unit,
    currency: String,
) {
    items.forEachIndexed { index, row ->
        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Column(Modifier.padding(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        row.name, { items[index] = row.copy(name = it) }, label = { Text(stringResource(R.string.item_name)) },
                        singleLine = true, modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        row.amount, { items[index] = row.copy(amount = it) }, label = { Text(currency) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        singleLine = true, modifier = Modifier.width(100.dp).padding(start = 6.dp),
                    )
                    TextButton(onClick = { items.removeAt(index) }) { Text("✕") }
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    participants.forEach { p ->
                        val on = p in row.people
                        FilterChip(
                            on,
                            { items[index] = row.copy(people = if (on) row.people - p else row.people + p) },
                            label = { Text(nameOf(p)) },
                            modifier = Modifier.padding(end = 4.dp),
                        )
                    }
                }
            }
        }
    }
    TextButton(onClick = { items.add(ItemRow("", "", participants)) }) { Text("+ " + stringResource(R.string.add_item)) }
    Text(stringResource(R.string.item_quantity_hint), fontSize = TextSize.caption, color = Color.Gray)
    // Tax and tip as a percentage of the items, minus a discount: fills the extra below.
    var tax by rememberSaveable { mutableStateOf("") }
    var tip by rememberSaveable { mutableStateOf("") }
    var discount by rememberSaveable { mutableStateOf("") }
    val itemsMinor = items.sumOf { BillMath.itemAmount(it.amount, currency) ?: 0L }
    LaunchedEffect(tax, tip, discount, itemsMinor) {
        if (tax.isNotBlank() || tip.isNotBlank() || discount.isNotBlank()) {
            BillMath.extra(itemsMinor, tax, tip, discount, currency)?.let { onExtraChange(if (it == 0L) "" else Money.toPlain(it, currency)) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(tax, { tax = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.tax_percent)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        OutlinedTextField(tip, { tip = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.tip_percent)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        OutlinedTextField(discount, { discount = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.discount)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
    }
    OutlinedTextField(
        extraText, onExtraChange, label = { Text(stringResource(R.string.tax_tip_discount)) },
        singleLine = true, modifier = Modifier.fillMaxWidth(),
    )
}

/** Saved splits: tap one to use it, ✕ to delete it. */
@Composable
private fun PresetsDialog(presets: List<SplitPreset>, onApply: (SplitPreset) -> Unit, onDelete: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.split_presets)) },
        text = {
            Column {
                if (presets.isEmpty()) Text(stringResource(R.string.no_presets_hint), color = Color.Gray)
                presets.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onApply(p) }, modifier = Modifier.weight(1f)) { Text(p.name, modifier = Modifier.fillMaxWidth()) }
                        TextButton(onClick = { onDelete(p.id) }) { Text("✕", color = ExpenseColor) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}
