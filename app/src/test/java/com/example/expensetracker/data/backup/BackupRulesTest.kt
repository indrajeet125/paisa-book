package com.example.expensetracker.data.backup

import com.example.expensetracker.data.db.AccountEntity
import com.example.expensetracker.data.db.ExpensePayerEntity
import com.example.expensetracker.data.db.ExpenseShareEntity
import com.example.expensetracker.data.db.PersonEntity
import com.example.expensetracker.data.db.SettlementEntity
import com.example.expensetracker.data.db.SharedExpenseEntity
import com.example.expensetracker.data.db.TransactionEntity
import com.example.expensetracker.domain.model.AccountType
import com.example.expensetracker.domain.model.SplitType
import com.example.expensetracker.domain.model.TransactionType
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupRulesTest {

    private fun person(id: String, self: Boolean = false, updated: Long = 1) =
        PersonEntity(id, id, null, null, self, false, 1, updated)

    private fun account(id: String, updated: Long = 1, opening: Long = 0) =
        AccountEntity(id, id, AccountType.CASH, "Cash", "INR", opening, true, false, 0, "💵", 0, 1, updated)

    private fun txn(id: String, account: String, amount: Long = 100, updated: Long = 1) =
        TransactionEntity(id, TransactionType.EXPENSE, amount, "INR", 1, account, null, null, null, "", "", 1, updated, null)

    private fun expense(id: String, payer: String, friend: String, updated: Long = 1): Triple<SharedExpenseEntity, ExpensePayerEntity, List<ExpenseShareEntity>> =
        Triple(
            SharedExpenseEntity(id, "Dinner", 1000, "INR", 1, null, null, "", SplitType.EQUAL, null, 1, updated, null),
            ExpensePayerEntity(id, payer, 1000, null),
            listOf(ExpenseShareEntity(id, payer, 500, null, null, null), ExpenseShareEntity(id, friend, 500, null, null, null)),
        )

    private fun deviceA(): BackupData {
        val (e, p, s) = expense("e1", "selfA", "rahul")
        return BackupData(
            accounts = listOf(account("cash")),
            people = listOf(person("selfA", self = true), person("rahul")),
            transactions = listOf(txn("t1", "cash")),
            expenses = listOf(e), payers = listOf(p), shares = s,
        )
    }

    @Test
    fun validBackupHasNoProblems() {
        assertTrue(BackupRules.validate(deviceA()).isEmpty())
    }

    @Test
    fun detectsBrokenReferencesAndSums() {
        val broken = deviceA().copy(
            transactions = listOf(txn("t1", "missing")),
            shares = deviceA().shares.take(1),
        )
        val problems = BackupRules.validate(broken)
        assertTrue(problems.any { "missing account" in it })
        assertTrue(problems.any { "shares do not add up" in it })
        assertTrue(BackupRules.validate(broken.copy(people = emptyList())).any { "owner" in it })
    }

    @Test
    fun mergingTheSameBackupTwiceAddsNothing() {
        val a = deviceA()
        val once = BackupRules.merge(a, a)
        assertEquals(a.counts(), once.counts())
        assertEquals(once, BackupRules.merge(once, a))
    }

    @Test
    fun mergeOntoFreshDevice_unifiesOwnerAndKeepsBalances() {
        val freshB = BackupData(people = listOf(person("selfB", self = true)))
        val merged = BackupRules.merge(freshB, deviceA())
        assertTrue(BackupRules.validate(merged).isEmpty())
        assertEquals(listOf("selfB"), merged.people.filter { it.isSelf }.map { it.id })
        assertEquals("selfB", merged.payers.single().personId)
        assertEquals(setOf("selfB", "rahul"), merged.shares.map { it.personId }.toSet())
        assertEquals(1, merged.transactions.size)
    }

    @Test
    fun mergeKeepsNewerVersionOfEachRecord() {
        val local = deviceA().copy(accounts = listOf(account("cash", updated = 5, opening = 111)))
        val incoming = deviceA().copy(
            accounts = listOf(account("cash", updated = 9, opening = 999)),
            transactions = listOf(txn("t1", "cash", amount = 1, updated = 0), txn("t2", "cash")),
        )
        val merged = BackupRules.merge(local, incoming)
        assertEquals(999L, merged.accounts.single().openingBalanceMinor)
        assertEquals(100L, merged.transactions.single { it.id == "t1" }.amountMinor) // local was newer
        assertEquals(2, merged.transactions.size)
    }

    @Test
    fun editedExpenseBringsItsOwnPayersAndShares() {
        val (e2, p2, s2) = expense("e1", "rahul", "selfA", updated = 9)
        val incoming = deviceA().copy(expenses = listOf(e2), payers = listOf(p2), shares = s2)
        val merged = BackupRules.merge(deviceA(), incoming)
        assertEquals("rahul", merged.payers.single().personId)
        assertEquals(2, merged.shares.size)
    }

    @Test
    fun settlementsReferencingOwnerAreRemapped() {
        val s = SettlementEntity("s1", "rahul", "selfA", 500, "INR", 2, null, null, "", 1, 1, null)
        val merged = BackupRules.merge(BackupData(people = listOf(person("selfB", self = true))), deviceA().copy(settlements = listOf(s)))
        assertEquals("selfB", merged.settlements.single().toPersonId)
    }

    @Test
    fun payloadRoundTripsThroughJson() {
        val payload = BackupPayload(BackupSettings("INR", listOf(BackupRate("USD", "INR", "83.2", 5))), deviceA())
        val json = Json { encodeDefaults = true }
        val text = json.encodeToString(BackupPayload.serializer(), payload)
        assertEquals(payload, json.decodeFromString(BackupPayload.serializer(), text))
    }
}
