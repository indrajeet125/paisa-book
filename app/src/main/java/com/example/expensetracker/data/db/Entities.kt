package com.example.expensetracker.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.ForeignKey.Companion.CASCADE
import androidx.room.ForeignKey.Companion.RESTRICT
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.expensetracker.domain.model.AccountType
import com.example.expensetracker.domain.model.BudgetGroup
import com.example.expensetracker.domain.model.CaptureStatus
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.Frequency
import com.example.expensetracker.domain.model.SplitType
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.model.Worth
import kotlinx.serialization.Serializable

// Ledger rows reference accounts, categories and people with RESTRICT so money can never be
// silently orphaned. Child rows of an expense or group are removed with their parent (CASCADE).

@Entity(tableName = "account")
@Serializable
data class AccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: AccountType,
    val groupName: String,
    val currency: String,
    val openingBalanceMinor: Long,
    val includeInTotals: Boolean,
    val archived: Boolean,
    val sortOrder: Int,
    val icon: String,
    val color: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "category",
    foreignKeys = [ForeignKey(CategoryEntity::class, ["id"], ["parentId"], onDelete = RESTRICT)],
    indices = [Index("parentId")],
)
@Serializable
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: CategoryKind,
    val parentId: String?,
    val icon: String,
    val color: Int,
    val sortOrder: Int,
    // Added in schema v5.
    val budgetGroup: BudgetGroup? = null,
)

@Entity(tableName = "person")
@Serializable
data class PersonEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String?,
    val email: String?,
    val isSelf: Boolean,
    val archived: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "friend_group")
@Serializable
data class GroupEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val simplifyDebts: Boolean,
    val defaultCurrency: String,
    val archived: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "group_member",
    primaryKeys = ["groupId", "personId"],
    foreignKeys = [
        ForeignKey(GroupEntity::class, ["id"], ["groupId"], onDelete = CASCADE),
        ForeignKey(PersonEntity::class, ["id"], ["personId"], onDelete = RESTRICT),
    ],
    indices = [Index("personId")],
)
@Serializable
data class GroupMemberEntity(
    val groupId: String,
    val personId: String,
)

@Entity(
    tableName = "txn",
    foreignKeys = [
        ForeignKey(AccountEntity::class, ["id"], ["accountId"], onDelete = RESTRICT),
        ForeignKey(AccountEntity::class, ["id"], ["toAccountId"], onDelete = RESTRICT),
        ForeignKey(CategoryEntity::class, ["id"], ["categoryId"], onDelete = RESTRICT),
    ],
    indices = [Index("date"), Index("accountId"), Index("toAccountId"), Index("categoryId")],
)
@Serializable
data class TransactionEntity(
    @PrimaryKey val id: String,
    val type: TransactionType,
    val amountMinor: Long,
    val currency: String,
    val date: Long,
    val accountId: String,
    val toAccountId: String?,
    val toAmountMinor: Long?,
    val categoryId: String?,
    val note: String,
    val description: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    // Added in schema v3.
    val receiptPath: String? = null,
    // Added in schema v5.
    val worth: Worth? = null,
    // Added in schema v8: tags as ",trip,office," (see Tags), and the expense a refund belongs to.
    @ColumnInfo(defaultValue = "") val tags: String = "",
    val refundOfId: String? = null,
    val warrantyUntil: Long? = null,
)

@Entity(
    tableName = "shared_expense",
    foreignKeys = [
        ForeignKey(GroupEntity::class, ["id"], ["groupId"], onDelete = RESTRICT),
        ForeignKey(CategoryEntity::class, ["id"], ["categoryId"], onDelete = RESTRICT),
    ],
    indices = [Index("date"), Index("groupId"), Index("categoryId")],
)
@Serializable
data class SharedExpenseEntity(
    @PrimaryKey val id: String,
    val description: String,
    val totalMinor: Long,
    val currency: String,
    val date: Long,
    val groupId: String?,
    val categoryId: String?,
    val notes: String,
    val splitType: SplitType,
    val receiptPath: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    // Added in schema v4: JSON of ItemsData, set only for itemized splits.
    val itemsJson: String? = null,
)

@Entity(
    tableName = "expense_payer",
    primaryKeys = ["expenseId", "personId"],
    foreignKeys = [
        ForeignKey(SharedExpenseEntity::class, ["id"], ["expenseId"], onDelete = CASCADE),
        ForeignKey(PersonEntity::class, ["id"], ["personId"], onDelete = RESTRICT),
        ForeignKey(AccountEntity::class, ["id"], ["accountId"], onDelete = RESTRICT),
    ],
    indices = [Index("personId"), Index("accountId")],
)
@Serializable
data class ExpensePayerEntity(
    val expenseId: String,
    val personId: String,
    val amountMinor: Long,
    val accountId: String?,
)

@Entity(
    tableName = "expense_share",
    primaryKeys = ["expenseId", "personId"],
    foreignKeys = [
        ForeignKey(SharedExpenseEntity::class, ["id"], ["expenseId"], onDelete = CASCADE),
        ForeignKey(PersonEntity::class, ["id"], ["personId"], onDelete = RESTRICT),
    ],
    indices = [Index("personId")],
)
@Serializable
data class ExpenseShareEntity(
    val expenseId: String,
    val personId: String,
    val amountMinor: Long,
    val weight: Int?,
    val percentBp: Int?,
    val adjustmentMinor: Long?,
)

