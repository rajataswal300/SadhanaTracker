package com.example.data.awareness

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ui.screens.NapAlarmActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PendingSadhanaItem(
    val id: Long,
    val type: String, // "CHECKLIST", "READING", "LECTURE"
    val title: String
)

enum class NotificationPostResult {
    SENT,
    PERMISSION_REQUIRED,
    NOTIFICATIONS_DISABLED,
    CHANNEL_DISABLED,
    NO_CONTENT,
    FAILED
}

object NotificationHelper {

    private const val TAG = "NotificationHelper"

    const val CHANNEL_SLEEP_ID = "sadhana_sleep_reminders"
    const val CHANNEL_SADHANA_ID = "sadhana_daily_reminders"
    const val CHANNEL_CALL_ID = "sadhana_call_awareness"
    const val CHANNEL_NAP_ALARM_ID = "sadhana_nap_alarm"

    const val NOTIFICATION_ID_BEDTIME = 1001
    const val NOTIFICATION_ID_MISSED_SLEEP = 1002
    const val NOTIFICATION_ID_SADHANA = 1003
    const val NOTIFICATION_ID_CALL_PAUSE = 1004
    const val NOTIFICATION_ID_NAP_ALARM = 1005
    const val NOTIFICATION_ID_STALE_NAP = 1006

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val sleepChannel = NotificationChannel(
                CHANNEL_SLEEP_ID,
                "Sleep & Bedtime Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifies when sleep timer is forgotten before bedtime and in the morning"
                enableVibration(true)
            }

            val sadhanaChannel = NotificationChannel(
                CHANNEL_SADHANA_ID,
                "Daily Sadhana Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Morning, afternoon, and evening reminders for pending chanting, reading, and lectures"
                enableVibration(true)
            }

            val callChannel = NotificationChannel(
                CHANNEL_CALL_ID,
                "Timer Call Interruption",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts to resume sleep or reading timer after a phone call finishes"
                enableVibration(true)
            }

            val napAlarmChannel = NotificationChannel(
                CHANNEL_NAP_ALARM_ID,
                "Nap Timer Alarms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Rings when a timed daytime nap completes with Wake Up, Snooze, and Stop Alarm actions"
                setSound(null, null)
                enableVibration(true)
            }

            manager.createNotificationChannels(listOf(sleepChannel, sadhanaChannel, callChannel, napAlarmChannel))
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun areSystemNotificationsEnabled(context: Context): Boolean {
        return try {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        } catch (_: Exception) {
            true
        }
    }

    fun isChannelDisabled(context: Context, channelId: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        createNotificationChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        val channel = manager.getNotificationChannel(channelId) ?: return false
        return channel.importance == NotificationManager.IMPORTANCE_NONE
    }

    fun isAnyReminderChannelDisabled(context: Context): Boolean {
        return isChannelDisabled(context, CHANNEL_SADHANA_ID) ||
            isChannelDisabled(context, CHANNEL_SLEEP_ID)
    }

    fun canPostNotifications(context: Context, channelId: String? = null): Boolean {
        if (!hasNotificationPermission(context)) return false
        if (!areSystemNotificationsEnabled(context)) return false
        if (channelId != null && isChannelDisabled(context, channelId)) return false
        return true
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return true
        return try {
            manager.canUseFullScreenIntent()
        } catch (_: Exception) {
            true
        }
    }

