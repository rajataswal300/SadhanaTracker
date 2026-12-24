package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ActivitySession
import com.example.data.model.DailySummary
import com.example.data.model.SubScreenAlignment
import com.example.data.model.SubScreenKey
import com.example.ui.components.AlignableSubScreenLayout
import com.example.ui.components.CollapsibleTrendsPanel
import com.example.ui.components.DailyContextHeader
import com.example.ui.components.DurationFilterStrip
import com.example.ui.components.RetroactiveSleepDialog
import com.example.ui.components.SleepDurationTrendChartCard
import com.example.ui.components.SleepSchedulePatternCard
import com.example.ui.components.SleepSection
import com.example.ui.components.TimerHelpers
import com.example.ui.components.TopicKpiTile
import com.example.ui.theme.bedtimeAccentColor
import com.example.ui.theme.napAccentColor
import com.example.ui.theme.sleepAccentColor
import com.example.ui.viewmodel.AnalyticsHelper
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
    onOpenAccountSheet: (() -> Unit)? = null,
    initialEditNapSessionId: Long? = null,
    onConsumeInitialEditNapSession: (() -> Unit)? = null,
    onTriggerPriorityAction: (() -> Unit)? = null
) {
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val isNightSleepWindow by viewModel.isNightSleepWindow.collectAsStateWithLifecycle()
    val consolidatedReport by viewModel.consolidatedReport.collectAsStateWithLifecycle()
    val napAlarmState by viewModel.napAlarmState.collectAsStateWithLifecycle()
    val currentTickerTimeMillis by viewModel.currentTickerTimeMillis.collectAsStateWithLifecycle()
    val subScreenAlignments by viewModel.subScreenAlignments.collectAsStateWithLifecycle()
    val dismissedMissedSleepDates by viewModel.dismissedMissedSleepDates.collectAsStateWithLifecycle()
    val alignment = subScreenAlignments[SubScreenKey.SLEEP] ?: SubScreenAlignment.DEFAULT
    var isTrendsExpanded by remember { mutableStateOf(false) }
    var showMissedSleepPicker by remember { mutableStateOf(false) }
    var localRetroactiveDateKey by remember { mutableStateOf<String?>(null) }

    val activeSleepSession = remember(activeSessions) { activeSessions.find { it.activityType == "SLEEP" } }
    val isToday = remember(selectedDateKey) { viewModel.isToday(selectedDateKey) }
    val todayKey = remember(selectedDateKey, currentTickerTimeMillis) {
        AnalyticsHelper.formatDateKey(currentTickerTimeMillis)
    }
    val missedSleepDates = remember(consolidatedReport.dailyItems, todayKey, dismissedMissedSleepDates) {
        consolidatedReport.dailyItems
            .filter { it.dateKey < todayKey && it.sleepMinutes == 0L && it.dateKey !in dismissedMissedSleepDates }
            .map { it.dateKey }
            .asReversed()
    }
    val openRetroactiveForDate: (String) -> Unit = { dateKey ->
        if (onOpenRetroactiveSleep != null) {
            onOpenRetroactiveSleep(dateKey)
        } else {
            localRetroactiveDateKey = dateKey
        }
    }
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

    AlignableSubScreenLayout(
        alignment = alignment,
        isTrendsExpanded = isTrendsExpanded,
        onCycleAlignment = { viewModel.cycleSubScreenAlignment(SubScreenKey.SLEEP) },
        screenTestTag = "sleep_tab_screen",
        onTriggerPriorityAction = onTriggerPriorityAction,
        scrollState = scrollState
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
                isNightTime = isNightSleepWindow,
                napAlarmState = napAlarmState,
                currentTimeMillis = currentTickerTimeMillis,
                onStartTimedNap = { minutes ->
                    viewModel.startTimedNapSession(minutes)
                    scrollToTop()
                },
                onUpdateNapDuration = { minutes ->
                    viewModel.updateNapDurationMinutes(minutes)
                },
                onWakeUpFromAlarm = { id ->
                    viewModel.wakeUpFromNapAlarm(id)
                },
                onSnoozeNapAlarm = {
                    viewModel.snoozeNapAlarm()
                },
                onStopNapAlarmKeepSleeping = {
                    viewModel.stopNapAlarmKeepSleeping()
                },
                initialEditSessionId = initialEditNapSessionId,
                onConsumeInitialEditSession = onConsumeInitialEditNapSession
            )

            if (missedSleepDates.isNotEmpty()) {
                val sleepAccent = sleepAccentColor()
                val missedCount = missedSleepDates.size
                val summaryLabel = if (missedCount == 1) {
                    "1 unlogged day (${AnalyticsHelper.formatMissedSleepDateLabel(missedSleepDates.first(), todayKey)})"
                } else {
                    "$missedCount unlogged sleep days in period"
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("sleep_quick_backfill_shortcut")
                        .clickable(onClickLabel = "Quick backfill missed sleep") {
                            if (missedCount == 1) {
                                openRetroactiveForDate(missedSleepDates.first())
                            } else {
                                showMissedSleepPicker = true
                            }
                        },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, sleepAccent.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = sleepAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = summaryLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Quick backfill",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = sleepAccent
                        )
                        IconButton(
                            onClick = { viewModel.dismissAllMissedSleepDates(missedSleepDates) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("sleep_quick_backfill_dismiss_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss unlogged sleep reminders",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            val sleepAccent = sleepAccentColor()
            val bedtimeAccent = bedtimeAccentColor()
            val napAccent = napAccentColor()
            CollapsibleTrendsPanel(
                title = "Momentum & Trends",
                summaryText = "Avg ${TimerHelpers.formatMinutes(consolidatedReport.averageSleepMinutes.toLong())}/day • ${consolidatedReport.loggedSleepDays} of ${consolidatedReport.totalDays} days logged",
                icon = Icons.Default.Insights,
                accentColor = sleepAccent,
                testTag = "sleep_trends_panel",
                initialExpanded = false,
                onExpandedChange = { isTrendsExpanded = it }
            ) {
                DurationFilterStrip(
                    viewModel = viewModel,
                    totalDaysCount = consolidatedReport.totalDays
                )

                Text(
                    text = "Averages based on ${consolidatedReport.loggedSleepDays} of ${consolidatedReport.totalDays} days with logged sleep",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("sleep_logged_days_caption")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TopicKpiTile(
                        value = TimerHelpers.formatMinutes(consolidatedReport.averageSleepMinutes.toLong()),
                        label = "Avg Sleep / day",
                        accentColor = sleepAccent,
                        modifier = Modifier.weight(1f)
                    )
                    TopicKpiTile(
                        value = TimerHelpers.formatMinutes(consolidatedReport.averageNightSleepMinutes.toLong()),
                        label = "Avg Night Sleep",
                        accentColor = bedtimeAccent,
                        modifier = Modifier.weight(1f)
                    )
                    TopicKpiTile(
                        value = TimerHelpers.formatMinutes(consolidatedReport.averageNapMinutes.toLong()),
                        label = "Avg Day Nap",
                        accentColor = napAccent,
                        modifier = Modifier.weight(1f)
                    )
                }

                SleepDurationTrendChartCard(
                    report = consolidatedReport,
                    onLogMissedDate = openRetroactiveForDate
                )
                SleepSchedulePatternCard(report = consolidatedReport)
            }
    }

    if (showMissedSleepPicker && missedSleepDates.isNotEmpty()) {
        val sleepAccent = sleepAccentColor()
        AlertDialog(
            onDismissRequest = { showMissedSleepPicker = false },
            modifier = Modifier.testTag("missed_sleep_picker_dialog"),
            title = {
                Text(
                    text = "Log Missed Sleep",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Select an unlogged night to add your sleep entry, or skip reminders:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        missedSleepDates.forEach { missedDateKey ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("missed_sleep_date_$missedDateKey")
                                        .clickable(onClickLabel = "Log sleep for $missedDateKey") {
                                            showMissedSleepPicker = false
                                            openRetroactiveForDate(missedDateKey)
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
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
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Bedtime,
                                                contentDescription = null,
                                                tint = sleepAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = AnalyticsHelper.formatMissedSleepDateLabel(missedDateKey, todayKey),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        Text(
                                            text = "Log",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = sleepAccent
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        viewModel.dismissMissedSleepDate(missedDateKey)
                                        if (missedSleepDates.size <= 1) {
                                            showMissedSleepPicker = false
                                        }
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("missed_sleep_skip_$missedDateKey")
                                ) {
                                    Text("Skip")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.dismissAllMissedSleepDates(missedSleepDates)
                        showMissedSleepPicker = false
                    },
                    modifier = Modifier.testTag("missed_sleep_skip_all_button")
                ) {
                    Text("Skip All")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showMissedSleepPicker = false },
                    modifier = Modifier.testTag("missed_sleep_picker_close_button")
                ) {
                    Text("Close")
                }
            }
        )
    }

    localRetroactiveDateKey?.let { targetDate ->
        RetroactiveSleepDialog(
            dateKey = targetDate,
            onDismiss = { localRetroactiveDateKey = null },
            onSaveSleep = { bed, wake, dur, startMs, endMs ->
                viewModel.recordRetroactiveSleep(
                    dateKey = targetDate,
                    bedTime = bed,
                    wakeTime = wake,
                    durationMinutes = dur,
                    startMillis = startMs,
                    endMillis = endMs
                )
                localRetroactiveDateKey = null
            }
        )
    }
}
