@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.expensetracker.ui.common

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.expensetracker.R
import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.money.AmountExpression
import com.example.expensetracker.domain.money.AmountWords
import com.example.expensetracker.domain.money.Money
import androidx.compose.ui.platform.LocalResources
import com.example.expensetracker.theme.TextSize

// Compact entry form: grey label on the left, value on the right, a thin
// underline that turns the accent colour on the active row, and panels that slide up from the
// bottom (number pad, accounts, categories) under a dark header bar.

private val LabelWidth = 96.dp

/** One form row. Tapping it calls [onClick]; [active] draws the accent underline. */
@Composable
fun FormRow(
    label: String,
    accent: Color,
    active: Boolean = false,
    onClick: (() -> Unit)? = null,
    /** Space kept free at the end of the underline, e.g. for the transfer swap icon. */
    underlineEndGap: Dp = 0.dp,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = TextSize.body, color = Color.Gray, modifier = Modifier.width(LabelWidth))
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, content = content)
            HorizontalDivider(
                Modifier.padding(end = underlineEndGap),
                thickness = if (active) 2.dp else 1.dp,
                color = if (active) accent else MaterialTheme.colorScheme.outlineVariant,
            )
        }
    }
}

/** The value text of a [FormRow]; shows nothing (just the underline) until a value is chosen. */
@Composable
fun RowScope.FormValue(value: String?, modifier: Modifier = Modifier) {
    Text(
        value.orEmpty(), fontSize = TextSize.item, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.weight(1f),
    )
}

/** A [FormRow] whose value is typed with the phone keyboard (note, description, …). */
@Composable
fun FormTextRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    accent: Color,
    singleLine: Boolean = true,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    onFocused: () -> Unit = {},
    trailing: @Composable (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    FormRow(label, accent, active = focused) {
        BasicTextField(
            value, onValueChange,
            singleLine = singleLine,
            keyboardOptions = keyboard,
            textStyle = TextStyle(fontSize = TextSize.item, color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(accent),
            modifier = Modifier.weight(1f).padding(vertical = 12.dp).onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            },
        )
        trailing?.invoke()
    }
}

/** "23/10/2026 (Fri)   4:47 pm": tap the date to change the day, the time to change the time.
 * The time is left out when [showTime] is off (More → Entries & views). */
@Composable
fun DateTimeRow(label: String, millis: Long, onChange: (Long) -> Unit, accent: Color, onOpen: () -> Unit = {}, showTime: Boolean = true) {
    var picking by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val timePattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
    FormRow(label, accent) {
        Text(
            Dates.format(millis, "dd/MM/yyyy (EEE)"), fontSize = TextSize.item,
            modifier = Modifier.clickable(role = Role.Button) { onOpen(); picking = "date" }.padding(vertical = 12.dp),
        )
        if (showTime) Text(
            Dates.format(millis, timePattern), fontSize = TextSize.item,
            modifier = Modifier.padding(start = 20.dp).clickable(role = Role.Button) { onOpen(); picking = "time" }.padding(vertical = 12.dp),
        )
    }
    when (picking) {
        "date" -> DatePickDialog(millis, onChange) { picking = null }
        "time" -> TimePickDialog(millis, onChange) { picking = null }
    }
}

/** Clock dial to change the time of day of [initialMillis]; the date stays the same. */
@Composable
fun TimePickDialog(initialMillis: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(
        initialHour = Dates.hourOfDay(initialMillis),
        initialMinute = Dates.minute(initialMillis),
        is24Hour = DateFormat.is24HourFormat(LocalContext.current),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state) },
        confirmButton = {
            TextButton(onClick = { onPick(Dates.withTime(initialMillis, state.hour, state.minute)); onDismiss() }) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Dark header bar of a bottom panel: title, optional actions, close (✕). */
@Composable
fun PanelHeader(title: String, onClose: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    val closeLabel = stringResource(R.string.close)
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.inverseSurface).padding(start = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontSize = TextSize.title, color = MaterialTheme.colorScheme.inverseOnSurface, modifier = Modifier.weight(1f))
        actions()
        TextButton(onClick = onClose, modifier = Modifier.semantics { contentDescription = closeLabel }) {
            Text("✕", fontSize = TextSize.title, color = MaterialTheme.colorScheme.inverseOnSurface)
        }
    }
}

/**
 * Number pad in phone order (1 2 3 on top). 🖩 opens a calculator whose result is put into the
 * amount with "Use".
 *
 *     1   2   3   ⌫
 *     4   5   6   C
 *     7   8   9   🖩
 *     00  0   .   Done
 */
@Composable
fun AmountPad(
    title: String,
    accent: Color,
    amount: String,
    decimals: Int,
    onAmountChange: (String) -> Unit,
    onDone: () -> Unit,
    onClose: () -> Unit,
) {
    var calculator by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
        if (calculator) {
            CalculatorPanel(accent, start = amount, decimals = decimals, onUse = { onAmountChange(it); calculator = false }, onClose = { calculator = false })
        } else {
            PanelHeader(title, onClose)
            KeyGrid(
                rows = listOf(
                    listOf("1", "2", "3", "⌫"),
                    listOf("4", "5", "6", "C"),
                    listOf("7", "8", "9", "🖩"),
                    listOf("00", "0", ".", "DONE"),
                ),
                accent = accent,
                label = { if (it == "DONE") stringResource(R.string.done) else it },
                special = { it == "🖩" || it == "DONE" },
            ) { key ->
                when (key) {
                    "DONE" -> onDone()
                    "🖩" -> calculator = true
                    else -> onAmountChange(applyPadKey(amount, key, decimals))
                }
            }
        }
    }
}

