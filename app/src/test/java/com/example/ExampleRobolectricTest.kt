package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionType
import com.example.export.ReportData
import com.example.export.ReportExporter
import com.example.export.ReportPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("DanaFlow", appName)
    }

    @Test
    fun `export csv xlsx and share uri produce valid output without row collisions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleTx = FinancialTransaction(
            id = "tx_1",
            userId = "user_1",
            dateEpochMillis = 1_760_000_000_000L,
            dateFormatted = "09/10/2025",
            type = TransactionType.INCOME.name,
            categoryId = "inc_penjualan",
            categoryName = "Penjualan",
            description = "Penjualan Produk Unggulan",
            amount = 250_000L,
            paymentMethod = "QRIS",
            notes = "Pelanggan toko"
        )
        val report = ReportData(
            periodTitle = "Oktober 2025",
            periodType = ReportPeriod.MONTHLY,
            transactions = listOf(sampleTx),
            totalIncome = 250_000L,
            totalExpense = 0L,
            netDifference = 250_000L,
            initialBalance = 1_000_000L,
            endingBalance = 1_250_000L,
            incomeBreakdown = emptyList(),
            expenseBreakdown = emptyList()
        )

        val csvBytes = ReportExporter.generateCsvBytes(report)
        val csv = String(csvBytes, Charsets.UTF_8)
        assertTrue(csv.contains("Saldo Awal,1000000"))
        assertTrue(csv.contains("Penjualan Produk Unggulan"))

        val xlsxBytes = ReportExporter.generateExcelXlsxBytes(report)
        var sheetXml = ""
        ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "xl/worksheets/sheet1.xml") {
                    sheetXml = zis.readBytes().toString(Charsets.UTF_8)
                    break
                }
                entry = zis.nextEntry
            }
        }
        assertTrue(sheetXml.contains("<row r=\"9\">"))
        assertTrue(sheetXml.contains("<row r=\"10\">"))
        assertTrue(sheetXml.contains("Penjualan Produk Unggulan"))

        val shareUri = ReportExporter.writeTempFileForShare(context, "laporan_test.csv", csvBytes)
        assertEquals("content", shareUri.scheme)
        assertEquals("${context.packageName}.fileprovider", shareUri.authority)
        assertTrue(shareUri.path?.contains("laporan_test.csv") == true)
    }
}
