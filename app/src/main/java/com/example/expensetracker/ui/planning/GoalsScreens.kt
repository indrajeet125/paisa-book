package com.example.expensetracker.ui.planning

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.example.expensetracker.GoalDetail
import com.example.expensetracker.R
import com.example.expensetracker.domain.model.GoalContribution
import com.example.expensetracker.domain.model.SavingsGoal
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.GoalProgress
import com.example.expensetracker.domain.report.Goals
import com.example.expensetracker.domain.report.Insights
import com.example.expensetracker.theme.TextSize
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.BackTopBar
import com.example.expensetracker.ui.common.ConfirmDialog
import com.example.expensetracker.ui.common.DatePickDialog
import com.example.expensetracker.ui.common.Dates
import com.example.expensetracker.ui.common.EmptyState
import com.example.expensetracker.ui.common.ExpenseColor
import com.example.expensetracker.ui.common.FieldRow
import com.example.expensetracker.ui.common.IncomeColor

/** Amber for "behind plan": a warning, not an error. */
private val BehindColor = Color(0xFFE08A00)

private fun GoalProgress.color() = when {
    reached -> IncomeColor
    overdue -> ExpenseColor
    behindPlan -> BehindColor
    else -> IncomeColor
}

/** "62 %" of the target, rounded half-up from exact integers. */
private fun percentOf(saved: Long, target: Long): String = "${((Insights.ratioBp(saved, target) ?: 0) + 50) / 100} %"

/** All savings goals with their progress; tap one for its details. */
@Composable
fun GoalsScreen(vm: AppViewModel, open: (NavKey) -> Unit, onBack: () -> Unit) {
    val goals by vm.goals.collectAsStateWithLifecycle()
    val contributions by vm.contributions.collectAsStateWithLifecycle()
    val currency by vm.mainCurrency.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    val now = remember { System.currentTimeMillis() }
    val progress = remember(goals, contributions) { Goals.progress(goals, contributions, now) }

    Scaffold(
        topBar = { BackTopBar(stringResource(R.string.savings_goals), onBack) },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = { adding = true }) { Text("+ " + stringResource(R.string.new_goal)) } },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            if (progress.isEmpty()) item { EmptyState(stringResource(R.string.no_goals), stringResource(R.string.no_goals_hint)) }
            items(progress, key = { it.goal.id }) { p -> GoalRow(p) { open(GoalDetail(p.goal.id)) } }
            item { Spacer(Modifier.height(88.dp)) }
        }
    }
    if (adding) GoalDialog(null, currency, onSave = { vm.saveGoal(it) }, onDismiss = { adding = false })
}

@Composable
private fun GoalRow(p: GoalProgress, onClick: () -> Unit) {
    val cur = p.goal.currency
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${p.goal.icon} ${p.goal.name}", fontSize = TextSize.item, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(percentOf(p.savedMinor, p.goal.targetMinor), fontSize = TextSize.body, color = p.color())
        }
        GoalBar(p, Modifier.padding(vertical = 6.dp))
        Text(
            stringResource(R.string.amount_of_amount, Money.format(p.savedMinor, cur), Money.format(p.goal.targetMinor, cur)),
            fontSize = TextSize.caption, color = Color.Gray,
        )
        Text(statusLine(p), fontSize = TextSize.caption, color = if (p.overdue || p.behindPlan) p.color() else Color.Gray)
    }
    HorizontalDivider()
}

@Composable
private fun statusLine(p: GoalProgress): String {
    val cur = p.goal.currency
    return when {
        p.reached -> stringResource(R.string.goal_reached)
        p.overdue -> stringResource(R.string.goal_overdue, Money.format(p.remainingMinor, cur))
        p.perMonthMinor != null && p.goal.deadline != null ->
            stringResource(R.string.goal_per_month, Money.format(p.perMonthMinor!!, cur), Dates.format(p.goal.deadline, "MMM yyyy"))
        else -> stringResource(R.string.goal_left, Money.format(p.remainingMinor, cur))
    }
}

/** Progress bar with a thin mark where a steady plan would be by now. */
@Composable
private fun GoalBar(p: GoalProgress, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().height(10.dp)) {
        LinearProgressIndicator(
            progress = { p.fraction },
            modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
            color = p.color(),
        )
        val plan = p.plannedMinor
        if (plan != null && !p.reached && p.goal.targetMinor > 0) {
            val at = (plan.toDouble() / p.goal.targetMinor).coerceIn(0.0, 1.0)
            Box(
                Modifier.offset(x = maxWidth * at.toFloat() - 1.dp).width(2.dp).fillMaxHeight()
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)),
            )
        }
    }
}

