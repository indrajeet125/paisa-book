package com.example.expensetracker.ui.planning

import com.example.expensetracker.R
import com.example.expensetracker.domain.model.BudgetGroup
import com.example.expensetracker.domain.money.AmountExpression
import com.example.expensetracker.domain.money.Currencies
import com.example.expensetracker.domain.money.Money

/** Typed amount in minor units; a sum such as "120+45×2" is worked out exactly first. Null when invalid. */
internal fun parseAmount(text: String, currency: String): Long? {
    val plain = if (AmountExpression.hasOperator(text)) AmountExpression.evaluate(text, Currencies.minorDigits(currency)) ?: return null else text
    return Money.parse(plain, currency)
}

/** Display name of a budget group; null means "No group". */
fun budgetGroupLabel(group: BudgetGroup?): Int = when (group) {
    BudgetGroup.OBLIGATIONS -> R.string.bg_obligations
    BudgetGroup.TRUE_EXPENSES -> R.string.bg_true_expenses
    BudgetGroup.DEBT -> R.string.bg_debt
    BudgetGroup.GOALS -> R.string.bg_goals
    BudgetGroup.FUN -> R.string.bg_fun
    null -> R.string.bg_none
}
