package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Budget
import com.example.expensetracker.domain.model.BudgetGroup
import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.money.CurrencyConverter
import com.example.expensetracker.domain.money.ExchangeRate
import com.example.expensetracker.domain.money.allocate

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
            val category = ledger.category(b.categoryId)
            val spent = when {
                b.categoryId == null -> Reports.totals(entries, b.currency, rates).expenseMinor
                // A subcategory budget counts only that subcategory.
                category?.parentId != null -> subcategorySpent(ledger, entries, category.parentId, category.id, b.currency, rates)
                else -> Reports.categoryTotals(ledger, entries, CategoryKind.EXPENSE, b.currency, rates)
                    .firstOrNull { it.category?.id == b.categoryId }?.amountMinor ?: 0L
            }
            BudgetProgress(b, spent)
        }.sortedWith(compareBy({ it.budget.categoryId != null }, { -it.fraction }))

    private fun subcategorySpent(ledger: Ledger, entries: List<Entry>, mainId: String, subId: String, currency: String, rates: List<ExchangeRate>): Long =
        Reports.entriesOfCategory(ledger, entries, CategoryKind.EXPENSE, mainId, subId).sumOf { e ->
            CurrencyConverter.convert(Reports.categoryAmount(e, CategoryKind.EXPENSE)?.second ?: 0L, e.currency, currency, rates) ?: 0L
        }

    /**
     * One bar per category for the "budget vs spent" chart, largest spending first: each main
     * category (or, with [bySubcategory], each subcategory, plus spending filed on a main category
     * itself) that has spending or a budget. Budgets in another currency are converted where a
     * rate exists, otherwise the bar has no budget line.
     */
    fun vsSpent(
        ledger: Ledger,
        entries: List<Entry>,
        budgets: List<Budget>,
        currency: String,
        rates: List<ExchangeRate>,
        bySubcategory: Boolean,
    ): List<BudgetBar> {
        val spent = linkedMapOf<String, Long>()
        if (bySubcategory) {
            Reports.categoryTotals(ledger, entries, CategoryKind.EXPENSE, currency, rates).mapNotNull { it.category }.forEach { main ->
                Reports.subcategoryTotals(ledger, entries, CategoryKind.EXPENSE, main.id, currency, rates).forEach { t ->
                    spent[t.category?.id ?: main.id] = t.amountMinor
                }
            }
        } else {
            Reports.categoryTotals(ledger, entries, CategoryKind.EXPENSE, currency, rates).forEach { t -> t.category?.let { spent[it.id] = t.amountMinor } }
        }
        val budgetOf = budgets.filter { it.categoryId != null }.associate { b ->
            b.categoryId!! to CurrencyConverter.convert(b.amountMinor, b.currency, currency, rates)
        }
        // Categories at this level that have a budget but no spending still get a (empty) bar.
        val budgetedHere = budgetOf.keys.filter { id -> ledger.category(id)?.let { (it.parentId != null) == bySubcategory } == true }
        return (spent.keys + budgetedHere).distinct().mapNotNull { id ->
            val category = ledger.category(id) ?: return@mapNotNull null
            // By subcategory, a main category's bar is only what was filed on it directly; its
            // budget covers all its subcategories, so no budget line is drawn there.
            BudgetBar(category, spent[id] ?: 0L, if (bySubcategory && category.parentId == null) null else budgetOf[id])
        }.sortedByDescending { it.spentMinor }
    }
}

/** A bar of the "budget vs spent" chart; [budgetMinor] is null when the category has no budget. */
data class BudgetBar(val category: Category, val spentMinor: Long, val budgetMinor: Long?) {
    val overMinor get() = budgetMinor?.let { (spentMinor - it).coerceAtLeast(0) } ?: 0L
}

/** Spending of one budget group (null = categories without a group). */
data class GroupTotal(val group: BudgetGroup?, val amountMinor: Long, val percentBp: Int)

/** The budgets of one budget group, with their sums when they share a currency. */
data class BudgetGroupSection(val group: BudgetGroup?, val budgets: List<BudgetProgress>) {
    private val currencies get() = budgets.map { it.budget.currency }.distinct()
    /** Currency of the subtotal, or null when the budgets mix currencies (no subtotal then). */
    val currency: String? get() = currencies.singleOrNull()
    val limitMinor: Long get() = budgets.sumOf { it.budget.amountMinor }
    val spentMinor: Long get() = budgets.sumOf { it.spentMinor }
}

object BudgetGroups {
    /** Group of a category: a subcategory follows its main category. */
    fun groupOf(ledger: Ledger, categoryId: String?): BudgetGroup? = ledger.rootCategory(categoryId)?.budgetGroup

    /**
     * Category budgets sorted into their budget groups (in the groups' fixed order, ungrouped
     * last). The overall budget (no category) is not part of any group.
     */
    fun sections(ledger: Ledger, progress: List<BudgetProgress>): List<BudgetGroupSection> {
        val byGroup = progress.filter { it.budget.categoryId != null }.groupBy { groupOf(ledger, it.budget.categoryId) }
        return (BudgetGroup.entries + listOf<BudgetGroup?>(null))
            .mapNotNull { g -> byGroup[g]?.let { BudgetGroupSection(g, it) } }
    }

    /** Spending per budget group in [currency], largest first, percentages adding up to exactly 100 %. */
    fun totals(ledger: Ledger, entries: List<Entry>, currency: String, rates: List<ExchangeRate>): List<GroupTotal> {
        val sums = linkedMapOf<BudgetGroup?, Long>()
        Reports.categoryTotals(ledger, entries, CategoryKind.EXPENSE, currency, rates).forEach { t ->
            val g = t.category?.budgetGroup
            sums[g] = (sums[g] ?: 0L) + t.amountMinor
        }
        val sorted = sums.entries.filter { it.value > 0 }.sortedByDescending { it.value }
        if (sorted.isEmpty()) return emptyList()
        val percents = allocate(10_000, sorted.map { it.value })
        return sorted.mapIndexed { i, (g, amount) -> GroupTotal(g, amount, percents[i].toInt()) }
    }
}
