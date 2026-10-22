package com.example.expensetracker.data.backup

import com.example.expensetracker.data.db.RecurringTemplateData
import com.example.expensetracker.data.db.TransactionEntity
import com.example.expensetracker.domain.model.TransactionType
import kotlinx.serialization.json.Json

/** Pure checks and merge rules for backup data. No Android or database access. */
object BackupRules {

    /** Returns human-readable problems; empty means the data can be imported safely. */
    fun validate(data: BackupData): List<String> {
        val problems = mutableListOf<String>()
        val selves = data.people.count { it.isSelf }
        if (selves != 1) problems += "Backup must contain exactly one owner person (found $selves)"

        fun dupes(name: String, ids: List<String>) {
            if (ids.toSet().size != ids.size) problems += "Duplicate ids in $name"
        }
        dupes("accounts", data.accounts.map { it.id })
        dupes("categories", data.categories.map { it.id })
        dupes("people", data.people.map { it.id })
        dupes("groups", data.groups.map { it.id })
        dupes("transactions", data.transactions.map { it.id })
        dupes("shared expenses", data.expenses.map { it.id })
        dupes("settlements", data.settlements.map { it.id })

        val accounts = data.accounts.map { it.id }.toSet()
        val categories = data.categories.map { it.id }.toSet()
        val people = data.people.map { it.id }.toSet()
        val groups = data.groups.map { it.id }.toSet()
        val expenses = data.expenses.map { it.id }.toSet()
        fun ref(ok: Boolean, what: String) {
            if (!ok) problems += what
        }

        data.categories.forEach { ref(it.parentId == null || it.parentId in categories, "Category ${it.name} has a missing parent") }
        data.groupMembers.forEach {
            ref(it.groupId in groups && it.personId in people, "Group membership points to a missing group or person")
        }
        data.transactions.forEach { t ->
            ref(t.accountId in accounts, "Transaction ${t.id} uses a missing account")
            ref(t.toAccountId == null || t.toAccountId in accounts, "Transfer ${t.id} uses a missing account")
            ref(t.categoryId == null || t.categoryId in categories, "Transaction ${t.id} uses a missing category")
            ref(t.amountMinor > 0, "Transaction ${t.id} has a non-positive amount")
            ref(t.type != TransactionType.TRANSFER || t.toAccountId != null, "Transfer ${t.id} has no target account")
        }
        data.expenses.forEach { e ->
            ref(e.groupId == null || e.groupId in groups, "Expense ${e.description} uses a missing group")
            ref(e.categoryId == null || e.categoryId in categories, "Expense ${e.description} uses a missing category")
            val paid = data.payers.filter { it.expenseId == e.id }
            val shared = data.shares.filter { it.expenseId == e.id }
            ref(e.totalMinor > 0, "Expense ${e.description} has a non-positive amount")
            ref(paid.sumOf { it.amountMinor } == e.totalMinor, "Expense ${e.description}: payments do not add up")
            ref(shared.sumOf { it.amountMinor } == e.totalMinor, "Expense ${e.description}: shares do not add up")
        }
        data.payers.forEach {
            ref(it.expenseId in expenses && it.personId in people, "Payer row points to a missing expense or person")
            ref(it.accountId == null || it.accountId in accounts, "Payer row uses a missing account")
        }
        data.shares.forEach { ref(it.expenseId in expenses && it.personId in people, "Share row points to a missing expense or person") }
        data.settlements.forEach { s ->
            ref(s.fromPersonId in people && s.toPersonId in people, "Settlement ${s.id} uses a missing person")
            ref(s.groupId == null || s.groupId in groups, "Settlement ${s.id} uses a missing group")
            ref(s.accountId == null || s.accountId in accounts, "Settlement ${s.id} uses a missing account")
            ref(s.amountMinor > 0, "Settlement ${s.id} has a non-positive amount")
        }
        data.budgets.forEach { b ->
            ref(b.categoryId == null || b.categoryId in categories, "A budget uses a missing category")
            ref(b.amountMinor > 0, "A budget has a non-positive amount")
        }
        data.comments.forEach { ref(it.expenseId in expenses, "A comment points to a missing expense") }
        val goals = data.savingsGoals.map { it.id }.toSet()
        data.savingsGoals.forEach { ref(it.targetMinor > 0, "Savings goal ${it.name} has a non-positive target") }
        data.goalContributions.forEach { c ->
            ref(c.goalId in goals, "A savings contribution points to a missing goal")
            ref(c.accountId == null || c.accountId in accounts, "A savings contribution uses a missing account")
        }
        val lists = data.shoppingLists.map { it.id }.toSet()
        data.shoppingItems.forEach { i ->
            ref(i.listId in lists, "A shopping item points to a missing list")
            ref(i.quantity >= 1, "Shopping item ${i.name} has a quantity below 1")
        }
        data.settlements.forEach { s -> ref(s.interestBp >= 0, "Loan ${s.id} has negative interest") }
        data.recurringRules.forEach { r ->
            val t = runCatching { json.decodeFromString(RecurringTemplateData.serializer(), r.templateJson) }.getOrNull()
            when {
                t == null || (t.transaction == null && t.expense == null) -> problems += "A recurring rule is damaged"
                t.transaction != null -> {
                    ref(t.transaction.accountId in accounts, "A recurring transaction uses a missing account")
                    ref(t.transaction.categoryId == null || t.transaction.categoryId in categories, "A recurring transaction uses a missing category")
                }
                else -> {
                    ref(t.expense!!.groupId == null || t.expense.groupId in groups, "A recurring expense uses a missing group")
                    ref((t.payers.map { it.personId } + t.shares.map { it.personId }).all { it in people }, "A recurring expense uses a missing person")
                    ref(t.payers.all { it.accountId == null || it.accountId in accounts }, "A recurring expense uses a missing account")
                }
            }
        }
        data.bookmarks.forEach { b ->
            val t = runCatching { json.decodeFromString(TransactionEntity.serializer(), b.templateJson) }.getOrNull()
            if (t == null) problems += "Template ${b.name} is damaged"
            else ref(t.accountId in accounts, "Template ${b.name} uses a missing account")
        }
        return problems.distinct()
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /**
     * Combines [local] with [incoming]. Records are matched by id; the newer `updatedAt` wins and
     * local wins ties, so importing the same file twice changes nothing. The two owner persons are
     * treated as the same person (the local one is kept).
     */
    fun merge(local: BackupData, incoming: BackupData): BackupData {
        val localSelf = local.people.single { it.isSelf }.id
        val incomingSelf = incoming.people.single { it.isSelf }.id
        val inc = remapPerson(incoming, from = incomingSelf, to = localSelf)

        fun <T> pick(localRows: List<T>, incomingRows: List<T>, id: (T) -> String, updatedAt: (T) -> Long): Pair<List<T>, Set<String>> {
            val result = linkedMapOf<String, T>()
            localRows.forEach { result[id(it)] = it }
            val incomingWins = mutableSetOf<String>()
            incomingRows.forEach { row ->
                val existing = result[id(row)]
                if (existing == null || updatedAt(row) > updatedAt(existing)) {
                    result[id(row)] = row
                    incomingWins += id(row)
                }
            }
            return result.values.toList() to incomingWins
        }

        val (accounts, _) = pick(local.accounts, inc.accounts, { it.id }, { it.updatedAt })
        val (people, _) = pick(local.people, inc.people.filterNot { it.id == localSelf }, { it.id }, { it.updatedAt })
        val (groups, groupsFromIncoming) = pick(local.groups, inc.groups, { it.id }, { it.updatedAt })
        val (transactions, _) = pick(local.transactions, inc.transactions, { it.id }, { it.updatedAt })
        val (expenses, expensesFromIncoming) = pick(local.expenses, inc.expenses, { it.id }, { it.updatedAt })
        val (settlements, _) = pick(local.settlements, inc.settlements, { it.id }, { it.updatedAt })
        val (savingsGoals, _) = pick(local.savingsGoals, inc.savingsGoals, { it.id }, { it.updatedAt })
        val (shoppingLists, listsFromIncoming) = pick(local.shoppingLists, inc.shoppingLists, { it.id }, { it.updatedAt })
        // Categories have no timestamp: keep local ones, add the new ones.
        val localCategoryIds = local.categories.map { it.id }.toSet()
        val categories = local.categories + inc.categories.filterNot { it.id in localCategoryIds }

        // Child rows always come from whichever side's parent won.
        fun <T> children(localRows: List<T>, incomingRows: List<T>, parentId: (T) -> String, fromIncoming: Set<String>) =
            localRows.filterNot { parentId(it) in fromIncoming } + incomingRows.filter { parentId(it) in fromIncoming }

        return BackupData(
            accounts = accounts,
            categories = categories,
            people = people,
            groups = groups,
            groupMembers = children(local.groupMembers, inc.groupMembers, { it.groupId }, groupsFromIncoming),
            transactions = transactions,
            expenses = expenses,
            payers = children(local.payers, inc.payers, { it.expenseId }, expensesFromIncoming),
            shares = children(local.shares, inc.shares, { it.expenseId }, expensesFromIncoming),
            settlements = settlements,
            budgets = pick(local.budgets, inc.budgets, { it.id }, { it.updatedAt }).first,
            recurringRules = pick(local.recurringRules, inc.recurringRules, { it.id }, { it.updatedAt }).first,
            bookmarks = pick(local.bookmarks, inc.bookmarks, { it.id }, { it.updatedAt }).first,
            // Comments and activity are never edited: keep the union.
            comments = (local.comments + inc.comments).distinctBy { it.id }.filter { c -> expenses.any { it.id == c.expenseId } },
            activity = (local.activity + inc.activity).distinctBy { it.id },
            savingsGoals = savingsGoals,
            // Contributions are never edited: keep the union for goals that exist.
            goalContributions = (local.goalContributions + inc.goalContributions).distinctBy { it.id }
                .filter { c -> savingsGoals.any { it.id == c.goalId } },
            shoppingLists = shoppingLists,
            shoppingItems = children(local.shoppingItems, inc.shoppingItems, { it.listId }, listsFromIncoming),
        )
    }

    private fun remapPerson(data: BackupData, from: String, to: String): BackupData {
        if (from == to) return data
        fun id(value: String) = if (value == from) to else value
        return data.copy(
            people = data.people.map { if (it.id == from) it.copy(id = to) else it },
            groupMembers = data.groupMembers.map { it.copy(personId = id(it.personId)) }.distinct(),
            payers = data.payers.map { it.copy(personId = id(it.personId)) },
            shares = data.shares.map { it.copy(personId = id(it.personId)) },
            settlements = data.settlements.map { it.copy(fromPersonId = id(it.fromPersonId), toPersonId = id(it.toPersonId)) },
            recurringRules = data.recurringRules.map { rule ->
                val t = runCatching { json.decodeFromString(RecurringTemplateData.serializer(), rule.templateJson) }.getOrNull()
                    ?: return@map rule
                val remapped = t.copy(
                    payers = t.payers.map { it.copy(personId = id(it.personId)) },
                    shares = t.shares.map { it.copy(personId = id(it.personId)) },
                )
                rule.copy(templateJson = json.encodeToString(RecurringTemplateData.serializer(), remapped))
            },
        )
    }
}
