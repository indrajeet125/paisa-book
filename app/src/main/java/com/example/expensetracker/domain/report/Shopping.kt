package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.ShoppingItem
import com.example.expensetracker.domain.model.ShoppingList
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.model.Worth
import com.example.expensetracker.domain.money.CurrencyConverter
import com.example.expensetracker.domain.money.ExchangeRate
import java.math.BigInteger

/** Totals of a shopping list. Items without a price are counted in [unpriced] and add nothing. */
data class ShoppingSummary(
    val list: ShoppingList,
    val itemCount: Int,
    val doneCount: Int,
    /** Price × quantity of every priced item. */
    val totalMinor: Long,
    /** Of that, the items already ticked off. */
    val boughtMinor: Long,
    val unpriced: Int,
) {
    val toBuyMinor get() = totalMinor - boughtMinor
    /** Budget minus the whole list; negative when the list costs more than the budget. */
    val budgetLeftMinor: Long? get() = list.budgetMinor?.let { it - totalMinor }
    val overBudget get() = (budgetLeftMinor ?: 0L) < 0
    val allDone get() = itemCount > 0 && doneCount == itemCount
}

object Shopping {
    /** Price × quantity, or null without a price. Throws instead of wrapping around on absurd numbers. */
    fun lineTotal(item: ShoppingItem): Long? = item.priceMinor?.let { Math.multiplyExact(it, item.quantity.toLong()) }

    fun summary(list: ShoppingList, items: List<ShoppingItem>): ShoppingSummary {
        val own = items.filter { it.listId == list.id }
        var total = 0L
        var bought = 0L
        for (item in own) {
            val line = lineTotal(item) ?: continue
            total = Math.addExact(total, line)
            if (item.done) bought = Math.addExact(bought, line)
        }
        return ShoppingSummary(list, own.size, own.count { it.done }, total, bought, own.count { it.priceMinor == null })
    }

    /** Items in shopping order: still to buy first, then by position. */
    fun ordered(items: List<ShoppingItem>): List<ShoppingItem> = items.sortedWith(compareBy({ it.done }, { it.position }, { it.name.lowercase() }))
}

/** "Was it worth it?" over a period: rated spending by answer, and a 0–100 % score. */
data class WorthSummary(
    val worthItMinor: Long,
    val okayMinor: Long,
    val regretMinor: Long,
    /** Expenses not rated yet. */
    val unrated: Int,
) {
    val ratedMinor get() = worthItMinor + okayMinor + regretMinor
    /**
     * Money-weighted score in basis points: worth it counts fully, okay half, regret not at all,
     * so ₹900 worth it and ₹100 regretted scores 90 %. Null when nothing is rated.
     */
    val scoreBp: Int?
        get() {
            val rated = ratedMinor
            if (rated <= 0) return null
            // (2·worth + okay) / (2·rated) × 10 000, rounded half-up, in exact integers.
            val numerator = (BigInteger.valueOf(worthItMinor) * BigInteger.valueOf(2) + BigInteger.valueOf(okayMinor)) *
                BigInteger.valueOf(10_000)
            val denominator = BigInteger.valueOf(rated) * BigInteger.valueOf(2)
            return ((numerator * BigInteger.valueOf(2) + denominator) / (denominator * BigInteger.valueOf(2))).toInt()
        }
}

object WorthScores {
    /** Personal expenses in [entries], converted to [currency] where a rate exists (others are skipped). */
    fun of(entries: List<Entry>, currency: String, rates: List<ExchangeRate>): WorthSummary {
        var worthIt = 0L
        var okay = 0L
        var regret = 0L
        var unrated = 0
        for (e in entries) {
            val t = (e as? Entry.Personal)?.transaction ?: continue
            if (t.type != TransactionType.EXPENSE) continue
            val minor = CurrencyConverter.convert(t.amountMinor, t.currency, currency, rates) ?: continue
            when (t.worth) {
                Worth.WORTH_IT -> worthIt += minor
                Worth.OKAY -> okay += minor
                Worth.REGRET -> regret += minor
                null -> unrated++
            }
        }
        return WorthSummary(worthIt, okay, regret, unrated)
    }
}

/** Where a shopping list stands against its deadline. */
enum class DeadlineStatus { NONE, DONE, ON_TIME, DUE_SOON, MISSED }

object ShoppingDeadlines {
    /** The "due soon" reminder fires this long before the deadline. */
    const val REMIND_BEFORE_MS = 5 * 60_000L

    /** Shown as "due soon" this long before the deadline. */
    private const val SOON_MS = 24 * 60 * 60_000L

    fun status(summary: ShoppingSummary, now: Long): DeadlineStatus {
        val deadline = summary.list.deadline ?: return DeadlineStatus.NONE
        return when {
            summary.allDone -> DeadlineStatus.DONE
            now > deadline -> DeadlineStatus.MISSED
            deadline - now <= SOON_MS -> DeadlineStatus.DUE_SOON
            else -> DeadlineStatus.ON_TIME
        }
    }

    /** Reminder moments for a deadline: 5 minutes before it, and at it (missed). */
    fun reminderTimes(deadline: Long): List<Long> = listOf(deadline - REMIND_BEFORE_MS, deadline)

    /** True when a reminder for [summary] should still be shown: a deadline, items left to buy, not archived. */
    fun needsReminder(summary: ShoppingSummary): Boolean =
        summary.list.deadline != null && !summary.list.archived && summary.doneCount < summary.itemCount
}
