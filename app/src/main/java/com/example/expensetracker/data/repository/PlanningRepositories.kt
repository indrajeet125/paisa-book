package com.example.expensetracker.data.repository

import com.example.expensetracker.data.db.AppDatabase
import com.example.expensetracker.data.db.GoalContributionEntity
import com.example.expensetracker.data.db.SavingsGoalEntity
import com.example.expensetracker.data.db.ShoppingItemEntity
import com.example.expensetracker.data.db.ShoppingListEntity
import com.example.expensetracker.domain.model.GoalContribution
import com.example.expensetracker.domain.model.SavingsGoal
import com.example.expensetracker.domain.model.ShoppingItem
import com.example.expensetracker.domain.model.ShoppingList
import com.example.expensetracker.domain.repository.SavingsGoalRepository
import com.example.expensetracker.domain.repository.ShoppingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal fun SavingsGoalEntity.toDomain() = SavingsGoal(id, name, targetMinor, currency, deadline, icon, archived, createdAt, updatedAt)
internal fun SavingsGoal.toEntity() = SavingsGoalEntity(id, name, targetMinor, currency, deadline, icon, archived, createdAt, updatedAt)
internal fun GoalContributionEntity.toDomain() = GoalContribution(id, goalId, amountMinor, date, note, accountId, createdAt)
internal fun GoalContribution.toEntity() = GoalContributionEntity(id, goalId, amountMinor, date, note, accountId, createdAt)
internal fun ShoppingListEntity.toDomain() = ShoppingList(id, name, budgetMinor, currency, deadline, archived, createdAt, updatedAt)
internal fun ShoppingList.toEntity() = ShoppingListEntity(id, name, budgetMinor, currency, archived, createdAt, updatedAt, deadline)
internal fun ShoppingItemEntity.toDomain() = ShoppingItem(id, listId, name, quantity, priceMinor, done, position)
internal fun ShoppingItem.toEntity() = ShoppingItemEntity(id, listId, name, quantity, priceMinor, done, position)

class RoomSavingsGoalRepository(private val db: AppDatabase, private val clock: Clock = System::currentTimeMillis) : SavingsGoalRepository {
    private val dao get() = db.savingsGoalDao()

    override fun observeGoals(): Flow<List<SavingsGoal>> = dao.observeGoals().map { list -> list.map { it.toDomain() } }

    override fun observeContributions(): Flow<List<GoalContribution>> = dao.observeContributions().map { list -> list.map { it.toDomain() } }

    override suspend fun saveGoal(goal: SavingsGoal) {
        require(goal.name.isNotBlank()) { "Give the goal a name" }
        require(goal.targetMinor > 0) { "Target must be greater than zero" }
        val now = clock()
        dao.upsertGoal(goal.copy(name = goal.name.trim(), createdAt = if (goal.createdAt == 0L) now else goal.createdAt, updatedAt = now).toEntity())
    }

    override suspend fun deleteGoal(id: String) = dao.deleteGoal(id)

    override suspend fun addContribution(contribution: GoalContribution) {
        require(contribution.amountMinor != 0L) { "Amount must not be zero" }
        val now = clock()
        dao.insertContribution(contribution.copy(createdAt = if (contribution.createdAt == 0L) now else contribution.createdAt).toEntity())
    }

    override suspend fun deleteContribution(id: String) = dao.deleteContribution(id)
}

class RoomShoppingRepository(private val db: AppDatabase, private val clock: Clock = System::currentTimeMillis) : ShoppingRepository {
    private val dao get() = db.shoppingDao()

    override fun observeLists(): Flow<List<ShoppingList>> = dao.observeLists().map { list -> list.map { it.toDomain() } }

    override fun observeItems(): Flow<List<ShoppingItem>> = dao.observeItems().map { list -> list.map { it.toDomain() } }

    override suspend fun saveList(list: ShoppingList) {
        require(list.name.isNotBlank()) { "Give the list a name" }
        require(list.budgetMinor == null || list.budgetMinor > 0) { "Budget must be greater than zero" }
        val now = clock()
        dao.upsertList(list.copy(name = list.name.trim(), createdAt = if (list.createdAt == 0L) now else list.createdAt, updatedAt = now).toEntity())
    }

    override suspend fun deleteList(id: String) = dao.deleteList(id)

    override suspend fun saveItem(item: ShoppingItem) {
        require(item.name.isNotBlank()) { "Give the item a name" }
        require(item.quantity >= 1) { "Quantity must be at least 1" }
        require(item.priceMinor == null || item.priceMinor >= 0) { "Price cannot be negative" }
        dao.upsertItem(item.copy(name = item.name.trim()).toEntity())
        // An item change is a change of its list, so a merged backup keeps the newer list.
        dao.touchList(item.listId, clock())
    }

    override suspend fun deleteItem(id: String) = dao.deleteItem(id)
}
