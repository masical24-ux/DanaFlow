package com.example.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionType
import com.example.util.Formatters
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ReportPeriod(val labelId: String) {
    DAILY("Harian"),
    WEEKLY("Mingguan"),
    MONTHLY("Bulanan"),
    YEARLY("Tahunan")
}

data class CategoryBreakdown(
    val categoryName: String,
    val type: TransactionType,
    val totalAmount: Long,
    val count: Int,
    val percentage: Float,
    val categoryId: String = "",
    val colorHex: String = ""
)

data class ReportBarPoint(
    val label: String,
    val income: Long,
    val expense: Long
)

data class ReportData(
    val periodTitle: String,
    val periodType: ReportPeriod,
    val transactions: List<FinancialTransaction>,
    val totalIncome: Long,
    val totalExpense: Long,
    val netDifference: Long,
    val initialBalance: Long = 0L,
    val endingBalance: Long,
    val incomeBreakdown: List<CategoryBreakdown>,
    val expenseBreakdown: List<CategoryBreakdown>,
    val chartBars: List<ReportBarPoint> = emptyList(),
    val previousPeriodIncome: Long = 0L,
    val previousPeriodExpense: Long = 0L,
    val savingsRatePercent: Int = 0,
    val topCategoryHighlightName: String? = null,
    val topCategoryHighlightAmount: Long = 0L,
    val topCategoryChangePercent: Int? = null
)

object ReportExporter {

    fun generateCsvBytes(report: ReportData): ByteArray {
        val sb = StringBuilder()
        // UTF-8 BOM for clean Excel compatibility on Windows/Android
        sb.append('\uFEFF')
        sb.appendLine("Laporan Keuangan DanaFlow,${escapeCsv(report.periodTitle)}")
        sb.appendLine("Periode,${escapeCsv(report.periodType.labelId)}")
        sb.appendLine("Saldo Awal,${report.initialBalance}")
        sb.appendLine("Total Pemasukan,${report.totalIncome}")
        sb.appendLine("Total Pengeluaran,${report.totalExpense}")
        sb.appendLine("Selisih / Keuntungan,${report.netDifference}")
        sb.appendLine("Saldo Akhir,${report.endingBalance}")
        sb.appendLine()
        sb.appendLine("ID,Tanggal,Jenis,Kategori,Keterangan,Nominal (Rp),Metode Pembayaran,Catatan,Status Sinkron")
        report.transactions.forEach { tx ->
            sb.appendLine(
                listOf(
                    escapeCsv(tx.id),
                    escapeCsv(tx.dateFormatted),
                    escapeCsv(tx.transactionType.labelId),
                    escapeCsv(tx.categoryName),
                    escapeCsv(tx.description),
                    tx.amount.toString(),
                    escapeCsv(tx.paymentMethod),
                    escapeCsv(tx.notes.orEmpty()),
                    escapeCsv(tx.syncState.labelId)
                ).joinToString(",")
            )
        }
        return sb.toString().toByteArray(StandardCharsets.UTF_8)
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")
        val escaped = value.replace("\"", "\"\"")
        return if (needsQuotes) "\"$escaped\"" else escaped
    }

