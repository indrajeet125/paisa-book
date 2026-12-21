@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.expensetracker.ui.split

import com.example.expensetracker.theme.TextSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.example.expensetracker.ActivityFeed
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import kotlinx.coroutines.launch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracker.R
import androidx.navigation3.runtime.NavKey
import com.example.expensetracker.EditExpense
import com.example.expensetracker.EditGroup
import com.example.expensetracker.ExpenseDetail
import com.example.expensetracker.FriendDetail
import com.example.expensetracker.GroupDetail
import com.example.expensetracker.SettleUp
import com.example.expensetracker.LoanKind
import com.example.expensetracker.domain.balance.BalanceEngine
import com.example.expensetracker.domain.model.FriendGroup
import com.example.expensetracker.domain.model.Person
import com.example.expensetracker.domain.model.Settlement
import com.example.expensetracker.domain.model.newId
import com.example.expensetracker.domain.money.Currencies
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.Entry
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.domain.report.Reports
import com.example.expensetracker.domain.report.LoanInfo
import com.example.expensetracker.domain.report.LoanStatus
import com.example.expensetracker.domain.report.Loans
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.LedgerState
import com.example.expensetracker.ui.common.*
import com.example.expensetracker.ui.components.ChartColors
import com.example.expensetracker.ui.components.DivergingBarChart
import com.example.expensetracker.ui.components.DivergingItem
import com.example.expensetracker.ui.transaction.EntryRow
import com.example.expensetracker.ui.transaction.entryTarget

/** "₹ 250.00 owes you" style text for a balance with the owner. */
private fun balanceText(res: android.content.res.Resources, name: String, amount: Long, currency: String): String = when {
    amount > 0 -> res.getString(R.string.x_owes_you, name, Money.format(amount, currency))
    amount < 0 -> res.getString(R.string.you_owe_x, name, Money.format(-amount, currency))
    else -> res.getString(R.string.settled_up)
}

/** Split tab, laid out like the other tabs: totals strip, friends and groups. */
@Composable
fun SplitTab(vm: AppViewModel, open: (NavKey) -> Unit, modifier: Modifier = Modifier) {
    val mainCurrency by vm.mainCurrency.collectAsStateWithLifecycle()
    val res = LocalResources.current
    // Page 0 = friends, 1 = groups; swipe or tap a tab. The pager state survives rotation.
    val pager = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()
    var addFriend by remember { mutableStateOf(false) }
    var showArchived by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            FloatingActionButton(onClick = { open(EditExpense()) }, containerColor = ExpenseColor) {
                Text("+", fontSize = TextSize.display, color = Color.White)
            }
        },
    ) { padding ->
        WithLedger(vm, Modifier.padding(padding)) { ledger ->
            val withSelf = remember(ledger) { ledger.balancesWithSelf() }
            val overall = remember(withSelf) { BalanceEngine.overall(withSelf) }
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.split), fontSize = TextSize.title, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { open(ActivityFeed) }) { Text(stringResource(R.string.activity_feed)) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf(stringResource(R.string.friends), stringResource(R.string.groups)).forEachIndexed { index, label ->
                        val selected = pager.currentPage == index
                        TextButton(onClick = { scope.launch { pager.animateScrollToPage(index) } }) {
                            Text(
                                label,
                                color = if (selected) ExpenseColor else Color.Gray,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
                HorizontalDivider()
                SplitTotals(overall, mainCurrency)
                HorizontalPager(pager, Modifier.fillMaxSize(), key = { it }) { page ->
                    LazyColumn(Modifier.fillMaxSize()) {
                        if (page == 0) {
                            // Archived friends stay listed while money is still open, so no balance is hidden.
                            val allFriends = ledger.people.filter { !it.isSelf }
                            val friends = allFriends.filter { f ->
                                !f.archived || showArchived || withSelf[f.id].orEmpty().any { it.value != 0L }
                            }
                            // Who owes whom at a glance (main currency): right = owes you, left = you owe.
                            val chartItems = friends.mapNotNull { f ->
                                withSelf[f.id]?.get(mainCurrency)?.takeIf { it != 0L }?.let { DivergingItem(f.name, it) }
                            }.sortedByDescending { it.value }
                            if (chartItems.size >= 2) {
                                item {
                                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                        Text(stringResource(R.string.chart_friend_balances), fontWeight = FontWeight.Bold)
                                        Text(stringResource(R.string.chart_friend_balances_hint), fontSize = TextSize.caption, color = Color.Gray)
                                        Spacer(Modifier.height(8.dp))
                                        DivergingBarChart(
                                            chartItems, positive = ChartColors.income(), negative = ChartColors.expense(),
                                            formatValue = { Money.compact(it, mainCurrency) },
                                        )
                                    }
                                    SectionDivider()
                                }
                            }
                            if (friends.isEmpty()) item { EmptyState(stringResource(R.string.no_friends), stringResource(R.string.no_friends_hint)) }
                            items(friends, key = { it.id }) { friend ->
                                BalanceRow(
                                    title = friend.name + if (friend.archived) " (" + stringResource(R.string.archived_label) + ")" else "",
                                    subtitle = friend.phone?.takeIf { it.isNotBlank() } ?: friend.email.orEmpty(),
                                    balances = withSelf[friend.id].orEmpty(),
                                    onClick = { open(FriendDetail(friend.id)) },
                                )
                            }
                            item {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { addFriend = true }, modifier = Modifier.padding(8.dp)) { Text("+ " + stringResource(R.string.add_friend)) }
                                    if (allFriends.any { it.archived }) {
                                        Spacer(Modifier.weight(1f))
                                        TextButton(onClick = { showArchived = !showArchived }, modifier = Modifier.padding(8.dp)) {
                                            Text(stringResource(if (showArchived) R.string.hide_archived else R.string.show_archived))
                                        }
                                    }
                                }
                            }
                            item {
                                Text(
                                    stringResource(R.string.local_only_hint),
                                    fontSize = TextSize.caption, color = Color.Gray, modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        } else {
                            val groups = ledger.groups.filter { !it.archived }
                            if (groups.isEmpty()) item { EmptyState(stringResource(R.string.no_groups), stringResource(R.string.no_groups_hint)) }
                            items(groups, key = { it.id }) { group ->
                                val net = groupNet(ledger, group.id)
                                BalanceRow(
                                    title = group.name,
                                    subtitle = res.getString(R.string.n_members, group.memberIds.size),
                                    balances = net.mapNotNull { (cur, people) -> people[ledger.selfId]?.let { cur to it } }.toMap(),
                                    onClick = { open(GroupDetail(group.id)) },
                                )
                            }
                            item { TextButton(onClick = { open(EditGroup()) }, modifier = Modifier.padding(8.dp)) { Text("+ " + stringResource(R.string.new_group)) } }
                        }
                        item { Spacer(Modifier.height(80.dp)) }
                    }
                }
            }
        }
    }
    if (addFriend) PersonDialog(null, onSave = { vm.savePerson(it) }, onDismiss = { addFriend = false })
}

