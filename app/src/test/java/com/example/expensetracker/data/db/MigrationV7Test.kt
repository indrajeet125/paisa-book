package com.example.expensetracker.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.expensetracker.data.repository.RoomCaptureRepository
import com.example.expensetracker.data.repository.RoomShoppingRepository
import com.example.expensetracker.domain.capture.ParsedAlert
import com.example.expensetracker.domain.model.CaptureStatus
import com.example.expensetracker.domain.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * Builds a real v6 database from the exported schema (app/schemas/.../6.json) with a shopping list,
 * then opens it with the current code so MIGRATION_6_7 runs and Room validates the result.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MigrationV7Test {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "migration-v7-test.db"
    private var db: AppDatabase? = null

    @Before
    fun createV6Database() {
        context.deleteDatabase(name)
        val schema = Json.parseToJsonElement(File("schemas/${AppDatabase::class.java.name}/6.json").readText())
            .jsonObject.getValue("database").jsonObject
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { v6 ->
            for (entity in schema.getValue("entities").jsonArray) {
                val e = entity.jsonObject
                val table = e.getValue("tableName").jsonPrimitive.content
                v6.execSQL(e.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                e["indices"]?.jsonArray?.forEach { index ->
                    v6.execSQL(index.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
            schema.getValue("setupQueries").jsonArray.forEach { v6.execSQL(it.jsonPrimitive.content) }
            v6.execSQL("INSERT INTO person VALUES ('me', 'You', NULL, NULL, 1, 0, 1, 1)")
            v6.execSQL("INSERT INTO shopping_list VALUES ('week', 'Weekly', 200000, 'INR', 0, 1, 1, 999)")
            v6.version = 6
        }
    }

    @After
    fun tearDown() {
        db?.close()
        context.deleteDatabase(name)
        LegacyDatabaseBackup.backupFileFor(context.getDatabasePath(name)).delete()
    }

    private fun alert(amount: Long, ref: String?) = ParsedAlert(TransactionType.EXPENSE, amount, "INR", "Swiggy", ref, "1234")

    @Test
    fun existingDataStaysAndTheReviewListWorks() = runTest {
        val database = AppDatabase.build(context, name).also { db = it }
        val list = RoomShoppingRepository(database).observeLists().first().single()
        assertEquals(999L, list.deadline)

        var now = 10_000_000L
        val captures = RoomCaptureRepository(database) { now }
        assertTrue(captures.add(alert(25_000, "412345678901"), "com.phonepe.app", now))
        // The bank's SMS about the same payment a minute later is not added again.
        assertFalse(captures.add(alert(25_000, null), "com.google.android.apps.messaging", now + 60_000))
        assertTrue(captures.add(alert(9_900, null), "pasted", now + 60_000))

        val pending = captures.observePending().first()
        assertEquals(listOf(9_900L, 25_000L), pending.map { it.amountMinor })
        assertEquals("1234", pending.last().accountHint)

        captures.setStatus(pending.first().id, CaptureStatus.ADDED)
        assertEquals(listOf(25_000L), captures.observePending().first().map { it.amountMinor })

        // A handled payment still blocks a late copy, until it is a month old and cleaned up.
        assertFalse(captures.add(alert(9_900, null), "pasted", now + 120_000))
        now += 31L * 24 * 60 * 60 * 1000
        assertTrue(captures.add(alert(9_900, null), "pasted", now))
        assertEquals(0, database.captureDao().since(0).count { it.status == CaptureStatus.ADDED })
    }
}
