package com.example.expensetracker

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.accounts.AccountDetailScreen
import com.example.expensetracker.ui.capture.CaptureReviewScreen
import com.example.expensetracker.ui.tools.CalculatorScreen
import com.example.expensetracker.ui.tools.ImportCsvScreen
import com.example.expensetracker.ui.tools.WarrantiesScreen
import com.example.expensetracker.ui.accounts.EditAccountScreen
import com.example.expensetracker.ui.common.LockScreen
import com.example.expensetracker.ui.main.MainScreen
import com.example.expensetracker.ui.main.WelcomeScreen
import com.example.expensetracker.ui.search.SearchScreen
import com.example.expensetracker.ui.planning.GoalDetailScreen
import com.example.expensetracker.ui.planning.GoalsScreen
import com.example.expensetracker.ui.planning.ShoppingListScreen
import com.example.expensetracker.ui.planning.ShoppingListsScreen
import com.example.expensetracker.ui.settings.ActivityScreen
import com.example.expensetracker.ui.settings.AppFeaturesScreen
import com.example.expensetracker.ui.settings.HelpScreen
import com.example.expensetracker.ui.settings.KeepDisplayDialog
import com.example.expensetracker.ui.settings.PinSetupDialog
import com.example.expensetracker.ui.settings.findActivity
import com.example.expensetracker.ui.settings.ReportsScreen
import com.example.expensetracker.ui.settings.CategoriesScreen
import com.example.expensetracker.ui.settings.RecurringScreen
import com.example.expensetracker.ui.split.EditExpenseScreen
import com.example.expensetracker.ui.split.EditGroupScreen
import com.example.expensetracker.ui.split.ExpenseDetailScreen
import com.example.expensetracker.ui.split.FriendDetailScreen
import com.example.expensetracker.ui.split.GroupDetailScreen
import com.example.expensetracker.ui.split.SettleUpScreen
import com.example.expensetracker.ui.transaction.EditTransactionScreen
import com.example.expensetracker.ui.transaction.ItemizedBillScreen
import com.example.expensetracker.ui.stats.CategoryDetailScreen

private object ScreenTransitions {
  private const val DURATION = 300
  private val slide = tween<IntOffset>(DURATION, easing = FastOutSlowInEasing)
  private val fade = tween<Float>(DURATION)

  val forward: ContentTransform =
    (slideInHorizontally(slide) { it } + fadeIn(fade)) togetherWith (slideOutHorizontally(slide) { -it / 4 } + fadeOut(fade))
  val back: ContentTransform =
    (slideInHorizontally(slide) { -it / 4 } + fadeIn(fade)) togetherWith (slideOutHorizontally(slide) { it } + fadeOut(fade))
}