/** Owed / owe / net strip for the main currency, like the income / expenses / total strip. */
@Composable
private fun SplitTotals(overall: Map<String, Pair<Long, Long>>, mainCurrency: String) {
    val (owed, owe) = overall[mainCurrency] ?: (0L to 0L)
    TotalsStrip(
        listOf(
            Triple(stringResource(R.string.owed_to_you), Money.format(owed, mainCurrency, withSymbol = false), IncomeColor),
            Triple(stringResource(R.string.you_owe_label), Money.format(owe, mainCurrency, withSymbol = false), ExpenseColor),
            Triple(stringResource(R.string.total), Money.format(owed - owe, mainCurrency, withSymbol = false), MaterialTheme.colorScheme.onSurface),
        )
    )
    // Balances in other currencies are not converted; list them under the strip.
    overall.filterKeys { it != mainCurrency }.forEach { (currency, owedOwe) ->
        val (o, w) = owedOwe
        if (o > 0) Text(stringResource(R.string.you_are_owed, Money.format(o, currency)), color = IncomeColor, fontSize = TextSize.body, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
        if (w > 0) Text(stringResource(R.string.you_owe, Money.format(w, currency)), color = ExpenseColor, fontSize = TextSize.body, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
    }
}

private fun groupNet(ledger: Ledger, groupId: String) = BalanceEngine.netBalances(
    ledger.expenses.filter { it.groupId == groupId },
    ledger.settlements.filter { it.groupId == groupId },
)

@Composable
private fun SectionDivider() = HorizontalDivider(thickness = 6.dp, color = MaterialTheme.colorScheme.surfaceVariant)

/** Initial in a circle, name and detail on the left, balance per currency on the right. */
@Composable
private fun BalanceRow(title: String, subtitle: String, balances: Map<String, Long>, onClick: () -> Unit) {
    val open = balances.filterValues { it != 0L }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(title.trim().take(1).uppercase(), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, fontSize = TextSize.item, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, fontSize = TextSize.caption, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            if (open.isEmpty()) {
                Text(stringResource(R.string.settled_up), fontSize = TextSize.body, color = Color.Gray)
            } else {
                open.forEach { (currency, amount) ->
                    Text(
                        stringResource(if (amount > 0) R.string.owed_to_you else R.string.you_owe_label),
                        fontSize = TextSize.caption, color = Color.Gray,
                    )
                    Text(Money.format(kotlin.math.abs(amount), currency), fontSize = TextSize.body, fontWeight = FontWeight.Medium, color = balanceColor(amount))
                }
            }
        }
    }
    HorizontalDivider()
}

/** Add or rename a locally managed friend. Contact details are optional and stay on this phone. */
@Composable
fun PersonDialog(existing: Person?, onSave: (Person) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var phone by remember { mutableStateOf(existing?.phone.orEmpty()) }
    var email by remember { mutableStateOf(existing?.email.orEmpty()) }
    var noContactsApp by remember { mutableStateOf(false) }
    val pickContact = rememberContactPicker { picked ->
        name = picked.name
        picked.phone?.let { phone = it }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) stringResource(R.string.add_friend) else stringResource(R.string.edit_x, existing.name)) },
        text = {
            Column {
                if (existing?.isSelf != true) {
                    // Fills name and number from one contact; both stay editable.
                    OutlinedButton(onClick = { noContactsApp = !pickContact() }, modifier = Modifier.fillMaxWidth()) {
                        Text("📇 " + stringResource(R.string.choose_from_contacts))
                    }
                    if (noContactsApp) Text(stringResource(R.string.no_contacts_app), fontSize = TextSize.caption, color = ExpenseColor)
                }
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true)
                if (existing?.isSelf != true) {
                    OutlinedTextField(phone, { phone = it }, label = { Text(stringResource(R.string.phone_optional)) }, singleLine = true)
                    OutlinedTextField(email, { email = it }, label = { Text(stringResource(R.string.email_optional)) }, singleLine = true)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                val base = existing ?: Person(name = name)
                onSave(base.copy(name = name.trim(), phone = phone.trim().ifEmpty { null }, email = email.trim().ifEmpty { null }))
                onDismiss()
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun FriendDetailScreen(vm: AppViewModel, id: String, open: (NavKey) -> Unit, onBack: () -> Unit) {
    val res = LocalResources.current
    var editing by remember { mutableStateOf(false) }
    var deletingPayment by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val state by vm.state.collectAsStateWithLifecycle()
    val ledgerNow = (state as? LedgerState.Ready)?.ledger
    val friendNow = ledgerNow?.person(id)
    Scaffold(
        topBar = {
            BackTopBar(stringResource(R.string.friend), onBack) {
                TextButton(onClick = { editing = true }) { Text(stringResource(R.string.edit)) }
                if (friendNow?.archived == true) {
                    TextButton(onClick = { vm.setPersonArchived(friendNow, archived = false) }) { Text(stringResource(R.string.unarchive)) }
                } else {
                    TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.delete), color = ExpenseColor) }
                }
            }
        },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = { open(EditExpense(friendId = id)) }) { Text("+ " + stringResource(R.string.add_expense)) } },
    ) { padding ->
        WithLedger(vm, Modifier.padding(padding)) { ledger ->
            val friend = ledger.person(id)
            if (friend == null) {
                EmptyState(stringResource(R.string.not_found), stringResource(R.string.not_found_hint), Modifier.padding(padding))
                return@WithLedger
            }
            val balances = ledger.balancesWithSelf()[id].orEmpty().filter { it.value != 0L }
            val entries = remember(ledger, id) {
                Reports.entries(ledger).filter { e ->
                    when (e) {
                        is Entry.Shared -> (e.expense.payers.map { it.personId } + e.expense.shares.map { it.personId }).contains(id)
                        is Entry.Payment -> e.settlement.fromPersonId == id || e.settlement.toPersonId == id
                        is Entry.Personal -> false
                    }
                }
            }
            val loans = remember(ledger, id) { Loans.withPerson(ledger.settlements, ledger.selfId, id, System.currentTimeMillis()) }
            LazyColumn(Modifier.padding(padding).fillMaxSize()) {
                item {
                    Column(Modifier.padding(16.dp)) {
                        Text(friend.name, fontSize = TextSize.heading)
                        listOfNotNull(friend.phone, friend.email).forEach { Text(it, color = Color.Gray, fontSize = TextSize.body) }
                        Spacer(Modifier.height(8.dp))
                        if (balances.isEmpty()) Text(stringResource(R.string.settled_up), fontSize = TextSize.title, color = Color.Gray)
                        balances.forEach { (cur, amount) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(balanceText(res, friend.name, amount, cur), color = balanceColor(amount), fontSize = TextSize.title, modifier = Modifier.weight(1f))
                                OutlinedButton(onClick = {
                                    open(
                                        if (amount > 0) SettleUp(fromId = id, toId = ledger.selfId, amountMinor = amount, currency = cur)
                                        else SettleUp(fromId = ledger.selfId, toId = id, amountMinor = -amount, currency = cur)
                                    )
                                }) { Text(stringResource(R.string.settle_up)) }
                            }
                        }
                        // A loan is a payment with no expense behind it: lending makes the friend owe you.
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { open(SettleUp(fromId = ledger.selfId, toId = id, loan = LoanKind.LEND)) }) { Text("↗ " + stringResource(R.string.lend)) }
                            OutlinedButton(onClick = { open(SettleUp(fromId = id, toId = ledger.selfId, loan = LoanKind.BORROW)) }) { Text("↙ " + stringResource(R.string.borrow)) }
                        }
                    }
                    HorizontalDivider()
                }
                if (loans.isNotEmpty()) {
                    item(key = "loans") {
                        SectionTitle(stringResource(R.string.loans))
                        Text(stringResource(R.string.loans_hint), fontSize = TextSize.caption, color = Color.Gray, modifier = Modifier.padding(horizontal = 16.dp))
                    }
                    items(loans, key = { "loan-" + it.loan.id }) { info ->
                        LoanRow(info) {
                            // Repayment goes from the borrower back to the lender, prefilled with what closes the loan.
                            val (payer, payee) = if (info.lent) id to ledger.selfId else ledger.selfId to id
                            open(SettleUp(fromId = payer, toId = payee, amountMinor = info.totalDueMinor, currency = info.loan.currency))
                        }
                    }
                    item(key = "loans-end") { HorizontalDivider(thickness = 6.dp, color = MaterialTheme.colorScheme.surfaceVariant) }
                }
                if (entries.isEmpty()) item { EmptyState(stringResource(R.string.nothing_shared), stringResource(R.string.nothing_shared_hint, friend.name)) }
                items(entries, key = { it.id }) { entry ->
                    EntryRow(ledger, entry, onClick = {
                        if (entry is Entry.Payment) { deletingPayment = entry.settlement.id } else { entryTarget(ledger, entry)?.let(open) }
                    }, showDate = true)
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
            if (editing) PersonDialog(friend, onSave = { vm.savePerson(it) }, onDismiss = { editing = false })
        }
    }
    if (confirmDelete && friendNow != null && ledgerNow != null) {
        // Deleting a friend with expenses, payments or groups would break that history: archive them instead.
        if (ledgerNow.hasHistoryWith(id)) {
            ConfirmDialog(
                stringResource(R.string.archive_friend_q), stringResource(R.string.archive_friend_hint, friendNow.name), stringResource(R.string.archive),
                onConfirm = { vm.setPersonArchived(friendNow, archived = true, onSuccess = onBack) }, onDismiss = { confirmDelete = false },
            )
        } else {
            ConfirmDialog(
                stringResource(R.string.delete_friend_q), stringResource(R.string.delete_friend_hint), stringResource(R.string.delete),
                onConfirm = { vm.deletePerson(friendNow, onBack) }, onDismiss = { confirmDelete = false },
            )
        }
    }
    DeletePaymentDialog(vm, deletingPayment) { deletingPayment = null }
}

