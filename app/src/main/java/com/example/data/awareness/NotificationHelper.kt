package com.example.data.awareness

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

data class PendingSadhanaItem(
    val id: Long,
    val type: String, // "CHECKLIST", "READING", "LECTURE"
    val title: String
)

object NotificationHelper {

    const val CHANNEL_SLEEP_ID = "sadhana_sleep_reminders"
    const val CHANNEL_SADHANA_ID = "sadhana_daily_reminders"
    const val CHANNEL_CALL_ID = "sadhana_call_awareness"

    const val NOTIFICATION_ID_BEDTIME = 1001
    const val NOTIFICATION_ID_MISSED_SLEEP = 1002
    const val NOTIFICATION_ID_SADHANA = 1003
    const val NOTIFICATION_ID_CALL_PAUSE = 1004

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
                NotificationManager.IMPORTANCE_DEFAULT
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

            manager.createNotificationChannels(listOf(sleepChannel, sadhanaChannel, callChannel))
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

    fun showBedtimeReminderNotification(context: Context, bedtimeStr: String) {
        if (!hasNotificationPermission(context)) return

        createNotificationChannels(context)

        // Open MainActivity when notification body tapped
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_BEDTIME,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Action: Start sleep timer immediately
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
            .setSmallIcon(R.drawable.ic_launcher_foreground)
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
                R.drawable.ic_launcher_foreground,
                "Start Sleep Timer",
                startSleepPendingIntent
            )
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_BEDTIME, notification)
        } catch (_: SecurityException) {}
    }

    fun showMissedSleepMorningNotification(context: Context, yesterdayDateKey: String) {
        if (!hasNotificationPermission(context)) return

        createNotificationChannels(context)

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

        val notification = NotificationCompat.Builder(context, CHANNEL_SLEEP_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("You forgot to start your sleep timer last night")
            .setContentText("Tap to record what time you slept yesterday night and woke up today.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("You forgot to start your sleep timer yesterday night. Tap to easily record your sleep and wake-up times retroactively so your sadhana records stay complete!")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(
                R.drawable.ic_launcher_foreground,
                "Record Sleep Times",
                openPendingIntent
            )
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_MISSED_SLEEP, notification)
        } catch (_: SecurityException) {}
    }

    fun showSadhanaPendingNotification(
        context: Context,
        timeOfDay: String,
        pendingItems: List<PendingSadhanaItem>,
        todayDateKey: String
    ) {
        if (!hasNotificationPermission(context)) return
        if (pendingItems.isEmpty()) return

        createNotificationChannels(context)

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
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Sadhana Reminder • $timeOfDay")
            .setContentText("Pending items: $pendingSummary")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Pending for today:\n" + pendingItems.joinToString("\n") { "• ${it.title}" })
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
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
                R.drawable.ic_launcher_foreground,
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
                R.drawable.ic_launcher_foreground,
                "Done: Lecture",
                lectureDonePendingIntent
            )
        }

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_SADHANA, builder.build())
        } catch (_: SecurityException) {}
    }

    fun showCallInterruptedNotification(
        context: Context,
        activityType: String,
        subType: String,
        bookId: Long?,
        bookTitle: String?
    ) {
        if (!hasNotificationPermission(context)) return

        createNotificationChannels(context)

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
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Resume $activityLabel timer?")
            .setContentText("Your $activityLabel timer was stopped during your phone call. Tap to resume.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Your $activityLabel timer$detail was stopped when you picked up your call. Would you like to resume your session now?")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(
                R.drawable.ic_launcher_foreground,
                "Resume $activityLabel",
                resumePendingIntent
            )
            .addAction(
                R.drawable.ic_launcher_foreground,
                "Dismiss",
                dismissPendingIntent
            )
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_CALL_PAUSE, notification)
        } catch (_: SecurityException) {}
    }

    fun cancelNotification(context: Context, notificationId: Int) {
        try {
            NotificationManagerCompat.from(context).cancel(notificationId)
        } catch (_: Exception) {}
    }
}
