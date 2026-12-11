package com.example.ui

import com.example.ai.FinancialContextSnapshot
import com.example.data.model.FinancialTransaction
import com.example.data.model.RecurringTransaction
import com.example.data.model.SavingsGoal
import com.example.data.model.SyncStatus
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.data.model.Wallet
import com.example.data.model.WalletTransfer
import com.example.data.model.WalletType
import com.example.data.preferences.ThemePreferences
import com.example.export.CategoryBreakdown
import com.example.export.ReportBarPoint
import com.example.export.ReportData
import com.example.export.ReportPeriod
import com.example.util.Formatters
import java.util.Calendar
import kotlin.math.roundToInt

data class MonthlyCashflowPoint(
    val label: String,
    val year: Int,
    val monthZeroBased: Int,
    val income: Long,
    val expense: Long,
    val cumulativeBalance: Long
)

data class IncomeFundStatus(
    val incomeTransaction: FinancialTransaction,
    val allocatedUsed: Long,
    val remainingAmount: Long
)

data class WalletStatus(
    val wallet: Wallet,
    val totalIncome: Long,
    val totalExpense: Long,
    val transferIn: Long,
    val transferOut: Long,
    val currentBalance: Long
)

data class MonthBookSummary(
    val monthKey: String,
    val periodLabel: String,
    val totalIncome: Long,
    val totalExpense: Long,
    val netDifference: Long,
    val endingBalance: Long,
    val transactionCount: Int
)

data class SmartAlertsSummary(
    val isLowBalance: Boolean = false,
    val currentTotalBalance: Long = 0L,
    val lowBalanceThreshold: Long = ThemePreferences.DEFAULT_LOW_BALANCE_THRESHOLD,
    val negativeWallets: List<WalletStatus> = emptyList(),
    val dueReminders: List<RecurringTransaction> = emptyList()
) {
    val hasAnyAlert: Boolean
        get() = isLowBalance || negativeWallets.isNotEmpty() || dueReminders.isNotEmpty()
}

data class RecurringNotificationSignal(
    val dueReminders: List<RecurringTransaction>,
    val autoExecutedTitles: List<String>
)

data class DashboardMetrics(
    val initialBalance: Long,
    val totalBalance: Long,
    val monthIncome: Long,
    val monthExpense: Long,
    val monthNetDifference: Long,
    val todayIncome: Long = 0L,
    val todayExpense: Long = 0L,
    val monthTransactionCount: Int = 0,
    val topExpenseCategoryName: String? = null,
    val topExpenseCategoryAmount: Long = 0L,
    val savingsRatePercent: Int = 0,
    val monthlySeries: List<MonthlyCashflowPoint>,
    val recentTransactions: List<FinancialTransaction>,
    val pendingSyncCount: Int
)

object FinanceComputations {

    fun resolveWalletForTransaction(
        tx: FinancialTransaction,
        wallets: List<Wallet>
    ): Wallet? {
        if (wallets.isEmpty()) return null
        val byId = wallets.associateBy { it.id }
        val explicitId = tx.walletId?.trim()
        if (!explicitId.isNullOrEmpty() && byId.containsKey(explicitId)) {
            return byId[explicitId]
        }
        val lower = tx.paymentMethod.lowercase()
        val inferredId = when {
            "cash" in lower || "tunai" in lower -> "wallet_cash"
            "qris" in lower || "e-wallet" in lower || "ewallet" in lower -> "wallet_ewallet"
            else -> "wallet_bank"
        }
        return byId[inferredId] ?: wallets.firstOrNull()
    }