@Composable
fun GroupDetailScreen(vm: AppViewModel, id: String, open: (NavKey) -> Unit, onBack: () -> Unit) {
    var deletingPayment by remember { mutableStateOf<String?>(null) }
    Scaffold(
        topBar = { BackTopBar(stringResource(R.string.group), onBack) { TextButton(onClick = { open(EditGroup(id)) }) { Text(stringResource(R.string.edit)) } } },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = { open(EditExpense(groupId = id)) }) { Text("+ " + stringResource(R.string.add_expense)) } },
    ) { padding ->
        WithLedger(vm, Modifier.padding(padding)) { ledger ->
            val group = ledger.group(id)
            if (group == null) {
                EmptyState(stringResource(R.string.not_found), stringResource(R.string.not_found_hint), Modifier.padding(padding))
                return@WithLedger
            }
            val expenses = ledger.expenses.filter { it.groupId == id }
            val settlements = ledger.settlements.filter { it.groupId == id }
            val net = BalanceEngine.netBalances(expenses, settlements)
            val plan = if (group.simplifyDebts) BalanceEngine.simplify(net) else BalanceEngine.pairwise(expenses, settlements)
            val history: List<Entry> = (expenses.map { Entry.Shared(it, BalanceEngine.selfShare(it, ledger.selfId), BalanceEngine.selfPaid(it, ledger.selfId)) } +
                settlements.map { Entry.Payment(it) }).sortedByDescending { it.date }

            LazyColumn(Modifier.padding(padding).fillMaxSize()) {
                item {
                    Column(Modifier.padding(16.dp)) {
                        Text(group.name, fontSize = TextSize.heading)
                        Text(group.memberIds.mapNotNull { ledger.person(it)?.name }.joinToString(", "), color = Color.Gray, fontSize = TextSize.body)
                    }
                    SectionTitle(stringResource(R.string.balances))
                }
                val rows = net.flatMap { (cur, people) -> people.filter { it.value != 0L }.map { Triple(it.key, cur, it.value) } }
                if (rows.isEmpty()) item { Text(stringResource(R.string.everyone_settled), Modifier.padding(16.dp), color = Color.Gray) }
                items(rows) { (personId, cur, amount) ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                        Text(ledger.person(personId)?.name ?: "?", modifier = Modifier.weight(1f))
                        Text(
                            stringResource(if (amount > 0) R.string.gets_back else R.string.owes, Money.format(kotlin.math.abs(amount), cur)),
                            color = balanceColor(amount),
                        )
                    }
                }
                if (plan.isNotEmpty()) {
                    item { SectionTitle(stringResource(if (group.simplifyDebts) R.string.suggested_payments else R.string.who_owes_whom)) }
                    items(plan) { debt ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${ledger.person(debt.debtorId)?.name} → ${ledger.person(debt.creditorId)?.name}: ${Money.format(debt.amountMinor, debt.currency)}",
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = {
                                open(SettleUp(debt.debtorId, debt.creditorId, id, debt.amountMinor, debt.currency))
                            }) { Text(stringResource(R.string.record)) }
                        }
                    }
                }
                item { SectionTitle(stringResource(R.string.history)) }
                if (history.isEmpty()) item { EmptyState(stringResource(R.string.no_expenses), stringResource(R.string.no_expenses_hint)) }
                items(history, key = { it.id }) { entry ->
                    EntryRow(ledger, entry, onClick = {
                        when (entry) {
                            is Entry.Shared -> open(ExpenseDetail(entry.expense.id))
                            is Entry.Payment -> deletingPayment = entry.settlement.id
                            is Entry.Personal -> Unit
                        }
                    }, showDate = true)
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }
    DeletePaymentDialog(vm, deletingPayment) { deletingPayment = null }
}

