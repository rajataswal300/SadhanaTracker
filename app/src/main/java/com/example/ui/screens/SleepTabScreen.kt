package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ActivitySession
import com.example.data.model.DailySummary
import com.example.ui.components.CollapsibleTrendsPanel
import com.example.ui.components.DailyContextHeader
import com.example.ui.components.DurationFilterStrip
import com.example.ui.components.SleepDurationTrendChartCard
import com.example.ui.components.SleepSchedulePatternCard
import com.example.ui.components.SleepSection
import com.example.ui.components.TimerHelpers
import com.example.ui.components.TopicKpiTile
import com.example.ui.viewmodel.DailyTrackerViewModel
import kotlinx.coroutines.launch

@Composable
fun SleepTabScreen(
    viewModel: DailyTrackerViewModel,
    selectedDateKey: String,
    sessions: List<ActivitySession>,
    activeSessions: List<ActivitySession>,
    dailySummary: DailySummary?,
    onOpenRetroactiveSleep: ((String) -> Unit)? = null,
    onOpenRetroactiveNap: ((String) -> Unit)? = null,
    onOpenAccountSheet: (() -> Unit)? = null
) {
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val isNightSleepWindow by viewModel.isNightSleepWindow.collectAsStateWithLifecycle()
    val consolidatedReport by viewModel.consolidatedReport.collectAsStateWithLifecycle()

    val activeSleepSession = remember(activeSessions) { activeSessions.find { it.activityType == "SLEEP" } }
    val isToday = remember(selectedDateKey) { viewModel.isToday(selectedDateKey) }
    val displayDate = remember(selectedDateKey) { viewModel.formatDisplayDate(selectedDateKey) }
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    val scrollToTop: () -> Unit = remember(scrollState) {
        { coroutineScope.launch { scrollState.animateScrollTo(0) } }
    }

    LaunchedEffect(selectedDateKey) {
        if (!isToday) {
            viewModel.jumpToToday()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp)
            .testTag("sleep_tab_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            DailyContextHeader(
                displayDate = displayDate,
                isToday = isToday,
                isSignedIn = currentUser != null,
                userDisplayLabel = currentUser?.displayName ?: currentUser?.email,
                activeSessions = activeSessions,
                tickerTimeFlow = viewModel.currentTickerTimeMillis,
                onNavigateDate = { viewModel.navigateDate(it) },
                onJumpToToday = { viewModel.jumpToToday() },
                onStopSession = { viewModel.stopSession(it) },
                onOpenAccountSheet = onOpenAccountSheet,
                showDateSelector = false
            )

            SleepSection(
                sessions = sessions,
                dailySummary = dailySummary,
                activeSleepSession = activeSleepSession,
                onStartSleep = { isNight ->
                    viewModel.startSleepSession(isNight)
                    scrollToTop()
                },
                onWakeUp = { id -> viewModel.stopSession(id) },
                onUpdateTimes = { bed, wake -> viewModel.updateBedAndWakeTimes(bed, wake) },
                onDeleteSession = { id -> viewModel.deleteSession(id) },
                isCurrentDay = isToday,
                onOpenRetroactiveSleep = onOpenRetroactiveSleep?.let { cb -> { cb(selectedDateKey) } },
                onOpenRetroactiveNap = onOpenRetroactiveNap?.let { cb -> { cb(selectedDateKey) } },
                onWakeUpWithoutTimer = {
                    viewModel.recordWakeUpWithoutTimer(selectedDateKey) { _, isBedMissing ->
                        if (isBedMissing && onOpenRetroactiveSleep != null) {
                            onOpenRetroactiveSleep(selectedDateKey)
                        }
                    }
                },
                onUpdateSleepSessionTimes = { sessionId, startMs, endMs ->
                    viewModel.updateSleepSessionTimes(sessionId, startMs, endMs)
                },
                isNightTime = isNightSleepWindow
            )

            CollapsibleTrendsPanel(
                title = "Sleep Trends & Schedule",
                summaryText = "Avg ${TimerHelpers.formatMinutes(consolidatedReport.averageSleepMinutes.toLong())}/day • Tap to view analytics",
                icon = Icons.Default.Insights,
                accentColor = Color(0xFF3F51B5),
                testTag = "sleep_trends_panel",
                initialExpanded = false
            ) {
                DurationFilterStrip(
                    viewModel = viewModel,
                    totalDaysCount = consolidatedReport.totalDays
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TopicKpiTile(
                        value = TimerHelpers.formatMinutes(consolidatedReport.averageSleepMinutes.toLong()),
                        label = "Avg Sleep / day",
                        accentColor = Color(0xFF3F51B5),
                        modifier = Modifier.weight(1f)
                    )
                    TopicKpiTile(
                        value = TimerHelpers.formatMinutes(consolidatedReport.averageNightSleepMinutes.toLong()),
                        label = "Avg Night Sleep",
                        accentColor = Color(0xFF5E35B1),
                        modifier = Modifier.weight(1f)
                    )
                    TopicKpiTile(
                        value = TimerHelpers.formatMinutes(consolidatedReport.averageNapMinutes.toLong()),
                        label = "Avg Day Nap",
                        accentColor = Color(0xFF00ACC1),
                        modifier = Modifier.weight(1f)
                    )
                }

                SleepDurationTrendChartCard(report = consolidatedReport)
                SleepSchedulePatternCard(report = consolidatedReport)
            }
        }
    }
}
