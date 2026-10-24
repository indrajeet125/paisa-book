package com.example.expensetracker.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budget")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Upsert
    suspend fun upsert(budget: BudgetEntity)

    @Query("DELETE FROM budget WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface RecurringDao {
    @Query("SELECT * FROM recurring_rule ORDER BY startAt")
    fun observeAll(): Flow<List<RecurringRuleEntity>>

    @Query("SELECT * FROM recurring_rule WHERE active = 1")
    suspend fun active(): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_rule WHERE id = :id")
    suspend fun get(id: String): RecurringRuleEntity?

    @Upsert
    suspend fun upsert(rule: RecurringRuleEntity)

    @Query("DELETE FROM recurring_rule WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmark ORDER BY name")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmark WHERE id = :id")
    suspend fun get(id: String): BookmarkEntity?

    @Upsert
    suspend fun upsert(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmark WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface CommentDao {
    @Query("SELECT * FROM expense_comment WHERE expenseId = :expenseId ORDER BY createdAt")
    fun observeFor(expenseId: String): Flow<List<CommentEntity>>

    @Insert
    suspend fun insert(comment: CommentEntity)

    @Query("DELETE FROM expense_comment WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity ORDER BY at DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ActivityEntity>>

    @Insert
    suspend fun insert(entry: ActivityEntity)

    /** Keeps the log bounded. */
    @Query("DELETE FROM activity WHERE id NOT IN (SELECT id FROM activity ORDER BY at DESC LIMIT :keep)")
    suspend fun trim(keep: Int)
}

// --- Schema v5 ---

@Dao
interface SavingsGoalDao {
    @Query("SELECT * FROM savings_goal ORDER BY archived, createdAt")
    fun observeGoals(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM goal_contribution ORDER BY date DESC")
    fun observeContributions(): Flow<List<GoalContributionEntity>>

    @Upsert
    suspend fun upsertGoal(goal: SavingsGoalEntity)

    /** Contributions go with it (ON DELETE CASCADE). */
    @Query("DELETE FROM savings_goal WHERE id = :id")
    suspend fun deleteGoal(id: String)

    @Insert
    suspend fun insertContribution(contribution: GoalContributionEntity)

    @Query("DELETE FROM goal_contribution WHERE id = :id")
    suspend fun deleteContribution(id: String)
}

@Dao
interface ShoppingDao {
    @Query("SELECT * FROM shopping_list ORDER BY archived, createdAt DESC")
    fun observeLists(): Flow<List<ShoppingListEntity>>

    @Query("SELECT * FROM shopping_item ORDER BY listId, done, position")
    fun observeItems(): Flow<List<ShoppingItemEntity>>

    @Upsert
    suspend fun upsertList(list: ShoppingListEntity)

    /** Items go with it (ON DELETE CASCADE). */
    @Query("DELETE FROM shopping_list WHERE id = :id")
    suspend fun deleteList(id: String)

    @Upsert
    suspend fun upsertItem(item: ShoppingItemEntity)

    @Query("DELETE FROM shopping_item WHERE id = :id")
    suspend fun deleteItem(id: String)

    @Query("UPDATE shopping_list SET updatedAt = :at WHERE id = :listId")
    suspend fun touchList(listId: String, at: Long)
}

@Dao
interface CaptureDao {
    @Query("SELECT * FROM captured_alert WHERE status = 'PENDING' ORDER BY postedAt DESC")
    fun observePending(): Flow<List<CapturedAlertEntity>>

    @Query("SELECT * FROM captured_alert WHERE postedAt >= :since")
    suspend fun since(since: Long): List<CapturedAlertEntity>

    @Insert
    suspend fun insert(alert: CapturedAlertEntity)

    @Query("UPDATE captured_alert SET status = :status WHERE id = :id")
    suspend fun setStatus(id: String, status: String)

    /** Handled alerts older than [before]; pending ones stay until the user decides. */
    @Query("DELETE FROM captured_alert WHERE status != 'PENDING' AND postedAt < :before")
    suspend fun deleteHandled(before: Long)
}
