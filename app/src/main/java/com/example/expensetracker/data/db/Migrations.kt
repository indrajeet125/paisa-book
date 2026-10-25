package com.example.expensetracker.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.AccountType
import com.example.expensetracker.domain.model.CategoryKind
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.model.newId
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * v1 (hand-written SQLiteOpenHelper: `accounts`, `categories`, `transactions`, REAL amounts,
 * integer ids) → v2 (Room schema, integer minor units, UUID ids).
 *
 * Runs inside Room's migration transaction: on any error nothing is changed.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        migrateV1ToV2(db, System.currentTimeMillis())
    }
}

/**
 * v2 → v3: receipts on personal transactions, plus budgets, recurring rules, bookmarks (templates),
 * expense comments and the activity log. Additive only; no existing data changes.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        V3_ADDITIONS.forEach(db::execSQL)
    }
}

/** v3 → v4: line items for itemized splits. Additive only. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `shared_expense` ADD COLUMN `itemsJson` TEXT")
    }
}

/**
 * v5 only adds: savings goals, shopping lists, loan fields on payments, "worth it" on
 * transactions and a budget group on categories. Existing rows keep their values (new columns
 * are NULL or 0).
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        V5_ADDITIONS.forEach(db::execSQL)
    }
}

/** v6 only adds a deadline to shopping lists. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `shopping_list` ADD COLUMN `deadline` INTEGER")
    }
}

/** v8: tags, the refund link and the warranty end on entries (new columns; existing rows get none). */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `txn` ADD COLUMN `tags` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `txn` ADD COLUMN `refundOfId` TEXT")
        db.execSQL("ALTER TABLE `txn` ADD COLUMN `warrantyUntil` INTEGER")
    }
}

