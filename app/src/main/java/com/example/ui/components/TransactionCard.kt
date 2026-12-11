package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.FinancialTransaction
import com.example.data.model.SyncStatus
import com.example.data.model.TransactionCategory
import com.example.data.model.TransactionType
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.util.Formatters

@Composable
fun TransactionCard(
    transaction: FinancialTransaction,
    category: TransactionCategory?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    allocatedUsedAmount: Long = 0L
) {
    val financeColors = LocalFinanceColors.current
    val isIncome = transaction.transactionType == TransactionType.INCOME
    val accentColor = if (isIncome) financeColors.income else financeColors.expense
    val categoryHex = category?.colorHex
    val categoryIconKey = category?.iconKey
    val categoryTint = remember(categoryHex, accentColor) {
        categoryHex?.let { CategoryVisuals.parseColor(it, accentColor) } ?: accentColor
    }
    val badgeBg = remember(categoryTint) { categoryTint.copy(alpha = 0.14f) }
    val icon = remember(categoryIconKey, isIncome) {
        CategoryVisuals.iconForKey(categoryIconKey ?: if (isIncome) "payments" else "shopping_bag")
    }
    val formattedAmount = remember(transaction.amount, isIncome) {
        Formatters.formatRupiahSigned(transaction.amount, isIncome)
    }
    val remainingIncomeFund = remember(transaction.amount, allocatedUsedAmount, isIncome) {
        if (isIncome) (transaction.amount - allocatedUsedAmount).coerceAtLeast(0L) else 0L
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("transaction_item_${transaction.id}"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.85f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = transaction.categoryName,
                    tint = categoryTint,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp)
            ) {
                Text(
                    text = transaction.description,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = transaction.categoryName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = transaction.paymentMethod,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isIncome && allocatedUsedAmount > 0L) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Sisa dana: ${Formatters.formatRupiah(remainingIncomeFund)} • Terpakai ${Formatters.formatRupiah(allocatedUsedAmount)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = if (remainingIncomeFund > 0L) financeColors.income else financeColors.warning,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (!isIncome && !transaction.sourceIncomeLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Dari dana: ${transaction.sourceIncomeLabel}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(5.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = transaction.dateFormatted,
                        style = MaterialTheme.typography.labelSmall,
                        color = financeColors.mutedText,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (!transaction.walletName.isNullOrBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        ) {
                            Text(
                                text = transaction.walletName,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    SyncStatusChip(status = transaction.syncState)
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formattedAmount,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = accentColor,
                    maxLines = 1,
                    softWrap = false
                )
                if (isIncome && allocatedUsedAmount > 0L) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Sisa ${Formatters.formatRupiah(remainingIncomeFund)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = financeColors.mutedText,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
fun SyncStatusChip(status: SyncStatus) {
    val financeColors = LocalFinanceColors.current
    val (icon, tint, label) = when (status) {
        SyncStatus.SYNCED -> Triple(Icons.Rounded.CloudDone, financeColors.income, "Sheets")
        SyncStatus.PENDING -> Triple(Icons.Rounded.CloudQueue, financeColors.warning, "Antre")
        SyncStatus.LOCAL_ONLY -> Triple(Icons.Rounded.CloudOff, financeColors.mutedText, "Cloud")
        SyncStatus.ERROR -> Triple(Icons.Rounded.ErrorOutline, financeColors.expense, "Retry")
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.12f))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = status.labelId,
            tint = tint,
            modifier = Modifier.size(11.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            softWrap = false
        )
    }
}
