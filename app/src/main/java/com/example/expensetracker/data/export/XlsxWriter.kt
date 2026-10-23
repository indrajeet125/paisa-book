package com.example.expensetracker.data.export

import java.io.OutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * A small, dependency-free writer for Excel workbooks (.xlsx, Office Open XML). It writes only
 * what the reports need: text, exact decimal numbers with money / percent formats, dates, a bold
 * header row that stays in view, and column widths. Strings are written inline, so there is no
 * shared-string table to keep in sync.
 */
object XlsxWriter {

    sealed interface Cell {
        data class Text(val value: String, val bold: Boolean = false) : Cell
        /** An exact decimal, shown with [decimals] places and thousands separators. */
        data class Money(val value: BigDecimal, val decimals: Int, val bold: Boolean = false) : Cell
        /** A share in basis points (1250 = 12.5 %), shown as a percentage. */
        data class Percent(val basisPoints: Int) : Cell
        /** A moment in time, shown as local date and time. */
        data class Date(val millis: Long) : Cell
        data object Empty : Cell
    }

    data class Sheet(
        val name: String,
        val rows: List<List<Cell>>,
        /** Width of each column in characters. */
        val widths: List<Int> = emptyList(),
        /** Keep the first row visible while scrolling. */
        val freezeHeader: Boolean = true,
    )

    // Style indexes into cellXfs below.
    private const val STYLE_BOLD = 1
    private const val STYLE_MONEY_2 = 2
    private const val STYLE_MONEY_0 = 3
    private const val STYLE_DATE = 4
    private const val STYLE_PERCENT = 5
    private const val STYLE_MONEY_2_BOLD = 6
    private const val STYLE_MONEY_0_BOLD = 7

    private const val MILLIS_PER_DAY = 86_400_000L
    /** Excel's day 0 is 30 Dec 1899, so 1 Jan 1970 is day 25 569. */
    private const val EPOCH_SERIAL = 25_569L

    fun write(sheets: List<Sheet>, out: OutputStream, timeZone: TimeZone = TimeZone.getDefault()) {
        require(sheets.isNotEmpty()) { "A workbook needs at least one sheet" }
        val names = uniqueNames(sheets.map { it.name })
        ZipOutputStream(out).use { zip ->
            fun put(path: String, xml: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(xml.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("[Content_Types].xml", contentTypes(sheets.size))
            put("_rels/.rels", ROOT_RELS)
            put("xl/workbook.xml", workbook(names))
            put("xl/_rels/workbook.xml.rels", workbookRels(sheets.size))
            put("xl/styles.xml", STYLES)
            sheets.forEachIndexed { i, sheet -> put("xl/worksheets/sheet${i + 1}.xml", sheetXml(sheet, timeZone)) }
        }
    }

    /** Excel serial number of [millis] in [timeZone]: whole days since 30 Dec 1899 plus the fraction of the day. */
    fun serial(millis: Long, timeZone: TimeZone): BigDecimal {
        val local = millis + timeZone.getOffset(millis)
        return BigDecimal.valueOf(local).divide(BigDecimal.valueOf(MILLIS_PER_DAY), 10, RoundingMode.HALF_UP)
            .add(BigDecimal.valueOf(EPOCH_SERIAL)).stripTrailingZeros()
    }

    /** "A", "B", … "Z", "AA", … for a zero-based column index. */
    fun columnName(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val r = (n - 1) % 26
            sb.append('A' + r)
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    /** Sheet names: at most 31 characters, none of []:*?/\, and unique (case-insensitively). */
    internal fun uniqueNames(names: List<String>): List<String> {
        val used = HashSet<String>()
        return names.mapIndexed { i, raw ->
            val base = raw.replace(Regex("""[\[\]:*?/\\]"""), " ").trim().ifEmpty { "Sheet${i + 1}" }.take(31)
            var name = base
            var n = 2
            while (!used.add(name.lowercase())) {
                val suffix = " ($n)"
                name = base.take(31 - suffix.length) + suffix
                n++
            }
            name
        }
    }

    /** Escapes XML special characters and drops characters XML 1.0 does not allow. */
    internal fun escape(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            when {
                ch == '&' -> sb.append("&amp;")
                ch == '<' -> sb.append("&lt;")
                ch == '>' -> sb.append("&gt;")
                ch == '"' -> sb.append("&quot;")
                ch == '\t' || ch == '\n' || ch == '\r' || ch >= ' ' && ch != '￾' && ch != '￿' -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun sheetXml(sheet: Sheet, timeZone: TimeZone): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        if (sheet.freezeHeader && sheet.rows.size > 1) {
            sb.append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        }
        if (sheet.widths.isNotEmpty()) {
            sb.append("<cols>")
            sheet.widths.forEachIndexed { i, w -> sb.append("""<col min="${i + 1}" max="${i + 1}" width="$w" customWidth="1"/>""") }
            sb.append("</cols>")
        }
        sb.append("<sheetData>")
        sheet.rows.forEachIndexed { r, row ->
            sb.append("""<row r="${r + 1}">""")
            row.forEachIndexed { c, cell ->
                val ref = columnName(c) + (r + 1)
                when (cell) {
                    is Cell.Text -> sb.append("""<c r="$ref" t="inlineStr"${if (cell.bold) " s=\"$STYLE_BOLD\"" else ""}><is><t xml:space="preserve">${escape(cell.value)}</t></is></c>""")
                    is Cell.Money -> {
                        val style = when {
                            cell.decimals == 0 && cell.bold -> STYLE_MONEY_0_BOLD
                            cell.decimals == 0 -> STYLE_MONEY_0
                            cell.bold -> STYLE_MONEY_2_BOLD
                            else -> STYLE_MONEY_2
                        }
                        sb.append("""<c r="$ref" s="$style"><v>${cell.value.toPlainString()}</v></c>""")
                    }
                    is Cell.Percent -> sb.append("""<c r="$ref" s="$STYLE_PERCENT"><v>${BigDecimal.valueOf(cell.basisPoints.toLong(), 4).toPlainString()}</v></c>""")
                    is Cell.Date -> sb.append("""<c r="$ref" s="$STYLE_DATE"><v>${serial(cell.millis, timeZone).toPlainString()}</v></c>""")
                    Cell.Empty -> Unit
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun contentTypes(sheetCount: Int) = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..sheetCount) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        append("</Types>")
    }

    private fun workbook(names: List<String>) = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""")
        names.forEachIndexed { i, name -> append("""<sheet name="${escape(name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""") }
        append("</sheets></workbook>")
    }

    private fun workbookRels(sheetCount: Int) = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("</Relationships>")
    }

    private const val ROOT_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>"""

    private const val STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><numFmts count="4"><numFmt numFmtId="164" formatCode="#,##0.00"/><numFmt numFmtId="165" formatCode="#,##0"/><numFmt numFmtId="166" formatCode="yyyy-mm-dd hh:mm"/><numFmt numFmtId="167" formatCode="0.0%"/></numFmts><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts><fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FFE8EEF7"/><bgColor indexed="64"/></patternFill></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="8"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/><xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="166" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="167" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="164" fontId="1" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyFont="1"/><xf numFmtId="165" fontId="1" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyFont="1"/></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
}
