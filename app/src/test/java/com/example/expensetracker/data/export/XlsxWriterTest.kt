package com.example.expensetracker.data.export

import com.example.expensetracker.data.export.XlsxWriter.Cell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.util.TimeZone
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class XlsxWriterTest {
    private val utc = TimeZone.getTimeZone("UTC")

    private fun unzip(bytes: ByteArray): Map<String, String> {
        val files = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                files[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        return files
    }

    @Test
    fun writesAWellFormedWorkbook() {
        val out = ByteArrayOutputStream()
        XlsxWriter.write(
            listOf(
                XlsxWriter.Sheet(
                    "Entries",
                    listOf(
                        listOf(Cell.Text("Date", bold = true), Cell.Text("Note", bold = true), Cell.Text("Amount", bold = true)),
                        listOf(Cell.Date(0), Cell.Text("Tea & <snacks> \"x\"\u0001"), Cell.Money(BigDecimal("-1234.50"), 2)),
                        listOf(Cell.Empty, Cell.Text("दूध"), Cell.Percent(1250)),
                    ),
                    widths = listOf(16, 30, 12),
                ),
                XlsxWriter.Sheet("Entries", listOf(listOf(Cell.Text("again")))), // same name gets a suffix
            ),
            out, utc,
        )
        val files = unzip(out.toByteArray())
        assertEquals(
            setOf("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels", "xl/styles.xml", "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml"),
            files.keys,
        )
        // Every part parses as XML.
        val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        files.values.forEach { parser.parse(ByteArrayInputStream(it.toByteArray(Charsets.UTF_8))) }

        val sheet = files.getValue("xl/worksheets/sheet1.xml")
        assertTrue(sheet.contains("Tea &amp; &lt;snacks&gt; &quot;x&quot;</t>")) // control character dropped
        assertTrue(sheet.contains("<v>-1234.50</v>")) // exact decimal, no floating point
        assertTrue(sheet.contains("<v>0.1250</v>")) // 12.5 %
        assertTrue(sheet.contains("<v>25569</v>")) // 1 Jan 1970
        assertTrue(sheet.contains("दूध"))
        assertTrue(sheet.contains("state=\"frozen\""))
        assertTrue(files.getValue("xl/workbook.xml").contains("name=\"Entries (2)\""))
    }

    @Test
    fun excelDateSerials() {
        val jan1 = 1_767_225_600_000L // 2026-01-01T00:00Z
        assertEquals(BigDecimal("46023"), XlsxWriter.serial(jan1, utc))
        assertEquals(BigDecimal("46023.5"), XlsxWriter.serial(jan1 + 12 * 3_600_000L, utc))
        // India is 5 h 30 min ahead: midnight UTC is 05:30 local.
        assertEquals(BigDecimal("46023.2291666667"), XlsxWriter.serial(jan1, TimeZone.getTimeZone("Asia/Kolkata")))
    }

    @Test
    fun columnNamesAndSheetNames() {
        assertEquals(listOf("A", "Z", "AA", "AZ", "BA", "ZZ", "AAA"), listOf(0, 25, 26, 51, 52, 701, 702).map(XlsxWriter::columnName))
        assertEquals(listOf("a b", "Sheet2", "x".repeat(31)), XlsxWriter.uniqueNames(listOf("a/b", " ", "x".repeat(40))))
    }
}