/**
 * One loan: who lent, its status against the due date (red when overdue), interest and
 * repayments so far, and what it takes to close it.
 */
@Composable
private fun LoanRow(info: LoanInfo, onRepay: () -> Unit) {
    val cur = info.loan.currency
    val repaid = info.status == LoanStatus.REPAID
    val due = info.loan.dueAt?.let { Dates.format(it, "dd MMM yyyy") }
    val (statusText, statusColor) = when (info.status) {
        LoanStatus.REPAID -> stringResource(R.string.loan_repaid) to IncomeColor
        LoanStatus.OVERDUE -> stringResource(R.string.loan_overdue, due.orEmpty()) to ExpenseColor
        LoanStatus.DUE_SOON -> stringResource(R.string.loan_due_soon, due.orEmpty()) to Color(0xFFE08A00)
        LoanStatus.ON_TIME -> stringResource(R.string.loan_due_on, due.orEmpty()) to Color.Gray
        LoanStatus.NO_DUE_DATE -> "" to Color.Gray
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (info.lent) R.string.loan_lent else R.string.loan_borrowed, Money.format(info.loan.amountMinor, cur)),
                fontSize = TextSize.item, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f),
                color = if (repaid) Color.Gray else Color.Unspecified,
            )
            Text(Dates.format(info.loan.date, "dd MMM yyyy"), fontSize = TextSize.caption, color = Color.Gray)
        }
        if (statusText.isNotEmpty()) Text(statusText, fontSize = TextSize.body, color = statusColor)
        if (info.loan.interestBp > 0) {
            Text(stringResource(R.string.loan_interest, Money.format(info.interestMinor, cur), Loans.formatRate(info.loan.interestBp)), fontSize = TextSize.caption, color = Color.Gray)
        }
        if (info.repaidMinor + info.interestPaidMinor > 0) {
            Text(stringResource(R.string.loan_paid_back, Money.format(info.repaidMinor + info.interestPaidMinor, cur)), fontSize = TextSize.caption, color = Color.Gray)
        }
        if (!repaid) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.loan_to_close, Money.format(info.totalDueMinor, cur)), fontSize = TextSize.body,
                    fontWeight = FontWeight.Bold, color = if (info.lent) IncomeColor else ExpenseColor, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRepay) { Text(stringResource(R.string.record_repayment)) }
            }
        }
    }
    HorizontalDivider()
}

