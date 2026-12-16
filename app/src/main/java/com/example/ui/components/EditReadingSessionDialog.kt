package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.ActivitySession
import com.example.data.repository.TrackerRepository
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun EditReadingSessionDialog(
    session: ActivitySession,
    onDismiss: () -> Unit,
    onSave: (startMillis: Long, endMillis: Long?) -> Unit,
    onDelete: () -> Unit
) {
    val originallyRunning = session.endTimeMillis == null
    // Default to finishing a running session manually when the user taps edit to fix a forgotten timer
    var recordEndTimeManually by remember(session.id) { mutableStateOf(true) }
    val effectiveIsRunning = originallyRunning && !recordEndTimeManually

    val initialStartCal = remember(session.id, session.startTimeMillis) {
        Calendar.getInstance().apply { timeInMillis = session.startTimeMillis }
    }
    val initialEndCal = remember(session.id, session.endTimeMillis) {
        Calendar.getInstance().apply {
            timeInMillis = session.endTimeMillis ?: System.currentTimeMillis()
        }
    }

    var startHour by remember(session.id) { mutableIntStateOf(initialStartCal.get(Calendar.HOUR_OF_DAY)) }
    var startMinute by remember(session.id) { mutableIntStateOf(initialStartCal.get(Calendar.MINUTE)) }
    var endHour by remember(session.id) { mutableIntStateOf(initialEndCal.get(Calendar.HOUR_OF_DAY)) }
    var endMinute by remember(session.id) { mutableIntStateOf(initialEndCal.get(Calendar.MINUTE)) }
    var endDayOffset by remember(session.id) { mutableIntStateOf(0) }

    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var showDurationInput by remember { mutableStateOf(false) }
    var durationInputText by remember(session.id) {
        mutableStateOf(
            if (originallyRunning) {
                (((System.currentTimeMillis() - session.startTimeMillis).coerceAtLeast(0L)) / 60_000L).toString()
            } else {
                session.durationMinutes.toString()
            }
        )
    }

    val formattedStart by remember(startHour, startMinute) {
        derivedStateOf { formatReadingClockTime(startHour, startMinute) }
    }
    val formattedEnd by remember(endHour, endMinute) {
        derivedStateOf { formatReadingClockTime(endHour, endMinute) }
    }

    val resolvedPair by remember(session.id, startHour, startMinute, endHour, endMinute, endDayOffset, effectiveIsRunning) {
        derivedStateOf {
            val basePair = TrackerRepository.resolveEditedReadingTimestamps(
                dateKey = session.dateKey,
                isRunning = effectiveIsRunning,
                originalStartMillis = session.startTimeMillis,
                startHour = startHour,
                startMinute = startMinute,
                endHour = endHour,
                endMinute = endMinute
            )
            if (basePair.second != null && endDayOffset > 0) {
                basePair.first to (basePair.second!! + endDayOffset * 86_400_000L)
            } else {
                basePair
            }
        }
    }

    val isInvalidRange = !effectiveIsRunning && resolvedPair.second != null && resolvedPair.second!! < resolvedPair.first
    val durationMinutes = if (!effectiveIsRunning && resolvedPair.second != null && !isInvalidRange) {
        ((resolvedPair.second!! - resolvedPair.first).coerceAtLeast(0L)) / (1000L * 60L)
    } else {
        0L
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("edit_reading_session_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Edit Reading Session",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val bookSubtitle = session.bookTitle?.takeIf { it.isNotBlank() }
                        if (bookSubtitle != null) {
                            Text(
                                text = bookSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (originallyRunning) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { recordEndTimeManually = !recordEndTimeManually }
                            .testTag("edit_reading_toggle_manual_end")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Enter End Time Manually",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (recordEndTimeManually) "On (Finishes Timer)" else "Keep Running",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Start Time Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showStartPicker = true }
                        .testTag("edit_reading_start_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Start Time",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formattedStart,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Text(
                            text = "Change",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (!effectiveIsRunning) {
                    // End Time Card
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showEndPicker = true }
                            .testTag("edit_reading_end_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Stop,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "End Time",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formattedEnd,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Text(
                                text = "Change",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (isInvalidRange) {
                        Text(
                            text = "End time must be after start time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Medium
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_reading_duration_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Schedule,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Duration",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = TimerHelpers.formatMinutes(durationMinutes),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        TextButton(
                                            onClick = {
                                                durationInputText = durationMinutes.toString()
                                                showDurationInput = !showDurationInput
                                            },
                                            modifier = Modifier.testTag("edit_reading_set_duration_button")
                                        ) {
                                            Text(if (showDurationInput) "Hide" else "Set mins")
                                        }
                                    }
                                }

                                if (showDurationInput) {
                                    val parsedMins = durationInputText.trim().toLongOrNull()
                                    val validMins = parsedMins != null && parsedMins in 0L..1440L
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = durationInputText,
                                            onValueChange = { raw ->
                                                if (raw.length <= 4 && raw.all { it.isDigit() }) {
                                                    durationInputText = raw
                                                }
                                            },
                                            label = { Text("Minutes") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            isError = durationInputText.isNotEmpty() && !validMins,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("edit_reading_duration_minutes_input")
                                        )
                                        Button(
                                            onClick = {
                                                val mins = parsedMins ?: return@Button
                                                val startMs = resolvedPair.first
                                                val newEndMs = startMs + mins * 60_000L
                                                val startCalDay = Calendar.getInstance().apply { timeInMillis = startMs }
                                                val endCal = Calendar.getInstance().apply { timeInMillis = newEndMs }
                                                val dayDiff = ((endCal.get(Calendar.YEAR) - startCalDay.get(Calendar.YEAR)) * 365 +
                                                    (endCal.get(Calendar.DAY_OF_YEAR) - startCalDay.get(Calendar.DAY_OF_YEAR)))
                                                    .coerceAtLeast(0)
                                                endHour = endCal.get(Calendar.HOUR_OF_DAY)
                                                endMinute = endCal.get(Calendar.MINUTE)
                                                endDayOffset = dayDiff
                                                showDurationInput = false
                                            },
                                            enabled = validMins,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("edit_reading_apply_duration_button")
                                        ) {
                                            Text("Apply")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Action Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.testTag("edit_reading_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete", fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("edit_reading_cancel_button")
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = { onSave(resolvedPair.first, resolvedPair.second) },
                            enabled = !isInvalidRange,
                            modifier = Modifier.testTag("edit_reading_save_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save")
                        }
                    }
                }
            }
        }
    }

    if (showStartPicker) {
        ReadingEditTimePickerDialog(
            title = "Select Start Time",
            initialHour = startHour,
            initialMinute = startMinute,
            onDismiss = { showStartPicker = false },
            onTimeSelected = { h, m ->
                startHour = h
                startMinute = m
                endDayOffset = 0
                showStartPicker = false
            }
        )
    }

    if (showEndPicker && !effectiveIsRunning) {
        ReadingEditTimePickerDialog(
            title = "Select End Time",
            initialHour = endHour,
            initialMinute = endMinute,
            onDismiss = { showEndPicker = false },
            onTimeSelected = { h, m ->
                endHour = h
                endMinute = m
                endDayOffset = 0
                showEndPicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReadingEditTimePickerDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onTimeSelected: (hour: Int, minute: Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = false
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
                TimePicker(state = state)
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = { onTimeSelected(state.hour, state.minute) }) {
                        Text("OK")
                    }
                }
            }
        }
    }
}

private fun formatReadingClockTime(hour: Int, minute: Int): String {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
    }
    return SimpleDateFormat("hh:mm a", Locale.getDefault()).format(cal.time)
}
