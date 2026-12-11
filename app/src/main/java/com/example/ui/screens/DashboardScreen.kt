package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.FinancialTransaction
import com.example.data.model.RecurringTransaction
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionCategory
import com.example.data.model.UserProfile
import com.example.ui.DashboardMetrics
import com.example.ui.FinanceComputations
import com.example.ui.SmartAlertsSummary
import com.example.ui.WalletStatus
import com.example.ui.components.CategoryVisuals
import com.example.ui.components.TransactionCard
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SunnyYellow
import com.example.util.Formatters

@Composable
fun DashboardScreen(
    metrics: DashboardMetrics,
    profile: UserProfile?,
    categories: List<TransactionCategory>,
    incomeAllocationMap: Map<String, Long> = emptyMap(),
    savingsGoals: List<SavingsGoal> = emptyList(),
    recurringRules: List<RecurringTransaction> = emptyList(),
    dueReminders: List<RecurringTransaction> = emptyList(),
    walletStatuses: List<WalletStatus> = emptyList(),
    smartAlerts: SmartAlertsSummary = SmartAlertsSummary(),
    lockedMonthCount: Int = 0,
    userPhotoUrl: String?,
    isBusy: Boolean,
    onAddTransaction: () -> Unit,
    onEditTransaction: (FinancialTransaction) -> Unit,
    onSeeAllTransactions: () -> Unit,
    onOpenSheetsSettings: () -> Unit,
    onQuickSync: () -> Unit,
    onOpenSavingsGoals: () -> Unit = {},
    onOpenRecurringTransactions: () -> Unit = {},
    onExecuteRecurringNow: (RecurringTransaction) -> Unit = {},
    onOpenWallets: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    onSendAlertsToWhatsApp: () -> Unit = {}
) {
    val financeColors = LocalFinanceColors.current
    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val threePrimaryWallets = remember(walletStatuses) {
        FinanceComputations.primaryThreeWallets(walletStatuses)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dashboard_screen"),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Greeting & Sync Status Pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    if (!userPhotoUrl.isNullOrBlank()) {
                        val context = LocalContext.current
                        val avatarRequest = remember(context, userPhotoUrl) {
                            ImageRequest.Builder(context)
                                .data(userPhotoUrl)
                                .size(128)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = avatarRequest,
                            contentDescription = "Foto Profil",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(financeColors.navyHeaderStart, financeColors.navyHeaderEnd)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (profile?.displayName?.firstOrNull() ?: 'D').uppercase(),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = PureWhite
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        val usernameText = profile?.username?.takeIf { it.isNotBlank() }
                        Text(
                            text = if (usernameText != null) {
                                "DanaFlow • @$usernameText"
                            } else {
                                "DanaFlow"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Halo, ${profile?.displayName?.ifBlank { "Pengguna" } ?: "Pengguna"}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val isConnected = profile?.hasAppsScript() == true || profile?.hasSpreadsheetId() == true
                Surface(
                    onClick = { if (isConnected) onQuickSync() else onOpenSheetsSettings() },
                    shape = CircleShape,
                    color = if (isConnected) financeColors.incomeContainer else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (isConnected) financeColors.income.copy(alpha = 0.25f) else financeColors.cardBorder
                    ),
                    modifier = Modifier.testTag("dashboard_sync_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                            contentDescription = "Status Google Sheets",
                            tint = if (isConnected) financeColors.income else financeColors.mutedText,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                isBusy -> "Sinkron..."
                                isConnected && metrics.pendingSyncCount > 0 -> "Antre (${metrics.pendingSyncCount})"
                                isConnected -> "Sheets"
                                else -> "Hubungkan"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isConnected) financeColors.onIncomeContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                        if (isConnected) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = "Sinkronkan",
                                tint = financeColors.income,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }

        // Minimalist Hero Card: Total Saldo Terkini + Kalender Keuangan & Tutup Buku
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
                shadowElevation = 0.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    financeColors.navyHeaderStart,
                                    financeColors.navyHeaderEnd,
                                    Emerald500.copy(alpha = 0.92f)
                                )
                            )
                        )
                        .drawBehind {
                            drawCircle(
                                color = PureWhite.copy(alpha = 0.11f),
                                radius = size.height * 0.48f,
                                center = Offset(size.width * 0.92f, size.height * 0.12f)
                            )
                            drawCircle(
                                color = PureWhite.copy(alpha = 0.07f),
                                radius = size.height * 0.34f,
                                center = Offset(size.width * 0.08f, size.height * 0.94f)
                            )
                        }
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Total Saldo Terkini",
                                style = MaterialTheme.typography.labelLarge,
                                color = PureWhite.copy(alpha = 0.90f)
                            )
                            Surface(
                                shape = CircleShape,
                                color = PureWhite.copy(alpha = 0.18f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                                        contentDescription = "Status",
                                        tint = SunnyYellow,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (metrics.monthNetDifference >= 0) "Surplus" else "Defisit",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = PureWhite,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = Formatters.formatRupiah(metrics.totalBalance),
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("dashboard_total_balance")
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Integrated Minimalist Kalender Keuangan & Tutup Buku Row
                        Surface(
                            onClick = onOpenCalendar,
                            shape = RoundedCornerShape(14.dp),
                            color = PureWhite.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.20f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dashboard_calendar_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = "Kalender Keuangan & Tutup Buku",
                                        tint = PureWhite,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Kalender Keuangan & Tutup Buku",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = PureWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (lockedMonthCount > 0) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = "Terkunci",
                                            tint = SunnyYellow,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "$lockedMonthCount terkunci",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = SunnyYellow,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    } else {
                                        Text(
                                            text = "Buka",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = PureWhite.copy(alpha = 0.92f),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = PureWhite,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Notifikasi Pintar: Saldo Menipis / Dompet Defisit
        if (smartAlerts.isLowBalance || smartAlerts.negativeWallets.isNotEmpty()) {
            item {
                val negativeNames = smartAlerts.negativeWallets.joinToString(", ") { it.wallet.name }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = financeColors.expenseContainer.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, financeColors.expense.copy(alpha = 0.42f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_low_balance_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = "Peringatan Saldo",
                                tint = financeColors.expense,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (smartAlerts.isLowBalance) {
                                        "Saldo Menipis"
                                    } else {
                                        "Dompet Defisit"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = financeColors.onExpenseContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val detailText = buildString {
                                    if (smartAlerts.isLowBalance) {
                                        append("Saldo ${Formatters.formatRupiah(smartAlerts.currentTotalBalance)} ≤ ${Formatters.formatRupiah(smartAlerts.lowBalanceThreshold)}")
                                    }
                                    if (negativeNames.isNotEmpty()) {
                                        if (isNotEmpty()) append(" • ")
                                        append("Defisit: $negativeNames")
                                    }
                                }
                                Text(
                                    text = detailText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = financeColors.onExpenseContainer.copy(alpha = 0.9f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilledTonalButton(
                                onClick = onSendAlertsToWhatsApp,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = PureWhite,
                                    contentColor = financeColors.expense
                                )
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Kirim Notif WA", modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("WA", maxLines = 1, softWrap = false)
                            }
                            FilledTonalButton(
                                onClick = onOpenWallets,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = PureWhite,
                                    contentColor = financeColors.expense
                                )
                            ) {
                                Text("Dompet", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }

        // Multi-Dompet: 3 Sejajar (Rekening Bank, Dompet Tunai, E-Wallet)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Multi-Dompet",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    TextButton(
                        onClick = onOpenWallets,
                        modifier = Modifier.testTag("dashboard_open_wallets_button")
                    ) {
                        val extraText = if (walletStatuses.size > 3) " (${walletStatuses.size})" else ""
                        Text("Kelola$extraText →")
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_multi_wallet_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    threePrimaryWallets.forEach { ws ->
                        val walletColor = CategoryVisuals.parseColor(
                            ws.wallet.colorHex,
                            financeColors.income
                        )
                        Surface(
                            onClick = onOpenWallets,
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, financeColors.cardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_wallet_card_${ws.wallet.walletTypeEnum.name.lowercase()}")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(walletColor.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = CategoryVisuals.iconForKey(ws.wallet.iconKey),
                                        contentDescription = ws.wallet.name,
                                        tint = walletColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = ws.wallet.name,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = ws.wallet.walletTypeEnum.labelId,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = Formatters.formatRupiah(ws.currentBalance),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp
                                    ),
                                    color = if (ws.currentBalance < 0L) financeColors.expense else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pengingat Tagihan Jatuh Tempo Banner
        if (dueReminders.isNotEmpty()) {
            item {
                val first = dueReminders.first()
                val days = Formatters.daysUntil(first.nextDueEpochMillis)
                val dueBadge = when {
                    days < 0 -> "Terlambat ${-days} hari"
                    days == 0 -> "Jatuh tempo hari ini"
                    else -> "H-$days lagi"
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = financeColors.warningContainer.copy(alpha = 0.75f),
                    border = BorderStroke(1.dp, financeColors.warning.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_due_reminder_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = "Pengingat Tagihan",
                                tint = financeColors.warning,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "${first.title} ($dueBadge)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (dueReminders.size > 1) {
                                        "${Formatters.formatRupiah(first.amount)} • +${dueReminders.size - 1} tagihan lain"
                                    } else {
                                        "${Formatters.formatRupiah(first.amount)} • ${first.nextDueFormatted}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = onSendAlertsToWhatsApp) {
                                Text("WA")
                            }
                            FilledTonalButton(
                                onClick = { onExecuteRecurringNow(first) },
                                enabled = !isBusy,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Catat", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }

        // Target Tabungan Card (Terpisah / Full-Width)
        item {
            val totalSaved = remember(savingsGoals) { savingsGoals.sumOf { it.currentAmount } }
            val totalTarget = remember(savingsGoals) { savingsGoals.sumOf { it.targetAmount } }
            val avgProgress = if (totalTarget > 0L) {
                ((totalSaved.toDouble() / totalTarget.toDouble()) * 100.0).toInt().coerceIn(0, 100)
            } else {
                0
            }

            Surface(
                onClick = onOpenSavingsGoals,
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, financeColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_savings_goals_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(financeColors.incomeContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Flag,
                                    contentDescription = "Target Tabungan",
                                    tint = financeColors.income,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Target Tabungan",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (savingsGoals.isEmpty()) {
                                        "Buat target impian, nominal & tenggat waktu"
                                    } else {
                                        "${savingsGoals.size} target • Terkumpul ${Formatters.formatRupiah(totalSaved)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(
                            text = "$avgProgress% →",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = financeColors.income
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { (avgProgress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = financeColors.income,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }

        // Tagihan Card (Terpisah / Full-Width, renamed from Otomatis Berulang)
        item {
            val activeRecurringCount = remember(recurringRules) { recurringRules.count { it.active } }
            Surface(
                onClick = onOpenRecurringTransactions,
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, financeColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_recurring_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                                contentDescription = "Tagihan",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Tagihan",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (activeRecurringCount == 0) {
                                    "Listrik, internet, cicilan, sewa & jadwal rutin"
                                } else {
                                    "$activeRecurringCount tagihan & jadwal aktif"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (dueReminders.isNotEmpty()) {
                            Surface(
                                shape = CircleShape,
                                color = financeColors.warningContainer
                            ) {
                                Text(
                                    text = "${dueReminders.size} tempo",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = financeColors.warning,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = "Kelola →",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Cashflow Pulse Card (Arus Kas & Selisih Bulan Ini)
        item {
            CashflowPulseCard(
                metrics = metrics,
                onAddTransaction = onAddTransaction
            )
        }

        // Recent Transactions Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Transaksi Terbaru",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = onSeeAllTransactions,
                    modifier = Modifier.testTag("see_all_transactions_button")
                ) {
                    Text("Lihat Semua")
                }
            }
        }

        if (metrics.recentTransactions.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Belum Ada Transaksi",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tekan tombol + di bawah untuk mencatat transaksi pertama Anda.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(
                items = metrics.recentTransactions,
                key = { it.id },
                contentType = { "transaction" }
            ) { tx ->
                TransactionCard(
                    transaction = tx,
                    category = categoryMap[tx.categoryId],
                    allocatedUsedAmount = incomeAllocationMap[tx.id] ?: 0L,
                    onClick = { onEditTransaction(tx) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun CashflowPulseCard(
    metrics: DashboardMetrics,
    onAddTransaction: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val totalFlow = (metrics.monthIncome + metrics.monthExpense).coerceAtLeast(1L)
    val targetIncomeFraction = if (metrics.monthIncome + metrics.monthExpense == 0L) {
        0.5f
    } else {
        (metrics.monthIncome.toFloat() / totalFlow.toFloat()).coerceIn(0.05f, 0.95f)
    }
    val animatedIncomeFraction by animateFloatAsState(
        targetValue = targetIncomeFraction,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "cashflow_ratio"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val (healthLabel, healthColor, healthBg) = remember(
        metrics.monthIncome,
        metrics.monthExpense,
        metrics.monthNetDifference,
        financeColors,
        primaryColor,
        primaryContainer
    ) {
        when {
            metrics.monthIncome == 0L && metrics.monthExpense == 0L ->
                Triple("Siap Dicatat", primaryColor, primaryContainer)
            metrics.monthNetDifference > 0L ->
                Triple("Arus Kas Sehat", financeColors.income, financeColors.incomeContainer)
            metrics.monthNetDifference == 0L ->
                Triple("Seimbang", financeColors.warning, financeColors.warningContainer)
            else ->
                Triple("Perlu Hemat", financeColors.expense, financeColors.expenseContainer)
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, financeColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Keuntungan / Selisih Bulan Ini",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = Formatters.formatRupiahSigned(
                            metrics.monthNetDifference,
                            metrics.monthNetDifference >= 0
                        ),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (metrics.monthNetDifference >= 0) financeColors.income else financeColors.expense,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FilledTonalButton(
                    onClick = onAddTransaction,
                    modifier = Modifier.testTag("dashboard_quick_add_button"),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = PureWhite
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Catat Transaksi",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Catat",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = healthBg
                    ) {
                        Text(
                            text = healthLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = healthColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    val rateText = if (metrics.monthIncome > 0L) {
                        "Rasio Hemat: ${metrics.savingsRatePercent}%"
                    } else {
                        "${metrics.monthTransactionCount} transaksi"
                    }
                    Text(
                        text = rateText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                val emptyTrackColor = MaterialTheme.colorScheme.outlineVariant
                val trackBgColor = MaterialTheme.colorScheme.surfaceVariant
                val hasFlow = metrics.monthIncome != 0L || metrics.monthExpense != 0L
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(99.dp))
                ) {
                    drawRoundRect(
                        color = trackBgColor,
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                    )
                    if (!hasFlow) {
                        drawRect(color = emptyTrackColor)
                    } else {
                        val splitX = size.width * animatedIncomeFraction.coerceIn(0.05f, 0.95f)
                        drawRect(
                            color = financeColors.income,
                            topLeft = Offset.Zero,
                            size = Size(splitX, size.height)
                        )
                        drawRect(
                            color = financeColors.expense,
                            topLeft = Offset(splitX, 0f),
                            size = Size((size.width - splitX).coerceAtLeast(0f), size.height)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Today,
                                contentDescription = "Arus Hari Ini",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Hari Ini",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        val todayNet = metrics.todayIncome - metrics.todayExpense
                        Text(
                            text = if (metrics.todayIncome == 0L && metrics.todayExpense == 0L) {
                                "Rp 0"
                            } else {
                                Formatters.formatRupiahSigned(todayNet, todayNet >= 0)
                            },
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = when {
                                metrics.todayIncome == 0L && metrics.todayExpense == 0L -> MaterialTheme.colorScheme.onSurface
                                todayNet >= 0 -> financeColors.income
                                else -> financeColors.expense
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = financeColors.warningContainer.copy(alpha = 0.55f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = "Pos Terbesar",
                                tint = financeColors.warning,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = metrics.topExpenseCategoryName ?: "Aktivitas",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (metrics.topExpenseCategoryName != null) {
                                Formatters.formatRupiah(metrics.topExpenseCategoryAmount)
                            } else {
                                "${metrics.monthTransactionCount} catatan"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