@Composable
private fun DeletePaymentDialog(vm: AppViewModel, settlementId: String?, onDismiss: () -> Unit) {
    if (settlementId == null) return
    ConfirmDialog(
        stringResource(R.string.delete_payment_q), stringResource(R.string.delete_payment_hint), stringResource(R.string.delete),
        onConfirm = { vm.deleteSettlement(settlementId) }, onDismiss = onDismiss,
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
}

/** Create (id == null) or edit a group and its members. */
@Composable
fun EditGroupScreen(vm: AppViewModel, id: String?, onBack: () -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            BackTopBar(stringResource(if (id == null) R.string.new_group else R.string.edit_group), onBack) {
                if (id != null) TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.delete), color = ExpenseColor) }
            }
        }
    ) { padding ->
        WithLedger(vm, Modifier.padding(padding)) { ledger ->
            val existing = id?.let(ledger::group)
            if (id != null && existing == null) {
                EmptyState(stringResource(R.string.not_found), stringResource(R.string.not_found_hint), Modifier.padding(padding))
                return@WithLedger
            }
            GroupForm(vm, ledger, existing, onBack, Modifier.padding(padding))
        }
    }
    if (confirmDelete && id != null) {
        ConfirmDialog(
            stringResource(R.string.delete_group_q), stringResource(R.string.delete_group_hint), stringResource(R.string.delete),
            onConfirm = { vm.deleteGroup(id) { onBack(); onBack() } }, onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun GroupForm(vm: AppViewModel, ledger: Ledger, existing: FriendGroup?, onDone: () -> Unit, modifier: Modifier) {
    val mainCurrency by vm.mainCurrency.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var simplify by rememberSaveable { mutableStateOf(existing?.simplifyDebts ?: true) }
    var archived by rememberSaveable { mutableStateOf(existing?.archived ?: false) }
    var currency by rememberSaveable { mutableStateOf(existing?.defaultCurrency ?: mainCurrency) }
    val members = rememberSaveableStringList { existing?.memberIds.orEmpty() }
    var addFriend by remember { mutableStateOf(false) }
    var pickCurrency by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.group_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FieldRow(stringResource(R.string.default_currency), currency, { pickCurrency = true })
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.simplify_debts))
                Text(stringResource(R.string.simplify_debts_hint), fontSize = TextSize.caption, color = Color.Gray)
            }
            Switch(simplify, { simplify = it })
        }
        if (existing != null) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.archived_label), modifier = Modifier.weight(1f))
                Switch(archived, { archived = it })
            }
        }
        Text(stringResource(R.string.members), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
        Text(stringResource(R.string.always_member), fontSize = TextSize.caption, color = Color.Gray)
        ledger.people.filter { !it.isSelf && (!it.archived || it.id in members) }.forEach { person ->
            Row(
                Modifier.fillMaxWidth().clickable { if (person.id in members) members.remove(person.id) else members.add(person.id) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(person.id in members, { checked -> if (checked) members.add(person.id) else members.remove(person.id) })
                Text(person.name)
            }
        }
        TextButton(onClick = { addFriend = true }) { Text("+ " + stringResource(R.string.add_new_friend)) }
        Button(
            onClick = {
                val base = existing ?: FriendGroup(name = name)
                vm.saveGroup(
                    base.copy(name = name.trim(), simplifyDebts = simplify, archived = archived, defaultCurrency = currency, memberIds = members.toList()),
                    onDone,
                )
            },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        ) { Text(stringResource(R.string.save)) }
    }
    if (addFriend) {
        PersonDialog(null, onSave = { person -> vm.savePerson(person) { members.add(person.id) } }, onDismiss = { addFriend = false })
    }
    if (pickCurrency) ChoiceDialog(stringResource(R.string.currency), Currencies.common, { it }, { currency = it }, { pickCurrency = false })
}

