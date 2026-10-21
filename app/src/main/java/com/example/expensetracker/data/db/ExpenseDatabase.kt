package com.example.expensetracker.data.db

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ExpenseDatabase(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    private val _dataVersion = MutableStateFlow(0L)
    val dataVersion: StateFlow<Long> = _dataVersion.asStateFlow()

    private fun notifyDataChanged() {
        _dataVersion.value = System.currentTimeMillis()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE accounts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                type TEXT NOT NULL,
                initialBalance REAL DEFAULT 0.0,
                currency TEXT DEFAULT 'INR',
                icon TEXT DEFAULT '💵',
                color INTEGER DEFAULT -14575885,
                createdAt INTEGER
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE categories (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                type TEXT NOT NULL,
                icon TEXT DEFAULT '📦',
                color INTEGER DEFAULT -1754827,
                parentId INTEGER
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE transactions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                type TEXT NOT NULL,
                amount REAL NOT NULL,
                date INTEGER NOT NULL,
                accountId INTEGER NOT NULL,
                toAccountId INTEGER,
                categoryId INTEGER,
                note TEXT DEFAULT '',
                description TEXT DEFAULT '',
                createdAt INTEGER
            )
        """.trimIndent())

        seedInitialData(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS transactions")
        db.execSQL("DROP TABLE IF EXISTS categories")
        db.execSQL("DROP TABLE IF EXISTS accounts")
        onCreate(db)
    }

    private fun seedInitialData(db: SQLiteDatabase) {
        // Seed default accounts matching user's real setup
        val initialAccounts = listOf(
            AccountEntity(name = "Cash", type = AccountType.CASH, initialBalance = 500.0, icon = "💵", color = 0xFF4CAF50.toInt()),
            AccountEntity(name = "Bob", type = AccountType.BANK, initialBalance = 205.0, icon = "🏦", color = 0xFFFF5722.toInt()),
            AccountEntity(name = "SBI", type = AccountType.BANK, initialBalance = 439.80, icon = "🏦", color = 0xFF2196F3.toInt()),
            AccountEntity(name = "ICICI", type = AccountType.BANK, initialBalance = 18470.0, icon = "🏦", color = 0xFFFF9800.toInt()),
            AccountEntity(name = "Mbgb", type = AccountType.BANK, initialBalance = 60.0, icon = "🏦", color = 0xFF9C27B0.toInt()),
            AccountEntity(name = "Lite", type = AccountType.BANK, initialBalance = 0.0, icon = "💳", color = 0xFF607D8B.toInt())
        )

        for (acc in initialAccounts) {
            val cv = ContentValues().apply {
                put("name", acc.name)
                put("type", acc.type.name)
                put("initialBalance", acc.initialBalance)
                put("currency", acc.currency)
                put("icon", acc.icon)
                put("color", acc.color)
                put("createdAt", acc.createdAt)
            }
            db.insert("accounts", null, cv)
        }

        // Seed default categories
        val mainCategories = listOf(
            CategoryEntity(name = "Food", type = TransactionType.EXPENSE, icon = "🍲", color = 0xFFFF5252.toInt()),
            CategoryEntity(name = "Transport", type = TransactionType.EXPENSE, icon = "🚕", color = 0xFFFF9800.toInt()),
            CategoryEntity(name = "loan", type = TransactionType.EXPENSE, icon = "💸", color = 0xFFE53935.toInt()),
            CategoryEntity(name = "Shopping", type = TransactionType.EXPENSE, icon = "🛒", color = 0xFF9C27B0.toInt()),
            CategoryEntity(name = "Salary", type = TransactionType.INCOME, icon = "💼", color = 0xFF2196F3.toInt()),
            CategoryEntity(name = "Other", type = TransactionType.INCOME, icon = "💰", color = 0xFF4CAF50.toInt())
        )

        val insertedIds = mutableMapOf<String, Long>()
        for (cat in mainCategories) {
            val cv = ContentValues().apply {
                put("name", cat.name)
                put("type", cat.type.name)
                put("icon", cat.icon)
                put("color", cat.color)
            }
            val id = db.insert("categories", null, cv)
            insertedIds[cat.name] = id
        }

        // Subcategories for Food
        insertedIds["Food"]?.let { foodId ->
            val foodSubs = listOf("groceries", "Eating out", "water", "Milk")
            for (sub in foodSubs) {
                val cv = ContentValues().apply {
                    put("name", sub)
                    put("type", TransactionType.EXPENSE.name)
                    put("icon", "🍲")
                    put("color", 0xFFFF5252.toInt())
                    put("parentId", foodId)
                }
                db.insert("categories", null, cv)
            }
        }

        // Subcategories for Transport
        insertedIds["Transport"]?.let { transId ->
            val transSubs = listOf("auto", "bus", "fuel", "cab")
            for (sub in transSubs) {
                val cv = ContentValues().apply {
                    put("name", sub)
                    put("type", TransactionType.EXPENSE.name)
                    put("icon", "🚕")
                    put("color", 0xFFFF9800.toInt())
                    put("parentId", transId)
                }
                db.insert("categories", null, cv)
            }
        }

        // Seed some initial demo transactions matching user's observed history
        val now = System.currentTimeMillis()
        val oneDay = 24L * 60L * 60L * 1000L
        val demoTransactions = listOf(
            TransactionEntity(type = TransactionType.EXPENSE, amount = 27.0, date = now, accountId = 2, note = "Milk 🥛", description = "Food / groceries"),
            TransactionEntity(type = TransactionType.EXPENSE, amount = 57.0, date = now - oneDay, accountId = 2, note = "Water & Snack", description = "Food / water"),
            TransactionEntity(type = TransactionType.EXPENSE, amount = 2200.0, date = now - (2 * oneDay), accountId = 3, note = "loan given", description = "loan"),
            TransactionEntity(type = TransactionType.EXPENSE, amount = 80.0, date = now - (2 * oneDay), accountId = 2, note = "Dinner", description = "Food / Eating out"),
            TransactionEntity(type = TransactionType.EXPENSE, amount = 30.0, date = now - (2 * oneDay), accountId = 2, note = "Auto ride", description = "Transport / auto")
        )

        for (tx in demoTransactions) {
            val cv = ContentValues().apply {
                put("type", tx.type.name)
                put("amount", tx.amount)
                put("date", tx.date)
                put("accountId", tx.accountId)
                put("toAccountId", tx.toAccountId)
                put("categoryId", tx.categoryId)
                put("note", tx.note)
                put("description", tx.description)
                put("createdAt", tx.createdAt)
            }
            db.insert("transactions", null, cv)
        }
    }

    // --- Accounts CRUD ---
    fun getAllAccounts(): List<AccountEntity> {
        val list = mutableListOf<AccountEntity>()
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT id, name, type, initialBalance, currency, icon, color, createdAt FROM accounts ORDER BY type ASC, name ASC", null)
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    AccountEntity(
                        id = it.getLong(0),
                        name = it.getString(1),
                        type = runCatching { AccountType.valueOf(it.getString(2)) }.getOrDefault(AccountType.CASH),
                        initialBalance = it.getDouble(3),
                        currency = it.getString(4),
                        icon = it.getString(5),
                        color = it.getInt(6),
                        createdAt = it.getLong(7)
                    )
                )
            }
        }
        return list
    }

    fun insertAccount(account: AccountEntity): Long {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("name", account.name)
            put("type", account.type.name)
            put("initialBalance", account.initialBalance)
            put("currency", account.currency)
            put("icon", account.icon)
            put("color", account.color)
            put("createdAt", account.createdAt)
        }
        val id = db.insert("accounts", null, cv)
        notifyDataChanged()
        return id
    }

    // --- Categories CRUD ---
    fun getAllCategories(): List<CategoryEntity> {
        val list = mutableListOf<CategoryEntity>()
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT id, name, type, icon, color, parentId FROM categories ORDER BY type ASC, name ASC", null)
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    CategoryEntity(
                        id = it.getLong(0),
                        name = it.getString(1),
                        type = runCatching { TransactionType.valueOf(it.getString(2)) }.getOrDefault(TransactionType.EXPENSE),
                        icon = it.getString(3),
                        color = it.getInt(4),
                        parentId = if (it.isNull(5)) null else it.getLong(5)
                    )
                )
            }
        }
        return list
    }

    // --- Transactions CRUD ---
    fun getAllTransactions(): List<TransactionEntity> {
        val list = mutableListOf<TransactionEntity>()
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT id, type, amount, date, accountId, toAccountId, categoryId, note, description, createdAt FROM transactions ORDER BY date DESC", null)
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    TransactionEntity(
                        id = it.getLong(0),
                        type = runCatching { TransactionType.valueOf(it.getString(1)) }.getOrDefault(TransactionType.EXPENSE),
                        amount = it.getDouble(2),
                        date = it.getLong(3),
                        accountId = it.getLong(4),
                        toAccountId = if (it.isNull(5)) null else it.getLong(5),
                        categoryId = if (it.isNull(6)) null else it.getLong(6),
                        note = it.getString(7) ?: "",
                        description = it.getString(8) ?: "",
                        createdAt = it.getLong(9)
                    )
                )
            }
        }
        return list
    }

    fun insertTransaction(tx: TransactionEntity): Long {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("type", tx.type.name)
            put("amount", tx.amount)
            put("date", tx.date)
            put("accountId", tx.accountId)
            put("toAccountId", tx.toAccountId)
            put("categoryId", tx.categoryId)
            put("note", tx.note)
            put("description", tx.description)
            put("createdAt", tx.createdAt)
        }
        val id = db.insert("transactions", null, cv)
        notifyDataChanged()
        return id
    }

    fun deleteTransaction(id: Long): Boolean {
        val db = writableDatabase
        val rows = db.delete("transactions", "id = ?", arrayOf(id.toString()))
        notifyDataChanged()
        return rows > 0
    }

    fun getCategoryTotals(): List<CategoryTotal> {
        val list = mutableListOf<CategoryTotal>()
        val db = readableDatabase
        val cursor = db.rawQuery("""
            SELECT categoryId, SUM(amount) as total 
            FROM transactions 
            WHERE type = 'EXPENSE' AND categoryId IS NOT NULL 
            GROUP BY categoryId 
            ORDER BY total DESC
        """.trimIndent(), null)
        cursor.use {
            while (it.moveToNext()) {
                list.add(CategoryTotal(it.getLong(0), it.getDouble(1)))
            }
        }
        return list
    }

    companion object {
        private const val DATABASE_NAME = "expense_tracker.db"
        private const val DATABASE_VERSION = 1

        @Volatile
        private var instance: ExpenseDatabase? = null

        fun getDatabase(context: Context): ExpenseDatabase {
            return instance ?: synchronized(this) {
                instance ?: ExpenseDatabase(context.applicationContext).also { instance = it }
            }
        }
    }
}
