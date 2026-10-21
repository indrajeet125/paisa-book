package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.money.CurrencyConverter
import com.example.expensetracker.domain.money.ExchangeRate

/**
 * Time series for charts. Period boundaries are passed in by the caller (the UI knows the
 * calendar), so this stays pure and testable: `boundaries` of size n + 1 describe n periods
 * [boundaries[i], boundaries[i + 1]).
 */
object Trends {

    /** Income and spending per period, in [currency]. */
    fun periodTotals(ledger: Ledger, boundaries: List<Long>, currency: String, rates: List<ExchangeRate>): List<Totals> {
        require(boundaries.size >= 2) { "Need at least one period" }
        val all = Reports.entries(ledger, boundaries.first(), boundaries.last())
        return boundaries.zipWithNext { from, to ->
            Reports.totals(all.filter { it.date in from until to }, currency, rates)
        }
    }

    /** Running total of spending at the end of each period (e.g. each day of a month). */
    fun cumulativeSpending(ledger: Ledger, boundaries: List<Long>, currency: String, rates: List<ExchangeRate>): List<Long> {
        var running = 0L
        return periodTotals(ledger, boundaries, currency, rates).map { running += it.expenseMinor; running }
    }

    /**
     * Sum of the included, non-archived account balances as they stood just before [at], in
     * [currency]. Accounts in a currency without a manual rate are skipped.
     */
    fun balanceAt(ledger: Ledger, at: Long, currency: String, rates: List<ExchangeRate>): Long {
        val past = ledger.copy(
            transactions = ledger.transactions.filter { it.date < at },
            expenses = ledger.expenses.filter { it.date < at },
            settlements = ledger.settlements.filter { it.date < at },
        )
        val balances = past.accountBalances()
        return ledger.accounts.filter { it.includeInTotals && !it.archived }.sumOf { account ->
            CurrencyConverter.convert(balances[account.id] ?: 0L, account.currency, currency, rates) ?: 0L
        }
    }
}