@Composable
fun ExpenseDetailScreen(vm: AppViewModel, id: String, open: (NavKey) -> Unit, onBack: () -> Unit) {
    val res = LocalResources.current
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            BackTopBar(stringResource(R.string.expense), onBack) {
                TextButton(onClick = { open(EditExpense(id)) }) { Text(stringResource(R.string.edit)) }
                TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.delete), color = ExpenseColor) }
            }
        }
    ) { padding ->
        WithLedger(vm, Modifier.padding(padding)) { ledger ->
            val e = ledger.expenses.firstOrNull { it.id == id }
            if (e == null) {
                EmptyState(stringResource(R.string.not_found), stringResource(R.string.not_found_hint), Modifier.padding(padding))
                return@WithLedger
            }
            Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                Text(e.description, fontSize = TextSize.heading)
                MoneyText(e.totalMinor, e.currency, fontSize = 28, bold = true)
                Text(
                    listOfNotNull(
                        Dates.format(e.date, "dd MMM yyyy"),
                        ledger.category(e.categoryId)?.let { "${it.icon} ${it.name}" },
                        ledger.group(e.groupId)?.name,
                    ).joinToString(" · "),
                    color = Color.Gray,
                )
                Text(stringResource(R.string.split_label, splitTypeLabel(res, e.splitType)), color = Color.Gray, fontSize = TextSize.body)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.paid_by), fontWeight = FontWeight.Bold)
                e.payers.forEach { p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(
                            (ledger.person(p.personId)?.name ?: "?") + (ledger.account(p.accountId)?.let { " (" + res.getString(R.string.from_account_x, it.name) + ")" } ?: ""),
                            modifier = Modifier.weight(1f),
                        )
                        MoneyText(p.amountMinor, e.currency)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.shares), fontWeight = FontWeight.Bold)
                e.shares.forEach { s ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        val input = when {
                            s.percentBp != null -> " (${s.percentBp / 100.0}%)"
                            s.weight != null -> " (" + res.getString(R.string.n_shares, s.weight) + ")"
                            s.adjustmentMinor != null && s.adjustmentMinor != 0L -> " (+${Money.format(s.adjustmentMinor, e.currency)})"
                            else -> ""
                        }
                        Text((ledger.person(s.personId)?.name ?: "?") + input, modifier = Modifier.weight(1f))
                        MoneyText(s.amountMinor, e.currency)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.who_owes_whom), fontWeight = FontWeight.Bold)
                BalanceEngine.expenseDebts(e).forEach { d ->
                    Text(stringResource(R.string.x_owes_y_amount, ledger.person(d.debtorId)?.name.orEmpty(), ledger.person(d.creditorId)?.name.orEmpty(), Money.format(d.amountMinor, d.currency)))
                }
                if (e.notes.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.notes), fontWeight = FontWeight.Bold)
                    Text(e.notes)
                }
                val receipt = rememberReceipt(vm, e.receiptPath)
                var showReceipt by remember { mutableStateOf(false) }
                if (receipt != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.receipt), fontWeight = FontWeight.Bold)
                    Image(
                        receipt.asImageBitmap(), contentDescription = stringResource(R.string.receipt_photo),
                        modifier = Modifier.fillMaxWidth().height(200.dp).clickable { showReceipt = true },
                        contentScale = ContentScale.Fit,
                    )
                    if (showReceipt) ReceiptDialog(receipt) { showReceipt = false }
                }
                CommentsSection(vm, e.id)
                Spacer(Modifier.height(12.dp))
                Text(
                    "Added ${Dates.format(e.createdAt, "dd MMM yyyy HH:mm")} · last changed ${Dates.format(e.updatedAt, "dd MMM yyyy HH:mm")}",
                    fontSize = TextSize.caption, color = Color.Gray,
                )
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            stringResource(R.string.delete_expense_q), stringResource(R.string.delete_recalc_hint), stringResource(R.string.delete),
            onConfirm = { vm.deleteExpense(id, onBack) }, onDismiss = { confirmDelete = false },
        )
    }
}

