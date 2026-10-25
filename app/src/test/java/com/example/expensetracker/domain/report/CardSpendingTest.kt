package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.AccountType
import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType.EXPENSE
import com.example.expensetracker.domain.model.TransactionType.TRANSFER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class CardSpendingTest {

    private fun txn(id: String, type: com.example.expensetracker.domain.model.TransactionType, account: String, to: String? = null, category: String? = "food") =
        Transaction(id = id, type = type, amountMinor = 1_000, currency = "INR", date = 1, accountId = account, toAccountId = to, categoryId = if (type == TRANSFER) null else category)

    private val ledger = Ledger(
        accounts = listOf(Account(id = "bank", name = "Bank", type = AccountType.BANK), Account(id = "card", name = "Card", type = AccountType.CARD)),
        categories = listOf(Category(id = "food", name = "Food", kind = CategoryKind.EXPENSE)),
        transactions = listOf(
            txn("cash-food", EXPENSE, "bank"), txn("card-food", EXPENSE, "card"),
            txn("pay-bill", TRANSFER, "bank", to = "card"), txn("to-bank", TRANSFER, "card", to = "bank"),
        ),
    )

    @Test
    fun cardPurchasesWaitForTheBillPayment() {
        val view = CardSpending.whenPaid(ledger, "Card bills")
        assertEquals(listOf("cash-food", "pay-bill", "to-bank"), view.transactions.map { it.id })
        val bill = view.transactions.single { it.id == "pay-bill" }
        assertEquals(EXPENSE, bill.type)
        assertEquals(CardSpending.CARD_BILLS, bill.categoryId)
        assertEquals("Card bills", view.category(CardSpending.CARD_BILLS)?.name)
        // Balances still come from the real entries.
        assertEquals(4, ledger.transactions.size)
    }

    @Test
    fun noCardAccountsMeansNoChange() {
        val noCards = ledger.copy(accounts = ledger.accounts.filter { it.type != AccountType.CARD })
        assertSame(noCards, CardSpending.whenPaid(noCards, "Card bills"))
    }
}
