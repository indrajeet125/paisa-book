package com.example.expensetracker.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.expensetracker.data.repository.RoomShoppingRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * Builds a real v5 database from the exported schema (app/schemas/.../5.json) with a shopping list,
 * then opens it with the current code so MIGRATION_5_6 runs and Room validates the result.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MigrationV6Test {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "migration-v6-test.db"
    private var db: AppDatabase? = null

    @Before
    fun createV5Database() {
        context.deleteDatabase(name)
        val schema = Json.parseToJsonElement(File("schemas/${AppDatabase::class.java.name}/5.json").readText())
            .jsonObject.getValue("database").jsonObject
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { v5 ->
            for (entity in schema.getValue("entities").jsonArray) {
                val e = entity.jsonObject
                val table = e.getValue("tableName").jsonPrimitive.content
                v5.execSQL(e.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                e["indices"]?.jsonArray?.forEach { index ->
                    v5.execSQL(index.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
            schema.getValue("setupQueries").jsonArray.forEach { v5.execSQL(it.jsonPrimitive.content) }
            v5.execSQL("INSERT INTO person VALUES ('me', 'You', NULL, NULL, 1, 0, 1, 1)")
            v5.execSQL("INSERT INTO shopping_list VALUES ('week', 'Weekly', 200000, 'INR', 0, 1, 1)")
            v5.execSQL("INSERT INTO shopping_item VALUES ('rice', 'week', 'Rice', 2, 6000, 0, 0)")
            v5.version = 5
        }
    }

    @After
    fun tearDown() {
        db?.close()
        context.deleteDatabase(name)
        LegacyDatabaseBackup.backupFileFor(context.getDatabasePath(name)).delete()
    }

    @Test
    fun existingListsKeepTheirItemsAndGetNoDeadline() = runTest {
        val repo = RoomShoppingRepository(AppDatabase.build(context, name).also { db = it }) { 50 }
        val list = repo.observeLists().first().single()
        assertEquals(200_000L, list.budgetMinor)
        assertNull(list.deadline)
        assertEquals(listOf("Rice"), repo.observeItems().first().map { it.name })

        // The new column takes a value.
        repo.saveList(list.copy(deadline = 123_456_789))
        assertEquals(123_456_789L, repo.observeLists().first().single().deadline)
    }
}
