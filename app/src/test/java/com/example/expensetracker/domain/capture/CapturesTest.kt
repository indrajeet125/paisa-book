package com.example.expensetracker.domain.capture

import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.CapturedAlert
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType.EXPENSE
import com.example.expensetracker.domain.model.TransactionType.INCOME
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CapturesTest {

    private val minute = 60_000L
    private fun alert(amount: Long, ref: String? = null) = ParsedAlert(EXPENSE, amount, "INR", "Swiggy", ref, null)
    private fun seen(amount: Long, at: Long, ref: String? = null) =
        CapturedAlert(type = EXPENSE, amountMinor = amount, currency = "INR", merchant = "Swiggy", reference = ref, accountHint = null, source = "x", postedAt = at)

    @Test
    fun sameReferenceIsDuplicateEvenDaysLater() =
        assertTrue(Captures.isDuplicate(alert(100, "R1"), 10 * 24 * 60 * minute, listOf(seen(999, 0, "r1"))))

    @Test
    fun sameAmountWithinWindowIsDuplicate() {
        // The bank SMS has a reference, the UPI app's notification does not.
        assertTrue(Captures.isDuplicate(alert(25_000), 2 * minute, listOf(seen(25_000, 0, "412345678901"))))
        assertTrue(Captures.isDuplicate(alert(25_000, "A"), 2 * minute, listOf(seen(25_000, 0, "B"))))
    }

    @Test
    fun sameAmountLaterIsANewPayment() = assertFalse(Captures.isDuplicate(alert(25_000), 10 * minute, listOf(seen(25_000, 0))))

    @Test
    fun otherAmountOrDirectionIsNew() {
        assertFalse(Captures.isDuplicate(alert(25_001), minute, listOf(seen(25_000, 0))))
        val income = ParsedAlert(INCOME, 25_000, "INR", "", null, null)
        assertFalse(Captures.isDuplicate(income, minute, listOf(seen(25_000, 0))))
    }

    private fun txn(note: String, category: String?, date: Long, account: String = "cash", deleted: Boolean = false) = Transaction(
        type = EXPENSE, amountMinor = 100, currency = "INR", date = date, accountId = account, categoryId = category, note = note,
        deletedAt = if (deleted) 1 else null,
    )

    @Test
    fun suggestsLatestCategoryForTheMerchant() {
        val history = listOf(txn("Swiggy", "food", 1), txn(" swiggy ", "eating-out", 5), txn("Swiggy", "old", 9, deleted = true), txn("Uber", "travel", 7))
        assertEquals("eating-out", Captures.suggestCategory("SWIGGY", EXPENSE, history))
        assertNull(Captures.suggestCategory("Zomato", EXPENSE, history))
        assertNull(Captures.suggestCategory("", EXPENSE, history))
        assertNull(Captures.suggestCategory("Swiggy", INCOME, history))
    }

    @Test
    fun suggestsAccountByLastDigitsThenByMerchant() {
        val accounts = listOf(Account(id = "cash", name = "Cash"), Account(id = "hdfc", name = "HDFC 1234"), Account(id = "old", name = "SBI 9999", archived = true))
        val captured = seen(100, 0).copy(accountHint = "1234")
        assertEquals("hdfc", Captures.suggestAccount(captured, accounts, emptyList()))
        // An archived account is never suggested.
        assertNull(Captures.suggestAccount(captured.copy(accountHint = "9999", merchant = ""), accounts, emptyList()))
        // No digits: the account used for this merchant last time.
        assertEquals("cash", Captures.suggestAccount(captured.copy(accountHint = null), accounts, listOf(txn("Swiggy", "food", 3, "cash"))))
    }
}
