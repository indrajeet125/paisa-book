package com.example.expensetracker.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.expensetracker.data.repository.RoomTransactionRepository
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * Builds a real v7 database from the exported schema (app/schemas/.../7.json) with an expense,
 * then opens it with the current code so MIGRATION_7_8 runs and Room validates the result.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MigrationV8Test {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "migration-v8-test.db"
    private var db: AppDatabase? = null

    @Before
    fun createV7Database() {
        context.deleteDatabase(name)
        val schema = Json.parseToJsonElement(File("schemas/${AppDatabase::class.java.name}/7.json").readText())
            .jsonObject.getValue("database").jsonObject
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { v7 ->
            for (entity in schema.getValue("entities").jsonArray) {
                val e = entity.jsonObject
                val table = e.getValue("tableName").jsonPrimitive.content
                v7.execSQL(e.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                e["indices"]?.jsonArray?.forEach { index ->
                    v7.execSQL(index.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
            schema.getValue("setupQueries").jsonArray.forEach { v7.execSQL(it.jsonPrimitive.content) }
            v7.execSQL("INSERT INTO person VALUES ('me', 'You', NULL, NULL, 1, 0, 1, 1)")
            v7.execSQL("INSERT INTO account VALUES ('cash', 'Cash', 'CASH', 'Cash', 'INR', 0, 1, 0, 0, '💵', 0, 1, 1)")
            v7.execSQL("INSERT INTO category VALUES ('shop', 'Shopping', 'EXPENSE', NULL, '🛒', 0, 0, NULL)")
            v7.execSQL("INSERT INTO category VALUES ('gift', 'Gift', 'INCOME', NULL, '🎁', 0, 0, NULL)")
            v7.execSQL(
                "INSERT INTO txn VALUES ('shoes', 'EXPENSE', 200000, 'INR', 10, 'cash', NULL, NULL, 'shop', 'Shoes', '', 1, 1, NULL, NULL, NULL)"
            )
            v7.version = 7
        }
    }

    @After
    fun tearDown() {
        db?.close()
        context.deleteDatabase(name)
        LegacyDatabaseBackup.backupFileFor(context.getDatabasePath(name)).delete()
    }

    @Test
    fun oldEntriesGetNoTagsAndTagsAndRefundsAreSaved() = runTest {
        val database = AppDatabase.build(context, name).also { db = it }
        val repo = RoomTransactionRepository(database.transactionDao())
        val shoes = repo.observeTransactions().first().single()
        assertEquals(200_000L, shoes.amountMinor)
        assertTrue(shoes.tags.isEmpty())
        assertNull(shoes.refundOfId)

        repo.save(shoes.copy(tags = listOf("trip", "goa")))
        repo.save(
            Transaction(
                id = "back", type = TransactionType.INCOME, amountMinor = 50_000, currency = "INR", date = 20,
                accountId = "cash", categoryId = "gift", note = "Shoe refund", refundOfId = "shoes",
            )
        )
        val all = repo.observeTransactions().first().associateBy { it.id }
        assertEquals(listOf("trip", "goa"), all.getValue("shoes").tags)
        assertEquals("shoes", all.getValue("back").refundOfId)
    }
}
