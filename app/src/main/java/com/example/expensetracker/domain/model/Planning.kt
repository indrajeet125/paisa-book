package com.example.expensetracker.domain.model

/** Money put aside towards a target, e.g. "Bike ₹80,000 by December". Saved = sum of contributions. */
data class SavingsGoal(
    val id: String = newId(),
    val name: String,
    val targetMinor: Long,
    val currency: String,
    /** Optional target date; used to work out how much to save per month. */
    val deadline: Long? = null,
    val icon: String = "🎯",
    val archived: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

/** Money added to (positive) or taken out of (negative) a [SavingsGoal]. */
data class GoalContribution(
    val id: String = newId(),
    val goalId: String,
    val amountMinor: Long,
    val date: Long,
    val note: String = "",
    /** The owner's account the money came from or went back to; null when not tracked. */
    val accountId: String? = null,
    val createdAt: Long = 0,
)

/** A shopping list with an optional spending limit. */
data class ShoppingList(
    val id: String = newId(),
    val name: String,
    val budgetMinor: Long? = null,
    val currency: String,
    /** Buy everything by this time; null = no deadline. Added in schema v6. */
    val deadline: Long? = null,
    val archived: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

data class ShoppingItem(
    val id: String = newId(),
    val listId: String,
    val name: String,
    val quantity: Int = 1,
    /** Price per unit; null when not known yet. */
    val priceMinor: Long? = null,
    val done: Boolean = false,
    val position: Int = 0,
)

/** "Was it worth it?" rating of an expense. */
enum class Worth { WORTH_IT, OKAY, REGRET }

/** YNAB-style grouping of categories for budgeting. */
enum class BudgetGroup { OBLIGATIONS, TRUE_EXPENSES, DEBT, GOALS, FUN }
