@file:OptIn(kotlinx.coroutines.FlowPreview::class)

package com.example.expensetracker.ui

import android.database.sqlite.SQLiteConstraintException
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.expensetracker.AppContainer
import com.example.expensetracker.data.prefs.AppSettings
import com.example.expensetracker.R
import com.example.expensetracker.theme.ColorTheme
import com.example.expensetracker.theme.TextScale
import com.example.expensetracker.theme.ThemeMode
import com.example.expensetracker.data.backup.BackupException
import com.example.expensetracker.data.backup.ImportMode
import com.example.expensetracker.data.backup.PasswordRequiredException
import com.example.expensetracker.data.backup.PendingImport
import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.ActivityEntry
import com.example.expensetracker.domain.model.Bookmark
import com.example.expensetracker.domain.model.Budget
import com.example.expensetracker.domain.model.CaptureStatus
import com.example.expensetracker.domain.model.CapturedAlert
import com.example.expensetracker.domain.model.SplitPreset
import com.example.expensetracker.domain.model.LoyaltyCard
import com.example.expensetracker.domain.capture.CaptureResult
import com.example.expensetracker.domain.model.BudgetGroup
import com.example.expensetracker.domain.model.GoalContribution
import com.example.expensetracker.domain.model.SavingsGoal
import com.example.expensetracker.domain.model.ShoppingItem
import com.example.expensetracker.domain.model.ShoppingList
import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.ExpenseComment
import com.example.expensetracker.domain.model.FriendGroup
import com.example.expensetracker.domain.model.Person
import com.example.expensetracker.domain.model.RecurringRule
import com.example.expensetracker.domain.model.Settlement
import com.example.expensetracker.domain.model.SharedExpense
import com.example.expensetracker.domain.model.Transaction
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.money.ExchangeRate
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.receipt.ParsedReceipt
import com.example.expensetracker.domain.receipt.ReceiptParser
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.domain.report.PeriodReport
import com.example.expensetracker.domain.report.PeriodReports
import com.example.expensetracker.domain.report.CategoryMatching
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.example.expensetracker.data.export.ReportFormat
import com.example.expensetracker.ui.common.Dates
import com.example.expensetracker.ui.settings.DisplaySettings
import com.example.expensetracker.ui.settings.DisplayUndo
import com.example.expensetracker.i18n.DefaultNames
import com.example.expensetracker.i18n.UiText
import com.example.expensetracker.i18n.text
import com.example.expensetracker.utils.AppLanguage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.io.File

sealed interface LedgerState {
    data object Loading : LedgerState
    data class Ready(val ledger: Ledger) : LedgerState
    data class Failed(val message: String) : LedgerState
}

/** A snackbar message, optionally with an action such as "Undo". */
data class UiMessage(val text: UiText, val actionLabel: UiText? = null, val action: (() -> Unit)? = null)

/** Import flow state for the Settings screen. */
sealed interface ImportState {
    data object Idle : ImportState
    data object Working : ImportState
    data class NeedsPassword(val uri: Uri, val wrongPassword: Boolean) : ImportState
    data class Preview(val pending: PendingImport) : ImportState
    data class Done(val summary: UiText) : ImportState
    data class Error(val message: UiText) : ImportState
}

/**
 * Activity-wide state holder. Screens read the live [state] and call these actions; they never
 * talk to repositories or the database directly.
 */
class AppViewModel(private val c: AppContainer) : ViewModel() {

