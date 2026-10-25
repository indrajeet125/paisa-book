package com.example.expensetracker.data.repository

import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.example.expensetracker.data.backup.BackupData
import com.example.expensetracker.data.backup.BackupRules
import com.example.expensetracker.data.db.AccountDao
import com.example.expensetracker.data.db.CategoryDao
import com.example.expensetracker.data.db.GroupDao
import com.example.expensetracker.data.db.PersonDao
import com.example.expensetracker.data.db.SettlementDao
import com.example.expensetracker.data.db.SharedExpenseDao
import com.example.expensetracker.data.db.TransactionDao
import com.example.expensetracker.data.db.payerEntities
import com.example.expensetracker.data.db.shareEntities
import com.example.expensetracker.data.db.toDomain
import com.example.expensetracker.data.db.toEntity
import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.FriendGroup
import com.example.expensetracker.domain.model.Person
import com.example.expensetracker.domain.model.Settlement
import com.example.expensetracker.domain.model.SharedExpense
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.repository.AccountRepository
import com.example.expensetracker.domain.repository.CategoryRepository
import com.example.expensetracker.domain.repository.GroupRepository
import com.example.expensetracker.domain.repository.PersonRepository
import com.example.expensetracker.domain.repository.SettlementRepository
import com.example.expensetracker.domain.repository.SharedExpenseRepository
import com.example.expensetracker.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// Repositories guard the invariants that would corrupt the ledger if violated. Friendlier,
// field-level validation for forms lives in the domain layer.

typealias Clock = () -> Long

private fun createdAt(existing: Long, now: Long) = if (existing == 0L) now else existing

class RoomAccountRepository(
    private val dao: AccountDao,
    private val clock: Clock = System::currentTimeMillis,
) : AccountRepository {
    override fun observeAccounts(includeArchived: Boolean): Flow<List<Account>> =
        dao.observeAll(includeArchived).map { list -> list.map { it.toDomain() } }

    override suspend fun getAccount(id: String): Account? = dao.get(id)?.toDomain()

    override suspend fun save(account: Account): Account {
        require(account.name.isNotBlank()) { "Account name is required" }
        val now = clock()
        val saved = account.copy(createdAt = createdAt(account.createdAt, now), updatedAt = now)
        dao.upsert(saved.toEntity())
        return saved
    }

    override suspend fun delete(id: String) = dao.delete(id)
}

class RoomCategoryRepository(
    private val dao: CategoryDao,
    /** Needed only by [merge], which must change several tables at once. */
    private val db: RoomDatabase? = null,
    private val clock: Clock = System::currentTimeMillis,
) : CategoryRepository {

    /**
     * Combines each duplicate (key) into the category to keep (value), all or nothing: entries,
     * shared expenses, budgets (the kept category's budget wins), subcategories, recurring rules
     * and templates move over, then the duplicate is deleted. Subcategories are done before main
     * categories so a main category is empty when it goes.
     */
    override suspend fun merge(duplicates: Map<String, String>) {
        if (duplicates.isEmpty()) return
        val block: suspend () -> Unit = {
            val now = clock()
            val rows = duplicates.keys.associateWith { dao.get(it) }
            val ordered = duplicates.entries.sortedBy { if (rows[it.key]?.parentId != null) 0 else 1 }
            for ((from, into) in ordered) {
                val a = rows[from] ?: continue
                val b = dao.get(into) ?: continue
                require(a.id != b.id && a.kind == b.kind) { "Only categories of the same kind can be combined" }
                require(a.parentId != null || b.parentId == null) { "A main category can only be combined with a main category" }
                dao.moveTransactions(from, into, now)
                dao.moveExpenses(from, into, now)
                if (dao.budgetCount(into) > 0) dao.deleteBudgets(from) else dao.moveBudgets(from, into, now)
                dao.moveSubcategories(from, into)
            }
            // Templates keep the category inside their stored JSON.
            val remapped = BackupRules.remapCategories(BackupData(recurringRules = dao.recurringRules(), bookmarks = dao.bookmarks()), duplicates)
            val oldRules = dao.recurringRules().associateBy { it.id }
            remapped.recurringRules.filter { it.templateJson != oldRules[it.id]?.templateJson }.forEach { dao.setRuleTemplate(it.id, it.templateJson, now) }
            val oldBookmarks = dao.bookmarks().associateBy { it.id }
            remapped.bookmarks.filter { it.templateJson != oldBookmarks[it.id]?.templateJson }.forEach { dao.setBookmarkTemplate(it.id, it.templateJson, now) }
            ordered.forEach { (from, _) -> if (rows[from] != null) dao.delete(from) }
        }
        if (db != null) db.withTransaction { block() } else block()
    }
    override fun observeCategories(): Flow<List<Category>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun getCategory(id: String): Category? = dao.get(id)?.toDomain()

    override suspend fun save(category: Category): Category {
        require(category.name.isNotBlank()) { "Category name is required" }
        require(category.parentId != category.id) { "A category cannot be its own parent" }
        dao.upsert(category.toEntity())
        return category
    }

    override suspend fun delete(id: String) = dao.delete(id)
}