    fun computeWalletStatuses(
        wallets: List<Wallet>,
        transactions: List<FinancialTransaction>,
        transfers: List<WalletTransfer>
    ): List<WalletStatus> {
        if (wallets.isEmpty()) return emptyList()
        val incomeSums = linkedMapOf<String, Long>()
        val expenseSums = linkedMapOf<String, Long>()
        val transferInSums = linkedMapOf<String, Long>()
        val transferOutSums = linkedMapOf<String, Long>()

        for (tx in transactions) {
            val wId = resolveWalletForTransaction(tx, wallets)?.id ?: continue
            if (tx.transactionType == TransactionType.INCOME) {
                incomeSums[wId] = (incomeSums[wId] ?: 0L) + tx.amount
            } else {
                expenseSums[wId] = (expenseSums[wId] ?: 0L) + tx.amount
            }
        }

        val walletIds = wallets.map { it.id }.toSet()
        for (tr in transfers) {
            if (tr.fromWalletId in walletIds && tr.toWalletId in walletIds && tr.fromWalletId != tr.toWalletId) {
                transferOutSums[tr.fromWalletId] = (transferOutSums[tr.fromWalletId] ?: 0L) + tr.amount
                transferInSums[tr.toWalletId] = (transferInSums[tr.toWalletId] ?: 0L) + tr.amount
            }
        }

        return wallets.map { w ->
            val inc = incomeSums[w.id] ?: 0L
            val exp = expenseSums[w.id] ?: 0L
            val tIn = transferInSums[w.id] ?: 0L
            val tOut = transferOutSums[w.id] ?: 0L
            val current = w.initialBalance + inc - exp + tIn - tOut
            WalletStatus(
                wallet = w,
                totalIncome = inc,
                totalExpense = exp,
                transferIn = tIn,
                transferOut = tOut,
                currentBalance = current
            )
        }
    }

    fun primaryThreeWallets(walletStatuses: List<WalletStatus>): List<WalletStatus> {
        val orderedTypes = listOf(WalletType.BANK, WalletType.CASH, WalletType.EWALLET)
        return orderedTypes.map { targetType ->
            walletStatuses.firstOrNull { it.wallet.walletTypeEnum == targetType && it.wallet.defaultWallet }
                ?: walletStatuses.firstOrNull { it.wallet.walletTypeEnum == targetType }
                ?: WalletStatus(
                    wallet = Wallet(
                        id = "placeholder_${targetType.name.lowercase()}",
                        name = targetType.labelId,
                        walletType = targetType.name,
                        iconKey = targetType.defaultIconKey,
                        colorHex = targetType.defaultColorHex,
                        defaultWallet = true
                    ),
                    totalIncome = 0L,
                    totalExpense = 0L,
                    transferIn = 0L,
                    transferOut = 0L,
                    currentBalance = 0L
                )
        }
    }

    fun computeMonthBookSummary(
        transactions: List<FinancialTransaction>,
        initialBalance: Long,
        year: Int,
        monthZeroBased: Int
    ): MonthBookSummary {
        val mKey = Formatters.monthKey(year, monthZeroBased)
        val periodLabel = Formatters.formatMonthYearId(monthZeroBased, year)
        val (startMs, endMs) = Formatters.monthRangeMillis(year, monthZeroBased)
        var monthInc = 0L
        var monthExp = 0L
        var count = 0
        var endingBal = initialBalance

        for (tx in transactions) {
            val isInc = tx.transactionType == TransactionType.INCOME
            if (tx.dateEpochMillis <= endMs) {
                if (isInc) endingBal += tx.amount else endingBal -= tx.amount
            }
            if (tx.dateEpochMillis in startMs..endMs) {
                count++
                if (isInc) monthInc += tx.amount else monthExp += tx.amount
            }
        }

        return MonthBookSummary(
            monthKey = mKey,
            periodLabel = periodLabel,
            totalIncome = monthInc,
            totalExpense = monthExp,
            netDifference = monthInc - monthExp,
            endingBalance = endingBal,
            transactionCount = count
        )
    }

