package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.balance.BalanceEngine
import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.FriendGroup
import com.example.expensetracker.domain.model.Person
import com.example.expensetracker.domain.model.Settlement
import com.example.expensetracker.domain.model.SharedExpense
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.money.CurrencyConverter
import com.example.expensetracker.domain.money.ExchangeRate
import com.example.expensetracker.domain.money.allocate

/** A full, consistent snapshot of the local data. Deleted ledger records are already excluded. */
data class Ledger(
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val transactions: List<Transaction> = emptyList(),
    val people: List<Person> = emptyList(),
    val groups: List<FriendGroup> = emptyList(),
    val expenses: List<SharedExpense> = emptyList(),
    val settlements: List<Settlement> = emptyList(),
) {
    val selfId: String get() = people.firstOrNull { it.isSelf }?.id.orEmpty()
    fun person(id: String?) = people.firstOrNull { it.id == id }
    fun account(id: String?) = accounts.firstOrNull { it.id == id }
    fun category(id: String?) = categories.firstOrNull { it.id == id }
    fun group(id: String?) = groups.firstOrNull { it.id == id }

    /** Main category of [id] (itself when it is already a main category). */
    fun rootCategory(id: String?): Category? {
        val c = category(id) ?: return null
        return if (c.parentId == null) c else category(c.parentId) ?: c
    }

    /** Refunds received per expense (expense id → amount). Worked out once per ledger. */
    val refunds: Map<String, Long> by lazy { Refunds.byExpense(transactions) }

    fun accountBalances(): Map<String, Long> =
        BalanceEngine.accountBalances(accounts, transactions, expenses, settlements, selfId)

    fun balancesWithSelf(): Map<String, Map<String, Long>> =
        BalanceEngine.balancesWithSelf(selfId, expenses, settlements)

    /**
     * True when [personId] pays or shares in an expense, sends or receives a payment (loans included)
     * or belongs to a group. Such a friend is archived instead of deleted so the history stays whole.
     */
    fun hasHistoryWith(personId: String): Boolean =
        expenses.any { e -> e.payers.any { it.personId == personId } || e.shares.any { it.personId == personId } } ||
            settlements.any { it.fromPersonId == personId || it.toPersonId == personId } ||
            groups.any { personId in it.memberIds }
}

/** One row in the combined history of personal entries, shared expenses and payments. */
sealed interface Entry {
    val id: String
    val date: Long
    val currency: String

    data class Personal(val transaction: Transaction) : Entry {
        override val id get() = transaction.id
        override val date get() = transaction.date
        override val currency get() = transaction.currency
    }

    /** A shared expense the owner takes part in. [selfShareMinor] is what counts as their spending. */
    data class Shared(val expense: SharedExpense, val selfShareMinor: Long, val selfPaidMinor: Long) : Entry {
        override val id get() = expense.id
        override val date get() = expense.date
        override val currency get() = expense.currency
    }

    /** A repayment; it moves money but is neither income nor expense. */
    data class Payment(val settlement: Settlement) : Entry {
        override val id get() = settlement.id
        override val date get() = settlement.date
        override val currency get() = settlement.currency
    }
}

data class Totals(val incomeMinor: Long, val expenseMinor: Long, val unconverted: Int) {
    val netMinor get() = incomeMinor - expenseMinor
}

data class CategoryTotal(val category: Category?, val amountMinor: Long, val percentBp: Int)

/** Spending or income for one note text; [note] is "" for entries without a note. */
data class NoteTotal(val note: String, val amountMinor: Long, val percentBp: Int)

object Reports {

    /** Entries dated in [from, to), newest first. */
    fun entries(ledger: Ledger, from: Long = Long.MIN_VALUE, to: Long = Long.MAX_VALUE): List<Entry> {
        val selfId = ledger.selfId
        val personal = ledger.transactions.filter { it.date in from until to }.map { Entry.Personal(it) }
        val shared = ledger.expenses.filter { it.date in from until to }.mapNotNull { e ->
            val share = BalanceEngine.selfShare(e, selfId)
            val paid = BalanceEngine.selfPaid(e, selfId)
            if (share == 0L && paid == 0L) null else Entry.Shared(e, share, paid)
        }
        val payments = ledger.settlements
            .filter { it.date in from until to && (it.fromPersonId == selfId || it.toPersonId == selfId) }
            .map { Entry.Payment(it) }
        return (personal + shared + payments).sortedByDescending { it.date }
    }

