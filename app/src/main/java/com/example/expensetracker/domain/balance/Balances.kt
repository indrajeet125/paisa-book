package com.example.expensetracker.domain.balance

import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.Settlement
import com.example.expensetracker.domain.model.SharedExpense
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType

/** [debtorId] owes [creditorId] [amountMinor] in [currency]. */
data class Debt(val debtorId: String, val creditorId: String, val amountMinor: Long, val currency: String)

/**
 * Everything here is derived from the ledger (expenses, settlements, transactions); no balance is
 * ever stored. Deleted records must already be filtered out by the caller (repositories do this).
 * Amounts in different currencies are never added together.
 */
object BalanceEngine {

    /** Per currency, each person's net position: positive = is owed money, negative = owes. */
    fun netBalances(expenses: List<SharedExpense>, settlements: List<Settlement>): Map<String, Map<String, Long>> {
        val result = mutableMapOf<String, MutableMap<String, Long>>()
        fun add(currency: String, person: String, delta: Long) {
            val map = result.getOrPut(currency) { linkedMapOf() }
            map[person] = (map[person] ?: 0L) + delta
        }
        for (e in expenses) {
            e.payers.forEach { add(e.currency, it.personId, it.amountMinor) }
            e.shares.forEach { add(e.currency, it.personId, -it.amountMinor) }
        }
        for (s in settlements) {
            // The payer reduces what they owe; the receiver is owed less.
            add(s.currency, s.fromPersonId, s.amountMinor)
            add(s.currency, s.toPersonId, -s.amountMinor)
        }
        return result
    }

    /**
     * Who owes whom inside one expense. Debtors are matched to creditors in order, which is exact
     * (no rounding) and, for the usual single payer, is simply "everyone owes the payer their share".
     */
    fun expenseDebts(expense: SharedExpense): List<Debt> {
        val net = linkedMapOf<String, Long>()
        expense.payers.forEach { net[it.personId] = (net[it.personId] ?: 0L) + it.amountMinor }
        expense.shares.forEach { net[it.personId] = (net[it.personId] ?: 0L) - it.amountMinor }
        return matchGreedy(net, expense.currency, sortBySize = false)
    }

    /** A settlement from A to B cancels A's debt to B, i.e. it is a debt of B to A. */
    fun settlementDebt(s: Settlement) = Debt(s.toPersonId, s.fromPersonId, s.amountMinor, s.currency)

    /**
     * Balances between the owner and every other person, per currency.
     * Positive = that person owes the owner; negative = the owner owes them.
     */
    fun balancesWithSelf(
        selfId: String,
        expenses: List<SharedExpense>,
        settlements: List<Settlement>,
    ): Map<String, Map<String, Long>> {
        val result = mutableMapOf<String, MutableMap<String, Long>>()
        fun add(debt: Debt) {
            val (friend, sign) = when (selfId) {
                debt.creditorId -> debt.debtorId to 1L
                debt.debtorId -> debt.creditorId to -1L
                else -> return
            }
            val map = result.getOrPut(friend) { linkedMapOf() }
            map[debt.currency] = (map[debt.currency] ?: 0L) + sign * debt.amountMinor
        }
        expenses.forEach { e -> expenseDebts(e).forEach(::add) }
        settlements.forEach { add(settlementDebt(it)) }
        return result
    }

    /** Who owes whom, netted per pair of people and currency, without simplification. */
    fun pairwise(expenses: List<SharedExpense>, settlements: List<Settlement>): List<Debt> {
        val net = linkedMapOf<Triple<String, String, String>, Long>() // (a, b, currency) with a < b: + means a owes b
        fun add(d: Debt) {
            val (a, b, sign) = if (d.debtorId < d.creditorId) Triple(d.debtorId, d.creditorId, 1L) else Triple(d.creditorId, d.debtorId, -1L)
            val key = Triple(a, b, d.currency)
            net[key] = (net[key] ?: 0L) + sign * d.amountMinor
        }
        expenses.forEach { e -> expenseDebts(e).forEach(::add) }
        settlements.forEach { add(settlementDebt(it)) }
        return net.mapNotNull { (key, amount) ->
            val (a, b, currency) = key
            when {
                amount > 0 -> Debt(a, b, amount, currency)
                amount < 0 -> Debt(b, a, -amount, currency)
                else -> null
            }
        }
    }

