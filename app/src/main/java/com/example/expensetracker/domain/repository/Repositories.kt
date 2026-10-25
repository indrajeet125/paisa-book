package com.example.expensetracker.domain.repository

import com.example.expensetracker.domain.capture.ParsedAlert
import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.CaptureStatus
import com.example.expensetracker.domain.model.CapturedAlert
import com.example.expensetracker.domain.model.ActivityEntry
import com.example.expensetracker.domain.model.Bookmark
import com.example.expensetracker.domain.model.Budget
import com.example.expensetracker.domain.model.ExpenseComment
import com.example.expensetracker.domain.model.RecurringRule
import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.FriendGroup
import com.example.expensetracker.domain.model.GoalContribution
import com.example.expensetracker.domain.model.SavingsGoal
import com.example.expensetracker.domain.model.ShoppingItem
import com.example.expensetracker.domain.model.ShoppingList
import com.example.expensetracker.domain.model.Person
import com.example.expensetracker.domain.model.Settlement
import com.example.expensetracker.domain.model.SharedExpense
import com.example.expensetracker.domain.model.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Persistence boundary. UI and domain code depend only on these interfaces.
 *
 * `save` inserts or updates and stamps `updatedAt` (and `createdAt` for new records).
 * Ledger records (transactions, shared expenses, settlements) are soft-deleted so balances
 * can be recomputed and deletes undone; `delete` on other records throws while ledger rows
 * still reference them (archive them instead).
 */

interface AccountRepository {
    fun observeAccounts(includeArchived: Boolean = false): Flow<List<Account>>
    suspend fun getAccount(id: String): Account?
    suspend fun save(account: Account): Account
    suspend fun delete(id: String)
}

interface CategoryRepository {
    fun observeCategories(): Flow<List<Category>>
    suspend fun getCategory(id: String): Category?
    suspend fun save(category: Category): Category
    suspend fun delete(id: String)
    /** Combines each duplicate category (key) into the one to keep (value); see CategoryMatching. */
    suspend fun merge(duplicates: Map<String, String>)
}

interface TransactionRepository {
    fun observeTransactions(): Flow<List<Transaction>>
    fun observeTransactionsBetween(fromInclusive: Long, toExclusive: Long): Flow<List<Transaction>>
    suspend fun getTransaction(id: String): Transaction?
    suspend fun save(transaction: Transaction): Transaction
    /** Saves all of them or none (e.g. an import). */
    suspend fun saveAll(transactions: List<Transaction>)
    suspend fun delete(id: String)
    suspend fun restore(id: String)
}

interface PersonRepository {
    fun observePeople(includeArchived: Boolean = false): Flow<List<Person>>
    suspend fun getPerson(id: String): Person?
    /** The device owner ("You"). Always exists. */
    suspend fun getSelf(): Person
    suspend fun save(person: Person): Person
    suspend fun delete(id: String)
}

interface GroupRepository {
    fun observeGroups(includeArchived: Boolean = false): Flow<List<FriendGroup>>
    suspend fun getGroup(id: String): FriendGroup?
    /** Saves the group and its member list in one transaction. The owner is always added as a member. */
    suspend fun save(group: FriendGroup): FriendGroup
    suspend fun delete(id: String)
}

interface SharedExpenseRepository {
    fun observeExpenses(): Flow<List<SharedExpense>>
    fun observeGroupExpenses(groupId: String): Flow<List<SharedExpense>>
    suspend fun getExpense(id: String): SharedExpense?
    /** Saves the expense with its payers and shares in one transaction. */
    suspend fun save(expense: SharedExpense): SharedExpense
    suspend fun delete(id: String)
    suspend fun restore(id: String)
}

interface SettlementRepository {
    fun observeSettlements(): Flow<List<Settlement>>
    fun observeGroupSettlements(groupId: String): Flow<List<Settlement>>
    suspend fun save(settlement: Settlement): Settlement
    suspend fun delete(id: String)
    suspend fun restore(id: String)
}

interface BudgetRepository {
    fun observeBudgets(): Flow<List<Budget>>
    suspend fun save(budget: Budget)
    suspend fun delete(id: String)
}

interface RecurringRepository {
    fun observeRules(): Flow<List<RecurringRule>>
    suspend fun save(rule: RecurringRule)
    suspend fun delete(id: String)
    /** Creates every occurrence that is due by [now]; returns how many entries were created. */
    suspend fun runDue(now: Long): Int
}

interface BookmarkRepository {
    fun observeBookmarks(): Flow<List<Bookmark>>
    suspend fun getBookmark(id: String): Bookmark?
    suspend fun save(bookmark: Bookmark)
    suspend fun delete(id: String)
}

interface CommentRepository {
    fun observeComments(expenseId: String): Flow<List<ExpenseComment>>
    suspend fun add(expenseId: String, text: String)
    suspend fun delete(id: String)
}

interface ActivityRepository {
    fun observeRecent(limit: Int = 200): Flow<List<ActivityEntry>>
    suspend fun log(summary: String, entityId: String? = null)
}

interface SavingsGoalRepository {
    fun observeGoals(): Flow<List<SavingsGoal>>
    fun observeContributions(): Flow<List<GoalContribution>>
    suspend fun saveGoal(goal: SavingsGoal)
    /** Deletes the goal and its contributions. */
    suspend fun deleteGoal(id: String)
    /** Positive adds money to the goal, negative takes money out. */
    suspend fun addContribution(contribution: GoalContribution)
    suspend fun deleteContribution(id: String)
}

interface ShoppingRepository {
    fun observeLists(): Flow<List<ShoppingList>>
    fun observeItems(): Flow<List<ShoppingItem>>
    suspend fun saveList(list: ShoppingList)
    /** Deletes the list and its items. */
    suspend fun deleteList(id: String)
    suspend fun saveItem(item: ShoppingItem)
    suspend fun deleteItem(id: String)
}

interface CaptureRepository {
    /** Alerts waiting to be added or ignored, newest first. */
    fun observePending(): Flow<List<CapturedAlert>>
    /** Saves [alert] for review. Returns false when it is the same payment as one already seen. */
    suspend fun add(alert: ParsedAlert, source: String, postedAt: Long): Boolean
    suspend fun setStatus(id: String, status: CaptureStatus)
}
