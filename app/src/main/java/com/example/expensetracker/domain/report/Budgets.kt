package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Budget
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.money.ExchangeRate

data class BudgetProgress(val budget: Budget, val spentMinor: Long) {
    val remainingMinor get() = budget.amountMinor - spentMinor
    val over get() = spentMinor > budget.amountMinor
    /** 0..1 for a progress bar. */
    val fraction: Float get() = if (budget.amountMinor <= 0) 1f else (spentMinor.toFloat() / budget.amountMinor).coerceIn(0f, 1f)
}

object Budgets {
    /**
     * Spending against each budget for [entries] (normally one month). A category budget counts
     * that main category and its subcategories; the total budget (categoryId null) counts all
     * spending. Amounts are converted to each budget's currency with manual rates where needed.
     */
    fun progress(ledger: Ledger, entries: List<Entry>, budgets: List<Budget>, rates: List<ExchangeRate>): List<BudgetProgress> =
        budgets.map { b ->
            val spent = if (b.categoryId == null) {
                Reports.totals(entries, b.currency, rates).expenseMinor
            } else {
                Reports.categoryTotals(ledger, entries, CategoryKind.EXPENSE, b.currency, rates)
                    .firstOrNull { it.category?.id == b.categoryId }?.amountMinor ?: 0L
            }
            BudgetProgress(b, spent)
        }.sortedWith(compareBy({ it.budget.categoryId != null }, { -it.fraction }))
}
