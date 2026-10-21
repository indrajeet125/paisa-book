package com.example.expensetracker.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.expensetracker.domain.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Opens a real v1 database file (as written by the old SQLiteOpenHelper) with Room v2. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "migration-test.db"
    private var db: AppDatabase? = null

    @Before
    fun createV1Database() {
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { v1 ->
            v1.execSQL(
                "CREATE TABLE accounts (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, type TEXT NOT NULL, " +
                    "initialBalance REAL DEFAULT 0.0, currency TEXT DEFAULT 'INR', icon TEXT DEFAULT '💵', " +
                    "color INTEGER DEFAULT -14575885, createdAt INTEGER)"
            )
            v1.execSQL(
                "CREATE TABLE categories (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, type TEXT NOT NULL, " +
                    "icon TEXT DEFAULT '📦', color INTEGER DEFAULT -1754827, parentId INTEGER)"
            )
            v1.execSQL(
                "CREATE TABLE transactions (id INTEGER PRIMARY KEY AUTOINCREMENT, type TEXT NOT NULL, amount REAL NOT NULL, " +
                    "date INTEGER NOT NULL, accountId INTEGER NOT NULL, toAccountId INTEGER, categoryId INTEGER, " +
                    "note TEXT DEFAULT '', description TEXT DEFAULT '', createdAt INTEGER)"
            )
            v1.execSQL("INSERT INTO accounts (name, type, initialBalance, createdAt) VALUES ('Cash', 'CASH', 500.0, 1)")
            v1.execSQL("INSERT INTO accounts (name, type, initialBalance, createdAt) VALUES ('SBI', 'BANK', 439.80, 2)")
            v1.execSQL("INSERT INTO categories (name, type) VALUES ('Food', 'EXPENSE')")
            v1.execSQL("INSERT INTO categories (name, type, parentId) VALUES ('groceries', 'EXPENSE', 1)")
            v1.execSQL("INSERT INTO categories (name, type) VALUES ('Salary', 'INCOME')")
            v1.execSQL(
                "INSERT INTO transactions (type, amount, date, accountId, note, description, createdAt) " +
                    "VALUES ('EXPENSE', 27.0, 1000, 1, 'Milk', 'Food / groceries', 3)"
            )
            v1.execSQL(
                "INSERT INTO transactions (type, amount, date, accountId, toAccountId, createdAt) " +
                    "VALUES ('TRANSFER', 100.10, 2000, 1, 2, 4)"
            )
            // Points at an account that no longer exists.
            v1.execSQL("INSERT INTO transactions (type, amount, date, accountId, createdAt) VALUES ('INCOME', 5.5, 3000, 99, 5)")
            v1.version = 1
        }
    }

    @After
    fun tearDown() {
        db?.close()
        context.deleteDatabase(name)
        LegacyDatabaseBackup.backupFileFor(context.getDatabasePath(name)).delete()
    }

    private fun open(): AppDatabase = AppDatabase.build(context, name).also { db = it }

    @Test
    fun migratesAccountsWithExactPaise() = runTest {
        val accounts = open().accountDao().observeAll(includeArchived = true).first()
        val cash = accounts.single { it.name == "Cash" }
        val sbi = accounts.single { it.name == "SBI" }
        assertEquals(50000L, cash.openingBalanceMinor)
        assertEquals(43980L, sbi.openingBalanceMinor)
        assertEquals("Accounts", sbi.groupName)
        assertTrue(cash.includeInTotals)
    }

    @Test
    fun migratesTransactionsAndResolvesCategoryPath() = runTest {
        val database = open()
        val txns = database.transactionDao().observeAll().first()
        assertEquals(3, txns.size)

        val milk = txns.single { it.note == "Milk" }
        assertEquals(2700L, milk.amountMinor)
        val groceries = database.categoryDao().get(milk.categoryId!!)!!
        assertEquals("groceries", groceries.name)
        assertNotNull(groceries.parentId)
        assertEquals("", milk.description)

        val transfer = txns.single { it.type == TransactionType.TRANSFER }
        assertEquals(10010L, transfer.amountMinor)
        assertNotNull(transfer.toAccountId)
        assertNull(transfer.categoryId)
    }

    @Test
    fun orphanedTransactionGoesToRecoveredAccount() = runTest {
        val database = open()
        val income = database.transactionDao().observeAll().first().single { it.type == TransactionType.INCOME }
        assertEquals("Recovered account", database.accountDao().get(income.accountId)!!.name)
        assertEquals(550L, income.amountMinor)
    }

    @Test
    fun createsOwnerPersonAndKeepsV1Copy() = runTest {
        val database = open()
        assertEquals("You", database.personDao().getSelf()!!.name)
        assertTrue(LegacyDatabaseBackup.backupFileFor(context.getDatabasePath(name)).exists())
    }

    @Test
    fun dataSurvivesReopen() = runTest {
        open().accountDao().observeAll(includeArchived = true).first()
        db!!.close()
        val reopened = open()
        assertEquals(3, reopened.accountDao().observeAll(includeArchived = true).first().size)
        assertEquals(3, reopened.transactionDao().observeAll().first().size)
    }
}