/** Calculator that starts from the current amount; "Use" puts the result into the amount. */
@Composable
internal fun CalculatorPanel(
    accent: Color, start: String, decimals: Int, onUse: (String) -> Unit, onClose: () -> Unit,
    // Label of the result key, with the result in it; "Use %1$s" inside the entry pad.
    useLabel: Int = R.string.use_result,
) {
    var expression by remember { mutableStateOf(start) }
    val result = AmountExpression.evaluate(expression, decimals)
    PanelHeader(stringResource(R.string.calculator), onClose)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalAlignment = Alignment.End) {
        Text(expression, fontSize = TextSize.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (result != null && AmountExpression.hasOperator(expression)) "= $result" else " ", fontSize = TextSize.body, color = Color.Gray)
    }
    KeyGrid(
        rows = listOf(
            listOf("1", "2", "3", "÷"),
            listOf("4", "5", "6", "×"),
            listOf("7", "8", "9", "−"),
            listOf(".", "0", "⌫", "+"),
            listOf("C", "USE"),
        ),
        accent = accent,
        label = { if (it == "USE") stringResource(useLabel, result ?: "—") else it },
        special = { it in AmountExpression.OPERATORS || it == "USE" },
    ) { key ->
        when (key) {
            "USE" -> result?.let(onUse)
            else -> expression = applyPadKey(expression, key, decimals)
        }
    }
}

/** Equal-width key rows with thin grid lines; "special" keys use the accent colour. */
@Composable
private fun KeyGrid(
    rows: List<List<String>>,
    accent: Color,
    label: @Composable (String) -> String,
    special: (String) -> Boolean,
    onKey: (String) -> Unit,
) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    rows.forEach { row ->
        Row(Modifier.fillMaxWidth().height(56.dp)) {
            row.forEach { key ->
                val primary = key == "DONE" || key == "USE"
                Box(
                    Modifier.weight(1f).height(56.dp)
                        .border(0.5.dp, grid)
                        .background(
                            when {
                                primary -> accent
                                special(key) -> MaterialTheme.colorScheme.surfaceVariant
                                else -> MaterialTheme.colorScheme.surface
                            }
                        )
                        .clickable(role = Role.Button) { onKey(key) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label(key),
                        fontSize = TextSize.title,
                        fontWeight = if (primary) FontWeight.Bold else FontWeight.Normal,
                        color = when {
                            primary -> Color.White
                            special(key) -> accent
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
        }
    }
}

/**
 * Applies a pad key to the amount text, which may be a sum ("12×3.5+4"). Each number gets at most
 * [decimals] decimal places and 12 digits; a second operator replaces the first; ⌫ removes the
 * last character and C clears. "=" is handled by the caller (see [AmountExpression]).
 */
fun applyPadKey(amount: String, key: String, decimals: Int): String {
    val ops = AmountExpression.OPERATORS
    val segment = amount.takeLastWhile { it !in ops }
    return when {
        key == "⌫" -> if (amount.length > 1) amount.dropLast(1) else "0"
        key == "C" -> "0"
        key.length == 1 && key[0] in ops -> when {
            amount == "0" -> amount
            amount.last() in ops || amount.last() == '.' -> amount.dropLast(1) + key
            else -> amount + key
        }
        key == "." -> when {
            decimals == 0 || '.' in segment -> amount
            segment.isEmpty() -> "${amount}0."
            else -> "$amount."
        }
        else -> key.fold(amount) { text, d ->
            val seg = text.takeLastWhile { it !in ops }
            when {
                seg == "0" -> text.dropLast(1) + d
                '.' in seg && seg.substringAfter('.').length >= decimals -> text
                seg.replace(".", "").length >= 12 -> text
                else -> text + d
            }
        }
    }
}

/** Accounts as a 3-column grid in a bottom panel. */
@Composable
fun AccountPickerPanel(title: String, accounts: List<Account>, selectedId: String?, accent: Color, onPick: (Account) -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val grid = MaterialTheme.colorScheme.outlineVariant
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, dragHandle = null) {
        Column(Modifier.navigationBarsPadding()) {
            PanelHeader(title, onDismiss)
            LazyVerticalGrid(GridCells.Fixed(3), Modifier.heightIn(max = 420.dp)) {
                items(accounts, key = { it.id }) { account ->
                    Box(
                        Modifier.height(64.dp).border(0.5.dp, grid)
                            .background(if (account.id == selectedId) accent.copy(alpha = 0.12f) else Color.Transparent)
                            .clickable(role = Role.Button) { onPick(account); onDismiss() }
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            account.name, fontSize = TextSize.item, textAlign = TextAlign.Center, maxLines = 2,
                            overflow = TextOverflow.Ellipsis, color = if (account.id == selectedId) accent else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

/** A thick grey gap between groups of form rows. */
@Composable
fun ColumnScope.FormGap() = Box(Modifier.fillMaxWidth().height(8.dp).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)))

/**
 * The typed amount in words, e.g. "Twenty rupees", to catch an extra or missing zero. Only for
 * INR, in English or Hindi when the app is in one of those languages (other languages show
 * nothing, so the screen stays in one language); nothing while a sum such as "120+45" is typed.
 */
@Composable
fun AmountInWords(amount: String, currency: String, modifier: Modifier = Modifier) {
    val language = LocalResources.current.configuration.locales[0].language
    if (AmountExpression.hasOperator(amount)) return
    val minor = Money.parse(amount, currency) ?: return
    val words = when (language) {
        "en" -> AmountWords.inr(minor, currency)
        "hi" -> AmountWords.inrHindi(minor, currency)
        else -> null
    } ?: return
    Text(words, fontSize = TextSize.caption, color = Color.Gray, modifier = modifier)
}
