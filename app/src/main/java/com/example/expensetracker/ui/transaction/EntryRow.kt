package com.example.expensetracker.ui.transaction

import com.example.expensetracker.theme.TextSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import com.example.expensetracker.R
import androidx.navigation3.runtime.NavKey
import com.example.expensetracker.EditTransaction
import com.example.expensetracker.ExpenseDetail
import com.example.expensetracker.FriendDetail
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.model.Tags
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.Entry
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.ui.common.ExpenseColor
import com.example.expensetracker.ui.common.IncomeColor

/** Where tapping an entry leads. */
fun entryTarget(ledger: Ledger, entry: Entry): NavKey? = when (entry) {
    is Entry.Personal -> EditTransaction(entry.transaction.id)
    is Entry.Shared -> ExpenseDetail(entry.expense.id)
    is Entry.Payment -> {
        val other = if (entry.settlement.fromPersonId == ledger.selfId) entry.settlement.toPersonId else entry.settlement.fromPersonId
        FriendDetail(other)
    }
}

/** One history row: category | note & account | amount. */
@Composable
fun EntryRow(ledger: Ledger, entry: Entry, onClick: () -> Unit, showDate: Boolean = false) {
    val res = LocalResources.current
    val title: String
    val subtitle: String
    val middle: String
    val detail: String
    val amount: String
    val color: Color
    when (entry) {
        is Entry.Personal -> {
            val t = entry.transaction
            val sub = ledger.category(t.categoryId)
            val root = ledger.rootCategory(t.categoryId)
            title = if (t.type == TransactionType.TRANSFER) "↔ " + res.getString(R.string.transfer)
            else root?.let { "${it.icon} ${it.name}" } ?: res.getString(R.string.uncategorised)
            subtitle = if (sub != null && sub.id != root?.id) sub.name else ""
            middle = t.note.ifBlank { t.description }
            val where = if (t.type == TransactionType.TRANSFER) {
                "${ledger.account(t.accountId)?.name} → ${ledger.account(t.toAccountId)?.name}"
            } else ledger.account(t.accountId)?.name.orEmpty()
            // Money back on an expense, and its tags.
            val refunded = ledger.refunds[t.id]?.let { res.getString(R.string.refunded_x, Money.format(it, t.currency)) }
            detail = listOfNotNull(where.ifBlank { null }, refunded, Tags.display(t.tags).ifBlank { null }).joinToString(" · ")
            amount = Money.format(t.amountMinor, t.currency)
            color = when (t.type) {
                TransactionType.INCOME -> IncomeColor
                TransactionType.EXPENSE -> ExpenseColor
                TransactionType.TRANSFER -> Color.Gray
            }
        }
        is Entry.Shared -> {
            val e = entry.expense
            val root = ledger.rootCategory(e.categoryId)
            title = "👥 " + (root?.name ?: res.getString(R.string.tab_split))
            subtitle = ledger.group(e.groupId)?.name.orEmpty()
            middle = e.description
            val paid = if (entry.selfPaidMinor > 0) res.getString(R.string.you_paid, Money.format(entry.selfPaidMinor, e.currency))
            else res.getString(R.string.someone_paid, e.payers.joinToString { ledger.person(it.personId)?.name.orEmpty() })
            detail = paid + " · " + res.getString(R.string.total_amount, Money.format(e.totalMinor, e.currency))
            amount = Money.format(entry.selfShareMinor, e.currency)
            color = ExpenseColor
        }
        is Entry.Payment -> {
            val s = entry.settlement
            title = "🤝 " + res.getString(R.string.settle_up)
            subtitle = ""
            middle = res.getString(R.string.person_paid_person, ledger.person(s.fromPersonId)?.name.orEmpty(), ledger.person(s.toPersonId)?.name.orEmpty())
            detail = listOfNotNull(ledger.account(s.accountId)?.name, s.note.ifBlank { null }).joinToString(" · ")
            amount = Money.format(s.amountMinor, s.currency)
            color = Color.Gray
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(110.dp)) {
            Text(title, fontSize = TextSize.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotEmpty()) Text(subtitle, fontSize = TextSize.caption, color = Color.Gray, maxLines = 1)
            if (showDate) Text(com.example.expensetracker.ui.common.Dates.format(entry.date, "dd MMM yyyy"), fontSize = TextSize.caption, color = Color.Gray)
        }
        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            if (middle.isNotEmpty()) Text(middle, fontSize = TextSize.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotEmpty()) Text(detail, fontSize = TextSize.caption, color = Color.Gray, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text(amount, color = color, fontSize = TextSize.body)
    }
}
