package com.example.expensetracker.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracker.R
import com.example.expensetracker.data.export.ReportFormat
import com.example.expensetracker.theme.TextSize
import com.example.expensetracker.ui.AppViewModel
import com.example.expensetracker.ui.common.BackTopBar
import com.example.expensetracker.ui.common.DateRangeDialog
import com.example.expensetracker.ui.common.Dates
import com.example.expensetracker.ui.common.rangeLabel

private enum class ReportPeriod(val label: Int) {
    THIS_MONTH(R.string.this_month), LAST_MONTH(R.string.last_month), THIS_YEAR(R.string.this_year), LAST_YEAR(R.string.last_year), CUSTOM(R.string.custom_range)
}

/** PDF report and Excel workbook for a chosen period: save to a file, or share. */
@Composable
fun ReportsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val working by vm.reportWorking.collectAsStateWithLifecycle()
    var period by rememberSaveable { mutableStateOf(ReportPeriod.THIS_MONTH) }
    val now = remember { System.currentTimeMillis() }
    var customFrom by rememberSaveable { mutableLongStateOf(Dates.monthStart(now)) }
    var customTo by rememberSaveable { mutableLongStateOf(Dates.addMonths(Dates.monthStart(now), 1)) }
    var pickRange by remember { mutableStateOf(false) }

    val (from, to) = when (period) {
        ReportPeriod.THIS_MONTH -> Dates.monthStart(now).let { it to Dates.addMonths(it, 1) }
        ReportPeriod.LAST_MONTH -> Dates.addMonths(Dates.monthStart(now), -1).let { it to Dates.addMonths(it, 1) }
        ReportPeriod.THIS_YEAR -> Dates.yearStart(now).let { it to Dates.addYears(it, 1) }
        ReportPeriod.LAST_YEAR -> Dates.addYears(Dates.yearStart(now), -1).let { it to Dates.addYears(it, 1) }
        ReportPeriod.CUSTOM -> customFrom to customTo
    }

    val savePdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ReportFormat.PDF.mimeType)) { uri ->
        uri?.let { vm.saveReport(it, ReportFormat.PDF, from, to) }
    }
    val saveXlsx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ReportFormat.XLSX.mimeType)) { uri ->
        uri?.let { vm.saveReport(it, ReportFormat.XLSX, from, to) }
    }
    fun share(format: ReportFormat) = vm.shareReport(format, from, to) { uri ->
        val send = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(send, null))
        } catch (e: ActivityNotFoundException) {
            vm.message(com.example.expensetracker.i18n.text(R.string.msg_report_failed, e.message.orEmpty()))
        }
    }

    Scaffold(topBar = { BackTopBar(stringResource(R.string.reports_export), onBack) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text(stringResource(R.string.reports_hint), fontSize = TextSize.caption, color = Color.Gray)
            Text(stringResource(R.string.period), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
            // Two chips per row fit a narrow phone even in long translations.
            ReportPeriod.entries.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { p ->
                        FilterChip(period == p, { period = p; if (p == ReportPeriod.CUSTOM) pickRange = true }, label = { Text(stringResource(p.label)) })
                    }
                }
            }
            Text(rangeLabel(from, to), fontSize = TextSize.item, fontWeight = FontWeight.Medium, modifier = Modifier.padding(vertical = 8.dp))

            ReportCard("📄 " + stringResource(R.string.pdf_report), stringResource(R.string.pdf_report_hint), working,
                onSave = { savePdf.launch(vm.reportFileName(ReportFormat.PDF, from, to)) }, onShare = { share(ReportFormat.PDF) })
            ReportCard("📊 " + stringResource(R.string.excel_workbook), stringResource(R.string.excel_hint), working,
                onSave = { saveXlsx.launch(vm.reportFileName(ReportFormat.XLSX, from, to)) }, onShare = { share(ReportFormat.XLSX) })
        }
    }
    if (pickRange) DateRangeDialog(customFrom, customTo, { a, b -> customFrom = a; customTo = b }, { pickRange = false })
}

@Composable
private fun ReportCard(title: String, hint: String, working: Boolean, onSave: () -> Unit, onShare: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontSize = TextSize.item, fontWeight = FontWeight.Bold)
            Text(hint, fontSize = TextSize.caption, color = Color.Gray, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSave, enabled = !working, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.save_file)) }
                OutlinedButton(onClick = onShare, enabled = !working, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.share_file)) }
            }
        }
    }
}