@Composable
fun MainNavigation() {
  val backStack = rememberNavBackStack(Main)
  val context = LocalContext.current
  val container = (context.applicationContext as ExpenseTrackerApp).container
  val vm: AppViewModel = viewModel { AppViewModel(container) }
  val snackbar = remember { SnackbarHostState() }
  val locked by vm.locked.collectAsStateWithLifecycle()

  LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.onAppBackground() }
  LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onAppForeground() }

  LaunchedEffect(vm) {
    vm.messages.collect { message ->
      val result = snackbar.showSnackbar(
        message.text.resolve(context), message.actionLabel?.resolve(context), duration = SnackbarDuration.Short,
      )
      if (result == SnackbarResult.ActionPerformed) message.action?.invoke()
    }
  }

  if (locked) {
    LockScreen(vm)
    return
  }

  val open: (NavKey) -> Unit = { backStack.add(it) }
  val back: () -> Unit = { backStack.removeLastOrNull() }

  // Opened from a notification or a share: shown only after the lock screen was passed.
  val openRequest by container.openRequest.collectAsStateWithLifecycle()
  LaunchedEffect(openRequest) {
    openRequest?.let { key ->
      if (backStack.lastOrNull() is CaptureReview) backStack.removeLastOrNull()
      backStack.add(key)
      container.openRequest.value = null
    }
  }

  Box(Modifier.fillMaxSize()) {
    // Fresh install: the welcome page comes first (language, currency, first account, PIN).
    val needsWelcome by vm.needsWelcome.collectAsStateWithLifecycle()
    if (needsWelcome) WelcomeScreen(vm) else NavDisplay(
      backStack = backStack,
      onBack = { backStack.removeLastOrNull() },
      // Smooth page swaps: a new screen slides in from the right over a slightly receding one;
      // going back (button or the swipe-back gesture) reverses it.
      transitionSpec = { ScreenTransitions.forward },
      popTransitionSpec = { ScreenTransitions.back },
      predictivePopTransitionSpec = { ScreenTransitions.back },
      entryProvider =
        entryProvider {
          entry<Main> { MainScreen(vm, open) }
          entry<EditTransaction> { Readable { EditTransactionScreen(vm, it, open, back) } }
          entry<EditAccount> { Readable { EditAccountScreen(vm, it.id, back) } }
          entry<AccountDetail> { Readable { AccountDetailScreen(vm, it.id, open, back) } }
          entry<EditExpense> { Readable { EditExpenseScreen(vm, it, back) } }
          entry<ExpenseDetail> { Readable { ExpenseDetailScreen(vm, it.id, open, back) } }
          entry<FriendDetail> { Readable { FriendDetailScreen(vm, it.id, open, back) } }
          entry<GroupDetail> { Readable { GroupDetailScreen(vm, it.id, open, back) } }
          entry<EditGroup> { Readable { EditGroupScreen(vm, it.id, back) } }
          entry<SettleUp> { Readable { SettleUpScreen(vm, it, back) } }
          entry<Search> { Readable { SearchScreen(vm, open, back) } }
          entry<CategoryDetail> { Readable { CategoryDetailScreen(vm, it, open, back) } }
          entry<ActivityFeed> { Readable { ActivityScreen(vm, back) } }
          entry<RecurringAndTemplates> { Readable { RecurringScreen(vm, open, back) } }
          entry<ManageCategories> { Readable { CategoriesScreen(vm, back) } }
          entry<SavingsGoals> { Readable { GoalsScreen(vm, open, back) } }
          entry<GoalDetail> { Readable { GoalDetailScreen(vm, it.id, back) } }
          entry<ShoppingLists> { Readable { ShoppingListsScreen(vm, open, back) } }
          entry<ShoppingListDetail> { Readable { ShoppingListScreen(vm, it.id, back) } }
          entry<ExportReports> { Readable { ReportsScreen(vm, back) } }
          entry<AppFeatures> { Readable { AppFeaturesScreen(back) } }
          entry<HelpFaq> { Readable { HelpScreen(back) } }
          entry<CaptureReview> { Readable { CaptureReviewScreen(vm, it.notice, open, back) } }
          entry<Calculator> { Readable { CalculatorScreen(open, back) } }
          entry<ImportCsv> { Readable { ImportCsvScreen(vm, back) } }
          entry<WarrantiesAndCards> { Readable { WarrantiesScreen(vm, open, back) } }
          entry<ItemizedBillEntry> { Readable { ItemizedBillScreen(vm, back) } }
        },
    )
    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp))

    // After a language / look change: keep it, or it goes back by itself after 15 s.
    val displayUndo by vm.displayUndo.collectAsStateWithLifecycle()
    displayUndo?.let { undo ->
      KeepDisplayDialog(undo, onKeep = vm::keepDisplay, onUndo = { if (vm.undoDisplay()) context.findActivity()?.recreate() })
    }
    // "Forgot PIN?" passed the phone's own lock: choose a new app PIN now.
    val askNewPin by vm.askNewPin.collectAsStateWithLifecycle()
    if (askNewPin) PinSetupDialog(onSave = { vm.setPin(it); vm.newPinAsked() }, onDismiss = vm::newPinAsked)
  }
}

/** Widest a form or detail screen gets; on a tablet it is centred instead of stretched edge to edge. */
private val MaxReadableWidth = 720.dp

@Composable
private fun Readable(content: @Composable () -> Unit) {
  Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
    Box(Modifier.widthIn(max = MaxReadableWidth)) { content() }
  }
}
