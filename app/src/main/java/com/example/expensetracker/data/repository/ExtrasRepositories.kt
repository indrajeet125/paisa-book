package com.example.expensetracker.data.repository

import androidx.room.withTransaction
import com.example.expensetracker.data.db.ActivityEntity
import com.example.expensetracker.data.db.AppDatabase
import com.example.expensetracker.data.db.BookmarkEntity
import com.example.expensetracker.data.db.BudgetEntity
import com.example.expensetracker.data.db.CommentEntity
import com.example.expensetracker.data.db.RecurringRuleEntity
import com.example.expensetracker.data.db.RecurringTemplateData
import com.example.expensetracker.data.db.SharedExpenseWithDetails
import com.example.expensetracker.data.db.TransactionEntity
import com.example.expensetracker.data.db.payerEntities
import com.example.expensetracker.data.db.shareEntities
import com.example.expensetracker.data.db.toDomain
import com.example.expensetracker.data.db.toEntity
import com.example.expensetracker.domain.model.ActivityEntry
import com.example.expensetracker.domain.model.Bookmark
import com.example.expensetracker.domain.model.Budget
import com.example.expensetracker.domain.model.ExpenseComment
import com.example.expensetracker.domain.model.RecurringRule
import com.example.expensetracker.domain.model.RecurringTemplate
import com.example.expensetracker.domain.model.newId
import com.example.expensetracker.domain.recurring.Recurrence
import com.example.expensetracker.domain.repository.ActivityRepository
import com.example.expensetracker.domain.repository.BookmarkRepository
import com.example.expensetracker.domain.repository.BudgetRepository
import com.example.expensetracker.domain.repository.CommentRepository
import com.example.expensetracker.domain.repository.RecurringRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val extrasJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

internal fun RecurringTemplate.toJson(): String = extrasJson.encodeToString(
    RecurringTemplateData.serializer(),
    when (this) {
        is RecurringTemplate.OfTransaction -> RecurringTemplateData(transaction = transaction.toEntity())
        is RecurringTemplate.OfExpense -> RecurringTemplateData(
            expense = expense.toEntity(), payers = expense.payerEntities(), shares = expense.shareEntities(),
        )
    },
)

internal fun recurringTemplateFromJson(json: String): RecurringTemplate {
    val data = extrasJson.decodeFromString(RecurringTemplateData.serializer(), json)
    return data.transaction?.let { RecurringTemplate.OfTransaction(it.toDomain()) }
        ?: RecurringTemplate.OfExpense(SharedExpenseWithDetails(checkNotNull(data.expense), data.payers, data.shares).toDomain())
}

internal fun RecurringRuleEntity.toDomain() = RecurringRule(
    id, recurringTemplateFromJson(templateJson), frequency, interval, startAt, endAt, generatedCount, active, createdAt, updatedAt,
)

internal fun RecurringRule.toEntity() = RecurringRuleEntity(
    id, template.toJson(), frequency, interval, startAt, endAt, generatedCount, active, createdAt, updatedAt,
)

internal fun BookmarkEntity.toDomain() = Bookmark(
    id, name, extrasJson.decodeFromString(TransactionEntity.serializer(), this.templateJson).toDomain(), createdAt, updatedAt,
)

internal fun Bookmark.toEntity() = BookmarkEntity(
    id, name, extrasJson.encodeToString(TransactionEntity.serializer(), template.toEntity()), createdAt, updatedAt,
)

class RoomBudgetRepository(private val db: AppDatabase, private val clock: Clock = System::currentTimeMillis) : BudgetRepository {
    override fun observeBudgets(): Flow<List<Budget>> = db.budgetDao().observeAll().map { list ->
        list.map { Budget(it.id, it.categoryId, it.amountMinor, it.currency, it.createdAt, it.updatedAt) }
    }

    override suspend fun save(budget: Budget) {
        require(budget.amountMinor > 0) { "Budget must be greater than zero" }
        val now = clock()
        db.budgetDao().upsert(
            BudgetEntity(
                budget.id, budget.categoryId, budget.amountMinor, budget.currency,
                if (budget.createdAt == 0L) now else budget.createdAt, now,
            )
        )
    }