/** One goal: progress, what to save per month, pace, add / take out money and its history. */
@Composable
fun GoalDetailScreen(vm: AppViewModel, id: String, onBack: () -> Unit) {
    val goals by vm.goals.collectAsStateWithLifecycle()
    val contributions by vm.contributions.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf<Boolean?>(null) } // true = take out
    var deletingEntry by remember { mutableStateOf<GoalContribution?>(null) }
    val now = remember { System.currentTimeMillis() }
    val goal = goals.firstOrNull { it.id == id }
    val p = remember(goal, contributions) { goal?.let { Goals.progress(listOf(it), contributions, now).single() } }
    val history = remember(contributions, id) { contributions.filter { it.goalId == id }.sortedByDescending { it.date } }

    Scaffold(
        topBar = {
            BackTopBar(goal?.let { "${it.icon} ${it.name}" }.orEmpty(), onBack) {
                if (goal != null) {
                    TextButton(onClick = { editing = true }) { Text(stringResource(R.string.edit)) }
                    TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.delete), color = ExpenseColor) }
                }
            }
        },
    ) { padding ->
        if (goal == null || p == null) {
            EmptyState(stringResource(R.string.not_found), stringResource(R.string.not_found_hint), Modifier.padding(padding))
            return@Scaffold
        }
        val cur = goal.currency
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            item {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(Money.format(p.savedMinor, cur), fontSize = TextSize.display, color = p.color(), fontWeight = FontWeight.Medium)
                    Text(
                        stringResource(R.string.amount_of_amount, Money.format(p.savedMinor, cur), Money.format(goal.targetMinor, cur)) +
                            " · " + percentOf(p.savedMinor, goal.targetMinor),
                        fontSize = TextSize.body, color = Color.Gray,
                    )
                    GoalBar(p, Modifier.padding(vertical = 10.dp))
                    Text(statusLine(p), fontSize = TextSize.body)
                    if (!p.reached) {
                        p.plannedMinor?.let { plan ->
                            Text(
                                if (p.behindPlan) stringResource(R.string.goal_behind_plan, Money.format(plan, cur)) else stringResource(R.string.goal_on_track),
                                fontSize = TextSize.body, color = if (p.behindPlan) BehindColor else IncomeColor,
                            )
                        }
                        val avg = p.averagePerMonthMinor
                        val months = p.monthsAtCurrentPace
                        if (avg != null && avg > 0 && months != null) {
                            Text(stringResource(R.string.goal_pace, Money.format(avg, cur), months), fontSize = TextSize.body, color = Color.Gray)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { moving = false }, modifier = Modifier.weight(1f)) { Text("+ " + stringResource(R.string.add_money)) }
                        OutlinedButton(onClick = { moving = true }, enabled = p.savedMinor > 0, modifier = Modifier.weight(1f)) {
                            Text("− " + stringResource(R.string.withdraw))
                        }
                    }
                }
                HorizontalDivider()
                Text(
                    stringResource(R.string.goal_history), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                )
            }
            if (history.isEmpty()) item { Text(stringResource(R.string.no_contributions), color = Color.Gray, modifier = Modifier.padding(16.dp)) }
            items(history, key = { it.id }) { c ->
                Row(
                    Modifier.fillMaxWidth().clickable { deletingEntry = c }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(c.note.ifBlank { stringResource(if (c.amountMinor >= 0) R.string.add_money else R.string.withdraw) }, fontSize = TextSize.item)
                        Text(Dates.format(c.date, "dd MMM yyyy, HH:mm"), fontSize = TextSize.caption, color = Color.Gray)
                    }
                    Text(
                        (if (c.amountMinor >= 0) "+" else "") + Money.format(c.amountMinor, cur),
                        color = if (c.amountMinor >= 0) IncomeColor else ExpenseColor, fontSize = TextSize.item,
                    )
                }
                HorizontalDivider()
            }
        }
    }

    if (goal != null && editing) GoalDialog(goal, goal.currency, onSave = { vm.saveGoal(it) }, onDismiss = { editing = false })
    if (goal != null && confirmDelete) {
        ConfirmDialog(
            stringResource(R.string.delete_goal_q), stringResource(R.string.delete_goal_hint), stringResource(R.string.delete),
            onConfirm = { vm.deleteGoal(goal.id, onBack) }, onDismiss = { confirmDelete = false },
        )
    }
    val takeOut = moving
    if (goal != null && p != null && takeOut != null) {
        ContributionDialog(
            title = stringResource(if (takeOut) R.string.withdraw else R.string.add_money),
            currency = goal.currency,
            maxMinor = if (takeOut) p.savedMinor else null,
            onSave = { amount, note, date ->
                vm.addContribution(GoalContribution(goalId = goal.id, amountMinor = if (takeOut) -amount else amount, date = date, note = note))
            },
            onDismiss = { moving = null },
        )
    }
    deletingEntry?.let { c ->
        ConfirmDialog(
            stringResource(R.string.delete_contribution_q), Money.format(c.amountMinor, goal?.currency ?: ""), stringResource(R.string.delete),
            onConfirm = { vm.deleteContribution(c.id) }, onDismiss = { deletingEntry = null },
        )
    }
}