@Entity(
    tableName = "settlement",
    foreignKeys = [
        ForeignKey(PersonEntity::class, ["id"], ["fromPersonId"], onDelete = RESTRICT),
        ForeignKey(PersonEntity::class, ["id"], ["toPersonId"], onDelete = RESTRICT),
        ForeignKey(GroupEntity::class, ["id"], ["groupId"], onDelete = RESTRICT),
        ForeignKey(AccountEntity::class, ["id"], ["accountId"], onDelete = RESTRICT),
    ],
    indices = [Index("date"), Index("fromPersonId"), Index("toPersonId"), Index("groupId"), Index("accountId")],
)
@Serializable
data class SettlementEntity(
    @PrimaryKey val id: String,
    val fromPersonId: String,
    val toPersonId: String,
    val amountMinor: Long,
    val currency: String,
    val date: Long,
    val groupId: String?,
    val accountId: String?,
    val note: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    // Added in schema v5.
    @ColumnInfo(defaultValue = "0") val isLoan: Boolean = false,
    val dueAt: Long? = null,
    @ColumnInfo(defaultValue = "0") val interestBp: Int = 0,
)

// --- Schema v3 ---

@Entity(
    tableName = "budget",
    foreignKeys = [ForeignKey(CategoryEntity::class, ["id"], ["categoryId"], onDelete = RESTRICT)],
    indices = [Index("categoryId")],
)
@Serializable
data class BudgetEntity(
    @PrimaryKey val id: String,
    val categoryId: String?,
    val amountMinor: Long,
    val currency: String,
    val createdAt: Long,
    val updatedAt: Long,
)

/** [templateJson] is a serialized [RecurringTemplateData]. */
@Entity(tableName = "recurring_rule")
@Serializable
data class RecurringRuleEntity(
    @PrimaryKey val id: String,
    val templateJson: String,
    val frequency: Frequency,
    val interval: Int,
    val startAt: Long,
    val endAt: Long?,
    val generatedCount: Int,
    val active: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

/** [templateJson] is a serialized [TransactionEntity]. */
@Entity(tableName = "bookmark")
@Serializable
data class BookmarkEntity(
    @PrimaryKey val id: String,
    val name: String,
    val templateJson: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "expense_comment",
    foreignKeys = [ForeignKey(SharedExpenseEntity::class, ["id"], ["expenseId"], onDelete = CASCADE)],
    indices = [Index("expenseId")],
)
@Serializable
data class CommentEntity(
    @PrimaryKey val id: String,
    val expenseId: String,
    val text: String,
    val createdAt: Long,
)

@Entity(tableName = "activity", indices = [Index("at")])
@Serializable
data class ActivityEntity(
    @PrimaryKey val id: String,
    val at: Long,
    val summary: String,
    val entityId: String?,
)

// --- Schema v5 ---

@Entity(tableName = "savings_goal")
@Serializable
data class SavingsGoalEntity(
    @PrimaryKey val id: String,
    val name: String,
    val targetMinor: Long,
    val currency: String,
    val deadline: Long?,
    val icon: String,
    val archived: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "goal_contribution",
    foreignKeys = [ForeignKey(SavingsGoalEntity::class, ["id"], ["goalId"], onDelete = CASCADE)],
    indices = [Index("goalId")],
)
@Serializable
data class GoalContributionEntity(
    @PrimaryKey val id: String,
    val goalId: String,
    val amountMinor: Long,
    val date: Long,
    val note: String,
    val accountId: String?,
    val createdAt: Long,
)

@Entity(tableName = "shopping_list")
@Serializable
data class ShoppingListEntity(
    @PrimaryKey val id: String,
    val name: String,
    val budgetMinor: Long?,
    val currency: String,
    val archived: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    // Added in schema v6.
    val deadline: Long? = null,
)

@Entity(
    tableName = "shopping_item",
    foreignKeys = [ForeignKey(ShoppingListEntity::class, ["id"], ["listId"], onDelete = CASCADE)],
    indices = [Index("listId")],
)
@Serializable
data class ShoppingItemEntity(
    @PrimaryKey val id: String,
    val listId: String,
    val name: String,
    val quantity: Int,
    val priceMinor: Long?,
    val done: Boolean,
    val position: Int,
)

// --- Schema v7 ---

/** Auto-capture review list. Not part of backups: it is only a to-do list of alerts. */
@Entity(tableName = "captured_alert", indices = [Index("postedAt")])
data class CapturedAlertEntity(
    @PrimaryKey val id: String,
    val type: TransactionType,
    val amountMinor: Long,
    val currency: String,
    val merchant: String,
    val reference: String?,
    val accountHint: String?,
    val source: String,
    val postedAt: Long,
    val status: CaptureStatus,
)

/** Stored form of a recurring rule's template: exactly one of the two is set. */
@Serializable
data class RecurringTemplateData(
    val transaction: TransactionEntity? = null,
    val expense: SharedExpenseEntity? = null,
    val payers: List<ExpensePayerEntity> = emptyList(),
    val shares: List<ExpenseShareEntity> = emptyList(),
)

/** Stored form of an itemized split (in [SharedExpenseEntity.itemsJson]). */
@Serializable
data class ItemsData(val items: List<ItemData>, val extraMinor: Long = 0)

@Serializable
data class ItemData(val name: String, val amountMinor: Long, val personIds: List<String>)
