package com.example.expensetracker.data.security

/** Failed PIN tries so far and the moments that matter; kept in preferences so a restart does not reset it. */
data class LockoutState(val failures: Int = 0, val lastFailureAt: Long = 0, val lockedUntil: Long = 0)

/**
 * Wrong-PIN limits, like a bank app: [FREE_TRIES] free tries, then a wait that grows with each
 * further mistake and never exceeds an hour. The PIN is never reset by waiting; a forgotten PIN is
 * recovered only through the phone's own screen lock.
 */
object PinLockout {
    const val FREE_TRIES = 5
    private const val SECOND = 1_000L
    private const val MINUTE = 60 * SECOND

    /** Wait after the 6th, 7th, … wrong try; the last value repeats. */
    private val WAITS = listOf(30 * SECOND, 1 * MINUTE, 5 * MINUTE, 15 * MINUTE, 60 * MINUTE)

    /** Wait imposed after [failures] wrong tries in a row. */
    fun waitAfter(failures: Int): Long =
        if (failures < FREE_TRIES) 0 else WAITS[(failures - FREE_TRIES).coerceAtMost(WAITS.lastIndex)]

    fun afterFailure(state: LockoutState, now: Long): LockoutState {
        val failures = state.failures + 1
        return LockoutState(failures, now, now + waitAfter(failures))
    }

    /**
     * Time still to wait before the next try. If the phone's clock was moved back past the last
     * failure, the full wait starts again, so changing the date cannot skip it.
     */
    fun remaining(state: LockoutState, now: Long): Long = when {
        state.lockedUntil == 0L -> 0
        now < state.lastFailureAt -> waitAfter(state.failures)
        else -> (state.lockedUntil - now).coerceAtLeast(0)
    }

    /** Wrong tries left before a wait starts (0 once waits have begun). */
    fun freeTriesLeft(state: LockoutState): Int = (FREE_TRIES - state.failures).coerceAtLeast(0)
}
