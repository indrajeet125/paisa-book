package com.example.expensetracker.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        PersonEntity::class,
        GroupEntity::class,
        GroupMemberEntity::class,
        TransactionEntity::class,
        SharedExpenseEntity::class,
        ExpensePayerEntity::class,
        ExpenseShareEntity::class,
        SettlementEntity::class,
        BudgetEntity::class,
        RecurringRuleEntity::class,
        BookmarkEntity::class,
        CommentEntity::class,
        ActivityEntity::class,
        // Schema v5
        SavingsGoalEntity::class,
        GoalContributionEntity::class,
        ShoppingListEntity::class,
        ShoppingItemEntity::class,
        // Schema v7
        CapturedAlertEntity::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun personDao(): PersonDao
    abstract fun groupDao(): GroupDao
    abstract fun transactionDao(): TransactionDao
    abstract fun sharedExpenseDao(): SharedExpenseDao
    abstract fun settlementDao(): SettlementDao
    abstract fun budgetDao(): BudgetDao
    abstract fun recurringDao(): RecurringDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun commentDao(): CommentDao
    abstract fun activityDao(): ActivityDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun shoppingDao(): ShoppingDao
    abstract fun backupDao(): BackupDao
    abstract fun captureDao(): CaptureDao

    companion object {
        const val VERSION = 8

        /** Same file the pre-Room (v1) app used, so its data is migrated in place. */
        const val NAME = "expense_tracker.db"

        fun build(context: Context, name: String = NAME): AppDatabase {
            val appContext = context.applicationContext
            LegacyDatabaseBackup.preserveV1Copy(appContext.getDatabasePath(name))
            return Room.databaseBuilder(appContext, AppDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                .addCallback(SeedOnCreate)
                .build()
        }
    }
}

/** Seeds a brand-new install. Never runs for databases created by migration. */
private object SeedOnCreate : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        val now = System.currentTimeMillis()
        DefaultData.insertSelfPerson(db, now)
        DefaultData.insertDefaultCategories(db)
    }
}
