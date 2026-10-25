package com.example.expensetracker.data.backup

import com.example.expensetracker.data.prefs.AppSettings
import com.example.expensetracker.data.db.AccountEntity
import com.example.expensetracker.data.db.ActivityEntity
import com.example.expensetracker.data.db.BookmarkEntity
import com.example.expensetracker.data.db.BudgetEntity
import com.example.expensetracker.data.db.CategoryEntity
import com.example.expensetracker.data.db.CommentEntity
import com.example.expensetracker.data.db.ExpensePayerEntity
import com.example.expensetracker.data.db.ExpenseShareEntity
import com.example.expensetracker.data.db.GoalContributionEntity
import com.example.expensetracker.data.db.GroupEntity
import com.example.expensetracker.data.db.GroupMemberEntity
import com.example.expensetracker.data.db.PersonEntity
import com.example.expensetracker.data.db.RecurringRuleEntity
import com.example.expensetracker.data.db.SavingsGoalEntity
import com.example.expensetracker.data.db.SettlementEntity
import com.example.expensetracker.data.db.SharedExpenseEntity
import com.example.expensetracker.data.db.ShoppingItemEntity
import com.example.expensetracker.data.db.ShoppingListEntity
import com.example.expensetracker.data.db.TransactionEntity
import kotlinx.serialization.Serializable

/**
 * Every row of every table, including soft-deleted ledger records (so undo history survives a move).
 * Lists added in later schema versions default to empty, so older backups still decode.
 */
@Serializable
data class BackupData(
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val people: List<PersonEntity> = emptyList(),
    val groups: List<GroupEntity> = emptyList(),
    val groupMembers: List<GroupMemberEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val expenses: List<SharedExpenseEntity> = emptyList(),
    val payers: List<ExpensePayerEntity> = emptyList(),
    val shares: List<ExpenseShareEntity> = emptyList(),
    val settlements: List<SettlementEntity> = emptyList(),
    // Schema v3
    val budgets: List<BudgetEntity> = emptyList(),
    val recurringRules: List<RecurringRuleEntity> = emptyList(),
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val comments: List<CommentEntity> = emptyList(),
    val activity: List<ActivityEntity> = emptyList(),
    // Schema v5
    val savingsGoals: List<SavingsGoalEntity> = emptyList(),
    val goalContributions: List<GoalContributionEntity> = emptyList(),
    val shoppingLists: List<ShoppingListEntity> = emptyList(),
    val shoppingItems: List<ShoppingItemEntity> = emptyList(),
) {
    fun counts(): Map<String, Int> = linkedMapOf(
        "accounts" to accounts.size,
        "categories" to categories.size,
        "people" to people.size,
        "groups" to groups.size,
        "transactions" to transactions.count { it.deletedAt == null },
        "sharedExpenses" to expenses.count { it.deletedAt == null },
        "settlements" to settlements.count { it.deletedAt == null },
        "budgets" to budgets.size,
        "recurringRules" to recurringRules.size,
        "templates" to bookmarks.size,
        "savingsGoals" to savingsGoals.size,
        "shoppingLists" to shoppingLists.size,
    )

    /** File names of receipt photos referenced by any entry. */
    fun receiptNames(): Set<String> =
        (transactions.mapNotNull { it.receiptPath } + expenses.mapNotNull { it.receiptPath }).toSet()
}

@Serializable
data class BackupRate(val from: String, val to: String, val rate: String, val enteredAt: Long)

@Serializable
data class BackupSettings(
    val mainCurrency: String,
    val rates: List<BackupRate> = emptyList(),
    // Added in 3.3.0; older backups have none.
    val splitPresets: List<AppSettings.StoredPreset> = emptyList(),
    val loyaltyCards: List<AppSettings.StoredCard> = emptyList(),
)

/** `data.json` inside the backup. */
@Serializable
data class BackupPayload(val settings: BackupSettings, val data: BackupData)

/** `manifest.json` inside the backup ZIP. Always readable, even when the content is encrypted. */
@Serializable
data class BackupManifest(
    val format: Int,
    val schemaVersion: Int,
    val appVersion: String,
    val createdAt: Long,
    val deviceLabel: String,
    val counts: Map<String, Int>,
    val dataSha256: String,
    val encrypted: Boolean = false,
    /** Hex; present when [encrypted]. */
    val salt: String? = null,
    val iv: String? = null,
    val iterations: Int = 0,
    val receiptCount: Int = 0,
)

enum class ImportMode { REPLACE, MERGE }
