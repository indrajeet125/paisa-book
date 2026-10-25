package com.example.expensetracker.domain.model

import java.util.UUID

/**
 * Domain models. All money is in integer minor units (paise, cents) together with an ISO-4217
 * currency code. Ids are UUID strings so records stay unique across devices (needed for
 * merge-import of backups).
 */

fun newId(): String = UUID.randomUUID().toString()

enum class AccountType { CASH, BANK, CARD, SAVINGS, OTHER }

data class Account(
    val id: String = newId(),
    val name: String,
    val type: AccountType = AccountType.CASH,
    /** Heading the account is listed under on the Accounts tab, e.g. "Cash" or "Accounts". */
    val groupName: String = defaultGroupName(type),
    val currency: String = "INR",
    val openingBalanceMinor: Long = 0,
    val includeInTotals: Boolean = true,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
    val icon: String = "💵",
    val color: Int = 0xFF2196F3.toInt(),
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
) {
    companion object {
        fun defaultGroupName(type: AccountType): String = when (type) {
            AccountType.CASH -> "Cash"
            AccountType.BANK -> "Accounts"
            AccountType.CARD -> "Card"
            AccountType.SAVINGS -> "Savings"
            AccountType.OTHER -> "Other"
        }
    }
}

enum class CategoryKind { INCOME, EXPENSE }

data class Category(
    val id: String = newId(),
    val name: String,
    val kind: CategoryKind,
    /** null = main category, otherwise the id of its parent. */
    val parentId: String? = null,
    val icon: String = "📦",
    /** ARGB colour chosen by the user, or 0 for an automatic chart colour. */
    val color: Int = 0,
    val sortOrder: Int = 0,
    /** Budget group (bills, occasional, debt, savings, fun); null = not grouped. Added in schema v5. */
    val budgetGroup: BudgetGroup? = null,
)

enum class TransactionType { INCOME, EXPENSE, TRANSFER }

/** A personal ledger entry on one of the user's own accounts. */
data class Transaction(
    val id: String = newId(),
    val type: TransactionType,
    val amountMinor: Long,
    val currency: String,
    val date: Long,
    val accountId: String,
    /** Transfer target; null for income and expense. */
    val toAccountId: String? = null,
    /** Amount credited to [toAccountId] when the two accounts use different currencies. */
    val toAmountMinor: Long? = null,
    /** Required for income and expense, null for transfers. */
    val categoryId: String? = null,
    val note: String = "",
    val description: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val deletedAt: Long? = null,
    /** File name of an attached photo in the app's private `receipts` folder. */
    val receiptPath: String? = null,
    /** "Was it worth it?" rating of an expense; null = not rated. Added in schema v5. */
    val worth: Worth? = null,
    /** Labels such as "trip" or "office", stored lower-case without "#". Added in schema v8. */
    val tags: List<String> = emptyList(),
    /** For an income that is a refund: the expense it refunds. Added in schema v8. */
    val refundOfId: String? = null,
    /** Last day an expense is under warranty (end of that day); null = none. Added in schema v8. */
    val warrantyUntil: Long? = null,
)

/** A locally managed friend. Not a synced user; exactly one person is the device owner ([isSelf]). */
data class Person(
    val id: String = newId(),
    val name: String,
    val phone: String? = null,
    val email: String? = null,
    val isSelf: Boolean = false,
    val archived: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

data class FriendGroup(
    val id: String = newId(),
    val name: String,
    val type: String = "OTHER",
    val simplifyDebts: Boolean = true,
    val defaultCurrency: String = "INR",
    val memberIds: List<String> = emptyList(),
    val archived: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

enum class SplitType { EQUAL, EXACT, PERCENT, SHARES, ADJUSTMENT, ITEMIZED }

/** One line of an itemized bill, shared equally by [personIds]. */
data class SplitItem(val name: String, val amountMinor: Long, val personIds: List<String>)

/** Who paid how much. [accountId] is set only when the payer is the device owner. */
data class ExpensePayer(
    val personId: String,
    val amountMinor: Long,
    val accountId: String? = null,
)

/**
 * A participant's share. [amountMinor] is the computed result; the other fields keep the user's
 * original input so the edit screen can reopen it unchanged.
 */
data class ExpenseShare(
    val personId: String,
    val amountMinor: Long,
    val weight: Int? = null,
    /** Percentage in basis points (100% = 10_000). */
    val percentBp: Int? = null,
    val adjustmentMinor: Long? = null,
)

/** An expense shared with friends. */
data class SharedExpense(
    val id: String = newId(),
    val description: String,
    val totalMinor: Long,
    val currency: String,
    val date: Long,
    /** null = non-group expense between friends. */
    val groupId: String? = null,
    val categoryId: String? = null,
    val notes: String = "",
    val splitType: SplitType = SplitType.EQUAL,
    val receiptPath: String? = null,
    val payers: List<ExpensePayer>,
    val shares: List<ExpenseShare>,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val deletedAt: Long? = null,
    /** Line items when [splitType] is ITEMIZED (each item split among its own people). */
    val items: List<SplitItem> = emptyList(),
    /** Tax, tip or service charge (negative for a discount) shared in proportion to the items. */
    val extraMinor: Long = 0,
)

/** A repayment from one person to another. [accountId] is the owner's account it moved through. */
data class Settlement(
    val id: String = newId(),
    val fromPersonId: String,
    val toPersonId: String,
    val amountMinor: Long,
    val currency: String,
    val date: Long,
    val groupId: String? = null,
    val accountId: String? = null,
    val note: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val deletedAt: Long? = null,
    // Loans (schema v5): money lent or borrowed rather than a repayment.
    val isLoan: Boolean = false,
    /** When a loan should be repaid; null = no due date. */
    val dueAt: Long? = null,
    /** Simple yearly interest in basis points (1250 = 12.5 %); 0 = interest-free. */
    val interestBp: Int = 0,
)
