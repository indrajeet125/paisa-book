package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WarrantiesTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 1_000 * day

    private fun buy(id: String, until: Long?, type: TransactionType = TransactionType.EXPENSE, deleted: Boolean = false) =
        Transaction(id = id, type = type, amountMinor = 100, currency = "INR", date = 0, accountId = "a", categoryId = "c", warrantyUntil = until, deletedAt = if (deleted) 1 else null)

    private val list = listOf(
        buy("tv", now + 400 * day), buy("phone", now + 10 * day), buy("fan", now - 5 * day), buy("mixer", now - 1 * day),
        buy("none", null), buy("gone", now + 3 * day, deleted = true), buy("refund", now + 3 * day, type = TransactionType.INCOME),
    )

    @Test
    fun activeFirstEndingSoonestThenExpiredLatestFirst() =
        assertEquals(listOf("phone", "tv", "mixer", "fan"), Warranties.all(list, now).map { it.id })

    @Test
    fun endingSoonIsWithin30Days() = assertEquals(listOf("phone"), Warranties.endingSoon(list, now).map { it.id })

    @Test
    fun daysLeft() {
        assertEquals(10, Warranties.daysLeft(list[1], now))
        assertNull(Warranties.daysLeft(list[2], now))
    }
}