    /** Income and spending of the owner, converted to [currency] where a manual rate exists. */
    fun totals(entries: List<Entry>, currency: String, rates: List<ExchangeRate>): Totals {
        var income = 0L
        var expense = 0L
        var unconverted = 0
        fun conv(minor: Long, from: String): Long =
            CurrencyConverter.convert(minor, from, currency, rates) ?: run { unconverted++; 0L }
        for (e in entries) {
            when (e) {
                is Entry.Personal -> when (e.transaction.type) {
                    TransactionType.INCOME -> income += conv(e.transaction.amountMinor, e.currency)
                    TransactionType.EXPENSE -> expense += conv(e.transaction.amountMinor, e.currency)
                    TransactionType.TRANSFER -> Unit
                }
                is Entry.Shared -> expense += conv(e.selfShareMinor, e.currency)
                is Entry.Payment -> Unit
            }
        }
        return Totals(income, expense, unconverted)
    }

    /** Totals per main category for [kind], largest first, with percentages adding up to 100 %. */
    fun categoryTotals(
        ledger: Ledger,
        entries: List<Entry>,
        kind: CategoryKind,
        currency: String,
        rates: List<ExchangeRate>,
    ): List<CategoryTotal> {
        val sums = linkedMapOf<String?, Long>()
        fun add(categoryId: String?, minor: Long, from: String) {
            val converted = CurrencyConverter.convert(minor, from, currency, rates) ?: return
            val key = ledger.rootCategory(categoryId)?.id
            sums[key] = (sums[key] ?: 0L) + converted
        }
        for (e in entries) {
            when {
                e is Entry.Personal && kind == CategoryKind.INCOME && e.transaction.type == TransactionType.INCOME ->
                    add(e.transaction.categoryId, e.transaction.amountMinor, e.currency)
                e is Entry.Personal && kind == CategoryKind.EXPENSE && e.transaction.type == TransactionType.EXPENSE ->
                    add(e.transaction.categoryId, e.transaction.amountMinor, e.currency)
                e is Entry.Shared && kind == CategoryKind.EXPENSE && e.selfShareMinor > 0 ->
                    add(e.expense.categoryId, e.selfShareMinor, e.currency)
            }
        }
        val sorted = sums.entries.filter { it.value > 0 }.sortedByDescending { it.value }
        if (sorted.isEmpty()) return emptyList()
        val percents = allocate(10_000, sorted.map { it.value })
        return sorted.mapIndexed { i, (id, amount) -> CategoryTotal(ledger.category(id), amount, percents[i].toInt()) }
    }

    /**
     * Totals grouped by note text for [kind], largest first, with percentages adding up to 100 %.
     * A personal entry's note (else its description) and a shared expense's description are used;
     * notes differing only in case or spaces are merged; entries without one share the "" key.
     */
    fun noteTotals(entries: List<Entry>, kind: CategoryKind, currency: String, rates: List<ExchangeRate>): List<NoteTotal> {
        val labels = linkedMapOf<String, String>() // key -> first spelling seen
        val sums = linkedMapOf<String, Long>()
        fun add(text: String, minor: Long, from: String) {
            val converted = CurrencyConverter.convert(minor, from, currency, rates) ?: return
            val label = text.trim().replace(Regex("\\s+"), " ")
            val key = label.lowercase()
            labels.getOrPut(key) { label }
            sums[key] = (sums[key] ?: 0L) + converted
        }
        for (e in entries) {
            when {
                e is Entry.Personal && kind == CategoryKind.INCOME && e.transaction.type == TransactionType.INCOME ->
                    add(e.transaction.note.ifBlank { e.transaction.description }, e.transaction.amountMinor, e.currency)
                e is Entry.Personal && kind == CategoryKind.EXPENSE && e.transaction.type == TransactionType.EXPENSE ->
                    add(e.transaction.note.ifBlank { e.transaction.description }, e.transaction.amountMinor, e.currency)
                e is Entry.Shared && kind == CategoryKind.EXPENSE && e.selfShareMinor > 0 ->
                    add(e.expense.description, e.selfShareMinor, e.currency)
            }
        }
        val sorted = sums.entries.filter { it.value > 0 }.sortedByDescending { it.value }
        if (sorted.isEmpty()) return emptyList()
        val percents = allocate(10_000, sorted.map { it.value })
        return sorted.mapIndexed { i, (key, amount) -> NoteTotal(labels.getValue(key), amount, percents[i].toInt()) }
    }

