package com.example.expensetracker.ui.capture

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.example.expensetracker.CaptureNotice
import com.example.expensetracker.EditTransaction
import com.example.expensetracker.R
import com.example.expensetracker.data.capture.PaymentAlertListener
import com.example.expensetracker.data.capture.PaymentApps
import com.example.expensetracker.domain.model.CapturedAlert
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.theme.TextSize
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.BackTopBar
import com.example.expensetracker.ui.common.Dates
import com.example.expensetracker.ui.common.EmptyState
import com.example.expensetracker.ui.common.ExpenseColor
import com.example.expensetracker.ui.common.IncomeColor

/**
 * Auto-capture: the on/off switch with Android's notification access, a box to paste a bank
 * SMS, and the payments waiting to be added (opens a filled-in entry) or ignored.
 */
@Composable
fun CaptureReviewScreen(vm: AppViewModel, notice: CaptureNotice?, open: (NavKey) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val enabled by vm.autoCapture.collectAsStateWithLifecycle()
    val pending by vm.pendingCaptures.collectAsStateWithLifecycle()
    var hasAccess by remember { mutableStateOf(PaymentAlertListener.hasAccess(context)) }
    var explain by remember { mutableStateOf(false) }
    // Not saveable on purpose: the pasted message is never written anywhere.
    var pasted by remember { mutableStateOf("") }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { hasAccess = PaymentAlertListener.hasAccess(context) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun openAccessSettings() {
        try {
            context.startActivity(PaymentAlertListener.accessSettingsIntent(context))
        } catch (e: ActivityNotFoundException) {
            runCatching { context.startActivity(PaymentAlertListener.listSettingsIntent()) }
        }
    }

    fun turnOn() {
        vm.setAutoCapture(true)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        if (!hasAccess) openAccessSettings()
    }

    Scaffold(topBar = { BackTopBar(stringResource(R.string.capture_title), onBack) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            notice?.let { n ->
                item {
                    val (text, color) = when (n) {
                        CaptureNotice.ADDED -> stringResource(R.string.capture_added) to IncomeColor
                        CaptureNotice.DUPLICATE -> stringResource(R.string.capture_duplicate) to Color.Gray
                        CaptureNotice.NOT_PAYMENT -> stringResource(R.string.capture_not_payment) to ExpenseColor
                    }
                    Text(text, color = color, fontWeight = FontWeight.Medium, modifier = Modifier.padding(16.dp))
                }
            }
            item {
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.capture_switch), fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Switch(enabled, { on -> if (!on) vm.setAutoCapture(false) else if (hasAccess) turnOn() else explain = true })
                        }
                        Text(stringResource(R.string.capture_switch_hint), fontSize = TextSize.caption, color = Color.Gray)
                        if (enabled) {
                            if (hasAccess) {
                                Text("✓ " + stringResource(R.string.capture_access_on), fontSize = TextSize.caption, color = IncomeColor, modifier = Modifier.padding(top = 6.dp))
                            } else {
                                Text(stringResource(R.string.capture_access_missing), fontSize = TextSize.caption, color = ExpenseColor, modifier = Modifier.padding(top = 6.dp))
                                TextButton(onClick = { openAccessSettings() }) { Text(stringResource(R.string.capture_access_button)) }
                            }
                        }
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    OutlinedTextField(
                        pasted, { pasted = it }, Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.capture_paste_title)) }, minLines = 2, maxLines = 5,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.capture_paste_hint), fontSize = TextSize.caption, color = Color.Gray, modifier = Modifier.weight(1f))
                        TextButton(enabled = pasted.isNotBlank(), onClick = { vm.captureText(pasted) { pasted = "" } }) {
                            Text(stringResource(R.string.capture_read))
                        }
                    }
                }
            }
            item {
                Text(
                    stringResource(R.string.capture_pending_title, pending.size),
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                )
            }
            if (pending.isEmpty()) {
                item { EmptyState(stringResource(R.string.capture_empty), stringResource(R.string.capture_empty_hint)) }
            }
            items(pending, key = { it.id }) { alert ->
                PendingRow(alert, sourceLabel(alert.source), onAdd = { open(EditTransaction(captureId = alert.id)) }, onIgnore = { vm.ignoreCapture(alert.id) })
                HorizontalDivider()
            }
        }
    }

    if (explain) {
        AlertDialog(
            onDismissRequest = { explain = false },
            title = { Text(stringResource(R.string.capture_disclosure_title)) },
            text = { Text(stringResource(R.string.capture_disclosure_text)) },
            confirmButton = { TextButton(onClick = { explain = false; turnOn() }) { Text(stringResource(R.string.capture_continue)) } },
            dismissButton = { TextButton(onClick = { explain = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun PendingRow(alert: CapturedAlert, source: String, onAdd: () -> Unit, onIgnore: () -> Unit) {
    val expense = alert.type == TransactionType.EXPENSE
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                (if (expense) "−" else "+") + Money.format(alert.amountMinor, alert.currency),
                color = if (expense) ExpenseColor else IncomeColor, fontWeight = FontWeight.Bold,
            )
            Text(alert.merchant.ifBlank { stringResource(R.string.capture_unknown) })
            Text(
                listOfNotNull(Dates.format(alert.postedAt, "dd MMM HH:mm"), source, alert.accountHint?.let { "••$it" }).joinToString(" · "),
                fontSize = TextSize.caption, color = Color.Gray,
            )
        }
        TextButton(onClick = onIgnore) { Text(stringResource(R.string.capture_ignore), color = Color.Gray) }
        Button(onClick = onAdd) { Text(stringResource(R.string.capture_add)) }
    }
}

/** "Google Pay", "SMS"… for known apps; "Shared" / "Pasted" for the other ways in. */
@Composable
private fun sourceLabel(source: String): String = when (source) {
    "shared" -> stringResource(R.string.capture_source_shared)
    "pasted" -> stringResource(R.string.capture_source_pasted)
    else -> PaymentApps.names[source] ?: source
}