    /** Totals of what others owe the owner and what the owner owes, per currency. */
    fun overall(balancesWithSelf: Map<String, Map<String, Long>>): Map<String, Pair<Long, Long>> {
        val result = mutableMapOf<String, Pair<Long, Long>>()
        balancesWithSelf.values.forEach { byCurrency ->
            byCurrency.forEach { (currency, amount) ->
                val (owed, owe) = result[currency] ?: (0L to 0L)
                result[currency] = if (amount >= 0) (owed + amount) to owe else owed to (owe - amount)
            }
        }
        return result
    }

    /**
     * Fewest-transfer plan that settles everyone's net balance: at most n − 1 transfers per
     * currency, and every person ends at exactly zero.
     */
    fun simplify(netByCurrency: Map<String, Map<String, Long>>): List<Debt> =
        netByCurrency.flatMap { (currency, net) -> matchGreedy(net, currency, sortBySize = true) }

    private fun matchGreedy(net: Map<String, Long>, currency: String, sortBySize: Boolean): List<Debt> {
        check(net.values.sum() == 0L) { "Balances do not add up to zero" }
        fun order(list: List<Pair<String, Long>>) =
            if (sortBySize) list.sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first }) else list
        val creditors = order(net.filter { it.value > 0 }.map { it.key to it.value }).toMutableList()
        val debtors = order(net.filter { it.value < 0 }.map { it.key to -it.value }).toMutableList()
        val debts = mutableListOf<Debt>()
        var ci = 0
        var di = 0
        while (ci < creditors.size && di < debtors.size) {
            val (creditor, credit) = creditors[ci]
            val (debtor, debt) = debtors[di]
            val amount = minOf(credit, debt)
            debts += Debt(debtor, creditor, amount, currency)
            creditors[ci] = creditor to credit - amount
            debtors[di] = debtor to debt - amount
            if (creditors[ci].second == 0L) ci++
            if (debtors[di].second == 0L) di++
        }
        return debts
    }

    /**
     * Current balance of each of the owner's accounts, in that account's currency:
     * opening balance ± personal transactions − shared expenses the owner paid from it
     * ± settlements that went through it.
     */
    fun accountBalances(
        accounts: List<Account>,
        transactions: List<Transaction>,
        expenses: List<SharedExpense>,
        settlements: List<Settlement>,
        selfId: String,
    ): Map<String, Long> {
        val balances = accounts.associate { it.id to it.openingBalanceMinor }.toMutableMap()
        fun add(id: String?, delta: Long) {
            if (id != null && id in balances) balances[id] = balances.getValue(id) + delta
        }
        for (t in transactions) {
            when (t.type) {
                TransactionType.INCOME -> add(t.accountId, t.amountMinor)
                TransactionType.EXPENSE -> add(t.accountId, -t.amountMinor)
                TransactionType.TRANSFER -> {
                    add(t.accountId, -t.amountMinor)
                    add(t.toAccountId, t.toAmountMinor ?: t.amountMinor)
                }
            }
        }
        for (e in expenses) {
            e.payers.filter { it.personId == selfId }.forEach { add(it.accountId, -it.amountMinor) }
        }
        for (s in settlements) {
            if (s.fromPersonId == selfId) add(s.accountId, -s.amountMinor)
            if (s.toPersonId == selfId) add(s.accountId, s.amountMinor)
        }
        return balances
    }

    /** The owner's own share of an expense: what counts as their spending in stats. */
    fun selfShare(expense: SharedExpense, selfId: String): Long =
        expense.shares.firstOrNull { it.personId == selfId }?.amountMinor ?: 0L

    fun selfPaid(expense: SharedExpense, selfId: String): Long =
        expense.payers.filter { it.personId == selfId }.sumOf { it.amountMinor }
}