    fun openFullScreenIntentSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            openNotificationSettings(context, CHANNEL_NAP_ALARM_ID)
        }
    }

    fun openNotificationSettings(context: Context, channelId: String? = null) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && channelId != null) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(fallback)
            } catch (_: Exception) {}
        }
    }

    private fun preflightCheck(context: Context, channelId: String): NotificationPostResult? {
        if (!hasNotificationPermission(context)) {
            Log.w(TAG, "POST_NOTIFICATIONS permission missing; cannot post to $channelId")
            return NotificationPostResult.PERMISSION_REQUIRED
        }
        if (!areSystemNotificationsEnabled(context)) {
            Log.w(TAG, "System notifications disabled for app; cannot post to $channelId")
            return NotificationPostResult.NOTIFICATIONS_DISABLED
        }
        createNotificationChannels(context)
        if (isChannelDisabled(context, channelId)) {
            Log.w(TAG, "Notification channel $channelId is disabled by user")
            return NotificationPostResult.CHANNEL_DISABLED
        }
        return null
    }

    fun showBedtimeReminderNotification(context: Context, bedtimeStr: String): NotificationPostResult {
        preflightCheck(context, CHANNEL_SLEEP_ID)?.let { return it }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_BEDTIME,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val startSleepIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_START_SLEEP
        }
        val startSleepPendingIntent = PendingIntent.getBroadcast(
            context,
            101,
            startSleepIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SLEEP_ID)
            .setSmallIcon(R.drawable.ic_notification_sadhana)
            .setContentTitle("Did you forget to start your sleep timer?")
            .setContentText("It's around your typical bedtime ($bedtimeStr). Tap to start sleep timer.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("It's around your typical bedtime ($bedtimeStr). If you are preparing to sleep, start your night sleep timer now to maintain consistent tracking.")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(
                R.drawable.ic_notification_sadhana,
                "Start Sleep Timer",
                startSleepPendingIntent
            )
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_BEDTIME, notification)
            NotificationPostResult.SENT
        } catch (e: SecurityException) {
            Log.w(TAG, "SecurityException posting bedtime notification", e)
            NotificationPostResult.PERMISSION_REQUIRED
        } catch (e: Exception) {
            Log.e(TAG, "Error posting bedtime notification", e)
            NotificationPostResult.FAILED
        }
    }

    fun showMissedSleepMorningNotification(
        context: Context,
        yesterdayDateKey: String,
        isBedMissing: Boolean = true,
        isWakeMissing: Boolean = true
    ): NotificationPostResult {
        preflightCheck(context, CHANNEL_SLEEP_ID)?.let { return it }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_SHOW_RETROACTIVE_SLEEP, true)
            putExtra(MainActivity.EXTRA_RETROACTIVE_DATE_KEY, yesterdayDateKey)
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_MISSED_SLEEP,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when {
            isBedMissing && isWakeMissing -> "Missed Sleep & Wake-up Times"
            isBedMissing -> "Missed Yesterday Night Sleep Time"
            else -> "Missed Today Morning Wake-up Time"
        }

        val contentText = when {
            isBedMissing && isWakeMissing -> "You haven't recorded yesterday night's sleep or today's wake-up time. Tap to enter manually."
            isBedMissing -> "Yesterday night's sleep time is not recorded. Tap to enter it manually."
            else -> "Today morning's wake-up time is not recorded. Tap to enter or tap Wake Up."
        }

        val bigText = when {
            isBedMissing && isWakeMissing -> "You forgot to start your sleep timer yesterday night and haven't logged your morning wake-up time. Tap to easily enter your sleep details manually so your sadhana records stay complete!"
            isBedMissing -> "Yesterday night's sleep time is missing from your record. Tap to enter the time you went to bed."
            else -> "Today morning's wake-up time is not recorded. Tap to record when you woke up or use 'Wake Up Now'."
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_SLEEP_ID)
            .setSmallIcon(R.drawable.ic_notification_sadhana)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(
                R.drawable.ic_notification_sadhana,
                "Enter Manually",
                openPendingIntent
            )

        if (isWakeMissing) {
            val wakeUpIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_WAKE_UP_NOW
                putExtra(NotificationActionReceiver.EXTRA_DATE_KEY, yesterdayDateKey)
            }
            val wakeUpPendingIntent = PendingIntent.getBroadcast(
                context,
                102,
                wakeUpIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                R.drawable.ic_notification_sadhana,
                "Wake Up Now",
                wakeUpPendingIntent
            )
        }

        val notification = builder.build()

        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_MISSED_SLEEP, notification)
            NotificationPostResult.SENT
        } catch (e: SecurityException) {
            Log.w(TAG, "SecurityException posting missed sleep notification", e)
            NotificationPostResult.PERMISSION_REQUIRED
        } catch (e: Exception) {
            Log.e(TAG, "Error posting missed sleep notification", e)
            NotificationPostResult.FAILED
        }
    }

    fun showSadhanaPendingNotification(
        context: Context,
        timeOfDay: String,
        pendingItems: List<PendingSadhanaItem>,
        todayDateKey: String
    ): NotificationPostResult {
        if (pendingItems.isEmpty()) return NotificationPostResult.NO_CONTENT
        preflightCheck(context, CHANNEL_SADHANA_ID)?.let { return it }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_SADHANA,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pendingSummary = pendingItems.joinToString(", ") { it.title }
        val builder = NotificationCompat.Builder(context, CHANNEL_SADHANA_ID)
            .setSmallIcon(R.drawable.ic_notification_sadhana)
            .setContentTitle("Sadhana Reminder • $timeOfDay")
            .setContentText("Pending items: $pendingSummary")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Pending for today:\n" + pendingItems.joinToString("\n") { "• ${it.title}" })
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)

        // Action button 1: Mark first checklist toggle as done directly from notification
        val firstChecklistItem = pendingItems.firstOrNull { it.type == "CHECKLIST" }
        if (firstChecklistItem != null) {
            val markDoneIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_MARK_CHECKLIST_DONE
                putExtra(NotificationActionReceiver.EXTRA_ITEM_ID, firstChecklistItem.id)
                putExtra(NotificationActionReceiver.EXTRA_ITEM_TITLE, firstChecklistItem.title)
                putExtra(NotificationActionReceiver.EXTRA_DATE_KEY, todayDateKey)
            }
            val markDonePendingIntent = PendingIntent.getBroadcast(
                context,
                firstChecklistItem.id.toInt(),
                markDoneIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                R.drawable.ic_notification_sadhana,
                "Done: ${firstChecklistItem.title.take(18)}",
                markDonePendingIntent
            )
        }

        // Action button 2: Mark Lecture as done if pending
        val lectureItem = pendingItems.firstOrNull { it.type == "LECTURE" }
        if (lectureItem != null) {
            val lectureDoneIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_MARK_LECTURE_DONE
                putExtra(NotificationActionReceiver.EXTRA_DATE_KEY, todayDateKey)
            }
            val lectureDonePendingIntent = PendingIntent.getBroadcast(
                context,
                202,
                lectureDoneIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                R.drawable.ic_notification_sadhana,
                "Done: Lecture",
                lectureDonePendingIntent
            )
        }

        // Action button 3: Mark 16 Rounds as chanted if pending
        val chantedItem = pendingItems.firstOrNull { it.type == "CHANTED" }
        if (chantedItem != null) {
            val chantedDoneIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_MARK_CHANTED_DONE
                putExtra(NotificationActionReceiver.EXTRA_DATE_KEY, todayDateKey)
            }
            val chantedDonePendingIntent = PendingIntent.getBroadcast(
                context,
                203,
                chantedDoneIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                R.drawable.ic_notification_sadhana,
                "Done: Chanting",
                chantedDonePendingIntent
            )
        }

        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_SADHANA, builder.build())
            NotificationPostResult.SENT
        } catch (e: SecurityException) {
            Log.w(TAG, "SecurityException posting sadhana notification", e)
            NotificationPostResult.PERMISSION_REQUIRED
        } catch (e: Exception) {
            Log.e(TAG, "Error posting sadhana notification", e)
            NotificationPostResult.FAILED
        }
    }

    fun showCallInterruptedNotification(
        context: Context,
        activityType: String,
        subType: String,
        bookId: Long?,
        bookTitle: String?
    ): NotificationPostResult {
        preflightCheck(context, CHANNEL_CALL_ID)?.let { return it }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_CALL_PAUSE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val resumeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_RESUME_INTERRUPTED_SESSION
            putExtra(NotificationActionReceiver.EXTRA_ACTIVITY_TYPE, activityType)
            putExtra(NotificationActionReceiver.EXTRA_SUBTYPE, subType)
            putExtra(NotificationActionReceiver.EXTRA_BOOK_ID, bookId ?: -1L)
            putExtra(NotificationActionReceiver.EXTRA_BOOK_TITLE, bookTitle ?: "")
        }
        val resumePendingIntent = PendingIntent.getBroadcast(
            context,
            301,
            resumeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_DISMISS_NOTIFICATION
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, NOTIFICATION_ID_CALL_PAUSE)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            302,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val activityLabel = if (activityType == "READING") "Book Reading" else "Sleep"
        val detail = if (activityType == "READING" && !bookTitle.isNullOrBlank()) " ($bookTitle)" else ""

        val notification = NotificationCompat.Builder(context, CHANNEL_CALL_ID)
            .setSmallIcon(R.drawable.ic_notification_sadhana)
            .setContentTitle("$activityLabel timer stopped")
            .setContentText("Stopped during your call. Do you want to continue $activityLabel?")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Your $activityLabel timer$detail was stopped when you picked up a call. Do you want to continue $activityLabel and start a new timer?")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(
                R.drawable.ic_notification_sadhana,
                "Continue Reading",
                resumePendingIntent
            )
            .addAction(
                R.drawable.ic_notification_sadhana,
                "Dismiss",
                dismissPendingIntent
            )
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_CALL_PAUSE, notification)
            NotificationPostResult.SENT
        } catch (e: SecurityException) {
            Log.w(TAG, "SecurityException posting call interruption notification", e)
            NotificationPostResult.PERMISSION_REQUIRED
        } catch (e: Exception) {
            Log.e(TAG, "Error posting call interruption notification", e)
            NotificationPostResult.FAILED
        }
    }

    fun buildNapAlarmForegroundNotification(
        context: Context,
        sessionId: Long
    ): android.app.Notification {
        createNotificationChannels(context)

        val alarmActivityIntent = Intent(context, NapAlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(NapAlarmActivity.EXTRA_SESSION_ID, sessionId)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            400,
            alarmActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val wakeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_NAP_WAKE_UP
            putExtra(NotificationActionReceiver.EXTRA_ITEM_ID, sessionId)
        }
        val wakePendingIntent = PendingIntent.getBroadcast(
            context,
            401,
            wakeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_NAP_SNOOZE_10M
            putExtra(NotificationActionReceiver.EXTRA_ITEM_ID, sessionId)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            402,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopAlarmIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_NAP_STOP_ALARM_KEEP_SLEEPING
            putExtra(NotificationActionReceiver.EXTRA_ITEM_ID, sessionId)
        }
        val stopAlarmPendingIntent = PendingIntent.getBroadcast(
            context,
            403,
            stopAlarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_NAP_ALARM_ID)
            .setSmallIcon(R.drawable.ic_notification_sadhana)
            .setContentTitle("Nap Timer Complete — Alarm Ringing")
            .setContentText("Tap Wake Up, Snooze 10m, Stop Alarm, or press Volume Up/Down to quiet.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Your timed daytime nap has finished. Choose Wake Up to save the nap, Snooze 10m to re-ring, or Stop Alarm to sleep more while keeping the nap timer running."
                )
            )
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .addAction(R.drawable.ic_notification_sadhana, "Wake Up", wakePendingIntent)
            .addAction(R.drawable.ic_notification_sadhana, "Snooze 10m", snoozePendingIntent)
            .addAction(R.drawable.ic_notification_sadhana, "Stop Alarm", stopAlarmPendingIntent)
            .build()
    }

    fun showNapAlarmFallbackNotification(context: Context, sessionId: Long): NotificationPostResult {
        preflightCheck(context, CHANNEL_NAP_ALARM_ID)?.let { return it }
        return try {
            NotificationManagerCompat.from(context)
                .notify(NOTIFICATION_ID_NAP_ALARM, buildNapAlarmForegroundNotification(context, sessionId))
            NotificationPostResult.SENT
        } catch (e: SecurityException) {
            Log.w(TAG, "SecurityException posting nap alarm fallback notification", e)
            NotificationPostResult.PERMISSION_REQUIRED
        } catch (e: Exception) {
            Log.e(TAG, "Error posting nap alarm fallback notification", e)
            NotificationPostResult.FAILED
        }
    }

    fun showNapSnoozedNotification(
        context: Context,
        sessionId: Long,
        nextTriggerAtMillis: Long
    ): NotificationPostResult {
        preflightCheck(context, CHANNEL_SLEEP_ID)?.let { return it }
        val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(nextTriggerAtMillis))

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_SLEEP_TAB, true)
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            404,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val wakeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_NAP_WAKE_UP
            putExtra(NotificationActionReceiver.EXTRA_ITEM_ID, sessionId)
        }
        val wakePendingIntent = PendingIntent.getBroadcast(
            context,
            405,
            wakeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopAlarmIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_NAP_STOP_ALARM_KEEP_SLEEPING
            putExtra(NotificationActionReceiver.EXTRA_ITEM_ID, sessionId)
        }
        val stopAlarmPendingIntent = PendingIntent.getBroadcast(
            context,
            406,
            stopAlarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SLEEP_ID)
            .setSmallIcon(R.drawable.ic_notification_sadhana)
            .setContentTitle("Nap Alarm Snoozed (10 min)")
            .setContentText("Alarm will ring again at $timeStr • Nap timer still running.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(R.drawable.ic_notification_sadhana, "Wake Up", wakePendingIntent)
            .addAction(R.drawable.ic_notification_sadhana, "Stop Alarm", stopAlarmPendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_NAP_ALARM, notification)
            NotificationPostResult.SENT
        } catch (e: SecurityException) {
            NotificationPostResult.PERMISSION_REQUIRED
        } catch (e: Exception) {
            NotificationPostResult.FAILED
        }
    }

    fun showStaleNapMissingEndNotification(
        context: Context,
        sessionId: Long,
        startTimeMillis: Long,
        elapsedMinutes: Long
    ): NotificationPostResult {
        preflightCheck(context, CHANNEL_SLEEP_ID)?.let { return it }
        val startStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(startTimeMillis))
        val hours = elapsedMinutes / 60
        val mins = elapsedMinutes % 60
        val elapsedStr = if (hours > 0) "${hours}h ${mins}m" else "${mins}m"

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_SLEEP_TAB, true)
            putExtra(MainActivity.EXTRA_EDIT_STALE_NAP_SESSION_ID, sessionId)
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_STALE_NAP,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val wakeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_NAP_WAKE_UP
            putExtra(NotificationActionReceiver.EXTRA_ITEM_ID, sessionId)
        }
        val wakePendingIntent = PendingIntent.getBroadcast(
            context,
            407,
            wakeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SLEEP_ID)
            .setSmallIcon(R.drawable.ic_notification_sadhana)
            .setContentTitle("Nap End Time Missing ($elapsedStr elapsed)")
            .setContentText("Nap started at $startStr is still running. Tap to enter end time manually.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Your daytime nap started at $startStr ($elapsedStr ago) has no end time recorded. Tap to enter your nap end time manually or tap Wake Up Now."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(R.drawable.ic_notification_sadhana, "Enter End Time", openPendingIntent)
            .addAction(R.drawable.ic_notification_sadhana, "Wake Up Now", wakePendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_STALE_NAP, notification)
            NotificationPostResult.SENT
        } catch (e: SecurityException) {
            NotificationPostResult.PERMISSION_REQUIRED
        } catch (e: Exception) {
            NotificationPostResult.FAILED
        }
    }

    fun cancelNotification(context: Context, notificationId: Int) {
        try {
            NotificationManagerCompat.from(context).cancel(notificationId)
        } catch (_: Exception) {}
    }
}
