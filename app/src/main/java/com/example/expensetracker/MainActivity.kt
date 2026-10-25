package com.example.expensetracker

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.expensetracker.data.capture.CaptureNotifier
import com.example.expensetracker.domain.capture.CaptureResult
import com.example.expensetracker.theme.ExpenseTrackerTheme
import com.example.expensetracker.theme.MoneyColors
import com.example.expensetracker.ui.common.SecondCurrency
import com.example.expensetracker.theme.enumByName
import androidx.compose.runtime.LaunchedEffect
import com.example.expensetracker.utils.LocaleUtils
import kotlinx.coroutines.launch

// FragmentActivity (a ComponentActivity) is required by the system fingerprint/face prompt.
class MainActivity : FragmentActivity() {
  override fun attachBaseContext(newBase: Context) {
    // Apply the language chosen in the app (independent of the phone's language).
    super.attachBaseContext(LocaleUtils.localized(newBase))
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    enableEdgeToEdge()
    val settings = (application as ExpenseTrackerApp).container.settings
    // Only a fresh start: after rotation the same intent must not be read again.
    if (savedInstanceState == null) handle(intent)
    MoneyColors.current = enumByName(settings.moneyColors.value, MoneyColors.CLASSIC)
    setContent {
      val themeMode by settings.themeMode.collectAsStateWithLifecycle()
      val colorTheme by settings.colorTheme.collectAsStateWithLifecycle()
      val textScale by settings.textScale.collectAsStateWithLifecycle()
      val moneyColors by settings.moneyColors.flow.collectAsStateWithLifecycle()
      LaunchedEffect(moneyColors) { MoneyColors.current = enumByName(moneyColors, MoneyColors.CLASSIC) }
      val secondCurrency by settings.secondCurrency.flow.collectAsStateWithLifecycle()
      LaunchedEffect(secondCurrency) { SecondCurrency.code = secondCurrency.ifBlank { null } }
      ExpenseTrackerTheme(themeMode, colorTheme, textScale) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { MainNavigation() }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    handle(intent)
  }

  /** A shared bank message goes into the review list; a capture notification opens that list. */
  private fun handle(intent: Intent?) {
    intent ?: return
    val container = (application as ExpenseTrackerApp).container
    if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
      val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() ?: return
      lifecycleScope.launch {
        val notice = when (runCatching { container.capture(text, "shared") }.getOrNull()) {
          is CaptureResult.Added -> CaptureNotice.ADDED
          CaptureResult.Duplicate -> CaptureNotice.DUPLICATE
          else -> CaptureNotice.NOT_PAYMENT
        }
        container.openRequest.value = CaptureReview(notice)
      }
    } else if (intent.getBooleanExtra(CaptureNotifier.EXTRA_OPEN_REVIEW, false)) {
      container.openRequest.value = CaptureReview()
    } else if (intent.action == ACTION_QUICK_ADD || intent.getBooleanExtra(EXTRA_QUICK_ADD, false)) {
      container.openRequest.value = EditTransaction()
    }
  }

  companion object {
    /** Quick-settings tile: open a new entry. */
    const val EXTRA_QUICK_ADD = "quick_add"
    /** Launcher shortcut: open a new entry. */
    const val ACTION_QUICK_ADD = "com.example.expensetracker.QUICK_ADD"
  }
}