/** Add or edit a goal: name, icon, target and an optional target date. */
@Composable
private fun GoalDialog(existing: SavingsGoal?, currency: String, onSave: (SavingsGoal) -> Unit, onDismiss: () -> Unit) {
    val res = LocalResources.current
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var icon by remember { mutableStateOf(existing?.icon ?: "🎯") }
    var target by remember { mutableStateOf(existing?.let { Money.toPlain(it.targetMinor, it.currency) }.orEmpty()) }
    var deadline by remember { mutableStateOf(existing?.deadline) }
    var pickDate by remember { mutableStateOf(false) }
    val cur = existing?.currency ?: currency
    val targetMinor = parseAmount(target, cur)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.new_goal else R.string.edit_goal)) },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true)
                OutlinedTextField(
                    icon, { icon = it.take(4) }, label = { Text(stringResource(R.string.icon_emoji)) }, singleLine = true,
                    modifier = Modifier.padding(top = 8.dp),
                )
                OutlinedTextField(
                    target, { target = it }, label = { Text(stringResource(R.string.goal_target, cur)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.padding(top = 8.dp),
                    isError = target.isNotBlank() && (targetMinor == null || targetMinor <= 0),
                )
                FieldRow(stringResource(R.string.goal_deadline), deadline?.let { Dates.format(it, "dd MMM yyyy") } ?: res.getString(R.string.no_date), { pickDate = true })
                if (deadline != null) TextButton(onClick = { deadline = null }) { Text(stringResource(R.string.no_date)) }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && targetMinor != null && targetMinor > 0, onClick = {
                val base = existing ?: SavingsGoal(name = name, targetMinor = targetMinor!!, currency = cur)
                onSave(base.copy(name = name.trim(), icon = icon.ifBlank { "🎯" }, targetMinor = targetMinor!!, deadline = deadline))
                onDismiss()
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    if (pickDate) {
        // The goal is due at the end of the picked day.
        DatePickDialog(deadline ?: Dates.addMonths(System.currentTimeMillis(), 6), { picked ->
            deadline = Dates.addDays(Dates.dayStart(picked), 1) - 1
        }, { pickDate = false })
    }
}

/** Amount, note and date for money added to or taken out of a goal; [maxMinor] caps a withdrawal. */
@Composable
private fun ContributionDialog(title: String, currency: String, maxMinor: Long?, onSave: (Long, String, Long) -> Unit, onDismiss: () -> Unit) {
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var pickDate by remember { mutableStateOf(false) }
    val minor = parseAmount(amount, currency)
    val tooMuch = maxMinor != null && minor != null && minor > maxMinor

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    amount, { amount = it }, label = { Text(stringResource(R.string.amount) + " ($currency)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = tooMuch,
                    supportingText = if (tooMuch) ({ Text(stringResource(R.string.err_withdraw_too_much, Money.format(maxMinor!!, currency))) }) else null,
                )
                OutlinedTextField(note, { note = it }, label = { Text(stringResource(R.string.note)) }, singleLine = true, modifier = Modifier.padding(top = 8.dp))
                FieldRow(stringResource(R.string.date), Dates.format(date, "dd MMM yyyy"), { pickDate = true })
            }
        },
        confirmButton = {
            TextButton(enabled = minor != null && minor > 0 && !tooMuch, onClick = { onSave(minor!!, note.trim(), date); onDismiss() }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    if (pickDate) DatePickDialog(date, { date = it }, { pickDate = false })
}
