package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.chantingAccentColor
import com.example.ui.theme.lectureAccentColor
import com.example.ui.theme.mayaAlertAccentColor
import com.example.ui.viewmodel.AnalyticsHelper
import com.example.ui.viewmodel.ConsolidatedReport
import kotlin.math.roundToInt

@Composable
fun BookReadingTrendChartCard(
    report: ConsolidatedReport,
    embedded: Boolean = false
) {
    val items = report.dailyItems
    val primaryColor = MaterialTheme.colorScheme.primary
    val trendAccent = Color(0xFF5D4037)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val textMeasurer = rememberTextMeasurer()

    var selectedIndex by remember(items) {
        mutableStateOf<Int?>(items.indexOfLast { it.readingMinutes > 0 }.takeIf { it >= 0 })
    }

    val axisScale = remember(items) {
        val peak = items.maxOfOrNull { it.readingMinutes } ?: 0L
        AnalyticsHelper.computeZeroBased5TickScale(
            peakValue = peak,
            candidateSteps = listOf(10, 15, 20, 25, 30, 45, 60, 90, 120),
            formatLabel = { "${it}m" }
        )
    }
    val maxMinutes = axisScale.maxValue.coerceAtLeast(40f)

    val chartContent: @Composable () -> Unit = chartContent@{
        if (items.none { it.readingMinutes > 0 }) {
            Text(
                text = "No book reading sessions logged in this period yet. Start a reading timer on Home to visualize your momentum.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            return@chartContent
        }

        val selectedItem = selectedIndex?.let { items.getOrNull(it) }
        val bannerText = if (selectedItem != null) {
            "${selectedItem.displayLabel} ${selectedItem.shortDateLabel}: ${TimerHelpers.formatMinutes(selectedItem.readingMinutes)} read"
        } else {
            "Tap any day bar to inspect reading minutes"
        }

        SelectedDayInspectionBanner(
            text = bannerText,
            accentColor = primaryColor,
            isSelected = selectedItem != null
        )

        Spacer(modifier = Modifier.height(12.dp))

        TimelineChartFrame(
            items = items,
            yAxisLabelsTopToBottom = axisScale.labelsTopToBottom,
            chartHeight = 178.dp,
            topInset = 22.dp,
            bottomInset = 8.dp,
            axisWidth = 44.dp,
            selectedIndex = selectedIndex,
            onSelectIndex = { selectedIndex = it }
        ) { colWidth, plotMetrics ->
            drawHorizontalGridLines(
                stepCount = axisScale.labelsTopToBottom.size,
                plotMetrics = plotMetrics,
                gridColor = gridColor
            )

            val barW = (colWidth * 0.48f).coerceIn(8.dp.toPx(), 26.dp.toPx())
            val barBottomY = plotMetrics.yForFractionFromBottom(0f)
            val pts = mutableListOf<Offset>()
            val labelCandidates = mutableListOf<PointLabelCandidate>()

            items.forEachIndexed { idx, item ->
                val centerX = colWidth * idx + colWidth / 2f
                val isSelected = selectedIndex == idx
                if (isSelected) {
                    drawRoundRect(
                        color = primaryColor.copy(alpha = 0.10f),
                        topLeft = Offset(colWidth * idx + 2.dp.toPx(), plotMetrics.topInsetPx),
                        size = Size((colWidth - 4.dp.toPx()).coerceAtLeast(1f), plotMetrics.plotHeightPx),
                        cornerRadius = CornerRadius(8.dp.toPx())
                    )
                }

                val frac = (item.readingMinutes.toFloat() / maxMinutes).coerceIn(0f, 1f)
                val barTopY = plotMetrics.yForFractionFromBottom(frac)
                if (item.readingMinutes > 0) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(primaryColor, primaryColor.copy(alpha = 0.65f))
                        ),
                        topLeft = Offset(centerX - barW / 2f, barTopY),
                        size = Size(barW, (barBottomY - barTopY).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(5.dp.toPx())
                    )
                    labelCandidates.add(
                        PointLabelCandidate(
                            index = idx,
                            centerX = centerX,
                            anchorY = barTopY,
                            text = "${item.readingMinutes}m",
                            isSelected = isSelected,
                            textColor = primaryColor
                        )
                    )
                }
                pts.add(Offset(centerX, barTopY))
            }

            if (report.averageReadingMinutes > 0.0) {
                val avgY = plotMetrics.yForFractionFromBottom(report.averageReadingMinutes.toFloat() / maxMinutes)
                drawAverageLineWithBadge(
                    y = avgY,
                    label = "Avg ${report.averageReadingMinutes.roundToInt()}m",
                    lineColor = trendAccent,
                    surfaceColor = surfaceColor,
                    textMeasurer = textMeasurer
                )
            }

            if (pts.size >= 2) {
                val path = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 1 until pts.size) {
                        lineTo(pts[i].x, pts[i].y)
                    }
                }
                drawPath(
                    path = path,
                    color = trendAccent.copy(alpha = 0.78f),
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            drawSpaceAwareValueLabels(
                candidates = labelCandidates,
                textMeasurer = textMeasurer,
                surfaceColor = surfaceColor
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        ChartLegendRow(
            items = listOf(
                "Daily Reading" to primaryColor,
                "Trend & Avg" to trendAccent
            )
        )
    }

    if (embedded) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reading_trend_chart_card")
        ) {
            chartContent()
        }
    } else {
        AnalyticsChartCard(
            title = "Book Reading Trend",
            subtitle = "Avg: ${TimerHelpers.formatMinutes(report.averageReadingMinutes.toLong())}/day  •  Total: ${TimerHelpers.formatMinutes(report.totalReadingMinutes)}",
            icon = Icons.Default.MenuBook,
            accentColor = primaryColor,
            trend = report.readingTrend,
            upIsPositive = true,
            testTag = "reading_trend_chart_card"
        ) {
            chartContent()
        }
    }
}

