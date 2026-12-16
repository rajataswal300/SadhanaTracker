package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.bedtimeAccentColor
import com.example.ui.theme.chantingAccentColor
import com.example.ui.theme.napAccentColor
import com.example.ui.theme.sleepAccentColor
import com.example.ui.viewmodel.AnalyticsHelper
import com.example.ui.viewmodel.ConsolidatedReport
import com.example.ui.viewmodel.DayReportItem

@Composable
fun SleepDurationTrendChartCard(
    report: ConsolidatedReport,
    onLogMissedDate: ((String) -> Unit)? = null
) {
    val items = report.dailyItems
    val nightColor = sleepAccentColor()
    val napColor = bedtimeAccentColor().copy(alpha = 0.72f)
    val trendLineColor = napAccentColor()
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val highlightBg = nightColor.copy(alpha = 0.10f)
    val textMeasurer = rememberTextMeasurer()

    var selectedIndex by remember(items) {
        mutableStateOf<Int?>(items.indexOfLast { it.sleepMinutes > 0 }.takeIf { it >= 0 })
    }

    val axisScale = remember(items) {
        val peak = items.maxOfOrNull { it.sleepMinutes } ?: 0L
        AnalyticsHelper.computeZeroBased5TickScale(
            peakValue = peak,
            candidateSteps = listOf(120, 180, 240, 300, 360),
            formatLabel = { "${it / 60}h" }
        )
    }
    val maxSleepMinutes = axisScale.maxValue.coerceAtLeast(480f)

    val subtitle = buildString {
        append("Avg: ${TimerHelpers.formatMinutes(report.averageSleepMinutes.toLong())}/day")
        if (report.averageNapMinutes >= 1.0) {
            append(" (${TimerHelpers.formatMinutes(report.averageNightSleepMinutes.toLong())} night + ${TimerHelpers.formatMinutes(report.averageNapMinutes.toLong())} nap)")
        }
        append(" • ${report.loggedSleepDays} of ${report.totalDays} days logged")
    }

    AnalyticsChartCard(
        title = "Sleep Duration & Pattern",
        subtitle = subtitle,
        icon = Icons.Default.Bedtime,
        accentColor = nightColor,
        trend = report.sleepTrend,
        upIsPositive = true,
        testTag = "sleep_duration_chart_card"
    ) {
        if (items.none { it.sleepMinutes > 0 }) {
            Text(
                text = "No sleep sessions logged in this period yet. Start or log sleep on Today to see your increasing/decreasing pattern.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            return@AnalyticsChartCard
        }

        val selectedItem = selectedIndex?.let { items.getOrNull(it) }
        val bannerText = if (selectedItem != null) {
            if (selectedItem.sleepMinutes == 0L) {
                "${selectedItem.displayLabel} ${selectedItem.shortDateLabel}: No sleep logged"
            } else {
                val totalStr = TimerHelpers.formatMinutes(selectedItem.sleepMinutes)
                val detail = if (selectedItem.napMinutes > 0) {
                    " (Night ${TimerHelpers.formatMinutes(selectedItem.nightSleepMinutes)} + Nap ${TimerHelpers.formatMinutes(selectedItem.napMinutes)})"
                } else {
                    ""
                }
                "${selectedItem.displayLabel} ${selectedItem.shortDateLabel}: $totalStr$detail"
            }
        } else {
            "Tap any day to inspect night sleep & nap totals"
        }

        val canLogSelectedMissedDay = selectedItem != null && selectedItem.sleepMinutes == 0L && onLogMissedDate != null
        SelectedDayInspectionBanner(
            text = bannerText,
            accentColor = nightColor,
            isSelected = selectedItem != null,
            actionLabel = if (canLogSelectedMissedDay) "Log sleep" else null,
            actionTestTag = if (canLogSelectedMissedDay) "trends_log_missed_sleep_button" else null,
            onActionClick = if (canLogSelectedMissedDay) {
                { onLogMissedDate?.invoke(selectedItem!!.dateKey) }
            } else null
        )

        Spacer(modifier = Modifier.height(12.dp))

        TimelineChartFrame(
            items = items,
            yAxisLabelsTopToBottom = axisScale.labelsTopToBottom,
            chartHeight = 186.dp,
            topInset = 22.dp,
            bottomInset = 8.dp,
            axisWidth = 42.dp,
            selectedIndex = selectedIndex,
            onSelectIndex = { selectedIndex = it }
        ) { colWidth, plotMetrics ->
            // 5 horizontal dashed gridlines aligned with Y-axis ticks
            drawHorizontalGridLines(
                stepCount = axisScale.labelsTopToBottom.size,
                plotMetrics = plotMetrics,
                gridColor = gridColor
            )

            // Stacked bars (Night bottom + Nap top)
            val barW = (colWidth * 0.50f).coerceIn(8.dp.toPx(), 28.dp.toPx())
            val barBottomY = plotMetrics.yForFractionFromBottom(0f)
            val trendPoints = mutableListOf<Offset>()
            val labelCandidates = mutableListOf<PointLabelCandidate>()

            items.forEachIndexed { idx, item ->
                val centerX = colWidth * idx + colWidth / 2f
                val isSelected = selectedIndex == idx
                if (isSelected) {
                    drawRoundRect(
                        color = highlightBg,
                        topLeft = Offset(colWidth * idx + 2.dp.toPx(), plotMetrics.topInsetPx),
                        size = Size((colWidth - 4.dp.toPx()).coerceAtLeast(1f), plotMetrics.plotHeightPx),
                        cornerRadius = CornerRadius(8.dp.toPx())
                    )
                }

                val nightFrac = (item.nightSleepMinutes / maxSleepMinutes).coerceIn(0f, 1f)
                val totalFrac = (item.sleepMinutes / maxSleepMinutes).coerceIn(0f, 1f)
                val nightTopY = plotMetrics.yForFractionFromBottom(nightFrac)
                val totalTopY = plotMetrics.yForFractionFromBottom(totalFrac)

                if (item.nightSleepMinutes > 0) {
                    drawRoundRect(
                        color = nightColor,
                        topLeft = Offset(centerX - barW / 2f, nightTopY),
                        size = Size(barW, (barBottomY - nightTopY).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(4.dp.toPx())
                    )
                }
                if (item.napMinutes > 0) {
                    drawRoundRect(
                        color = napColor,
                        topLeft = Offset(centerX - barW / 2f, totalTopY),
                        size = Size(barW, (nightTopY - totalTopY).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(4.dp.toPx())
                    )
                }

                if (item.sleepMinutes > 0) {
                    trendPoints.add(Offset(centerX, totalTopY))
                    labelCandidates.add(
                        PointLabelCandidate(
                            index = idx,
                            centerX = centerX,
                            anchorY = totalTopY,
                            text = AnalyticsHelper.formatCompactSleepValue(item.sleepMinutes),
                            isSelected = isSelected,
                            textColor = nightColor
                        )
                    )
                }
            }

            // Average dashed baseline across logged days
            val loggedValues = items.filter { it.sleepMinutes > 0 }.map { it.sleepMinutes.toFloat() }
            if (loggedValues.isNotEmpty()) {
                val avgMins = loggedValues.average().toFloat()
                val avgY = plotMetrics.yForFractionFromBottom(avgMins / maxSleepMinutes)
                drawAverageLineWithBadge(
                    y = avgY,
                    label = "Avg ${AnalyticsHelper.formatCompactSleepValue(avgMins.toLong())}",
                    lineColor = nightColor,
                    surfaceColor = surfaceColor,
                    textMeasurer = textMeasurer
                )
            }

            // Overlaid trend polyline connecting logged days
            if (trendPoints.size >= 2) {
                val path = Path().apply {
                    moveTo(trendPoints.first().x, trendPoints.first().y)
                    for (i in 1 until trendPoints.size) {
                        lineTo(trendPoints[i].x, trendPoints[i].y)
                    }
                }
                drawPath(
                    path = path,
                    color = trendLineColor,
                    style = Stroke(
                        width = 2.4.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            trendPoints.forEach { pt ->
                drawCircle(color = surfaceColor, radius = 4.dp.toPx(), center = pt)
                drawCircle(color = trendLineColor, radius = 2.6.dp.toPx(), center = pt)
            }

            // Space-aware compact value labels on bars/points
            drawSpaceAwareValueLabels(
                candidates = labelCandidates,
                textMeasurer = textMeasurer,
                surfaceColor = surfaceColor
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        ChartLegendRow(
            items = listOf(
                "Night Sleep" to nightColor,
                "Day Nap" to napColor,
                "Trend Line" to trendLineColor
            )
        )
    }
}

@Composable
fun SleepSchedulePatternCard(
    report: ConsolidatedReport
) {
    val items = report.dailyItems
    val wakeColor = chantingAccentColor()
    val bedColor = bedtimeAccentColor()
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val textMeasurer = rememberTextMeasurer()

    val hasAnySchedule = items.any { it.bedtimeEveningMinutes != null || it.wakeTimeMinutes != null }

    var selectedIndex by remember(items) {
        mutableStateOf<Int?>(
            items.indexOfLast { it.bedtimeEveningMinutes != null || it.wakeTimeMinutes != null }
                .takeIf { it >= 0 }
        )
    }
    val sharedScrollState = rememberScrollState()
    LaunchedEffect(items.size, items.lastOrNull()?.dateKey) {
        if (items.size > 10) {
            sharedScrollState.scrollTo(sharedScrollState.maxValue)
        }
    }

    val wakeScale = remember(items) {
        AnalyticsHelper.computeTimeWindow5TickScale(
            values = items.mapNotNull { it.wakeTimeMinutes },
            defaultMin = 240,  // 4:00 AM
            defaultMax = 480,  // 8:00 AM
            hardMin = 120,     // 2:00 AM
            hardMax = 780      // 1:00 PM
        )
    }

    val bedScale = remember(items) {
        AnalyticsHelper.computeTimeWindow5TickScale(
            values = items.mapNotNull { it.bedtimeEveningMinutes },
            defaultMin = 1260, // 9:00 PM
            defaultMax = 1500, // 1:00 AM
            hardMin = 1080,    // 6:00 PM
            hardMax = 1800     // 6:00 AM next day
        )
    }

    AnalyticsChartCard(
        title = "Bedtime & Wake-Up Pattern",
        subtitle = "Wake: ${report.wakeTimeTrend.badgeLabel}  •  Bed: ${report.bedtimeTrend.badgeLabel}",
        icon = Icons.Default.Schedule,
        accentColor = bedColor,
        trend = report.wakeTimeTrend,
        upIsPositive = false, // Earlier wake-up time is positive for morning sadhana
        testTag = "sleep_schedule_chart_card"
    ) {
        if (!hasAnySchedule) {
            Text(
                text = "Log bedtime and wake-up times to track whether your sleep schedule is shifting earlier or later.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            return@AnalyticsChartCard
        }

        val selectedItem = selectedIndex?.let { items.getOrNull(it) }
        val bannerText = if (selectedItem != null) {
            val bedStr = selectedItem.bedtimeDisplay ?: "—"
            val wakeStr = selectedItem.wakeTimeDisplay ?: "—"
            "${selectedItem.displayLabel} ${selectedItem.shortDateLabel}: Bed $bedStr  •  Wake $wakeStr"
        } else {
            "Tap any day to inspect exact bedtime and wake-up time"
        }

        SelectedDayInspectionBanner(
            text = bannerText,
            accentColor = bedColor,
            isSelected = selectedItem != null
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Wake-Up Band (5 Y-axis ticks)
        ScheduleBandRow(
            bandLabel = "Wake-Up Time",
            items = items,
            axisScale = wakeScale,
            lineColor = wakeColor,
            gridColor = gridColor,
            surfaceColor = surfaceColor,
            textMeasurer = textMeasurer,
            selectedIndex = selectedIndex,
            onSelectIndex = { selectedIndex = it },
            extractValue = { it.wakeTimeMinutes?.toFloat() },
            formatPointValue = { item -> item.wakeTimeMinutes?.let { AnalyticsHelper.formatCompactClockMinutes(it) } ?: "" },
            showXLabels = false,
            hScrollState = sharedScrollState
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Bedtime Band (5 Y-axis ticks)
        ScheduleBandRow(
            bandLabel = "Bedtime",
            items = items,
            axisScale = bedScale,
            lineColor = bedColor,
            gridColor = gridColor,
            surfaceColor = surfaceColor,
            textMeasurer = textMeasurer,
            selectedIndex = selectedIndex,
            onSelectIndex = { selectedIndex = it },
            extractValue = { it.bedtimeEveningMinutes?.toFloat() },
            formatPointValue = { item -> item.bedtimeEveningMinutes?.let { AnalyticsHelper.formatCompactClockMinutes(it) } ?: "" },
            showXLabels = true,
            hScrollState = sharedScrollState
        )

        Spacer(modifier = Modifier.height(8.dp))

        ChartLegendRow(
            items = listOf(
                "Wake-Up (Higher = Earlier)" to wakeColor,
                "Bedtime (Higher = Earlier)" to bedColor
            )
        )
    }
}

@Composable
private fun ScheduleBandRow(
    bandLabel: String,
    items: List<DayReportItem>,
    axisScale: AnalyticsHelper.AxisScale,
    lineColor: Color,
    gridColor: Color,
    surfaceColor: Color,
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    selectedIndex: Int?,
    onSelectIndex: (Int) -> Unit,
    extractValue: (DayReportItem) -> Float?,
    formatPointValue: (DayReportItem) -> String,
    showXLabels: Boolean,
    hScrollState: androidx.compose.foundation.ScrollState
) {
    val useScrollable = items.size > 10
    val slotWidthDp = 48.dp
    val bandHeight = 128.dp
    val topInset = 20.dp
    val bottomInset = 8.dp
    val axisWidth = 48.dp

    Text(
        text = bandLabel,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = lineColor,
        modifier = Modifier.padding(start = axisWidth, bottom = 4.dp)
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        AlignedYAxisColumn(
            labelsTopToBottom = axisScale.labelsTopToBottom,
            chartHeight = bandHeight,
            topInset = topInset,
            bottomInset = bottomInset,
            axisWidth = axisWidth
        )

        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            val contentWidthDp = if (useScrollable) slotWidthDp * items.size else maxWidth

            Column(
                modifier = if (useScrollable) Modifier.horizontalScroll(hScrollState) else Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .width(contentWidthDp)
                        .height(bandHeight)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val topPx = topInset.toPx()
                        val bottomPx = bottomInset.toPx()
                        val plotH = (size.height - topPx - bottomPx).coerceAtLeast(1f)
                        val plotMetrics = ChartPlotMetrics(topPx, bottomPx, plotH)
                        val colWidth = size.width / items.size.coerceAtLeast(1)

                        drawHorizontalGridLines(
                            stepCount = axisScale.labelsTopToBottom.size,
                            plotMetrics = plotMetrics,
                            gridColor = gridColor
                        )

                        val span = (axisScale.maxValue - axisScale.minValue).coerceAtLeast(60f)
                        val pts = mutableListOf<Pair<Int, Offset>>()
                        val labelCandidates = mutableListOf<PointLabelCandidate>()

                        items.forEachIndexed { idx, item ->
                            val centerX = colWidth * idx + colWidth / 2f
                            val isSelected = selectedIndex == idx
                            if (isSelected) {
                                drawRect(
                                    color = lineColor.copy(alpha = 0.08f),
                                    topLeft = Offset(colWidth * idx, topPx),
                                    size = Size(colWidth, plotH)
                                )
                            }
                            val v = extractValue(item)
                            if (v != null) {
                                val fracFromTop = ((v - axisScale.minValue) / span).coerceIn(0f, 1f)
                                val y = plotMetrics.yForFractionFromTop(fracFromTop)
                                val pt = Offset(centerX, y)
                                pts.add(idx to pt)
                                labelCandidates.add(
                                    PointLabelCandidate(
                                        index = idx,
                                        centerX = centerX,
                                        anchorY = y,
                                        text = formatPointValue(item),
                                        isSelected = isSelected,
                                        textColor = lineColor
                                    )
                                )
                            }
                        }

                        if (pts.size >= 2) {
                            val path = Path().apply {
                                moveTo(pts.first().second.x, pts.first().second.y)
                                for (i in 1 until pts.size) {
                                    lineTo(pts[i].second.x, pts[i].second.y)
                                }
                            }
                            drawPath(
                                path = path,
                                color = lineColor,
                                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }

                        pts.forEach { (idx, pt) ->
                            val r = if (selectedIndex == idx) 5.dp.toPx() else 3.5.dp.toPx()
                            drawCircle(color = surfaceColor, radius = r + 1.5.dp.toPx(), center = pt)
                            drawCircle(color = lineColor, radius = r, center = pt)
                        }

                        drawSpaceAwareValueLabels(
                            candidates = labelCandidates,
                            textMeasurer = textMeasurer,
                            surfaceColor = surfaceColor
                        )
                    }

                    Row(modifier = Modifier.fillMaxSize()) {
                        items.forEachIndexed { idx, item ->
                            val interactionSource = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .semantics { contentDescription = "Inspect schedule ${item.dateKey}" }
                                    .clickable(interactionSource = interactionSource, indication = null) {
                                        onSelectIndex(idx)
                                    }
                            )
                        }
                    }
                }

                if (showXLabels) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.width(contentWidthDp)) {
                        val step = when {
                            useScrollable -> 1
                            items.size <= 7 -> 1
                            else -> 2
                        }
                        items.forEachIndexed { idx, item ->
                            val show = (idx % step == 0) || idx == items.lastIndex
                            val isSelected = selectedIndex == idx
                            Text(
                                text = if (show || isSelected) item.shortDateLabel.ifBlank { item.displayLabel } else "",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) lineColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
