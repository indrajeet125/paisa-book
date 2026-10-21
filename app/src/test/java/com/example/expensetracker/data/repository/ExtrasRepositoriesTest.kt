package com.example.expensetracker.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.expensetracker.data.backup.BackupRules
import com.example.expensetracker.data.db.AppDatabase
import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.Bookmark
import com.example.expensetracker.domain.model.Budget
import com.example.expensetracker.domain.model.ExpensePayer
import com.example.expensetracker.domain.model.ExpenseShare
import com.example.expensetracker.domain.model.Frequency
import com.example.expensetracker.domain.model.RecurringRule
import com.example.expensetracker.domain.model.RecurringTemplate
import com.example.expensetracker.domain.model.SharedExpense
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ExtrasRepositoriesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "extras-test.db"
    private lateinit var db: AppDatabase
    private val day = 24L * 60 * 60 * 1000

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
    fun recurringTransactionCatchesUpExactlyOnce() = runTest {
        val cash = RoomAccountRepository(db.accountDao()).save(Account(name = "Cash"))
        val rent = Transaction(type = TransactionType.EXPENSE, amountMinor = 500000, currency = "INR", date = 0, accountId = cash.id, note = "Rent")
        val repo = RoomRecurringRepository(db)
        repo.save(RecurringRule(template = RecurringTemplate.OfTransaction(rent), frequency = Frequency.DAILY, startAt = 0, generatedCount = 1))

        assertEquals(3, repo.runDue(3 * day)) // days 1, 2, 3
        assertEquals(0, repo.runDue(3 * day)) // nothing new
        val txns = db.transactionDao().observeAll().first()
        assertEquals(3, txns.size)
        assertTrue(txns.all { it.amountMinor == 500000L && it.note == "Rent" })
        assertEquals(4, repo.observeRules().first().single().generatedCount)
    }

    @Test
    fun recurringSharedExpenseKeepsSplit() = runTest {
        val self = RoomPersonRepository(db.personDao()).getSelf()
        val friend = RoomPersonRepository(db.personDao()).save(com.example.expensetracker.domain.model.Person(name = "Rahul"))
        val netflix = SharedExpense(
            description = "Netflix", totalMinor = 64900, currency = "INR", date = 0,
            payers = listOf(ExpensePayer(self.id, 64900)),
            shares = listOf(ExpenseShare(self.id, 32450), ExpenseShare(friend.id, 32450)),
        )
        val repo = RoomRecurringRepository(db)
        repo.save(RecurringRule(template = RecurringTemplate.OfExpense(netflix), frequency = Frequency.MONTHLY, startAt = 0, generatedCount = 1))
        assertEquals(1, repo.runDue(40 * day))
        val created = db.sharedExpenseDao().observeAll().first().single()
        assertEquals(2, created.shares.size)
        assertEquals(64900L, created.payers.single().amountMinor)
    }

    @Test
    fun budgetsBookmarksAndBackupSnapshotIncludeNewTables() = runTest {
        val cash = RoomAccountRepository(db.accountDao()).save(Account(name = "Cash"))
        RoomBudgetRepository(db).save(Budget(categoryId = null, amountMinor = 100000, currency = "INR"))
        RoomBookmarkRepository(db).save(
            Bookmark(name = "Milk", template = Transaction(type = TransactionType.EXPENSE, amountMinor = 2700, currency = "INR", date = 0, accountId = cash.id))
        )
        RoomActivityRepository(db).log("Test entry")
        assertEquals("Milk", RoomBookmarkRepository(db).observeBookmarks().first().single().name)

        val snapshot = db.backupDao().snapshot()
        assertEquals(1, snapshot.budgets.size)
        assertEquals(1, snapshot.bookmarks.size)
        assertEquals(1, snapshot.activity.size)
        assertTrue(BackupRules.validate(snapshot).isEmpty())

        // Restoring the snapshot into the same database is a no-op for counts.
        db.backupDao().replaceAll(BackupRules.merge(snapshot, snapshot))
        assertEquals(snapshot.counts(), db.backupDao().snapshot().counts())
    }
}
