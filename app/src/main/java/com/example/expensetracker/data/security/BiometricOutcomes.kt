package com.example.expensetracker.data.security

/** What a biometric prompt error means for the user. */
enum class BiometricOutcome {
    /** User closed the prompt or chose "Use PIN": nothing to report. */
    CANCELLED,
    /** Too many attempts; biometrics are blocked for a while. */
    LOCKED_OUT,
    /** Blocked until the phone is unlocked with its own PIN/pattern. */
    LOCKED_OUT_PERMANENT,
    /** No fingerprint/face enrolled any more. */
    NOT_ENROLLED,
    /** Hardware missing, busy or not supported. */
    UNAVAILABLE,
    /** Anything else (timeout, vendor error). */
    FAILED,
}

/**
 * Maps `BiometricPrompt` error codes to outcomes. Codes are the stable values documented for
 * `androidx.biometric.BiometricPrompt.ERROR_*`; kept here as plain ints so this is unit-testable.
 */
object BiometricOutcomes {
    private const val ERROR_HW_UNAVAILABLE = 1
    private const val ERROR_UNABLE_TO_PROCESS = 2
    private const val ERROR_TIMEOUT = 3
    private const val ERROR_NO_SPACE = 4
    private const val ERROR_CANCELED = 5
    private const val ERROR_LOCKOUT = 7
    private const val ERROR_VENDOR = 8
    private const val ERROR_LOCKOUT_PERMANENT = 9
    private const val ERROR_USER_CANCELED = 10
    private const val ERROR_NO_BIOMETRICS = 11
    private const val ERROR_HW_NOT_PRESENT = 12
    private const val ERROR_NEGATIVE_BUTTON = 13
    private const val ERROR_NO_DEVICE_CREDENTIAL = 14
    private const val ERROR_SECURITY_UPDATE_REQUIRED = 15

    fun fromErrorCode(code: Int): BiometricOutcome = when (code) {
        ERROR_CANCELED, ERROR_USER_CANCELED, ERROR_NEGATIVE_BUTTON -> BiometricOutcome.CANCELLED
        ERROR_LOCKOUT -> BiometricOutcome.LOCKED_OUT
        ERROR_LOCKOUT_PERMANENT -> BiometricOutcome.LOCKED_OUT_PERMANENT
        ERROR_NO_BIOMETRICS, ERROR_NO_DEVICE_CREDENTIAL -> BiometricOutcome.NOT_ENROLLED
        ERROR_HW_UNAVAILABLE, ERROR_HW_NOT_PRESENT, ERROR_SECURITY_UPDATE_REQUIRED -> BiometricOutcome.UNAVAILABLE
        ERROR_UNABLE_TO_PROCESS, ERROR_TIMEOUT, ERROR_NO_SPACE, ERROR_VENDOR -> BiometricOutcome.FAILED
        else -> BiometricOutcome.FAILED
    }
}
