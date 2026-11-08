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

                        val todaySessions = db.activityDao().getSessionsForDateOnce(todayStr)
                        val hasNightSleepStarted = todaySessions.any { it.activityType == "SLEEP" && it.subType == "NIGHT_SLEEP" }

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
                        // Look at yesterday's date to check if night sleep was logged
                        val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
                        val yesterdayStr = dateFormat.format(yesterdayCal.time)

                        val activeSessions = db.activityDao().getActiveSessionsOnce()
                        val isSleepActive = activeSessions.any { it.activityType == "SLEEP" }

                        val yesterdaySessions = db.activityDao().getSessionsForDateOnce(yesterdayStr)
                        val hadNightSleep = yesterdaySessions.any { it.activityType == "SLEEP" && it.subType == "NIGHT_SLEEP" }

                        val yesterdaySummary = db.activityDao().getDailySummaryOnce(yesterdayStr)
                        val hasBedOrWake = !yesterdaySummary?.bedTimePreviousNight.isNullOrBlank() || !yesterdaySummary?.wakeUpTime.isNullOrBlank()

                        if (!isSleepActive && !hadNightSleep && !hasBedOrWake) {
                            NotificationHelper.showMissedSleepMorningNotification(context, yesterdayStr)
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
                            pendingList.add(PendingSadhanaItem(-102, "LECTURE", "Prabhupada Lecture"))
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
