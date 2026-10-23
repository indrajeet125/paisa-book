package com.example.expensetracker.ui.settings

import com.example.expensetracker.theme.TextSize
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.expensetracker.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.BudgetGroup
import com.example.expensetracker.ui.common.ChoiceDialog
import com.example.expensetracker.ui.common.FieldRow
import com.example.expensetracker.ui.planning.budgetGroupLabel
import androidx.compose.ui.platform.LocalResources
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.AUTO_COLOR
import com.example.expensetracker.ui.common.BackTopBar
import com.example.expensetracker.ui.common.ConfirmDialog
import com.example.expensetracker.ui.common.ExpenseColor
import com.example.expensetracker.ui.common.WithLedger
import com.example.expensetracker.ui.common.rememberCategoryColors
import com.example.expensetracker.ui.components.ChartColors
import com.example.expensetracker.ui.components.ColorDot

/** What the edit dialog is doing: editing [category], or adding under [parent] (null = main). */
private sealed interface CategoryEdit {
    data class Existing(val category: Category) : CategoryEdit
    data class New(val kind: CategoryKind, val parent: Category?) : CategoryEdit
}

/** List, add, edit (name, icon, colour) and delete categories and subcategories. */
@Composable
fun CategoriesScreen(vm: AppViewModel, onBack: () -> Unit) {
    var kind by rememberSaveable { mutableStateOf(CategoryKind.EXPENSE) }
    var editing by remember { mutableStateOf<CategoryEdit?>(null) }
    val duplicates by vm.duplicateCategories.collectAsStateWithLifecycle()
    var confirmCombine by remember { mutableStateOf(false) }
    if (confirmCombine) {
        AlertDialog(
            onDismissRequest = { confirmCombine = false },
            title = { Text(stringResource(R.string.combine_categories_q)) },
            text = { Text(stringResource(R.string.combine_categories_hint)) },
            confirmButton = { TextButton(onClick = { vm.combineDuplicateCategories(); confirmCombine = false }) { Text(stringResource(R.string.combine)) } },
            dismissButton = { TextButton(onClick = { confirmCombine = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    Scaffold(topBar = { BackTopBar(stringResource(R.string.categories), onBack) }) { padding ->
        WithLedger(vm, Modifier.padding(padding)) { ledger ->
            val colorOf = rememberCategoryColors(ledger)
            val mains = ledger.categories.filter { it.kind == kind && it.parentId == null }
            Column(Modifier.padding(padding).fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    listOf(CategoryKind.EXPENSE to R.string.expense, CategoryKind.INCOME to R.string.income).forEach { (k, label) ->
                        FilterChip(kind == k, { kind = k }, label = { Text(stringResource(label)) }, modifier = Modifier.padding(end = 8.dp))
                    }
                }
                Text(
                    stringResource(R.string.categories_hint), fontSize = TextSize.caption, color = Color.Gray,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                // Same-named categories (usually from importing another phone's backup) can be combined.
                if (duplicates > 0) {
                    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.duplicate_categories, duplicates), fontSize = TextSize.body, modifier = Modifier.weight(1f))
                            TextButton(onClick = { confirmCombine = true }) { Text(stringResource(R.string.combine)) }
                        }
                    }
                }
                LazyColumn(Modifier.weight(1f)) {
                    mains.forEach { main ->
                        item(key = main.id) {
                            Row(
                                Modifier.fillMaxWidth().clickable { editing = CategoryEdit.Existing(main) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ColorDot(colorOf(main), size = 16)
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    Text("${main.icon} ${main.name}", fontSize = TextSize.item)
                                    main.budgetGroup?.let { Text(stringResource(budgetGroupLabel(it)), fontSize = TextSize.caption, color = Color.Gray) }
                                }
                                TextButton(onClick = { editing = CategoryEdit.New(kind, main) }) {
                                    Text("+ " + stringResource(R.string.new_subcategory), fontSize = TextSize.caption)
                                }
                            }
                        }
                        items(ledger.categories.filter { it.parentId == main.id }, key = { it.id }) { sub ->
                            Row(
                                Modifier.fillMaxWidth().clickable { editing = CategoryEdit.Existing(sub) }
                                    .padding(start = 52.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                            ) {
                                Text(sub.name, fontSize = TextSize.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        item(key = "div-${main.id}") { HorizontalDivider() }
                    }
                }
                Button(
                    onClick = { editing = CategoryEdit.New(kind, null) },
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) { Text("+ " + stringResource(R.string.new_category)) }
            }
            editing?.let { edit -> CategoryDialog(vm, ledger, edit, colorOf) { editing = null } }
        }
    }
}

@Composable
private fun CategoryDialog(
    vm: AppViewModel,
    ledger: Ledger,
    edit: CategoryEdit,
    colorOf: (Category) -> Color,
    onDismiss: () -> Unit,
) {
    val existing = (edit as? CategoryEdit.Existing)?.category
    val parent = when (edit) {
        is CategoryEdit.Existing -> edit.category.parentId?.let(ledger::category)
        is CategoryEdit.New -> edit.parent
    }
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var icon by remember { mutableStateOf(existing?.icon ?: parent?.icon ?: "🏷️") }
    var color by remember { mutableIntStateOf(existing?.color ?: AUTO_COLOR) }
    var budgetGroup by remember { mutableStateOf(existing?.budgetGroup) }
    var pickGroup by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    // Subcategories share their main category's colour and budget group, so only main categories get the pickers.
    val isMain = parent == null
    val kind = existing?.kind ?: (edit as CategoryEdit.New).kind

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    existing != null -> stringResource(R.string.edit_x, existing.name)
                    parent != null -> stringResource(R.string.new_subcategory_of, parent.name)
                    else -> stringResource(R.string.new_category)
                }
            )
        },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true)
                OutlinedTextField(
                    icon, { icon = it.take(4) }, label = { Text(stringResource(R.string.icon_emoji)) }, singleLine = true,
                    modifier = Modifier.padding(top = 8.dp),
                )
                if (isMain) {
                    Text(stringResource(R.string.colour), fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                    ColorPicker(
                        selected = color,
                        automaticPreview = existing?.let { colorOf(it.copy(color = AUTO_COLOR)) } ?: ChartColors.neutral(),
                        onPick = { color = it },
                    )
                    if (kind == CategoryKind.EXPENSE) {
                        FieldRow(stringResource(R.string.budget_group), stringResource(budgetGroupLabel(budgetGroup)), { pickGroup = true })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                if (existing != null) {
                    vm.updateCategory(existing.id, existing.name, name, icon, color, if (isMain) budgetGroup else existing.budgetGroup, onDismiss)
                } else {
                    val siblings = ledger.categories.count { it.kind == kind && it.parentId == parent?.id }
                    vm.saveCategory(
                        Category(
                            name = name.trim(), kind = kind, parentId = parent?.id, icon = icon.ifBlank { "🏷️" }, color = color, sortOrder = siblings,
                            budgetGroup = if (isMain && kind == CategoryKind.EXPENSE) budgetGroup else null,
                        ),
                        onDismiss,
                    )
                }
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            Row {
                if (existing != null) {
                    TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.delete), color = ExpenseColor) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
    if (pickGroup) {
        val res = LocalResources.current
        ChoiceDialog(
            stringResource(R.string.budget_group), BudgetGroup.entries + listOf<BudgetGroup?>(null), { res.getString(budgetGroupLabel(it)) },
            { budgetGroup = it }, { pickGroup = false },
            footer = { Text(stringResource(R.string.budget_group_hint), fontSize = TextSize.caption, color = Color.Gray, modifier = Modifier.padding(top = 8.dp)) },
        )
    }
    if (confirmDelete && existing != null) {
        ConfirmDialog(
            stringResource(R.string.delete_category_q), stringResource(R.string.delete_category_hint), stringResource(R.string.delete),
            onConfirm = { vm.deleteCategory(existing.id, onDismiss) }, onDismiss = { confirmDelete = false },
        )
    }
}

/** "Automatic" plus a grid of swatches; the chosen one gets a ring. */
@Composable
private fun ColorPicker(selected: Int, automaticPreview: Color, onPick: (Int) -> Unit) {
    val ring = MaterialTheme.colorScheme.onSurface
    val autoLabel = stringResource(R.string.colour_automatic)
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { onPick(AUTO_COLOR) }
                .semantics { this.selected = selected == AUTO_COLOR }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Swatch(automaticPreview, selected == AUTO_COLOR, ring)
            Text(autoLabel, modifier = Modifier.padding(start = 8.dp))
        }
        ChartColors.swatches.chunked(7).forEach { row ->
            Row(Modifier.padding(top = 6.dp)) {
                row.forEach { argb ->
                    val label = stringResource(R.string.colour_n, ChartColors.swatches.indexOf(argb) + 1)
                    Box(
                        Modifier.padding(end = 6.dp)
                            .clickable(role = Role.RadioButton) { onPick(argb) }
                            .semantics { contentDescription = label; this.selected = selected == argb },
                    ) { Swatch(Color(argb), selected == argb, ring) }
                }
            }
        }
    }
}

@Composable
private fun Swatch(color: Color, isSelected: Boolean, ring: Color) {
    Box(
        Modifier.size(30.dp)
            .then(if (isSelected) Modifier.border(2.dp, ring, CircleShape) else Modifier)
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) { ColorDot(color, size = 22) }
}
