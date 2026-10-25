package com.example.expensetracker

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object Main : NavKey

/** Edit [id]; or add a new entry, optionally prefilled from a template or as a copy of [copyOf]. */
@Serializable data class EditTransaction(
    val id: String? = null,
    val templateId: String? = null,
    val copyOf: String? = null,
    /** A payment from the auto-capture list; it is marked as added once the entry is saved. */
    val captureId: String? = null,
    /** Amount to start with, as typed (e.g. a calculator result). */
    val amount: String? = null,
    /** Start as a transfer into this account, e.g. paying a credit-card bill. */
    val transferTo: String? = null,
) : NavKey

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

/** Stats for one main category: subcategory split, past months graph, entries. [month] = any time in the month. */
@Serializable data class CategoryDetail(val categoryId: String, val income: Boolean, val month: Long) : NavKey

@Serializable data object Search : NavKey

@Serializable data object ActivityFeed : NavKey

@Serializable data object RecurringAndTemplates : NavKey

@Serializable data object ManageCategories : NavKey

@Serializable data object SavingsGoals : NavKey

@Serializable data class GoalDetail(val id: String) : NavKey

@Serializable data object ShoppingLists : NavKey

@Serializable data class ShoppingListDetail(val id: String) : NavKey

/** PDF report and Excel export. */
@Serializable data object ExportReports : NavKey

/** What the app can do (More → ✨). */
@Serializable data object AppFeatures : NavKey

/** Help: frequently asked questions. */
@Serializable data object HelpFaq : NavKey

/** What a shared message turned into, shown at the top of the review list. */
enum class CaptureNotice { ADDED, DUPLICATE, NOT_PAYMENT }

/** Auto-capture: settings, paste a bank SMS, and payments waiting to be added or ignored. */
@Serializable data class CaptureReview(val notice: CaptureNotice? = null) : NavKey

/** Stand-alone calculator (More → 🖩); its result can start a new expense. */
@Serializable data object Calculator : NavKey

/** One bill split into lines with their own categories; one expense per line. */
@Serializable data object ItemizedBillEntry : NavKey

/** Import a bank statement or another app's export (CSV). */
@Serializable data object ImportCsv : NavKey

/** Purchases under warranty and loyalty cards (More → 📜). */
@Serializable data object WarrantiesAndCards : NavKey
