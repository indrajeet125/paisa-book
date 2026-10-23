package com.example.expensetracker.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.expensetracker.R
import com.example.expensetracker.theme.ColorTheme
import com.example.expensetracker.theme.TextScale
import com.example.expensetracker.theme.TextSize
import com.example.expensetracker.theme.ThemeMode
import com.example.expensetracker.utils.AppLanguage
import kotlinx.coroutines.delay

/** Language and look, changed together so a change can be undone in one step. */
data class DisplaySettings(val language: AppLanguage, val themeMode: ThemeMode, val colorTheme: ColorTheme, val textScale: TextScale) {
    companion object {
        /** What "Reset display" goes back to: English and the default look. */
        val DEFAULTS = DisplaySettings(AppLanguage.ENGLISH, ThemeMode.SYSTEM, ColorTheme.CLASSIC, TextScale.DEFAULT)
    }
}

/** A display change waiting for "Keep"; goes back to [previous] at [expiresAt] unless kept. */
data class DisplayUndo(val previous: DisplaySettings, val expiresAt: Long) {
    /** Whole seconds left, rounded up, never negative. */
    fun secondsLeft(now: Long): Int = ((expiresAt - now + 999) / 1000).coerceAtLeast(0).toInt()
    fun isExpired(now: Long) = now >= expiresAt

    companion object {
        const val SECONDS = 15
    }
}

/**
 * "Keep this language and look?" with a countdown. Written in the new language and, unless that
 * is English, again in English, so someone who cannot read the new language can still undo it.
 * Doing nothing undoes the change when the time runs out.
 */
@Composable
fun KeepDisplayDialog(undo: DisplayUndo, onKeep: () -> Unit, onUndo: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(undo) {
        while (!undo.isExpired(now)) {
            delay(250)
            now = System.currentTimeMillis()
        }
        onUndo()
    }
    val seconds = undo.secondsLeft(now)
    val english = LocalConfiguration.current.locales[0].language == "en"
    AlertDialog(
        onDismissRequest = {}, // only Keep or Undo close it
        title = { Text(stringResource(R.string.keep_display_q)) },
        text = {
            Column {
                Text(stringResource(R.string.going_back_in, seconds), fontWeight = FontWeight.Bold)
                if (!english) {
                    Text(stringResource(R.string.keep_display_en), color = Color.Gray, modifier = Modifier.padding(top = 12.dp))
                    Text(stringResource(R.string.going_back_en, seconds), color = Color.Gray, fontSize = TextSize.body)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onKeep) { Text("✓ " + stringResource(R.string.keep) + if (english) "" else " · " + stringResource(R.string.keep_en)) }
        },
        dismissButton = {
            TextButton(onClick = onUndo) { Text("↺ " + stringResource(R.string.undo) + if (english) "" else " · " + stringResource(R.string.undo_en)) }
        },
    )
}
