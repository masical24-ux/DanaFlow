package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.FinancialTransaction
import com.example.data.model.MonthlyClosure
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.data.model.WalletTransfer
import com.example.ui.FinanceComputations
import com.example.ui.components.TransactionCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.PureWhite
import com.example.util.Formatters
import java.util.Calendar

private val WEEKDAY_HEADERS = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")

private data class DayMarkerSummary(
    val hasIncome: Boolean = false,
    val hasExpense: Boolean = false,
    val hasTransfer: Boolean = false
)

@Composable
fun FinancialCalendarScreen(
    transactions: List<FinancialTransaction>,
    transfers: List<WalletTransfer>,
    categories: List<TransactionCategory>,
    monthlyClosures: List<MonthlyClosure>,
    initialBalance: Long,
    incomeAllocationMap: Map<String, Long>,
    isBusy: Boolean,
    onEditTransaction: (FinancialTransaction) -> Unit,
    onAddTransactionForDate: (Long) -> Unit,
    onSetMonthLock: (year: Int, monthZeroBased: Int, locked: Boolean, note: String?) -> Unit,
    onBack: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    BackHandler { onBack() }

    val nowCal = remember { Calendar.getInstance() }
    var currentYear by remember { mutableIntStateOf(nowCal.get(Calendar.YEAR)) }
    var currentMonth by remember { mutableIntStateOf(nowCal.get(Calendar.MONTH)) }
    var selectedDayOfMonth by remember { mutableIntStateOf(nowCal.get(Calendar.DAY_OF_MONTH)) }
    var showLockConfirmDialog by remember { mutableStateOf(false) }

    val currentMonthKey = remember(currentYear, currentMonth) {
        Formatters.monthKey(currentYear, currentMonth)
    }
    val currentClosure = remember(monthlyClosures, currentMonthKey) {
        monthlyClosures.firstOrNull { it.monthKey == currentMonthKey }
    }
    val isMonthLocked = currentClosure?.locked == true

    val monthBookSummary = remember(transactions, initialBalance, currentYear, currentMonth) {
        FinanceComputations.computeMonthBookSummary(transactions, initialBalance, currentYear, currentMonth)
    }

    val daysInMonth = remember(currentYear, currentMonth) {
        Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, currentYear)
            set(Calendar.MONTH, currentMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
    val safeSelectedDay = selectedDayOfMonth.coerceIn(1, daysInMonth)

    val leadingEmptySlots = remember(currentYear, currentMonth) {
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, currentYear)
            set(Calendar.MONTH, currentMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        // Convert Sunday(1)..Saturday(7) -> Monday(0)..Sunday(6)
        (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
    }

    val dayMarkers = remember(transactions, transfers, currentYear, currentMonth) {
        val map = mutableMapOf<Int, DayMarkerSummary>()
        val cal = Calendar.getInstance()
        for (tx in transactions) {
            cal.timeInMillis = tx.dateEpochMillis
            if (cal.get(Calendar.YEAR) == currentYear && cal.get(Calendar.MONTH) == currentMonth) {
                val dom = cal.get(Calendar.DAY_OF_MONTH)
                val prev = map[dom] ?: DayMarkerSummary()
                map[dom] = if (tx.transactionType == TransactionType.INCOME) {
                    prev.copy(hasIncome = true)
                } else {
                    prev.copy(hasExpense = true)
                }
            }
        }
        for (tr in transfers) {
            cal.timeInMillis = tr.dateEpochMillis
            if (cal.get(Calendar.YEAR) == currentYear && cal.get(Calendar.MONTH) == currentMonth) {
                val dom = cal.get(Calendar.DAY_OF_MONTH)
                val prev = map[dom] ?: DayMarkerSummary()
                map[dom] = prev.copy(hasTransfer = true)
            }
        }
        map
    }

    val selectedDateMillis = remember(currentYear, currentMonth, safeSelectedDay) {
        Calendar.getInstance().apply {
            clear()
            set(currentYear, currentMonth, safeSelectedDay, 12, 0, 0)
        }.timeInMillis
    }

    val dayTransactions = remember(transactions, selectedDateMillis) {
        val start = Formatters.startOfDayMillis(selectedDateMillis)
        val end = Formatters.endOfDayMillis(selectedDateMillis)
        transactions.filter { it.dateEpochMillis in start..end }
    }
    val dayTransfers = remember(transfers, selectedDateMillis) {
        val start = Formatters.startOfDayMillis(selectedDateMillis)
        val end = Formatters.endOfDayMillis(selectedDateMillis)
        transfers.filter { it.dateEpochMillis in start..end }
    }
    val dayIncome = remember(dayTransactions) {
        dayTransactions.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amount }
    }
    val dayExpense = remember(dayTransactions) {
        dayTransactions.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amount }
    }

    val categoryMap = remember(categories) { categories.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("financial_calendar_screen"),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("calendar_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                }
                Column {
                    Text(
                        text = "Kalender & Tutup Buku",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Pantau transaksi harian & kunci periode bulanan",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Month Navigator + Calendar Grid Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, financeColors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            if (currentMonth == Calendar.JANUARY) {
                                currentMonth = Calendar.DECEMBER
                                currentYear--
                            } else {
                                currentMonth--
                            }
                            selectedDayOfMonth = 1
                        }) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Bulan Sebelumnya")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isMonthLocked) {
                                Icon(
                                    Icons.Rounded.Lock,
                                    contentDescription = "Terkunci",
                                    tint = financeColors.warning,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = Formatters.formatMonthYearId(currentMonth, currentYear),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        IconButton(onClick = {
                            if (currentMonth == Calendar.DECEMBER) {
                                currentMonth = Calendar.JANUARY
                                currentYear++
                            } else {
                                currentMonth++
                            }
                            selectedDayOfMonth = 1
                        }) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Bulan Berikutnya")
                        }
                    }

                    // Weekday headers
                    Row(modifier = Modifier.fillMaxWidth()) {
                        WEEKDAY_HEADERS.forEach { h ->
                            Text(
                                text = h,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Grid rows
                    val totalCells = leadingEmptySlots + daysInMonth
                    val rows = (totalCells + 6) / 7
                    for (r in 0 until rows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (c in 0 until 7) {
                                val cellIndex = r * 7 + c
                                val day = cellIndex - leadingEmptySlots + 1
                                if (day in 1..daysInMonth) {
                                    val isSelected = day == safeSelectedDay
                                    val marker = dayMarkers[day]
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (isSelected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                            )
                                            .clickable { selectedDayOfMonth = day },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = day.toString(),
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                ),
                                                color = if (isSelected) PureWhite else MaterialTheme.colorScheme.onSurface
                                            )
                                            if (marker != null && (marker.hasIncome || marker.hasExpense || marker.hasTransfer)) {
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    if (marker.hasIncome) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(5.dp)
                                                                .clip(CircleShape)
                                                                .background(if (isSelected) PureWhite else financeColors.income)
                                                        )
                                                    }
                                                    if (marker.hasExpense) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(5.dp)
                                                                .clip(CircleShape)
                                                                .background(if (isSelected) PureWhite else financeColors.expense)
                                                        )
                                                    }
                                                    if (marker.hasTransfer) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(5.dp)
                                                                .clip(CircleShape)
                                                                .background(if (isSelected) PureWhite else MaterialTheme.colorScheme.secondary)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Tutup Buku Bulanan Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = if (isMonthLocked) {
                    financeColors.warningContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                    1.dp,
                    if (isMonthLocked) financeColors.warning.copy(alpha = 0.5f) else financeColors.cardBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("monthly_closure_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (isMonthLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                contentDescription = null,
                                tint = if (isMonthLocked) financeColors.warning else financeColors.income,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (isMonthLocked) "Periode Terkunci (Tutup Buku)" else "Status Buku: Terbuka",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "${monthBookSummary.periodLabel} • ${monthBookSummary.transactionCount} transaksi",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (isMonthLocked) {
                            OutlinedButton(
                                onClick = { showLockConfirmDialog = true },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("unlock_month_button")
                            ) {
                                Text("Buka Kunci", maxLines = 1, softWrap = false)
                            }
                        } else {
                            Button(
                                onClick = { showLockConfirmDialog = true },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = financeColors.warning),
                                modifier = Modifier.testTag("lock_month_button")
                            ) {
                                Text("Tutup Buku", maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pemasukan", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = Formatters.formatRupiah(monthBookSummary.totalIncome),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = financeColors.income,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pengeluaran", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = Formatters.formatRupiah(monthBookSummary.totalExpense),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = financeColors.expense,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Saldo Akhir", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = Formatters.formatRupiah(monthBookSummary.endingBalance),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (!currentClosure?.note.isNullOrBlank()) {
                        Text(
                            text = "Catatan otorisasi: ${currentClosure.note}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Selected Day Summary + Quick Add
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tanggal ${Formatters.formatDateId(selectedDateMillis)}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Masuk ${Formatters.formatRupiah(dayIncome)} • Keluar ${Formatters.formatRupiah(dayExpense)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = { onAddTransactionForDate(selectedDateMillis) },
                    enabled = !isMonthLocked,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isMonthLocked) "Terkunci" else "Catat", maxLines = 1, softWrap = false)
                }
            }
        }

        if (dayTransactions.isEmpty() && dayTransfers.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Tidak ada transaksi atau transfer pada tanggal ${Formatters.formatDateId(selectedDateMillis)}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(items = dayTransactions, key = { it.id }) { tx ->
                TransactionCard(
                    transaction = tx,
                    category = categoryMap[tx.categoryId],
                    allocatedUsedAmount = incomeAllocationMap[tx.id] ?: 0L,
                    onClick = { onEditTransaction(tx) }
                )
            }
            items(items = dayTransfers, key = { "tr_${it.id}" }) { tr ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Transfer: ${tr.fromWalletName} → ${tr.toWalletName}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                if (!tr.note.isNullOrBlank()) {
                                    Text(tr.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        Text(
                            text = Formatters.formatRupiah(tr.amount),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showLockConfirmDialog) {
        var authNote by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showLockConfirmDialog = false },
            shape = RoundedCornerShape(24.dp),
            icon = {
                Icon(
                    imageVector = if (isMonthLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = financeColors.warning
                )
            },
            title = {
                Text(
                    text = if (isMonthLocked) {
                        "Otorisasi Buka Kunci ${monthBookSummary.periodLabel}?"
                    } else {
                        "Tutup Buku ${monthBookSummary.periodLabel}?"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isMonthLocked) {
                            "Membuka kunci mengizinkan penambahan, pengeditan, atau penghapusan transaksi pada periode ini."
                        } else {
                            "Setelah ditutup buku, seluruh transaksi dan transfer pada periode ${monthBookSummary.periodLabel} akan dikunci agar laporan tetap akurat."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = authNote,
                        onValueChange = { authNote = it.take(300) },
                        label = {
                            Text(if (isMonthLocked) "Alasan / Catatan Otorisasi" else "Catatan Tutup Buku (Opsional)")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isMonthLocked || authNote.trim().isNotEmpty(),
                    onClick = {
                        showLockConfirmDialog = false
                        onSetMonthLock(
                            currentYear,
                            currentMonth,
                            !isMonthLocked,
                            authNote.trim().takeIf { it.isNotEmpty() }
                        )
                    },
                    modifier = Modifier.testTag("confirm_month_lock_button")
                ) {
                    Text(if (isMonthLocked) "Otorisasi & Buka" else "Kunci Periode")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLockConfirmDialog = false }) { Text("Batal") }
            }
        )
    }
}
