package com.example.expensetracker.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.newId

/** Seeded categories use automatic chart colours; users can pick their own later. */
private const val AUTO_COLOR = 0

/**
 * Generic starter data for a fresh install. Contains no personal information: the user adds
 * their own accounts on first launch.
 */
internal object DefaultData {

    private class Seed(
        val name: String,
        val kind: CategoryKind,
        val icon: String,
        val color: Long,
        val subcategories: List<String> = emptyList(),
    )

    private val categories = listOf(
        Seed("Food", CategoryKind.EXPENSE, "🍲", 0xFFFF5252, listOf("Groceries", "Eating out", "Milk", "Water")),
        Seed("Transport", CategoryKind.EXPENSE, "🚕", 0xFFFF9800, listOf("Auto", "Bus", "Fuel", "Cab")),
        Seed("Shopping", CategoryKind.EXPENSE, "🛒", 0xFF9C27B0),
        Seed("Bills", CategoryKind.EXPENSE, "🧾", 0xFF3F51B5, listOf("Electricity", "Mobile", "Internet")),
        Seed("Rent", CategoryKind.EXPENSE, "🏠", 0xFF795548),
        Seed("Health", CategoryKind.EXPENSE, "💊", 0xFF009688),
        Seed("Entertainment", CategoryKind.EXPENSE, "🎬", 0xFFE91E63),
        Seed("Education", CategoryKind.EXPENSE, "📚", 0xFF673AB7),
        Seed("Other", CategoryKind.EXPENSE, "📦", 0xFF607D8B),
        Seed("Salary", CategoryKind.INCOME, "💼", 0xFF2196F3),
        Seed("Business", CategoryKind.INCOME, "🏢", 0xFF03A9F4),
        Seed("Gift", CategoryKind.INCOME, "🎁", 0xFF8BC34A),
        Seed("Interest", CategoryKind.INCOME, "🏦", 0xFF00BCD4),
        Seed("Other", CategoryKind.INCOME, "💰", 0xFF4CAF50),
    )

    fun insertSelfPerson(db: SupportSQLiteDatabase, now: Long): String {
        val id = newId()
        db.execSQL(
            "INSERT INTO person (id, name, phone, email, isSelf, archived, createdAt, updatedAt) " +
                "VALUES (?, ?, NULL, NULL, 1, 0, ?, ?)",
            arrayOf<Any?>(id, "You", now, now),
        )
        return id
    }

    fun insertDefaultCategories(db: SupportSQLiteDatabase) {
        categories.forEachIndexed { index, seed ->
            val parentId = insertCategory(db, seed.name, seed.kind, null, seed.icon, AUTO_COLOR, index)
            seed.subcategories.forEachIndexed { subIndex, sub ->
                insertCategory(db, sub, seed.kind, parentId, seed.icon, AUTO_COLOR, subIndex)
            }
        }
    }

    fun insertCategory(
        db: SupportSQLiteDatabase,
        name: String,
        kind: CategoryKind,
        parentId: String?,
        icon: String,
        color: Int,
        sortOrder: Int,
    ): String {
        val id = newId()
        db.execSQL(
            "INSERT INTO category (id, name, kind, parentId, icon, color, sortOrder) VALUES (?, ?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(id, name, kind.name, parentId, icon, color, sortOrder),
        )
        return id
    }
}
