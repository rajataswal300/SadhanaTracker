package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.sectionCardBorder
import com.example.ui.theme.sectionCardColors
import com.example.ui.theme.sectionCardElevation
import com.example.ui.viewmodel.DayReportItem
import com.example.ui.viewmodel.TrendDirection
import com.example.ui.viewmodel.TrendSummary
import kotlin.math.roundToInt

data class ChartPlotMetrics(
    val topInsetPx: Float,
    val bottomInsetPx: Float,
    val plotHeightPx: Float
) {
    fun yForFractionFromBottom(fraction: Float): Float {
        val clamped = fraction.coerceIn(0f, 1f)
        return topInsetPx + plotHeightPx - (clamped * plotHeightPx)
    }

    fun yForFractionFromTop(fraction: Float): Float {
        val clamped = fraction.coerceIn(0f, 1f)
        return topInsetPx + (clamped * plotHeightPx)
    }
}

data class PointLabelCandidate(
    val index: Int,
    val centerX: Float,
    val anchorY: Float,
    val text: String,
    val isSelected: Boolean,
    val textColor: Color
)

@Composable
fun AnalyticsChartCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    trend: TrendSummary? = null,
    upIsPositive: Boolean = true,
    initialExpanded: Boolean = false,
    testTag: String? = null,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(initialExpanded) }
    LaunchedEffect(expanded) {
        onExpandedChange?.invoke(expanded)
    }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "chart_chevron_rotation"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (testTag != null) it.testTag(testTag) else it },
        shape = RoundedCornerShape(20.dp),
        border = sectionCardBorder(),
        colors = sectionCardColors(),
        elevation = sectionCardElevation()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .let { if (testTag != null) it.testTag("${testTag}_toggle") else it }
                    .clickable(
                        onClickLabel = if (expanded) "Collapse $title" else "Expand $title"
                    ) {
                        expanded = !expanded
                    }
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(accentColor.copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (trend != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            TrendDirectionBadge(
                                trend = trend,
                                upIsPositive = upIsPositive
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(chevronRotation)
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(animationSpec = tween(durationMillis = 240)) +
                    fadeIn(animationSpec = tween(durationMillis = 200)),
                exit = shrinkVertically(animationSpec = tween(durationMillis = 200)) +
                    fadeOut(animationSpec = tween(durationMillis = 150))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, bottom = 18.dp)
                ) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    content()
                }
            }
        }
    }
}

