package com.example.expensetracker.domain.csv

import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType.EXPENSE
import com.example.expensetracker.domain.model.TransactionType.INCOME
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class CsvImportTest {

    private val zone = TimeZone.getDefault()

    @Before
    fun setUp() = TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))

    @After
    fun tearDown() = TimeZone.setDefault(zone)

    private fun day(y: Int, m: Int, d: Int) = Calendar.getInstance().apply { clear(); set(y, m - 1, d) }.timeInMillis

    @Test
    fun parsesQuotesCommasAndSemicolonFiles() {
        val table = CsvImport.parse("Date,Narration,Amount\r\n25/10/2026,\"Swiggy, Bangalore\",-250.00\n\n26/10/2026,\"He said \"\"hi\"\"\",100\n")
        assertEquals(3, table.size)
        assertEquals(listOf("25/10/2026", "Swiggy, Bangalore", "-250.00"), table[1])
        assertEquals("He said \"hi\"", table[2][1])
        assertEquals(listOf("Datum", "Betrag"), CsvImport.parse("Datum;Betrag\n01.10.2026;5,00")[0])
    }

    @Test
    fun guessesBankStatementColumns() {
        val hdfc = CsvImport.guessColumns(listOf("Date", "Narration", "Chq./Ref.No.", "Value Dt", "Withdrawal Amt.", "Deposit Amt.", "Closing Balance"))
        assertEquals(CsvColumns(date = 0, description = 1, amount = null, debit = 4, credit = 5), hdfc)
        val simple = CsvImport.guessColumns(listOf("Txn Date", "Description", "Amount"))
        assertEquals(CsvColumns(date = 0, description = 1, amount = 2), simple)
        val drCr = CsvImport.guessColumns(listOf("Date", "Particulars", "Dr", "Cr"))
        assertEquals(2, drCr.debit)
        assertEquals(3, drCr.credit)
    }

    @Test
    fun readsDatesInCommonFormats() {
        assertEquals(day(2026, 10, 25), CsvImport.parseDate("25/10/2026"))
        assertEquals(day(2026, 10, 25), CsvImport.parseDate("2026-10-25"))
        assertEquals(day(2026, 10, 25), CsvImport.parseDate("25 Oct 2026"))
        assertEquals(day(2026, 10, 25), CsvImport.parseDate("25-Oct-26"))
        assertEquals(day(2026, 10, 25), CsvImport.parseDate("25-10-26"))
        assertEquals(day(2026, 10, 25), CsvImport.parseDate("25/10/2026 14:05"))
        assertNull(CsvImport.parseDate("31/02/2026"))
        assertNull(CsvImport.parseDate("hello"))
    }

    @Test
    fun readsAmountsAndDirection() {
        assertEquals(123_450L to false, CsvImport.parseAmount("1,234.50", "INR"))
        assertEquals(50_000L to true, CsvImport.parseAmount("-500", "INR"))
        assertEquals(50_000L to true, CsvImport.parseAmount("500.00 Dr", "INR"))
        assertEquals(50_000L to false, CsvImport.parseAmount("₹500 Cr", "INR"))
        assertEquals(25_000L to true, CsvImport.parseAmount("(250)", "INR"))
        assertNull(CsvImport.parseAmount("", "INR"))
        assertNull(CsvImport.parseAmount("0.00", "INR"))
        assertNull(CsvImport.parseAmount("abc", "INR"))
    }

    @Test
    fun rowsMarkProblemsAndDuplicatesAndBecomeEntries() {
        val table = CsvImport.parse(
            "Date,Narration,Withdrawal,Deposit\n" +
                "25/10/2026,Swiggy,250.00,\n" +
                "25/10/2026,Salary,,50000\n" +
                "26/10/2026,Rent,15000,\n" +
                "26/10/2026,Rent,15000,\n" +
                "bad date,Uber,100,\n" +
                "27/10/2026,Empty,,\n",
        )
        val existing = listOf(Transaction(type = EXPENSE, amountMinor = 25_000, currency = "INR", date = day(2026, 10, 25) + 3_600_000, accountId = "bank", categoryId = "food"))
        val rows = CsvImport.rows(table, CsvImport.guessColumns(table[0]), "INR", existing)
        assertEquals(6, rows.size)
        assertTrue(rows[0].duplicate) // already in the app
        assertEquals(INCOME, rows[1].type)
        assertTrue(rows[2].importable)
        assertTrue(rows[3].duplicate) // listed twice in the file
        assertEquals(CsvRow.Problem.DATE, rows[4].problem)
        assertEquals(CsvRow.Problem.AMOUNT, rows[5].problem)

        val entries = CsvImport.entries(rows, "bank", "INR", expenseCategory = "other", incomeCategory = "other-in")
        assertEquals(listOf("Salary", "Rent"), entries.map { it.note })
        assertEquals(listOf("other-in", "other"), entries.map { it.categoryId })
        assertTrue(entries.all { it.accountId == "bank" && it.tags == listOf("imported") })
        assertFalse(entries.any { it.amountMinor <= 0 })
    }
}
