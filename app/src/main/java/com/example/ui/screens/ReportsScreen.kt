package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.RecurringTransaction
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.export.CategoryBreakdown
import com.example.export.ReportData
import com.example.export.ReportExporter
import com.example.export.ReportPeriod
import com.example.ui.components.AnalyticsDonutChart
import com.example.ui.components.AnalyticsMultiBarChart
import com.example.ui.components.CategoryVisuals
import com.example.ui.components.DanaFlowIcons
import com.example.ui.components.IncomeExpenseComparisonBar
import com.example.ui.components.MiniBarSparkline
import com.example.ui.components.MiniDotGridSparkline
import com.example.ui.components.SegmentedTickProgressBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.PureWhite
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ReportAnalyticsTab(val label: String) {
    OVERVIEW("Ringkasan"),
    CATEGORIES("Kategori"),
    BUDGET("Anggaran")
}

private enum class ExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String
) {
    EXCEL(
        label = "Excel (.xlsx)",
        extension = "xlsx",
        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    ),
    PDF(
        label = "PDF (.pdf)",
        extension = "pdf",
        mimeType = "application/pdf"
    ),
    CSV(
        label = "CSV (.csv)",
        extension = "csv",
        mimeType = "text/csv"
    )
}

private val CATEGORY_BADGE_COLORS = listOf(
    Color(0xFF4C1D95),
    Color(0xFF8B5CF6),
    Color(0xFF6366F1),
    Color(0xFFE11D48),
    Color(0xFF0284C7),
    Color(0xFF059669)
)

