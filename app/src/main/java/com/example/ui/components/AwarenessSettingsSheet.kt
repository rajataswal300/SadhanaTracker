package com.example.ui.components

import android.Manifest
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.awareness.AwarenessPreferences
import com.example.data.awareness.NotificationHelper
import com.example.data.awareness.PendingSadhanaItem
import com.example.data.awareness.SmartAwarenessScheduler
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AwarenessSettingsSheet(
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { AwarenessPreferences(context) }

    var sleepReminderEnabled by remember { mutableStateOf(prefs.isSleepReminderEnabled) }
    var missedSleepPromptEnabled by remember { mutableStateOf(prefs.isMissedSleepPromptEnabled) }
    var sadhanaRemindersEnabled by remember { mutableStateOf(prefs.isSadhanaRemindersEnabled) }
    var callAwarenessEnabled by remember { mutableStateOf(prefs.isCallAwarenessEnabled) }

    var typicalBedtimeStr by remember { mutableStateOf("9:40 PM") }
    var typicalWakeupStr by remember { mutableStateOf("4:30 AM") }

    var hasNotificationPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }

    // Permission launcher for POST_NOTIFICATIONS & READ_PHONE_STATE
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasNotificationPermission = NotificationHelper.hasNotificationPermission(context)
        val notifGranted = results[Manifest.permission.POST_NOTIFICATIONS] ?: true
        val phoneGranted = results[Manifest.permission.READ_PHONE_STATE] ?: false

        if (notifGranted) {
            Toast.makeText(context, "Notification permission granted!", Toast.LENGTH_SHORT).show()
        }
        if (phoneGranted) {
            Toast.makeText(context, "Phone call awareness enabled!", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        val (bH, bM) = SmartAwarenessScheduler.calculateTypicalBedtime(context)
        val (wH, wM) = SmartAwarenessScheduler.calculateTypicalWakeupTime(context)

        val calB = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, bH); set(Calendar.MINUTE, bM) }
        val calW = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, wH); set(Calendar.MINUTE, wM) }

        val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        typicalBedtimeStr = fmt.format(calB.time)
        typicalWakeupStr = fmt.format(calW.time)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp)
                .verticalScroll(rememberScrollState())
                .testTag("awareness_settings_sheet")
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = "Smart Awareness & Reminders",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Sleep tracking alerts, actionable reminders & call awareness",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Notification permission banner if missing
            if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Notification Permission Needed",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "To receive bedtime reminders, morning missed sleep alerts, and pending sadhana notifications, please allow notifications.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                val perms = mutableListOf(Manifest.permission.POST_NOTIFICATIONS)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    perms.add(Manifest.permission.READ_PHONE_STATE)
                                }
                                permissionLauncher.launch(perms.toTypedArray())
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Grant Permission")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Learned Sleep Patterns Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Learned Sleep Pattern (From History)",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Typical Bedtime", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(typicalBedtimeStr, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Typical Wake-up", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(typicalWakeupStr, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 1. Bedtime Sleep Timer Reminder
            SettingToggleRow(
                icon = Icons.Default.Bedtime,
                title = "Bedtime Sleep Reminder ($typicalBedtimeStr)",
                subtitle = "Sends notification if you haven't started your sleep timer before your typical sleep time",
                checked = sleepReminderEnabled,
                onCheckedChange = { isChecked ->
                    sleepReminderEnabled = isChecked
                    prefs.isSleepReminderEnabled = isChecked
                    scope.launch { SmartAwarenessScheduler.rescheduleAllAlarms(context) }
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

            // 2. Morning Missed Sleep Prompt
            SettingToggleRow(
                icon = Icons.Default.Schedule,
                title = "Morning Missed Sleep Alert",
                subtitle = "Alerts you before wake-up if sleep timer wasn't started, with a prompt to record bed & wake times retroactively",
                checked = missedSleepPromptEnabled,
                onCheckedChange = { isChecked ->
                    missedSleepPromptEnabled = isChecked
                    prefs.isMissedSleepPromptEnabled = isChecked
                    scope.launch { SmartAwarenessScheduler.rescheduleAllAlarms(context) }
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

            // 3. Sadhana Daily Reminders with Actionable "Mark Done"
            SettingToggleRow(
                icon = Icons.Default.Notifications,
                title = "Daily Sadhana Pending Reminders",
                subtitle = "Morning (8:00 AM), Afternoon (1:30 PM), & Evening (7:30 PM) alerts listing pending reading, chanting, and lectures with in-notification 'Mark Done' buttons",
                checked = sadhanaRemindersEnabled,
                onCheckedChange = { isChecked ->
                    sadhanaRemindersEnabled = isChecked
                    prefs.isSadhanaRemindersEnabled = isChecked
                    scope.launch { SmartAwarenessScheduler.rescheduleAllAlarms(context) }
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

            // 4. Phone Call Auto-Pause & Resume
            SettingToggleRow(
                icon = Icons.Default.Phone,
                title = "Phone Call Timer Auto-Pause",
                subtitle = "Automatically stops reading/sleep timers when you answer a phone call, and sends a notification to resume once your call ends",
                checked = callAwarenessEnabled,
                onCheckedChange = { isChecked ->
                    callAwarenessEnabled = isChecked
                    prefs.isCallAwarenessEnabled = isChecked
                    if (isChecked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        permissionLauncher.launch(arrayOf(Manifest.permission.READ_PHONE_STATE))
                    }
                }
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Quick Action: Test Notifications
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                        val todayStr = dateFormat.format(Date())
                        NotificationHelper.showSadhanaPendingNotification(
                            context = context,
                            timeOfDay = "Morning",
                            pendingItems = listOf(
                                PendingSadhanaItem(1, "CHECKLIST", "Chanting finished at morning"),
                                PendingSadhanaItem(-101, "READING", "Book Reading"),
                                PendingSadhanaItem(-102, "LECTURE", "Prabhupada Lecture")
                            ),
                            todayDateKey = todayStr
                        )
                        Toast.makeText(context, "Sadhana reminder notification sent! Check your notification shade.", Toast.LENGTH_LONG).show()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Test Sadhana Alert", fontSize = 12.sp)
                }

                FilledTonalButton(
                    onClick = {
                        NotificationHelper.showBedtimeReminderNotification(context, typicalBedtimeStr)
                        Toast.makeText(context, "Bedtime reminder notification sent!", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Test Bedtime Alert", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
