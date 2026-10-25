package com.example.expensetracker

import android.app.Application
import android.content.Context
import android.content.Intent
import com.example.expensetracker.utils.LocaleUtils
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.expensetracker.work.ShoppingReminders
import com.example.expensetracker.data.export.ReportExporter
import com.example.expensetracker.data.export.ReportFiles
import com.example.expensetracker.data.backup.BackupManager
import com.example.expensetracker.data.db.AppDatabase
import com.example.expensetracker.data.files.ReceiptScanner
import com.example.expensetracker.data.files.ReceiptStore
import com.example.expensetracker.data.prefs.AppSettings
import com.example.expensetracker.data.prefs.Sounds
import com.example.expensetracker.data.repository.RoomAccountRepository
import com.example.expensetracker.data.repository.RoomActivityRepository
import com.example.expensetracker.data.repository.RoomBookmarkRepository
import com.example.expensetracker.data.repository.RoomBudgetRepository
import com.example.expensetracker.data.repository.RoomSavingsGoalRepository
import com.example.expensetracker.data.repository.RoomShoppingRepository
import com.example.expensetracker.data.repository.RoomCategoryRepository
import com.example.expensetracker.data.repository.RoomCommentRepository
import com.example.expensetracker.data.repository.RoomGroupRepository
import com.example.expensetracker.data.repository.RoomPersonRepository
import com.example.expensetracker.data.repository.RoomRecurringRepository
import com.example.expensetracker.data.repository.RoomSettlementRepository
import com.example.expensetracker.data.repository.RoomSharedExpenseRepository
import com.example.expensetracker.data.repository.RoomTransactionRepository
import com.example.expensetracker.data.security.AppLock
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.domain.repository.AccountRepository
import com.example.expensetracker.domain.repository.ActivityRepository
import com.example.expensetracker.domain.repository.BookmarkRepository
import com.example.expensetracker.domain.repository.BudgetRepository
import com.example.expensetracker.domain.repository.SavingsGoalRepository
import com.example.expensetracker.domain.repository.ShoppingRepository
import com.example.expensetracker.domain.repository.CategoryRepository
import com.example.expensetracker.domain.repository.CommentRepository
import com.example.expensetracker.domain.repository.GroupRepository
import com.example.expensetracker.domain.repository.PersonRepository
import com.example.expensetracker.domain.repository.RecurringRepository
import com.example.expensetracker.domain.repository.SettlementRepository
import com.example.expensetracker.domain.repository.SharedExpenseRepository
import com.example.expensetracker.domain.repository.TransactionRepository
import com.example.expensetracker.work.DailyWorker
import com.example.expensetracker.work.MonthWidget
import com.example.expensetracker.data.repository.RoomCaptureRepository
import com.example.expensetracker.domain.capture.AlertParser
import com.example.expensetracker.domain.capture.CaptureResult
import com.example.expensetracker.domain.repository.CaptureRepository
import androidx.navigation3.runtime.NavKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class ExpenseTrackerApp : Application() {
    val container by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        DailyWorker.schedule(this)
        addQuickAddShortcut()
    }

    /** Long-press the app icon → "Add expense" (a dynamic shortcut, so it follows the package name). */
    private fun addQuickAddShortcut() {
        val intent = Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_QUICK_ADD)
        val shortcut = ShortcutInfoCompat.Builder(this, "add_entry")
            .setShortLabel(LocaleUtils.applyLocale(this, LocaleUtils.savedLanguage(this)).getString(R.string.quick_add))
            .setIcon(IconCompat.createWithResource(this, R.mipmap.ic_launcher))
            .setIntent(intent)
            .build()
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(this, listOf(shortcut)) }
    }
}

