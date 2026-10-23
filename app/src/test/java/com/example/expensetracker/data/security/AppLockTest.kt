package com.example.expensetracker.data.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.expensetracker.data.prefs.AppSettings
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppLockTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var now = 0L
    private lateinit var settings: AppSettings

    @Before
    fun setUp() {
        context.getSharedPreferences("expense_tracker_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        settings = AppSettings(context) { now }
    }

    @After
    fun tearDown() {
        context.getSharedPreferences("expense_tracker_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun noPinMeansNeverLocked() {
        val lock = AppLock(settings) { now }
        assertFalse(lock.locked.value)
        lock.onBackground()
        now += 60_000
        lock.onForeground()
        assertFalse(lock.locked.value)
    }

    @Test
    fun startsLockedAndRelocksOnlyAfterGracePeriod() = runTest {
        settings.setPin("1234")
        val lock = AppLock(settings) { now }
        assertTrue(lock.locked.value)
        assertFalse(lock.unlock("9999"))
        assertTrue(lock.unlock("1234"))
        assertFalse(lock.locked.value)

        // A quick trip to a file picker (or a rotation) does not relock.
        lock.onBackground()
        now += 10_000
        lock.onForeground()
        assertFalse(lock.locked.value)

        // Longer than 30 s in the background relocks.
        lock.onBackground()
        now += 31_000
        lock.onForeground()
        assertTrue(lock.locked.value)
    }

    @Test
    fun biometricUnlockOnlyWithPinAndClearedWithIt() {
        settings.setBiometricEnabled(true)
        assertFalse(settings.biometricEnabled.value) // needs a PIN first
        settings.setPin("1234")
        settings.setBiometricEnabled(true)
        assertTrue(settings.biometricEnabled.value)
        val lock = AppLock(settings) { now }
        lock.unlockTrusted()
        assertFalse(lock.locked.value)
        settings.clearPin()
        assertFalse(settings.biometricEnabled.value)
    }

    @Test
    fun biometricErrorCodesMapToOutcomes() {
        assertEquals(BiometricOutcome.CANCELLED, BiometricOutcomes.fromErrorCode(10)) // user cancelled
        assertEquals(BiometricOutcome.CANCELLED, BiometricOutcomes.fromErrorCode(13)) // "Use PIN"
        assertEquals(BiometricOutcome.LOCKED_OUT, BiometricOutcomes.fromErrorCode(7))
        assertEquals(BiometricOutcome.LOCKED_OUT_PERMANENT, BiometricOutcomes.fromErrorCode(9))
        assertEquals(BiometricOutcome.NOT_ENROLLED, BiometricOutcomes.fromErrorCode(11))
        assertEquals(BiometricOutcome.UNAVAILABLE, BiometricOutcomes.fromErrorCode(12))
        assertEquals(BiometricOutcome.FAILED, BiometricOutcomes.fromErrorCode(999))
    }

    @Test
    fun wrongPinsStartAWaitThatEvenTheRightPinCannotSkip() = runTest {
        settings.setPin("1234")
        val lock = AppLock(settings) { now }
        repeat(PinLockout.FREE_TRIES) { assertFalse(lock.unlock("0000")) }
        assertEquals(30_000L, lock.waitRemaining())
        assertFalse(lock.unlock("1234")) // refused while waiting
        assertTrue(lock.locked.value)

        // The count survives an app restart (new AppSettings / AppLock).
        val restarted = AppLock(AppSettings(context) { now }) { now }
        assertEquals(30_000L, restarted.waitRemaining())

        now += 30_000
        assertTrue(restarted.unlock("1234"))
        assertEquals(0, restarted.let { AppSettings(context) { now }.pinLockout.value.failures })
    }
}
