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

    /** Called after the system fingerprint/face prompt or the phone's screen lock succeeded. */
    fun unlockTrusted() {
        settings.setPinLockout(LockoutState())
        _locked.value = false
    }

    /** Time to wait before the PIN may be tried again (0 = it may be tried now). */
    fun waitRemaining(): Long = PinLockout.remaining(settings.pinLockout.value, clock())

    /**
     * Checks [pin] unless a wait is running (then it is refused without checking). A wrong PIN
     * counts towards the wait; the right one clears the count.
     */
    suspend fun unlock(pin: String): Boolean {
        if (waitRemaining() > 0) return false
        val ok = withContext(Dispatchers.Default) { settings.verifyPin(pin) }
        if (ok) {
            settings.setPinLockout(LockoutState())
            _locked.value = false
        } else {
            settings.setPinLockout(PinLockout.afterFailure(settings.pinLockout.value, clock()))
        }
        return ok
    }

    private companion object {
        const val GRACE_MS = 30_000L
    }
}