    /**
     * The category id and amount (in the entry's own currency) with which [e] counts towards
     * [kind]; null when it does not count (transfers, repayments, the other kind). For a shared
     * expense only the owner's share counts.
     */
    fun categoryAmount(e: Entry, kind: CategoryKind): Pair<String?, Long>? = when {
        e is Entry.Personal && kind == CategoryKind.INCOME && e.transaction.type == TransactionType.INCOME ->
            e.transaction.categoryId to e.transaction.amountMinor
        e is Entry.Personal && kind == CategoryKind.EXPENSE && e.transaction.type == TransactionType.EXPENSE ->
            e.transaction.categoryId to e.transaction.amountMinor
        e is Entry.Shared && kind == CategoryKind.EXPENSE && e.selfShareMinor > 0 -> e.expense.categoryId to e.selfShareMinor
        else -> null
    }

    /** Entries of main category [mainId] (and, when [subId] is set, only that subcategory or the main itself). */
    fun entriesOfCategory(ledger: Ledger, entries: List<Entry>, kind: CategoryKind, mainId: String, subId: String? = null): List<Entry> =
        entries.filter { e ->
            val id = categoryAmount(e, kind)?.first ?: return@filter false
            if (subId == null) ledger.rootCategory(id)?.id == mainId else id == subId
        }

    /**
     * Totals of main category [mainId] split by subcategory, largest first, percentages adding up
     * to 100 %. Entries filed on the main category itself are listed under the main category.
     */
    fun subcategoryTotals(
        ledger: Ledger,
        entries: List<Entry>,
        kind: CategoryKind,
        mainId: String,
        currency: String,
        rates: List<ExchangeRate>,
    ): List<CategoryTotal> {
        val sums = linkedMapOf<String, Long>()
        for (e in entriesOfCategory(ledger, entries, kind, mainId)) {
            val (id, minor) = categoryAmount(e, kind) ?: continue
            val converted = CurrencyConverter.convert(minor, e.currency, currency, rates) ?: continue
            val key = id ?: mainId
            sums[key] = (sums[key] ?: 0L) + converted
        }
        val sorted = sums.entries.filter { it.value > 0 }.sortedByDescending { it.value }
        if (sorted.isEmpty()) return emptyList()
        val percents = allocate(10_000, sorted.map { it.value })
        return sorted.mapIndexed { i, (id, amount) -> CategoryTotal(ledger.category(id), amount, percents[i].toInt()) }
    }

    /** Total of a category (or one subcategory, see [entriesOfCategory]) for each period between [boundaries]. */
    fun categoryPeriodTotals(
        ledger: Ledger,
        kind: CategoryKind,
        mainId: String,
        subId: String?,
        boundaries: List<Long>,
        currency: String,
        rates: List<ExchangeRate>,
    ): List<Long> {
        val all = entriesOfCategory(ledger, entries(ledger, boundaries.first(), boundaries.last()), kind, mainId, subId)
        return boundaries.zipWithNext { from, to ->
            all.filter { it.date in from until to }.sumOf { e ->
                val minor = categoryAmount(e, kind)?.second ?: 0L
                CurrencyConverter.convert(minor, e.currency, currency, rates) ?: 0L
            }
        }
    }

    /** Case-insensitive search over notes, descriptions, category, account and people names, and amounts. */
    fun search(ledger: Ledger, query: String): List<Entry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val digits = q.filter { it.isDigit() }
        return entries(ledger).filter { e ->
            val texts = when (e) {
                is Entry.Personal -> listOf(
                    e.transaction.note, e.transaction.description,
                    ledger.category(e.transaction.categoryId)?.name, ledger.rootCategory(e.transaction.categoryId)?.name,
                    ledger.account(e.transaction.accountId)?.name,
                ) + e.transaction.tags.map { "#$it" }
                is Entry.Shared -> listOf(e.expense.description, e.expense.notes, ledger.category(e.expense.categoryId)?.name) +
                    ledger.group(e.expense.groupId)?.name +
                    (e.expense.payers.map { it.personId } + e.expense.shares.map { it.personId }).map { ledger.person(it)?.name }
                is Entry.Payment -> listOf(
                    e.settlement.note,
                    ledger.person(e.settlement.fromPersonId)?.name,
                    ledger.person(e.settlement.toPersonId)?.name,
                )
            }
            val amount = when (e) {
                is Entry.Personal -> e.transaction.amountMinor
                is Entry.Shared -> e.expense.totalMinor
                is Entry.Payment -> e.settlement.amountMinor
            }
            texts.any { it?.lowercase()?.contains(q) == true } ||
                (digits.isNotEmpty() && digits == q.replace(".", "").replace(",", "") &&
                    amount.toString().contains(digits))
        }
    }
}
