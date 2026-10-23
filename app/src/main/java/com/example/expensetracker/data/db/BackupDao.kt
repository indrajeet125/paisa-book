package com.example.expensetracker.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.example.expensetracker.data.backup.BackupData

/** Whole-database read and replace, used only by backup export and import. */
@Dao
abstract class BackupDao {
    @Query("SELECT * FROM account") protected abstract suspend fun accounts(): List<AccountEntity>
    @Query("SELECT * FROM category") protected abstract suspend fun categories(): List<CategoryEntity>
    @Query("SELECT * FROM person") protected abstract suspend fun people(): List<PersonEntity>
    @Query("SELECT * FROM friend_group") protected abstract suspend fun groups(): List<GroupEntity>
    @Query("SELECT * FROM group_member") protected abstract suspend fun groupMembers(): List<GroupMemberEntity>
    @Query("SELECT * FROM txn") protected abstract suspend fun transactions(): List<TransactionEntity>
    @Query("SELECT * FROM shared_expense") protected abstract suspend fun expenses(): List<SharedExpenseEntity>
    @Query("SELECT * FROM expense_payer") protected abstract suspend fun payers(): List<ExpensePayerEntity>
    @Query("SELECT * FROM expense_share") protected abstract suspend fun shares(): List<ExpenseShareEntity>
    @Query("SELECT * FROM settlement") protected abstract suspend fun settlements(): List<SettlementEntity>
    @Query("SELECT * FROM budget") protected abstract suspend fun budgets(): List<BudgetEntity>
    @Query("SELECT * FROM recurring_rule") protected abstract suspend fun recurringRules(): List<RecurringRuleEntity>
    @Query("SELECT * FROM bookmark") protected abstract suspend fun bookmarks(): List<BookmarkEntity>
    @Query("SELECT * FROM expense_comment") protected abstract suspend fun comments(): List<CommentEntity>
    @Query("SELECT * FROM activity") protected abstract suspend fun activity(): List<ActivityEntity>
    @Query("SELECT * FROM savings_goal") protected abstract suspend fun savingsGoals(): List<SavingsGoalEntity>
    @Query("SELECT * FROM goal_contribution") protected abstract suspend fun goalContributions(): List<GoalContributionEntity>
    @Query("SELECT * FROM shopping_list") protected abstract suspend fun shoppingLists(): List<ShoppingListEntity>
    @Query("SELECT * FROM shopping_item") protected abstract suspend fun shoppingItems(): List<ShoppingItemEntity>

    @Query("DELETE FROM expense_comment") protected abstract suspend fun clearComments()
    @Query("DELETE FROM expense_payer") protected abstract suspend fun clearPayers()
    @Query("DELETE FROM expense_share") protected abstract suspend fun clearShares()
    @Query("DELETE FROM settlement") protected abstract suspend fun clearSettlements()
    @Query("DELETE FROM txn") protected abstract suspend fun clearTransactions()
    @Query("DELETE FROM shared_expense") protected abstract suspend fun clearExpenses()
    @Query("DELETE FROM group_member") protected abstract suspend fun clearGroupMembers()
    @Query("DELETE FROM friend_group") protected abstract suspend fun clearGroups()
    @Query("DELETE FROM person") protected abstract suspend fun clearPeople()
    @Query("DELETE FROM budget") protected abstract suspend fun clearBudgets()
    // parentId uses ON DELETE RESTRICT, which SQLite checks row by row, so unlink subcategories first.
    @Query("UPDATE category SET parentId = NULL") protected abstract suspend fun unlinkCategories()
    @Query("DELETE FROM category") protected abstract suspend fun clearCategories()
    @Query("DELETE FROM account") protected abstract suspend fun clearAccounts()
    @Query("DELETE FROM recurring_rule") protected abstract suspend fun clearRecurringRules()
    @Query("DELETE FROM bookmark") protected abstract suspend fun clearBookmarks()
    @Query("DELETE FROM activity") protected abstract suspend fun clearActivity()
    @Query("DELETE FROM goal_contribution") protected abstract suspend fun clearGoalContributions()
    @Query("DELETE FROM savings_goal") protected abstract suspend fun clearSavingsGoals()
    @Query("DELETE FROM shopping_item") protected abstract suspend fun clearShoppingItems()
    @Query("DELETE FROM shopping_list") protected abstract suspend fun clearShoppingLists()

