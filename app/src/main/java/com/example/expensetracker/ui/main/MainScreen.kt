package com.example.expensetracker.ui.main

import com.example.expensetracker.theme.TextSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.example.expensetracker.R
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.accounts.AccountsTab
import com.example.expensetracker.ui.settings.SettingsTab
import com.example.expensetracker.ui.split.SplitTab
import com.example.expensetracker.ui.stats.StatsScreen
import com.example.expensetracker.ui.transaction.TransactionsTab

private val tabs = listOf("📋" to R.string.tab_trans, "📊" to R.string.tab_stats, "💳" to R.string.tab_accounts, "👥" to R.string.tab_split, "⋯" to R.string.tab_more)

/** Below this width the tabs sit in a bottom bar; from it (tablets, phones in landscape) in a side rail. */
private val RailWidth = 600.dp

@Composable
fun MainScreen(vm: AppViewModel, open: (NavKey) -> Unit) {
    var selected by rememberSaveable { mutableIntStateOf(0) }

    BoxWithConstraints {
        val wide = maxWidth >= RailWidth
        Scaffold(
            bottomBar = {
                if (!wide) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEachIndexed { index, (icon, label) ->
                            NavigationBarItem(
                                icon = { Text(icon, fontSize = TextSize.title) },
                                label = { Text(stringResource(label), fontSize = TextSize.caption) },
                                selected = selected == index,
                                onClick = { selected = index },
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(Modifier.padding(innerPadding)) {
                if (wide) {
                    // Landscape keeps its height for content: the tabs move to the side.
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEachIndexed { index, (icon, label) ->
                            NavigationRailItem(
                                icon = { Text(icon, fontSize = TextSize.title) },
                                label = { Text(stringResource(label), fontSize = TextSize.caption) },
                                selected = selected == index,
                                onClick = { selected = index },
                            )
                        }
                    }
                }
                val modifier = Modifier.weight(1f)
                when (selected) {
                    0 -> TransactionsTab(vm, open, modifier)
                    1 -> StatsScreen(vm, open, modifier)
                    2 -> AccountsTab(vm, open, modifier)
                    3 -> SplitTab(vm, open, modifier)
                    else -> SettingsTab(vm, open, modifier)
                }
            }
        }
    }
}
