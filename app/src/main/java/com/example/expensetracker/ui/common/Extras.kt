package com.example.expensetracker.ui.common

import com.example.expensetracker.theme.TextSize
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import android.content.Context
import android.content.res.Resources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.example.expensetracker.R
import com.example.expensetracker.data.security.BiometricOutcome
import com.example.expensetracker.data.security.PinLockout
import com.example.expensetracker.domain.model.Frequency
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracker.ui.AppViewModel

fun frequencyLabel(res: Resources, f: Frequency?): String = res.getString(
    when (f) {
        null -> R.string.repeat_never
        Frequency.DAILY -> R.string.repeat_daily
        Frequency.WEEKLY -> R.string.repeat_weekly
        Frequency.MONTHLY -> R.string.repeat_monthly
        Frequency.YEARLY -> R.string.repeat_yearly
    }
)

/** "Repeat" row that picks a frequency (null = does not repeat). */
@Composable
fun RepeatField(value: Frequency?, onChange: (Frequency?) -> Unit) {
    val res = LocalResources.current
    var picking by remember { mutableStateOf(false) }
    FieldRow(stringResource(R.string.repeat), frequencyLabel(res, value), { picking = true })
    if (picking) {
        ChoiceDialog(
            stringResource(R.string.repeat), listOf<Frequency?>(null) + Frequency.entries,
            { frequencyLabel(res, it) }, onChange, { picking = false },
        )
    }
}

/** Loads a receipt photo from private storage. */
@Composable
fun rememberReceipt(vm: AppViewModel, name: String?): Bitmap? {
    var bitmap by remember(name) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(name) { bitmap = name?.let { vm.receiptPreview(it) } }
    return bitmap
}

/** Attach / view / remove a receipt photo. Uses the system photo picker (no storage permission). */
@Composable
fun ReceiptField(vm: AppViewModel, name: String?, onChange: (String?) -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.importReceipt(it) { saved -> onChange(saved) } }
    }
    val bitmap = rememberReceipt(vm, name)
    var fullScreen by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.receipt), color = Color.Gray, fontSize = TextSize.body, modifier = Modifier.weight(1f))
        if (bitmap != null) {
            Image(
                bitmap.asImageBitmap(), contentDescription = stringResource(R.string.receipt_photo),
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(6.dp)).clickable(role = Role.Image) { fullScreen = true },
                contentScale = ContentScale.Crop,
            )
            TextButton(onClick = { onChange(null) }) { Text(stringResource(R.string.remove), color = ExpenseColor) }
        } else {
            TextButton(onClick = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text(stringResource(R.string.attach_photo)) }
        }
    }
    if (fullScreen && bitmap != null) ReceiptDialog(bitmap) { fullScreen = false }
}

@Composable
fun ReceiptDialog(bitmap: Bitmap, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Image(
            bitmap.asImageBitmap(), contentDescription = stringResource(R.string.receipt_photo),
            modifier = Modifier.fillMaxWidth().clickable(onClick = onDismiss), contentScale = ContentScale.Fit,
        )
    }
}

