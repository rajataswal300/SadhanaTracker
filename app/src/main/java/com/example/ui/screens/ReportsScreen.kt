package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.CustomDurationDialog
import com.example.ui.components.GoogleSheetsIntegrationCard
import com.example.ui.components.ShareReportDialog
import com.example.ui.components.TimerHelpers
import com.example.ui.theme.sectionCardBorder
import com.example.ui.theme.sectionCardColors
import com.example.ui.theme.sectionCardElevation
import com.example.ui.viewmodel.DailyTrackerViewModel
import com.example.ui.viewmodel.PeriodFilter

@Composable
fun ReportsScreen(
    viewModel: DailyTrackerViewModel
) {
    var showShareDialog by remember { mutableStateOf(false) }
    var showCustomDurationDialog by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val chipScrollState = rememberScrollState()

    val selectedPeriod by viewModel.selectedPeriod.collectAsStateWithLifecycle()
    val customDateRange by viewModel.customDateRange.collectAsStateWithLifecycle()
    val consolidatedReport by viewModel.consolidatedReport.collectAsStateWithLifecycle()
    val allSummaries by viewModel.allSummaries.collectAsStateWithLifecycle()
    val allSessions by viewModel.allSessions.collectAsStateWithLifecycle()
    val allChecklistItems by viewModel.allChecklistItems.collectAsStateWithLifecycle()
    val allCompletions by viewModel.allChecklistCompletions.collectAsStateWithLifecycle()
    val allBooks by viewModel.allBooks.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp)
            .testTag("reports_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Adjustable Duration Filter Chips (3 Days, 1 Week, 2 Weeks, 1 Month, All-Time, Custom)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(chipScrollState)
                    .testTag("period_filter_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PeriodFilter.entries.forEach { period ->
                    val selected = period == selectedPeriod
                    val chipText = if (period == PeriodFilter.CUSTOM && selected) {
                        "Custom (${consolidatedReport.totalDays}d)"
                    } else {
                        period.label
                    }

                    FilterChip(
                        selected = selected,
                        onClick = {
                            if (period == PeriodFilter.CUSTOM) {
                                showCustomDurationDialog = true
                            } else {
                                viewModel.setPeriod(period)
                            }
                        },
                        label = { Text(chipText) },
                        leadingIcon = if (period == PeriodFilter.CUSTOM) {
                            {
                                Icon(
                                    imageVector = Icons.Default.DateRange,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.testTag("filter_chip_${period.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White
                        )
                    )
                }
            }

            // Header Summary Banner
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Consolidated Report",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = consolidatedReport.rangeSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }

                    Button(
                        onClick = { showShareDialog = true },
                        modifier = Modifier.testTag("share_consolidated_report_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share", fontSize = 13.sp)
                    }
                }
            }

            // Summary Breakdown Cards
            Text(
                text = "Period Averages & Consistency",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricSummaryCard(
                    title = "Average Sleep Duration",
                    mainValue = TimerHelpers.formatMinutes(consolidatedReport.averageSleepMinutes.toLong()) + " / day",
                    subValue = "Total Logged: ${TimerHelpers.formatMinutes(consolidatedReport.totalSleepMinutes)} • ${consolidatedReport.sleepTrend.badgeLabel}",
                    icon = Icons.Default.Bedtime,
                    accentColor = Color(0xFF3F51B5)
                )

                MetricSummaryCard(
                    title = "Average Book Reading",
                    mainValue = TimerHelpers.formatMinutes(consolidatedReport.averageReadingMinutes.toLong()) + " / day",
                    subValue = "Total Logged: ${TimerHelpers.formatMinutes(consolidatedReport.totalReadingMinutes)} • ${consolidatedReport.readingTrend.badgeLabel}",
                    icon = Icons.Default.MenuBook,
                    accentColor = MaterialTheme.colorScheme.primary
                )

                // Lecture Consistency Card
                ConsistencyProgressCard(
                    title = "Prabhupada Lecture Consistency",
                    subtitle = "${consolidatedReport.lectureWatchedDays} of ${consolidatedReport.totalDays} days completed",
                    percentage = consolidatedReport.consistencyPercentage,
                    accentColor = Color(0xFF2E7D32),
                    iconContent = {
                        Icon(
                            Icons.Default.Headphones,
                            contentDescription = null,
                            tint = Color(0xFF2E7D32),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                )

                // Chanting completed at morning Consistency Card
                ConsistencyProgressCard(
                    title = "Chanting completed at morning",
                    subtitle = "${consolidatedReport.chanted16RoundsDays} of ${consolidatedReport.totalDays} days completed",
                    percentage = consolidatedReport.chantedConsistencyPercentage,
                    accentColor = Color(0xFFEF6C00),
                    iconContent = {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_japamala),
                            contentDescription = null,
                            tint = Color(0xFFEF6C00),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                )

                // Daily Todo Consistency Card
                ConsistencyProgressCard(
                    title = "Daily Todo Consistency",
                    subtitle = "Average daily todo completion across ${consolidatedReport.totalDays} days",
                    percentage = consolidatedReport.averageChecklistPercent,
                    accentColor = Color(0xFF00796B),
                    iconContent = {
                        Icon(
                            Icons.Default.FactCheck,
                            contentDescription = null,
                            tint = Color(0xFF00796B),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                )

                val mayaSub = consolidatedReport.mayaInsights.let { ins ->
                    when {
                        ins.daysSinceLastAttack == 0 -> "Attacked today • Chant attentively & take shelter"
                        ins.daysSinceLastAttack != null -> "${ins.daysSinceLastAttack}d since last attack (${ins.lastAttackDisplay})"
                        else -> "All days protected & steady"
                    }
                }
                MetricSummaryCard(
                    title = "Strong Maya Attack Days",
                    mainValue = "${consolidatedReport.mayaAttackDays} of ${consolidatedReport.totalDays} days",
                    subValue = mayaSub,
                    icon = Icons.Default.WarningAmber,
                    accentColor = if (consolidatedReport.mayaAttackDays > 0) Color(0xFFD32F2F) else Color(0xFF2E7D32)
                )
            }

            // Google Sheets Sync & External Export
            GoogleSheetsIntegrationCard(
                allSummaries = allSummaries,
                allSessions = allSessions,
                allChecklistItems = allChecklistItems,
                allCompletions = allCompletions,
                allBooks = allBooks
            )
        }
    }

    if (showCustomDurationDialog) {
        CustomDurationDialog(
            currentCustomRange = customDateRange,
            onApplyLastNDays = { days ->
                viewModel.setCustomLastNDays(days)
                showCustomDurationDialog = false
            },
            onApplyDateRange = { startKey, endKey ->
                viewModel.setCustomDateRange(startKey, endKey)
                showCustomDurationDialog = false
            },
            onDismiss = { showCustomDurationDialog = false }
        )
    }

    if (showShareDialog) {
        val shareText = viewModel.generateConsolidatedReportText(selectedPeriod)
        ShareReportDialog(
            title = "Share ${consolidatedReport.rangeSubtitle} Report",
            reportText = shareText,
            onDismiss = { showShareDialog = false }
        )
    }
}

@Composable
private fun ConsistencyProgressCard(
    title: String,
    subtitle: String,
    percentage: Int,
    accentColor: Color,
    iconContent: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        border = sectionCardBorder(),
        colors = sectionCardColors(),
        elevation = sectionCardElevation()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(accentColor.copy(alpha = 0.15f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        iconContent()
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = "$percentage%",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = accentColor
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            val progress by animateFloatAsState(
                targetValue = (percentage / 100f).coerceIn(0f, 1f),
                label = "consistency_progress"
            )
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
                color = accentColor,
                trackColor = accentColor.copy(alpha = 0.15f)
            )
        }
    }
}

@Composable
private fun MetricSummaryCard(
    title: String,
    mainValue: String,
    subValue: String,
    icon: ImageVector,
    accentColor: Color
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        border = sectionCardBorder(),
        colors = sectionCardColors(),
        elevation = sectionCardElevation()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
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
                        .background(accentColor.copy(alpha = 0.15f), CircleShape),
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
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = mainValue,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                    Text(
                        text = subValue,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
