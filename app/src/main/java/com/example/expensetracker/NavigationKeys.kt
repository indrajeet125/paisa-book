package com.example.expensetracker

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object Main : NavKey

/** Edit [id], or add a new one (prefilled from the template [templateId] when given). */
@Serializable data class EditTransaction(val id: String? = null, val templateId: String? = null) : NavKey

@Serializable data class EditAccount(val id: String? = null) : NavKey

@Serializable data class AccountDetail(val id: String) : NavKey

@Serializable data class EditExpense(val id: String? = null, val groupId: String? = null, val friendId: String? = null) : NavKey

@Serializable data class ExpenseDetail(val id: String) : NavKey

@Serializable data class FriendDetail(val id: String) : NavKey

@Serializable data class GroupDetail(val id: String) : NavKey

@Serializable data class EditGroup(val id: String? = null) : NavKey

/** Record a payment; all fields are optional prefills. [loan] opens it as "Lend" or "Borrow" money. */
@Serializable
data class SettleUp(
    val fromId: String? = null,
    val toId: String? = null,
    val groupId: String? = null,
    val amountMinor: Long = 0,
    val currency: String? = null,
    val loan: LoanKind? = null,
) : NavKey

/** Direction of a loan recorded through [SettleUp]: money you give, or money you receive. */
enum class LoanKind { LEND, BORROW }

@Serializable data object Search : NavKey

@Serializable data object ActivityFeed : NavKey

@Serializable data object RecurringAndTemplates : NavKey

@Serializable data object ManageCategories : NavKey
