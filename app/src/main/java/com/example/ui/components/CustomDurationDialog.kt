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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ui.viewmodel.AnalyticsHelper
import com.example.ui.viewmodel.CustomDateRange
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CustomDurationDialog(
    currentCustomRange: CustomDateRange,
    onApplyLastNDays: (Int) -> Unit,
    onApplyDateRange: (startDateKey: String, endDateKey: String) -> Unit,
    onDismiss: () -> Unit
) {
    var modeIndex by remember {
        mutableIntStateOf(
            if (currentCustomRange.startDateKey != null && currentCustomRange.endDateKey != null && currentCustomRange.lastNDays == null) {
                1
            } else {
                0
            }
        )
    }

    var daysInput by remember {
        mutableStateOf((currentCustomRange.lastNDays ?: 10).toString())
    }

    val yesterdayKey = remember {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        AnalyticsHelper.formatDateKey(cal.timeInMillis)
    }
    val defaultStartKey = remember {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -10) }
        AnalyticsHelper.formatDateKey(cal.timeInMillis)
    }

    var startDateKey by remember {
        mutableStateOf(currentCustomRange.startDateKey ?: defaultStartKey)
    }
    var endDateKey by remember {
        mutableStateOf(currentCustomRange.endDateKey ?: yesterdayKey)
    }
    var pickingStartDate by remember { mutableStateOf(false) }
    var pickingEndDate by remember { mutableStateOf(false) }

    val quickPresets = listOf(5, 10, 21, 45, 60, 90)
    val parsedDays = daysInput.toIntOrNull()?.coerceIn(1, 365)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("custom_duration_dialog"),
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = Icons.Default.DateRange,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Custom Analytics Duration",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = modeIndex == 0,
                        onClick = { modeIndex = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("custom_mode_days")
                    ) {
                        Text("Last N Days")
                    }
                    SegmentedButton(
                        selected = modeIndex == 1,
                        onClick = { modeIndex = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("custom_mode_dates")
                    ) {
                        Text("Date Range")
                    }
                }

                if (modeIndex == 0) {
                    Text(
                        text = "Pick a quick window or enter any number of days (1–365):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        quickPresets.forEach { preset ->
                            FilterChip(
                                selected = parsedDays == preset,
                                onClick = { daysInput = preset.toString() },
                                label = { Text("${preset}D") },
                                modifier = Modifier.testTag("custom_preset_${preset}d")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = daysInput,
                        onValueChange = { raw ->
                            val filtered = raw.filter { it.isDigit() }.take(3)
                            daysInput = filtered
                        },
                        label = { Text("Number of days") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        supportingText = {
                            if (parsedDays == null) {
                                Text("Enter a number from 1 to 365")
                            } else {
                                Text("Shows trends across the last $parsedDays days")
                            }
                        },
                        isError = parsedDays == null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_days_input")
                    )
                } else {
                    Text(
                        text = "Choose any start and end date to inspect your Sadhana patterns:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { pickingStartDate = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_start_date_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarToday,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Start Date")
                                }
                                Text(
                                    text = formatReadableDateKey(startDateKey),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { pickingEndDate = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_end_date_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarToday,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("End Date")
                                }
                                Text(
                                    text = formatReadableDateKey(endDateKey),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (modeIndex == 0) {
                        onApplyLastNDays(parsedDays ?: 10)
                    } else {
                        val orderedStart = minOf(startDateKey, endDateKey)
                        val orderedEnd = maxOf(startDateKey, endDateKey)
                        onApplyDateRange(orderedStart, orderedEnd)
                    }
                },
                enabled = modeIndex == 1 || parsedDays != null,
                modifier = Modifier.testTag("custom_duration_apply_button")
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )

    if (pickingStartDate) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = dateKeyToUtcPickerMillis(startDateKey)
        )
        DatePickerDialog(
            onDismissRequest = { pickingStartDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { utcMillis ->
                            startDateKey = utcPickerMillisToDateKey(utcMillis)
                        }
                        pickingStartDate = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { pickingStartDate = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (pickingEndDate) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = dateKeyToUtcPickerMillis(endDateKey)
        )
        DatePickerDialog(
            onDismissRequest = { pickingEndDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { utcMillis ->
                            endDateKey = utcPickerMillisToDateKey(utcMillis)
                        }
                        pickingEndDate = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { pickingEndDate = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

private fun formatReadableDateKey(dateKey: String): String {
    val millis = AnalyticsHelper.parseDateKeyMillis(dateKey) ?: return dateKey
    return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(millis))
}

private fun dateKeyToUtcPickerMillis(dateKey: String): Long {
    return try {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        fmt.parse(dateKey)?.time ?: System.currentTimeMillis()
    } catch (_: Exception) {
        System.currentTimeMillis()
    }
}

private fun utcPickerMillisToDateKey(utcMillis: Long): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return fmt.format(Date(utcMillis))
}
