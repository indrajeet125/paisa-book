package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType

/** One line of a bill paid in one go: what it was, how much, and its category. */
data class BillLine(val name: String, val amountMinor: Long, val categoryId: String?)

/**
 * A personal bill split into lines with different categories (rice → Groceries, soap →
 * Household). Each line becomes its own expense with the same date and account, so stats and
 * budgets see every category; the shop goes in the description and all lines share a tag.
 */
object ItemizedBill {

    /** Problems that stop saving, or empty when the bill can be saved. */
    fun problems(lines: List<BillLine>): List<Problem> = buildList {
        if (lines.isEmpty()) add(Problem.NO_LINES)
        if (lines.any { it.amountMinor <= 0 }) add(Problem.AMOUNT)
        if (lines.any { it.categoryId == null }) add(Problem.CATEGORY)
    }

    enum class Problem { NO_LINES, AMOUNT, CATEGORY }

    fun total(lines: List<BillLine>): Long = lines.sumOf { it.amountMinor }

    /** The expenses to save; [shop] is the description of each, [tag] links them. */
    fun entries(lines: List<BillLine>, shop: String, date: Long, accountId: String, currency: String, tag: String): List<Transaction> {
        require(problems(lines).isEmpty()) { "Bill is not complete" }
        return lines.map { line ->
            Transaction(
                type = TransactionType.EXPENSE, amountMinor = line.amountMinor, currency = currency, date = date,
                accountId = accountId, categoryId = line.categoryId, note = line.name.trim().ifEmpty { shop.trim() },
                description = shop.trim(), tags = listOf(tag),
            )
        }
    }
}
