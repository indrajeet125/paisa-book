package com.example.expensetracker

import android.content.Context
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
import com.example.expensetracker.theme.ExpenseTrackerTheme
import com.example.expensetracker.utils.LocaleUtils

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
    setContent {
      val themeMode by settings.themeMode.collectAsStateWithLifecycle()
      val colorTheme by settings.colorTheme.collectAsStateWithLifecycle()
      val textScale by settings.textScale.collectAsStateWithLifecycle()
      ExpenseTrackerTheme(themeMode, colorTheme, textScale) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { MainNavigation() }
      }
    }
  }
}