    override suspend fun delete(id: String) = db.budgetDao().delete(id)
}

class RoomRecurringRepository(
    private val db: AppDatabase,
    private val clock: Clock = System::currentTimeMillis,
    /** Activity-feed line for [count] created entries, in the selected language. */
    private val createdLabel: (Int) -> String = { "Added $it recurring entries" },
) : RecurringRepository {
    override fun observeRules(): Flow<List<RecurringRule>> = db.recurringDao().observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun save(rule: RecurringRule) {
        require(rule.interval >= 1) { "Repeat interval must be at least 1" }
        val now = clock()
        db.recurringDao().upsert(rule.copy(createdAt = if (rule.createdAt == 0L) now else rule.createdAt, updatedAt = now).toEntity())
    }

    override suspend fun delete(id: String) = db.recurringDao().delete(id)

    override suspend fun runDue(now: Long): Int = db.withTransaction {
        var created = 0
        for (entity in db.recurringDao().active()) {
            val rule = entity.toDomain()
            val due = Recurrence.due(rule, now)
            if (due.isEmpty()) continue
            for (at in due) {
                when (val t = rule.template) {
                    is RecurringTemplate.OfTransaction -> db.transactionDao().upsert(
                        t.transaction.copy(id = newId(), date = at, createdAt = now, updatedAt = now, deletedAt = null, receiptPath = null).toEntity()
                    )
                    is RecurringTemplate.OfExpense -> {
                        val copy = t.expense.copy(id = newId(), date = at, createdAt = now, updatedAt = now, deletedAt = null, receiptPath = null)
                        db.sharedExpenseDao().replace(copy.toEntity(), copy.payerEntities(), copy.shareEntities())
                    }
                }
                created++
            }
            db.recurringDao().upsert(rule.copy(generatedCount = rule.generatedCount + due.size, updatedAt = now).toEntity())
        }
        if (created > 0) {
            db.activityDao().insert(ActivityEntity(newId(), now, createdLabel(created), null))
        }
        created
    }
}

class RoomBookmarkRepository(private val db: AppDatabase, private val clock: Clock = System::currentTimeMillis) : BookmarkRepository {
    override fun observeBookmarks(): Flow<List<Bookmark>> = db.bookmarkDao().observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun getBookmark(id: String): Bookmark? = db.bookmarkDao().get(id)?.toDomain()

    override suspend fun save(bookmark: Bookmark) {
        require(bookmark.name.isNotBlank()) { "Give the template a name" }
        val now = clock()
        db.bookmarkDao().upsert(bookmark.copy(createdAt = if (bookmark.createdAt == 0L) now else bookmark.createdAt, updatedAt = now).toEntity())
    }

    override suspend fun delete(id: String) = db.bookmarkDao().delete(id)
}

class RoomCommentRepository(private val db: AppDatabase, private val clock: Clock = System::currentTimeMillis) : CommentRepository {
    override fun observeComments(expenseId: String): Flow<List<ExpenseComment>> =
        db.commentDao().observeFor(expenseId).map { list -> list.map { ExpenseComment(it.id, it.expenseId, it.text, it.createdAt) } }

    override suspend fun add(expenseId: String, text: String) {
        require(text.isNotBlank()) { "Comment is empty" }
        db.commentDao().insert(CommentEntity(newId(), expenseId, text.trim(), clock()))
    }

    override suspend fun delete(id: String) = db.commentDao().delete(id)
}

class RoomActivityRepository(private val db: AppDatabase, private val clock: Clock = System::currentTimeMillis) : ActivityRepository {
    override fun observeRecent(limit: Int): Flow<List<ActivityEntry>> =
        db.activityDao().observeRecent(limit).map { list -> list.map { ActivityEntry(it.id, it.at, it.summary, it.entityId) } }

    override suspend fun log(summary: String, entityId: String?) {
        db.activityDao().insert(ActivityEntity(newId(), clock(), summary, entityId))
        db.activityDao().trim(KEEP)
    }

    private companion object {
        const val KEEP = 1000
    }
}
