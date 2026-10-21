package com.example.expensetracker.i18n

import android.content.Context
import android.content.res.Resources
import com.example.expensetracker.R
import com.example.expensetracker.domain.report.Ledger

/**
 * Built-in names are stored in English in the database (so backups are language-neutral) and are
 * translated only for display. Names the user typed themselves are never changed.
 */
object DefaultNames {
    private val categories = mapOf(
        "food" to R.string.cat_food,
        "groceries" to R.string.cat_groceries,
        "eating out" to R.string.cat_eating_out,
        "milk" to R.string.cat_milk,
        "water" to R.string.cat_water,
        "transport" to R.string.cat_transport,
        "auto" to R.string.cat_auto,
        "bus" to R.string.cat_bus,
        "fuel" to R.string.cat_fuel,
        "cab" to R.string.cat_cab,
        "shopping" to R.string.cat_shopping,
        "bills" to R.string.cat_bills,
        "electricity" to R.string.cat_electricity,
        "mobile" to R.string.cat_mobile,
        "internet" to R.string.cat_internet,
        "rent" to R.string.cat_rent,
        "health" to R.string.cat_health,
        "entertainment" to R.string.cat_entertainment,
        "education" to R.string.cat_education,
        "other" to R.string.cat_other,
        "salary" to R.string.cat_salary,
        "business" to R.string.cat_business,
        "gift" to R.string.cat_gift,
        "interest" to R.string.cat_interest,
        "loan" to R.string.cat_loan,
    )

    private val accountGroups = mapOf(
        "cash" to R.string.group_cash,
        "accounts" to R.string.group_accounts,
        "card" to R.string.group_card,
        "savings" to R.string.group_savings,
        "other" to R.string.group_other,
    )

    fun category(res: Resources, name: String): String =
        categories[name.trim().lowercase()]?.let(res::getString) ?: name

    fun accountGroup(res: Resources, name: String): String =
        accountGroups[name.trim().lowercase()]?.let(res::getString) ?: name

    /** A copy of [ledger] with built-in names shown in the language of [context]. */
    fun localize(ledger: Ledger, context: Context): Ledger {
        val you = context.getString(R.string.you)
        return ledger.copy(
            people = ledger.people.map { if (it.isSelf) it.copy(name = you) else it },
            categories = ledger.categories.map { it.copy(name = category(context.resources, it.name)) },
            accounts = ledger.accounts.map { it.copy(groupName = accountGroup(context.resources, it.groupName)) },
        )
    }
}