@Composable
fun TrendDirectionBadge(
    trend: TrendSummary,
    upIsPositive: Boolean = true,
    modifier: Modifier = Modifier
) {
    val positiveGreen = Color(0xFF2E7D32)
    val cautionAmber = Color(0xFFD84315)
    val neutralSlate = MaterialTheme.colorScheme.onSurfaceVariant

    val (badgeColor, trendIcon) = when (trend.direction) {
        TrendDirection.INCREASING -> {
            val c = if (upIsPositive) positiveGreen else cautionAmber
            c to Icons.AutoMirrored.Filled.TrendingUp
        }
        TrendDirection.DECREASING -> {
            val c = if (upIsPositive) cautionAmber else positiveGreen
            c to Icons.AutoMirrored.Filled.TrendingDown
        }
        TrendDirection.STEADY -> {
            neutralSlate to Icons.AutoMirrored.Filled.TrendingFlat
        }
    }

    Surface(
        modifier = modifier,
        color = badgeColor.copy(alpha = 0.12f),
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = trendIcon,
                contentDescription = trend.badgeLabel,
                tint = badgeColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = trend.badgeLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = badgeColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SelectedDayInspectionBanner(
    text: String,
    accentColor: Color,
    isSelected: Boolean,
    actionLabel: String? = null,
    actionTestTag: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = if (isSelected) {
            accentColor.copy(alpha = 0.11f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        shape = RoundedCornerShape(10.dp)
    ) {
        if (actionLabel != null && onActionClick != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 7.dp)
                )
                TextButton(
                    onClick = onActionClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .let { mod ->
                            if (actionTestTag != null) mod.testTag(actionTestTag) else mod
                        }
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor
                    )
                }
            }
        } else {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
fun ChartLegendRow(
    items: List<Pair<String, Color>>
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (label, color) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .background(color, CircleShape)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Places each Y-axis tick label centered vertically at the exact pixel coordinate of its horizontal gridline.
 */
@Composable
fun AlignedYAxisColumn(
    labelsTopToBottom: List<String>,
    chartHeight: Dp,
    topInset: Dp,
    bottomInset: Dp,
    axisWidth: Dp = 44.dp
) {
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)

    Layout(
        modifier = Modifier
            .width(axisWidth)
            .height(chartHeight),
        content = {
            labelsTopToBottom.forEach { label ->
                Text(
                    text = label,
                    style = labelStyle,
                    color = labelColor,
                    maxLines = 1
                )
            }
        }
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val topPx = topInset.toPx()
        val bottomPx = bottomInset.toPx()
        val plotH = (h - topPx - bottomPx).coerceAtLeast(1f)
        val endGapPx = 6.dp.roundToPx()
        val count = placeables.size

        layout(w, h) {
            placeables.forEachIndexed { idx, placeable ->
                val frac = if (count <= 1) 0f else idx.toFloat() / (count - 1).toFloat()
                val tickCenterY = topPx + frac * plotH
                val topY = (tickCenterY - placeable.height / 2f)
                    .roundToInt()
                    .coerceIn(0, (h - placeable.height).coerceAtLeast(0))
                val x = (w - placeable.width - endGapPx).coerceAtLeast(0)
                placeable.placeRelative(x, topY)
            }
        }
    }
}

fun DrawScope.drawHorizontalGridLines(
    stepCount: Int,
    plotMetrics: ChartPlotMetrics,
    gridColor: Color
) {
    val count = stepCount.coerceAtLeast(2)
    for (i in 0 until count) {
        val fraction = i.toFloat() / (count - 1).toFloat()
        val y = plotMetrics.yForFractionFromTop(fraction)
        drawLine(
            color = gridColor,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        )
    }
}

fun DrawScope.drawAverageLineWithBadge(
    y: Float,
    label: String,
    lineColor: Color,
    surfaceColor: Color,
    textMeasurer: TextMeasurer
) {
    drawLine(
        color = lineColor.copy(alpha = 0.65f),
        start = Offset(0f, y),
        end = Offset(size.width, y),
        strokeWidth = 1.4.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
    )

    val style = TextStyle(
        fontSize = 8.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = lineColor
    )
    val measured = textMeasurer.measure(label, style)
    val padH = 4.dp.toPx()
    val padV = 1.5.dp.toPx()
    val pillW = measured.size.width + padH * 2f
    val pillH = measured.size.height + padV * 2f
    val pillX = 4.dp.toPx()
    val pillY = (y - pillH - 2.dp.toPx()).coerceIn(1.dp.toPx(), (size.height - pillH - 1.dp.toPx()).coerceAtLeast(1.dp.toPx()))

    drawRoundRect(
        color = surfaceColor.copy(alpha = 0.92f),
        topLeft = Offset(pillX, pillY),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(4.dp.toPx())
    )
    drawText(
        textLayoutResult = measured,
        topLeft = Offset(pillX + padH, pillY + padV)
    )
}

/**
 * Draws compact value labels above bars or points while ensuring labels never collide horizontally.
 * Selected items are always drawn first inside a high-contrast pill.
 */
fun DrawScope.drawSpaceAwareValueLabels(
    candidates: List<PointLabelCandidate>,
    textMeasurer: TextMeasurer,
    surfaceColor: Color
) {
    if (candidates.isEmpty()) return

    val occupiedRanges = mutableListOf<ClosedFloatingPointRange<Float>>()
    val minGapPx = 5.dp.toPx()
    val padHPx = 4.dp.toPx()
    val padVPx = 1.5.dp.toPx()

    // Process selected points first so they always win visibility
    val ordered = candidates.sortedByDescending { it.isSelected }

    for (item in ordered) {
        if (item.text.isBlank()) continue
        val textStyle = TextStyle(
            fontSize = if (item.isSelected) 10.sp else 9.sp,
            fontWeight = if (item.isSelected) FontWeight.Bold else FontWeight.SemiBold,
            color = if (item.isSelected) Color.White else item.textColor
        )
        val layout = textMeasurer.measure(item.text, textStyle)
        val boxW = layout.size.width + if (item.isSelected) padHPx * 2f else 2.dp.toPx() * 2f
        val boxH = layout.size.height + if (item.isSelected) padVPx * 2f else 1.dp.toPx() * 2f

        val rawLeft = item.centerX - boxW / 2f
        val left = rawLeft.coerceIn(1f, (size.width - boxW - 1f).coerceAtLeast(1f))
        val right = left + boxW

        val collides = occupiedRanges.any { range ->
            left < (range.endInclusive + minGapPx) && right > (range.start - minGapPx)
        }
        if (collides && !item.isSelected) continue

        occupiedRanges.add(left..right)

        val topY = (item.anchorY - boxH - 4.dp.toPx())
            .coerceIn(1.dp.toPx(), (size.height - boxH - 1.dp.toPx()).coerceAtLeast(1.dp.toPx()))

        if (item.isSelected) {
            drawRoundRect(
                color = item.textColor,
                topLeft = Offset(left, topY),
                size = Size(boxW, boxH),
                cornerRadius = CornerRadius(6.dp.toPx())
            )
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(left + padHPx, topY + padVPx)
            )
        } else {
            drawRoundRect(
                color = surfaceColor.copy(alpha = 0.85f),
                topLeft = Offset(left, topY),
                size = Size(boxW, boxH),
                cornerRadius = CornerRadius(4.dp.toPx())
            )
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(left + 2.dp.toPx(), topY + 1.dp.toPx())
            )
        }
    }
}