@Composable
fun ReportsScreen(
    reportData: ReportData,
    selectedPeriod: ReportPeriod,
    categories: List<TransactionCategory> = emptyList(),
    savingsGoals: List<SavingsGoal> = emptyList(),
    recurringRules: List<RecurringTransaction> = emptyList(),
    onPeriodChange: (ReportPeriod) -> Unit,
    onShiftPeriod: (Int) -> Unit,
    onResetToday: () -> Unit,
    onBackToDashboard: () -> Unit = {},
    onOpenTransactionsForCategory: (String) -> Unit = {},
    onOpenSavingsGoals: () -> Unit = {},
    onOpenRecurringTransactions: () -> Unit = {},
    onNotify: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val financeColors = LocalFinanceColors.current
    val coroutineScope = rememberCoroutineScope()
    val categoryMap = remember(categories) { categories.associateBy { it.id } }

    var activeTab by remember { mutableStateOf(ReportAnalyticsTab.OVERVIEW) }
    var breakdownType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var showPeriodPickerDialog by remember { mutableStateOf(false) }
    var showPeriodDropdown by remember { mutableStateOf(false) }

    var pendingExportFormat by remember { mutableStateOf<ExportFormat?>(null) }
    var pendingSaveBytes by remember { mutableStateOf<ByteArray?>(null) }
    var isExporting by remember { mutableStateOf(false) }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val bytes = pendingSaveBytes
        pendingSaveBytes = null
        if (uri != null && bytes != null) {
            coroutineScope.launch {
                isExporting = true
                val errMsg = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(bytes)
                        }
                        null
                    } catch (e: Exception) {
                        e.localizedMessage ?: "Kesalahan I/O"
                    }
                }
                isExporting = false
                if (errMsg == null) {
                    onNotify("Laporan berhasil disimpan ke perangkat Anda", false)
                } else {
                    onNotify("Gagal menyimpan file: $errMsg", true)
                }
            }
        }
    }

    fun buildBytes(format: ExportFormat): ByteArray = when (format) {
        ExportFormat.EXCEL -> ReportExporter.generateExcelXlsxBytes(reportData)
        ExportFormat.PDF -> ReportExporter.generatePdfBytes(reportData)
        ExportFormat.CSV -> ReportExporter.generateCsvBytes(reportData)
    }

    fun suggestedFileName(format: ExportFormat): String {
        val safePeriod = reportData.periodTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return "DanaFlow_${selectedPeriod.labelId}_$safePeriod.${format.extension}"
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val screenBg = if (isDark) MaterialTheme.colorScheme.background else Color(0xFFF6F5FB)
    val indigoAccent = Color(0xFF6366F1)

    val activeBreakdown = remember(reportData, breakdownType) {
        if (breakdownType == TransactionType.EXPENSE) reportData.expenseBreakdown else reportData.incomeBreakdown
    }
    val activeBreakdownTotal = remember(reportData, breakdownType) {
        if (breakdownType == TransactionType.EXPENSE) reportData.totalExpense else reportData.totalIncome
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBg)
            .testTag("reports_screen"),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Editorial Analytics Header matching reference image
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onBackToDashboard,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("reports_back_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Kembali ke Dashboard",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Text(
                    text = "Laporan",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )

                Surface(
                    onClick = { showPeriodPickerDialog = true },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("reports_calendar_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = DanaFlowIcons.CalendarToday,
                            contentDescription = "Pilih Periode Laporan",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        // 3-Pill Segmented Tab Bar: Ringkasan / Kategori / Anggaran
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ReportAnalyticsTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Surface(
                            onClick = { activeTab = tab },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                            shadowElevation = if (selected) 1.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("report_tab_${tab.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 10.dp)
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        when (activeTab) {
            ReportAnalyticsTab.OVERVIEW -> {
                // Header row: "Pemasukan vs Pengeluaran" + filter button
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Pemasukan vs Pengeluaran",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f)
                        )
                        Box {
                            Surface(
                                onClick = { showPeriodDropdown = true },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = DanaFlowIcons.FilterList,
                                        contentDescription = "Ubah Periode",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = selectedPeriod.labelId,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showPeriodDropdown,
                                onDismissRequest = { showPeriodDropdown = false }
                            ) {
                                ReportPeriod.entries.forEach { period ->
                                    DropdownMenuItem(
                                        text = { Text(period.labelId) },
                                        onClick = {
                                            onPeriodChange(period)
                                            showPeriodDropdown = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Multi-bar chart card with inline prev/next date controls
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            AnalyticsMultiBarChart(
                                bars = reportData.chartBars,
                                periodLabel = reportData.periodTitle
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = { onShiftPeriod(-1) }) {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text("Sebelumnya", style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(onClick = onResetToday) {
                                    Text("Hari Ini", style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(onClick = { onShiftPeriod(1) }) {
                                    Text("Berikutnya", style = MaterialTheme.typography.labelSmall)
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                // 2-Column Income & Expense Stat Cards matching reference layout
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.55f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = DanaFlowIcons.TrendingUp,
                                            contentDescription = "Pemasukan",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Pemasukan",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = Formatters.formatRupiah(reportData.totalIncome),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = indigoAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    MiniBarSparkline(color = indigoAccent)
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.55f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = DanaFlowIcons.TrendingUp,
                                            contentDescription = "Pengeluaran",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Pengeluaran",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = Formatters.formatRupiah(reportData.totalExpense),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = financeColors.expense,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    MiniDotGridSparkline(color = financeColors.expense)
                                }
                            }
                        }
                    }
                }

                // Full-width "Tersimpan / Selisih" Card
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = DanaFlowIcons.Savings,
                                        contentDescription = "Tersimpan",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "Tersimpan",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "${reportData.savingsRatePercent}%",
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (reportData.netDifference >= 0) financeColors.income else financeColors.expense
                                        )
                                    }
                                    Text(
                                        text = "Selisih ${
                                            Formatters.formatRupiahSigned(
                                                reportData.netDifference,
                                                reportData.netDifference >= 0
                                            )
                                        } • Saldo akhir ${Formatters.formatRupiah(reportData.endingBalance)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            MiniBarSparkline(
                                color = if (reportData.netDifference >= 0) financeColors.income else financeColors.expense
                            )
                        }
                    }
                }

                // Top Categories section
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Kategori Teratas",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Surface(
                            onClick = {
                                breakdownType = if (breakdownType == TransactionType.EXPENSE) {
                                    TransactionType.INCOME
                                } else {
                                    TransactionType.EXPENSE
                                }
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                        ) {
                            Text(
                                text = breakdownType.labelId,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (activeBreakdown.isEmpty()) {
                    item {
                        EmptyReportCard("Belum ada transaksi ${breakdownType.labelId.lowercase()} pada periode ${reportData.periodTitle}.")
                    }
                } else {
                    itemsIndexed(
                        items = activeBreakdown.take(5),
                        key = { _, item -> "top_${item.type.name}_${item.categoryName}" },
                        contentType = { _, _ -> "top_category_card" }
                    ) { idx, item ->
                        val cat = categoryMap[item.categoryId]
                        AnalyticsCategoryProgressCard(
                            item = item,
                            iconKey = cat?.iconKey ?: if (item.type == TransactionType.INCOME) "payments" else "shopping_bag",
                            badgeColor = if (item.colorHex.isNotBlank()) {
                                CategoryVisuals.parseColor(item.colorHex, CATEGORY_BADGE_COLORS[idx % CATEGORY_BADGE_COLORS.size])
                            } else {
                                CATEGORY_BADGE_COLORS[idx % CATEGORY_BADGE_COLORS.size]
                            },
                            onClick = { onOpenTransactionsForCategory(item.categoryId) }
                        )
                    }
                }

                // Compact Download Row right in Overview too
                item {
                    ExportReportCard(
                        onExport = { pendingExportFormat = it }
                    )
                }
            }

            ReportAnalyticsTab.CATEGORIES -> {
                // Header: "Rincian Pengeluaran" + Period selector pill
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (breakdownType == TransactionType.EXPENSE) {
                                "Rincian Pengeluaran"
                            } else {
                                "Rincian Pemasukan"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = { showPeriodPickerDialog = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = reportData.periodTitle,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Ubah Periode",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Type Toggle Chips (Pengeluaran / Pemasukan)
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = breakdownType == TransactionType.EXPENSE,
                            onClick = { breakdownType = TransactionType.EXPENSE },
                            label = { Text("Pengeluaran", maxLines = 1, softWrap = false) }
                        )
                        FilterChip(
                            selected = breakdownType == TransactionType.INCOME,
                            onClick = { breakdownType = TransactionType.INCOME },
                            label = { Text("Pemasukan", maxLines = 1, softWrap = false) }
                        )
                    }
                }

                // Pastel Lavender Gradient Card containing Segmented Donut Ring + 2-column Legend
                item {
                    val cardGradient = if (isDark) {
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.surface,
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                            )
                        )
                    } else {
                        Brush.linearGradient(
                            listOf(
                                Color(0xFFEDE7FE),
                                Color(0xFFF6F5FC),
                                Color(0xFFFCECF3)
                            )
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(cardGradient)
                                .padding(20.dp)
                        ) {
                            AnalyticsDonutChart(
                                breakdown = activeBreakdown,
                                totalAmount = activeBreakdownTotal
                            )
                        }
                    }
                }

                // Smart Insight Mascot Callout Card
                if (activeBreakdown.isNotEmpty()) {
                    val topItem = activeBreakdown.first()
                    val pctChange = if (breakdownType == TransactionType.EXPENSE) reportData.topCategoryChangePercent else null
                    val headlineText = when {
                        pctChange != null && pctChange > 0 ->
                            "${topItem.categoryName} ${pctChange}% lebih tinggi periode ini."
                        pctChange != null && pctChange < 0 ->
                            "${topItem.categoryName} ${-pctChange}% lebih hemat periode ini."
                        else ->
                            "${topItem.categoryName} mendominasi ${(topItem.percentage * 100).toInt()}% periode ini."
                    }
                    val subtitleText =
                        "Tercatat ${Formatters.formatRupiah(topItem.totalAmount)} dari ${topItem.count} transaksi di kategori ${topItem.categoryName}."

                    item {
                        Surface(
                            onClick = { onOpenTransactionsForCategory(topItem.categoryId) },
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CuteInsightMascot(modifier = Modifier.size(44.dp))
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = headlineText,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = subtitleText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = DanaFlowIcons.NorthEast,
                                    contentDescription = "Lihat Detail",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // "Semua Kategori" header + Segmented progress cards
                item {
                    Text(
                        text = "Semua Kategori",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                if (activeBreakdown.isEmpty()) {
                    item {
                        EmptyReportCard("Belum ada rincian kategori pada periode ${reportData.periodTitle}.")
                    }
                } else {
                    itemsIndexed(
                        items = activeBreakdown,
                        key = { _, item -> "all_${item.type.name}_${item.categoryName}" },
                        contentType = { _, _ -> "all_category_card" }
                    ) { idx, item ->
                        val cat = categoryMap[item.categoryId]
                        AnalyticsCategoryProgressCard(
                            item = item,
                            iconKey = cat?.iconKey ?: if (item.type == TransactionType.INCOME) "payments" else "shopping_bag",
                            badgeColor = if (item.colorHex.isNotBlank()) {
                                CategoryVisuals.parseColor(item.colorHex, CATEGORY_BADGE_COLORS[idx % CATEGORY_BADGE_COLORS.size])
                            } else {
                                CATEGORY_BADGE_COLORS[idx % CATEGORY_BADGE_COLORS.size]
                            },
                            onClick = { onOpenTransactionsForCategory(item.categoryId) }
                        )
                    }
                }
            }

            ReportAnalyticsTab.BUDGET -> {
                // Period Summary + Cashflow Comparison Bar
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Ringkasan Arus Kas (${reportData.periodTitle})",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${reportData.transactions.size} transaksi",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IncomeExpenseComparisonBar(
                                income = reportData.totalIncome,
                                expense = reportData.totalExpense
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("Saldo Awal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = Formatters.formatRupiah(reportData.initialBalance),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Saldo Akhir", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = Formatters.formatRupiah(reportData.endingBalance),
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
                }

                // Target Tabungan Integration Card
                item {
                    val totalSaved = savingsGoals.sumOf { it.currentAmount }
                    val totalTarget = savingsGoals.sumOf { it.targetAmount }
                    val pct = if (totalTarget > 0L) ((totalSaved.toDouble() / totalTarget) * 100.0).toInt().coerceIn(0, 100) else 0

                    Surface(
                        onClick = onOpenSavingsGoals,
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(DanaFlowIcons.Flag, contentDescription = null, tint = financeColors.income)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Target Tabungan (${savingsGoals.size})",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                Text(
                                    text = "$pct% →",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = financeColors.income
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (pct / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(CircleShape),
                                color = financeColors.income,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                            Text(
                                text = "Terkumpul ${Formatters.formatRupiah(totalSaved)} dari ${Formatters.formatRupiah(totalTarget)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Recurring Commitments Summary Card
                item {
                    val activeRules = recurringRules.filter { it.active }
                    val totalScheduledOut = activeRules.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amount }
                    val totalScheduledIn = activeRules.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amount }
                    Surface(
                        onClick = onOpenRecurringTransactions,
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(DanaFlowIcons.Autorenew, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Tagihan & Jadwal (${activeRules.size} aktif)",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                Icon(DanaFlowIcons.NorthEast, contentDescription = "Kelola", modifier = Modifier.size(18.dp))
                            }
                            Text(
                                text = "Pemasukan rutin: ${Formatters.formatRupiah(totalScheduledIn)} • Tagihan rutin: ${Formatters.formatRupiah(totalScheduledOut)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Download Laporan Card
                item {
                    ExportReportCard(onExport = { pendingExportFormat = it })
                }
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }

    if (showPeriodPickerDialog) {
        AlertDialog(
            onDismissRequest = { showPeriodPickerDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Pilih Periode Laporan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReportPeriod.entries.forEach { period ->
                            FilterChip(
                                selected = selectedPeriod == period,
                                onClick = { onPeriodChange(period) },
                                label = { Text(period.labelId, maxLines = 1, softWrap = false) },
                                modifier = Modifier.testTag("period_tab_${period.name.lowercase()}")
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(onClick = { onShiftPeriod(-1) }) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Sebelumnya")
                            }
                            Text(
                                text = reportData.periodTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(onClick = { onShiftPeriod(1) }) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Berikutnya")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPeriodPickerDialog = false }) { Text("Selesai") }
            },
            dismissButton = {
                TextButton(onClick = {
                    onResetToday()
                    showPeriodPickerDialog = false
                }) { Text("Ke Hari Ini") }
            }
        )
    }

    pendingExportFormat?.let { format ->
        AlertDialog(
            onDismissRequest = { if (!isExporting) pendingExportFormat = null },
            title = { Text("Ekspor ${format.label}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pilih cara mengunduh laporan periode ${reportData.periodTitle} (${reportData.transactions.size} transaksi).")
                    if (isExporting) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Menyiapkan file...", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isExporting,
                    onClick = {
                        coroutineScope.launch {
                            isExporting = true
                            val result = runCatching {
                                withContext(Dispatchers.Default) { buildBytes(format) }
                            }
                            isExporting = false
                            result.onSuccess { bytes ->
                                pendingSaveBytes = bytes
                                pendingExportFormat = null
                                saveDocumentLauncher.launch(suggestedFileName(format))
                            }.onFailure { e ->
                                pendingExportFormat = null
                                onNotify("Gagal membuat file: ${e.localizedMessage}", true)
                            }
                        }
                    }
                ) {
                    Icon(DanaFlowIcons.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Simpan File")
                }
            },
            dismissButton = {
                Row {
                    OutlinedButton(
                        enabled = !isExporting,
                        onClick = {
                            coroutineScope.launch {
                                isExporting = true
                                val result = runCatching {
                                    val bytes = withContext(Dispatchers.Default) { buildBytes(format) }
                                    val fileName = suggestedFileName(format)
                                    withContext(Dispatchers.IO) {
                                        ReportExporter.writeTempFileForShare(context, fileName, bytes)
                                    }
                                }
                                isExporting = false
                                pendingExportFormat = null
                                result.onSuccess { uri ->
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = format.mimeType
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        putExtra(Intent.EXTRA_SUBJECT, "Laporan Keuangan DanaFlow - ${reportData.periodTitle}")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Bagikan Laporan"))
                                }.onFailure { e ->
                                    onNotify("Gagal membagikan file: ${e.localizedMessage}", true)
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Bagikan")
                    }
                    TextButton(enabled = !isExporting, onClick = { pendingExportFormat = null }) {
                        Text("Batal")
                    }
                }
            }
        )
    }
}

@Composable
private fun AnalyticsCategoryProgressCard(
    item: CategoryBreakdown,
    iconKey: String,
    badgeColor: Color,
    onClick: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(badgeColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = CategoryVisuals.iconForKey(iconKey),
                    contentDescription = item.categoryName,
                    tint = PureWhite,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.categoryName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    Text(
                        text = Formatters.formatRupiah(item.totalAmount),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                SegmentedTickProgressBar(
                    fraction = item.percentage,
                    activeColor = badgeColor
                )
            }
        }
    }
}

@Composable
private fun CuteInsightMascot(modifier: Modifier = Modifier) {
    val strokeColor = MaterialTheme.colorScheme.onSurface
    Canvas(modifier = modifier) {
        val r = size.minDimension * 0.44f
        val cx = size.width / 2f
        val cy = size.height * 0.56f
        // Cute rounded head with two little ear bumps
        drawCircle(
            color = Color(0xFFF3EEFF),
            radius = r,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = strokeColor,
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
        drawCircle(
            color = strokeColor,
            radius = 2.2.dp.toPx(),
            center = Offset(cx - r * 0.36f, cy - r * 0.05f)
        )
        drawCircle(
            color = strokeColor,
            radius = 2.2.dp.toPx(),
            center = Offset(cx + r * 0.36f, cy - r * 0.05f)
        )
        drawCircle(
            color = strokeColor,
            radius = 1.6.dp.toPx(),
            center = Offset(cx, cy + r * 0.25f)
        )
    }
}

@Composable
private fun ExportReportCard(
    onExport: (ExportFormat) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Download Laporan",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Simpan ke perangkat atau bagikan Excel, PDF, atau CSV",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExportButton(
                    label = "Excel",
                    icon = DanaFlowIcons.TableView,
                    color = financeColors.income,
                    onClick = { onExport(ExportFormat.EXCEL) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_excel_button")
                )
                ExportButton(
                    label = "PDF",
                    icon = DanaFlowIcons.PictureAsPdf,
                    color = financeColors.expense,
                    onClick = { onExport(ExportFormat.PDF) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_pdf_button")
                )
                ExportButton(
                    label = "CSV",
                    icon = DanaFlowIcons.Description,
                    color = MaterialTheme.colorScheme.primary,
                    onClick = { onExport(ExportFormat.CSV) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_csv_button")
                )
            }
        }
    }
}

@Composable
private fun EmptyReportCard(message: String) {
    val financeColors = LocalFinanceColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ExportButton(
    label: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = PureWhite)
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(17.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            softWrap = false
        )
    }
}