/** Manual dependency wiring. ViewModels receive repositories from here. */
class AppContainer(context: Context) {
    val database: AppDatabase = AppDatabase.build(context)
    val settings = AppSettings(context)
    val receipts = ReceiptStore(context.applicationContext)
    val scanner = ReceiptScanner(context.applicationContext)
    val backup = BackupManager(context.applicationContext, database, settings, receipts)
    val lock = AppLock(settings)
    val sounds = Sounds(context.applicationContext) { settings.sounds.value }

    val accounts: AccountRepository = RoomAccountRepository(database.accountDao())
    val categories: CategoryRepository = RoomCategoryRepository(database.categoryDao(), database)
    val transactions: TransactionRepository = RoomTransactionRepository(database.transactionDao())
    val people: PersonRepository = RoomPersonRepository(database.personDao())
    val groups: GroupRepository = RoomGroupRepository(database.groupDao(), database.personDao())
    val sharedExpenses: SharedExpenseRepository =
        RoomSharedExpenseRepository(database.sharedExpenseDao(), database.personDao())
    val settlements: SettlementRepository = RoomSettlementRepository(database.settlementDao())
    val budgets: BudgetRepository = RoomBudgetRepository(database)
    val goals: SavingsGoalRepository = RoomSavingsGoalRepository(database)
    val shopping: ShoppingRepository = RoomShoppingRepository(database)
    val shoppingReminders = ShoppingReminders(context.applicationContext)
    /** PDF / Excel reports, labelled in the app's language. */
    val reports = ReportFiles(context.applicationContext, ReportExporter { settings.localizedContext() })
    val recurring: RecurringRepository = RoomRecurringRepository(database) { n ->
        settings.localizedContext().getString(R.string.msg_recurring_added, n)
    }
    val bookmarks: BookmarkRepository = RoomBookmarkRepository(database)
    val comments: CommentRepository = RoomCommentRepository(database)
    val activity: ActivityRepository = RoomActivityRepository(database)
    val captures: CaptureRepository = RoomCaptureRepository(database)

    private val appContext = context.applicationContext

    /** Text of a file the user picked (a CSV to import); null if it cannot be read or is over 5 MB. */
    fun readText(uri: android.net.Uri): String? = runCatching {
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            val bytes = input.readNBytesCompat(5 * 1024 * 1024 + 1)
            if (bytes.size > 5 * 1024 * 1024) null else String(bytes, Charsets.UTF_8)
        }
    }.getOrNull()

    /** Redraws the home-screen widget (if one is placed) after data or the PIN changed. */
    fun refreshWidget() = MonthWidget.refresh(appContext)

    /** A screen to open once the app is unlocked, e.g. the review list after tapping a notification. */
    val openRequest = MutableStateFlow<NavKey?>(null)

    /**
     * Reads a bank / UPI message ([source] = app package, "shared" or "pasted") into the review
     * list. The text is only parsed here; it is never stored or logged.
     */
    suspend fun capture(text: String, source: String, at: Long = System.currentTimeMillis()): CaptureResult {
        val parsed = AlertParser.parse(text) ?: return CaptureResult.NotPayment
        return if (captures.add(parsed, source, at)) CaptureResult.Added(parsed) else CaptureResult.Duplicate
    }

    /** Live snapshot of all local data; re-emits whenever any table changes. */
    val ledger: Flow<Ledger> = combine(
        combine(
            accounts.observeAccounts(includeArchived = true),
            categories.observeCategories(),
            transactions.observeTransactions(),
        ) { a, c, t -> Triple(a, c, t) },
        combine(
            people.observePeople(includeArchived = true),
            groups.observeGroups(includeArchived = true),
            sharedExpenses.observeExpenses(),
            settlements.observeSettlements(),
        ) { p, g, e, s -> Ledger(people = p, groups = g, expenses = e, settlements = s) },
    ) { (a, c, t), rest -> rest.copy(accounts = a, categories = c, transactions = t) }
}

/** Reads up to [limit] bytes (InputStream.readNBytes needs API 33). */
private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (out.size() < limit) {
        val n = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (n < 0) break
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}
