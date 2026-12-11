package com.example

import com.example.data.model.FinancialTransaction
import com.example.data.model.MonthlyClosure
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringTransaction
import com.example.data.model.SavingsEntry
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.data.model.Wallet
import com.example.data.model.WalletTransfer
import com.example.data.model.WalletType
import com.example.data.sheets.GoogleSheetsClient
import com.example.data.sheets.SheetAuditLogEntry
import com.example.data.sheets.WorkspaceSyncSnapshot
import com.example.export.ReportData
import com.example.export.ReportExporter
import com.example.export.ReportPeriod
import com.example.ui.FinanceComputations
import com.example.util.DuplicateTransactionDetector
import com.example.util.Formatters
import com.example.util.WhatsAppBotCommand
import com.example.util.WhatsAppBotHelper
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
    fun formatters_monthKey_and_weekRangeMillis_workAccurately() {
        assertEquals("2026-02", Formatters.monthKey(2026, Calendar.FEBRUARY))
        val anchor = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 10, 14, 0, 0) // Thursday
        }.timeInMillis
        val (weekStart, weekEnd) = Formatters.weekRangeMillis(anchor)
        assertEquals("07/12/2026", Formatters.formatDateId(weekStart))
        assertEquals("13/12/2026", Formatters.formatDateId(weekEnd))
        assertEquals("2026-12", Formatters.monthKey(anchor))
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
    fun duplicateTransactionDetector_flagsSameDaySameAmountMatches_andRespectsIgnoreId() {
        val dayNoon = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 10, 12, 0, 0)
        }.timeInMillis
        val existing = listOf(
            FinancialTransaction(
                id = "tx_1",
                userId = "u1",
                dateEpochMillis = dayNoon,
                type = TransactionType.EXPENSE.name,
                categoryId = "exp_makan",
                categoryName = "Makan dan Minum",
                description = "Kopi Kenangan Siang",
                amount = 45_000L,
                paymentMethod = "QRIS"
            )
        )

        val exactDup = DuplicateTransactionDetector.findPotentialDuplicates(
            dateEpochMillis = dayNoon + 3_600_000L,
            type = TransactionType.EXPENSE,
            amount = 45_000L,
            categoryId = "exp_makan",
            description = "Kopi Kenangan Siang!",
            existingTransactions = existing
        )
        assertEquals(1, exactDup.size)

        val ignoredSelf = DuplicateTransactionDetector.findPotentialDuplicates(
            dateEpochMillis = dayNoon,
            type = TransactionType.EXPENSE,
            amount = 45_000L,
            categoryId = "exp_makan",
            description = "Kopi Kenangan Siang",
            existingTransactions = existing,
            ignoreTransactionId = "tx_1"
        )
        assertTrue(ignoredSelf.isEmpty())

        val differentAmount = DuplicateTransactionDetector.findPotentialDuplicates(
            dateEpochMillis = dayNoon,
            type = TransactionType.EXPENSE,
            amount = 50_000L,
            categoryId = "exp_makan",
            description = "Kopi Kenangan Siang",
            existingTransactions = existing
        )
        assertTrue(differentAmount.isEmpty())
    }

    @Test
    fun computeWalletStatuses_conservesTotalBalanceAcrossWalletTransfers() {
        val cashWallet = Wallet(
            id = "wallet_cash",
            userId = "u1",
            name = "Dompet Tunai",
            walletType = WalletType.CASH.name,
            initialBalance = 200_000L,
            defaultWallet = true
        )
        val bankWallet = Wallet(
            id = "wallet_bank",
            userId = "u1",
            name = "Rekening Bank",
            walletType = WalletType.BANK.name,
            initialBalance = 1_000_000L,
            defaultWallet = true
        )
        val dayMillis = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 10, 12, 0, 0)
        }.timeInMillis

        val txs = listOf(
            FinancialTransaction(
                id = "t1",
                userId = "u1",
                dateEpochMillis = dayMillis,
                type = TransactionType.INCOME.name,
                categoryId = "inc_gaji",
                categoryName = "Gaji",
                description = "Gaji",
                amount = 2_000_000L,
                paymentMethod = "Transfer",
                walletId = "wallet_bank",
                walletName = "Rekening Bank"
            ),
            FinancialTransaction(
                id = "t2",
                userId = "u1",
                dateEpochMillis = dayMillis,
                type = TransactionType.EXPENSE.name,
                categoryId = "exp_makan",
                categoryName = "Makan",
                description = "Makan Siang",
                amount = 100_000L,
                paymentMethod = "Cash",
                walletId = "wallet_cash",
                walletName = "Dompet Tunai"
            )
        )
        val transfers = listOf(
            WalletTransfer(
                id = "tr_1",
                userId = "u1",
                fromWalletId = "wallet_bank",
                fromWalletName = "Rekening Bank",
                toWalletId = "wallet_cash",
                toWalletName = "Dompet Tunai",
                amount = 500_000L,
                dateEpochMillis = dayMillis,
                dateFormatted = "10/12/2026"
            )
        )

        val statuses = FinanceComputations.computeWalletStatuses(
            wallets = listOf(cashWallet, bankWallet),
            transactions = txs,
            transfers = transfers
        )
        val cashStatus = statuses.first { it.wallet.id == "wallet_cash" }
        val bankStatus = statuses.first { it.wallet.id == "wallet_bank" }

        // Cash: 200k initial - 100k expense + 500k transferIn = 600k
        assertEquals(600_000L, cashStatus.currentBalance)
        // Bank: 1,000k initial + 2,000k income - 500k transferOut = 2,500k
        assertEquals(2_500_000L, bankStatus.currentBalance)
        // Combined balance conserved = 3,100k, and month summary ignores internal transfer
        assertEquals(3_100_000L, statuses.sumOf { it.currentBalance })

        val bookSummary = FinanceComputations.computeMonthBookSummary(
            transactions = txs,
            initialBalance = 1_200_000L,
            year = 2026,
            monthZeroBased = Calendar.DECEMBER
        )
        assertEquals(2_000_000L, bookSummary.totalIncome)
        assertEquals(100_000L, bookSummary.totalExpense)
        assertEquals(1_900_000L, bookSummary.netDifference)
        assertEquals(2, bookSummary.transactionCount)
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

    @Test
    fun whatsAppBotHelper_parsesCommandsAndFormatsOfficialMessages() {
        assertEquals(WhatsAppBotCommand.CheckBalance, WhatsAppBotHelper.parseCommand("/saldo"))
        assertEquals(WhatsAppBotCommand.CheckProfit, WhatsAppBotHelper.parseCommand("/untung"))
        assertEquals(WhatsAppBotCommand.CheckProfit, WhatsAppBotHelper.parseCommand("!laba"))
        assertEquals(WhatsAppBotCommand.CheckBills, WhatsAppBotHelper.parseCommand("/tagihan"))
        assertEquals(WhatsAppBotCommand.CheckNotifications, WhatsAppBotHelper.parseCommand("/notif"))
        assertEquals(WhatsAppBotCommand.FullReport, WhatsAppBotHelper.parseCommand("/laporan"))

        val catatCmd = WhatsAppBotHelper.parseCommand("/catat Kopi susu 25rb pakai QRIS")
        assertTrue(catatCmd is WhatsAppBotCommand.RecordTransaction)
        assertEquals(
            "Kopi susu 25rb pakai QRIS",
            (catatCmd as WhatsAppBotCommand.RecordTransaction).transactionText
        )

        val plainCmd = WhatsAppBotHelper.parseCommand("Beli token listrik 200rb")
        assertTrue(plainCmd is WhatsAppBotCommand.RecordTransaction)
        assertEquals(
            "Beli token listrik 200rb",
            (plainCmd as WhatsAppBotCommand.RecordTransaction).transactionText
        )

        val snapshot = com.example.ai.FinancialContextSnapshot(
            userName = "Budi",
            totalBalance = 4_500_000L,
            initialBalance = 0L,
            todayIncome = 0L,
            todayExpense = 0L,
            weekPeriodLabel = "Minggu Ini",
            weekIncome = 0L,
            weekExpense = 450_000L,
            monthPeriodLabel = "Desember 2026",
            monthIncome = 6_000_000L,
            monthExpense = 1_500_000L,
            monthNet = 4_500_000L,
            prevMonthPeriodLabel = "November 2026",
            prevMonthIncome = 5_000_000L,
            prevMonthExpense = 1_200_000L,
            prevMonthNet = 3_800_000L,
            topExpenseCategoryName = "Belanja",
            topExpenseCategoryAmount = 900_000L,
            topExpensePrevMonthAmount = 780_000L,
            topExpenseChangePercent = 15,
            categoryExpenseBreakdown = emptyList(),
            walletBalances = listOf(
                "Rekening Bank" to 3_000_000L,
                "Dompet Tunai" to 500_000L,
                "E-Wallet" to 1_000_000L
            ),
            dueBillsSummary = emptyList(),
            savingsSummary = emptyList(),
            recentTransactionsSummary = emptyList()
        )
        val alerts = com.example.ui.SmartAlertsSummary(
            isLowBalance = true,
            currentTotalBalance = 4_500_000L,
            lowBalanceThreshold = 5_000_000L,
            negativeWallets = emptyList(),
            dueReminders = listOf(
                com.example.data.model.RecurringTransaction(
                    id = "bill_1",
                    title = "Internet Kantor",
                    amount = 350_000L,
                    nextDueFormatted = "12/12/2026",
                    nextDueEpochMillis = System.currentTimeMillis() + 86_400_000L
                )
            )
        )

        val fullStatus = WhatsAppBotHelper.buildFullWhatsappStatusMessage(snapshot, alerts)
        assertTrue(fullStatus.contains("Rp 4.500.000"))
        assertTrue(fullStatus.contains("+Rp 4.500.000"))
        assertTrue(fullStatus.contains("Rekening Bank"))
        assertTrue(fullStatus.contains("Internet Kantor"))
        assertTrue(fullStatus.contains("Saldo menipis"))
    }

    @Test
    fun primaryThreeWallets_alwaysReturnsBankCashEwalletInFixedOrder() {
        val cashOnly = listOf(
            Wallet(
                id = "w_cash",
                userId = "u1",
                name = "Dompet Tunai",
                walletType = WalletType.CASH.name,
                initialBalance = 350_000L,
                defaultWallet = true
            )
        )
        val statuses = FinanceComputations.computeWalletStatuses(
            wallets = cashOnly,
            transactions = emptyList(),
            transfers = emptyList()
        )
        val three = FinanceComputations.primaryThreeWallets(statuses)
        assertEquals(3, three.size)
        assertEquals(WalletType.BANK, three[0].wallet.walletTypeEnum)
        assertEquals(WalletType.CASH, three[1].wallet.walletTypeEnum)
        assertEquals(WalletType.EWALLET, three[2].wallet.walletTypeEnum)
        assertEquals(0L, three[0].currentBalance)
        assertEquals(350_000L, three[1].currentBalance)
        assertEquals(0L, three[2].currentBalance)
    }

    @Test
    fun googleSheetsClient_buildWorkspacePayloadMap_includesAllTabsAndAuditLog() {
        val wallet = Wallet(
            id = "w1",
            name = "Dompet Tunai",
            walletType = WalletType.CASH.name,
            initialBalance = 100_000L,
            defaultWallet = true
        )
        val goal = SavingsGoal(
            id = "g1",
            title = "Dana Darurat",
            targetAmount = 1_000_000L,
            currentAmount = 500_000L,
            deadlineFormatted = "31/12/2026"
        )
        val entry = SavingsEntry(
            id = "se1",
            goalId = "g1",
            goalTitle = "Dana Darurat",
            amount = 250_000L,
            dateFormatted = "11/12/2026"
        )
        val recurring = RecurringTransaction(
            id = "r1",
            title = "Internet",
            categoryName = "Tagihan",
            amount = 350_000L,
            nextDueFormatted = "20/12/2026"
        )
        val transfer = WalletTransfer(
            id = "tr1",
            fromWalletName = "Rekening Bank",
            toWalletName = "Dompet Tunai",
            amount = 200_000L,
            dateFormatted = "11/12/2026"
        )
        val closure = MonthlyClosure(
            monthKey = "2026-11",
            periodLabel = "November 2026",
            locked = true,
            totalIncomeSnapshot = 5_000_000L,
            totalExpenseSnapshot = 2_000_000L,
            endingBalanceSnapshot = 3_000_000L,
            closedByName = "Ahmad"
        )
        val category = TransactionCategory(
            id = "c1",
            name = "Penjualan",
            type = TransactionType.INCOME.name
        )
        val payload = GoogleSheetsClient().buildWorkspacePayloadMap(
            spreadsheetId = "sid_123",
            sheetName = "Transaksi",
            snapshot = WorkspaceSyncSnapshot(
                transactions = emptyList(),
                walletBalances = listOf(wallet to 300_000L),
                savingsGoals = listOf(goal),
                savingsEntries = listOf(entry),
                recurringRules = listOf(recurring),
                walletTransfers = listOf(transfer),
                monthlyClosures = listOf(closure),
                categories = listOf(category),
                auditLogs = listOf(
                    SheetAuditLogEntry(
                        actor = "Ahmad",
                        action = "BACKUP_SEMUA_DATA",
                        targetId = "sid_123",
                        description = "Test sync"
                    )
                )
            )
        )

        assertEquals("syncWorkspace", payload["action"])
        val wallets = payload["wallets"] as List<*>
        assertEquals(1, wallets.size)
        val firstWallet = wallets[0] as Map<*, *>
        assertEquals(300_000L, firstWallet["saldoSaatIni"])
        assertEquals(1, (payload["savingsGoals"] as List<*>).size)
        assertEquals(1, (payload["savingsEntries"] as List<*>).size)
        assertEquals(1, (payload["recurringRules"] as List<*>).size)
        assertEquals(1, (payload["walletTransfers"] as List<*>).size)
        assertEquals(1, (payload["monthlyClosures"] as List<*>).size)
        assertEquals(1, (payload["categories"] as List<*>).size)
        assertEquals(1, (payload["auditLogs"] as List<*>).size)
    }
}
