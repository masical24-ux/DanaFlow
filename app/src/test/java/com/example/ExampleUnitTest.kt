package com.example

import com.example.data.model.FinancialTransaction
import com.example.data.model.RecurringFrequency
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionType
import com.example.data.sheets.GoogleSheetsClient
import com.example.export.ReportData
import com.example.export.ReportExporter
import com.example.export.ReportPeriod
import com.example.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.Calendar
import java.util.TimeZone
import java.util.zip.ZipInputStream

class ExampleUnitTest {

    @Test
    fun formatters_rupiah_and_signed_workCorrectly() {
        assertEquals("Rp 150.000", Formatters.formatRupiah(150_000L))
        assertEquals("-Rp 50.000", Formatters.formatRupiah(-50_000L))
        assertEquals("+Rp 200.000", Formatters.formatRupiahSigned(200_000L, isIncome = true))
        assertEquals("-Rp 75.000", Formatters.formatRupiahSigned(75_000L, isIncome = false))
    }

    @Test
    fun formatters_february_doesNotRollToMarch() {
        val febShort = Formatters.formatShortMonth(Calendar.FEBRUARY)
        assertTrue("Expected Feb but got $febShort", febShort.startsWith("Feb", ignoreCase = true))
        assertEquals("Februari 2026", Formatters.formatMonthYearId(Calendar.FEBRUARY, 2026))
    }

    @Test
    fun formatters_datePickerRoundTrip_preservesExactCalendarDay() {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2026, Calendar.MARCH, 15, 0, 0, 0)
        }
        val localNoon = Formatters.utcDatePickerMillisToLocalNoon(utcCal.timeInMillis)
        assertEquals("15/03/2026", Formatters.formatDateId(localNoon))

        val backToUtc = Formatters.localMillisToUtcDatePickerMillis(localNoon)
        assertEquals(utcCal.timeInMillis, backToUtc)
    }

    @Test
    fun formatters_extractSpreadsheetId_handlesUrlAndRawId() {
        val url = "https://docs.google.com/spreadsheets/d/1AbC_dEfG-123456/edit#gid=0"
        assertEquals("1AbC_dEfG-123456", Formatters.extractSpreadsheetId(url))
        assertEquals("1AbC_dEfG-123456", Formatters.extractSpreadsheetId("  1AbC_dEfG-123456  "))
    }

    @Test
    fun formatters_advanceRecurringDueMillis_and_daysUntil_workAccurately() {
        val cal = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.JANUARY, 15, 12, 0, 0)
        }
        val base = cal.timeInMillis

        val nextMonthly = Formatters.advanceRecurringDueMillis(base, RecurringFrequency.MONTHLY)
        assertEquals("15/02/2026", Formatters.formatDateId(nextMonthly))

        val nextWeekly = Formatters.advanceRecurringDueMillis(base, RecurringFrequency.WEEKLY)
        assertEquals("22/01/2026", Formatters.formatDateId(nextWeekly))

        val nextDaily = Formatters.advanceRecurringDueMillis(base, RecurringFrequency.DAILY)
        assertEquals("16/01/2026", Formatters.formatDateId(nextDaily))

        val nextYearly = Formatters.advanceRecurringDueMillis(base, RecurringFrequency.YEARLY)
        assertEquals("15/01/2027", Formatters.formatDateId(nextYearly))

        assertEquals(7, Formatters.daysUntil(nextWeekly, base))
        assertEquals(0, Formatters.daysUntil(base, base))
        assertEquals(-1, Formatters.daysUntil(base, nextDaily))
    }

    @Test
    fun savingsGoal_progressAndRemaining_computeCorrectly() {
        val goal = SavingsGoal(
            id = "g1",
            userId = "u1",
            title = "Dana Darurat",
            targetAmount = 10_000_000L,
            currentAmount = 3_500_000L,
            deadlineEpochMillis = 1_800_000_000_000L,
            deadlineFormatted = "15/01/2027"
        )
        assertEquals(35, goal.progressPercent)
        assertEquals(0.35f, goal.progressFraction, 0.001f)
        assertEquals(6_500_000L, goal.remainingToTarget)

        val completedGoal = goal.copy(currentAmount = 12_000_000L)
        assertEquals(100, completedGoal.progressPercent)
        assertEquals(1.0f, completedGoal.progressFraction, 0.001f)
        assertEquals(0L, completedGoal.remainingToTarget)
    }

    @Test
    fun expenseFundingAllocation_reducesSpecificIncomeRemainingBalance() {
        val incomeSalary = FinancialTransaction(
            id = "inc_1",
            userId = "u1",
            type = TransactionType.INCOME.name,
            categoryName = "Gaji",
            description = "Gaji Desember",
            amount = 5_000_000L
        )
        val expenses = listOf(
            FinancialTransaction(
                id = "exp_1",
                userId = "u1",
                type = TransactionType.EXPENSE.name,
                categoryName = "Tagihan",
                description = "Listrik & Internet",
                amount = 650_000L,
                sourceIncomeId = "inc_1",
                sourceIncomeLabel = "Gaji Desember"
            ),
            FinancialTransaction(
                id = "exp_2",
                userId = "u1",
                type = TransactionType.EXPENSE.name,
                categoryName = "Belanja",
                description = "Belanja Bulanan",
                amount = 1_350_000L,
                sourceIncomeId = "inc_1",
                sourceIncomeLabel = "Gaji Desember"
            ),
            FinancialTransaction(
                id = "exp_3",
                userId = "u1",
                type = TransactionType.EXPENSE.name,
                categoryName = "Makan",
                description = "Makan Siang",
                amount = 100_000L,
                sourceIncomeId = null
            )
        )
        val usedFromSalary = expenses
            .filter { it.transactionType == TransactionType.EXPENSE && it.sourceIncomeId == incomeSalary.id }
            .sumOf { it.amount }
        assertEquals(2_000_000L, usedFromSalary)
        assertEquals(3_000_000L, incomeSalary.amount - usedFromSalary)
    }

    @Test
    fun googleSheetsClient_parseCsvRows_parsesValidAndSkipsEmpty() {
        val csv = listOf(
            "ID,Tanggal,Jenis,Kategori,Keterangan,Nominal,Metode Pembayaran,Catatan,Diperbarui",
            "\"id1\",\"10/05/2026\",\"Pemasukan\",\"Penjualan\",\"Order \"\"Kopi\"\"\",125000,\"QRIS\",\"Lunas\",\"10/05/2026 09:00\"",
            "\"id2\",\"10/05/2026\",\"Pengeluaran\",\"Belanja\",\"\",50000,\"Cash\",\"\",\"10/05/2026 09:00\"",
            "\"id3\",\"11/05/2026\",\"Pengeluaran\",\"Operasional\",\"Listrik\",300000,\"Transfer\",\"Bulan Mei\",\"11/05/2026 10:00\""
        ).joinToString("\n")

        val rows = GoogleSheetsClient().parseCsvRows(csv)
        assertEquals(2, rows.size)
        assertEquals("Order \"Kopi\"", rows[0].description)
        assertEquals(TransactionType.INCOME, rows[0].type)
        assertEquals(125_000L, rows[0].amount)
        assertEquals("Listrik", rows[1].description)
        assertEquals(TransactionType.EXPENSE, rows[1].type)
    }

    @Test
    fun reportExporter_csvAndXlsx_generateValidStructureWithoutRowCollision() {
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

        val csv = String(ReportExporter.generateCsvBytes(report), Charsets.UTF_8)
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
    }
}
