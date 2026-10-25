@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.expensetracker.ui.accounts

import com.example.expensetracker.theme.TextSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracker.R
import com.example.expensetracker.i18n.DefaultNames
import androidx.navigation3.runtime.NavKey
import com.example.expensetracker.AccountDetail
import com.example.expensetracker.EditAccount
import com.example.expensetracker.FriendDetail
import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.AccountType
import com.example.expensetracker.EditTransaction
import com.example.expensetracker.domain.money.Currencies
import com.example.expensetracker.domain.money.CurrencyConverter
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.Entry
import com.example.expensetracker.domain.report.Reports
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.*
import com.example.expensetracker.ui.transaction.EntryRow
import com.example.expensetracker.ui.transaction.entryTarget

/** Accounts tab: assets, liabilities, grouped account balances, and friend balances. */
@Composable
fun AccountsTab(vm: AppViewModel, open: (NavKey) -> Unit, modifier: Modifier = Modifier) {
    val currency by vm.mainCurrency.collectAsStateWithLifecycle()
    val rates by vm.rates.collectAsStateWithLifecycle()
    var showArchived by rememberSaveable { mutableStateOf(false) }

    WithLedger(vm, modifier) { ledger ->
        val balances = remember(ledger) { ledger.accountBalances() }
        val friends = remember(ledger) { ledger.balancesWithSelf() }
        val visible = ledger.accounts.filter { showArchived || !it.archived }.sortedWith(compareBy({ it.sortOrder }, { it.name }))

        var assets = 0L
        var liabilities = 0L
        var unconverted = 0
        fun count(minor: Long, from: String) {
            val converted = CurrencyConverter.convert(minor, from, currency, rates) ?: run { unconverted++; return }
            if (converted >= 0) assets += converted else liabilities -= converted
        }
        ledger.accounts.filter { it.includeInTotals && !it.archived }.forEach { count(balances[it.id] ?: 0, it.currency) }
        friends.values.forEach { byCurrency -> byCurrency.forEach { (cur, amount) -> count(amount, cur) } }

        Column(modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.tab_accounts), fontSize = TextSize.heading, modifier = Modifier.weight(1f))
                TextButton(onClick = { showArchived = !showArchived }) { Text(stringResource(if (showArchived) R.string.hide_archived else R.string.show_archived)) }
                TextButton(onClick = { open(EditAccount()) }) { Text("+ " + stringResource(R.string.add)) }
            }
            TotalsStrip(
                listOf(
                    Triple(stringResource(R.string.assets), Money.format(assets, currency, false), IncomeColor),
                    Triple(stringResource(R.string.liabilities), Money.format(liabilities, currency, false), ExpenseColor),
                    Triple(stringResource(R.string.total), Money.format(assets - liabilities, currency, false), MaterialTheme.colorScheme.onSurface),
                )
            )
            if (unconverted > 0) {
                Text(
                    stringResource(R.string.unconverted_hint, unconverted),
                    fontSize = TextSize.caption, color = Color.Gray, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            if (ledger.accounts.isEmpty()) {
                EmptyState(stringResource(R.string.no_accounts), stringResource(R.string.no_accounts_hint))
            }
            LazyColumn(Modifier.fillMaxSize()) {
                visible.groupBy { it.groupName }.forEach { (group, accounts) ->
                    item(key = "group-$group") {
                        val sameCurrency = accounts.all { it.currency == accounts.first().currency }
                        GroupHeader(
                            group,
                            if (sameCurrency) Money.format(
                                accounts.filter { it.includeInTotals && !it.archived }.sumOf { balances[it.id] ?: 0 },
                                accounts.first().currency,
                            ) else "",
                        )
                    }
                    items(accounts, key = { it.id }) { account ->
                        val balance = balances[account.id] ?: 0
                        val dim = !account.includeInTotals || account.archived
                        Row(
                            Modifier.fillMaxWidth().clickable { open(AccountDetail(account.id)) }.padding(horizontal = 24.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                account.name + if (account.archived) " (" + stringResource(R.string.archived_label) + ")" else "",
                                fontSize = TextSize.item, color = if (dim) Color.Gray else Color.Unspecified, modifier = Modifier.weight(1f),
                            )
                            Text(Money.format(balance, account.currency), color = if (dim) Color.Gray else balanceColor(balance), fontSize = TextSize.item)
                        }
                        HorizontalDivider()
                    }
                }
                val friendRows = friends.flatMap { (personId, byCurrency) ->
                    byCurrency.filter { it.value != 0L }.map { Triple(personId, it.key, it.value) }
                }
                if (friendRows.isNotEmpty()) {
                    item { GroupHeader(stringResource(R.string.friends_shared), "") }
                    items(friendRows) { (personId, cur, amount) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { open(FriendDetail(personId)) }
                                .padding(horizontal = 24.dp, vertical = 14.dp),
                        ) {
                            Text(
                                stringResource(if (amount > 0) R.string.x_owes_you_short else R.string.you_owe_x_short, ledger.person(personId)?.name ?: "?"),
                                fontSize = TextSize.item, modifier = Modifier.weight(1f),
                            )
                            Text(Money.format(amount, cur), color = balanceColor(amount), fontSize = TextSize.item)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(title: String, total: String) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = Color.Gray, fontSize = TextSize.body, modifier = Modifier.weight(1f))
        Text(total, color = Color.Gray, fontSize = TextSize.body)
    }
    HorizontalDivider()
}

/** Balance and history of one account. */
@Composable
fun AccountDetailScreen(vm: AppViewModel, id: String, open: (NavKey) -> Unit, onBack: () -> Unit) {
    Scaffold(topBar = { BackTopBar(stringResource(R.string.account), onBack) { TextButton(onClick = { open(EditAccount(id)) }) { Text(stringResource(R.string.edit)) } } }) { padding ->
        WithLedger(vm, Modifier.padding(padding)) { ledger ->
            val account = ledger.account(id)
            if (account == null) {
                EmptyState(stringResource(R.string.not_found), stringResource(R.string.not_found_hint), Modifier.padding(padding))
                return@WithLedger
            }
            val balance = ledger.accountBalances()[id] ?: 0
            val entries = remember(ledger, id) {
                Reports.entries(ledger).filter { e ->
                    when (e) {
                        is Entry.Personal -> e.transaction.accountId == id || e.transaction.toAccountId == id
                        is Entry.Shared -> e.expense.payers.any { it.accountId == id }
                        is Entry.Payment -> e.settlement.accountId == id
                    }
                }
            }
            LazyColumn(Modifier.padding(padding).fillMaxSize()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("${account.icon} ${account.name}", fontSize = TextSize.heading)
                        Text("${account.groupName} · ${account.currency}", color = Color.Gray)
                        Spacer(Modifier.height(8.dp))
                        MoneyText(balance, account.currency, color = balanceColor(balance), fontSize = 28, bold = true)
                        Text(stringResource(R.string.opening_balance_x, Money.format(account.openingBalanceMinor, account.currency)), color = Color.Gray, fontSize = TextSize.body)
                        // A card that owes money: pay the whole bill with one transfer from a bank account.
                        if (account.type == AccountType.CARD && balance < 0) {
                            Button(
                                onClick = { open(EditTransaction(transferTo = account.id, amount = Money.toPlain(-balance, account.currency))) },
                                modifier = Modifier.padding(top = 8.dp),
                            ) { Text(stringResource(R.string.pay_card_bill, Money.format(-balance, account.currency))) }
                        }
                    }
                    HorizontalDivider()
                }
                if (entries.isEmpty()) item { EmptyState(stringResource(R.string.no_entries), stringResource(R.string.no_entries_account_hint)) }
                items(entries, key = { it.id }) { entry ->
                    EntryRow(ledger, entry, onClick = { entryTarget(ledger, entry)?.let(open) }, showDate = true)
                }
            }
        }
    }
}