/** Private notes on an expense, kept on this phone only. */
@Composable
private fun CommentsSection(vm: AppViewModel, expenseId: String) {
    val comments by remember(expenseId) { vm.comments(expenseId) }.collectAsStateWithLifecycle(emptyList())
    var text by remember { mutableStateOf("") }
    Spacer(Modifier.height(12.dp))
    Text(stringResource(R.string.comments), fontWeight = FontWeight.Bold)
    if (comments.isEmpty()) Text(stringResource(R.string.no_comments), color = Color.Gray, fontSize = TextSize.body)
    comments.forEach { c ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(c.text)
                Text(Dates.format(c.createdAt, "dd MMM yyyy HH:mm"), fontSize = TextSize.caption, color = Color.Gray)
            }
            TextButton(onClick = { vm.deleteComment(c.id) }) { Text(stringResource(R.string.delete), color = ExpenseColor, fontSize = TextSize.caption) }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(text, { text = it }, label = { Text(stringResource(R.string.add_comment)) }, modifier = Modifier.weight(1f))
        TextButton(enabled = text.isNotBlank(), onClick = {
            vm.addComment(expenseId, text)
            text = ""
        }) { Text(stringResource(R.string.add)) }
    }
}

/** Record a full or partial payment between two people. */
@Composable
fun SettleUpScreen(vm: AppViewModel, key: SettleUp, onBack: () -> Unit) {
    val res = LocalResources.current
    val title = when (key.loan) {
        null -> R.string.settle_up
        LoanKind.LEND -> R.string.lend_title
        LoanKind.BORROW -> R.string.borrow_title
    }
    Scaffold(topBar = { BackTopBar(stringResource(title), onBack) }) { padding ->
        WithLedger(vm, Modifier.padding(padding)) { ledger ->
            val mainCurrency by vm.mainCurrency.collectAsStateWithLifecycle()
            var from by rememberSaveable { mutableStateOf(key.fromId ?: ledger.selfId) }
            var to by rememberSaveable { mutableStateOf(key.toId) }
            var currency by rememberSaveable { mutableStateOf(key.currency ?: mainCurrency) }
            var amount by rememberSaveable { mutableStateOf(if (key.amountMinor > 0) Money.toPlain(key.amountMinor, currency) else "") }
            var accountId by rememberSaveable { mutableStateOf<String?>(null) }
            var date by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
            val loanNote = stringResource(R.string.loan_note)
            var note by rememberSaveable { mutableStateOf(if (key.loan != null) loanNote else "") }
            // Loans only: optional yearly or monthly interest and a date to repay by.
            var rate by rememberSaveable { mutableStateOf("") }
            var ratePerMonth by rememberSaveable { mutableStateOf(false) }
            var dueAt by rememberSaveable { mutableStateOf<Long?>(null) }
            var picker by remember { mutableStateOf<String?>(null) }
            // "from" or "to" while a new friend is being added from that picker.
            var newFriendFor by remember { mutableStateOf<String?>(null) }
            var error by remember { mutableStateOf<String?>(null) }
            val involvesSelf = from == ledger.selfId || to == ledger.selfId
            val candidates = ledger.group(key.groupId)?.memberIds?.mapNotNull(ledger::person) ?: ledger.people.filter { !it.archived }

            Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                ledger.group(key.groupId)?.let { Text(stringResource(R.string.in_group_x, it.name), color = Color.Gray) }
                if (key.loan != null) Text(stringResource(R.string.loan_hint), fontSize = TextSize.caption, color = Color.Gray)
                FieldRow(stringResource(R.string.paid_by), ledger.person(from)?.name ?: stringResource(R.string.choose), { picker = "from" })
                FieldRow(stringResource(R.string.paid_to), ledger.person(to)?.name ?: stringResource(R.string.choose), { picker = "to" })
                FieldRow(stringResource(R.string.currency), currency, { picker = "currency" })
                OutlinedTextField(amount, { amount = it }, label = { Text(stringResource(R.string.amount)) }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),)
                AmountInWords(amount, currency)
                if (key.amountMinor > 0) Text(stringResource(R.string.full_balance_hint, Money.format(key.amountMinor, key.currency ?: currency)), fontSize = TextSize.caption, color = Color.Gray)
                if (involvesSelf) {
                    FieldRow(
                        stringResource(if (from == ledger.selfId) R.string.from_your_account else R.string.into_your_account),
                        ledger.account(accountId)?.name ?: stringResource(R.string.not_tracked), { picker = "account" },
                    )
                }
                DateTimeRow(stringResource(R.string.date), date, { date = it }, MaterialTheme.colorScheme.primary)
                OutlinedTextField(note, { note = it }, label = { Text(stringResource(R.string.note)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                val rateBp = Loans.parseRateBp(rate, ratePerMonth)
                if (key.loan != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        OutlinedTextField(
                            rate, { rate = it }, label = { Text(stringResource(R.string.interest_rate)) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = rateBp == null,
                            modifier = Modifier.weight(1f),
                        )
                        FilterChip(!ratePerMonth, { ratePerMonth = false }, label = { Text(stringResource(R.string.per_year)) }, modifier = Modifier.padding(start = 8.dp))
                        FilterChip(ratePerMonth, { ratePerMonth = true }, label = { Text(stringResource(R.string.per_month)) }, modifier = Modifier.padding(start = 4.dp))
                    }
                    // 2 % a month is 24 % a year as simple interest; show what will be stored.
                    if (ratePerMonth && rateBp != null && rateBp > 0) {
                        Text("= ${Loans.formatRate(rateBp)} % " + stringResource(R.string.per_year), fontSize = TextSize.caption, color = Color.Gray)
                    }
                    FieldRow(stringResource(R.string.due_date), dueAt?.let { Dates.format(it, "dd MMM yyyy") } ?: stringResource(R.string.no_date), { picker = "due" })
                    if (dueAt != null) TextButton(onClick = { dueAt = null }) { Text(stringResource(R.string.no_date)) }
                }
                error?.let { Text(it, color = ExpenseColor) }
                Button(
                    onClick = {
                        val minor = Money.parse(amount, currency)
                        val target = to
                        error = when {
                            target == null -> res.getString(R.string.err_choose_receiver)
                            target == from -> res.getString(R.string.err_same_person)
                            minor == null || minor <= 0 -> res.getString(R.string.err_amount)
                            accountId != null && ledger.account(accountId)?.currency != currency -> res.getString(R.string.err_account_currency)
                            key.loan != null && rateBp == null -> res.getString(R.string.err_rate)
                            else -> null
                        }
                        if (error == null) {
                            vm.saveSettlement(
                                Settlement(
                                    id = newId(), fromPersonId = from, toPersonId = target!!, amountMinor = minor!!,
                                    currency = currency, date = date, groupId = key.groupId,
                                    accountId = if (involvesSelf) accountId else null, note = note.trim(),
                                    isLoan = key.loan != null,
                                    interestBp = if (key.loan != null) rateBp ?: 0 else 0,
                                    dueAt = if (key.loan != null) dueAt else null,
                                ),
                                onBack,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                ) { Text(stringResource(R.string.save_payment)) }
            }

            newFriendFor?.let { side ->
                PersonDialog(null, onSave = { p -> vm.savePerson(p); if (side == "from") from = p.id else to = p.id }, onDismiss = { newFriendFor = null })
            }
            when (picker) {
                "from" -> ChoiceDialog(stringResource(R.string.paid_by), candidates, { it.name }, { from = it.id }, { picker = null }, footer = { TextButton(onClick = { picker = null; newFriendFor = "from" }) { Text("+ " + stringResource(R.string.add_new_friend)) } })
                "to" -> ChoiceDialog(stringResource(R.string.paid_to), candidates, { it.name }, { to = it.id }, { picker = null }, footer = { TextButton(onClick = { picker = null; newFriendFor = "to" }) { Text("+ " + stringResource(R.string.add_new_friend)) } })
                "currency" -> ChoiceDialog(stringResource(R.string.currency), Currencies.common, { it }, { currency = it }, { picker = null })
                // Due at the end of the picked day.
                "due" -> DatePickDialog(dueAt ?: Dates.addMonths(date, 1), { dueAt = Dates.addDays(Dates.dayStart(it), 1) - 1 }, { picker = null })
                "account" -> ChoiceDialog(
                    stringResource(R.string.account), listOf<String?>(null) + ledger.accounts.filter { !it.archived && it.currency == currency }.map { it.id },
                    { ledger.account(it)?.name ?: res.getString(R.string.not_tracked) }, { accountId = it }, { picker = null },
                )
            }
        }
    }
}

fun splitTypeLabel(res: android.content.res.Resources, type: com.example.expensetracker.domain.model.SplitType): String = res.getString(
    when (type) {
        com.example.expensetracker.domain.model.SplitType.EQUAL -> R.string.split_equal
        com.example.expensetracker.domain.model.SplitType.EXACT -> R.string.split_exact
        com.example.expensetracker.domain.model.SplitType.PERCENT -> R.string.split_percent
        com.example.expensetracker.domain.model.SplitType.SHARES -> R.string.split_shares
        com.example.expensetracker.domain.model.SplitType.ADJUSTMENT -> R.string.split_adjustment
        com.example.expensetracker.domain.model.SplitType.ITEMIZED -> R.string.split_itemized
    }
)
