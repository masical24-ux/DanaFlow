package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.ui.theme.Emerald500
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.PureWhite
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun FloatingAiBubbleOverlay(
    onOpenAiTab: (Int) -> Unit,
    onShareStatusToWhatsApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val density = LocalDensity.current

    var expanded by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val bubbleSize = 56.dp
        val bubblePx = with(density) { bubbleSize.toPx() }
        val marginPx = with(density) { 16.dp.toPx() }
        val topMarginPx = with(density) { 72.dp.toPx() }
        val bottomMarginPx = with(density) { 104.dp.toPx() }

        val minX = marginPx
        val maxX = (maxWidthPx - bubblePx - marginPx).coerceAtLeast(minX)
        val minY = topMarginPx.coerceAtMost((maxHeightPx - bubblePx - marginPx).coerceAtLeast(0f))
        val maxY = (maxHeightPx - bubblePx - bottomMarginPx).coerceAtLeast(minY)

        var initialized by rememberSaveable { mutableStateOf(false) }
        var offsetX by rememberSaveable { mutableFloatStateOf(maxX) }
        var offsetY by rememberSaveable { mutableFloatStateOf(maxY) }

        LaunchedEffect(maxX, maxY) {
            if (!initialized) {
                offsetX = maxX
                offsetY = maxY
                initialized = true
            } else {
                offsetX = offsetX.coerceIn(minX, maxX)
                offsetY = offsetY.coerceIn(minY, maxY)
            }
        }

        if (expanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.14f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { expanded = false }
            )
        }

        val menuWidth = 228.dp
        val menuWidthPx = with(density) { menuWidth.toPx() }
        val approxMenuHeightPx = with(density) { 236.dp.toPx() }
        val gapPx = with(density) { 10.dp.toPx() }

        val showMenuAbove = if (expanded) offsetY > maxHeightPx * 0.48f else true
        val showMenuToLeft = if (expanded) offsetX > maxWidthPx * 0.45f else true

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(150)) + scaleIn(
                animationSpec = tween(150),
                transformOrigin = TransformOrigin(
                    if (showMenuToLeft) 0.9f else 0.1f,
                    if (showMenuAbove) 0.95f else 0.05f
                )
            ),
            exit = fadeOut(tween(120)) + scaleOut(
                animationSpec = tween(120),
                transformOrigin = TransformOrigin(
                    if (showMenuToLeft) 0.9f else 0.1f,
                    if (showMenuAbove) 0.95f else 0.05f
                )
            ),
            modifier = Modifier.offset {
                val curX = offsetX
                val curY = offsetY
                val toLeft = curX > maxWidthPx * 0.45f
                val above = curY > maxHeightPx * 0.48f
                val mx = if (toLeft) {
                    (curX + bubblePx - menuWidthPx).coerceIn(marginPx, (maxWidthPx - menuWidthPx - marginPx).coerceAtLeast(marginPx))
                } else {
                    curX.coerceIn(marginPx, (maxWidthPx - menuWidthPx - marginPx).coerceAtLeast(marginPx))
                }
                val my = if (above) {
                    (curY - approxMenuHeightPx - gapPx).coerceAtLeast(marginPx)
                } else {
                    (curY + bubblePx + gapPx).coerceAtMost((maxHeightPx - approxMenuHeightPx - marginPx).coerceAtLeast(marginPx))
                }
                IntOffset(mx.roundToInt(), my.roundToInt())
            }
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .widthIn(min = menuWidth, max = menuWidth)
                    .testTag("floating_ai_menu")
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = DanaFlowIcons.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "DanaFlow AI",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Surface(
                            onClick = { expanded = false },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Tutup Menu AI",
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    FloatingAiMenuItem(
                        icon = DanaFlowIcons.AutoAwesome,
                        label = "Tanya AI Keuangan",
                        accent = MaterialTheme.colorScheme.primary,
                        testTag = "floating_ai_menu_chat",
                        onClick = {
                            expanded = false
                            onOpenAiTab(0)
                        }
                    )
                    FloatingAiMenuItem(
                        icon = DanaFlowIcons.Chat,
                        label = "Bot WA & Suara",
                        accent = financeColors.income,
                        testTag = "floating_ai_menu_wa",
                        onClick = {
                            expanded = false
                            onOpenAiTab(1)
                        }
                    )
                    FloatingAiMenuItem(
                        icon = DanaFlowIcons.DocumentScanner,
                        label = "Scan Foto Nota",
                        accent = Color(0xFF7C3AED),
                        testTag = "floating_ai_menu_scan",
                        onClick = {
                            expanded = false
                            onOpenAiTab(2)
                        }
                    )
                    FloatingAiMenuItem(
                        icon = Icons.Rounded.Share,
                        label = "Kirim Info ke WA",
                        accent = Emerald500,
                        testTag = "floating_ai_menu_share_wa",
                        onClick = {
                            expanded = false
                            onShareStatusToWhatsApp()
                        }
                    )
                }
            }
        }

        // Draggable & Tappable Circular AI Button (unified pointerInput avoids Surface click conflict)
        Surface(
            shape = CircleShape,
            shadowElevation = 3.dp,
            border = BorderStroke(2.dp, PureWhite.copy(alpha = 0.92f)),
            color = Color.Transparent,
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .size(bubbleSize)
                .testTag("floating_ai_bubble")
                .semantics {
                    role = Role.Button
                    contentDescription = "Asisten AI DanaFlow (Geser atau Ketuk)"
                    onClick {
                        expanded = !expanded
                        true
                    }
                }
                .pointerInput(minX, maxX, minY, maxY) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        var isDragging = false
                        var dragAccumX = 0f
                        var dragAccumY = 0f

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (!isDragging) {
                                    expanded = !expanded
                                }
                                break
                            }
                            val delta = change.positionChange()
                            dragAccumX += delta.x
                            dragAccumY += delta.y
                            if (!isDragging && hypot(dragAccumX.toDouble(), dragAccumY.toDouble()) > touchSlop) {
                                isDragging = true
                                if (expanded) expanded = false
                            }
                            if (isDragging) {
                                change.consume()
                                offsetX = (offsetX + delta.x).coerceIn(minX, maxX)
                                offsetY = (offsetY + delta.y).coerceIn(minY, maxY)
                            }
                        }
                    }
                }
        ) {
            val bubbleGradient = remember(financeColors.navyHeaderStart, financeColors.navyHeaderEnd) {
                Brush.linearGradient(
                    listOf(
                        financeColors.navyHeaderStart,
                        financeColors.navyHeaderEnd,
                        Emerald500
                    )
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(bubbleGradient),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Rounded.Close else DanaFlowIcons.SmartToy,
                    contentDescription = "Asisten AI DanaFlow",
                    tint = PureWhite,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
private fun FloatingAiMenuItem(
    icon: ImageVector,
    label: String,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
