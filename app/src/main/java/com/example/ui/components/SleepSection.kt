package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import com.example.ui.theme.sectionCardBorder
import com.example.ui.theme.sectionCardColors
import com.example.ui.theme.sectionCardElevation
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    isNightTime: Boolean = TimerHelpers.isNightSleepWindow(System.currentTimeMillis())
) {
    val haptics = rememberSadhanaHaptics()
    val sleepSessions = remember(sessions) { sessions.filter { it.activityType == "SLEEP" } }
    val totalSleepMinutes = remember(sleepSessions) { sleepSessions.sumOf { it.durationMinutes } }

    var editingSession by remember { mutableStateOf<ActivitySession?>(null) }
    var showManualBedtimeDialog by remember { mutableStateOf(false) }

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
                            .background(Color(0xFF3F51B5).copy(alpha = 0.15f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bedtime,
                            contentDescription = null,
                            tint = Color(0xFF3F51B5),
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
                                color = Color(0xFF3F51B5).copy(alpha = 0.12f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = TimerHelpers.formatMinutes(totalSleepMinutes),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF3F51B5)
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
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A237E)),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.WbSunny, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Wake Up Now", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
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
                                color = Color(0xFF3F51B5),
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
                                color = Color(0xFF3F51B5)
                            )
                            IconButton(
                                onClick = {
                                    haptics.buttonClick()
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

            // Bottom Action Controls (Start Nap / Start Night Sleep & Forgot Nap anchored at card footer)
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
                        containerColor = Color(0xFF1A237E),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.WbSunny, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Waking Up (End Sleep)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color.White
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
                                containerColor = Color(0xFF1A237E),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.WbSunny, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Wake Up (Timer wasn't started)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = Color.White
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
                                containerColor = Color(0xFF3F51B5),
                                contentColor = Color.White,
                                disabledContainerColor = Color(0xFF3F51B5).copy(alpha = 0.38f),
                                disabledContentColor = Color.White.copy(alpha = 0.5f)
                            ),
                            shape = RoundedCornerShape(14.dp),
                            enabled = isCurrentDay
                        ) {
                            Icon(
                                imageVector = Icons.Default.NightsStay,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Start Night Sleep",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color.White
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
            onDismiss = { editingSession = null },
            onSave = { startMs, endMs ->
                onUpdateSleepSessionTimes?.invoke(targetSession.id, startMs, endMs)
                editingSession = null
            },
            onDelete = {
                onDeleteSession(targetSession.id)
                editingSession = null
            }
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

