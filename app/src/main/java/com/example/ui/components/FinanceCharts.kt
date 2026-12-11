package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.MonthlyCashflowPoint
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.util.Formatters
import java.util.Locale

@Composable
fun IncomeExpenseBarChart(
    points: List<MonthlyCashflowPoint>,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    var selectedIdx by remember(points) { mutableIntStateOf(points.lastIndex.coerceAtLeast(0)) }

    Column(modifier = modifier.fillMaxWidth()) {
        // Legend on its own dedicated line so it never collides with detail numbers
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = financeColors.income, label = "Pemasukan")
            LegendDot(color = financeColors.expense, label = "Pengeluaran")
        }

        if (points.isNotEmpty() && selectedIdx in points.indices) {
            val sel = points[selectedIdx]
            val selNet = sel.income - sel.expense
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = sel.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (selNet >= 0) financeColors.incomeContainer else financeColors.expenseContainer
                        ) {
                            Text(
                                text = if (selNet >= 0) "Surplus" else "Defisit",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selNet >= 0) financeColors.onIncomeContainer else financeColors.onExpenseContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "+${compactRupiah(sel.income)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = financeColors.income,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "-${compactRupiah(sel.expense)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = financeColors.expense,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (points.isEmpty() || points.all { it.income == 0L && it.expense == 0L }) {
            EmptyChartPlaceholder("Belum ada data pemasukan & pengeluaran")
            return
        }

        val maxVal = remember(points) {
            points.maxOfOrNull { maxOf(it.income, it.expense) }?.coerceAtLeast(1L) ?: 1L
        }
        val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f)) }
        var revealStarted by remember(points) { mutableStateOf(false) }
        LaunchedEffect(points) { revealStarted = true }
        val barProgress by animateFloatAsState(
            targetValue = if (revealStarted) 1f else 0f,
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            label = "bar_reveal"
        )

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        if (points.isNotEmpty()) {
                            val groupW = size.width.toFloat() / points.size
                            val idx = (offset.x / groupW).toInt().coerceIn(0, points.lastIndex)
                            selectedIdx = idx
                        }
                    }
                }
        ) {
            val chartHeight = size.height - 8.dp.toPx()
            val groupWidth = size.width / points.size
            val barWidth = (groupWidth * 0.25f).coerceIn(8.dp.toPx(), 16.dp.toPx())
            val barGap = 4.dp.toPx()
            val barCorner = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            val highlightCorner = CornerRadius(10.dp.toPx())

            for (step in 0..3) {
                val y = chartHeight - (chartHeight / 3f) * step
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )
            }

            points.forEachIndexed { index, pt ->
                val centerX = groupWidth * index + groupWidth / 2f
                if (index == selectedIdx) {
                    drawRoundRect(
                        color = gridColor.copy(alpha = 0.28f),
                        topLeft = Offset(groupWidth * index + 4.dp.toPx(), 0f),
                        size = Size(groupWidth - 8.dp.toPx(), chartHeight),
                        cornerRadius = highlightCorner
                    )
                }

                val incomeRatio = (pt.income.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f) * barProgress
                val expenseRatio = (pt.expense.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f) * barProgress
                val incomeH = (incomeRatio * (chartHeight - 8.dp.toPx())).coerceAtLeast(if (pt.income > 0) 4.dp.toPx() else 0f)
                val expenseH = (expenseRatio * (chartHeight - 8.dp.toPx())).coerceAtLeast(if (pt.expense > 0) 4.dp.toPx() else 0f)

                if (incomeH > 0f) {
                    val topY = chartHeight - incomeH
                    drawRoundRect(
                        color = financeColors.income,
                        topLeft = Offset(centerX - barWidth - barGap / 2f, topY),
                        size = Size(barWidth, incomeH),
                        cornerRadius = barCorner
                    )
                }
                if (expenseH > 0f) {
                    val topY = chartHeight - expenseH
                    drawRoundRect(
                        color = financeColors.expense,
                        topLeft = Offset(centerX + barGap / 2f, topY),
                        size = Size(barWidth, expenseH),
                        cornerRadius = barCorner
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEachIndexed { index, pt ->
                Text(
                    text = pt.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (index == selectedIdx) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (index == selectedIdx) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun BalanceTrendLineChart(
    points: List<MonthlyCashflowPoint>,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val surfaceColor = MaterialTheme.colorScheme.surface
    var selectedIdx by remember(points) { mutableIntStateOf(points.lastIndex.coerceAtLeast(0)) }

    Column(modifier = modifier.fillMaxWidth()) {
        if (points.isEmpty()) {
            EmptyChartPlaceholder("Belum ada riwayat saldo untuk digambarkan")
            return
        }

        if (selectedIdx in points.indices) {
            val sel = points[selectedIdx]
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Saldo (${sel.label})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatRupiah(sel.cumulativeBalance),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (sel.cumulativeBalance >= 0) financeColors.income else financeColors.expense,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        val minBal = remember(points) { points.minOfOrNull { it.cumulativeBalance } ?: 0L }
        val maxBal = remember(points) { points.maxOfOrNull { it.cumulativeBalance } ?: 0L }
        val span = (maxBal - minBal).coerceAtLeast(1L)
        val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f)) }
        val linePath = remember { Path() }
        val fillPath = remember { Path() }
        val areaBrush = remember(financeColors.income) {
            Brush.verticalGradient(
                colors = listOf(
                    financeColors.income.copy(alpha = 0.24f),
                    financeColors.income.copy(alpha = 0.02f)
                )
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        if (points.size > 1) {
                            val stepW = size.width.toFloat() / (points.size - 1)
                            val idx = ((offset.x + stepW / 2f) / stepW).toInt().coerceIn(0, points.lastIndex)
                            selectedIdx = idx
                        }
                    }
                }
        ) {
            val padTop = 12.dp.toPx()
            val padBottom = 12.dp.toPx()
            val padHorizontal = 14.dp.toPx()
            val usableW = (size.width - padHorizontal * 2).coerceAtLeast(1f)
            val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)

            for (step in 0..2) {
                val y = padTop + (usableH / 2f) * step
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )
            }

            if (points.size >= 2) {
                linePath.reset()
                fillPath.reset()
                var prevX = padHorizontal
                var prevY = padTop + usableH * (1f - ((points.first().cumulativeBalance - minBal).toFloat() / span.toFloat()))
                val firstX = prevX
                linePath.moveTo(prevX, prevY)

                for (i in 1 until points.size) {
                    val currX = padHorizontal + (usableW * i / (points.size - 1))
                    val normY = (points[i].cumulativeBalance - minBal).toFloat() / span.toFloat()
                    val currY = padTop + usableH * (1f - normY)
                    val cx = (prevX + currX) / 2f
                    linePath.cubicTo(cx, prevY, cx, currY, currX, currY)
                    prevX = currX
                    prevY = currY
                }

                fillPath.addPath(linePath)
                fillPath.lineTo(prevX, size.height)
                fillPath.lineTo(firstX, size.height)
                fillPath.close()

                drawPath(path = fillPath, brush = areaBrush)
                drawPath(
                    path = linePath,
                    color = financeColors.income,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            val outerRadiusSelected = 6.dp.toPx()
            val outerRadiusNormal = 4.dp.toPx()
            val innerRadiusSelected = 3.dp.toPx()
            val innerRadiusNormal = 2.dp.toPx()
            for (idx in points.indices) {
                val x = if (points.size == 1) size.width / 2f else padHorizontal + (usableW * idx / (points.size - 1))
                val normY = (points[idx].cumulativeBalance - minBal).toFloat() / span.toFloat()
                val y = padTop + usableH * (1f - normY)
                val center = Offset(x, y)
                val isSelected = idx == selectedIdx
                drawCircle(
                    color = if (isSelected) primaryColor else financeColors.income,
                    radius = if (isSelected) outerRadiusSelected else outerRadiusNormal,
                    center = center
                )
                drawCircle(
                    color = surfaceColor,
                    radius = if (isSelected) innerRadiusSelected else innerRadiusNormal,
                    center = center
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEachIndexed { index, pt ->
                Text(
                    text = pt.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (index == selectedIdx) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (index == selectedIdx) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun IncomeExpenseComparisonBar(
    income: Long,
    expense: Long,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val hasActivity = (income + expense) > 0L
    val total = (income + expense).coerceAtLeast(1L)
    val incomeFraction = if (hasActivity) (income.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    val animatedFraction by animateFloatAsState(
        targetValue = incomeFraction.coerceIn(0.02f, 0.98f),
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "comparison_bar_ratio"
    )
    val incomePct = if (hasActivity) (incomeFraction * 100).toInt() else 0
    val expensePct = if (hasActivity) (100 - incomePct) else 0

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Pemasukan ($incomePct%)",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = financeColors.income
            )
            Text(
                text = "Pengeluaran ($expensePct%)",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = financeColors.expense
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            if (!hasActivity) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(12.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
            } else {
                if (income > 0L) {
                    Box(
                        modifier = Modifier
                            .weight(animatedFraction)
                            .height(12.dp)
                            .background(financeColors.income)
                    )
                }
                if (expense > 0L) {
                    Box(
                        modifier = Modifier
                            .weight((1f - animatedFraction).coerceAtLeast(0.02f))
                            .height(12.dp)
                            .background(financeColors.expense)
                    )
                }
            }
        }
    }
}

@Composable
fun IncomeExpenseNetComparisonChart(
    income: Long,
    expense: Long,
    netDifference: Long,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val netColor = if (netDifference >= 0L) MaterialTheme.colorScheme.primary else financeColors.warning
    val absMax = remember(income, expense, netDifference) {
        maxOf(income, expense, kotlin.math.abs(netDifference), 1L)
    }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f)) }
    var started by remember(income, expense, netDifference) { mutableStateOf(false) }
    LaunchedEffect(income, expense, netDifference) { started = true }
    val animProgress by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "net_comparison_anim"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ComparisonValuePill(
                label = "Pemasukan",
                value = Formatters.formatRupiah(income),
                color = financeColors.income,
                modifier = Modifier.weight(1f)
            )
            ComparisonValuePill(
                label = "Pengeluaran",
                value = Formatters.formatRupiah(expense),
                color = financeColors.expense,
                modifier = Modifier.weight(1f)
            )
            ComparisonValuePill(
                label = if (netDifference >= 0) "Selisih (+)" else "Selisih (-)",
                value = Formatters.formatRupiahSigned(netDifference, netDifference >= 0),
                color = netColor,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (income == 0L && expense == 0L) {
            EmptyChartPlaceholder("Belum ada transaksi bulan ini untuk dibandingkan")
            return
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp)
        ) {
            val chartH = size.height - 6.dp.toPx()
            val slotW = size.width / 3f
            val barW = (slotW * 0.42f).coerceIn(24.dp.toPx(), 46.dp.toPx())
            val corner = CornerRadius(10.dp.toPx(), 10.dp.toPx())

            for (step in 0..3) {
                val y = chartH - (chartH / 3f) * step
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )
            }

            val bars = listOf(
                Pair(income.toFloat(), financeColors.income),
                Pair(expense.toFloat(), financeColors.expense),
                Pair(kotlin.math.abs(netDifference).toFloat(), netColor)
            )

            bars.forEachIndexed { idx, (rawVal, barColor) ->
                val ratio = (rawVal / absMax.toFloat()).coerceIn(0f, 1f) * animProgress
                val barH = (ratio * (chartH - 8.dp.toPx())).coerceAtLeast(if (rawVal > 0f) 6.dp.toPx() else 0f)
                val left = slotW * idx + (slotW - barW) / 2f
                if (barH > 0f) {
                    drawRoundRect(
                        color = barColor.copy(alpha = 0.14f),
                        topLeft = Offset(left - 4.dp.toPx(), 4.dp.toPx()),
                        size = Size(barW + 8.dp.toPx(), chartH - 4.dp.toPx()),
                        cornerRadius = corner
                    )
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(left, chartH - barH),
                        size = Size(barW, barH),
                        cornerRadius = corner
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("Pemasukan", "Pengeluaran", "Selisih").forEach { lbl ->
                Text(
                    text = lbl,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ComparisonValuePill(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.09f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(color)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun AnalyticsMultiBarChart(
    bars: List<com.example.export.ReportBarPoint>,
    periodLabel: String,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val primaryBarColor = MaterialTheme.colorScheme.onSurface
    val selectedBarColor = MaterialTheme.colorScheme.primary
    val mutedIncomeBarColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
    var selectedIdx by remember(bars) { mutableIntStateOf(bars.lastIndex.coerceAtLeast(0)) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = periodLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LegendDot(color = mutedIncomeBarColor.copy(alpha = 0.65f), label = "Masuk")
                LegendDot(color = primaryBarColor, label = "Keluar")
            }
        }

        if (bars.isNotEmpty() && selectedIdx in bars.indices) {
            val sel = bars[selectedIdx]
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = sel.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "+${compactRupiah(sel.income)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = financeColors.income
                        )
                        Text(
                            text = "-${compactRupiah(sel.expense)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = financeColors.expense
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (bars.isEmpty() || bars.all { it.income == 0L && it.expense == 0L }) {
            EmptyChartPlaceholder("Belum ada aktivitas transaksi pada periode ini")
            return
        }

        val maxVal = remember(bars) {
            bars.maxOfOrNull { maxOf(it.income, it.expense) }?.coerceAtLeast(1L) ?: 1L
        }
        val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f)) }
        var revealStarted by remember(bars) { mutableStateOf(false) }
        LaunchedEffect(bars) { revealStarted = true }
        val animProgress by animateFloatAsState(
            targetValue = if (revealStarted) 1f else 0f,
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            label = "analytics_multi_bar"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .pointerInput(bars) {
                            detectTapGestures { offset ->
                                if (bars.isNotEmpty()) {
                                    val slot = size.width.toFloat() / bars.size
                                    selectedIdx = (offset.x / slot).toInt().coerceIn(0, bars.lastIndex)
                                }
                            }
                        }
                ) {
                    val h = size.height - 4.dp.toPx()
                    val slotW = size.width / bars.size
                    val barW = (slotW * 0.44f).coerceIn(6.dp.toPx(), 16.dp.toPx())
                    val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())

                    for (step in 0..4) {
                        val y = h - (h / 4f) * step
                        drawLine(
                            color = gridColor.copy(alpha = 0.65f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashEffect
                        )
                    }

                    bars.forEachIndexed { idx, pt ->
                        val centerX = slotW * idx + slotW / 2f
                        val incRatio = (pt.income.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f) * animProgress
                        val expRatio = (pt.expense.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f) * animProgress
                        val incH = (incRatio * (h - 4.dp.toPx())).coerceAtLeast(if (pt.income > 0) 4.dp.toPx() else 0f)
                        val expH = (expRatio * (h - 4.dp.toPx())).coerceAtLeast(if (pt.expense > 0) 4.dp.toPx() else 0f)

                        if (incH > 0f) {
                            drawRoundRect(
                                color = mutedIncomeBarColor,
                                topLeft = Offset(centerX - barW * 0.72f, h - incH),
                                size = Size(barW, incH),
                                cornerRadius = corner
                            )
                        }
                        if (expH > 0f) {
                            drawRoundRect(
                                color = if (idx == selectedIdx) selectedBarColor else primaryBarColor,
                                topLeft = Offset(centerX - barW * 0.28f, h - expH),
                                size = Size(barW, expH),
                                cornerRadius = corner
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    val skipStep = if (bars.size > 7) 2 else 1
                    bars.forEachIndexed { idx, pt ->
                        val show = idx % skipStep == 0 || idx == selectedIdx
                        Text(
                            text = if (show) pt.label else "",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (idx == selectedIdx) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (idx == selectedIdx) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Right-side Y-axis scale matching reference screenshot
            Column(
                modifier = Modifier.height(150.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                for (step in 4 downTo 0) {
                    val v = (maxVal * step) / 4L
                    Text(
                        text = compactRupiah(v),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

private val DONUT_ANALYTICS_PALETTE = listOf(
    androidx.compose.ui.graphics.Color(0xFF6366F1), // Indigo
    androidx.compose.ui.graphics.Color(0xFFA78BFA), // Soft Violet
    androidx.compose.ui.graphics.Color(0xFFFB7185), // Coral Rose
    androidx.compose.ui.graphics.Color(0xFF3B0764), // Deep Plum
    androidx.compose.ui.graphics.Color(0xFF0EA5E9), // Sky Cyan
    androidx.compose.ui.graphics.Color(0xFF10B981)  // Mint Emerald
)

@Composable
fun AnalyticsDonutChart(
    breakdown: List<com.example.export.CategoryBreakdown>,
    totalAmount: Long,
    modifier: Modifier = Modifier
) {
    val palette = DONUT_ANALYTICS_PALETTE
    val slices = remember(breakdown) {
        if (breakdown.size <= 6) {
            breakdown
        } else {
            val top5 = breakdown.take(5)
            val rest = breakdown.drop(5)
            val restSum = rest.sumOf { it.totalAmount }
            val restPct = rest.sumOf { it.percentage.toDouble() }.toFloat()
            val restCount = rest.sumOf { it.count }
            top5 + com.example.export.CategoryBreakdown(
                categoryName = "Lainnya",
                type = breakdown.first().type,
                totalAmount = restSum,
                count = restCount,
                percentage = restPct
            )
        }
    }

    var started by remember(slices) { mutableStateOf(false) }
    LaunchedEffect(slices) { started = true }
    val sweepProgress by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "donut_reveal"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (slices.isEmpty() || totalAmount <= 0L) {
            EmptyChartPlaceholder("Belum ada rincian kategori pada periode ini")
            return
        }

        Box(
            modifier = Modifier.size(188.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(176.dp)) {
                val strokeW = 24.dp.toPx()
                val gapDegrees = if (slices.size > 1) 8f else 0f
                val totalGap = gapDegrees * slices.size
                val availableDegrees = (360f - totalGap).coerceAtLeast(60f)
                var currentStartAngle = -90f

                slices.forEachIndexed { idx, item ->
                    val segColor = if (item.colorHex.isNotBlank()) {
                        CategoryVisuals.parseColor(item.colorHex, palette[idx % palette.size])
                    } else {
                        palette[idx % palette.size]
                    }
                    val sweep = (item.percentage.coerceIn(0f, 1f) * availableDegrees * sweepProgress)
                        .coerceAtLeast(4f)
                    drawArc(
                        color = segColor,
                        startAngle = currentStartAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    currentStartAngle += sweep + gapDegrees
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Total",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = Formatters.formatRupiah(totalAmount),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 2-column legend matching reference image
        val rows = slices.chunked(2)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            rows.forEachIndexed { rowIdx, pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    pair.forEachIndexed { colIdx, item ->
                        val flatIdx = rowIdx * 2 + colIdx
                        val segColor = if (item.colorHex.isNotBlank()) {
                            CategoryVisuals.parseColor(item.colorHex, palette[flatIdx % palette.size])
                        } else {
                            palette[flatIdx % palette.size]
                        }
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(segColor)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = item.categoryName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${(item.percentage * 100f).toInt()}%",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
fun SegmentedTickProgressBar(
    fraction: Float,
    activeColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    tickCount: Int = 34
) {
    val trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)
    val filledTicks = (fraction.coerceIn(0f, 1f) * tickCount).toInt().coerceIn(0, tickCount)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
    ) {
        val step = size.width / tickCount
        val tickW = (step * 0.56f).coerceAtLeast(2.dp.toPx())
        val radius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        for (i in 0 until tickCount) {
            val left = i * step
            val color = if (i < filledTicks) activeColor else trackColor
            drawRoundRect(
                color = color,
                topLeft = Offset(left, 0f),
                size = Size(tickW, size.height),
                cornerRadius = radius
            )
        }
    }
}

@Composable
fun MiniBarSparkline(
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(width = 34.dp, height = 22.dp)) {
        val heights = floatArrayOf(0.45f, 0.72f, 0.55f, 0.92f, 0.65f, 0.48f)
        val step = size.width / heights.size
        val barW = (step * 0.55f).coerceAtLeast(2.dp.toPx())
        heights.forEachIndexed { i, h ->
            val bh = size.height * h
            drawRoundRect(
                color = color.copy(alpha = if (i == 3) 1f else 0.55f),
                topLeft = Offset(i * step, size.height - bh),
                size = Size(barW, bh),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
        }
    }
}

@Composable
fun MiniDotGridSparkline(
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(width = 34.dp, height = 22.dp)) {
        val cols = 6
        val rows = 3
        val stepX = size.width / cols
        val stepY = size.height / rows
        val r = 1.8.dp.toPx()
        for (c in 0 until cols) {
            for (row in 0 until rows) {
                val active = (c + row) % 2 == 0 || c == 2 || c == 4
                drawCircle(
                    color = if (active) color else color.copy(alpha = 0.25f),
                    radius = r,
                    center = Offset(c * stepX + r, row * stepY + r)
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EmptyChartPlaceholder(message: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(16.dp)) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

private val idLocaleCache: Locale = Locale.forLanguageTag("id-ID")

private fun compactRupiah(value: Long): String {
    val abs = kotlin.math.abs(value)
    return when {
        abs >= 1_000_000_000L -> String.format(idLocaleCache, "%.1fM", value / 1_000_000_000.0)
        abs >= 1_000_000L -> String.format(idLocaleCache, "%.1fjt", value / 1_000_000.0)
        abs >= 1_000L -> "${value / 1_000L}rb"
        else -> "Rp$value"
    }
}
