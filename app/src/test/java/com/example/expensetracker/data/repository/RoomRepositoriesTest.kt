package com.example.expensetracker.data.repository

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.expensetracker.data.db.AppDatabase
import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.ExpensePayer
import com.example.expensetracker.domain.model.ExpenseShare
import com.example.expensetracker.domain.model.FriendGroup
import com.example.expensetracker.domain.model.Person
import com.example.expensetracker.domain.model.SharedExpense
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomRepositoriesTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "repo-test.db"
    private lateinit var db: AppDatabase
    private var now = 1_000L
    private val clock: Clock = { now }

    private val accounts get() = RoomAccountRepository(db.accountDao(), clock)
    private val people get() = RoomPersonRepository(db.personDao(), clock)
    private val groups get() = RoomGroupRepository(db.groupDao(), db.personDao(), clock)
    private val transactions get() = RoomTransactionRepository(db.transactionDao(), clock)
    private val expenses get() = RoomSharedExpenseRepository(db.sharedExpenseDao(), db.personDao(), clock)

    @Before
    fun setUp() {
        context.deleteDatabase(name)
        db = AppDatabase.build(context, name)
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(name)
    }

    @Test
    fun freshInstall_hasOwnerAndGenericCategoriesButNoAccounts() = runTest {
        assertEquals("You", people.getSelf().name)
        assertTrue(RoomCategoryRepository(db.categoryDao()).observeCategories().first().any { it.name == "Food" })
        assertTrue(accounts.observeAccounts().first().isEmpty())
    }

    @Test
    fun savedDataSurvivesReopeningTheDatabase() = runTest {
        val cash = accounts.save(Account(name = "Cash", openingBalanceMinor = 50000))
        transactions.save(
            Transaction(type = TransactionType.EXPENSE, amountMinor = 2700, currency = "INR", date = 5, accountId = cash.id)
        )
        db.close()
        db = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        assertEquals(50000L, accounts.getAccount(cash.id)!!.openingBalanceMinor)
        assertEquals(2700L, transactions.observeTransactions().first().single().amountMinor)
    }

    @Test
    fun softDeleteAndRestoreTransaction() = runTest {
        val cash = accounts.save(Account(name = "Cash"))
        val t = transactions.save(
            Transaction(type = TransactionType.INCOME, amountMinor = 100, currency = "INR", date = 5, accountId = cash.id)
        )
        transactions.delete(t.id)
        assertTrue(transactions.observeTransactions().first().isEmpty())
        assertNotNull(transactions.getTransaction(t.id)!!.deletedAt)
        transactions.restore(t.id)
        assertEquals(1, transactions.observeTransactions().first().size)
    }

    @Test
    fun accountWithTransactionsCannotBeDeleted() = runTest {
        val cash = accounts.save(Account(name = "Cash"))
        transactions.save(Transaction(type = TransactionType.INCOME, amountMinor = 100, currency = "INR", date = 5, accountId = cash.id))
        try {
            accounts.delete(cash.id)
            fail("Expected a constraint failure")
        } catch (expected: SQLiteConstraintException) {
        }
        assertNotNull(accounts.getAccount(cash.id))
    }

    @Test
    fun groupAlwaysContainsOwner() = runTest {
        val rahul = people.save(Person(name = "Rahul"))
        val group = groups.save(FriendGroup(name = "Trip", memberIds = listOf(rahul.id)))
        assertEquals(setOf(people.getSelf().id, rahul.id), groups.getGroup(group.id)!!.memberIds.toSet())
    }

    @Test
    fun editingAnExpenseReplacesPayersAndShares() = runTest {
        val self = people.getSelf()
        val rahul = people.save(Person(name = "Rahul"))
        val original = expenses.save(
            SharedExpense(
                description = "Dinner", totalMinor = 1000, currency = "INR", date = 1,
                payers = listOf(ExpensePayer(self.id, 1000)),
                shares = listOf(ExpenseShare(self.id, 500), ExpenseShare(rahul.id, 500)),
            )
        )
        now = 2_000L
        expenses.save(
            original.copy(
                totalMinor = 900,
                payers = listOf(ExpensePayer(rahul.id, 900)),
                shares = listOf(ExpenseShare(rahul.id, 900)),
            )
        )
        val saved = expenses.getExpense(original.id)!!
        assertEquals(listOf(ExpensePayer(rahul.id, 900)), saved.payers)
        assertEquals(listOf(ExpenseShare(rahul.id, 900)), saved.shares)
        assertEquals(1_000L, saved.createdAt)
        assertEquals(2_000L, saved.updatedAt)
    }

    @Test
    fun expenseThatDoesNotAddUpIsRejectedAndNothingIsWritten() = runTest {
        val self = people.getSelf()
        try {
            expenses.save(
                SharedExpense(
                    description = "Bad", totalMinor = 1000, currency = "INR", date = 1,
                    payers = listOf(ExpensePayer(self.id, 1000)),
                    shares = listOf(ExpenseShare(self.id, 900)),
                )
            )
            fail("Expected validation failure")
        } catch (expected: IllegalArgumentException) {
        }
        assertTrue(expenses.observeExpenses().first().isEmpty())
    }

    @Test
    fun combiningDuplicateCategoriesMovesEverythingAndDeletesTheCopy() = runTest {
        val categories = RoomCategoryRepository(db.categoryDao(), db, clock)
        val budgets = RoomBudgetRepository(db, clock)
        val cash = accounts.save(Account(name = "Cash"))
        val keep = categories.save(com.example.expensetracker.domain.model.Category(name = "Gym", kind = com.example.expensetracker.domain.model.CategoryKind.EXPENSE))
        val copy = categories.save(com.example.expensetracker.domain.model.Category(name = "gym", kind = com.example.expensetracker.domain.model.CategoryKind.EXPENSE))
        val copySub = categories.save(com.example.expensetracker.domain.model.Category(name = "Yoga", kind = keep.kind, parentId = copy.id))
        val t = transactions.save(Transaction(type = TransactionType.EXPENSE, amountMinor = 500, currency = "INR", date = 1, accountId = cash.id, categoryId = copy.id))
        budgets.save(com.example.expensetracker.domain.model.Budget(categoryId = copy.id, amountMinor = 1_000, currency = "INR"))

        categories.merge(com.example.expensetracker.domain.report.CategoryMatching.duplicates(categories.observeCategories().first()))

        assertEquals(keep.id, transactions.getTransaction(t.id)!!.categoryId)
        assertEquals(null, categories.getCategory(copy.id))
        assertEquals(keep.id, categories.getCategory(copySub.id)!!.parentId) // its subcategory moved over
        assertEquals(listOf(keep.id), budgets.observeBudgets().first().map { it.categoryId })
    }
}