    /** Built-in names (owner, default categories, account groups) follow the selected language. */
    val state: StateFlow<LedgerState> = combine(c.ledger, c.settings.language) { ledger, _ ->
        LedgerState.Ready(DefaultNames.localize(ledger, c.settings.localizedContext())) as LedgerState
    }
        .catch { emit(LedgerState.Failed(it.message ?: "")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LedgerState.Loading)

    val mainCurrency: StateFlow<String> = c.settings.mainCurrency
    val rates: StateFlow<List<ExchangeRate>> = c.settings.rates
    val language: StateFlow<AppLanguage> = c.settings.language
    val pinEnabled: StateFlow<Boolean> = c.settings.pinEnabled
    val biometricEnabled: StateFlow<Boolean> = c.settings.biometricEnabled
    val remindersEnabled: StateFlow<Boolean> = c.settings.remindersEnabled
    val themeMode = c.settings.themeMode
    val colorTheme = c.settings.colorTheme
    val textScale = c.settings.textScale
    val locked: StateFlow<Boolean> = c.lock.locked

    val budgets: StateFlow<List<Budget>> = c.budgets.observeBudgets().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val recurringRules: StateFlow<List<RecurringRule>> =
        c.recurring.observeRules().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val bookmarks: StateFlow<List<Bookmark>> = c.bookmarks.observeBookmarks().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val activity: StateFlow<List<ActivityEntry>> = c.activity.observeRecent().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val goals: StateFlow<List<SavingsGoal>> = c.goals.observeGoals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val contributions: StateFlow<List<GoalContribution>> =
        c.goals.observeContributions().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val shoppingLists: StateFlow<List<ShoppingList>> = c.shopping.observeLists().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val shoppingItems: StateFlow<List<ShoppingItem>> = c.shopping.observeItems().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun comments(expenseId: String): Flow<List<ExpenseComment>> = c.comments.observeComments(expenseId)

    private val _messages = Channel<UiMessage>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    private val _import = MutableStateFlow<ImportState>(ImportState.Idle)
    val importState: StateFlow<ImportState> = _import.asStateFlow()

    val viewPrefs = ViewPrefs(c.settings)

    init {
        // Keep the home-screen widget in step with the data and the PIN (a short pause groups bursts).
        viewModelScope.launch {
            combine(c.ledger, c.settings.pinEnabled) { _, _ -> Unit }.drop(1).debounce(1_500).collect { runCatching { c.refreshWidget() } }
        }
        // Budget months and weeks follow the settings everywhere dates are worked out.
        viewModelScope.launch { c.settings.monthStartDay.flow.collect { Dates.monthStartDay = it } }
        viewModelScope.launch {
            c.settings.weekStartsMonday.flow.collect { Dates.firstDayOfWeek = if (it) java.util.Calendar.MONDAY else java.util.Calendar.SUNDAY }
        }
        // Keep shopping-deadline alarms in step with the lists (deadline set, changed, items bought).
        viewModelScope.launch {
            combine(c.shopping.observeLists(), c.shopping.observeItems()) { lists, items -> lists to items }
                .collect { (lists, items) -> c.shoppingReminders.reschedule(lists, items) }
        }
        // Someone updating from an older version already has accounts: never show them the welcome page.
        viewModelScope.launch { if (!c.settings.onboarded.value && c.ledger.first().accounts.isNotEmpty()) c.settings.setOnboarded() }
        // Catch up on recurring entries whenever the app starts (the daily job also does this).
        viewModelScope.launch {
            val created = runCatching { c.recurring.runDue(System.currentTimeMillis()) }.getOrDefault(0)
            if (created > 0) message(text(R.string.msg_recurring_added, created))
        }
    }

    fun message(text: UiText) {
        _messages.trySend(UiMessage(text))
    }

    /** Runs [block]; shows a readable message on failure and calls [onSuccess] only when it worked. */
    private fun act(onSuccess: () -> Unit = {}, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                onSuccess()
            } catch (e: SQLiteConstraintException) {
                message(text(R.string.err_in_use))
            } catch (e: IllegalArgumentException) {
                message(e.message?.let { UiText.Raw(it) } ?: text(R.string.err_generic))
            } catch (e: IllegalStateException) {
                message(e.message?.let { UiText.Raw(it) } ?: text(R.string.err_generic))
            }
        }
    }

    /** Writes an activity-feed line in the currently selected language. */
    private suspend fun log(id: Int, vararg args: Any, entityId: String? = null) {
        runCatching { c.activity.log(c.settings.localizedContext().getString(id, *args), entityId) }
    }

    private fun typeLabel(type: TransactionType) = c.settings.localizedContext().getString(
        when (type) {
            TransactionType.INCOME -> R.string.income
            TransactionType.EXPENSE -> R.string.expense
            TransactionType.TRANSFER -> R.string.transfer
        }
    )

    // --- Personal transactions ---
    fun saveTransaction(t: Transaction, repeat: RecurringRule? = null, onSuccess: () -> Unit) = act(onSuccess) {
        val isNew = c.transactions.getTransaction(t.id) == null
        val saved = c.transactions.save(t)
        c.sounds.success()
        // The saved entry is occurrence 0 of a new rule.
        repeat?.let { c.recurring.save(it.copy(generatedCount = 1)) }
        val what = "${typeLabel(saved.type)} ${Money.format(saved.amountMinor, saved.currency)} ${saved.note}".trim()
        log(if (isNew) R.string.log_added else R.string.log_edited, what, entityId = saved.id)
    }

    /** Saves several entries at once (an itemized bill). */
    fun saveTransactions(list: List<Transaction>, onSuccess: () -> Unit) = act(onSuccess) {
        c.transactions.saveAll(list)
        c.sounds.success()
        val total = list.groupBy { it.currency }.entries.joinToString(", ") { (cur, l) -> Money.format(l.sumOf { it.amountMinor }, cur) }
        log(R.string.log_added, "${typeLabel(TransactionType.EXPENSE)} $total")
    }

    fun deleteTransaction(id: String, onSuccess: () -> Unit = {}) = act({
        onSuccess()
        _messages.trySend(UiMessage(text(R.string.msg_transaction_deleted), text(R.string.undo)) {
            act { c.transactions.restore(id); log(R.string.log_restored_transaction, entityId = id) }
        })
    }) {
        c.transactions.delete(id)
        log(R.string.log_deleted_transaction, entityId = id)
    }

    // --- Loyalty cards ---
    val loyaltyCards: StateFlow<List<LoyaltyCard>> = c.settings.loyaltyCards
    fun saveLoyaltyCard(card: LoyaltyCard, onSuccess: () -> Unit = {}) = act(onSuccess) { c.settings.saveCard(card) }
    fun deleteLoyaltyCard(id: String) = act { c.settings.deleteCard(id) }

    // --- Saved split presets ---
    val splitPresets: StateFlow<List<SplitPreset>> = c.settings.splitPresets

    fun saveSplitPreset(preset: SplitPreset) = act { c.settings.savePreset(preset); message(text(R.string.preset_saved, preset.name)) }
    fun deleteSplitPreset(id: String) = act { c.settings.deletePreset(id) }

    // --- Auto-capture of bank / UPI alerts ---
    val autoCapture: StateFlow<Boolean> = c.settings.autoCapture
    val pendingCaptures: StateFlow<List<CapturedAlert>> =
        c.captures.observePending().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setAutoCapture(enabled: Boolean) = c.settings.setAutoCapture(enabled)

    /** Reads a pasted bank message into the review list and says what happened. */
    fun captureText(alertText: String, onAdded: () -> Unit = {}) = act {
        when (c.capture(alertText, "pasted")) {
            is CaptureResult.Added -> { message(text(R.string.capture_added)); onAdded() }
            CaptureResult.Duplicate -> message(text(R.string.capture_duplicate))
            CaptureResult.NotPayment -> message(text(R.string.capture_not_payment))
        }
    }

    fun ignoreCapture(id: String) = act({
        _messages.trySend(UiMessage(text(R.string.capture_ignored), text(R.string.undo)) {
            act { c.captures.setStatus(id, CaptureStatus.PENDING) }
        })
    }) { c.captures.setStatus(id, CaptureStatus.IGNORED) }

    /** The entry made from this payment was saved: it leaves the review list. */
    fun captureAdded(id: String) = act { c.captures.setStatus(id, CaptureStatus.ADDED) }

    // --- Accounts and categories ---
    fun saveAccount(a: Account, onSuccess: () -> Unit) = act(onSuccess) { c.accounts.save(a); log(R.string.log_saved_account, a.name, entityId = a.id) }
    fun deleteAccount(id: String, onSuccess: () -> Unit) = act(onSuccess) { c.accounts.delete(id); log(R.string.log_deleted_account, entityId = id) }
    fun saveCategory(category: Category, onSuccess: () -> Unit = {}) = act(onSuccess) { c.categories.save(category) }

    /**
     * Edits a category. [shownName] is the (possibly translated) name the user saw; if they kept it,
     * the stored name is left as is so built-in names keep following the app language.
     */
    fun updateCategory(id: String, shownName: String, name: String, icon: String, color: Int, budgetGroup: BudgetGroup?, onSuccess: () -> Unit = {}) =
        act(onSuccess) {
            val stored = c.categories.getCategory(id) ?: return@act
            val newName = name.trim().let { if (it == shownName) stored.name else it }
            c.categories.save(stored.copy(name = newName, icon = icon.trim().ifEmpty { stored.icon }, color = color, budgetGroup = budgetGroup))
        }

    fun deleteCategory(id: String, onSuccess: () -> Unit = {}) = act(onSuccess) { c.categories.delete(id) }

    /** How many categories have the same name as another (e.g. two "Rent" after an import); compared as stored. */
    val duplicateCategories: StateFlow<Int> = c.categories.observeCategories()
        .map { CategoryMatching.duplicates(it).size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Combines same-named categories into one; their entries, budgets and templates move over. */
    fun combineDuplicateCategories() = act {
        val duplicates = CategoryMatching.duplicates(c.categories.observeCategories().first())
        c.categories.merge(duplicates)
        if (duplicates.isNotEmpty()) message(text(R.string.msg_categories_combined, duplicates.size))
    }

    // --- Savings goals and shopping lists ---
    fun saveGoal(goal: SavingsGoal, onSuccess: () -> Unit = {}) = act(onSuccess) { c.goals.saveGoal(goal) }
    fun deleteGoal(id: String, onSuccess: () -> Unit = {}) = act(onSuccess) { c.goals.deleteGoal(id) }
    fun addContribution(contribution: GoalContribution) = act { c.goals.addContribution(contribution) }
    fun deleteContribution(id: String) = act { c.goals.deleteContribution(id) }
    fun saveShoppingList(list: ShoppingList, onSuccess: () -> Unit = {}) = act(onSuccess) { c.shopping.saveList(list) }
    fun deleteShoppingList(id: String, onSuccess: () -> Unit = {}) = act(onSuccess) { c.shopping.deleteList(id) }
    fun saveShoppingItem(item: ShoppingItem) = act { c.shopping.saveItem(item) }
    fun deleteShoppingItem(id: String) = act { c.shopping.deleteItem(id) }

    // --- People and groups ---
    fun savePerson(p: Person, onSuccess: () -> Unit = {}) = act(onSuccess) { c.people.save(p); log(R.string.log_saved_friend, p.name, entityId = p.id) }
    fun setPersonArchived(p: Person, archived: Boolean, onSuccess: () -> Unit = {}) = act(onSuccess) {
        c.people.save(p.copy(archived = archived))
        log(if (archived) R.string.log_archived_friend else R.string.log_unarchived_friend, p.name, entityId = p.id)
    }

    /** Deletes [p]. Deleted (undoable) entries still point at them in the database; then they are archived instead. */
    fun deletePerson(p: Person, onSuccess: () -> Unit) = act(onSuccess) {
        try {
            c.people.delete(p.id)
            log(R.string.log_deleted_friend, entityId = p.id)
        } catch (e: SQLiteConstraintException) {
            c.people.save(p.copy(archived = true))
            log(R.string.log_archived_friend, p.name, entityId = p.id)
            message(text(R.string.friend_archived_instead, p.name))
        }
    }
    fun saveGroup(g: FriendGroup, onSuccess: () -> Unit) = act(onSuccess) { c.groups.save(g); log(R.string.log_saved_group, g.name, entityId = g.id) }
    fun deleteGroup(id: String, onSuccess: () -> Unit) = act(onSuccess) { c.groups.delete(id); log(R.string.log_deleted_group, entityId = id) }

    // --- Shared expenses, comments and settlements ---
    fun saveExpense(e: SharedExpense, repeat: RecurringRule? = null, onSuccess: () -> Unit) = act(onSuccess) {
        val isNew = c.sharedExpenses.getExpense(e.id) == null
        val saved = c.sharedExpenses.save(e)
        repeat?.let { c.recurring.save(it.copy(generatedCount = 1)) }
        val what = "\"${saved.description}\" ${Money.format(saved.totalMinor, saved.currency)}"
        log(if (isNew) R.string.log_added else R.string.log_edited, what, entityId = saved.id)
    }

    fun deleteExpense(id: String, onSuccess: () -> Unit = {}) = act({
        onSuccess()
        _messages.trySend(UiMessage(text(R.string.msg_expense_deleted), text(R.string.undo)) {
            act { c.sharedExpenses.restore(id); log(R.string.log_restored_expense, entityId = id) }
        })
    }) {
        c.sharedExpenses.delete(id)
        log(R.string.log_deleted_expense, entityId = id)
    }

    fun addComment(expenseId: String, comment: String) = act { c.comments.add(expenseId, comment) }
    fun deleteComment(id: String) = act { c.comments.delete(id) }

    fun saveSettlement(s: Settlement, onSuccess: () -> Unit) = act(onSuccess) {
        c.settlements.save(s)
        c.sounds.success()
        log(R.string.log_payment, Money.format(s.amountMinor, s.currency), entityId = s.id)
    }

    fun deleteSettlement(id: String) = act({
        _messages.trySend(UiMessage(text(R.string.msg_payment_deleted), text(R.string.undo)) { act { c.settlements.restore(id) } })
    }) {
        c.settlements.delete(id)
        log(R.string.log_deleted_payment, entityId = id)
    }

    // --- Budgets, recurring rules, templates ---
    fun saveBudget(b: Budget, onSuccess: () -> Unit = {}) = act(onSuccess) { c.budgets.save(b) }
    fun deleteBudget(id: String) = act { c.budgets.delete(id) }
    fun saveRule(rule: RecurringRule) = act { c.recurring.save(rule) }
    fun deleteRule(id: String) = act { c.recurring.delete(id) }
    fun saveBookmark(b: Bookmark, onSuccess: () -> Unit = {}) =
        act({ onSuccess(); message(text(R.string.msg_template_saved, b.name)) }) { c.bookmarks.save(b) }
    fun deleteBookmark(id: String) = act { c.bookmarks.delete(id) }

    // --- Receipts ---
    fun importReceipt(uri: Uri, onDone: (String) -> Unit) {
        viewModelScope.launch {
            try {
                onDone(c.receipts.import(uri))
            } catch (e: Exception) {
                message(text(R.string.msg_photo_failed, e.message.orEmpty()))
            }
        }
    }

    suspend fun receiptPreview(name: String): Bitmap? = c.receipts.loadPreview(name)

    /** False in the lite build, which has no text recognition. */
    val canScanReceipts: Boolean get() = c.scanner.isAvailable

    /** Reads a receipt photo on the phone and suggests items, extras and total. */
    fun scanReceipt(uri: Uri, currency: String, onDone: (ParsedReceipt) -> Unit) {
        viewModelScope.launch {
            try {
                val parsed = ReceiptParser.parse(c.scanner.readLines(uri), currency)
                if (parsed.items.isEmpty() && parsed.totalMinor == null) message(text(R.string.scan_nothing_found)) else onDone(parsed)
            } catch (e: Exception) {
                message(text(R.string.scan_failed, e.message.orEmpty()))
            }
        }
    }

    // --- Settings, language, lock, reminders ---
    fun setMainCurrency(code: String) = c.settings.setMainCurrency(code)
    fun setLanguage(language: AppLanguage) = c.settings.setLanguage(language)
    fun setThemeMode(mode: ThemeMode) = c.settings.setThemeMode(mode)
    fun setColorTheme(theme: ColorTheme) = c.settings.setColorTheme(theme)
    fun setTextScale(scale: TextScale) = c.settings.setTextScale(scale)

    // --- Language and look with a 15-second "Keep?" (survives the restart a language change needs) ---
    private val _displayUndo = MutableStateFlow<DisplayUndo?>(null)
    val displayUndo: StateFlow<DisplayUndo?> = _displayUndo.asStateFlow()

    fun currentDisplay() = DisplaySettings(language.value, themeMode.value, colorTheme.value, textScale.value)

    private fun applyDisplay(d: DisplaySettings) {
        c.settings.setLanguage(d.language)
        c.settings.setThemeMode(d.themeMode)
        c.settings.setColorTheme(d.colorTheme)
        c.settings.setTextScale(d.textScale)
    }

    /**
     * Applies [next] and starts the countdown to undo it. Several changes in a row go back to the
     * look from before the first one. Returns true when the language changed (the caller recreates
     * the screen).
     */
    fun changeDisplay(next: DisplaySettings): Boolean {
        val current = currentDisplay()
        if (next == current) return false
        val original = _displayUndo.value?.previous ?: current
        applyDisplay(next)
        _displayUndo.value = DisplayUndo(original, System.currentTimeMillis() + DisplayUndo.SECONDS * 1_000L)
        return next.language != current.language
    }

    fun keepDisplay() {
        _displayUndo.value = null
    }

    /** Goes back to the look before the change; returns true when the language changed back. */
    fun undoDisplay(): Boolean {
        val undo = _displayUndo.value ?: return false
        _displayUndo.value = null
        val languageChanged = undo.previous.language != language.value
        applyDisplay(undo.previous)
        return languageChanged
    }

    /** English and the default look; data is never touched. */
    fun resetDisplay(): Boolean = changeDisplay(DisplaySettings.DEFAULTS)
    fun setRate(from: String, to: String, rate: String) = act { c.settings.setRate(from, to, rate) }
    fun removeRate(from: String, to: String) = c.settings.removeRate(from, to)
    fun setPin(pin: String) = act({ message(text(R.string.msg_pin_on)) }) { c.settings.setPin(pin) }
    fun clearPin() = c.settings.clearPin()
    fun setRemindersEnabled(enabled: Boolean) = c.settings.setRemindersEnabled(enabled)

    fun unlock(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(c.lock.unlock(pin)) }
    }

    fun setBiometricEnabled(enabled: Boolean) = c.settings.setBiometricEnabled(enabled)
    // --- First open ---
    /** True on a fresh install until the welcome page is finished or skipped. */
    val needsWelcome: StateFlow<Boolean> = combine(c.settings.onboarded, state) { done, s ->
        !done && s is LedgerState.Ready && s.ledger.accounts.isEmpty()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Finishes the welcome page; [firstAccount] is created when given. */
    fun finishWelcome(firstAccount: Account?) = act {
        firstAccount?.let { c.accounts.save(it) }
        c.settings.setOnboarded()
    }

    fun unlockWithBiometric() = c.lock.unlockTrusted()

    /** Wrong PIN tries in a row and any wait they caused. */
    val pinLockout = c.settings.pinLockout
    fun pinWaitRemaining(): Long = c.lock.waitRemaining()

    private val _askNewPin = MutableStateFlow(false)
    /** True after "Forgot PIN?": the app is open and a new PIN should be chosen. */
    val askNewPin: StateFlow<Boolean> = _askNewPin.asStateFlow()

    /** "Forgot PIN?" passed the phone's own screen lock: open the app and ask for a new PIN. */
    fun unlockWithPhoneLock() {
        c.lock.unlockTrusted()
        _askNewPin.value = true
    }

    fun newPinAsked() {
        _askNewPin.value = false
    }

    fun onAppBackground() = c.lock.onBackground()
    fun onAppForeground() = c.lock.onForeground()

    // --- Backup ---
    fun suggestedBackupName() = c.backup.suggestedFileName()

    fun exportBackup(uri: Uri, password: String?) {
        viewModelScope.launch {
            try {
                val manifest = c.backup.export(uri, password)
                c.sounds.success()
                message(
                    text(
                        if (manifest.encrypted) R.string.msg_backup_saved_protected else R.string.msg_backup_saved,
                        manifest.counts["transactions"] ?: 0,
                        manifest.counts["sharedExpenses"] ?: 0,
                    )
                )
            } catch (e: BackupException) {
                message(text(R.string.msg_backup_failed, e.text))
            } catch (e: Exception) {
                message(text(R.string.msg_backup_failed, e.message.orEmpty()))
            }
        }
    }

    /** Reads a picked CSV file off the main thread; null when it cannot be read. */
    fun readCsvFile(uri: Uri, onDone: (String?) -> Unit) {
        viewModelScope.launch { onDone(withContext(Dispatchers.IO) { c.readText(uri) }) }
    }

    fun exportCsv(uri: Uri) {
        viewModelScope.launch {
            try {
                c.backup.exportCsv(uri)
                message(text(R.string.msg_csv_done))
            } catch (e: Exception) {
                message(text(R.string.msg_csv_failed, e.message.orEmpty()))
            }
        }
    }

    // --- PDF / Excel reports ---
    private val _reportWorking = MutableStateFlow(false)
    /** True while a report is being written; the buttons wait. */
    val reportWorking: StateFlow<Boolean> = _reportWorking.asStateFlow()

    fun reportFileName(format: ReportFormat, from: Long, to: Long) = c.reports.fileName(format, from, to)

    /** The report for [from, to) from the current data, with names in the app language. */
    private fun buildReport(from: Long, to: Long): Pair<Ledger, PeriodReport>? {
        val ledger = (state.value as? LedgerState.Ready)?.ledger ?: return null
        // Month boundaries inside the period, so the cash-flow sheet has one row per month.
        val months = generateSequence(Dates.addMonths(Dates.monthStart(from), 1)) { Dates.addMonths(it, 1) }.takeWhile { it < to }.toList()
        return ledger to PeriodReports.build(ledger, from, to, months, c.settings.mainCurrency.value, c.settings.rates.value, System.currentTimeMillis())
    }

    private fun report(from: Long, to: Long, write: suspend (Ledger, PeriodReport) -> Unit) {
        if (_reportWorking.value) return
        _reportWorking.value = true
        viewModelScope.launch {
            try {
                val (ledger, report) = withContext(Dispatchers.Default) { buildReport(from, to) } ?: return@launch
                write(ledger, report)
            } catch (e: Exception) {
                message(text(R.string.msg_report_failed, e.message ?: e.javaClass.simpleName))
            } finally {
                _reportWorking.value = false
            }
        }
    }

    fun saveReport(uri: Uri, format: ReportFormat, from: Long, to: Long) = report(from, to) { ledger, r ->
        c.reports.save(uri, format, ledger, r)
        message(text(R.string.msg_report_saved))
    }

    /** Writes the report to a private file and hands back a link for the share sheet. */
    fun shareReport(format: ReportFormat, from: Long, to: Long, onReady: (Uri) -> Unit) = report(from, to) { ledger, r ->
        onReady(c.reports.forSharing(format, ledger, r))
    }

    fun readBackup(uri: Uri, password: String? = null) = load(uri) { c.backup.read(uri, password) }
    fun readSafetyCopy(file: File) = load(null) { c.backup.readFile(file) }
    fun safetyCopies(): List<File> = c.backup.safetyCopies()

    private fun load(uri: Uri?, read: suspend () -> PendingImport) {
        _import.value = ImportState.Working
        viewModelScope.launch {
            _import.value = try {
                ImportState.Preview(read())
            } catch (e: PasswordRequiredException) {
                if (uri != null) ImportState.NeedsPassword(uri, e.wrongPassword) else ImportState.Error(e.text)
            } catch (e: BackupException) {
                ImportState.Error(e.text)
            } catch (e: Exception) {
                ImportState.Error(text(R.string.import_read_failed, e.message.orEmpty()))
            }
        }
    }

    fun applyImport(mode: ImportMode) {
        val preview = _import.value as? ImportState.Preview ?: return
        _import.value = ImportState.Working
        viewModelScope.launch {
            _import.value = try {
                val safety = c.backup.apply(preview.pending, mode)
                log(R.string.log_imported)
                ImportState.Done(text(R.string.import_done, safety.name))
            } catch (e: BackupException) {
                ImportState.Error(text(R.string.import_failed, e.text))
            } catch (e: Exception) {
                ImportState.Error(text(R.string.import_failed, e.message.orEmpty()))
            }
        }
    }

    fun dismissImport() {
        _import.value = ImportState.Idle
    }
}

/**
 * Entry and view preferences (More → Entries & views and Appearance). Screens read `.flow`
 * and change a value with `.set(…)`.
 */
class ViewPrefs(s: AppSettings) {
    val startView = s.startView
    val monthStartDay = s.monthStartDay
    val weekStartsMonday = s.weekStartsMonday
    val carryOver = s.carryOver
    val moneyColors = s.moneyColors
    val showTime = s.showTime
    val showDescription = s.showDescription
    val autocompleteNotes = s.autocompleteNotes
    val subcategories = s.subcategories
    val startWithCategory = s.startWithCategory
    val secondCurrency = s.secondCurrency
    val sounds = s.sounds
    val cardSpendingWhenPaid = s.cardSpendingWhenPaid
}
