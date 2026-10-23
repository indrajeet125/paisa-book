package com.example.expensetracker.data.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.domain.report.PeriodReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ReportFormat(val mimeType: String, val extension: String) {
    PDF("application/pdf", "pdf"),
    XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx"),
}

/**
 * Writes reports to a file the user picked, or to a private cache file that is handed to a share
 * sheet the user opened. Only the newest shared report is kept in the cache.
 */
class ReportFiles(private val context: Context, private val exporter: ReportExporter) {

    /** The provider authority in the manifest. */
    private val authority get() = context.packageName + ".files"
    private val shareDir get() = File(context.cacheDir, "reports")

    fun fileName(format: ReportFormat, from: Long, toExclusive: Long): String {
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
        return "money-report_${day.format(Date(from))}_to_${day.format(Date(toExclusive - 1))}.${format.extension}"
    }

    private fun write(format: ReportFormat, ledger: Ledger, report: PeriodReport, out: OutputStream) = when (format) {
        ReportFormat.PDF -> exporter.writePdf(ledger, report, out)
        ReportFormat.XLSX -> exporter.writeXlsx(ledger, report, out)
    }

    suspend fun save(uri: Uri, format: ReportFormat, ledger: Ledger, report: PeriodReport) = withContext(Dispatchers.IO) {
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot open the file")
        out.use { write(format, ledger, report, it) }
    }

    /** Writes the report for sharing and returns a read-only content link to it. */
    suspend fun forSharing(format: ReportFormat, ledger: Ledger, report: PeriodReport): Uri = withContext(Dispatchers.IO) {
        val dir = shareDir.apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // earlier shares are not kept
        val file = File(dir, fileName(format, report.from, report.to))
        file.outputStream().use { write(format, ledger, report, it) }
        FileProvider.getUriForFile(context, authority, file)
    }
}
