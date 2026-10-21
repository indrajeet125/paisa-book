package com.example.expensetracker.domain.balance

import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.ExpensePayer
import com.example.expensetracker.domain.model.ExpenseShare
import com.example.expensetracker.domain.model.Person
import com.example.expensetracker.domain.model.Settlement
import com.example.expensetracker.domain.model.SharedExpense
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.domain.report.Reports
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BalanceEngineTest {

    private val me = "me"

    private fun expense(
        total: Long,
        payers: List<ExpensePayer>,
        shares: List<ExpenseShare>,
        currency: String = "INR",
        categoryId: String? = null,
    ) = SharedExpense(
        description = "e", totalMinor = total, currency = currency, date = 1, categoryId = categoryId,
        payers = payers, shares = shares,
    )

    /** The worked example from docs/feature-inventory.md §D. */
    private val dinner = expense(
        100000,
        listOf(ExpensePayer(me, 100000, accountId = "icici")),
        listOf("me", "rahul", "priya", "amit").map { ExpenseShare(it, 25000) },
        categoryId = "food",
    )

    @Test
    fun workedExample_accountsStatsAndBalances() {
        val icici = Account(id = "icici", name = "ICICI", openingBalanceMinor = 500000)
        val cash = Account(id = "cash", name = "Cash", openingBalanceMinor = 0)
        val repayment = Settlement(
            fromPersonId = "rahul", toPersonId = me, amountMinor = 25000, currency = "INR", date = 2, accountId = "cash",
        )
        val ledger = Ledger(
            accounts = listOf(icici, cash),
            categories = listOf(Category(id = "food", name = "Food", kind = CategoryKind.EXPENSE)),
            people = listOf(Person(id = me, name = "You", isSelf = true)),
            expenses = listOf(dinner),
            settlements = listOf(repayment),
        )

        val balances = ledger.accountBalances()
        assertEquals(400000L, balances["icici"]) // ₹1,000 left the account
        assertEquals(25000L, balances["cash"]) // Rahul's repayment came in

        val totals = Reports.totals(Reports.entries(ledger), "INR", emptyList())
        assertEquals(25000L, totals.expenseMinor) // only my share is spending
        assertEquals(0L, totals.incomeMinor) // repayment is not income

        val withSelf = ledger.balancesWithSelf()
        assertEquals(0L, withSelf["rahul"]?.get("INR"))
        assertEquals(25000L, withSelf["priya"]?.get("INR"))
        assertEquals(25000L, withSelf["amit"]?.get("INR"))
        assertEquals(50000L to 0L, BalanceEngine.overall(withSelf)["INR"])
    }

    @Test
    fun friendPaid_iOweMyShare() {
        val e = expense(60000, listOf(ExpensePayer("rahul", 60000)), listOf(ExpenseShare(me, 20000), ExpenseShare("rahul", 40000)))
        val withSelf = BalanceEngine.balancesWithSelf(me, listOf(e), emptyList())
        assertEquals(-20000L, withSelf["rahul"]?.get("INR"))
        assertEquals(0L to 20000L, BalanceEngine.overall(withSelf)["INR"])
    }

    @Test
    fun partialSettlementReducesDebt() {
        val e = expense(60000, listOf(ExpensePayer("rahul", 60000)), listOf(ExpenseShare(me, 20000), ExpenseShare("rahul", 40000)))
        val partial = Settlement(fromPersonId = me, toPersonId = "rahul", amountMinor = 5000, currency = "INR", date = 3)
        assertEquals(-15000L, BalanceEngine.balancesWithSelf(me, listOf(e), listOf(partial))["rahul"]?.get("INR"))
    }

    @Test
    fun multiplePayers_debtsAreExact() {
        val e = expense(
            9000,
            listOf(ExpensePayer("a", 6000), ExpensePayer("b", 3000)),
            listOf(ExpenseShare("a", 3000), ExpenseShare("b", 3000), ExpenseShare("c", 3000)),
        )
        assertEquals(listOf(Debt("c", "a", 3000, "INR")), BalanceEngine.expenseDebts(e))
    }

    @Test
    fun netBalancesSumToZeroPerCurrency() {
        val expenses = listOf(
            dinner,
            expense(1001, listOf(ExpensePayer("priya", 1001)), listOf(ExpenseShare(me, 334), ExpenseShare("priya", 333), ExpenseShare("amit", 334))),
            expense(500, listOf(ExpensePayer("amit", 500)), listOf(ExpenseShare(me, 500)), currency = "USD"),
        )
        val net = BalanceEngine.netBalances(expenses, emptyList())
        net.values.forEach { assertEquals(0L, it.values.sum()) }
        assertEquals(setOf("INR", "USD"), net.keys)
    }

    @Test
    fun simplify_preservesNetBalancesWithFewTransfers() {
        // A chain a→b→c→d collapses into fewer transfers.
        val expenses = listOf(
            expense(1000, listOf(ExpensePayer("b", 1000)), listOf(ExpenseShare("a", 1000))),
            expense(1000, listOf(ExpensePayer("c", 1000)), listOf(ExpenseShare("b", 1000))),
            expense(1000, listOf(ExpensePayer("d", 1000)), listOf(ExpenseShare("c", 1000))),
            expense(700, listOf(ExpensePayer("a", 700)), listOf(ExpenseShare("d", 300), ExpenseShare("c", 400))),
        )
        val net = BalanceEngine.netBalances(expenses, emptyList())
        val plan = BalanceEngine.simplify(net)
        val people = net.getValue("INR").keys
        assertTrue(plan.size <= people.size - 1)
        val after = net.getValue("INR").toMutableMap()
        plan.forEach {
            after[it.debtorId] = after.getValue(it.debtorId) + it.amountMinor
            after[it.creditorId] = after.getValue(it.creditorId) - it.amountMinor
        }
        assertTrue(after.values.all { it == 0L })
    }

    @Test
    fun pairwise_netsDebtsBetweenTwoPeople() {
        val expenses = listOf(
            expense(1000, listOf(ExpensePayer("a", 1000)), listOf(ExpenseShare("b", 1000))),
            expense(300, listOf(ExpensePayer("b", 300)), listOf(ExpenseShare("a", 300))),
        )
        val repay = Settlement(fromPersonId = "b", toPersonId = "a", amountMinor = 200, currency = "INR", date = 1)
        assertEquals(listOf(Debt("b", "a", 500, "INR")), BalanceEngine.pairwise(expenses, listOf(repay)))
    }

    @Test
    fun transfersAndCrossCurrencyTransfer() {
        val inr = Account(id = "inr", name = "INR", openingBalanceMinor = 1_000_000)
        val usd = Account(id = "usd", name = "USD", currency = "USD")
        val t = Transaction(
            type = TransactionType.TRANSFER, amountMinor = 832500, currency = "INR", date = 1,
            accountId = "inr", toAccountId = "usd", toAmountMinor = 10000,
        )
        val balances = BalanceEngine.accountBalances(listOf(inr, usd), listOf(t), emptyList(), emptyList(), me)
        assertEquals(167500L, balances["inr"])
        assertEquals(10000L, balances["usd"])
    }

    @Test
    fun categoryTotals_groupBySubcategoryParentAndSumTo100Percent() {
        val ledger = Ledger(
            categories = listOf(
                Category(id = "food", name = "Food", kind = CategoryKind.EXPENSE),
                Category(id = "milk", name = "Milk", kind = CategoryKind.EXPENSE, parentId = "food"),
                Category(id = "bus", name = "Bus", kind = CategoryKind.EXPENSE),
            ),
            people = listOf(Person(id = me, name = "You", isSelf = true)),
            transactions = listOf(
                Transaction(type = TransactionType.EXPENSE, amountMinor = 2000, currency = "INR", date = 1, accountId = "a", categoryId = "milk"),
                Transaction(type = TransactionType.EXPENSE, amountMinor = 1000, currency = "INR", date = 1, accountId = "a", categoryId = "bus"),
            ),
            expenses = listOf(dinner.copy(categoryId = "food")),
        )
        val totals = Reports.categoryTotals(ledger, Reports.entries(ledger), CategoryKind.EXPENSE, "INR", emptyList())
        assertEquals(listOf("food", "bus"), totals.map { it.category?.id })
        assertEquals(27000L, totals[0].amountMinor)
        assertEquals(10_000, totals.sumOf { it.percentBp })
    }

    @Test
    fun search_matchesNotesPeopleAndAmounts() {
        val ledger = Ledger(
            people = listOf(Person(id = me, name = "You", isSelf = true), Person(id = "rahul", name = "Rahul")),
            transactions = listOf(
                Transaction(type = TransactionType.EXPENSE, amountMinor = 2700, currency = "INR", date = 1, accountId = "a", note = "Milk"),
            ),
            expenses = listOf(dinner.copy(shares = listOf(ExpenseShare(me, 50000), ExpenseShare("rahul", 50000)))),
        )
        assertEquals(1, Reports.search(ledger, "milk").size)
        assertEquals(1, Reports.search(ledger, "rahul").size)
        assertEquals(1, Reports.search(ledger, "27").size)
        assertEquals(0, Reports.search(ledger, "zzz").size)
    }
}
