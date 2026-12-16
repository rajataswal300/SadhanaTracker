package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import com.example.ui.theme.isAppInDarkTheme
import com.example.ui.theme.sectionCardBorder
import com.example.ui.theme.sectionCardColors
import com.example.ui.theme.sectionCardElevation
import com.example.ui.theme.sleepAccentColor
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.awareness.AwarenessPreferences
import com.example.data.awareness.NapAlarmState
import com.example.data.awareness.SmartAwarenessScheduler
import com.example.data.model.ActivitySession
import com.example.data.model.DailySummary
import com.example.ui.util.rememberSadhanaHaptics

@Composable
fun SleepSection(
    sessions: List<ActivitySession>,
    dailySummary: DailySummary?,
    activeSleepSession: ActivitySession?,
    onStartSleep: (isNightSleep: Boolean) -> Unit,
    onWakeUp: (Long) -> Unit,
    onUpdateTimes: (bedTime: String?, wakeTime: String?) -> Unit,
    onDeleteSession: (Long) -> Unit,
    isCurrentDay: Boolean = true,
    onOpenReorder: (() -> Unit)? = null,
    onOpenRetroactiveSleep: (() -> Unit)? = null,
    onOpenRetroactiveNap: (() -> Unit)? = null,
    onWakeUpWithoutTimer: (() -> Unit)? = null,
    onOpenManualBedtime: (() -> Unit)? = null,
    onUpdateSleepSessionTimes: ((sessionId: Long, startMs: Long, endMs: Long?) -> Unit)? = null,
    isNightTime: Boolean = TimerHelpers.isNightSleepWindow(System.currentTimeMillis()),
    napAlarmState: NapAlarmState = NapAlarmState(),
    currentTimeMillis: Long = System.currentTimeMillis(),
    onStartTimedNap: ((minutes: Int) -> Unit)? = null,
    onUpdateNapDuration: ((minutes: Int) -> Unit)? = null,
    onWakeUpFromAlarm: ((sessionId: Long) -> Unit)? = null,
    onSnoozeNapAlarm: (() -> Unit)? = null,
    onStopNapAlarmKeepSleeping: (() -> Unit)? = null,
    initialEditSessionId: Long? = null,
    onConsumeInitialEditSession: (() -> Unit)? = null
) {
    val haptics = rememberSadhanaHaptics()
    val isDark = isAppInDarkTheme()
    val sleepAccent = sleepAccentColor()
    val sleepSessions = remember(sessions) { sessions.filter { it.activityType == "SLEEP" } }
    val totalSleepMinutes = remember(sleepSessions) { sleepSessions.sumOf { it.durationMinutes } }

    var editingSession by remember { mutableStateOf<ActivitySession?>(null) }
    var editInitialRecordEndTime by remember { mutableStateOf(false) }
    var showManualBedtimeDialog by remember { mutableStateOf(false) }
    var showCustomizeNapDialog by remember { mutableStateOf(false) }

    LaunchedEffect(initialEditSessionId, activeSleepSession, sleepSessions) {
        if (initialEditSessionId != null && initialEditSessionId > 0L) {
            val matched = activeSleepSession?.takeIf { it.id == initialEditSessionId }
                ?: sleepSessions.firstOrNull { it.id == initialEditSessionId }
            if (matched != null) {
                editInitialRecordEndTime = matched.endTimeMillis == null
                editingSession = matched
                onConsumeInitialEditSession?.invoke()
            }
        }
    }

    val sleepStatus = remember(sessions, dailySummary, activeSleepSession, isCurrentDay) {
        resolveEffectiveSleepStatus(
            sessions = sessions,
            dailySummary = dailySummary,
            activeSleepSession = activeSleepSession,
            isCurrentDay = isCurrentDay
        )
    }
    val isBedMissing = sleepStatus.isBedMissing
    val isWakeMissing = sleepStatus.isWakeMissing
    val isAnySleepTimeMissing = sleepStatus.isAnySleepTimeMissing

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sleep_section_card"),
        shape = RoundedCornerShape(20.dp),
        border = sectionCardBorder(),
        colors = sectionCardColors(),
        elevation = sectionCardElevation()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(sleepAccent.copy(alpha = if (isDark) 0.2f else 0.15f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bedtime,
                            contentDescription = null,
                            tint = sleepAccent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Sleep & Rest",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Total Sleep in Day",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .background(
                                color = sleepAccent.copy(alpha = if (isDark) 0.18f else 0.12f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = TimerHelpers.formatMinutes(totalSleepMinutes),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = sleepAccent
                        )
                    }

                    if (onOpenReorder != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = onOpenReorder,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("reorder_handle_sleep")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DragIndicator,
                                contentDescription = "Rearrange Sections",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Prominent banner if yesterday's sleep or today's wakeup time is missing
            if (isAnySleepTimeMissing) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("missing_sleep_details_banner")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Bedtime,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Sleep Details Missing for Today",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when {
                                isBedMissing && isWakeMissing -> "Yesterday night sleep time and today morning wake-up time are not recorded."
                                isBedMissing -> "Yesterday night sleep time was missed. Please record when you went to bed."
                                else -> "Today morning wake-up time is not recorded. Tap Wake Up or enter your wake-up time."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isBedMissing) {
                                FilledTonalButton(
                                    onClick = {
                                        haptics.buttonClick()
                                        onOpenManualBedtime?.invoke() ?: run { showManualBedtimeDialog = true }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("banner_enter_bedtime_button"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.NightsStay, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Enter Bedtime", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            if (isWakeMissing && onWakeUpWithoutTimer != null) {
                                Button(
                                    onClick = {
                                        haptics.timerAction()
                                        onWakeUpWithoutTimer()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("banner_wakeup_now_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF28357A)),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.WbSunny, contentDescription = null, tint = Color(0xFFF7F1E8), modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Wake Up Now", fontSize = 12.sp, color = Color(0xFFF7F1E8), fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        if (isBedMissing && isWakeMissing && onOpenRetroactiveSleep != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = {
                                        haptics.buttonClick()
                                        onOpenRetroactiveSleep()
                                    },
                                    modifier = Modifier.testTag("banner_record_both_button")
                                ) {
                                    Text("Record Both Times With Picker", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            } else if (
                isCurrentDay &&
                totalSleepMinutes == 0L &&
                activeSleepSession == null &&
                sleepSessions.isEmpty() &&
                dailySummary?.bedTimePreviousNight.isNullOrBlank() &&
                dailySummary?.wakeUpTime.isNullOrBlank() &&
                onOpenRetroactiveSleep != null
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenRetroactiveSleep() }
                        .testTag("prompt_retroactive_sleep_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bedtime,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Forgot to start sleep timer? Record times",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = "Record",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Tracked Sleep List (shown cleanly above the bottom Start/Log controls)
            if (sleepSessions.isNotEmpty()) {
                Text(
                    text = "Tracked Sleep (${sleepSessions.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("tracked_sleep_heading")
                )
                Spacer(modifier = Modifier.height(6.dp))

                sleepSessions.forEach { session ->
                    val isNap = session.subType == "NAP" || session.subType == "DAY_NAP"
                    val label = if (isNap) "Daytime Nap" else "Yesterday Night Sleep"
                    val startStr = TimerHelpers.formatTime(session.startTimeMillis)
                    val endStr = session.endTimeMillis?.let { TimerHelpers.formatTime(it) } ?: "In Progress"
                    val durStr = if (session.isRunning) "Running..." else TimerHelpers.formatMinutes(session.durationMinutes)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "•",
                                color = sleepAccent,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                            Text(
                                text = "$label: $startStr - $endStr",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = durStr,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = sleepAccent
                            )
                            IconButton(
                                onClick = {
                                    haptics.buttonClick()
                                    editInitialRecordEndTime = false
                                    editingSession = session
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("edit_sleep_session_${session.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit $label session",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Active Nap Stale Missing End-Time Flag (>= 2 hours) & Timed Nap Alarm Status
            val activeIsNap = activeSleepSession != null &&
                (activeSleepSession.subType == "NAP" || activeSleepSession.subType == "DAY_NAP")
            val activeNapElapsedMs = activeSleepSession?.let { (currentTimeMillis - it.startTimeMillis).coerceAtLeast(0L) } ?: 0L
            val isStaleMissingNapEnd = activeIsNap && activeNapElapsedMs >= SmartAwarenessScheduler.STALE_NAP_THRESHOLD_MS

            if (activeIsNap && activeSleepSession != null && isStaleMissingNapEnd) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stale_nap_missing_end_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Nap End Time Missing (${TimerHelpers.formatMinutes(activeNapElapsedMs / 60_000L)} elapsed)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Text(
                            text = "Nap started at ${TimerHelpers.formatTime(activeSleepSession.startTimeMillis)} has been running for over 2 hours. Enter your nap end time manually or wake up now.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    haptics.buttonClick()
                                    editInitialRecordEndTime = true
                                    editingSession = activeSleepSession
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stale_nap_enter_end_time_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Enter End Time", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = {
                                    haptics.timerAction()
                                    onWakeUpFromAlarm?.invoke(activeSleepSession.id) ?: onWakeUp(activeSleepSession.id)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stale_nap_wake_up_now_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF28357A)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.WbSunny, contentDescription = null, tint = Color(0xFFF7F1E8), modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Wake Up Now", fontSize = 12.sp, color = Color(0xFFF7F1E8), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (activeIsNap && activeSleepSession != null) {
                val matchesActiveSession = napAlarmState.activeSessionId <= 0L || napAlarmState.activeSessionId == activeSleepSession.id
                if (napAlarmState.isRinging && matchesActiveSession) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF1A237E),
                        border = BorderStroke(1.dp, Color(0xFFF7F1E8).copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("in_app_nap_alarm_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Alarm,
                                    contentDescription = "Nap Alarm Ringing",
                                    tint = Color(0xFFF7F1E8),
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Nap Alarm Ringing!",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFF7F1E8)
                                    )
                                    Text(
                                        text = "Press Volume Up/Down to quiet sound & re-ring in 10 min",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFF7F1E8).copy(alpha = 0.85f)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        haptics.timerAction()
                                        onWakeUpFromAlarm?.invoke(activeSleepSession.id) ?: onWakeUp(activeSleepSession.id)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("nap_alarm_wake_up_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFFF7F1E8),
                                        contentColor = Color(0xFF1A237E)
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Wake Up", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                FilledTonalButton(
                                    onClick = {
                                        haptics.buttonClick()
                                        onSnoozeNapAlarm?.invoke()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("nap_alarm_snooze_button"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Snooze 10m", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    haptics.buttonClick()
                                    onStopNapAlarmKeepSleeping?.invoke()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("nap_alarm_stop_alarm_button"),
                                border = BorderStroke(1.dp, Color(0xFFF7F1E8).copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF7F1E8)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.NotificationsOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stop Alarm (Keep Nap Running)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                } else if (napAlarmState.hasScheduledAlarm && napAlarmState.activeSessionId == activeSleepSession.id) {
                    val remainingMs = (napAlarmState.alarmTriggerAtMillis - currentTimeMillis).coerceAtLeast(0L)
                    val targetStr = TimerHelpers.formatTime(napAlarmState.alarmTriggerAtMillis)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("nap_alarm_countdown_card")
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
                                    imageVector = if (napAlarmState.isSnoozed) Icons.Default.Snooze else Icons.Default.Alarm,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = if (napAlarmState.isSnoozed) "Snoozed • Alarm at $targetStr" else "Nap Alarm at $targetStr",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "Rings in ${TimerHelpers.formatElapsed(remainingMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    haptics.buttonClick()
                                    onStopNapAlarmKeepSleeping?.invoke()
                                },
                                modifier = Modifier.testTag("nap_countdown_stop_alarm_button")
                            ) {
                                Text("Stop Alarm", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                } else if (napAlarmState.isAlarmStoppedKeepSleeping && napAlarmState.activeSessionId == activeSleepSession.id) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("nap_alarm_stopped_keep_sleeping_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Alarm stopped — nap timer continuing. Tap Waking Up when ready.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            // Bottom Action Controls (Start Nap / Start Night Sleep & Customizable Timed Nap anchored at card footer)
            if (activeSleepSession != null) {
                Button(
                    onClick = {
                        haptics.timerAction()
                        onWakeUp(activeSleepSession.id)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("wake_up_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF28357A),
                        contentColor = Color(0xFFF7F1E8)
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.WbSunny, contentDescription = null, tint = Color(0xFFF7F1E8))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Waking Up (End Sleep)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color(0xFFF7F1E8)
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Wake Up button available even if timer wasn't started previous night
                    if (isCurrentDay && isWakeMissing && onWakeUpWithoutTimer != null) {
                        Button(
                            onClick = {
                                haptics.timerAction()
                                onWakeUpWithoutTimer()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("wake_up_without_timer_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF28357A),
                                contentColor = Color(0xFFF7F1E8)
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.WbSunny, contentDescription = null, tint = Color(0xFFF7F1E8))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Wake Up (Timer wasn't started)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = Color(0xFFF7F1E8)
                            )
                        }
                    }

                    if (isNightTime) {
                        Button(
                            onClick = {
                                haptics.timerAction()
                                onStartSleep(true)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("start_night_sleep_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF42529C),
                                contentColor = Color(0xFFF7F1E8),
                                disabledContainerColor = Color(0xFF42529C).copy(alpha = 0.38f),
                                disabledContentColor = Color(0xFFF7F1E8).copy(alpha = 0.5f)
                            ),
                            shape = RoundedCornerShape(14.dp),
                            enabled = isCurrentDay
                        ) {
                            Icon(
                                imageVector = Icons.Default.NightsStay,
                                contentDescription = null,
                                tint = Color(0xFFF7F1E8),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Start Night Sleep",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color(0xFFF7F1E8)
                            )
                        }
                    } else {
                        FilledTonalButton(
                            onClick = {
                                haptics.timerAction()
                                onStartSleep(false)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("start_nap_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            enabled = isCurrentDay
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Start Nap",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }

                    if (onStartTimedNap != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    haptics.timerAction()
                                    onStartTimedNap(napAlarmState.napDurationMinutes)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("start_timed_nap_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                enabled = isCurrentDay
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Alarm,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Start ${napAlarmState.napDurationMinutes} mins nap",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }

                            FilledTonalIconButton(
                                onClick = {
                                    haptics.buttonClick()
                                    showCustomizeNapDialog = true
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("customize_nap_duration_button"),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                enabled = isCurrentDay
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "Customize nap timer minutes",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Helper chips for missed sleep/nap
                    if (isCurrentDay) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isBedMissing) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            haptics.buttonClick()
                                            onOpenManualBedtime?.invoke() ?: run { showManualBedtimeDialog = true }
                                        }
                                        .testTag("enter_yesterday_bedtime_chip")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.NightsStay,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Enter Yesterday Bedtime",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }

                            if (onOpenRetroactiveNap != null) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            haptics.buttonClick()
                                            onOpenRetroactiveNap()
                                        }
                                        .testTag("log_missed_nap_chip")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Forgot Nap? + Log Nap",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!isCurrentDay) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (onOpenRetroactiveSleep != null) {
                                OutlinedButton(
                                    onClick = {
                                        haptics.buttonClick()
                                        onOpenRetroactiveSleep()
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.NightsStay, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("+ Log Night Sleep", fontSize = 11.sp, maxLines = 1)
                                }
                            }
                            if (onOpenRetroactiveNap != null) {
                                OutlinedButton(
                                    onClick = {
                                        haptics.buttonClick()
                                        onOpenRetroactiveNap()
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("+ Log Day Nap", fontSize = 11.sp, maxLines = 1)
                                }
                            }
                        }
                        Text(
                            text = "Live sleep timers run on Today; past dates support picker entry",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }

    editingSession?.let { targetSession ->
        EditSleepSessionDialog(
            session = targetSession,
            onDismiss = {
                editingSession = null
                editInitialRecordEndTime = false
            },
            onSave = { startMs, endMs ->
                onUpdateSleepSessionTimes?.invoke(targetSession.id, startMs, endMs)
                editingSession = null
                editInitialRecordEndTime = false
            },
            onDelete = {
                onDeleteSession(targetSession.id)
                editingSession = null
                editInitialRecordEndTime = false
            },
            initialRecordEndTimeForRunning = editInitialRecordEndTime
        )
    }

    if (showManualBedtimeDialog) {
        ManualBedtimeDialog(
            onDismiss = { showManualBedtimeDialog = false },
            onSaveBedtime = { bedStr ->
                onUpdateTimes(bedStr, dailySummary?.wakeUpTime)
                showManualBedtimeDialog = false
            }
        )
    }

    if (showCustomizeNapDialog) {
        CustomizeNapDurationDialog(
            currentMinutes = napAlarmState.napDurationMinutes,
            onDismiss = { showCustomizeNapDialog = false },
            onSave = { minutes ->
                onUpdateNapDuration?.invoke(minutes)
                showCustomizeNapDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomizeNapDurationDialog(
    currentMinutes: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    var minutesInput by remember(currentMinutes) { mutableStateOf(currentMinutes.toString()) }
    val parsedMinutes = minutesInput.trim().toIntOrNull()
    val isValid = parsedMinutes != null &&
        parsedMinutes in AwarenessPreferences.MIN_NAP_DURATION_MINUTES..AwarenessPreferences.MAX_NAP_DURATION_MINUTES

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("customize_nap_duration_dialog"),
        title = {
            Text(
                text = "Customize Nap Timer",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Choose default minutes for your quick nap timer button. This preference is saved for future naps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(10, 15, 20, 25, 30, 45, 60).forEach { preset ->
                        FilterChip(
                            selected = parsedMinutes == preset,
                            onClick = { minutesInput = preset.toString() },
                            label = { Text("${preset}m") },
                            modifier = Modifier.testTag("customize_nap_preset_$preset")
                        )
                    }
                }

                OutlinedTextField(
                    value = minutesInput,
                    onValueChange = { raw ->
                        if (raw.length <= 3 && raw.all { it.isDigit() }) {
                            minutesInput = raw
                        }
                    },
                    label = { Text("Minutes (1 - 240)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = minutesInput.isNotEmpty() && !isValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customize_nap_minutes_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { parsedMinutes?.let(onSave) },
                enabled = isValid,
                modifier = Modifier.testTag("customize_nap_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("customize_nap_cancel_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

internal data class EffectiveSleepStatus(
    val effectiveBedTime: String?,
    val effectiveWakeTime: String?,
    val isBedMissing: Boolean,
    val isWakeMissing: Boolean,
    val isAnySleepTimeMissing: Boolean
)

internal fun resolveEffectiveSleepStatus(
    sessions: List<ActivitySession>,
    dailySummary: DailySummary?,
    activeSleepSession: ActivitySession?,
    isCurrentDay: Boolean
): EffectiveSleepStatus {
    val sleepSessions = sessions.filter { it.activityType == "SLEEP" }
    val nightSleepSessions = sleepSessions.filter { it.subType != "NAP" && it.subType != "DAY_NAP" }
    val latestNightSleep = nightSleepSessions.maxByOrNull { it.endTimeMillis ?: it.startTimeMillis }
    val completedNightSleep = nightSleepSessions
        .filter { !it.isRunning && it.endTimeMillis != null }
        .maxByOrNull { it.endTimeMillis ?: it.startTimeMillis }

    val effectiveBedTime = dailySummary?.bedTimePreviousNight?.takeIf { it.isNotBlank() }
        ?: activeSleepSession?.takeIf { it.subType == "NIGHT_SLEEP" }?.let { TimerHelpers.formatTime(it.startTimeMillis) }
        ?: latestNightSleep?.let { TimerHelpers.formatTime(it.startTimeMillis) }

    val effectiveWakeTime = dailySummary?.wakeUpTime?.takeIf { it.isNotBlank() }
        ?: completedNightSleep?.endTimeMillis?.let { TimerHelpers.formatTime(it) }

    val isBedMissing = effectiveBedTime.isNullOrBlank()
    val isWakeMissing = effectiveWakeTime.isNullOrBlank() && activeSleepSession == null
    val isAnySleepTimeMissing = isCurrentDay && activeSleepSession == null && (isBedMissing || isWakeMissing)

    return EffectiveSleepStatus(
        effectiveBedTime = effectiveBedTime,
        effectiveWakeTime = effectiveWakeTime,
        isBedMissing = isBedMissing,
        isWakeMissing = isWakeMissing,
        isAnySleepTimeMissing = isAnySleepTimeMissing
    )
}

