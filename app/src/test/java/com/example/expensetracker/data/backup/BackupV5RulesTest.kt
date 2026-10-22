package com.example.expensetracker.data.backup

import com.example.expensetracker.data.db.GoalContributionEntity
import com.example.expensetracker.data.db.PersonEntity
import com.example.expensetracker.data.db.SavingsGoalEntity
import com.example.expensetracker.data.db.ShoppingItemEntity
import com.example.expensetracker.data.db.ShoppingListEntity
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Backup checks and merge for the schema v5 tables (savings goals, shopping lists). */
class BackupV5RulesTest {

    private val owner = PersonEntity("self", "You", null, null, true, false, 1, 1)

    private fun goal(id: String, name: String = id, updated: Long = 1) =
        SavingsGoalEntity(id, name, 100_000, "INR", null, "🎯", false, 1, updated)

    private fun contribution(id: String, goal: String, amount: Long = 1_000) =
        GoalContributionEntity(id, goal, amount, 1, "", null, 1)

    private fun list(id: String, name: String = id, updated: Long = 1) =
        ShoppingListEntity(id, name, null, "INR", false, 1, updated)

    private fun item(id: String, list: String, name: String = id) = ShoppingItemEntity(id, list, name, 1, null, false, 0)

    @Test
    fun detectsOrphanContributionsAndItems() {
        val data = BackupData(
            people = listOf(owner),
            savingsGoals = listOf(goal("bike")),
            goalContributions = listOf(contribution("c1", "bike"), contribution("c2", "gone")),
            shoppingLists = listOf(list("week")),
            shoppingItems = listOf(item("i1", "week"), item("i2", "gone").copy(quantity = 0)),
        )
        val problems = BackupRules.validate(data)
        assertTrue(problems.any { "missing goal" in it })
        assertTrue(problems.any { "missing list" in it })
        assertTrue(problems.any { "quantity below 1" in it })
    }

    @Test
    fun mergeKeepsNewerListWithItsItemsAndUnionOfContributions() {
        val local = BackupData(
            people = listOf(owner),
            savingsGoals = listOf(goal("bike")),
            goalContributions = listOf(contribution("c1", "bike")),
            shoppingLists = listOf(list("week", "Old name")),
            shoppingItems = listOf(item("old", "week")),
        )
        val incoming = BackupData(
            people = listOf(owner.copy(id = "selfB")),
            savingsGoals = listOf(goal("bike"), goal("trip")),
            goalContributions = listOf(contribution("c1", "bike"), contribution("c2", "bike"), contribution("c3", "trip")),
            shoppingLists = listOf(list("week", "New name", updated = 5)),
            shoppingItems = listOf(item("new", "week")),
        )
        val merged = BackupRules.merge(local, incoming)
        assertEquals(setOf("bike", "trip"), merged.savingsGoals.map { it.id }.toSet())
        assertEquals(setOf("c1", "c2", "c3"), merged.goalContributions.map { it.id }.toSet())
        assertEquals("New name", merged.shoppingLists.single().name)
        assertEquals(listOf("new"), merged.shoppingItems.map { it.id }) // items follow the winning list
        assertTrue(BackupRules.validate(merged).isEmpty())
        // Merging the same file again changes nothing.
        assertEquals(merged, BackupRules.merge(merged, incoming))
    }

    @Test
    fun olderBackupsWithoutV5ListsStillDecode() {
        val json = Json { ignoreUnknownKeys = true }
        val data = json.decodeFromString(BackupData.serializer(), """{"people":[]}""")
        assertTrue(data.savingsGoals.isEmpty() && data.shoppingItems.isEmpty())
    }
}
