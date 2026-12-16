package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.data.awareness.AwarenessPreferences
import com.example.data.awareness.CallAwarenessManager
import com.example.data.awareness.NotificationHelper
import com.example.data.awareness.NotificationPostResult
import com.example.data.awareness.PendingSadhanaItem
import com.example.data.awareness.SmartAwarenessScheduler
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class PendingNotificationTest {
    SADHANA,
    BEDTIME,
    MISSED_SLEEP
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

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
    var hasPhoneStatePermission by remember {
        mutableStateOf(CallAwarenessManager.hasPhoneStatePermission(context))
    }
    var areSystemNotificationsEnabled by remember {
        mutableStateOf(NotificationHelper.areSystemNotificationsEnabled(context))
    }
    var anyChannelDisabled by remember {
        mutableStateOf(NotificationHelper.isAnyReminderChannelDisabled(context))
    }
    var canUseFullScreenIntent by remember {
        mutableStateOf(NotificationHelper.canUseFullScreenIntent(context))
    }
    var pendingTest by remember { mutableStateOf<PendingNotificationTest?>(null) }

    fun refreshNotificationStatus() {
        hasNotificationPermission = NotificationHelper.hasNotificationPermission(context)
        hasPhoneStatePermission = CallAwarenessManager.hasPhoneStatePermission(context)
        areSystemNotificationsEnabled = NotificationHelper.areSystemNotificationsEnabled(context)
        anyChannelDisabled = NotificationHelper.isAnyReminderChannelDisabled(context)
        canUseFullScreenIntent = NotificationHelper.canUseFullScreenIntent(context)
    }

    fun sendTestNotification(testType: PendingNotificationTest): NotificationPostResult {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val todayStr = dateFormat.format(Date())
        return when (testType) {
            PendingNotificationTest.SADHANA -> NotificationHelper.showSadhanaPendingNotification(
                context = context,
                timeOfDay = "Morning",
                pendingItems = listOf(
                    PendingSadhanaItem(1, "CHECKLIST", "Chanting finished at morning"),
                    PendingSadhanaItem(-101, "READING", "Book Reading"),
                    PendingSadhanaItem(-102, "LECTURE", "Prabhupada Lecture")
                ),
                todayDateKey = todayStr
            )
            PendingNotificationTest.BEDTIME -> NotificationHelper.showBedtimeReminderNotification(
                context = context,
                bedtimeStr = typicalBedtimeStr
            )
            PendingNotificationTest.MISSED_SLEEP -> NotificationHelper.showMissedSleepMorningNotification(
                context = context,
                yesterdayDateKey = todayStr,
                isBedMissing = true,
                isWakeMissing = true
            )
        }
    }

    fun showResultToast(testType: PendingNotificationTest, result: NotificationPostResult) {
        when (result) {
            NotificationPostResult.SENT -> {
                val msg = when (testType) {
                    PendingNotificationTest.SADHANA -> "Sadhana reminder notification sent! Check your notification shade."
                    PendingNotificationTest.BEDTIME -> "Bedtime reminder notification sent!"
                    PendingNotificationTest.MISSED_SLEEP -> "Missed sleep notification sent! Check your notification shade."
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
            NotificationPostResult.NOTIFICATIONS_DISABLED -> {
                Toast.makeText(
                    context,
                    "Notifications are turned off for Daily Sadhana in Android Settings.",
                    Toast.LENGTH_LONG
                ).show()
                NotificationHelper.openNotificationSettings(context)
            }
            NotificationPostResult.CHANNEL_DISABLED -> {
                val channelId = if (testType == PendingNotificationTest.SADHANA) {
                    NotificationHelper.CHANNEL_SADHANA_ID
                } else {
                    NotificationHelper.CHANNEL_SLEEP_ID
                }
                Toast.makeText(
                    context,
                    "This notification category is disabled in Android Settings.",
                    Toast.LENGTH_LONG
                ).show()
                NotificationHelper.openNotificationSettings(context, channelId)
            }
            NotificationPostResult.PERMISSION_REQUIRED -> {
                Toast.makeText(
                    context,
                    "Please allow notification permission in Android Settings.",
                    Toast.LENGTH_LONG
                ).show()
                NotificationHelper.openNotificationSettings(context)
            }
            NotificationPostResult.NO_CONTENT, NotificationPostResult.FAILED -> {
                Toast.makeText(context, "Could not send test notification.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Permission launcher for POST_NOTIFICATIONS & READ_PHONE_STATE
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        refreshNotificationStatus()
        val requestedNotif = results.containsKey(Manifest.permission.POST_NOTIFICATIONS)
        val requestedPhone = results.containsKey(Manifest.permission.READ_PHONE_STATE)
        val phoneGranted = results[Manifest.permission.READ_PHONE_STATE] == true

        if (requestedNotif) {
            if (hasNotificationPermission) {
                val testToRun = pendingTest
                pendingTest = null
                if (testToRun != null) {
                    val result = sendTestNotification(testToRun)
                    showResultToast(testToRun, result)
                } else {
                    Toast.makeText(context, "Notification permission granted!", Toast.LENGTH_SHORT).show()
                }
            } else {
                pendingTest = null
                val activity = context.findActivity()
                val shouldShowRationale = activity != null &&
                    ActivityCompat.shouldShowRequestPermissionRationale(
                        activity,
                        Manifest.permission.POST_NOTIFICATIONS
                    )
                if (!shouldShowRationale) {
                    Toast.makeText(
                        context,
                        "Notification permission is blocked. Opening Android Notification Settings...",
                        Toast.LENGTH_LONG
                    ).show()
                    NotificationHelper.openNotificationSettings(context)
                } else {
                    Toast.makeText(
                        context,
                        "Notification permission is needed to show alerts.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
        if (requestedPhone) {
            if (phoneGranted || hasPhoneStatePermission) {
                CallAwarenessManager.startMonitoring(context)
                Toast.makeText(context, "Phone call awareness enabled!", Toast.LENGTH_SHORT).show()
            } else {
                val activity = context.findActivity()
                val shouldShowRationale = activity != null &&
                    ActivityCompat.shouldShowRequestPermissionRationale(
                        activity,
                        Manifest.permission.READ_PHONE_STATE
                    )
                if (!shouldShowRationale) {
                    Toast.makeText(
                        context,
                        "Phone permission is blocked. Enable Phone permission in App Settings.",
                        Toast.LENGTH_LONG
                    ).show()
                    CallAwarenessManager.openAppSettings(context)
                }
            }
        }
    }

    fun triggerTestOrRequestPermission(testType: PendingNotificationTest) {
        refreshNotificationStatus()
        if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val activity = context.findActivity()
            val shouldShowRationale = activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    Manifest.permission.POST_NOTIFICATIONS
                )
            if (!prefs.hasPromptedNotificationPermission || shouldShowRationale) {
                prefs.hasPromptedNotificationPermission = true
                pendingTest = testType
                permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            } else {
                Toast.makeText(
                    context,
                    "Notification permission is blocked. Enable Notifications in Android Settings.",
                    Toast.LENGTH_LONG
                ).show()
                NotificationHelper.openNotificationSettings(context)
            }
            return
        }

        val result = sendTestNotification(testType)
        showResultToast(testType, result)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refreshNotificationStatus()
    }

    LaunchedEffect(Unit) {
        refreshNotificationStatus()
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

            // Notification permission / system settings banner if blocked
            val needsPermission = !hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            if (needsPermission || !areSystemNotificationsEnabled || anyChannelDisabled) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notification_permission_banner")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = when {
                                needsPermission -> "Notification Permission Needed"
                                !areSystemNotificationsEnabled -> "Notifications Turned Off in Settings"
                                else -> "Reminder Category Muted in Settings"
                            },
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when {
                                needsPermission -> "Android 13+ requires notification permission to show bedtime reminders, morning missed sleep alerts, and pending sadhana alerts."
                                !areSystemNotificationsEnabled -> "Notifications are currently disabled for this app in Android System Settings."
                                else -> "One or more sadhana/sleep reminder categories are turned off in Android Notification Settings."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (needsPermission) {
                                Button(
                                    onClick = {
                                        val activity = context.findActivity()
                                        val shouldShowRationale = activity != null &&
                                            ActivityCompat.shouldShowRequestPermissionRationale(
                                                activity,
                                                Manifest.permission.POST_NOTIFICATIONS
                                            )
                                        if (!prefs.hasPromptedNotificationPermission || shouldShowRationale) {
                                            prefs.hasPromptedNotificationPermission = true
                                            val perms = mutableListOf(Manifest.permission.POST_NOTIFICATIONS)
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                perms.add(Manifest.permission.READ_PHONE_STATE)
                                            }
                                            permissionLauncher.launch(perms.toTypedArray())
                                        } else {
                                            NotificationHelper.openNotificationSettings(context)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("grant_notification_permission_button")
                                ) {
                                    Text("Allow Notifications", fontSize = 12.sp)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    NotificationHelper.openNotificationSettings(context)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("open_notification_settings_button")
                            ) {
                                Text("Open Settings", fontSize = 12.sp)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !canUseFullScreenIntent) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("full_screen_intent_permission_banner")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Lock-Screen Nap Alarm Permission",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Allow full-screen alarms so timed nap alerts appear automatically over your lock screen and respond to volume keys when screen is off.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { NotificationHelper.openFullScreenIntentSettings(context) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("grant_full_screen_alarm_button")
                        ) {
                            Text("Allow Full-Screen Alarms", fontSize = 12.sp)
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
                subtitle = "Automatically stops book reading timers when you answer a phone call, and sends a notification to resume once your call ends",
                checked = callAwarenessEnabled,
                onCheckedChange = { isChecked ->
                    callAwarenessEnabled = isChecked
                    prefs.isCallAwarenessEnabled = isChecked
                    if (isChecked && !hasPhoneStatePermission) {
                        val activity = context.findActivity()
                        val shouldShowRationale = activity != null &&
                            ActivityCompat.shouldShowRequestPermissionRationale(
                                activity,
                                Manifest.permission.READ_PHONE_STATE
                            )
                        if (!prefs.hasPromptedPhoneStatePermission || shouldShowRationale) {
                            prefs.hasPromptedPhoneStatePermission = true
                            permissionLauncher.launch(arrayOf(Manifest.permission.READ_PHONE_STATE))
                        } else {
                            Toast.makeText(
                                context,
                                "Enable Phone permission in App Settings for call auto-pause.",
                                Toast.LENGTH_LONG
                            ).show()
                            CallAwarenessManager.openAppSettings(context)
                        }
                    }
                }
            )

            if (callAwarenessEnabled && !hasPhoneStatePermission) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("phone_permission_warning_banner")
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Phone permission is required so incoming calls can stop Book Reading automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val activity = context.findActivity()
                                    val shouldShowRationale = activity != null &&
                                        ActivityCompat.shouldShowRequestPermissionRationale(
                                            activity,
                                            Manifest.permission.READ_PHONE_STATE
                                        )
                                    if (!prefs.hasPromptedPhoneStatePermission || shouldShowRationale) {
                                        prefs.hasPromptedPhoneStatePermission = true
                                        permissionLauncher.launch(arrayOf(Manifest.permission.READ_PHONE_STATE))
                                    } else {
                                        CallAwarenessManager.openAppSettings(context)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("grant_phone_permission_button")
                            ) {
                                Text("Allow Phone", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { CallAwarenessManager.openAppSettings(context) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("open_phone_settings_button")
                            ) {
                                Text("App Settings", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Quick Action: Test Notifications
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = { triggerTestOrRequestPermission(PendingNotificationTest.SADHANA) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("test_sadhana_alert_button")
                ) {
                    Text("Test Sadhana Alert", fontSize = 12.sp)
                }

                FilledTonalButton(
                    onClick = { triggerTestOrRequestPermission(PendingNotificationTest.BEDTIME) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("test_bedtime_alert_button")
                ) {
                    Text("Test Bedtime Alert", fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = { triggerTestOrRequestPermission(PendingNotificationTest.MISSED_SLEEP) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("test_missed_sleep_alert_button")
            ) {
                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Test Missed Sleep Alert Notification", fontSize = 12.sp)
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