    fun generatePdfBytes(report: ReportData): ByteArray {
        val doc = PdfDocument()
        try {
            val pageWidth = 595 // A4 width in pt
            val pageHeight = 842 // A4 height in pt
            val margin = 36f
            val contentWidth = pageWidth - margin * 2

            val navyPaint = Paint().apply {
                color = Color.rgb(2, 132, 199)
                style = Paint.Style.FILL
            }
            val emeraldPaint = Paint().apply {
                color = Color.rgb(5, 150, 105)
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }
            val redPaint = Paint().apply {
                color = Color.rgb(225, 29, 72)
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }
            val titlePaint = Paint().apply {
                color = Color.WHITE
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }
            val subtitlePaint = Paint().apply {
                color = Color.rgb(224, 242, 254)
                textSize = 11f
                isAntiAlias = true
            }
            val sectionPaint = Paint().apply {
                color = Color.rgb(3, 105, 161)
                textSize = 13f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }
            val bodyPaint = Paint().apply {
                color = Color.rgb(30, 41, 59)
                textSize = 9.5f
                isAntiAlias = true
            }
            val boldBodyPaint = Paint().apply {
                color = Color.rgb(15, 23, 42)
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }
            val mutedPaint = Paint().apply {
                color = Color.rgb(100, 116, 139)
                textSize = 8.5f
                isAntiAlias = true
            }
            val boxBgPaint = Paint().apply {
                color = Color.rgb(241, 245, 249)
                style = Paint.Style.FILL
            }
            val zebraPaint = Paint().apply {
                color = Color.rgb(248, 250, 252)
                style = Paint.Style.FILL
            }
            val linePaint = Paint().apply {
                color = Color.rgb(226, 232, 240)
                strokeWidth = 1f
            }

            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            var page = doc.startPage(pageInfo)
            var canvas = page.canvas
            var y = 0f

            // Header banner
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 84f, navyPaint)
            canvas.drawText("DanaFlow - Laporan Keuangan", margin, 36f, titlePaint)
            canvas.drawText("Periode ${report.periodType.labelId}: ${report.periodTitle}", margin, 56f, subtitlePaint)
            canvas.drawText(
                "Dicetak: ${Formatters.formatDateTimeId(System.currentTimeMillis())}",
                pageWidth - margin - 140f,
                56f,
                subtitlePaint
            )
            y = 104f

            // Summary box
            canvas.drawRoundRect(margin, y, pageWidth - margin, y + 76f, 8f, 8f, boxBgPaint)
            val colW = contentWidth / 4f
            canvas.drawText("Total Pemasukan", margin + 10f, y + 22f, mutedPaint)
            canvas.drawText(Formatters.formatRupiah(report.totalIncome), margin + 10f, y + 42f, emeraldPaint)

            canvas.drawText("Total Pengeluaran", margin + colW + 10f, y + 22f, mutedPaint)
            canvas.drawText(Formatters.formatRupiah(report.totalExpense), margin + colW + 10f, y + 42f, redPaint)

            canvas.drawText("Selisih / Laba", margin + colW * 2 + 10f, y + 22f, mutedPaint)
            canvas.drawText(
                Formatters.formatRupiah(report.netDifference),
                margin + colW * 2 + 10f,
                y + 42f,
                if (report.netDifference >= 0) emeraldPaint else redPaint
            )

            canvas.drawText("Saldo Akhir", margin + colW * 3 + 10f, y + 22f, mutedPaint)
            canvas.drawText(Formatters.formatRupiah(report.endingBalance), margin + colW * 3 + 10f, y + 42f, boldBodyPaint)
            canvas.drawText(
                "Saldo Awal: ${Formatters.formatRupiah(report.initialBalance)}  •  Total Transaksi: ${report.transactions.size}",
                margin + 10f,
                y + 63f,
                mutedPaint
            )

            y += 98f
            canvas.drawText("Rincian Transaksi", margin, y, sectionPaint)
            y += 12f

            fun drawTableHeader() {
                canvas.drawRect(margin, y, pageWidth - margin, y + 22f, navyPaint)
                val headerPaint = Paint().apply {
                    color = Color.WHITE
                    textSize = 9f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    isAntiAlias = true
                }
                canvas.drawText("Tanggal", margin + 6f, y + 14f, headerPaint)
                canvas.drawText("Kategori", margin + 72f, y + 14f, headerPaint)
                canvas.drawText("Keterangan", margin + 165f, y + 14f, headerPaint)
                canvas.drawText("Metode", margin + 355f, y + 14f, headerPaint)
                canvas.drawText("Nominal", margin + 430f, y + 14f, headerPaint)
                y += 22f
            }

            drawTableHeader()

            report.transactions.forEachIndexed { idx, tx ->
                if (y > pageHeight - 52f) {
                    canvas.drawText("Halaman $pageNumber", pageWidth - margin - 60f, pageHeight - 20f, mutedPaint)
                    doc.finishPage(page)
                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                    page = doc.startPage(pageInfo)
                    canvas = page.canvas
                    y = 36f
                    drawTableHeader()
                }

                if (idx % 2 == 1) {
                    canvas.drawRect(margin, y, pageWidth - margin, y + 20f, zebraPaint)
                }
                canvas.drawText(tx.dateFormatted, margin + 6f, y + 13f, bodyPaint)
                canvas.drawText(tx.categoryName.take(15), margin + 72f, y + 13f, bodyPaint)
                canvas.drawText(tx.description.take(30), margin + 165f, y + 13f, bodyPaint)
                canvas.drawText(tx.paymentMethod.take(12), margin + 355f, y + 13f, bodyPaint)
                val amountStr = Formatters.formatRupiahSigned(tx.amount, tx.transactionType == TransactionType.INCOME)
                val amtPaint = if (tx.transactionType == TransactionType.INCOME) emeraldPaint else redPaint
                amtPaint.textSize = 9f
                canvas.drawText(amountStr, margin + 430f, y + 13f, amtPaint)
                canvas.drawLine(margin, y + 20f, pageWidth - margin, y + 20f, linePaint)
                y += 20f
            }

            canvas.drawText("Halaman $pageNumber", pageWidth - margin - 60f, pageHeight - 20f, mutedPaint)
            doc.finishPage(page)

            val out = ByteArrayOutputStream()
            doc.writeTo(out)
            return out.toByteArray()
        } finally {
            doc.close()
        }
    }

    /**
     * Generates a genuine Office Open XML (.xlsx) workbook using ZipOutputStream.
     */
    fun generateExcelXlsxBytes(report: ReportData): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            writeZipEntry(
                zip,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""
            )
            writeZipEntry(
                zip,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )
            writeZipEntry(
                zip,
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Laporan DanaFlow" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""
            )
            writeZipEntry(
                zip,
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""
            )
            writeZipEntry(
                zip,
                "xl/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><color rgb="FFFFFFFF"/><sz val="11"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0284C7"/></patternFill></fill>
  </fills>
  <borders count="1">
    <border><left/><right/><top/><bottom/><diagonal/></border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>"""
            )

            val sheetXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
                append(xmlRow(1, listOf("Laporan Keuangan DanaFlow", report.periodTitle), style = 1))
                append(xmlRow(2, listOf("Periode", report.periodType.labelId)))
                append(xmlNumericRow(3, "Saldo Awal", report.initialBalance))
                append(xmlNumericRow(4, "Total Pemasukan", report.totalIncome))
                append(xmlNumericRow(5, "Total Pengeluaran", report.totalExpense))
                append(xmlNumericRow(6, "Selisih / Keuntungan", report.netDifference))
                append(xmlNumericRow(7, "Saldo Akhir", report.endingBalance))
                append(
                    xmlRow(
                        9,
                        listOf("ID", "Tanggal", "Jenis", "Kategori", "Keterangan", "Nominal", "Metode Pembayaran", "Catatan", "Status Sinkron"),
                        style = 1
                    )
                )
                report.transactions.forEachIndexed { index, tx ->
                    val rowNum = 10 + index
                    append("""<row r="$rowNum">""")
                    append(xmlStrCell(cellRef(0, rowNum), tx.id))
                    append(xmlStrCell(cellRef(1, rowNum), tx.dateFormatted))
                    append(xmlStrCell(cellRef(2, rowNum), tx.transactionType.labelId))
                    append(xmlStrCell(cellRef(3, rowNum), tx.categoryName))
                    append(xmlStrCell(cellRef(4, rowNum), tx.description))
                    append(xmlNumCell(cellRef(5, rowNum), tx.amount))
                    append(xmlStrCell(cellRef(6, rowNum), tx.paymentMethod))
                    append(xmlStrCell(cellRef(7, rowNum), tx.notes.orEmpty()))
                    append(xmlStrCell(cellRef(8, rowNum), tx.syncState.labelId))
                    append("</row>")
                }
                append("</sheetData></worksheet>")
            }
            writeZipEntry(zip, "xl/worksheets/sheet1.xml", sheetXml)
        }
        return baos.toByteArray()
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun xmlRow(rowNum: Int, values: List<String>, style: Int = 0): String = buildString {
        append("""<row r="$rowNum">""")
        values.forEachIndexed { colIdx, text ->
            append(xmlStrCell(cellRef(colIdx, rowNum), text, style))
        }
        append("</row>")
    }

    private fun xmlNumericRow(rowNum: Int, label: String, number: Long): String = buildString {
        append("""<row r="$rowNum">""")
        append(xmlStrCell(cellRef(0, rowNum), label))
        append(xmlNumCell(cellRef(1, rowNum), number))
        append("</row>")
    }

    private fun xmlStrCell(ref: String, value: String, style: Int = 0): String {
        val styleAttr = if (style > 0) """ s="$style"""" else ""
        return """<c r="$ref" t="inlineStr"$styleAttr><is><t>${escapeXml(value)}</t></is></c>"""
    }

    private fun xmlNumCell(ref: String, value: Long): String =
        """<c r="$ref"><v>$value</v></c>"""

    private fun cellRef(colIdx: Int, rowNum: Int): String {
        val colChar = ('A'.code + colIdx).toChar()
        return "$colChar$rowNum"
    }

    private fun escapeXml(s: String): String = buildString {
        for (ch in s) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') append(ch)
            }
        }
    }

    fun writeTempFileForShare(context: Context, fileName: String, bytes: ByteArray): Uri {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
}