class RoomTransactionRepository(
    private val dao: TransactionDao,
    private val clock: Clock = System::currentTimeMillis,
) : TransactionRepository {
    override fun observeTransactions(): Flow<List<Transaction>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeTransactionsBetween(fromInclusive: Long, toExclusive: Long): Flow<List<Transaction>> =
        dao.observeBetween(fromInclusive, toExclusive).map { list -> list.map { it.toDomain() } }

    override suspend fun getTransaction(id: String): Transaction? = dao.get(id)?.toDomain()

    override suspend fun save(transaction: Transaction): Transaction {
        validate(transaction)
        val now = clock()
        val saved = transaction.copy(createdAt = createdAt(transaction.createdAt, now), updatedAt = now)
        dao.upsert(saved.toEntity())
        return saved
    }

    /** Checks every entry first, then writes them in one database transaction: all or nothing. */
    override suspend fun saveAll(transactions: List<Transaction>) {
        transactions.forEach { validate(it) }
        val now = clock()
        dao.upsertAll(transactions.map { it.copy(createdAt = createdAt(it.createdAt, now), updatedAt = now).toEntity() })
    }

    private fun validate(transaction: Transaction) {
        require(transaction.amountMinor > 0) { "Amount must be greater than zero" }
        if (transaction.type == TransactionType.TRANSFER) {
            require(transaction.toAccountId != null && transaction.toAccountId != transaction.accountId) {
                "A transfer needs two different accounts"
            }
            require(transaction.categoryId == null) { "Transfers have no category" }
        } else {
            require(transaction.toAccountId == null && transaction.toAmountMinor == null) {
                "Only transfers have a target account"
            }
        }
    }

    override suspend fun delete(id: String) = dao.softDelete(id, clock())

    override suspend fun restore(id: String) = dao.restore(id, clock())
}

class RoomPersonRepository(
    private val dao: PersonDao,
    private val clock: Clock = System::currentTimeMillis,
) : PersonRepository {
    override fun observePeople(includeArchived: Boolean): Flow<List<Person>> =
        dao.observeAll(includeArchived).map { list -> list.map { it.toDomain() } }

    override suspend fun getPerson(id: String): Person? = dao.get(id)?.toDomain()

    override suspend fun getSelf(): Person =
        checkNotNull(dao.getSelf()) { "Database has no owner person" }.toDomain()

    override suspend fun save(person: Person): Person {
        require(person.name.isNotBlank()) { "Name is required" }
        val self = dao.getSelf()
        require(person.isSelf == (self?.id == person.id)) { "There must be exactly one owner person" }
        val now = clock()
        val saved = person.copy(createdAt = createdAt(person.createdAt, now), updatedAt = now)
        dao.upsert(saved.toEntity())
        return saved
    }

    override suspend fun delete(id: String) {
        require(dao.getSelf()?.id != id) { "The owner cannot be deleted" }
        dao.delete(id)
    }
}

