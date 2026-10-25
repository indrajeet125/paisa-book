package com.example.expensetracker.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM account WHERE archived = 0 OR :includeArchived ORDER BY sortOrder, name")
    fun observeAll(includeArchived: Boolean): Flow<List<AccountEntity>>

    @Query("SELECT * FROM account WHERE id = :id")
    suspend fun get(id: String): AccountEntity?

    @Upsert
    suspend fun upsert(account: AccountEntity)

    @Query("DELETE FROM account WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM category ORDER BY kind, sortOrder, name")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM category WHERE id = :id")
    suspend fun get(id: String): CategoryEntity?

    @Upsert
    suspend fun upsert(category: CategoryEntity)

    @Query("DELETE FROM category WHERE id = :id")
    suspend fun delete(id: String)

    // --- Combining a duplicate category into another (see RoomCategoryRepository.merge) ---

    @Query("UPDATE txn SET categoryId = :into, updatedAt = :now WHERE categoryId = :from")
    suspend fun moveTransactions(from: String, into: String, now: Long)

    @Query("UPDATE shared_expense SET categoryId = :into, updatedAt = :now WHERE categoryId = :from")
    suspend fun moveExpenses(from: String, into: String, now: Long)

    @Query("SELECT COUNT(*) FROM budget WHERE categoryId = :id")
    suspend fun budgetCount(id: String): Int

    @Query("DELETE FROM budget WHERE categoryId = :id")
    suspend fun deleteBudgets(id: String)

    @Query("UPDATE budget SET categoryId = :into, updatedAt = :now WHERE categoryId = :from")
    suspend fun moveBudgets(from: String, into: String, now: Long)

    @Query("UPDATE category SET parentId = :into WHERE parentId = :from")
    suspend fun moveSubcategories(from: String, into: String)

    @Query("SELECT * FROM recurring_rule")
    suspend fun recurringRules(): List<RecurringRuleEntity>

    @Query("UPDATE recurring_rule SET templateJson = :json, updatedAt = :now WHERE id = :id")
    suspend fun setRuleTemplate(id: String, json: String, now: Long)

    @Query("SELECT * FROM bookmark")
    suspend fun bookmarks(): List<BookmarkEntity>

    @Query("UPDATE bookmark SET templateJson = :json, updatedAt = :now WHERE id = :id")
    suspend fun setBookmarkTemplate(id: String, json: String, now: Long)
}

@Dao
interface PersonDao {
    @Query("SELECT * FROM person WHERE archived = 0 OR :includeArchived ORDER BY isSelf DESC, name")
    fun observeAll(includeArchived: Boolean): Flow<List<PersonEntity>>

    @Query("SELECT * FROM person WHERE id = :id")
    suspend fun get(id: String): PersonEntity?

    @Query("SELECT * FROM person WHERE isSelf = 1 LIMIT 1")
    suspend fun getSelf(): PersonEntity?

    @Upsert
    suspend fun upsert(person: PersonEntity)

    @Query("DELETE FROM person WHERE id = :id")
    suspend fun delete(id: String)
}

data class GroupWithMembers(
    @Embedded val group: GroupEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "groupId",
        entity = GroupMemberEntity::class,
        projection = ["personId"],
    )
    val memberIds: List<String>,
)

@Dao
abstract class GroupDao {
    @Transaction
    @Query("SELECT * FROM friend_group WHERE archived = 0 OR :includeArchived ORDER BY name")
    abstract fun observeAll(includeArchived: Boolean): Flow<List<GroupWithMembers>>

    @Transaction
    @Query("SELECT * FROM friend_group WHERE id = :id")
    abstract suspend fun get(id: String): GroupWithMembers?

    @Upsert
    protected abstract suspend fun upsertGroup(group: GroupEntity)

    @Query("DELETE FROM group_member WHERE groupId = :groupId")
    protected abstract suspend fun deleteMembers(groupId: String)

    @Insert
    protected abstract suspend fun insertMembers(members: List<GroupMemberEntity>)

    @Query("DELETE FROM friend_group WHERE id = :id")
    abstract suspend fun delete(id: String)

