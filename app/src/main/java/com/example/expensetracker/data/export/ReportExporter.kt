package com.example.expensetracker.data.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.expensetracker.R
import com.example.expensetracker.data.export.XlsxWriter.Cell
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.money.Currencies
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.Entry
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.domain.report.PeriodReport
import java.io.OutputStream
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes a [PeriodReport] as an Excel workbook or a PDF. Labels come from [context], which should
 * be the app-language context so the report matches the screens. Nothing leaves the phone here:
 * the caller decides where the bytes go (a file the user picked, or a share they started).
 */
class ReportExporter(private val context: () -> Context) {

    private fun s(id: Int, vararg args: Any): String = context().getString(id, *args)
    private fun day(millis: Long) = SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(millis))
    private fun dayTime(millis: Long) = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(millis))
    private fun month(millis: Long) = SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date(millis))
    private fun periodLabel(r: PeriodReport) = s(R.string.report_period, day(r.from), day(r.to - 1))

    /**
     * One row of the entries list, shared by both formats. Amount is signed (income +, spending −);
     * transfers and repayments are [neutral]: they move money without being income or spending.
     */
    private data class Line(
        val date: Long, val kind: String, val category: String, val sub: String, val account: String, val text: String,
        val amountMinor: Long, val currency: String, val neutral: Boolean = false,
    )

    private fun lines(ledger: Ledger, report: PeriodReport): List<Line> = report.entries.map { e ->
        when (e) {
            is Entry.Personal -> {
                val t = e.transaction
                val root = ledger.rootCategory(t.categoryId)
                val sub = ledger.category(t.categoryId)?.takeIf { it.id != root?.id }
                Line(
                    t.date,
                    s(when (t.type) { TransactionType.INCOME -> R.string.income; TransactionType.EXPENSE -> R.string.expense; TransactionType.TRANSFER -> R.string.transfer }),
                    root?.name.orEmpty(), sub?.name.orEmpty(),
                    ledger.account(t.accountId)?.name.orEmpty() + (ledger.account(t.toAccountId)?.let { " → ${it.name}" } ?: ""),
                    listOf(t.note, t.description).filter { it.isNotBlank() }.joinToString(" · "),
                    if (t.type == TransactionType.EXPENSE) -t.amountMinor else t.amountMinor,
                    t.currency,
                    neutral = t.type == TransactionType.TRANSFER,
                )
            }
            is Entry.Shared -> {
                val root = ledger.rootCategory(e.expense.categoryId)
                val sub = ledger.category(e.expense.categoryId)?.takeIf { it.id != root?.id }
                Line(e.date, s(R.string.kind_shared), root?.name.orEmpty(), sub?.name.orEmpty(), "", e.expense.description, -e.selfShareMinor, e.currency)
            }
            is Entry.Payment -> Line(
                e.date, s(R.string.kind_payment), "", "", "",
                "${ledger.person(e.settlement.fromPersonId)?.name.orEmpty()} → ${ledger.person(e.settlement.toPersonId)?.name.orEmpty()}" +
                    e.settlement.note.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
                e.settlement.amountMinor, e.currency, neutral = true,
            )
        }
    }

    // --- Excel ---

    fun writeXlsx(ledger: Ledger, report: PeriodReport, out: OutputStream) {
        val cur = report.currency
        fun money(minor: Long, currency: String = cur, bold: Boolean = false) =
            Cell.Money(BigDecimal.valueOf(minor, Currencies.minorDigits(currency)), Currencies.minorDigits(currency), bold)
        fun text(v: String) = Cell.Text(v)
        fun header(vararg v: String) = v.map { Cell.Text(it, bold = true) }

        val summary = XlsxWriter.Sheet(
            s(R.string.summary),
            listOf(
                header(s(R.string.report_title), periodLabel(report)),
                listOf(text(s(R.string.currency)), text(cur)),
                listOf(text(s(R.string.income)), money(report.totals.incomeMinor)),
                listOf(text(s(R.string.expenses)), money(report.totals.expenseMinor)),
                listOf(text(s(R.string.report_net)), money(report.totals.netMinor, bold = true)),
                listOf(text(s(R.string.savings_rate)), report.savingsRateBp?.let { Cell.Percent(it) } ?: Cell.Empty),
                listOf(text(s(R.string.worth_score)), report.worth.scoreBp?.let { Cell.Percent(it) } ?: Cell.Empty),
                listOf(text(s(R.string.report_made, dayTime(System.currentTimeMillis()))), Cell.Empty),
            ),
            widths = listOf(28, 24),
        )
        val entries = XlsxWriter.Sheet(
            s(R.string.report_entries),
            listOf(header(s(R.string.date), s(R.string.type), s(R.string.category), s(R.string.report_subcategory), s(R.string.account), s(R.string.note), s(R.string.amount), s(R.string.currency))) +
                lines(ledger, report).map { l ->
                    listOf(Cell.Date(l.date), text(l.kind), text(l.category), text(l.sub), text(l.account), text(l.text), money(l.amountMinor, l.currency), text(l.currency))
                },
            widths = listOf(17, 14, 18, 18, 18, 36, 14, 9),
        )
        fun categorySheet(name: String, totals: List<com.example.expensetracker.domain.report.CategoryTotal>) = XlsxWriter.Sheet(
            name,
            listOf(header(s(R.string.category), s(R.string.amount), "%")) +
                totals.map { t -> listOf(text(t.category?.let { "${it.icon} ${it.name}" } ?: s(R.string.uncategorised)), money(t.amountMinor), Cell.Percent(t.percentBp)) } +
                listOf(listOf(Cell.Text(s(R.string.total), bold = true), money(totals.sumOf { it.amountMinor }, bold = true), Cell.Empty)),
            widths = listOf(30, 16, 9),
        )
        val cashFlow = XlsxWriter.Sheet(
            s(R.string.cash_flow),
            listOf(header(s(R.string.report_month), s(R.string.income), s(R.string.expenses), s(R.string.report_net), s(R.string.report_running_net), s(R.string.savings_rate))) +
                report.months.map { m ->
                    listOf(text(month(m.from)), money(m.incomeMinor), money(m.expenseMinor), money(m.netMinor), money(m.cumulativeNetMinor), m.savingsRateBp?.let { Cell.Percent(it) } ?: Cell.Empty)
                },
            widths = listOf(14, 15, 15, 15, 15, 13),
        )
        val accounts = XlsxWriter.Sheet(
            s(R.string.tab_accounts),
            listOf(header(s(R.string.account), s(R.string.currency), s(R.string.report_balance), s(R.string.report_balance_in, cur))) +
                report.accounts.map { a ->
                    listOf(text(a.account.name), text(a.account.currency), money(a.balanceMinor, a.account.currency), a.convertedMinor?.let { money(it) } ?: Cell.Empty)
                },
            widths = listOf(26, 9, 16, 18),
        )
        XlsxWriter.write(
            listOf(
                summary, entries,
                categorySheet(s(R.string.report_expense_categories), report.expenses),
                categorySheet(s(R.string.report_income_categories), report.income),
                cashFlow, accounts,
            ),
            out,
        )
    }

    // --- PDF ---

    fun writePdf(ledger: Ledger, report: PeriodReport, out: OutputStream) {
        // Lay out once without drawing to count the pages, then draw for real with "Page x of y".
        val pages = PdfLayout(null, 0, ledger, report).run()
        val document = PdfDocument()
        try {
            PdfLayout(document, pages, ledger, report).run()
            document.writeTo(out)
        } finally {
            document.close()
        }
    }

    /** A4 portrait, in PostScript points. */
    private inner class PdfLayout(private val document: PdfDocument?, private val pageCount: Int, private val ledger: Ledger, private val r: PeriodReport) {
        private val width = 595f
        private val height = 842f
        private val margin = 40f
        private val bottom = height - margin - 18f // room for the footer

        private val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 20f; typeface = Typeface.DEFAULT_BOLD; color = 0xFF202124.toInt() }
        private val heading = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 13f; typeface = Typeface.DEFAULT_BOLD; color = 0xFF202124.toInt() }
        private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9.5f; color = 0xFF202124.toInt() }
        private val muted = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8.5f; color = 0xFF6B6B6B.toInt() }
        private val rule = Paint().apply { color = 0xFFDDDDDD.toInt(); strokeWidth = 0.6f }
        private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
        private val incomeColor = 0xFF2A78D6.toInt()
        private val expenseColor = 0xFFE34948.toInt()

        private var page: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var number = 0
        private var y = 0f

        fun run(): Int {
            newPage()
            text(s(R.string.report_title), margin, title)
            y += 18f
            text(periodLabel(r), margin, muted)
            text(s(R.string.report_made, dayTime(System.currentTimeMillis())), width - margin, muted, alignRight = true)
            y += 14f
            totalsBoxes()
            categoryTable(s(R.string.report_expense_categories), r.expenses, expenseColor)
            categoryTable(s(R.string.report_income_categories), r.income, incomeColor)
            if (r.months.size > 1) cashFlowTable()
            accountsTable()
            entriesTable()
            finishPage()
            return number
        }

        private fun newPage() {
            number++
            document?.let { d ->
                page = d.startPage(PdfDocument.PageInfo.Builder(width.toInt(), height.toInt(), number).create())
                canvas = page!!.canvas
            }
            y = margin + 10f
        }

        private fun finishPage() {
            text(if (pageCount > 0) s(R.string.report_page, number, pageCount) else "", width - margin, muted, alignRight = true, atY = height - margin + 6f)
            page?.let { document?.finishPage(it) }
            page = null
            canvas = null
        }

        /** Starts a new page when fewer than [needed] points are left. */
        private fun ensure(needed: Float) {
            if (y + needed > bottom) {
                finishPage()
                newPage()
            }
        }

        private fun fit(textValue: String, paint: Paint, maxWidth: Float): String {
            if (paint.measureText(textValue) <= maxWidth) return textValue
            val ellipsis = "…"
            val n = paint.breakText(textValue, true, maxWidth - paint.measureText(ellipsis), null)
            return textValue.take(n.coerceAtLeast(0)) + ellipsis
        }

        private fun text(value: String, x: Float, paint: Paint, alignRight: Boolean = false, maxWidth: Float = width - 2 * margin, atY: Float = y) {
            val shown = fit(value, paint, maxWidth)
            val drawX = if (alignRight) x - paint.measureText(shown) else x
            canvas?.drawText(shown, drawX, atY, paint)
        }

        private fun sectionTitle(name: String) {
            ensure(44f)
            y += 22f
            text(name, margin, heading)
            y += 6f
            canvas?.drawLine(margin, y, width - margin, y, rule)
            y += 13f
        }

        private fun money(minor: Long, currency: String = r.currency) = Money.format(minor, currency)

        private fun totalsBoxes() {
            val labels = listOf(
                s(R.string.income) to money(r.totals.incomeMinor),
                s(R.string.expenses) to money(r.totals.expenseMinor),
                s(R.string.report_net) to money(r.totals.netMinor),
                s(R.string.savings_rate) to (r.savingsRateBp?.let { percent(it) } ?: "—"),
            )
            val gap = 8f
            val boxW = (width - 2 * margin - gap * 3) / 4
            val top = y
            val box = Paint().apply { color = 0xFFF2F4F8.toInt() }
            labels.forEachIndexed { i, (label, value) ->
                val x = margin + i * (boxW + gap)
                canvas?.drawRoundRect(x, top, x + boxW, top + 44f, 6f, 6f, box)
                text(label, x + 8f, muted, maxWidth = boxW - 16f, atY = top + 16f)
                val valuePaint = Paint(heading).apply {
                    textSize = 12f
                    color = when (i) { 0 -> incomeColor; 1 -> expenseColor; else -> 0xFF202124.toInt() }
                }
                text(value, x + 8f, valuePaint, maxWidth = boxW - 16f, atY = top + 34f)
            }
            y = top + 44f
            r.worth.scoreBp?.let {
                y += 16f
                text(s(R.string.worth_score) + ": " + percent(it), margin, muted)
            }
        }

        private fun percent(bp: Int) = BigDecimal.valueOf(bp.toLong(), 2).setScale(1, java.math.RoundingMode.HALF_UP).toPlainString() + " %"

        private fun categoryTable(name: String, totals: List<com.example.expensetracker.domain.report.CategoryTotal>, color: Int) {
            if (totals.isEmpty()) return
            sectionTitle(name)
            val max = totals.maxOf { it.amountMinor }.coerceAtLeast(1)
            val barLeft = margin + 170f
            val barMax = 210f
            totals.forEach { t ->
                ensure(16f)
                text(t.category?.let { "${it.icon} ${it.name}" } ?: s(R.string.uncategorised), margin, body, maxWidth = 160f)
                // Bar length is proportional to the amount, measured against the largest row.
                val length = (barMax * (t.amountMinor.toDouble() / max)).toFloat().coerceAtLeast(1f)
                bar.color = t.category?.color?.takeIf { it != 0 } ?: color
                canvas?.drawRoundRect(barLeft, y - 8f, barLeft + length, y, 2f, 2f, bar)
                text(percent(t.percentBp), barLeft + barMax + 44f, muted, alignRight = true)
                text(money(t.amountMinor), width - margin, body, alignRight = true)
                y += 15f
            }
            ensure(16f)
            text(s(R.string.total), margin, heading.let { Paint(it).apply { textSize = 10f } })
            text(money(totals.sumOf { it.amountMinor }), width - margin, Paint(heading).apply { textSize = 10f }, alignRight = true)
            y += 4f
        }

        private fun row(cells: List<Pair<String, Float>>, paint: Paint) {
            // Each cell is (text, right edge); the first one is left-aligned at the margin.
            cells.forEachIndexed { i, (value, edge) ->
                if (i == 0) text(value, margin, paint, maxWidth = edge - margin - 4f) else text(value, edge, paint, alignRight = true)
            }
            y += 14f
        }

        private fun cashFlowTable() {
            sectionTitle(s(R.string.cash_flow))
            val edges = listOf(120f, 220f, 320f, 420f, 500f, width - margin)
            val bold = Paint(body).apply { typeface = Typeface.DEFAULT_BOLD }
            row(listOf(s(R.string.report_month), s(R.string.income), s(R.string.expenses), s(R.string.report_net), s(R.string.report_running_net), s(R.string.savings_rate)).zip(edges), bold)
            r.months.forEach { m ->
                ensure(14f)
                row(
                    listOf(month(m.from), money(m.incomeMinor), money(m.expenseMinor), money(m.netMinor), money(m.cumulativeNetMinor), m.savingsRateBp?.let { percent(it) } ?: "—").zip(edges),
                    body,
                )
            }
        }

        private fun accountsTable() {
            if (r.accounts.isEmpty()) return
            sectionTitle(s(R.string.tab_accounts))
            r.accounts.forEach { a ->
                ensure(14f)
                row(listOf(a.account.name to 360f, money(a.balanceMinor, a.account.currency) to width - margin), body)
            }
        }

        private fun entriesTable() {
            val all = lines(ledger, r)
            if (all.isEmpty()) return
            sectionTitle(s(R.string.report_entries))
            val amountPaint = Paint(body)
            all.forEach { l ->
                ensure(14f)
                text(day(l.date), margin, muted, maxWidth = 70f)
                text(listOf(l.category, l.sub).filter { it.isNotBlank() }.joinToString(" / ").ifBlank { l.kind }, margin + 72f, body, maxWidth = 140f)
                text(l.text.ifBlank { l.account }, margin + 216f, body, maxWidth = 190f)
                amountPaint.color = when {
                    l.neutral -> 0xFF6B6B6B.toInt()
                    l.amountMinor > 0 -> incomeColor
                    l.amountMinor < 0 -> expenseColor
                    else -> 0xFF6B6B6B.toInt()
                }
                text(Money.format(l.amountMinor, l.currency), width - margin, amountPaint, alignRight = true)
                y += 13f
            }
        }
    }
}
