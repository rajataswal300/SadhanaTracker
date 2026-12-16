package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.viewmodel.AnalyticsHelper
import com.example.ui.viewmodel.ConsolidatedReport
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MayaAttackTrendChartCard(
    report: ConsolidatedReport,
    onExpandedChange: ((Boolean) -> Unit)? = null
) {
    val items = report.dailyItems
    val insights = report.mayaInsights
    val shieldGreen = Color(0xFF2E7D32)
    val mayaRed = Color(0xFFD32F2F)
    val goldAccent = Color(0xFFEF6C00)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val textMeasurer = rememberTextMeasurer()

    var selectedIndex by remember(items) {
        mutableStateOf<Int?>(items.lastIndex.takeIf { it >= 0 })
    }

    val peakStreak = remember(items) {
        (items.maxOfOrNull { it.mayaCleanStreakDays } ?: 0).coerceAtLeast(1)
    }
    val axisScale = remember(items) {
        AnalyticsHelper.computeZeroBased5TickScale(
            peakValue = peakStreak.toLong(),
            candidateSteps = listOf(1, 2, 3, 5, 7, 10, 15, 30),
            formatLabel = { "${it}d" }
        )
    }
    val maxStreakValue = axisScale.maxValue.coerceAtLeast(4f)

    val subtitle = when {
        insights.daysSinceLastAttack != null -> {
            val agoText = when (insights.daysSinceLastAttack) {
                0 -> "Attacked today"
                1 -> "1 day since last attack"
                else -> "${insights.daysSinceLastAttack} days since last attack"
            }
            "$agoText • Last: ${insights.lastAttackDisplay}"
        }
        insights.currentCleanStreakDays > 0 -> {
            val unit = if (insights.currentCleanStreakDays == 1) "day" else "days"
            "${insights.currentCleanStreakDays} $unit Maya-free • No attacks logged"
        }
        else -> {
            "Track Maya resistance, recovery streaks & triggers"
        }
    }

    AnalyticsChartCard(
        title = "Maya Attack & Resistance",
        subtitle = subtitle,
        icon = Icons.Default.Shield,
        accentColor = if (insights.daysSinceLastAttack == 0) mayaRed else shieldGreen,
        trend = report.mayaTrend,
        upIsPositive = true,
        testTag = "maya_attack_chart_card",
        onExpandedChange = onExpandedChange
    ) {
        // Key Recency & Streak KPIs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val sinceValue = when {
                insights.daysSinceLastAttack == 0 -> "0d"
                insights.daysSinceLastAttack != null -> "${insights.daysSinceLastAttack}d"
                insights.currentCleanStreakDays > 0 -> "${insights.currentCleanStreakDays}d"
                else -> "—"
            }
            val sinceLabel = if (insights.daysSinceLastAttack != null) {
                "Since Last Attack"
            } else {
                "Maya-Free Streak"
            }
            val sinceColor = if (insights.daysSinceLastAttack == 0) mayaRed else shieldGreen

            MayaKpiTile(
                value = sinceValue,
                label = sinceLabel,
                accentColor = sinceColor,
                modifier = Modifier.weight(1f)
            )
            MayaKpiTile(
                value = insights.lastAttackShortDisplay,
                label = if (insights.totalAttacksAllTime > 0) {
                    "Last Attack (${insights.totalAttacksAllTime})"
                } else {
                    "Last Attack"
                },
                accentColor = if (insights.totalAttacksAllTime > 0) mayaRed else shieldGreen,
                modifier = Modifier.weight(1f)
            )
            MayaKpiTile(
                value = "${insights.longestCleanStreakDays}d",
                label = "Best • ${insights.cleanRatePercentInPeriod}% clean",
                accentColor = goldAccent,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        val hasAnyTracked = items.any { it.mayaCleanStreakDays > 0 || it.strongMayaAttack }
        if (!hasAnyTracked) {
            Text(
                text = "No daily records in this period yet. Toggle Strong Maya Attack on Today whenever you face heavy temptation to see recovery intervals and resistance streaks.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 6.dp)
            )
            return@AnalyticsChartCard
        }

        val selectedItem = selectedIndex?.let { items.getOrNull(it) }
        val bannerText = if (selectedItem != null) {
            if (selectedItem.strongMayaAttack) {
                val chantTxt = if (selectedItem.chanted16Rounds) "Chant ✓" else "Chant ✗"
                val lecTxt = if (selectedItem.lectureWatched) "Lec ✓" else "Lec ✗"
                "${selectedItem.displayLabel} ${selectedItem.shortDateLabel}: Strong Maya Attack ⚠️ ($chantTxt • $lecTxt)"
            } else if (selectedItem.mayaCleanStreakDays > 0) {
                "${selectedItem.displayLabel} ${selectedItem.shortDateLabel}: Clean Day #${selectedItem.mayaCleanStreakDays} 🛡️"
            } else {
                "${selectedItem.displayLabel} ${selectedItem.shortDateLabel}: No activity logged"
            }
        } else {
            "Tap any day to inspect clean streak or attack status"
        }

        SelectedDayInspectionBanner(
            text = bannerText,
            accentColor = if (selectedItem?.strongMayaAttack == true) mayaRed else shieldGreen,
            isSelected = selectedItem != null
        )

        Spacer(modifier = Modifier.height(12.dp))

        TimelineChartFrame(
            items = items,
            yAxisLabelsTopToBottom = axisScale.labelsTopToBottom,
            chartHeight = 178.dp,
            topInset = 22.dp,
            bottomInset = 8.dp,
            axisWidth = 42.dp,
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
            val linePts = mutableListOf<Offset>()
            val labelCandidates = mutableListOf<PointLabelCandidate>()

            items.forEachIndexed { idx, item ->
                val centerX = colWidth * idx + colWidth / 2f
                val isSelected = selectedIndex == idx

                if (item.strongMayaAttack) {
                    // Subtle full-height crimson warning column
                    drawRoundRect(
                        color = mayaRed.copy(alpha = if (isSelected) 0.18f else 0.08f),
                        topLeft = Offset(colWidth * idx + 2.dp.toPx(), plotMetrics.topInsetPx),
                        size = Size((colWidth - 4.dp.toPx()).coerceAtLeast(1f), plotMetrics.plotHeightPx),
                        cornerRadius = CornerRadius(8.dp.toPx())
                    )

                    val markerH = (plotMetrics.plotHeightPx * 0.14f).coerceIn(10.dp.toPx(), 18.dp.toPx())
                    val markerTopY = barBottomY - markerH
                    drawRoundRect(
                        color = mayaRed,
                        topLeft = Offset(centerX - barW / 2f, markerTopY),
                        size = Size(barW, markerH),
                        cornerRadius = CornerRadius(4.dp.toPx())
                    )

                    val dotPt = Offset(centerX, markerTopY)
                    drawCircle(color = Color.White, radius = 5.dp.toPx(), center = dotPt)
                    drawCircle(color = mayaRed, radius = 3.5.dp.toPx(), center = dotPt)

                    // Connect trajectory drop to 0/attack point
                    linePts.add(dotPt)

                    labelCandidates.add(
                        PointLabelCandidate(
                            index = idx,
                            centerX = centerX,
                            anchorY = markerTopY,
                            text = "⚠",
                            isSelected = isSelected,
                            textColor = mayaRed
                        )
                    )
                } else {
                    if (isSelected) {
                        drawRoundRect(
                            color = shieldGreen.copy(alpha = 0.10f),
                            topLeft = Offset(colWidth * idx + 2.dp.toPx(), plotMetrics.topInsetPx),
                            size = Size((colWidth - 4.dp.toPx()).coerceAtLeast(1f), plotMetrics.plotHeightPx),
                            cornerRadius = CornerRadius(8.dp.toPx())
                        )
                    }

                    if (item.mayaCleanStreakDays > 0) {
                        val frac = (item.mayaCleanStreakDays / maxStreakValue).coerceIn(0f, 1f)
                        val barTopY = plotMetrics.yForFractionFromBottom(frac)
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(shieldGreen, shieldGreen.copy(alpha = 0.62f))
                            ),
                            topLeft = Offset(centerX - barW / 2f, barTopY),
                            size = Size(barW, (barBottomY - barTopY).coerceAtLeast(0f)),
                            cornerRadius = CornerRadius(5.dp.toPx())
                        )

                        linePts.add(Offset(centerX, barTopY))
                        labelCandidates.add(
                            PointLabelCandidate(
                                index = idx,
                                centerX = centerX,
                                anchorY = barTopY,
                                text = "${item.mayaCleanStreakDays}d",
                                isSelected = isSelected,
                                textColor = shieldGreen
                            )
                        )
                    }
                }
            }

            // Average clean streak reference line for tracked clean days
            val trackedStreaks = items.filter { it.mayaCleanStreakDays > 0 }.map { it.mayaCleanStreakDays.toFloat() }
            if (trackedStreaks.isNotEmpty()) {
                val avgStreak = trackedStreaks.average().toFloat()
                val avgY = plotMetrics.yForFractionFromBottom(avgStreak / maxStreakValue)
                drawAverageLineWithBadge(
                    y = avgY,
                    label = "Avg ${avgStreak.roundToInt()}d",
                    lineColor = shieldGreen,
                    surfaceColor = surfaceColor,
                    textMeasurer = textMeasurer
                )
            }

            // Recovery trajectory line connecting tracked days
            if (linePts.size >= 2) {
                val path = Path().apply {
                    moveTo(linePts.first().x, linePts.first().y)
                    for (i in 1 until linePts.size) {
                        lineTo(linePts[i].x, linePts[i].y)
                    }
                }
                drawPath(
                    path = path,
                    color = shieldGreen.copy(alpha = 0.78f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            items.forEachIndexed { idx, item ->
                if (!item.strongMayaAttack && item.mayaCleanStreakDays > 0) {
                    val centerX = colWidth * idx + colWidth / 2f
                    val frac = (item.mayaCleanStreakDays / maxStreakValue).coerceIn(0f, 1f)
                    val pt = Offset(centerX, plotMetrics.yForFractionFromBottom(frac))
                    val r = if (selectedIndex == idx) 4.5.dp.toPx() else 3.dp.toPx()
                    drawCircle(color = Color.White, radius = r + 1.2.dp.toPx(), center = pt)
                    drawCircle(color = shieldGreen, radius = r, center = pt)
                }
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
                "Clean Streak (Days)" to shieldGreen,
                "Maya Attack (Reset)" to mayaRed
            )
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Actionable Pattern / Correlation Insights
        if (insights.totalAttacksAllTime > 0) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = mayaRed.copy(alpha = 0.06f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Habit & Sleep Pattern on Attack Days (${insights.totalAttacksAllTime} logged)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = mayaRed
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PatternChip(
                            text = "Morning Chanting missed: ${insights.attacksWithMissedChanting}/${insights.totalAttacksAllTime}",
                            tint = goldAccent
                        )
                        PatternChip(
                            text = "Lecture missed: ${insights.attacksWithMissedLecture}/${insights.totalAttacksAllTime}",
                            tint = Color(0xFF5E35B1)
                        )
                        if (insights.attacksWithLoggedSleep > 0) {
                            PatternChip(
                                text = "Sleep < 6h: ${insights.attacksWithShortSleep}/${insights.attacksWithLoggedSleep}",
                                tint = Color(0xFF3F51B5)
                            )
                        }
                    }
                }
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = shieldGreen.copy(alpha = 0.08f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "Zero strong Maya attacks recorded so far — keep guarding your morning chanting and Prabhupada hearing!",
                    style = MaterialTheme.typography.labelMedium,
                    color = shieldGreen,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

@Composable
private fun MayaKpiTile(
    value: String,
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = accentColor.copy(alpha = 0.09f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PatternChip(
    text: String,
    tint: Color
) {
    Surface(
        color = tint.copy(alpha = 0.12f),
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = tint,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
