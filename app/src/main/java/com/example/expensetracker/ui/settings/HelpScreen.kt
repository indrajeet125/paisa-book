package com.example.expensetracker.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.expensetracker.R
import com.example.expensetracker.theme.TextSize
import com.example.expensetracker.ui.common.BackTopBar

/** Question and answer string ids, in the order shown. */
private val faq = listOf(
    R.string.faq_q_data to R.string.faq_a_data,
    R.string.faq_q_move to R.string.faq_a_move,
    R.string.faq_q_pin to R.string.faq_a_pin,
    R.string.faq_q_duplicate to R.string.faq_a_duplicate,
    R.string.faq_q_split to R.string.faq_a_split,
    R.string.faq_q_missing to R.string.faq_a_missing,
    R.string.faq_q_undo to R.string.faq_a_undo,
    R.string.faq_q_offline to R.string.faq_a_offline,
    R.string.faq_q_language to R.string.faq_a_language,
    R.string.faq_q_export to R.string.faq_a_export,
    R.string.faq_q_capture to R.string.faq_a_capture,
)

/** Frequently asked questions; tap a question to show or hide its answer. */
@Composable
fun HelpScreen(onBack: () -> Unit) {
    var openIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    Scaffold(topBar = { BackTopBar("❓ " + stringResource(R.string.help_faq), onBack) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            itemsIndexed(faq) { i, (question, answer) ->
                val open = openIndex == i
                Column(Modifier.fillMaxWidth().clickable { openIndex = if (open) null else i }.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(question), fontSize = TextSize.item, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text(if (open) "▾" else "▸", color = Color.Gray, fontSize = TextSize.title)
                    }
                    if (open) {
                        Text(stringResource(answer), fontSize = TextSize.body, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                    }
                }
                HorizontalDivider()
            }
        }
    }
}