/** v7: the auto-capture review list (a new table; nothing existing changes). */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `captured_alert` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `currency` TEXT NOT NULL, `merchant` TEXT NOT NULL, `reference` TEXT, `accountHint` TEXT, `source` TEXT NOT NULL, `postedAt` INTEGER NOT NULL, `status` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_captured_alert_postedAt` ON `captured_alert` (`postedAt`)")
    }
}

private val V5_ADDITIONS = listOf(
    "ALTER TABLE `settlement` ADD COLUMN `isLoan` INTEGER NOT NULL DEFAULT 0",
    "ALTER TABLE `settlement` ADD COLUMN `dueAt` INTEGER",
    "ALTER TABLE `settlement` ADD COLUMN `interestBp` INTEGER NOT NULL DEFAULT 0",
    "ALTER TABLE `txn` ADD COLUMN `worth` TEXT",
    "ALTER TABLE `category` ADD COLUMN `budgetGroup` TEXT",
    "CREATE TABLE IF NOT EXISTS `savings_goal` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `targetMinor` INTEGER NOT NULL, `currency` TEXT NOT NULL, `deadline` INTEGER, `icon` TEXT NOT NULL, `archived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS `goal_contribution` (`id` TEXT NOT NULL, `goalId` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `date` INTEGER NOT NULL, `note` TEXT NOT NULL, `accountId` TEXT, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`goalId`) REFERENCES `savings_goal`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_goal_contribution_goalId` ON `goal_contribution` (`goalId`)",
    "CREATE TABLE IF NOT EXISTS `shopping_list` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `budgetMinor` INTEGER, `currency` TEXT NOT NULL, `archived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS `shopping_item` (`id` TEXT NOT NULL, `listId` TEXT NOT NULL, `name` TEXT NOT NULL, `quantity` INTEGER NOT NULL, `priceMinor` INTEGER, `done` INTEGER NOT NULL, `position` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`listId`) REFERENCES `shopping_list`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_shopping_item_listId` ON `shopping_item` (`listId`)",
)

private val V3_ADDITIONS = listOf(
    "ALTER TABLE `txn` ADD COLUMN `receiptPath` TEXT",
    "CREATE TABLE IF NOT EXISTS `budget` (`id` TEXT NOT NULL, `categoryId` TEXT, `amountMinor` INTEGER NOT NULL, `currency` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`categoryId`) REFERENCES `category`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
    "CREATE INDEX IF NOT EXISTS `index_budget_categoryId` ON `budget` (`categoryId`)",
    "CREATE TABLE IF NOT EXISTS `recurring_rule` (`id` TEXT NOT NULL, `templateJson` TEXT NOT NULL, `frequency` TEXT NOT NULL, `interval` INTEGER NOT NULL, `startAt` INTEGER NOT NULL, `endAt` INTEGER, `generatedCount` INTEGER NOT NULL, `active` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS `bookmark` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `templateJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS `expense_comment` (`id` TEXT NOT NULL, `expenseId` TEXT NOT NULL, `text` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`expenseId`) REFERENCES `shared_expense`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_expense_comment_expenseId` ON `expense_comment` (`expenseId`)",
    "CREATE TABLE IF NOT EXISTS `activity` (`id` TEXT NOT NULL, `at` INTEGER NOT NULL, `summary` TEXT NOT NULL, `entityId` TEXT, PRIMARY KEY(`id`))",
    "CREATE INDEX IF NOT EXISTS `index_activity_at` ON `activity` (`at`)",
)

internal fun migrateV1ToV2(db: SupportSQLiteDatabase, now: Long) {
    V2_SCHEMA.forEach(db::execSQL)

    val accountIds = migrateAccounts(db, now)
    val categories = migrateCategories(db)
    DefaultData.insertSelfPerson(db, now)
    migrateTransactions(db, now, accountIds, categories)

    db.execSQL("DROP TABLE transactions")
    db.execSQL("DROP TABLE categories")
    db.execSQL("DROP TABLE accounts")
}

private class LegacyAccount(val newId: String, val currency: String)

private fun migrateAccounts(db: SupportSQLiteDatabase, now: Long): MutableMap<Long, LegacyAccount> {
    val ids = mutableMapOf<Long, LegacyAccount>()
    db.query("SELECT id, name, type, initialBalance, currency, icon, color, createdAt FROM accounts ORDER BY id")
        .use { c ->
            var order = 0
            while (c.moveToNext()) {
                val type = LegacyMapping.accountType(c.getString(2))
                val currency = c.getStringOrNull(4) ?: "INR"
                val createdAt = c.getLongOrNull(7) ?: now
                val account = LegacyAccount(newId(), currency)
                insertAccount(
                    db,
                    id = account.newId,
                    name = c.getString(1),
                    type = type,
                    currency = currency,
                    openingBalanceMinor = LegacyMapping.toMinor(c.getDouble(3)),
                    sortOrder = order++,
                    icon = c.getStringOrNull(5) ?: "💵",
                    color = c.getIntOrNull(6) ?: 0xFF2196F3.toInt(),
                    createdAt = createdAt,
                    now = now,
                )
                ids[c.getLong(0)] = account
            }
        }
    return ids
}

private fun insertAccount(
    db: SupportSQLiteDatabase,
    id: String,
    name: String,
    type: AccountType,
    currency: String,
    openingBalanceMinor: Long,
    sortOrder: Int,
    icon: String,
    color: Int,
    createdAt: Long,
    now: Long,
) {
    db.execSQL(
        "INSERT INTO account (id, name, type, groupName, currency, openingBalanceMinor, includeInTotals, " +
            "archived, sortOrder, icon, color, createdAt, updatedAt) VALUES (?, ?, ?, ?, ?, ?, 1, 0, ?, ?, ?, ?, ?)",
        arrayOf<Any?>(
            id, name, type.name, Account.defaultGroupName(type), currency, openingBalanceMinor,
            sortOrder, icon, color, createdAt, now,
        ),
    )
}

private fun migrateCategories(db: SupportSQLiteDatabase): List<LegacyMapping.MigratedCategory> {
    class Row(val oldId: Long, val name: String, val kind: CategoryKind, val icon: String, val color: Int, val parent: Long?)

    val rows = mutableListOf<Row>()
    db.query("SELECT id, name, type, icon, color, parentId FROM categories ORDER BY id").use { c ->
        while (c.moveToNext()) {
            rows += Row(
                oldId = c.getLong(0),
                name = c.getString(1),
                kind = LegacyMapping.categoryKind(c.getString(2)),
                icon = c.getStringOrNull(3) ?: "📦",
                color = c.getIntOrNull(4) ?: 0xFFE53935.toInt(),
                parent = c.getLongOrNull(5),
            )
        }
    }

    val oldIds = rows.map { it.oldId }.toSet()
    val migrated = mutableListOf<LegacyMapping.MigratedCategory>()
    val newIds = mutableMapOf<Long, String>()
    // Parents first; a subcategory whose parent no longer exists becomes a main category.
    val (mains, subs) = rows.partition { it.parent == null || it.parent !in oldIds }
    mains.forEachIndexed { index, row ->
        val id = DefaultData.insertCategory(db, row.name, row.kind, null, row.icon, row.color, index)
        newIds[row.oldId] = id
        migrated += LegacyMapping.MigratedCategory(row.oldId, id, row.name, row.kind, null)
    }
    subs.forEachIndexed { index, row ->
        val parentId = newIds.getValue(row.parent!!)
        val id = DefaultData.insertCategory(db, row.name, row.kind, parentId, row.icon, row.color, index)
        migrated += LegacyMapping.MigratedCategory(row.oldId, id, row.name, row.kind, parentId)
    }
    return migrated
}

private fun migrateTransactions(
    db: SupportSQLiteDatabase,
    now: Long,
    accounts: MutableMap<Long, LegacyAccount>,
    categories: List<LegacyMapping.MigratedCategory>,
) {
    var recovered: LegacyAccount? = null
    fun accountFor(oldId: Long?): LegacyAccount? {
        if (oldId == null) return null
        accounts[oldId]?.let { return it }
        // Row points at an account that no longer exists: keep the money visible instead of dropping it.
        return recovered ?: LegacyAccount(newId(), "INR").also {
            insertAccount(
                db, it.newId, "Recovered account", AccountType.OTHER, it.currency, 0,
                accounts.size, "❓", 0xFF9E9E9E.toInt(), now, now,
            )
            recovered = it
        }
    }

    db.query(
        "SELECT id, type, amount, date, accountId, toAccountId, categoryId, note, description, createdAt " +
            "FROM transactions ORDER BY id"
    ).use { c ->
        while (c.moveToNext()) {
            val account = accountFor(c.getLong(4))!!
            val toAccount = accountFor(c.getLongOrNull(5))
            val mapped = LegacyMapping.transaction(
                legacyType = c.getString(1),
                hasTarget = toAccount != null,
                legacyCategoryId = c.getLongOrNull(6),
                description = c.getStringOrNull(8).orEmpty(),
                categories = categories,
            )
            db.execSQL(
                "INSERT INTO txn (id, type, amountMinor, currency, date, accountId, toAccountId, toAmountMinor, " +
                    "categoryId, note, description, createdAt, updatedAt, deletedAt) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, NULL, ?, ?, ?, ?, ?, NULL)",
                arrayOf<Any?>(
                    newId(),
                    mapped.type.name,
                    LegacyMapping.toMinor(c.getDouble(2)),
                    account.currency,
                    c.getLong(3),
                    account.newId,
                    if (mapped.type == TransactionType.TRANSFER) toAccount?.newId else null,
                    mapped.categoryId,
                    c.getStringOrNull(7).orEmpty(),
                    mapped.description,
                    c.getLongOrNull(9) ?: now,
                    now,
                ),
            )
        }
    }
}

/** Pure conversion rules for v1 data, kept separate so they can be unit-tested on the JVM. */
internal object LegacyMapping {

    data class MigratedCategory(
        val oldId: Long,
        val newId: String,
        val name: String,
        val kind: CategoryKind,
        val parentNewId: String?,
    )

    data class MappedTransaction(
        val type: TransactionType,
        val categoryId: String?,
        val description: String,
    )

    /** v1 stored rupees as REAL; all v1 currencies used two decimals. Rounds half-up to paise. */
    fun toMinor(amount: Double): Long =
        BigDecimal.valueOf(amount).movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()

    fun accountType(value: String?): AccountType =
        AccountType.entries.firstOrNull { it.name == value } ?: AccountType.CASH

    fun categoryKind(value: String?): CategoryKind =
        if (value == "INCOME") CategoryKind.INCOME else CategoryKind.EXPENSE

    /**
     * v1 had LOAN_GIVEN / LOAN_TAKEN types and often left `categoryId` empty, writing the category
     * path ("Food / groceries") into `description` instead.
     */
    fun transaction(
        legacyType: String?,
        hasTarget: Boolean,
        legacyCategoryId: Long?,
        description: String,
        categories: List<MigratedCategory>,
    ): MappedTransaction {
        val (type, loanLabel) = when (legacyType) {
            "INCOME" -> TransactionType.INCOME to null
            "TRANSFER" -> if (hasTarget) TransactionType.TRANSFER to null else TransactionType.EXPENSE to null
            "LOAN_GIVEN" -> TransactionType.EXPENSE to "Loan given"
            "LOAN_TAKEN" -> TransactionType.INCOME to "Loan taken"
            else -> TransactionType.EXPENSE to null
        }
        if (type == TransactionType.TRANSFER) {
            return MappedTransaction(type, null, description)
        }
        val kind = if (type == TransactionType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
        val byId = legacyCategoryId?.let { id -> categories.firstOrNull { it.oldId == id }?.newId }
        val byPath = if (byId == null) resolveCategoryPath(description, kind, categories) else null
        // Only drop the description when it was nothing but a fully matched category path.
        val remaining = if (byPath != null && byPath.exact) "" else description
        val finalDescription = listOfNotNull(loanLabel, remaining.ifBlank { null }).joinToString(" · ")
        return MappedTransaction(type, byId ?: byPath?.id, finalDescription)
    }

    data class CategoryMatch(val id: String, val exact: Boolean)

    /**
     * Resolves "Parent / Sub" or "Name" (case-insensitive) to a migrated category. When only the
     * parent of a "Parent / Sub" path exists, returns the parent with [CategoryMatch.exact] false.
     */
    fun resolveCategoryPath(path: String, kind: CategoryKind, categories: List<MigratedCategory>): CategoryMatch? {
        val parts = path.split("/").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size !in 1..2) return null
        val ofKind = categories.filter { it.kind == kind }
        val parent = ofKind.firstOrNull { it.parentNewId == null && it.name.equals(parts[0], ignoreCase = true) }
            ?: return null
        if (parts.size == 1) return CategoryMatch(parent.newId, exact = true)
        val sub = ofKind.firstOrNull { it.parentNewId == parent.newId && it.name.equals(parts[1], ignoreCase = true) }
        return if (sub != null) CategoryMatch(sub.newId, exact = true) else CategoryMatch(parent.newId, exact = false)
    }
}

private fun android.database.Cursor.getStringOrNull(index: Int): String? = if (isNull(index)) null else getString(index)
private fun android.database.Cursor.getLongOrNull(index: Int): Long? = if (isNull(index)) null else getLong(index)
private fun android.database.Cursor.getIntOrNull(index: Int): Int? = if (isNull(index)) null else getInt(index)

/**
 * CREATE statements for schema v2, copied from the Room-exported `app/schemas/.../2.json`.
 * Room validates the migrated tables against its own schema, so these must match it exactly.
 */
private val V2_SCHEMA = listOf(
    "CREATE TABLE IF NOT EXISTS `account` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `groupName` TEXT NOT NULL, `currency` TEXT NOT NULL, `openingBalanceMinor` INTEGER NOT NULL, `includeInTotals` INTEGER NOT NULL, `archived` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `icon` TEXT NOT NULL, `color` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS `category` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `kind` TEXT NOT NULL, `parentId` TEXT, `icon` TEXT NOT NULL, `color` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`parentId`) REFERENCES `category`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
    "CREATE INDEX IF NOT EXISTS `index_category_parentId` ON `category` (`parentId`)",
    "CREATE TABLE IF NOT EXISTS `person` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT, `email` TEXT, `isSelf` INTEGER NOT NULL, `archived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS `friend_group` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `simplifyDebts` INTEGER NOT NULL, `defaultCurrency` TEXT NOT NULL, `archived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS `group_member` (`groupId` TEXT NOT NULL, `personId` TEXT NOT NULL, PRIMARY KEY(`groupId`, `personId`), FOREIGN KEY(`groupId`) REFERENCES `friend_group`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`personId`) REFERENCES `person`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
    "CREATE INDEX IF NOT EXISTS `index_group_member_personId` ON `group_member` (`personId`)",
    "CREATE TABLE IF NOT EXISTS `txn` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `currency` TEXT NOT NULL, `date` INTEGER NOT NULL, `accountId` TEXT NOT NULL, `toAccountId` TEXT, `toAmountMinor` INTEGER, `categoryId` TEXT, `note` TEXT NOT NULL, `description` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, PRIMARY KEY(`id`), FOREIGN KEY(`accountId`) REFERENCES `account`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`toAccountId`) REFERENCES `account`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`categoryId`) REFERENCES `category`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
    "CREATE INDEX IF NOT EXISTS `index_txn_date` ON `txn` (`date`)",
    "CREATE INDEX IF NOT EXISTS `index_txn_accountId` ON `txn` (`accountId`)",
    "CREATE INDEX IF NOT EXISTS `index_txn_toAccountId` ON `txn` (`toAccountId`)",
    "CREATE INDEX IF NOT EXISTS `index_txn_categoryId` ON `txn` (`categoryId`)",
    "CREATE TABLE IF NOT EXISTS `shared_expense` (`id` TEXT NOT NULL, `description` TEXT NOT NULL, `totalMinor` INTEGER NOT NULL, `currency` TEXT NOT NULL, `date` INTEGER NOT NULL, `groupId` TEXT, `categoryId` TEXT, `notes` TEXT NOT NULL, `splitType` TEXT NOT NULL, `receiptPath` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, PRIMARY KEY(`id`), FOREIGN KEY(`groupId`) REFERENCES `friend_group`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`categoryId`) REFERENCES `category`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
    "CREATE INDEX IF NOT EXISTS `index_shared_expense_date` ON `shared_expense` (`date`)",
    "CREATE INDEX IF NOT EXISTS `index_shared_expense_groupId` ON `shared_expense` (`groupId`)",
    "CREATE INDEX IF NOT EXISTS `index_shared_expense_categoryId` ON `shared_expense` (`categoryId`)",
    "CREATE TABLE IF NOT EXISTS `expense_payer` (`expenseId` TEXT NOT NULL, `personId` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `accountId` TEXT, PRIMARY KEY(`expenseId`, `personId`), FOREIGN KEY(`expenseId`) REFERENCES `shared_expense`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`personId`) REFERENCES `person`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`accountId`) REFERENCES `account`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
    "CREATE INDEX IF NOT EXISTS `index_expense_payer_personId` ON `expense_payer` (`personId`)",
    "CREATE INDEX IF NOT EXISTS `index_expense_payer_accountId` ON `expense_payer` (`accountId`)",
    "CREATE TABLE IF NOT EXISTS `expense_share` (`expenseId` TEXT NOT NULL, `personId` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `weight` INTEGER, `percentBp` INTEGER, `adjustmentMinor` INTEGER, PRIMARY KEY(`expenseId`, `personId`), FOREIGN KEY(`expenseId`) REFERENCES `shared_expense`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`personId`) REFERENCES `person`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
    "CREATE INDEX IF NOT EXISTS `index_expense_share_personId` ON `expense_share` (`personId`)",
    "CREATE TABLE IF NOT EXISTS `settlement` (`id` TEXT NOT NULL, `fromPersonId` TEXT NOT NULL, `toPersonId` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `currency` TEXT NOT NULL, `date` INTEGER NOT NULL, `groupId` TEXT, `accountId` TEXT, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, PRIMARY KEY(`id`), FOREIGN KEY(`fromPersonId`) REFERENCES `person`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`toPersonId`) REFERENCES `person`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`groupId`) REFERENCES `friend_group`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`accountId`) REFERENCES `account`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
    "CREATE INDEX IF NOT EXISTS `index_settlement_date` ON `settlement` (`date`)",
    "CREATE INDEX IF NOT EXISTS `index_settlement_fromPersonId` ON `settlement` (`fromPersonId`)",
    "CREATE INDEX IF NOT EXISTS `index_settlement_toPersonId` ON `settlement` (`toPersonId`)",
    "CREATE INDEX IF NOT EXISTS `index_settlement_groupId` ON `settlement` (`groupId`)",
    "CREATE INDEX IF NOT EXISTS `index_settlement_accountId` ON `settlement` (`accountId`)",
)
