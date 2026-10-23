package com.example.expensetracker.ui.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.expensetracker.R
import com.example.expensetracker.theme.TextSize
import com.example.expensetracker.ui.common.BackTopBar

/** One line on the features page; [isNew] marks what arrived in the latest big update. */
private data class Feature(val text: Int, val isNew: Boolean = false)

private val featureGroups: List<Pair<Pair<String, Int>, List<Feature>>> = listOf(
    ("💸" to R.string.feat_group_entries) to listOf(
        Feature(R.string.feat_entry), Feature(R.string.feat_calc), Feature(R.string.feat_categories),
        Feature(R.string.feat_recurring), Feature(R.string.feat_scan),
    ),
    ("📅" to R.string.feat_group_views) to listOf(Feature(R.string.feat_views), Feature(R.string.feat_search)),
    ("📊" to R.string.feat_group_stats) to listOf(
        Feature(R.string.feat_stats), Feature(R.string.feat_trends), Feature(R.string.feat_cashflow, isNew = true), Feature(R.string.feat_range, isNew = true),
    ),
    ("🎯" to R.string.feat_group_plan) to listOf(
        Feature(R.string.feat_budgets, isNew = true), Feature(R.string.feat_goals, isNew = true),
        Feature(R.string.feat_shopping, isNew = true), Feature(R.string.feat_worth, isNew = true),
    ),
    ("👥" to R.string.feat_group_split) to listOf(Feature(R.string.feat_split), Feature(R.string.feat_settle), Feature(R.string.feat_loans, isNew = true)),
    ("💳" to R.string.feat_group_accounts) to listOf(Feature(R.string.feat_accounts), Feature(R.string.feat_currency)),
    ("🔒" to R.string.feat_group_data) to listOf(
        Feature(R.string.feat_backup), Feature(R.string.feat_export, isNew = true), Feature(R.string.feat_lock), Feature(R.string.feat_offline),
    ),
    ("🎨" to R.string.feat_group_look) to listOf(Feature(R.string.feat_theme), Feature(R.string.feat_languages), Feature(R.string.feat_tablet, isNew = true)),
)

/** Installed version name, e.g. "3.0.0". */
fun appVersion(context: Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

/** Everything the app can do, grouped like the app itself; new features are marked. */
@Composable
fun AppFeaturesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember { appVersion(context) }
    Scaffold(topBar = { BackTopBar("✨ " + stringResource(R.string.app_features), onBack) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            item {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.app_name), fontSize = TextSize.title, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.version_x, version), fontSize = TextSize.body, color = Color.Gray)
                    Text(stringResource(R.string.features_intro), fontSize = TextSize.body, modifier = Modifier.padding(top = 8.dp))
                }
                HorizontalDivider()
            }
            featureGroups.forEach { (group, features) ->
                item(key = group.second) {
                    Text(
                        "${group.first}  ${stringResource(group.second)}", fontWeight = FontWeight.Bold, fontSize = TextSize.item,
                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                items(features, key = { it.text }) { f ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.Top) {
                        Text("•", modifier = Modifier.padding(end = 8.dp), fontSize = TextSize.body)
                        Text(stringResource(f.text), fontSize = TextSize.body, modifier = Modifier.weight(1f))
                        if (f.isNew) NewBadge()
                    }
                }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@Composable
private fun NewBadge() {
    Text(
        stringResource(R.string.new_badge), fontSize = TextSize.tiny, fontWeight = FontWeight.Bold, color = Color.White,
        modifier = Modifier.padding(start = 8.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
