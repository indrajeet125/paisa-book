package com.example.expensetracker.ui.common

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.expensetracker.R
import com.example.expensetracker.domain.model.Frequency
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracker.ui.AppViewModel

fun frequencyLabel(context: Context, f: Frequency?): String = context.getString(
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
    val context = LocalContext.current
    var picking by remember { mutableStateOf(false) }
    FieldRow(stringResource(R.string.repeat), frequencyLabel(context, value), { picking = true })
    if (picking) {
        ChoiceDialog(
            stringResource(R.string.repeat), listOf<Frequency?>(null) + Frequency.entries,
            { frequencyLabel(context, it) }, onChange, { picking = false },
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
        Text(stringResource(R.string.receipt), color = Color.Gray, fontSize = 14.sp, modifier = Modifier.weight(1f))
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
    val biometric by vm.biometricEnabled.collectAsStateWithLifecycle()
    val activity = LocalContext.current.findFragmentActivity()
    val promptTitle = stringResource(R.string.biometric_prompt_title)
    val usePin = stringResource(R.string.use_pin)
    val showPrompt = { activity?.let { BiometricUnlock.prompt(it, promptTitle, usePin) { vm.unlockWithBiometric() } } }
    // Offer fingerprint / face right away; the PIN pad stays available as the fallback.
    LaunchedEffect(biometric) { if (biometric) showPrompt() }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("🔒", fontSize = 40.sp)
        Text(stringResource(R.string.enter_pin), fontSize = 20.sp, modifier = Modifier.padding(vertical = 12.dp))
        Text("●".repeat(pin.length).ifEmpty { " " }, fontSize = 28.sp, letterSpacing = 6.sp)
        if (error) Text(stringResource(R.string.wrong_pin), color = ExpenseColor, modifier = Modifier.padding(top = 8.dp))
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
                            .clickable(enabled = !checking, role = Role.Button) {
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
                        Text(key, fontSize = 22.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        if (checking) CircularProgressIndicator(Modifier.padding(top = 16.dp))
        if (biometric) {
            TextButton(onClick = { showPrompt() }, modifier = Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.use_biometric)) }
        }
    }
}