class RoomGroupRepository(
    private val dao: GroupDao,
    private val personDao: PersonDao,
    private val clock: Clock = System::currentTimeMillis,
) : GroupRepository {
    override fun observeGroups(includeArchived: Boolean): Flow<List<FriendGroup>> =
        dao.observeAll(includeArchived).map { list -> list.map { it.toDomain() } }

    override suspend fun getGroup(id: String): FriendGroup? = dao.get(id)?.toDomain()

    override suspend fun save(group: FriendGroup): FriendGroup {
        require(group.name.isNotBlank()) { "Group name is required" }
        val selfId = checkNotNull(personDao.getSelf()) { "Database has no owner person" }.id
        val now = clock()
        val saved = group.copy(
            memberIds = (listOf(selfId) + group.memberIds).distinct(),
            createdAt = createdAt(group.createdAt, now),
            updatedAt = now,
        )
        dao.replace(saved.toEntity(), saved.memberIds)
        return saved
    }

    override suspend fun delete(id: String) = dao.delete(id)
}

class RoomSharedExpenseRepository(
    private val dao: SharedExpenseDao,
    private val personDao: PersonDao,
    private val clock: Clock = System::currentTimeMillis,
) : SharedExpenseRepository {
    override fun observeExpenses(): Flow<List<SharedExpense>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeGroupExpenses(groupId: String): Flow<List<SharedExpense>> =
        dao.observeByGroup(groupId).map { list -> list.map { it.toDomain() } }

    override suspend fun getExpense(id: String): SharedExpense? = dao.get(id)?.toDomain()

    override suspend fun save(expense: SharedExpense): SharedExpense {
        require(expense.totalMinor > 0) { "Amount must be greater than zero" }
        require(expense.payers.isNotEmpty()) { "Someone must have paid" }
        require(expense.shares.isNotEmpty()) { "At least one person must share the expense" }
        require(expense.payers.all { it.amountMinor > 0 }) { "Paid amounts must be greater than zero" }
        require(expense.shares.all { it.amountMinor >= 0 }) { "Shares cannot be negative" }
        require(expense.payers.map { it.personId }.toSet().size == expense.payers.size) { "Duplicate payer" }
        require(expense.shares.map { it.personId }.toSet().size == expense.shares.size) { "Duplicate participant" }
        require(expense.payers.sumOf { it.amountMinor } == expense.totalMinor) { "Paid amounts must add up to the total" }
        require(expense.shares.sumOf { it.amountMinor } == expense.totalMinor) { "Shares must add up to the total" }
        val selfId = personDao.getSelf()?.id
        require(expense.payers.all { it.accountId == null || it.personId == selfId }) {
            "Only your own payment can come from one of your accounts"
        }
        val now = clock()
        val saved = expense.copy(createdAt = createdAt(expense.createdAt, now), updatedAt = now)
        dao.replace(saved.toEntity(), saved.payerEntities(), saved.shareEntities())
        return saved
    }

    override suspend fun delete(id: String) = dao.softDelete(id, clock())

    override suspend fun restore(id: String) = dao.restore(id, clock())
}

class RoomSettlementRepository(
    private val dao: SettlementDao,
    private val clock: Clock = System::currentTimeMillis,
) : SettlementRepository {
    override fun observeSettlements(): Flow<List<Settlement>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeGroupSettlements(groupId: String): Flow<List<Settlement>> =
        dao.observeByGroup(groupId).map { list -> list.map { it.toDomain() } }

    override suspend fun save(settlement: Settlement): Settlement {
        require(settlement.amountMinor > 0) { "Amount must be greater than zero" }
        require(settlement.fromPersonId != settlement.toPersonId) { "Payer and receiver must differ" }
        val now = clock()
        val saved = settlement.copy(createdAt = createdAt(settlement.createdAt, now), updatedAt = now)
        dao.upsert(saved.toEntity())
        return saved
    }

    override suspend fun delete(id: String) = dao.softDelete(id, clock())

    override suspend fun restore(id: String) = dao.restore(id, clock())
}
