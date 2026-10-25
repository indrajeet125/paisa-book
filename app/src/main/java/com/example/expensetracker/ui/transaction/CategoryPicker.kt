@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.expensetracker.ui.transaction

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.expensetracker.R
import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.theme.TextSize
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.ExpenseColor
import com.example.expensetracker.ui.common.IncomeColor

/**
 * Two-column category panel from the bottom: main categories on the left, the subcategories of
 * the highlighted one on the right. A main category without subcategories is picked at once.
 */
@Composable
fun CategoryPicker(
    vm: AppViewModel,
    ledger: Ledger,
    kind: CategoryKind,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    selectedId: String? = null,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = if (kind == CategoryKind.INCOME) IncomeColor else ExpenseColor
    val mains = ledger.categories.filter { it.kind == kind && it.parentId == null }
    // With subcategories switched off, a main category is picked straight away.
    val useSubcategories by vm.viewPrefs.subcategories.flow.collectAsStateWithLifecycle()
    val subsOf = if (useSubcategories) ledger.categories.filter { it.parentId != null }.groupBy { it.parentId } else emptyMap()
    // Start on the main category of the current choice so its subcategories are already shown.
    var highlighted by remember { mutableStateOf(ledger.rootCategory(selectedId)?.takeIf { subsOf[it.id] != null }) }
    var adding by remember { mutableStateOf<Category?>(null) } // a main = add a subcategory to it
    var addingMain by remember { mutableStateOf(false) }
    val closeLabel = stringResource(R.string.close)
    val addLabel = stringResource(R.string.new_category)

    fun pick(id: String) { onPick(id); onDismiss() }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, dragHandle = null) {
        Column(Modifier.navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.inverseSurface).padding(start = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.category), fontSize = TextSize.title, color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { addingMain = true }, modifier = Modifier.semantics { contentDescription = addLabel }) {
                    Text("✏️", fontSize = TextSize.title)
                }
                TextButton(onClick = onDismiss, modifier = Modifier.semantics { contentDescription = closeLabel }) {
                    Text("✕", fontSize = TextSize.title, color = MaterialTheme.colorScheme.inverseOnSurface)
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(max = 420.dp).height(420.dp)) {
                LazyColumn(Modifier.weight(1f).fillMaxHeight()) {
                    items(mains, key = { it.id }) { main ->
                        val hasSubs = subsOf[main.id] != null
                        val isOn = highlighted?.id == main.id
                        PickerCell(
                            label = "${main.icon} ${main.name}",
                            arrow = hasSubs,
                            highlighted = isOn,
                            accent = accent,
                            onClick = { if (hasSubs) highlighted = main else pick(main.id) },
                        )
                    }
                    item { PickerCell("+ " + stringResource(R.string.new_category), arrow = false, highlighted = false, accent = accent, muted = true) { addingMain = true } }
                }
                VerticalDivider()
                LazyColumn(Modifier.weight(1f).fillMaxHeight()) {
                    val main = highlighted
                    if (main != null) {
                        // The main category itself, for entries that need no subcategory.
                        item(key = "self") {
                            PickerCell(stringResource(R.string.no_subcategory, main.name), arrow = false, highlighted = selectedId == main.id, accent = accent) { pick(main.id) }
                        }
                        items(subsOf[main.id].orEmpty(), key = { it.id }) { sub ->
                            PickerCell(sub.name, arrow = false, highlighted = selectedId == sub.id, accent = accent) { pick(sub.id) }
                        }
                        item { PickerCell("+ " + stringResource(R.string.new_subcategory), arrow = false, highlighted = false, accent = accent, muted = true) { adding = main } }
                    }
                }
            }
        }
    }

    if (addingMain || adding != null) {
        val parent = adding
        var newName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addingMain = false; adding = null },
            title = { Text(if (parent == null) stringResource(R.string.new_category) else stringResource(R.string.new_subcategory_of, parent.name)) },
            text = { OutlinedTextField(newName, { newName = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true) },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        val category = Category(name = newName.trim(), kind = kind, parentId = parent?.id, icon = parent?.icon ?: "🏷️")
                        vm.saveCategory(category) { pick(category.id) }
                    },
                ) { Text(stringResource(R.string.add)) }
            },
            dismissButton = { TextButton(onClick = { addingMain = false; adding = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** One cell of the picker grid: name, optional "›", tinted when highlighted. */
@Composable
private fun PickerCell(label: String, arrow: Boolean, highlighted: Boolean, accent: Color, muted: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth()
            .background(if (highlighted) accent.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label, fontSize = TextSize.item, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = when {
                    highlighted -> accent
                    muted -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.weight(1f),
            )
            if (arrow) Text("›", fontSize = TextSize.title, color = Color.Gray, modifier = Modifier.width(16.dp))
        }
        HorizontalDivider(Modifier.align(Alignment.BottomCenter))
    }
}
