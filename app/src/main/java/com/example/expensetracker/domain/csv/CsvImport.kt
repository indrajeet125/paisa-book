package com.example.expensetracker.domain.csv

import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.money.Money
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale

/** Which column holds what. A statement has either one signed [amount] or [debit] and [credit]. */
data class CsvColumns(
    val date: Int? = null,
    val description: Int? = null,
    val amount: Int? = null,
    val debit: Int? = null,
    val credit: Int? = null,
)

/** One row read from the file, before it is saved; [problem] is set when it cannot be imported. */
data class CsvRow(
    val line: Int,
    val date: Long?,
    val type: TransactionType?,
    val amountMinor: Long?,
    val description: String,
    val problem: Problem? = null,
    val duplicate: Boolean = false,
) {
    enum class Problem { DATE, AMOUNT }
    val importable get() = problem == null && !duplicate
}

/**
 * Bank statements and other apps' exports as CSV: read the file, guess the columns from the
 * header, read dates and amounts (Indian and international formats), and mark rows that are
 * already in the app. Nothing is saved here.
 */
object CsvImport {

    /** Splits CSV text into rows of cells; handles quotes, doubled quotes, commas and line breaks in quotes. */
    fun parse(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        val t = text.removePrefix(0xFEFF.toChar().toString())
        // A semicolon file (common in Europe) when the header has more ; than ,
        val firstLine = t.substringBefore('\n')
        val sep = if (firstLine.count { it == ';' } > firstLine.count { it == ',' }) ';' else ','
        fun endCell() { row.add(cell.toString().trim()); cell.clear() }
        fun endRow() { endCell(); if (row.any { it.isNotEmpty() }) rows.add(row.toList()); row.clear() }
        while (i < t.length) {
            val c = t[i]
            when {
                quoted && c == '"' && i + 1 < t.length && t[i + 1] == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == sep -> endCell()
                !quoted && (c == '\n' || c == '\r') -> { if (c == '\r' && i + 1 < t.length && t[i + 1] == '\n') i++; endRow() }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    /** Guesses the columns from header names such as "Txn Date", "Narration", "Withdrawal Amt.", "Deposit". */
    fun guessColumns(header: List<String>): CsvColumns {
        val h = header.map { it.lowercase(Locale.ROOT) }
        // Short words ("dr", "cr") only as whole words, so "Description" is not taken for "cr".
        fun has(header: String, word: String) = if (word.length <= 2) Regex("\\b$word\\b").containsMatchIn(header) else word in header
        fun find(vararg words: String, except: Set<Int> = emptySet()) =
            h.indices.firstOrNull { i -> i !in except && words.any { has(h[i], it) } }
        val date = find("date")
        val debit = find("debit", "withdrawal", "dr", "paid out", "spent")
        val credit = find("credit", "deposit", "cr", "paid in", "received", except = setOfNotNull(debit))
        val amount = if (debit != null && credit != null) null else find("amount", "amt", except = setOfNotNull(debit, credit))
        val description = find("description", "narration", "particulars", "details", "remarks", "note", "merchant", "payee", except = setOfNotNull(date))
        return CsvColumns(date, description, amount, debit.takeIf { credit != null }, credit.takeIf { debit != null })
    }

    private val datePatterns = listOf(
        "yyyy-MM-dd", "dd/MM/yyyy", "dd-MM-yyyy", "dd.MM.yyyy", "dd MMM yyyy", "dd-MMM-yyyy", "dd MMM yy", "dd-MMM-yy", "dd/MM/yy", "dd-MM-yy",
    )

    /** "25/10/2026", "2026-10-25", "25 Oct 2026", "25-Oct-26" (day first, as Indian banks write it) → local midnight. */
    fun parseDate(text: String): Long? {
        val t = text.trim()
        if (t.isEmpty()) return null
        for (pattern in datePatterns) {
            val f = SimpleDateFormat(pattern, Locale.ENGLISH).apply { isLenient = false }
            val pos = ParsePosition(0)
            val d = f.parse(t, pos) ?: continue
            // A time after the date ("25/10/2026 14:05" or "2026-10-25T14:05") is fine; other leftovers are not.
            val rest = t.substring(pos.index)
            if (rest.isNotEmpty() && !rest.startsWith(" ") && !rest.startsWith("T")) continue
            // "25-10-26" read as the year 26: try the two-digit-year patterns instead.
            if (java.util.Calendar.getInstance().apply { time = d }.get(java.util.Calendar.YEAR) < 1970) continue
            return dayOf(d.time)
        }
        return null
    }

    /** "1,234.50", "-500", "500.00 Dr", "(250)" → (minor units, true when it is money out). */
    fun parseAmount(text: String, currency: String): Pair<Long, Boolean>? {
        var t = text.trim().replace("₹", "").replace("Rs.", "", ignoreCase = true).replace("INR", "", ignoreCase = true).trim()
        if (t.isEmpty()) return null
        var out = false
        when {
            t.endsWith("dr", ignoreCase = true) -> { out = true; t = t.dropLast(2).trim() }
            t.endsWith("cr", ignoreCase = true) -> t = t.dropLast(2).trim()
        }
        if (t.startsWith("(") && t.endsWith(")")) { out = true; t = t.drop(1).dropLast(1) }
        if (t.startsWith("-") || t.startsWith("−")) { out = !out; t = t.drop(1) }
        if (t.startsWith("+")) t = t.drop(1)
        val minor = Money.parse(t, currency) ?: return null
        return if (minor == 0L) null else minor to out
    }

    /**
     * Reads the data rows (the header is row 0) with [columns]; rows whose date, amount and
     * direction match an entry in [existing] are marked as duplicates.
     */
    fun rows(table: List<List<String>>, columns: CsvColumns, currency: String, existing: List<Transaction>): List<CsvRow> {
        val seen = existing.filter { it.deletedAt == null }.map { Triple<Long, Long, TransactionType?>(dayOf(it.date), it.amountMinor, it.type) }.toMutableSet()
        return table.drop(1).mapIndexed { index, cells ->
            fun cell(i: Int?) = i?.let { cells.getOrNull(it) }.orEmpty()
            val date = parseDate(cell(columns.date))
            val parsed: Pair<Long, Boolean>? = when {
                columns.debit != null || columns.credit != null -> {
                    parseAmount(cell(columns.debit), currency)?.let { it.first to true }
                        ?: parseAmount(cell(columns.credit), currency)?.let { it.first to false }
                }
                else -> parseAmount(cell(columns.amount), currency)
            }
            val type = parsed?.let { if (it.second) TransactionType.EXPENSE else TransactionType.INCOME }
            val problem = when {
                date == null -> CsvRow.Problem.DATE
                parsed == null -> CsvRow.Problem.AMOUNT
                else -> null
            }
            // A file can list the same payment twice too: only the first one counts.
            val key = if (problem == null) Triple(dayOf(date!!), parsed!!.first, type) else null
            val duplicate = key != null && !seen.add(key)
            CsvRow(index + 2, date, type, parsed?.first, cell(columns.description), problem, duplicate)
        }
    }

    /** The entries to save for the importable [rows], into [accountId] with the given categories. */
    fun entries(rows: List<CsvRow>, accountId: String, currency: String, expenseCategory: String, incomeCategory: String): List<Transaction> =
        rows.filter { it.importable }.map { r ->
            Transaction(
                type = r.type!!, amountMinor = r.amountMinor!!, currency = currency, date = r.date!!, accountId = accountId,
                categoryId = if (r.type == TransactionType.EXPENSE) expenseCategory else incomeCategory,
                note = r.description.take(80), description = r.description.takeIf { it.length > 80 }.orEmpty(),
                tags = listOf("imported"),
            )
        }

    private fun dayOf(millis: Long) = java.util.Calendar.getInstance().apply {
        timeInMillis = millis
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
}