    @Transaction
    open suspend fun replace(group: GroupEntity, memberIds: Collection<String>) {
        upsertGroup(group)
        deleteMembers(group.id)
        insertMembers(memberIds.map { GroupMemberEntity(group.id, it) })
    }
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM txn WHERE deletedAt IS NULL ORDER BY date DESC, createdAt DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query(
        "SELECT * FROM txn WHERE deletedAt IS NULL AND date >= :from AND date < :to " +
            "ORDER BY date DESC, createdAt DESC"
    )
    fun observeBetween(from: Long, to: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM txn WHERE id = :id")
    suspend fun get(id: String): TransactionEntity?

    @Upsert
    suspend fun upsert(transaction: TransactionEntity)

    /** Room runs a list upsert in one transaction: all rows or none. */
    @Upsert
    suspend fun upsertAll(transactions: List<TransactionEntity>)

    @Query("UPDATE txn SET deletedAt = :at, updatedAt = :at WHERE id = :id")
    suspend fun softDelete(id: String, at: Long)

    @Query("UPDATE txn SET deletedAt = NULL, updatedAt = :at WHERE id = :id")
    suspend fun restore(id: String, at: Long)
}

data class SharedExpenseWithDetails(
    @Embedded val expense: SharedExpenseEntity,
    @Relation(parentColumn = "id", entityColumn = "expenseId")
    val payers: List<ExpensePayerEntity>,
    @Relation(parentColumn = "id", entityColumn = "expenseId")
    val shares: List<ExpenseShareEntity>,
)

@Dao
abstract class SharedExpenseDao {
    @Transaction
    @Query("SELECT * FROM shared_expense WHERE deletedAt IS NULL ORDER BY date DESC, createdAt DESC")
    abstract fun observeAll(): Flow<List<SharedExpenseWithDetails>>

    @Transaction
    @Query(
        "SELECT * FROM shared_expense WHERE deletedAt IS NULL AND groupId = :groupId " +
            "ORDER BY date DESC, createdAt DESC"
    )
    abstract fun observeByGroup(groupId: String): Flow<List<SharedExpenseWithDetails>>

    @Transaction
    @Query("SELECT * FROM shared_expense WHERE id = :id")
    abstract suspend fun get(id: String): SharedExpenseWithDetails?

    @Upsert
    protected abstract suspend fun upsertExpense(expense: SharedExpenseEntity)

    @Query("DELETE FROM expense_payer WHERE expenseId = :expenseId")
    protected abstract suspend fun deletePayers(expenseId: String)

    @Query("DELETE FROM expense_share WHERE expenseId = :expenseId")
    protected abstract suspend fun deleteShares(expenseId: String)

    @Insert
    protected abstract suspend fun insertPayers(payers: List<ExpensePayerEntity>)

    @Insert
    protected abstract suspend fun insertShares(shares: List<ExpenseShareEntity>)

    @Query("UPDATE shared_expense SET deletedAt = :at, updatedAt = :at WHERE id = :id")
    abstract suspend fun softDelete(id: String, at: Long)

    @Query("UPDATE shared_expense SET deletedAt = NULL, updatedAt = :at WHERE id = :id")
    abstract suspend fun restore(id: String, at: Long)

    /** Writes the expense and replaces its payers and shares atomically. */
    @Transaction
    open suspend fun replace(
        expense: SharedExpenseEntity,
        payers: List<ExpensePayerEntity>,
        shares: List<ExpenseShareEntity>,
    ) {
        upsertExpense(expense)
        deletePayers(expense.id)
        deleteShares(expense.id)
        insertPayers(payers)
        insertShares(shares)
    }
}

@Dao
interface SettlementDao {
    @Query("SELECT * FROM settlement WHERE deletedAt IS NULL ORDER BY date DESC, createdAt DESC")
    fun observeAll(): Flow<List<SettlementEntity>>

    @Query(
        "SELECT * FROM settlement WHERE deletedAt IS NULL AND groupId = :groupId " +
            "ORDER BY date DESC, createdAt DESC"
    )
    fun observeByGroup(groupId: String): Flow<List<SettlementEntity>>

    @Query("SELECT * FROM settlement WHERE id = :id")
    suspend fun get(id: String): SettlementEntity?

    @Upsert
    suspend fun upsert(settlement: SettlementEntity)

    @Query("UPDATE settlement SET deletedAt = :at, updatedAt = :at WHERE id = :id")
    suspend fun softDelete(id: String, at: Long)

    @Query("UPDATE settlement SET deletedAt = NULL, updatedAt = :at WHERE id = :id")
    suspend fun restore(id: String, at: Long)
}