/**
 * Shared responsive timeline frame with a pixel-aligned Y-axis label column on the left and a
 * horizontally scrollable (for >10 days) or full-width fitted plot area with per-day tap targets.
 */
@Composable
fun TimelineChartFrame(
    items: List<DayReportItem>,
    yAxisLabelsTopToBottom: List<String>,
    chartHeight: Dp = 180.dp,
    topInset: Dp = 22.dp,
    bottomInset: Dp = 8.dp,
    axisWidth: Dp = 44.dp,
    selectedIndex: Int?,
    onSelectIndex: (Int) -> Unit,
    drawCanvas: DrawScope.(columnWidthPx: Float, plotMetrics: ChartPlotMetrics) -> Unit
) {
    if (items.isEmpty()) return

    val hScrollState = rememberScrollState()
    val useScrollable = items.size > 10
    val slotWidthDp = 48.dp

    LaunchedEffect(items.size, items.lastOrNull()?.dateKey) {
        if (useScrollable) {
            hScrollState.scrollTo(hScrollState.maxValue)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        AlignedYAxisColumn(
            labelsTopToBottom = yAxisLabelsTopToBottom,
            chartHeight = chartHeight,
            topInset = topInset,
            bottomInset = bottomInset,
            axisWidth = axisWidth
        )

        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            val contentWidthDp = if (useScrollable) {
                slotWidthDp * items.size
            } else {
                maxWidth
            }

            Column(
                modifier = if (useScrollable) {
                    Modifier.horizontalScroll(hScrollState)
                } else {
                    Modifier.fillMaxWidth()
                }
            ) {
                Box(
                    modifier = Modifier
                        .width(contentWidthDp)
                        .height(chartHeight)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val topPx = topInset.toPx()
                        val bottomPx = bottomInset.toPx()
                        val plotH = (size.height - topPx - bottomPx).coerceAtLeast(1f)
                        val colW = size.width / items.size.coerceAtLeast(1)
                        drawCanvas(colW, ChartPlotMetrics(topPx, bottomPx, plotH))
                    }

                    // Transparent accessible tap targets aligned cleanly per day column
                    Row(modifier = Modifier.fillMaxSize()) {
                        items.forEachIndexed { idx, item ->
                            val interactionSource = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .semantics {
                                        contentDescription = "Inspect ${item.dateKey}"
                                    }
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = null
                                    ) {
                                        onSelectIndex(idx)
                                    }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // X-axis date labels aligned cleanly underneath each column
                Row(modifier = Modifier.width(contentWidthDp)) {
                    val showStep = when {
                        useScrollable -> 1 // Every day has 48.dp slot width when scrollable
                        items.size <= 7 -> 1
                        else -> 2
                    }
                    items.forEachIndexed { idx, item ->
                        val showLabel = (idx % showStep == 0) || idx == items.lastIndex
                        val isSelected = selectedIndex == idx
                        val labelText = when {
                            !showLabel && !isSelected -> ""
                            items.size <= 7 -> "${item.displayLabel}\n${item.shortDateLabel}"
                            else -> item.shortDateLabel.ifBlank { item.displayLabel }
                        }
                        Text(
                            text = labelText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = if (items.size <= 7) 10.sp else 9.sp,
                                lineHeight = 12.sp
                            ),
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
