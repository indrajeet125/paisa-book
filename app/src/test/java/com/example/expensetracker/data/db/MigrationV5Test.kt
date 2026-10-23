package com.example.expensetracker.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.expensetracker.data.repository.RoomSavingsGoalRepository
import com.example.expensetracker.data.repository.RoomShoppingRepository
import com.example.expensetracker.domain.model.GoalContribution
import com.example.expensetracker.domain.model.SavingsGoal
import com.example.expensetracker.domain.model.ShoppingItem
import com.example.expensetracker.domain.model.ShoppingList
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * Builds a real v4 database from the exported schema (app/schemas/.../4.json), fills it with rows,
 * then opens it with the current code so MIGRATION_4_5 runs and Room validates the result.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MigrationV5Test {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "migration-v5-test.db"
    private var db: AppDatabase? = null

    @Before
    fun createV4Database() {
        context.deleteDatabase(name)
        val schema = Json.parseToJsonElement(File("schemas/${AppDatabase::class.java.name}/4.json").readText())
            .jsonObject.getValue("database").jsonObject
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { v4 ->
            for (entity in schema.getValue("entities").jsonArray) {
                val e = entity.jsonObject
                val table = e.getValue("tableName").jsonPrimitive.content
                v4.execSQL(e.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                e["indices"]?.jsonArray?.forEach { index ->
                    v4.execSQL(index.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
            schema.getValue("setupQueries").jsonArray.forEach { v4.execSQL(it.jsonPrimitive.content) }

            v4.execSQL("INSERT INTO account VALUES ('cash', 'Cash', 'CASH', 'Cash', 'INR', 50000, 1, 0, 0, '💵', 0, 1, 1)")
            v4.execSQL("INSERT INTO category VALUES ('food', 'Food', 'EXPENSE', NULL, '🍔', 0, 0)")
            v4.execSQL("INSERT INTO person VALUES ('me', 'You', NULL, NULL, 1, 0, 1, 1)")
            v4.execSQL("INSERT INTO person VALUES ('rahul', 'Rahul', NULL, NULL, 0, 0, 1, 1)")
            v4.execSQL(
                "INSERT INTO txn VALUES ('t1', 'EXPENSE', 2700, 'INR', 1000, 'cash', NULL, NULL, 'food', 'Milk', '', 1, 1, NULL, NULL)"
            )
            v4.execSQL("INSERT INTO settlement VALUES ('s1', 'rahul', 'me', 5000, 'INR', 2000, NULL, 'cash', 'Repaid', 1, 1, NULL)")
            v4.version = 4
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
    fun existingRowsSurviveWithEmptyNewFields() = runTest {
        val database = open()
        val txn = database.transactionDao().observeAll().first().single()
        assertEquals(2700L, txn.amountMinor)
        assertEquals("Milk", txn.note)
        assertNull(txn.worth)

        val settlement = database.backupDao().snapshot().settlements.single()
        assertEquals(5000L, settlement.amountMinor)
        assertFalse(settlement.isLoan)
        assertNull(settlement.dueAt)
        assertEquals(0, settlement.interestBp)

        assertNull(database.backupDao().snapshot().categories.single().budgetGroup)
    }

    @Test
    fun goalsWorkAfterMigrationAndContributionsGoWithTheirGoal() = runTest {
        val repo = RoomSavingsGoalRepository(open()) { 10 }
        repo.saveGoal(SavingsGoal(id = "bike", name = " Bike ", targetMinor = 8_000_000, currency = "INR"))
        repo.addContribution(GoalContribution(goalId = "bike", amountMinor = 500_000, date = 5, accountId = "cash"))
        repo.addContribution(GoalContribution(goalId = "bike", amountMinor = -100_000, date = 6))

        val goal = repo.observeGoals().first().single()
        assertEquals("Bike", goal.name) // trimmed
        assertEquals(10L, goal.createdAt)
        assertEquals(400_000L, repo.observeContributions().first().sumOf { it.amountMinor })

        repo.deleteGoal("bike")
        assertTrue(repo.observeContributions().first().isEmpty())
    }

    @Test
    fun shoppingItemsGoWithTheirList() = runTest {
        val repo = RoomShoppingRepository(open()) { 20 }
        repo.saveList(ShoppingList(id = "week", name = "Weekly", budgetMinor = 200_000, currency = "INR"))
        repo.saveItem(ShoppingItem(listId = "week", name = "Rice", quantity = 2, priceMinor = 6_000))
        assertEquals(1, repo.observeItems().first().size)
        repo.deleteList("week")
        assertTrue(repo.observeItems().first().isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZeroContribution() = runTest {
        RoomSavingsGoalRepository(open()).addContribution(GoalContribution(goalId = "x", amountMinor = 0, date = 1))
    }
}