    fun computeDashboardMetrics(
        transactions: List<FinancialTransaction>,
        initialBalance: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): DashboardMetrics {
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val curYear = nowCal.get(Calendar.YEAR)
        val curMonth = nowCal.get(Calendar.MONTH)
        val todayStart = Formatters.startOfDayMillis(nowMillis)
        val todayEnd = Formatters.endOfDayMillis(nowMillis)

        val bucketYears = IntArray(6)
        val bucketMonths = IntArray(6)
        val bucketLabels = Array(6) { "" }
        val bucketEndMillis = LongArray(6)
        val bucketIncome = LongArray(6)
        val bucketExpense = LongArray(6)
        val bucketCumDelta = LongArray(6)

        val helperCal = Calendar.getInstance()
        for (i in 0 until 6) {
            val offset = 5 - i
            helperCal.timeInMillis = nowMillis
            helperCal.set(Calendar.DAY_OF_MONTH, 1)
            helperCal.add(Calendar.MONTH, -offset)
            val y = helperCal.get(Calendar.YEAR)
            val m = helperCal.get(Calendar.MONTH)
            bucketYears[i] = y
            bucketMonths[i] = m
            bucketLabels[i] = Formatters.formatShortMonth(m)

            helperCal.clear()
            helperCal.set(Calendar.DAY_OF_MONTH, 1)
            helperCal.set(Calendar.YEAR, y)
            helperCal.set(Calendar.MONTH, m)
            helperCal.set(Calendar.DAY_OF_MONTH, helperCal.getActualMaximum(Calendar.DAY_OF_MONTH))
            helperCal.set(Calendar.HOUR_OF_DAY, 23)
            helperCal.set(Calendar.MINUTE, 59)
            helperCal.set(Calendar.SECOND, 59)
            helperCal.set(Calendar.MILLISECOND, 999)
            bucketEndMillis[i] = helperCal.timeInMillis
        }

        var totalIncomeAll = 0L
        var totalExpenseAll = 0L
        var monthIncome = 0L
        var monthExpense = 0L
        var todayIncome = 0L
        var todayExpense = 0L
        var monthTxCount = 0
        var pendingCount = 0
        val expenseByCategory = linkedMapOf<String, Long>()

        for (tx in transactions) {
            val isIncome = tx.transactionType == TransactionType.INCOME
            val amt = tx.amount
            val signedAmt = if (isIncome) amt else -amt
            if (isIncome) totalIncomeAll += amt else totalExpenseAll += amt

            if (tx.syncState == SyncStatus.PENDING || tx.syncState == SyncStatus.ERROR) {
                pendingCount++
            }

            val ts = tx.dateEpochMillis
            if (ts in todayStart..todayEnd) {
                if (isIncome) todayIncome += amt else todayExpense += amt
            }

            helperCal.timeInMillis = ts
            val txYear = helperCal.get(Calendar.YEAR)
            val txMonth = helperCal.get(Calendar.MONTH)

            if (txYear == curYear && txMonth == curMonth) {
                monthTxCount++
                if (isIncome) {
                    monthIncome += amt
                } else {
                    monthExpense += amt
                    val catName = tx.categoryName.ifBlank { "Lainnya" }
                    expenseByCategory[catName] = (expenseByCategory[catName] ?: 0L) + amt
                }
            }

            for (b in 0 until 6) {
                if (txYear == bucketYears[b] && txMonth == bucketMonths[b]) {
                    if (isIncome) bucketIncome[b] += amt else bucketExpense[b] += amt
                }
                if (ts <= bucketEndMillis[b]) {
                    bucketCumDelta[b] += signedAmt
                }
            }
        }

        val monthlySeries = List(6) { b ->
            MonthlyCashflowPoint(
                label = bucketLabels[b],
                year = bucketYears[b],
                monthZeroBased = bucketMonths[b],
                income = bucketIncome[b],
                expense = bucketExpense[b],
                cumulativeBalance = initialBalance + bucketCumDelta[b]
            )
        }

        val topExpense = expenseByCategory.maxByOrNull { it.value }
        val monthNet = monthIncome - monthExpense
        val savingsRate = if (monthIncome > 0L) {
            ((monthNet.toDouble() / monthIncome.toDouble()) * 100.0).toInt().coerceIn(-999, 100)
        } else {
            0
        }

        return DashboardMetrics(
            initialBalance = initialBalance,
            totalBalance = initialBalance + totalIncomeAll - totalExpenseAll,
            monthIncome = monthIncome,
            monthExpense = monthExpense,
            monthNetDifference = monthNet,
            todayIncome = todayIncome,
            todayExpense = todayExpense,
            monthTransactionCount = monthTxCount,
            topExpenseCategoryName = topExpense?.key,
            topExpenseCategoryAmount = topExpense?.value ?: 0L,
            savingsRatePercent = savingsRate,
            monthlySeries = monthlySeries,
            recentTransactions = transactions.take(5),
            pendingSyncCount = pendingCount
        )
    }