    @Insert protected abstract suspend fun insertAccounts(rows: List<AccountEntity>)
    @Insert protected abstract suspend fun insertCategories(rows: List<CategoryEntity>)
    @Insert protected abstract suspend fun insertPeople(rows: List<PersonEntity>)
    @Insert protected abstract suspend fun insertGroups(rows: List<GroupEntity>)
    @Insert protected abstract suspend fun insertGroupMembers(rows: List<GroupMemberEntity>)
    @Insert protected abstract suspend fun insertTransactions(rows: List<TransactionEntity>)
    @Insert protected abstract suspend fun insertExpenses(rows: List<SharedExpenseEntity>)
    @Insert protected abstract suspend fun insertPayers(rows: List<ExpensePayerEntity>)
    @Insert protected abstract suspend fun insertShares(rows: List<ExpenseShareEntity>)
    @Insert protected abstract suspend fun insertSettlements(rows: List<SettlementEntity>)
    @Insert protected abstract suspend fun insertBudgets(rows: List<BudgetEntity>)
    @Insert protected abstract suspend fun insertRecurringRules(rows: List<RecurringRuleEntity>)
    @Insert protected abstract suspend fun insertBookmarks(rows: List<BookmarkEntity>)
    @Insert protected abstract suspend fun insertComments(rows: List<CommentEntity>)
    @Insert protected abstract suspend fun insertActivity(rows: List<ActivityEntity>)
    @Insert protected abstract suspend fun insertSavingsGoals(rows: List<SavingsGoalEntity>)
    @Insert protected abstract suspend fun insertGoalContributions(rows: List<GoalContributionEntity>)
    @Insert protected abstract suspend fun insertShoppingLists(rows: List<ShoppingListEntity>)
    @Insert protected abstract suspend fun insertShoppingItems(rows: List<ShoppingItemEntity>)

    @Transaction
    open suspend fun snapshot(): BackupData = BackupData(
        accounts = accounts(),
        categories = categories(),
        people = people(),
        groups = groups(),
        groupMembers = groupMembers(),
        transactions = transactions(),
        expenses = expenses(),
        payers = payers(),
        shares = shares(),
        settlements = settlements(),
        budgets = budgets(),
        recurringRules = recurringRules(),
        bookmarks = bookmarks(),
        comments = comments(),
        activity = activity(),
        savingsGoals = savingsGoals(),
        goalContributions = goalContributions(),
        shoppingLists = shoppingLists(),
        shoppingItems = shoppingItems(),
    )

    /** Replaces every row in one transaction: either all of [data] is stored or nothing changes. */
    @Transaction
    open suspend fun replaceAll(data: BackupData) {
        // Children before parents.
        clearComments()
        clearGoalContributions()
        clearSavingsGoals()
        clearShoppingItems()
        clearShoppingLists()
        clearPayers()
        clearShares()
        clearSettlements()
        clearTransactions()
        clearExpenses()
        clearGroupMembers()
        clearGroups()
        clearPeople()
        clearBudgets()
        unlinkCategories()
        clearCategories()
        clearAccounts()
        clearRecurringRules()
        clearBookmarks()
        clearActivity()

        // Parents before children.
        insertAccounts(data.accounts)
        insertCategories(parentsFirst(data.categories))
        insertPeople(data.people)
        insertGroups(data.groups)
        insertGroupMembers(data.groupMembers)
        insertTransactions(data.transactions)
        insertExpenses(data.expenses)
        insertPayers(data.payers)
        insertShares(data.shares)
        insertSettlements(data.settlements)
        insertBudgets(data.budgets)
        insertRecurringRules(data.recurringRules)
        insertBookmarks(data.bookmarks)
        insertComments(data.comments)
        insertActivity(data.activity)
        insertSavingsGoals(data.savingsGoals)
        insertGoalContributions(data.goalContributions)
        insertShoppingLists(data.shoppingLists)
        insertShoppingItems(data.shoppingItems)
    }

    /** Orders categories so every parent is inserted before its subcategories. */
    private fun parentsFirst(categories: List<CategoryEntity>): List<CategoryEntity> {
        val byId = categories.associateBy { it.id }
        fun depth(c: CategoryEntity, seen: Set<String> = emptySet()): Int {
            val parent = c.parentId?.let(byId::get) ?: return 0
            return if (parent.id in seen) 0 else 1 + depth(parent, seen + c.id)
        }
        return categories.sortedBy { depth(it) }
    }
}