/** Add (id == null) or edit an account. */
@Composable
fun EditAccountScreen(vm: AppViewModel, id: String?, onBack: () -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            BackTopBar(stringResource(if (id == null) R.string.add_account else R.string.edit_account), onBack) {
                if (id != null) TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.delete), color = ExpenseColor) }
            }
        }
    ) { padding ->
        WithLedger(vm, Modifier.padding(padding)) { ledger ->
            val existing = id?.let(ledger::account)
            if (id != null && existing == null) {
                EmptyState(stringResource(R.string.not_found), stringResource(R.string.not_found_hint), Modifier.padding(padding))
            } else {
                AccountForm(vm, existing, ledger.accounts.size, onBack, Modifier.padding(padding))
            }
        }
    }
    if (confirmDelete && id != null) {
        ConfirmDialog(
            stringResource(R.string.delete_account_q),
            stringResource(R.string.delete_account_hint),
            stringResource(R.string.delete),
            onConfirm = { vm.deleteAccount(id, onBack) },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun AccountForm(vm: AppViewModel, existing: Account?, count: Int, onDone: () -> Unit, modifier: Modifier) {
    val res = LocalResources.current
    fun defaultGroup(t: AccountType) = DefaultNames.accountGroup(res, Account.defaultGroupName(t))
    val mainCurrency by vm.mainCurrency.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var type by rememberSaveable { mutableStateOf(existing?.type ?: AccountType.CASH) }
    var group by rememberSaveable { mutableStateOf(existing?.groupName ?: defaultGroup(AccountType.CASH)) }
    var currency by rememberSaveable { mutableStateOf(existing?.currency ?: mainCurrency) }
    var opening by rememberSaveable {
        mutableStateOf(existing?.let { Money.toPlain(it.openingBalanceMinor, it.currency) } ?: "")
    }
    var include by rememberSaveable { mutableStateOf(existing?.includeInTotals ?: true) }
    var archived by rememberSaveable { mutableStateOf(existing?.archived ?: false) }
    var picker by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FieldRow(stringResource(R.string.type), accountTypeLabel(res, type), { picker = "type" })
        OutlinedTextField(group, { group = it }, label = { Text(stringResource(R.string.shown_under)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FieldRow(stringResource(R.string.currency), currency, if (existing == null) ({ picker = "currency" }) else null)
        OutlinedTextField(
            opening, { opening = it },
            label = { Text(stringResource(R.string.opening_balance_hint)) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.include_in_totals), modifier = Modifier.weight(1f))
            Switch(include, { include = it })
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.archived_hidden), modifier = Modifier.weight(1f))
            Switch(archived, { archived = it })
        }
        error?.let { Text(it, color = ExpenseColor) }
        Button(
            onClick = {
                val negative = opening.trim().startsWith("-")
                val parsed = if (opening.isBlank()) 0L else Money.parse(opening.trim().removePrefix("-"), currency)
                error = when {
                    name.isBlank() -> res.getString(R.string.err_name)
                    parsed == null -> res.getString(R.string.err_opening_balance)
                    else -> null
                }
                if (error == null) {
                    val base = existing ?: Account(name = name, sortOrder = count)
                    vm.saveAccount(
                        base.copy(
                            name = name.trim(),
                            type = type,
                            // Built-in group names are stored in English so they follow the app language.
                            groupName = group.trim().let { g -> if (g.isEmpty() || g == defaultGroup(type)) Account.defaultGroupName(type) else g },
                            currency = currency,
                            openingBalanceMinor = if (negative) -parsed!! else parsed!!,
                            includeInTotals = include,
                            archived = archived,
                            icon = when (type) {
                                AccountType.CASH -> "💵"
                                AccountType.BANK -> "🏦"
                                AccountType.CARD -> "💳"
                                AccountType.SAVINGS -> "🐖"
                                AccountType.OTHER -> "👛"
                            },
                        ),
                        onDone,
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        ) { Text(stringResource(R.string.save)) }
    }

    when (picker) {
        "type" -> ChoiceDialog(stringResource(R.string.account_type), AccountType.entries, { accountTypeLabel(res, it) }, {
            if (group == defaultGroup(type)) group = defaultGroup(it)
            type = it
        }, { picker = null })
        "currency" -> ChoiceDialog(stringResource(R.string.currency), Currencies.common, { "$it (${Currencies.symbol(it)})" }, { currency = it }, { picker = null })
    }
}

private fun accountTypeLabel(res: android.content.res.Resources, type: AccountType): String = res.getString(
    when (type) {
        AccountType.CASH -> R.string.type_cash
        AccountType.BANK -> R.string.type_bank
        AccountType.CARD -> R.string.type_card
        AccountType.SAVINGS -> R.string.type_savings
        AccountType.OTHER -> R.string.type_other
    }
)
