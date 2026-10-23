package com.example.expensetracker.ui.common

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.expensetracker.data.security.BiometricOutcome
import com.example.expensetracker.data.security.BiometricOutcomes

tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

/**
 * System fingerprint / face prompt. The app never sees or stores biometric data; Android only
 * reports success or an error. The app's own PIN always remains available as a fallback.
 */
object BiometricUnlock {

    /** Fingerprint / face, or the phone's own screen lock where Android supports offering both. */
    private const val WITH_DEVICE_CREDENTIAL = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    /** True when the phone has a fingerprint or face enrolled and the hardware is usable. */
    fun isAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    /** True when the phone has a screen lock (PIN, pattern, password) or fingerprint that can prove the owner. */
    fun canUsePhoneLock(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(WITH_DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS

    /**
     * "Forgot PIN?": asks for the phone's own screen lock (or fingerprint). Only the phone's owner
     * knows it, so passing it may unlock the app and set a new app PIN.
     */
    fun promptPhoneLock(activity: FragmentActivity, title: String, onSuccess: () -> Unit, onProblem: (BiometricOutcome) -> Unit) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    val outcome = BiometricOutcomes.fromErrorCode(errorCode)
                    if (outcome != BiometricOutcome.CANCELLED) onProblem(outcome)
                }
            },
        )
        try {
            prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(title).setAllowedAuthenticators(WITH_DEVICE_CREDENTIAL).build())
        } catch (e: IllegalArgumentException) {
            onProblem(BiometricOutcome.UNAVAILABLE)
        }
    }

    /**
     * Shows the prompt. [onSuccess] unlocks; [onProblem] receives a user-facing reason when the
     * prompt could not be used (lockout, no hardware, …). A plain cancel reports nothing: the PIN
     * pad is still on screen.
     */
    fun prompt(
        activity: FragmentActivity,
        title: String,
        usePinLabel: String,
        onSuccess: () -> Unit,
        onProblem: (BiometricOutcome) -> Unit,
    ) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    val outcome = BiometricOutcomes.fromErrorCode(errorCode)
                    if (outcome != BiometricOutcome.CANCELLED) onProblem(outcome)
                }
                // onAuthenticationFailed (finger not recognised) is shown by the system prompt itself.
            },
        )
        val manager = BiometricManager.from(activity)
        val info = BiometricPrompt.PromptInfo.Builder().setTitle(title)
        // The phone's PIN/pattern as a second option, where Android supports combining it with
        // biometrics; otherwise a "Use PIN" button returns to the app's own PIN pad.
        if (manager.canAuthenticate(WITH_DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS) {
            info.setAllowedAuthenticators(WITH_DEVICE_CREDENTIAL)
        } else {
            info.setAllowedAuthenticators(BIOMETRIC_WEAK).setNegativeButtonText(usePinLabel)
        }
        try {
            prompt.authenticate(info.build())
        } catch (e: IllegalArgumentException) {
            // Combination not supported on this Android version.
            onProblem(BiometricOutcome.UNAVAILABLE)
        }
    }
}
