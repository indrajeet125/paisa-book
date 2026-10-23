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
import com.example.expensetracker.ui.accounts.EditAccountScreen
import com.example.expensetracker.ui.common.LockScreen
import com.example.expensetracker.ui.main.MainScreen
import com.example.expensetracker.ui.search.SearchScreen
import com.example.expensetracker.ui.settings.ActivityScreen
import com.example.expensetracker.ui.settings.CategoriesScreen
import com.example.expensetracker.ui.settings.RecurringScreen
import com.example.expensetracker.ui.split.EditExpenseScreen
import com.example.expensetracker.ui.split.EditGroupScreen
import com.example.expensetracker.ui.split.ExpenseDetailScreen
import com.example.expensetracker.ui.split.FriendDetailScreen
import com.example.expensetracker.ui.split.GroupDetailScreen
import com.example.expensetracker.ui.split.SettleUpScreen
import com.example.expensetracker.ui.transaction.EditTransactionScreen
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

  Box(Modifier.fillMaxSize()) {
    NavDisplay(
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
          entry<EditTransaction> { EditTransactionScreen(vm, it, open, back) }
          entry<EditAccount> { EditAccountScreen(vm, it.id, back) }
          entry<AccountDetail> { AccountDetailScreen(vm, it.id, open, back) }
          entry<EditExpense> { EditExpenseScreen(vm, it, back) }
          entry<ExpenseDetail> { ExpenseDetailScreen(vm, it.id, open, back) }
          entry<FriendDetail> { FriendDetailScreen(vm, it.id, open, back) }
          entry<GroupDetail> { GroupDetailScreen(vm, it.id, open, back) }
          entry<EditGroup> { EditGroupScreen(vm, it.id, back) }
          entry<SettleUp> { SettleUpScreen(vm, it, back) }
          entry<Search> { SearchScreen(vm, open, back) }
          entry<CategoryDetail> { CategoryDetailScreen(vm, it, open, back) }
          entry<ActivityFeed> { ActivityScreen(vm, back) }
          entry<RecurringAndTemplates> { RecurringScreen(vm, open, back) }
          entry<ManageCategories> { CategoriesScreen(vm, back) }
        },
    )
    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp))
  }
}
