package com.example.expensetracker.data.security

import org.junit.Assert.assertEquals
import org.junit.Test

class PinLockoutTest {
    private val minute = 60_000L

    private fun fail(times: Int, now: Long = 1_000_000): LockoutState =
        (1..times).fold(LockoutState()) { s, _ -> PinLockout.afterFailure(s, now) }

    @Test
    fun fiveFreeTriesThenGrowingWaitsCappedAtAnHour() {
        // Wait after the 1st … 10th wrong try in a row.
        assertEquals(
            listOf(0L, 0L, 0L, 0L, 30_000L, minute, 5 * minute, 15 * minute, 60 * minute, 60 * minute),
            (1..10).map { PinLockout.waitAfter(it) },
        )
        assertEquals(1, PinLockout.freeTriesLeft(fail(4)))
        assertEquals(0, PinLockout.freeTriesLeft(fail(7)))
    }

    @Test
    fun waitCountsDownAndEnds() {
        val s = fail(5, now = 1_000_000) // 30 s wait
        assertEquals(30_000L, PinLockout.remaining(s, 1_000_000))
        assertEquals(10_000L, PinLockout.remaining(s, 1_020_000))
        assertEquals(0L, PinLockout.remaining(s, 1_030_000))
        assertEquals(0L, PinLockout.remaining(fail(3), 1_000_000)) // still free tries
    }

    @Test
    fun movingTheClockBackDoesNotSkipTheWait() {
        val s = fail(7, now = 1_000_000) // 5 min wait
        assertEquals(5 * minute, PinLockout.remaining(s, 500_000)) // clock set to an earlier time
    }
}
