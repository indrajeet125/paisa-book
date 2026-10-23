package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.money.CurrencyConverter
import com.example.expensetracker.domain.money.ExchangeRate

/** An account and its balance at the end of a report period (in the account's own currency). */
data class AccountBalance(val account: Account, val balanceMinor: Long, val convertedMinor: Long?)

/** Everything a PDF or Excel report shows for one period. Amounts are in [currency] unless said otherwise. */
data class PeriodReport(
    val from: Long,
    /** Exclusive end. */
    val to: Long,
    val currency: String,
    val totals: Totals,
    val expenses: List<CategoryTotal>,
    val income: List<CategoryTotal>,
    /** One row per month (or part of a month) in the period. */
    val months: List<CashFlowRow>,
    val accounts: List<AccountBalance>,
    /** Oldest first, as a statement reads. */
    val entries: List<Entry>,
    val worth: WorthSummary,
) {
    val savingsRateBp: Int? get() = Insights.ratioBp(totals.netMinor, totals.incomeMinor)
}

object PeriodReports {
    /**
     * Builds the report for [from, to). [monthStarts] are the month boundaries inside the period
     * (the UI's calendar); they are clipped to the period so the first and last rows can be part
     * months. Balances are as they stood at the period's end, or at [now] if that is earlier.
     */
    fun build(
        ledger: Ledger,
        from: Long,
        to: Long,
        monthStarts: List<Long>,
        currency: String,
        rates: List<ExchangeRate>,
        now: Long,
    ): PeriodReport {
        require(to > from) { "The period must not be empty" }
        val entries = Reports.entries(ledger, from, to)
        val bounds = (listOf(from) + monthStarts.filter { it > from && it < to } + to).distinct().sorted()
        val at = minOf(to, now)
        val past = ledger.copy(
            transactions = ledger.transactions.filter { it.date < at },
            expenses = ledger.expenses.filter { it.date < at },
            settlements = ledger.settlements.filter { it.date < at },
        )
        val balances = past.accountBalances()
        return PeriodReport(
            from = from,
            to = to,
            currency = currency,
            totals = Reports.totals(entries, currency, rates),
            expenses = Reports.categoryTotals(ledger, entries, CategoryKind.EXPENSE, currency, rates),
            income = Reports.categoryTotals(ledger, entries, CategoryKind.INCOME, currency, rates),
            months = Insights.cashFlow(ledger, bounds, currency, rates),
            accounts = ledger.accounts.filter { !it.archived }.sortedBy { it.sortOrder }.map { a ->
                val balance = balances[a.id] ?: 0L
                AccountBalance(a, balance, CurrencyConverter.convert(balance, a.currency, currency, rates))
            },
            entries = entries.sortedBy { it.date },
            worth = WorthScores.of(entries, currency, rates),
        )
    }
}
