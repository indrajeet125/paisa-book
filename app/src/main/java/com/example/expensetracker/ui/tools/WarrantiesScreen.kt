package com.example.expensetracker.ui.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.example.expensetracker.EditTransaction
import com.example.expensetracker.R
import com.example.expensetracker.domain.model.LoyaltyCard
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.Warranties
import com.example.expensetracker.theme.TextSize
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.BackTopBar
import com.example.expensetracker.ui.common.Dates
import com.example.expensetracker.ui.common.ExpenseColor
import com.example.expensetracker.ui.common.IncomeColor
import com.example.expensetracker.ui.common.WithLedger

/**
 * Purchases still under warranty (set "Warranty until" on an expense) and loyalty cards to show
 * at the counter. Both stay on the phone; cards are part of backups.
 */
@Composable
fun WarrantiesScreen(vm: AppViewModel, open: (NavKey) -> Unit, onBack: () -> Unit) {
    val cards by vm.loyaltyCards.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<LoyaltyCard?>(null) }
    var showing by remember { mutableStateOf<LoyaltyCard?>(null) }
    Scaffold(topBar = { BackTopBar(stringResource(R.string.warranties_cards), onBack) }) { padding ->
        WithLedger(vm, Modifier.padding(padding)) { ledger ->
            val now = System.currentTimeMillis()
            val warranties = remember(ledger) { Warranties.all(ledger.transactions, now) }
            LazyColumn(Modifier.fillMaxSize()) {
                item { Title(stringResource(R.string.warranties)) }
                if (warranties.isEmpty()) item { Hint(stringResource(R.string.warranties_empty)) }
                items(warranties, key = { it.id }) { t ->
                    val left = Warranties.daysLeft(t, now)
                    Row(
                        Modifier.fillMaxWidth().clickable { open(EditTransaction(t.id)) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(t.note.ifBlank { t.description.ifBlank { ledger.category(t.categoryId)?.name.orEmpty() } })
                            Text(
                                Dates.format(t.date, "dd MMM yyyy") + " · " + Money.format(t.amountMinor, t.currency),
                                fontSize = TextSize.caption, color = Color.Gray,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                if (left == null) stringResource(R.string.warranty_ended) else stringResource(R.string.warranty_days_left, left),
                                color = when {
                                    left == null -> Color.Gray
                                    left <= Warranties.SOON_DAYS -> ExpenseColor
                                    else -> IncomeColor
                                },
                                fontSize = TextSize.body,
                            )
                            Text(Dates.format(t.warrantyUntil!!, "dd MMM yyyy"), fontSize = TextSize.caption, color = Color.Gray)
                        }
                    }
                    HorizontalDivider()
                }
                item { Title(stringResource(R.string.loyalty_cards)) }
                if (cards.isEmpty()) item { Hint(stringResource(R.string.loyalty_cards_empty)) }
                items(cards, key = { it.id }) { card ->
                    Row(
                        Modifier.fillMaxWidth().clickable { showing = card }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(card.store, fontWeight = FontWeight.Medium)
                            Text(card.number, fontSize = TextSize.caption, color = Color.Gray, fontFamily = FontFamily.Monospace)
                        }
                        TextButton(onClick = { editing = card }) { Text(stringResource(R.string.edit)) }
                    }
                    HorizontalDivider()
                }
                item {
                    TextButton(onClick = { editing = LoyaltyCard(store = "", number = "") }, modifier = Modifier.padding(8.dp)) {
                        Text("+ " + stringResource(R.string.add_loyalty_card))
                    }
                }
            }
        }
    }
    // Big, high-contrast number to read out or let the shop type in.
    showing?.let { card ->
        AlertDialog(
            onDismissRequest = { showing = null },
            title = { Text(card.store) },
            text = {
                Column {
                    Text(card.number, fontSize = 28.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    if (card.note.isNotBlank()) Text(card.note, color = Color.Gray, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = { TextButton(onClick = { showing = null }) { Text(stringResource(R.string.close)) } },
        )
    }
    editing?.let { card ->
        var store by remember(card.id) { mutableStateOf(card.store) }
        var number by remember(card.id) { mutableStateOf(card.number) }
        var note by remember(card.id) { mutableStateOf(card.note) }
        val isNew = cards.none { it.id == card.id }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(stringResource(R.string.loyalty_card)) },
            text = {
                Column {
                    OutlinedTextField(store, { store = it }, label = { Text(stringResource(R.string.card_store)) }, singleLine = true)
                    OutlinedTextField(number, { number = it }, label = { Text(stringResource(R.string.card_number)) }, singleLine = true)
                    OutlinedTextField(note, { note = it }, label = { Text(stringResource(R.string.note)) }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(enabled = store.isNotBlank() && number.isNotBlank(), onClick = {
                    vm.saveLoyaltyCard(card.copy(store = store, number = number, note = note.trim()))
                    editing = null
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                Row {
                    if (!isNew) TextButton(onClick = { vm.deleteLoyaltyCard(card.id); editing = null }) { Text(stringResource(R.string.delete), color = ExpenseColor) }
                    TextButton(onClick = { editing = null }) { Text(stringResource(R.string.cancel)) }
                }
            },
        )
    }
}

@Composable
private fun Title(text: String) {
    Text(text, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
}

@Composable
private fun Hint(text: String) {
    Text(text, fontSize = TextSize.caption, color = Color.Gray, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
}
