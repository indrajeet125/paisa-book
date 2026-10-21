package com.example.expensetracker.data.security

import com.example.expensetracker.data.prefs.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * In-memory lock state. The app starts locked when a PIN is set, and locks again after it has been
 * in the background longer than [GRACE_MS] (short trips to a file picker do not relock it).
 */
class AppLock(private val settings: AppSettings, private val clock: () -> Long = System::currentTimeMillis) {
    private val _locked = MutableStateFlow(settings.pinEnabled.value)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()
    private var backgroundSince: Long? = null

    fun onBackground() {
        backgroundSince = clock()
    }

    fun onForeground() {
        val since = backgroundSince ?: return
        backgroundSince = null
        if (settings.pinEnabled.value && clock() - since > GRACE_MS) _locked.value = true
    }

    /** Called after the system fingerprint/face prompt succeeded. */
    fun unlockTrusted() {
        _locked.value = false
    }

    suspend fun unlock(pin: String): Boolean {
        val ok = withContext(Dispatchers.Default) { settings.verifyPin(pin) }
        if (ok) _locked.value = false
        return ok
    }

    private companion object {
        const val GRACE_MS = 30_000L
    }
}
