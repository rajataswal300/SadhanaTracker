package com.example.data.awareness

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.example.data.db.AppDatabase
import com.example.data.firestore.FirestoreSyncRepository
import com.example.data.firestore.SummaryField
import com.example.data.model.ActivitySession
import com.example.data.model.DailyChecklistCompletion
import com.example.data.model.DailySummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NotificationActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_MARK_CHECKLIST_DONE = "com.example.sadhana.ACTION_MARK_CHECKLIST_DONE"
        const val ACTION_MARK_LECTURE_DONE = "com.example.sadhana.ACTION_MARK_LECTURE_DONE"
        const val ACTION_MARK_CHANTED_DONE = "com.example.sadhana.ACTION_MARK_CHANTED_DONE"
        const val ACTION_START_SLEEP = "com.example.sadhana.ACTION_START_SLEEP"
        const val ACTION_WAKE_UP_NOW = "com.example.sadhana.ACTION_WAKE_UP_NOW"
        const val ACTION_RESUME_INTERRUPTED_SESSION = "com.example.sadhana.ACTION_RESUME_INTERRUPTED_SESSION"
        const val ACTION_DISMISS_NOTIFICATION = "com.example.sadhana.ACTION_DISMISS_NOTIFICATION"
        const val ACTION_NAP_WAKE_UP = "com.example.sadhana.ACTION_NAP_WAKE_UP"
        const val ACTION_NAP_SNOOZE_10M = "com.example.sadhana.ACTION_NAP_SNOOZE_10M"
        const val ACTION_NAP_STOP_ALARM_KEEP_SLEEPING = "com.example.sadhana.ACTION_NAP_STOP_ALARM_KEEP_SLEEPING"

        const val EXTRA_ITEM_ID = "extra_item_id"
        const val EXTRA_ITEM_TITLE = "extra_item_title"
        const val EXTRA_DATE_KEY = "extra_date_key"
        const val EXTRA_ACTIVITY_TYPE = "extra_activity_type"
        const val EXTRA_SUBTYPE = "extra_subtype"
        const val EXTRA_BOOK_ID = "extra_book_id"
        const val EXTRA_BOOK_TITLE = "extra_book_title"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getInstance(context)
                val firestoreSync = FirestoreSyncRepository(context, db.activityDao(), db.bookDao())
                val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
                val now = System.currentTimeMillis()
                val todayStr = dateFormat.format(Date(now))

                when (action) {
                    ACTION_MARK_CHECKLIST_DONE -> {
                        val itemId = intent.getLongExtra(EXTRA_ITEM_ID, -1L)
                        val title = intent.getStringExtra(EXTRA_ITEM_TITLE) ?: "Item"
                        val dateKey = intent.getStringExtra(EXTRA_DATE_KEY) ?: todayStr

                        if (itemId > 0) {
                            val completion = DailyChecklistCompletion(
                                dateKey = dateKey,
                                itemId = itemId,
                                isCompleted = true,
                                completedAtMillis = now
                            )
                            db.activityDao().upsertChecklistCompletion(completion)
                            firestoreSync.syncChecklistCompletionToCloud(completion)

                            showMainThreadToast(context, "Marked done: $title")
                            NotificationHelper.cancelNotification(context, NotificationHelper.NOTIFICATION_ID_SADHANA)
                        }
                    }

                    ACTION_MARK_LECTURE_DONE -> {
                        val dateKey = intent.getStringExtra(EXTRA_DATE_KEY) ?: todayStr
                        val existing = db.activityDao().getDailySummaryOnce(dateKey) ?: DailySummary(dateKey = dateKey)
                        val updated = existing.copy(
                            prabhupadaLectureWatched = true,
                            updatedAtMillis = now,
                            prabhupadaLectureWatchedUpdatedAtMillis = now
                        )
                        db.activityDao().upsertDailySummary(updated)
                        firestoreSync.syncSummaryToCloud(updated, fields = setOf(SummaryField.LECTURE))

                        showMainThreadToast(context, "Marked Prabhupada lecture as watched!")
                        NotificationHelper.cancelNotification(context, NotificationHelper.NOTIFICATION_ID_SADHANA)
                    }

                    ACTION_MARK_CHANTED_DONE -> {
                        val dateKey = intent.getStringExtra(EXTRA_DATE_KEY) ?: todayStr
                        val existing = db.activityDao().getDailySummaryOnce(dateKey) ?: DailySummary(dateKey = dateKey)
                        val updated = existing.copy(
                            chanted16Rounds = true,
                            updatedAtMillis = now,
                            chanted16RoundsUpdatedAtMillis = now
                        )
                        db.activityDao().upsertDailySummary(updated)
                        firestoreSync.syncSummaryToCloud(updated, fields = setOf(SummaryField.CHANTED))

                        showMainThreadToast(context, "Marked morning chanting completed!")
                        NotificationHelper.cancelNotification(context, NotificationHelper.NOTIFICATION_ID_SADHANA)
                    }

                    ACTION_START_SLEEP -> {
                        val activeSessions = db.activityDao().getActiveSessionsOnce()
                        val alreadyRunning = activeSessions.any { it.activityType == "SLEEP" }

                        if (!alreadyRunning) {
                            val trackerRepo = com.example.data.repository.TrackerRepository(
                                dao = db.activityDao(),
                                bookDao = db.bookDao(),
                                firestoreSync = firestoreSync
                            )
                            trackerRepo.startSession(
                                activityType = "SLEEP",
                                subType = "NIGHT_SLEEP",
                                dateKey = todayStr
                            )
                            showMainThreadToast(context, "Night sleep timer started!")
                        } else {
                            showMainThreadToast(context, "Sleep timer is already running!")
                        }
                        NotificationHelper.cancelNotification(context, NotificationHelper.NOTIFICATION_ID_BEDTIME)
                        NotificationHelper.cancelNotification(context, NotificationHelper.NOTIFICATION_ID_MISSED_SLEEP)
                    }

                    ACTION_WAKE_UP_NOW -> {
                        val dateKey = intent.getStringExtra(EXTRA_DATE_KEY) ?: todayStr
                        val trackerRepo = com.example.data.repository.TrackerRepository(
                            dao = db.activityDao(),
                            bookDao = db.bookDao(),
                            firestoreSync = firestoreSync
                        )
                        val activeSessions = db.activityDao().getActiveSessionsOnce()
                        val activeSleep = activeSessions.find { it.activityType == "SLEEP" }
                        if (activeSleep != null) {
                            trackerRepo.stopSession(activeSleep.id, now)
                        } else {
                            trackerRepo.recordWakeUpWithoutTimer(dateKey)
                        }
                        NotificationHelper.cancelNotification(context, NotificationHelper.NOTIFICATION_ID_MISSED_SLEEP)
                        showMainThreadToast(context, "Recorded wake-up time: ${timeFormat.format(Date(now))}")
                    }

                    ACTION_RESUME_INTERRUPTED_SESSION -> {
                        val prefs = AwarenessPreferences(context)
                        val type = intent.getStringExtra(EXTRA_ACTIVITY_TYPE) ?: "READING"
                        val subType = intent.getStringExtra(EXTRA_SUBTYPE) ?: type
                        val rawBookId = intent.getLongExtra(EXTRA_BOOK_ID, -1L)
                        val bookId = if (rawBookId != -1L) rawBookId else null
                        val bookTitle = intent.getStringExtra(EXTRA_BOOK_TITLE)?.ifEmpty { null }

                        val activeSessions = db.activityDao().getActiveSessionsOnce()
                        val alreadyRunning = activeSessions.any { it.activityType == type }
                        if (!alreadyRunning) {
                            val trackerRepo = com.example.data.repository.TrackerRepository(
                                dao = db.activityDao(),
                                bookDao = db.bookDao(),
                                firestoreSync = firestoreSync
                            )
                            trackerRepo.startSession(
                                activityType = type,
                                subType = subType.ifBlank { type },
                                dateKey = todayStr,
                                bookId = bookId,
                                bookTitle = bookTitle
                            )
                        }

                        prefs.clearInterruptedSession()
                        NotificationHelper.cancelNotification(context, NotificationHelper.NOTIFICATION_ID_CALL_PAUSE)

                        val label = if (type == "READING") "Book reading" else "Sleep"
                        showMainThreadToast(
                            context,
                            if (alreadyRunning) "$label timer is already running!" else "Started new $label timer!"
                        )
                    }

                    ACTION_DISMISS_NOTIFICATION -> {
                        val prefs = AwarenessPreferences(context)
                        prefs.clearInterruptedSession()
                        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, NotificationHelper.NOTIFICATION_ID_CALL_PAUSE)
                        NotificationHelper.cancelNotification(context, notifId)
                    }

                    ACTION_NAP_WAKE_UP -> {
                        val sessionId = intent.getLongExtra(EXTRA_ITEM_ID, -1L).takeIf { it > 0L }
                        NapAlarmController.wakeUpAndStopNap(context, sessionIdOverride = sessionId, endTimeMillis = now)
                        showMainThreadToast(context, "Woke up! Daytime nap recorded.")
                    }

                    ACTION_NAP_SNOOZE_10M -> {
                        val sessionId = intent.getLongExtra(EXTRA_ITEM_ID, -1L).takeIf { it > 0L }
                        NapAlarmController.snoozeNapAlarm(
                            context = context,
                            sessionIdOverride = sessionId,
                            snoozeMinutes = AwarenessPreferences.DEFAULT_NAP_SNOOZE_MINUTES,
                            nowMillis = now
                        )
                        showMainThreadToast(context, "Nap alarm snoozed — ringing again in 10 minutes")
                    }

                    ACTION_NAP_STOP_ALARM_KEEP_SLEEPING -> {
                        val sessionId = intent.getLongExtra(EXTRA_ITEM_ID, -1L).takeIf { it > 0L }
                        NapAlarmController.stopAlarmKeepSleeping(
                            context = context,
                            sessionIdOverride = sessionId
                        )
                        showMainThreadToast(context, "Alarm stopped — nap timer still running")
                    }
                }
            } catch (e: Exception) {
                Log.e("NotifActionReceiver", "Error processing notification action: $action", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showMainThreadToast(context: Context, message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
}