    fun buildFinancialContextSnapshot(
        userName: String,
        transactions: List<FinancialTransaction>,
        initialBalance: Long,
        walletStatuses: List<WalletStatus>,
        dueReminders: List<RecurringTransaction>,
        savingsGoals: List<SavingsGoal>,
        nowMillis: Long = System.currentTimeMillis()
    ): FinancialContextSnapshot {
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val curYear = nowCal.get(Calendar.YEAR)
        val curMonth = nowCal.get(Calendar.MONTH)

        val prevCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.MONTH, -1)
        }
        val prevYear = prevCal.get(Calendar.YEAR)
        val prevMonth = prevCal.get(Calendar.MONTH)

        val todayStart = Formatters.startOfDayMillis(nowMillis)
        val todayEnd = Formatters.endOfDayMillis(nowMillis)
        val (weekStart, weekEnd) = Formatters.weekRangeMillis(nowMillis)
        val (monthStart, monthEnd) = Formatters.monthRangeMillis(curYear, curMonth)
        val (prevMonthStart, prevMonthEnd) = Formatters.monthRangeMillis(prevYear, prevMonth)

        var totalIncAll = 0L
        var totalExpAll = 0L
        var todayInc = 0L
        var todayExp = 0L
        var weekInc = 0L
        var weekExp = 0L
        var monthInc = 0L
        var monthExp = 0L
        var prevMonthInc = 0L
        var prevMonthExp = 0L

        val monthCatExpense = linkedMapOf<String, Long>()
        val prevMonthCatExpense = linkedMapOf<String, Long>()

        for (tx in transactions) {
            val isInc = tx.transactionType == TransactionType.INCOME
            val amt = tx.amount
            if (isInc) totalIncAll += amt else totalExpAll += amt

            val ts = tx.dateEpochMillis
            if (ts in todayStart..todayEnd) {
                if (isInc) todayInc += amt else todayExp += amt
            }
            if (ts in weekStart..weekEnd) {
                if (isInc) weekInc += amt else weekExp += amt
            }
            if (ts in monthStart..monthEnd) {
                if (isInc) {
                    monthInc += amt
                } else {
                    monthExp += amt
                    val cat = tx.categoryName.ifBlank { "Lainnya" }
                    monthCatExpense[cat] = (monthCatExpense[cat] ?: 0L) + amt
                }
            }
            if (ts in prevMonthStart..prevMonthEnd) {
                if (isInc) {
                    prevMonthInc += amt
                } else {
                    prevMonthExp += amt
                    val cat = tx.categoryName.ifBlank { "Lainnya" }
                    prevMonthCatExpense[cat] = (prevMonthCatExpense[cat] ?: 0L) + amt
                }
            }
        }

        val sortedCats = monthCatExpense.entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }
        val topCat = sortedCats.firstOrNull()
        val prevTopCatAmt = if (topCat != null) (prevMonthCatExpense[topCat.first] ?: 0L) else 0L
        val topCatChangePct = if (topCat != null && prevTopCatAmt > 0L) {
            (((topCat.second - prevTopCatAmt).toDouble() / prevTopCatAmt.toDouble()) * 100.0).roundToInt()
        } else {
            null
        }

        val computedTotalBalance = if (walletStatuses.isNotEmpty()) {
            walletStatuses.sumOf { it.currentBalance }
        } else {
            initialBalance + totalIncAll - totalExpAll
        }

        return FinancialContextSnapshot(
            userName = userName,
            totalBalance = computedTotalBalance,
            initialBalance = initialBalance,
            todayIncome = todayInc,
            todayExpense = todayExp,
            weekPeriodLabel = "${Formatters.formatDateId(weekStart)} s/d ${Formatters.formatDateId(weekEnd)}",
            weekIncome = weekInc,
            weekExpense = weekExp,
            monthPeriodLabel = Formatters.formatMonthYearId(curMonth, curYear),
            monthIncome = monthInc,
            monthExpense = monthExp,
            monthNet = monthInc - monthExp,
            prevMonthPeriodLabel = Formatters.formatMonthYearId(prevMonth, prevYear),
            prevMonthIncome = prevMonthInc,
            prevMonthExpense = prevMonthExp,
            prevMonthNet = prevMonthInc - prevMonthExp,
            topExpenseCategoryName = topCat?.first,
            topExpenseCategoryAmount = topCat?.second ?: 0L,
            topExpensePrevMonthAmount = prevTopCatAmt,
            topExpenseChangePercent = topCatChangePct,
            categoryExpenseBreakdown = sortedCats,
            walletBalances = walletStatuses.map { it.wallet.name to it.currentBalance },
            dueBillsSummary = dueReminders.take(5).map {
                "${it.title} (${it.transactionType.labelId} ${Formatters.formatRupiah(it.amount)}, jatuh tempo ${it.nextDueFormatted})"
            },
            savingsSummary = savingsGoals.take(5).map {
                "${it.title}: terkumpul ${Formatters.formatRupiah(it.currentAmount)} dari target ${Formatters.formatRupiah(it.targetAmount)} (${it.progressPercent}%)"
            },
            recentTransactionsSummary = transactions.take(8).map {
                val wLabel = it.walletName?.takeIf { n -> n.isNotBlank() }?.let { n -> " [$n]" } ?: ""
                "${it.dateFormatted} | ${it.transactionType.labelId} | ${it.categoryName} | ${it.description} | ${Formatters.formatRupiah(it.amount)}$wLabel"
            }
        )
    }

    fun applyFilters(
        all: List<FinancialTransaction>,
        filter: TransactionFilterState
    ): List<FinancialTransaction> {
        val q = filter.searchQuery.trim().lowercase()
        val cal = Calendar.getInstance()

        val filtered = all.filter { tx ->
            val matchesQuery = q.isEmpty() ||
                tx.description.lowercase().contains(q) ||
                tx.categoryName.lowercase().contains(q) ||
                tx.paymentMethod.lowercase().contains(q) ||
                (tx.walletName?.lowercase()?.contains(q) == true) ||
                (tx.notes?.lowercase()?.contains(q) == true)

            val matchesType = when (filter.typeFilter) {
                TransactionTypeFilter.ALL -> true
                TransactionTypeFilter.INCOME -> tx.transactionType == TransactionType.INCOME
                TransactionTypeFilter.EXPENSE -> tx.transactionType == TransactionType.EXPENSE
            }

            val matchesCategory = filter.categoryId == null || tx.categoryId == filter.categoryId

            val matchesDate = if (filter.specificDateMillis != null) {
                val start = Formatters.startOfDayMillis(filter.specificDateMillis)
                val end = Formatters.endOfDayMillis(filter.specificDateMillis)
                tx.dateEpochMillis in start..end
            } else {
                true
            }

            val matchesMonthYear = if (filter.filterMonthZeroBased != null || filter.filterYear != null) {
                cal.timeInMillis = tx.dateEpochMillis
                val mOk = filter.filterMonthZeroBased == null || cal.get(Calendar.MONTH) == filter.filterMonthZeroBased
                val yOk = filter.filterYear == null || cal.get(Calendar.YEAR) == filter.filterYear
                mOk && yOk
            } else {
                true
            }

            matchesQuery && matchesType && matchesCategory && matchesDate && matchesMonthYear
        }

        return when (filter.sortOrder) {
            TransactionSortOrder.NEWEST -> filtered.sortedByDescending { it.dateEpochMillis }
            TransactionSortOrder.OLDEST -> filtered.sortedBy { it.dateEpochMillis }
            TransactionSortOrder.HIGHEST -> filtered.sortedByDescending { it.amount }
            TransactionSortOrder.LOWEST -> filtered.sortedBy { it.amount }
        }
    }

    fun computeIncomeAllocationMap(
        transactions: List<FinancialTransaction>
    ): Map<String, Long> {
        val map = linkedMapOf<String, Long>()
        for (tx in transactions) {
            if (tx.transactionType == TransactionType.EXPENSE) {
                val srcId = tx.sourceIncomeId?.trim()
                if (!srcId.isNullOrEmpty()) {
                    map[srcId] = (map[srcId] ?: 0L) + tx.amount
                }
            }
        }
        return map
    }

    fun computeIncomeFundStatuses(
        transactions: List<FinancialTransaction>,
        allocationMap: Map<String, Long> = computeIncomeAllocationMap(transactions)
    ): List<IncomeFundStatus> {
        return transactions
            .filter { it.transactionType == TransactionType.INCOME }
            .sortedByDescending { it.dateEpochMillis }
            .map { incomeTx ->
                val used = allocationMap[incomeTx.id] ?: 0L
                IncomeFundStatus(
                    incomeTransaction = incomeTx,
                    allocatedUsed = used,
                    remainingAmount = (incomeTx.amount - used).coerceAtLeast(0L)
                )
            }
    }

    fun buildReportData(
        all: List<FinancialTransaction>,
        categories: List<TransactionCategory>,
        initialBalance: Long,
        period: ReportPeriod,
        anchorMillis: Long
    ): ReportData {
        val (startMillis, endMillis, periodTitle) = periodBounds(period, anchorMillis)

        val prevCal = Calendar.getInstance().apply { timeInMillis = anchorMillis }
        when (period) {
            ReportPeriod.DAILY -> prevCal.add(Calendar.DAY_OF_YEAR, -1)
            ReportPeriod.WEEKLY -> prevCal.add(Calendar.WEEK_OF_YEAR, -1)
            ReportPeriod.MONTHLY -> prevCal.add(Calendar.MONTH, -1)
            ReportPeriod.YEARLY -> prevCal.add(Calendar.YEAR, -1)
        }
        val (prevStartMillis, prevEndMillis, _) = periodBounds(period, prevCal.timeInMillis)

        val periodTxs = all.filter { it.dateEpochMillis in startMillis..endMillis }
            .sortedByDescending { it.dateEpochMillis }
        val prevPeriodTxs = all.filter { it.dateEpochMillis in prevStartMillis..prevEndMillis }

        var totalInc = 0L
        var totalExp = 0L
        periodTxs.forEach {
            if (it.transactionType == TransactionType.INCOME) totalInc += it.amount else totalExp += it.amount
        }

        var prevInc = 0L
        var prevExp = 0L
        prevPeriodTxs.forEach {
            if (it.transactionType == TransactionType.INCOME) prevInc += it.amount else prevExp += it.amount
        }

        var endingBalance = initialBalance
        all.filter { it.dateEpochMillis <= endMillis }.forEach {
            if (it.transactionType == TransactionType.INCOME) endingBalance += it.amount else endingBalance -= it.amount
        }

        val catMap = categories.associateBy { it.id }
        val incomeBreakdown = buildBreakdown(periodTxs, catMap, TransactionType.INCOME, totalInc)
        val expenseBreakdown = buildBreakdown(periodTxs, catMap, TransactionType.EXPENSE, totalExp)
        val chartBars = buildPeriodChartBars(periodTxs, period, startMillis)

        val netDiff = totalInc - totalExp
        val savingsRatePct = if (totalInc > 0L) {
            ((netDiff.toDouble() / totalInc.toDouble()) * 100.0).toInt().coerceIn(-999, 100)
        } else {
            0
        }

        val topExp = expenseBreakdown.firstOrNull()
        val prevTopCatSum = if (topExp != null) {
            prevPeriodTxs
                .filter { it.transactionType == TransactionType.EXPENSE && it.categoryName == topExp.categoryName }
                .sumOf { it.amount }
        } else {
            0L
        }
        val topCatChangePct = if (topExp != null && prevTopCatSum > 0L) {
            (((topExp.totalAmount - prevTopCatSum).toDouble() / prevTopCatSum.toDouble()) * 100.0).toInt()
        } else {
            null
        }

        return ReportData(
            periodTitle = periodTitle,
            periodType = period,
            transactions = periodTxs,
            totalIncome = totalInc,
            totalExpense = totalExp,
            netDifference = netDiff,
            initialBalance = initialBalance,
            endingBalance = endingBalance,
            incomeBreakdown = incomeBreakdown,
            expenseBreakdown = expenseBreakdown,
            chartBars = chartBars,
            previousPeriodIncome = prevInc,
            previousPeriodExpense = prevExp,
            savingsRatePercent = savingsRatePct,
            topCategoryHighlightName = topExp?.categoryName,
            topCategoryHighlightAmount = topExp?.totalAmount ?: 0L,
            topCategoryChangePercent = topCatChangePct
        )
    }

    private fun periodBounds(period: ReportPeriod, anchorMillis: Long): Triple<Long, Long, String> {
        val cal = Calendar.getInstance().apply { timeInMillis = anchorMillis }
        return when (period) {
            ReportPeriod.DAILY -> Triple(
                Formatters.startOfDayMillis(anchorMillis),
                Formatters.endOfDayMillis(anchorMillis),
                Formatters.formatDateId(anchorMillis)
            )
            ReportPeriod.WEEKLY -> {
                val (start, end) = Formatters.weekRangeMillis(anchorMillis)
                Triple(start, end, "${Formatters.formatDateId(start)} - ${Formatters.formatDateId(end)}")
            }
            ReportPeriod.MONTHLY -> {
                val m = cal.get(Calendar.MONTH)
                val y = cal.get(Calendar.YEAR)
                val (start, end) = Formatters.monthRangeMillis(y, m)
                Triple(start, end, Formatters.formatMonthYearId(m, y))
            }
            ReportPeriod.YEARLY -> {
                val y = cal.get(Calendar.YEAR)
                val yCal = Calendar.getInstance().apply {
                    clear()
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, Calendar.JANUARY)
                }
                val start = Formatters.startOfDayMillis(yCal.timeInMillis)
                yCal.set(Calendar.MONTH, Calendar.DECEMBER)
                yCal.set(Calendar.DAY_OF_MONTH, 31)
                val end = Formatters.endOfDayMillis(yCal.timeInMillis)
                Triple(start, end, "Tahun $y")
            }
        }
    }

    private fun buildPeriodChartBars(
        periodTxs: List<FinancialTransaction>,
        period: ReportPeriod,
        startMillis: Long
    ): List<ReportBarPoint> {
        val cal = Calendar.getInstance()
        return when (period) {
            ReportPeriod.DAILY -> {
                val labels = listOf("00-06", "06-12", "12-18", "18-24")
                val inc = LongArray(4)
                val exp = LongArray(4)
                for (tx in periodTxs) {
                    cal.timeInMillis = tx.dateEpochMillis
                    val bucket = (cal.get(Calendar.HOUR_OF_DAY) / 6).coerceIn(0, 3)
                    if (tx.transactionType == TransactionType.INCOME) inc[bucket] += tx.amount else exp[bucket] += tx.amount
                }
                List(4) { i -> ReportBarPoint(labels[i], inc[i], exp[i]) }
            }
            ReportPeriod.WEEKLY -> {
                val dayLabels = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")
                val inc = LongArray(7)
                val exp = LongArray(7)
                for (tx in periodTxs) {
                    val idx = Formatters.daysUntil(tx.dateEpochMillis, startMillis).coerceIn(0, 6)
                    if (tx.transactionType == TransactionType.INCOME) inc[idx] += tx.amount else exp[idx] += tx.amount
                }
                List(7) { i -> ReportBarPoint(dayLabels[i], inc[i], exp[i]) }
            }
            ReportPeriod.MONTHLY -> {
                val labels = listOf("1-5", "6-10", "11-15", "16-20", "21-25", "26+")
                val inc = LongArray(6)
                val exp = LongArray(6)
                for (tx in periodTxs) {
                    cal.timeInMillis = tx.dateEpochMillis
                    val dom = cal.get(Calendar.DAY_OF_MONTH)
                    val bucket = ((dom - 1) / 5).coerceIn(0, 5)
                    if (tx.transactionType == TransactionType.INCOME) inc[bucket] += tx.amount else exp[bucket] += tx.amount
                }
                List(6) { i -> ReportBarPoint(labels[i], inc[i], exp[i]) }
            }
            ReportPeriod.YEARLY -> {
                val inc = LongArray(12)
                val exp = LongArray(12)
                for (tx in periodTxs) {
                    cal.timeInMillis = tx.dateEpochMillis
                    val m = cal.get(Calendar.MONTH).coerceIn(0, 11)
                    if (tx.transactionType == TransactionType.INCOME) inc[m] += tx.amount else exp[m] += tx.amount
                }
                List(12) { m -> ReportBarPoint(Formatters.formatShortMonth(m), inc[m], exp[m]) }
            }
        }
    }

    private fun buildBreakdown(
        txs: List<FinancialTransaction>,
        categoryMap: Map<String, TransactionCategory>,
        type: TransactionType,
        totalOfType: Long
    ): List<CategoryBreakdown> {
        val grouped = txs.filter { it.transactionType == type }.groupBy { it.categoryName }
        return grouped.map { (catName, list) ->
            val sum = list.sumOf { it.amount }
            val pct = if (totalOfType > 0L) (sum.toFloat() / totalOfType.toFloat()) else 0f
            val firstCatId = list.firstOrNull()?.categoryId.orEmpty()
            val catColorHex = categoryMap[firstCatId]?.colorHex.orEmpty()
            CategoryBreakdown(
                categoryName = catName,
                type = type,
                totalAmount = sum,
                count = list.size,
                percentage = pct,
                categoryId = firstCatId,
                colorHex = catColorHex
            )
        }.sortedByDescending { it.totalAmount }
    }
}
