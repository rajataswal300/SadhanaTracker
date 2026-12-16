package com.example.data.awareness

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.db.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class SadhanaAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getInstance(context)
                val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val todayStr = dateFormat.format(Date())

                when (action) {
                    SmartAwarenessScheduler.ACTION_CHECK_BEDTIME_REMINDER -> {
                        // Check if sleep timer is already active or completed tonight
                        val activeSessions = db.activityDao().getActiveSessionsOnce()
                        val isSleepActive = activeSessions.any { it.activityType == "SLEEP" }

                        val tomorrowCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
                        val tomorrowStr = dateFormat.format(tomorrowCal.time)
                        val todaySessions = db.activityDao().getSessionsForDateOnce(todayStr)
                        val tomorrowSessions = db.activityDao().getSessionsForDateOnce(tomorrowStr)
                        val hasNightSleepStarted = (todaySessions + tomorrowSessions).any {
                            it.activityType == "SLEEP" && it.subType == "NIGHT_SLEEP"
                        }

                        if (!isSleepActive && !hasNightSleepStarted) {
                            val (h, m) = SmartAwarenessScheduler.calculateTypicalBedtime(context)
                            val cal = Calendar.getInstance().apply {
                                set(Calendar.HOUR_OF_DAY, h)
                                set(Calendar.MINUTE, m)
                            }
                            val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(cal.time)
                            NotificationHelper.showBedtimeReminderNotification(context, timeStr)
                        }
                    }

                    SmartAwarenessScheduler.ACTION_CHECK_MORNING_MISSED_SLEEP -> {
                        val activeSessions = db.activityDao().getActiveSessionsOnce()
                        val isSleepActive = activeSessions.any { it.activityType == "SLEEP" }

                        if (isSleepActive) {
                            NotificationHelper.cancelNotification(context, NotificationHelper.NOTIFICATION_ID_MISSED_SLEEP)
                        } else {
                            val todaySummary = db.activityDao().getDailySummaryOnce(todayStr)
                            val todaySessions = db.activityDao().getSessionsForDateOnce(todayStr)
                            val hasNightSleepSession = todaySessions.any { it.activityType == "SLEEP" && it.subType == "NIGHT_SLEEP" }

                            val isBedMissing = todaySummary?.bedTimePreviousNight.isNullOrBlank() && !hasNightSleepSession
                            val isWakeMissing = todaySummary?.wakeUpTime.isNullOrBlank() && !hasNightSleepSession

                            if (isBedMissing || isWakeMissing) {
                                NotificationHelper.showMissedSleepMorningNotification(
                                    context = context,
                                    yesterdayDateKey = todayStr,
                                    isBedMissing = isBedMissing,
                                    isWakeMissing = isWakeMissing
                                )
                            }
                        }
                    }

                    SmartAwarenessScheduler.ACTION_CHECK_SADHANA_MORNING,
                    SmartAwarenessScheduler.ACTION_CHECK_SADHANA_AFTERNOON,
                    SmartAwarenessScheduler.ACTION_CHECK_SADHANA_EVENING -> {
                        val timeOfDay = when (action) {
                            SmartAwarenessScheduler.ACTION_CHECK_SADHANA_MORNING -> "Morning"
                            SmartAwarenessScheduler.ACTION_CHECK_SADHANA_AFTERNOON -> "Afternoon"
                            else -> "Evening"
                        }

                        // Collect pending items for today
                        val pendingList = mutableListOf<PendingSadhanaItem>()

                        // 1. Checklist Toggles
                        val allChecklistItems = db.activityDao().getAllChecklistItemsOnce()
                        val completions = db.activityDao().getChecklistCompletionsForDateOnce(todayStr)
                        val completedItemIds = completions.filter { it.isCompleted }.map { it.itemId }.toSet()

                        allChecklistItems.forEach { item ->
                            if (!completedItemIds.contains(item.id)) {
                                pendingList.add(PendingSadhanaItem(item.id, "CHECKLIST", item.title))
                            }
                        }

                        // 2. Reading
                        val todaySessions = db.activityDao().getSessionsForDateOnce(todayStr)
                        val activeSessions = db.activityDao().getActiveSessionsOnce()
                        val hasReading = todaySessions.any { it.activityType == "READING" && it.durationMinutes > 0 } ||
                                activeSessions.any { it.activityType == "READING" }
                        if (!hasReading) {
                            pendingList.add(PendingSadhanaItem(-101, "READING", "Book Reading"))
                        }

                        // 3. Lecture
                        val summary = db.activityDao().getDailySummaryOnce(todayStr)
                        if (summary?.prabhupadaLectureWatched != true) {
                            val prefs = AwarenessPreferences(context)
                            val lectureTitle = if (!prefs.lecturePlaylistId.isNullOrBlank()) {
                                "Prabhupada Lecture (Video #${prefs.lectureCurrentVideoIndex})"
                            } else {
                                "Prabhupada Lecture"
                            }
                            pendingList.add(PendingSadhanaItem(-102, "LECTURE", lectureTitle))
                        }

                        // 4. Chanting completed at morning
                        if (summary?.chanted16Rounds != true) {
                            pendingList.add(PendingSadhanaItem(-103, "CHANTED", "Chanting completed at morning"))
                        }

                        if (pendingList.isNotEmpty()) {
                            NotificationHelper.showSadhanaPendingNotification(
                                context,
                                timeOfDay,
                                pendingList,
                                todayStr
                            )
                        }
                    }

                    SmartAwarenessScheduler.ACTION_NAP_ALARM_TRIGGER -> {
                        val prefs = AwarenessPreferences(context)
                        val napState = prefs.getNapAlarmState()
                        val targetId = intent.getLongExtra(SmartAwarenessScheduler.EXTRA_NAP_SESSION_ID, -1L)
                            .takeIf { it > 0L } ?: napState.activeSessionId
                        val activeNap = db.activityDao().getActiveSessionsOnce().firstOrNull {
                            it.activityType == "SLEEP" && (it.subType == "NAP" || it.subType == "DAY_NAP") &&
                                (targetId <= 0L || it.id == targetId)
                        }
                        if (activeNap != null && !napState.isAlarmStoppedKeepSleeping) {
                            NapAlarmController.triggerNapAlarm(context, activeNap.id)
                        } else {
                            NapAlarmController.stopAlarmAudioService(context)
                            prefs.clearNapAlarmState()
                        }
                        return@launch
                    }

                    SmartAwarenessScheduler.ACTION_CHECK_STALE_NAP -> {
                        SmartAwarenessScheduler.checkAndTriggerStaleNapFlagIfNeeded(context)
                        return@launch
                    }
                }

                // Reschedule for next occurrence
                SmartAwarenessScheduler.rescheduleAllAlarms(context)
            } catch (e: Exception) {
                Log.e("SadhanaAlarmReceiver", "Error processing alarm action: $action", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