/** Full-screen PIN entry shown while the app is locked. */
@Composable
fun LockScreen(vm: AppViewModel) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    val biometricSetting by vm.biometricEnabled.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context.findFragmentActivity()
    // Only offer it when the phone can actually do it right now (fingerprint may have been removed).
    val biometric = biometricSetting && activity != null && BiometricUnlock.isAvailable(context)
    val promptTitle = stringResource(R.string.biometric_prompt_title)
    val usePin = stringResource(R.string.use_pin)
    var problem by remember { mutableStateOf<BiometricOutcome?>(null) }
    val showPrompt = {
        problem = null
        activity?.let {
            BiometricUnlock.prompt(it, promptTitle, usePin, onSuccess = { vm.unlockWithBiometric() }, onProblem = { p -> problem = p })
        }
    }
    // Offer fingerprint / face once per lock. Saved across rotation so the prompt is not stacked
    // again; the lock itself lives outside the activity, so recreation never unlocks the app.
    // Wrong-PIN wait: ticks every second; the keypad is off until it ends.
    val lockout by vm.pinLockout.collectAsStateWithLifecycle()
    var waitMs by remember { mutableLongStateOf(vm.pinWaitRemaining()) }
    LaunchedEffect(lockout) {
        while (true) {
            waitMs = vm.pinWaitRemaining()
            if (waitMs <= 0) break
            kotlinx.coroutines.delay(1_000)
        }
    }
    val waiting = waitMs > 0
    var forgot by remember { mutableStateOf(false) }
    val phoneLockTitle = stringResource(R.string.forgot_pin_prompt)
    val startForgot = {
        if (activity != null && BiometricUnlock.canUsePhoneLock(context)) {
            BiometricUnlock.promptPhoneLock(activity, phoneLockTitle, onSuccess = { vm.unlockWithPhoneLock() }, onProblem = { p -> problem = p })
        } else {
            forgot = true // no screen lock on the phone: explain the only way out
        }
    }
    var autoPrompted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(biometric) {
        if (biometric && !autoPrompted) {
            autoPrompted = true
            showPrompt()
        }
    }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding()
            .verticalScroll(rememberScrollState()).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("🔒", fontSize = 40.sp)
        Text(stringResource(R.string.enter_pin), fontSize = TextSize.title, modifier = Modifier.padding(vertical = 12.dp))
        Text("●".repeat(pin.length).ifEmpty { " " }, fontSize = TextSize.display, letterSpacing = 6.sp)
        when {
            waiting -> {
                val seconds = (waitMs + 999) / 1000
                Text(
                    stringResource(R.string.pin_wait, "%d:%02d".format(java.util.Locale.ROOT, seconds / 60, seconds % 60)),
                    color = ExpenseColor, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
                )
            }
            error && PinLockout.freeTriesLeft(lockout) > 0 -> Text(
                stringResource(R.string.pin_tries_left, PinLockout.freeTriesLeft(lockout)),
                color = ExpenseColor, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
            )
            error -> Text(stringResource(R.string.wrong_pin), color = ExpenseColor, modifier = Modifier.padding(top = 8.dp))
        }
        problem?.let { p ->
            Text(
                stringResource(
                    when (p) {
                        BiometricOutcome.LOCKED_OUT -> R.string.biometric_locked_out
                        BiometricOutcome.LOCKED_OUT_PERMANENT -> R.string.biometric_locked_out_permanent
                        BiometricOutcome.NOT_ENROLLED -> R.string.biometric_not_enrolled
                        BiometricOutcome.UNAVAILABLE -> R.string.biometric_unavailable
                        BiometricOutcome.FAILED, BiometricOutcome.CANCELLED -> R.string.biometric_failed
                    }
                ),
                color = ExpenseColor, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "✓")
        keys.chunked(3).forEach { row ->
            Row {
                row.forEach { key ->
                    Box(
                        Modifier
                            .padding(6.dp)
                            .size(72.dp)
                            .clip(RoundedCornerShape(36.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable(enabled = !checking && !waiting, role = Role.Button) {
                                when (key) {
                                    "⌫" -> pin = pin.dropLast(1)
                                    "✓" -> if (pin.length >= 4) {
                                        checking = true
                                        vm.unlock(pin) { ok ->
                                            checking = false
                                            error = !ok
                                            if (!ok) pin = ""
                                        }
                                    }
                                    else -> if (pin.length < 8) {
                                        pin += key
                                        error = false
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(key, fontSize = TextSize.heading, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        if (checking) CircularProgressIndicator(Modifier.padding(top = 16.dp))
        if (biometric) {
            TextButton(onClick = { showPrompt() }, modifier = Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.use_biometric)) }
        }
        TextButton(onClick = startForgot) { Text(stringResource(R.string.forgot_pin)) }
    }
    if (forgot) {
        // No phone screen lock to prove the owner: the data is never opened without the PIN.
        val eraseLabel = stringResource(R.string.erase_app_data)
        var confirmErase by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { forgot = false },
            title = { Text(stringResource(R.string.forgot_pin)) },
            text = { Text(stringResource(R.string.no_phone_lock)) },
            confirmButton = { TextButton(onClick = { confirmErase = true }) { Text(eraseLabel, color = ExpenseColor) } },
            dismissButton = { TextButton(onClick = { forgot = false }) { Text(stringResource(R.string.cancel)) } },
        )
        if (confirmErase) {
            ConfirmDialog(
                stringResource(R.string.erase_q), stringResource(R.string.erase_hint), eraseLabel,
                onConfirm = { (context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).clearApplicationUserData() },
                onDismiss = { confirmErase = false },
            )
        }
    }
}