@Composable
fun MorningChantingTrendChartCard(
    report: ConsolidatedReport,
    embedded: Boolean = false
) {
    val items = report.dailyItems
    val chantColor = chantingAccentColor()
    val trendLineColor = MaterialTheme.colorScheme.primary
    val missedStubColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val textMeasurer = rememberTextMeasurer()

    val trendWindowDays = items.size.coerceAtLeast(1)
    val rollingPercents = remember(items, trendWindowDays) {
        items.indices.map { idx ->
            val start = maxOf(0, idx - (trendWindowDays - 1))
            val window = items.subList(start, idx + 1)
            val completed = window.count { it.chanted16Rounds }
            ((completed.toDouble() / window.size.coerceAtLeast(1)) * 100.0).roundToInt().coerceIn(0, 100)
        }
    }

    var selectedIndex by remember(items) {
        mutableStateOf<Int?>(items.indexOfLast { it.chanted16Rounds }.takeIf { it >= 0 } ?: items.lastIndex.takeIf { it >= 0 })
    }

    val yLabels = remember { listOf("100%", "75%", "50%", "25%", "0%") }

    val chartContent: @Composable () -> Unit = chartContent@{
        if (items.none { it.chanted16Rounds }) {
            Text(
                text = "No morning chanting days logged in this period yet. Toggle \"Chanting completed at morning\" in Chanting to visualize your morning consistency.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            return@chartContent
        }

        val selectedItem = selectedIndex?.let { items.getOrNull(it) }
        val selectedRolling = selectedIndex?.let { rollingPercents.getOrNull(it) }
        val bannerText = if (selectedItem != null) {
            val status = if (selectedItem.chanted16Rounds) "Completed at morning ✓" else "Not completed —"
            val rollingLabel = selectedRolling?.let { " • ${trendWindowDays}d trend: $it%" } ?: ""
            "${selectedItem.displayLabel} ${selectedItem.shortDateLabel}: $status$rollingLabel"
        } else {
            "Tap any day bar to inspect morning chanting status"
        }

        SelectedDayInspectionBanner(
            text = bannerText,
            accentColor = chantColor,
            isSelected = selectedItem != null
        )

        Spacer(modifier = Modifier.height(12.dp))

        TimelineChartFrame(
            items = items,
            yAxisLabelsTopToBottom = yLabels,
            chartHeight = 178.dp,
            topInset = 22.dp,
            bottomInset = 8.dp,
            axisWidth = 44.dp,
            selectedIndex = selectedIndex,
            onSelectIndex = { selectedIndex = it }
        ) { colWidth, plotMetrics ->
            drawHorizontalGridLines(
                stepCount = yLabels.size,
                plotMetrics = plotMetrics,
                gridColor = gridColor
            )

            val barW = (colWidth * 0.46f).coerceIn(8.dp.toPx(), 24.dp.toPx())
            val barBottomY = plotMetrics.yForFractionFromBottom(0f)
            val rollingPts = mutableListOf<Offset>()
            val labelCandidates = mutableListOf<PointLabelCandidate>()

            items.forEachIndexed { idx, item ->
                val centerX = colWidth * idx + colWidth / 2f
                val isSelected = selectedIndex == idx
                if (isSelected) {
                    drawRoundRect(
                        color = chantColor.copy(alpha = 0.10f),
                        topLeft = Offset(colWidth * idx + 2.dp.toPx(), plotMetrics.topInsetPx),
                        size = Size((colWidth - 4.dp.toPx()).coerceAtLeast(1f), plotMetrics.plotHeightPx),
                        cornerRadius = CornerRadius(8.dp.toPx())
                    )
                }

                if (item.chanted16Rounds) {
                    val barTopY = plotMetrics.yForFractionFromBottom(1f)
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(chantColor.copy(alpha = 0.72f), chantColor.copy(alpha = 0.24f))
                        ),
                        topLeft = Offset(centerX - barW / 2f, barTopY),
                        size = Size(barW, (barBottomY - barTopY).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(5.dp.toPx())
                    )
                } else {
                    val stubH = 5.dp.toPx()
                    drawRoundRect(
                        color = missedStubColor,
                        topLeft = Offset(centerX - barW / 2f, barBottomY - stubH),
                        size = Size(barW, stubH),
                        cornerRadius = CornerRadius(3.dp.toPx())
                    )
                }

                val pct = rollingPercents.getOrElse(idx) { 0 }
                val ptY = plotMetrics.yForFractionFromBottom(pct / 100f)
                val pt = Offset(centerX, ptY)
                rollingPts.add(pt)

                labelCandidates.add(
                    PointLabelCandidate(
                        index = idx,
                        centerX = centerX,
                        anchorY = ptY,
                        text = "$pct%",
                        isSelected = isSelected,
                        textColor = trendLineColor
                    )
                )
            }

            if (report.chantedConsistencyPercentage > 0) {
                val avgY = plotMetrics.yForFractionFromBottom(report.chantedConsistencyPercentage / 100f)
                drawAverageLineWithBadge(
                    y = avgY,
                    label = "Avg ${report.chantedConsistencyPercentage}%",
                    lineColor = trendLineColor,
                    surfaceColor = surfaceColor,
                    textMeasurer = textMeasurer
                )
            }

            if (rollingPts.size >= 2) {
                val path = Path().apply {
                    moveTo(rollingPts.first().x, rollingPts.first().y)
                    for (i in 1 until rollingPts.size) {
                        lineTo(rollingPts[i].x, rollingPts[i].y)
                    }
                }
                drawPath(
                    path = path,
                    color = trendLineColor,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            rollingPts.forEachIndexed { idx, pt ->
                val isSelected = selectedIndex == idx
                val dotR = if (isSelected) 5.dp.toPx() else 3.5.dp.toPx()
                val fill = if (items[idx].chanted16Rounds) chantColor else missedStubColor
                drawCircle(color = surfaceColor, radius = dotR + 1.5.dp.toPx(), center = pt)
                drawCircle(color = fill, radius = dotR, center = pt)
            }

            drawSpaceAwareValueLabels(
                candidates = labelCandidates,
                textMeasurer = textMeasurer,
                surfaceColor = surfaceColor
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        ChartLegendRow(
            items = listOf(
                "Morning Chanted" to chantColor,
                "${trendWindowDays}d Consistency Trend" to trendLineColor
            )
        )
    }

    if (embedded) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("morning_chanting_trend_chart_card")
        ) {
            chartContent()
        }
    } else {
        AnalyticsChartCard(
            title = "Chanting Completed at Morning",
            subtitle = "${report.chanted16RoundsDays}/${report.totalDays} days (${report.chantedConsistencyPercentage}%)  •  Streak: ${report.currentChantingStreakDays}d",
            icon = Icons.Default.SelfImprovement,
            accentColor = chantColor,
            trend = report.chantingTrend,
            upIsPositive = true,
            testTag = "morning_chanting_trend_chart_card"
        ) {
            chartContent()
        }
    }
}

@Composable
fun LectureTrendChartCard(
    report: ConsolidatedReport,
    embedded: Boolean = false
) {
    val items = report.dailyItems
    val lectureColor = lectureAccentColor()
    val trendLineColor = lectureAccentColor()
    val missedStubColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val textMeasurer = rememberTextMeasurer()

    val trendWindowDays = items.size.coerceAtLeast(1)
    val rollingPercents = remember(items, trendWindowDays) {
        items.indices.map { idx ->
            val start = maxOf(0, idx - (trendWindowDays - 1))
            val window = items.subList(start, idx + 1)
            val completed = window.count { it.lectureWatched }
            ((completed.toDouble() / window.size.coerceAtLeast(1)) * 100.0).roundToInt().coerceIn(0, 100)
        }
    }

    var selectedIndex by remember(items) {
        mutableStateOf<Int?>(items.indexOfLast { it.lectureWatched }.takeIf { it >= 0 } ?: items.lastIndex.takeIf { it >= 0 })
    }

    val yLabels = remember { listOf("100%", "75%", "50%", "25%", "0%") }

    val chartContent: @Composable () -> Unit = chartContent@{
        if (items.none { it.lectureWatched }) {
            Text(
                text = "No lectures watched logged in this period yet. Mark \"Prabhupada Lecture Watched\" to visualize your listening momentum.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            return@chartContent
        }

        val selectedItem = selectedIndex?.let { items.getOrNull(it) }
        val selectedRolling = selectedIndex?.let { rollingPercents.getOrNull(it) }
        val bannerText = if (selectedItem != null) {
            val status = if (selectedItem.lectureWatched) "Watched ✓" else "Not watched —"
            val rollingLabel = selectedRolling?.let { " • ${trendWindowDays}d trend: $it%" } ?: ""
            "${selectedItem.displayLabel} ${selectedItem.shortDateLabel}: $status$rollingLabel"
        } else {
            "Tap any day bar to inspect lecture consistency"
        }

        SelectedDayInspectionBanner(
            text = bannerText,
            accentColor = lectureColor,
            isSelected = selectedItem != null
        )

        Spacer(modifier = Modifier.height(12.dp))

        TimelineChartFrame(
            items = items,
            yAxisLabelsTopToBottom = yLabels,
            chartHeight = 178.dp,
            topInset = 22.dp,
            bottomInset = 8.dp,
            axisWidth = 44.dp,
            selectedIndex = selectedIndex,
            onSelectIndex = { selectedIndex = it }
        ) { colWidth, plotMetrics ->
            drawHorizontalGridLines(
                stepCount = yLabels.size,
                plotMetrics = plotMetrics,
                gridColor = gridColor
            )

            val barW = (colWidth * 0.46f).coerceIn(8.dp.toPx(), 24.dp.toPx())
            val barBottomY = plotMetrics.yForFractionFromBottom(0f)
            val rollingPts = mutableListOf<Offset>()
            val labelCandidates = mutableListOf<PointLabelCandidate>()

            items.forEachIndexed { idx, item ->
                val centerX = colWidth * idx + colWidth / 2f
                val isSelected = selectedIndex == idx
                if (isSelected) {
                    drawRoundRect(
                        color = lectureColor.copy(alpha = 0.10f),
                        topLeft = Offset(colWidth * idx + 2.dp.toPx(), plotMetrics.topInsetPx),
                        size = Size((colWidth - 4.dp.toPx()).coerceAtLeast(1f), plotMetrics.plotHeightPx),
                        cornerRadius = CornerRadius(8.dp.toPx())
                    )
                }

                if (item.lectureWatched) {
                    val barTopY = plotMetrics.yForFractionFromBottom(1f)
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(lectureColor.copy(alpha = 0.72f), lectureColor.copy(alpha = 0.24f))
                        ),
                        topLeft = Offset(centerX - barW / 2f, barTopY),
                        size = Size(barW, (barBottomY - barTopY).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(5.dp.toPx())
                    )
                } else {
                    val stubH = 5.dp.toPx()
                    drawRoundRect(
                        color = missedStubColor,
                        topLeft = Offset(centerX - barW / 2f, barBottomY - stubH),
                        size = Size(barW, stubH),
                        cornerRadius = CornerRadius(3.dp.toPx())
                    )
                }

                val pct = rollingPercents.getOrElse(idx) { 0 }
                val ptY = plotMetrics.yForFractionFromBottom(pct / 100f)
                val pt = Offset(centerX, ptY)
                rollingPts.add(pt)

                labelCandidates.add(
                    PointLabelCandidate(
                        index = idx,
                        centerX = centerX,
                        anchorY = ptY,
                        text = "$pct%",
                        isSelected = isSelected,
                        textColor = trendLineColor
                    )
                )
            }

            if (report.consistencyPercentage > 0) {
                val avgY = plotMetrics.yForFractionFromBottom(report.consistencyPercentage / 100f)
                drawAverageLineWithBadge(
                    y = avgY,
                    label = "Avg ${report.consistencyPercentage}%",
                    lineColor = trendLineColor,
                    surfaceColor = surfaceColor,
                    textMeasurer = textMeasurer
                )
            }

            if (rollingPts.size >= 2) {
                val path = Path().apply {
                    moveTo(rollingPts.first().x, rollingPts.first().y)
                    for (i in 1 until rollingPts.size) {
                        lineTo(rollingPts[i].x, rollingPts[i].y)
                    }
                }
                drawPath(
                    path = path,
                    color = trendLineColor,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            rollingPts.forEachIndexed { idx, pt ->
                val isSelected = selectedIndex == idx
                val dotR = if (isSelected) 5.dp.toPx() else 3.5.dp.toPx()
                val fill = if (items[idx].lectureWatched) lectureColor else missedStubColor
                drawCircle(color = surfaceColor, radius = dotR + 1.5.dp.toPx(), center = pt)
                drawCircle(color = fill, radius = dotR, center = pt)
            }

            drawSpaceAwareValueLabels(
                candidates = labelCandidates,
                textMeasurer = textMeasurer,
                surfaceColor = surfaceColor
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        ChartLegendRow(
            items = listOf(
                "Lecture Watched" to lectureColor,
                "${trendWindowDays}d Consistency Trend" to trendLineColor
            )
        )
    }

    if (embedded) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("lecture_trend_chart_card")
        ) {
            chartContent()
        }
    } else {
        AnalyticsChartCard(
            title = "Lectures Watched Trend",
            subtitle = "${report.lectureWatchedDays}/${report.totalDays} days (${report.consistencyPercentage}%)  •  Streak: ${report.currentLectureStreakDays}d",
            icon = Icons.Default.Headphones,
            accentColor = lectureColor,
            trend = report.lectureTrend,
            upIsPositive = true,
            testTag = "lecture_trend_chart_card"
        ) {
            chartContent()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpiritualHabitsMatrixCard(
    report: ConsolidatedReport
) {
    val items = report.dailyItems
    val chantColor = chantingAccentColor()
    val lectureColor = lectureAccentColor()
    val mayaAttackColor = mayaAlertAccentColor()
    val protectedDays = (report.totalDays - report.mayaAttackDays).coerceAtLeast(0)

    var selectedIndex by remember(items) {
        mutableStateOf<Int?>(items.lastIndex.takeIf { it >= 0 })
    }

    val hScrollState = rememberScrollState()
    val useScrollable = items.size > 10
    val slotWidthDp = 44.dp

    LaunchedEffect(items.size, items.lastOrNull()?.dateKey) {
        if (useScrollable) {
            hScrollState.scrollTo(hScrollState.maxValue)
        }
    }

    AnalyticsChartCard(
        title = "Daily Sadhana Habits Timeline",
        subtitle = "Morning Chanting ${report.chantedConsistencyPercentage}% • Lectures ${report.consistencyPercentage}% • Protected $protectedDays/${report.totalDays}d",
        icon = Icons.Default.SelfImprovement,
        accentColor = chantColor,
        trend = null,
        testTag = "spiritual_habits_matrix_card"
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HabitSummaryPill("Morning Chanting ${report.chantedConsistencyPercentage}%", chantColor)
            HabitSummaryPill("Lectures ${report.consistencyPercentage}%", lectureColor)
            HabitSummaryPill(
                "Protected $protectedDays/${report.totalDays}d",
                if (report.mayaAttackDays == 0) lectureColor else mayaAttackColor
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        val selectedItem = selectedIndex?.let { items.getOrNull(it) }
        val bannerText = if (selectedItem != null) {
            val chant = if (selectedItem.chanted16Rounds) "Morning Chanting ✓" else "Morning Chanting —"
            val lec = if (selectedItem.lectureWatched) "Lecture ✓" else "Lecture —"
            val maya = if (selectedItem.strongMayaAttack) "Maya Attack ⚠️" else "Protected 🛡️"
            "${selectedItem.displayLabel} ${selectedItem.shortDateLabel}: $chant • $lec • $maya"
        } else {
            "Tap any day column to inspect habit status"
        }

        SelectedDayInspectionBanner(
            text = bannerText,
            accentColor = chantColor,
            isSelected = selectedItem != null
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            // Fixed Row labels on left
            Column(
                modifier = Modifier.width(86.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(modifier = Modifier.height(24.dp), contentAlignment = Alignment.CenterStart) {
                    Text(
                        text = "Morning Chanting",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 11.sp),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2
                    )
                }
                Box(modifier = Modifier.height(24.dp), contentAlignment = Alignment.CenterStart) {
                    Text("Lectures", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
                Box(modifier = Modifier.height(24.dp), contentAlignment = Alignment.CenterStart) {
                    Text("Maya Check", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
            }

            BoxWithConstraints(modifier = Modifier.weight(1f)) {
                val contentWidthDp = if (useScrollable) slotWidthDp * items.size else maxWidth

                Column(
                    modifier = if (useScrollable) Modifier.horizontalScroll(hScrollState) else Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Row 1: Chanting completed at morning
                    HabitRowDots(
                        items = items,
                        contentWidthDp = contentWidthDp,
                        selectedIndex = selectedIndex,
                        onSelectIndex = { selectedIndex = it },
                        isPositive = { it.chanted16Rounds },
                        isAlert = { false },
                        activeColor = chantColor,
                        alertColor = mayaAttackColor
                    )

                    // Row 2: Prabhupada Lectures
                    HabitRowDots(
                        items = items,
                        contentWidthDp = contentWidthDp,
                        selectedIndex = selectedIndex,
                        onSelectIndex = { selectedIndex = it },
                        isPositive = { it.lectureWatched },
                        isAlert = { false },
                        activeColor = lectureColor,
                        alertColor = mayaAttackColor
                    )

                    // Row 3: Maya Check (Alert if strongMayaAttack, Safe if not)
                    HabitRowDots(
                        items = items,
                        contentWidthDp = contentWidthDp,
                        selectedIndex = selectedIndex,
                        onSelectIndex = { selectedIndex = it },
                        isPositive = { !it.strongMayaAttack },
                        isAlert = { it.strongMayaAttack },
                        activeColor = lectureColor,
                        alertColor = mayaAttackColor
                    )

                    // X-Axis labels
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
                                color = if (isSelected) chantColor else MaterialTheme.colorScheme.onSurfaceVariant,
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

@Composable
private fun HabitRowDots(
    items: List<com.example.ui.viewmodel.DayReportItem>,
    contentWidthDp: androidx.compose.ui.unit.Dp,
    selectedIndex: Int?,
    onSelectIndex: (Int) -> Unit,
    isPositive: (com.example.ui.viewmodel.DayReportItem) -> Boolean,
    isAlert: (com.example.ui.viewmodel.DayReportItem) -> Boolean,
    activeColor: Color,
    alertColor: Color
) {
    Row(
        modifier = Modifier
            .width(contentWidthDp)
            .height(24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { idx, item ->
            val interactionSource = remember { MutableInteractionSource() }
            val positive = isPositive(item)
            val alert = isAlert(item)
            val isSelected = selectedIndex == idx

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clickable(interactionSource = interactionSource, indication = null) {
                        onSelectIndex(idx)
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isSelected) 22.dp else 18.dp)
                        .background(
                            color = when {
                                alert -> alertColor
                                positive -> activeColor
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = CircleShape
                        )
                        .then(
                            if (isSelected) {
                                Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (alert) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Attacked",
                            tint = Color(0xFFF7F1E8),
                            modifier = Modifier.size(11.dp)
                        )
                    } else if (positive) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Completed",
                            tint = Color(0xFFF7F1E8),
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HabitSummaryPill(
    text: String,
    color: Color
) {
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ChecklistCompletionTrendCard(
    report: ConsolidatedReport,
    embedded: Boolean = false
) {
    val items = report.dailyItems
    val sageColor = lectureAccentColor()
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val textMeasurer = rememberTextMeasurer()

    var selectedIndex by remember(items) {
        mutableStateOf<Int?>(items.lastIndex.takeIf { it >= 0 })
    }

    val checklistYLabels = remember { listOf("100%", "75%", "50%", "25%", "0%") }

    val chartContent: @Composable () -> Unit = chartContent@{
        if (items.all { it.checklistTotalCount == 0 }) {
            Text(
                text = "Add tasks in Daily Todo to track your daily completion rate over time.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            return@chartContent
        }

        val selectedItem = selectedIndex?.let { items.getOrNull(it) }
        val bannerText = if (selectedItem != null) {
            "${selectedItem.displayLabel} ${selectedItem.shortDateLabel}: ${selectedItem.checklistCompletedCount}/${selectedItem.checklistTotalCount} tasks (${selectedItem.checklistPercent}%)"
        } else {
            "Tap any point to inspect daily checklist score"
        }

        SelectedDayInspectionBanner(
            text = bannerText,
            accentColor = sageColor,
            isSelected = selectedItem != null
        )

        Spacer(modifier = Modifier.height(12.dp))

        TimelineChartFrame(
            items = items,
            yAxisLabelsTopToBottom = checklistYLabels,
            chartHeight = 166.dp,
            topInset = 22.dp,
            bottomInset = 8.dp,
            axisWidth = 44.dp,
            selectedIndex = selectedIndex,
            onSelectIndex = { selectedIndex = it }
        ) { colWidth, plotMetrics ->
            drawHorizontalGridLines(
                stepCount = checklistYLabels.size,
                plotMetrics = plotMetrics,
                gridColor = gridColor
            )

            val baseBottomY = plotMetrics.yForFractionFromBottom(0f)
            val pts = items.mapIndexed { idx, item ->
                val centerX = colWidth * idx + colWidth / 2f
                val y = plotMetrics.yForFractionFromBottom(item.checklistPercent / 100f)
                Offset(centerX, y)
            }

            if (pts.size >= 2) {
                val fillPath = Path().apply {
                    moveTo(pts.first().x, baseBottomY)
                    pts.forEach { pt -> lineTo(pt.x, pt.y) }
                    lineTo(pts.last().x, baseBottomY)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(sageColor.copy(alpha = 0.28f), sageColor.copy(alpha = 0.02f))
                    )
                )

                val linePath = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 1 until pts.size) {
                        lineTo(pts[i].x, pts[i].y)
                    }
                }
                drawPath(
                    path = linePath,
                    color = sageColor,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            val labelCandidates = mutableListOf<PointLabelCandidate>()
            pts.forEachIndexed { idx, pt ->
                val isSelected = selectedIndex == idx
                if (isSelected) {
                    drawLine(
                        color = sageColor.copy(alpha = 0.35f),
                        start = Offset(pt.x, plotMetrics.topInsetPx),
                        end = Offset(pt.x, baseBottomY),
                        strokeWidth = 1.5.dp.toPx()
                    )
                }
                val r = if (isSelected) 5.dp.toPx() else 3.5.dp.toPx()
                drawCircle(color = surfaceColor, radius = r + 1.5.dp.toPx(), center = pt)
                drawCircle(color = sageColor, radius = r, center = pt)

                labelCandidates.add(
                    PointLabelCandidate(
                        index = idx,
                        centerX = pt.x,
                        anchorY = pt.y,
                        text = "${items[idx].checklistPercent}%",
                        isSelected = isSelected,
                        textColor = sageColor
                    )
                )
            }

            drawSpaceAwareValueLabels(
                candidates = labelCandidates,
                textMeasurer = textMeasurer,
                surfaceColor = surfaceColor
            )
        }
    }

    if (embedded) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("checklist_trend_chart_card")
        ) {
            chartContent()
        }
    } else {
        AnalyticsChartCard(
            title = "Daily Checklist Completion",
            subtitle = "Avg: ${report.averageChecklistPercent}% completion across ${report.totalDays} days",
            icon = Icons.Default.FactCheck,
            accentColor = sageColor,
            trend = report.checklistTrend,
            upIsPositive = true,
            testTag = "checklist_trend_chart_card"
        ) {
            chartContent()
        }
    }
}
