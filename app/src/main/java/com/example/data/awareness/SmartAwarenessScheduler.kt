package com.example.data.awareness

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.db.AppDatabase
import com.example.ui.screens.NapAlarmActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object SmartAwarenessScheduler {

    private const val TAG = "AwarenessScheduler"

    const val ACTION_CHECK_BEDTIME_REMINDER = "com.example.sadhana.ACTION_CHECK_BEDTIME_REMINDER"
    const val ACTION_CHECK_MORNING_MISSED_SLEEP = "com.example.sadhana.ACTION_CHECK_MORNING_MISSED_SLEEP"
    const val ACTION_CHECK_SADHANA_MORNING = "com.example.sadhana.ACTION_CHECK_SADHANA_MORNING"
    const val ACTION_CHECK_SADHANA_AFTERNOON = "com.example.sadhana.ACTION_CHECK_SADHANA_AFTERNOON"
    const val ACTION_CHECK_SADHANA_EVENING = "com.example.sadhana.ACTION_CHECK_SADHANA_EVENING"
    const val ACTION_NAP_ALARM_TRIGGER = "com.example.sadhana.ACTION_NAP_ALARM_TRIGGER"
    const val ACTION_CHECK_STALE_NAP = "com.example.sadhana.ACTION_CHECK_STALE_NAP"
    const val EXTRA_NAP_SESSION_ID = "extra_nap_session_id"

    const val STALE_NAP_THRESHOLD_MINUTES = 120L
    const val STALE_NAP_THRESHOLD_MS = STALE_NAP_THRESHOLD_MINUTES * 60_000L

    private const val REQUEST_CODE_BEDTIME = 501
    private const val REQUEST_CODE_MORNING_SLEEP = 502
    private const val REQUEST_CODE_SADHANA_MORNING = 503
    private const val REQUEST_CODE_SADHANA_AFTERNOON = 504
    private const val REQUEST_CODE_SADHANA_EVENING = 505
    private const val REQUEST_CODE_NAP_ALARM = 506
    private const val REQUEST_CODE_STALE_NAP = 507

    /**
     * Calculates the user's typical bedtime from past history, defaulting to 21:40 (9:40 PM).
     */
    suspend fun calculateTypicalBedtime(context: Context): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val prefs = AwarenessPreferences(context)
        val manualH = prefs.manualBedtimeHour
        val manualM = prefs.manualBedtimeMinute
        if (manualH != null && manualM != null) {
            return@withContext Pair(manualH, manualM)
        }

        try {
            val db = AppDatabase.getInstance(context)
            val summaries = db.activityDao().getAllDailySummariesOnce()
            val timeFormat12 = SimpleDateFormat("hh:mm a", Locale.getDefault())

            val bedtimes = summaries.mapNotNull { it.bedTimePreviousNight?.trim() }
                .filter { it.isNotBlank() }

            if (bedtimes.size >= 2) {
                var totalMinutes = 0
                var count = 0
                for (bt in bedtimes) {
                    try {
                        val parsed = timeFormat12.parse(bt)
                        if (parsed != null) {
                            val cal = Calendar.getInstance().apply { time = parsed }
                            var h = cal.get(Calendar.HOUR_OF_DAY)
                            val m = cal.get(Calendar.MINUTE)
                            // If bed time is between 6 PM and midnight: h in 18..23
                            // If bed time is between midnight and 3 AM: h in 0..3 (count as 24+h)
                            if (h < 12) h += 24
                            totalMinutes += (h * 60 + m)
                            count++
                        }
                    } catch (_: Exception) {}
                }
                if (count >= 2) {
                    var avgMins = totalMinutes / count
                    if (avgMins >= 24 * 60) avgMins -= 24 * 60
                    val avgHour = avgMins / 60
                    val avgMinute = avgMins % 60
                    return@withContext Pair(avgHour, avgMinute)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error calculating historical bedtime", e)
        }

        // Default: 21:40 (9:40 PM) as requested by user
        Pair(21, 40)
    }

    /**
     * Calculates typical wakeup time from past history, defaulting to 04:30 (4:30 AM).
     */
    suspend fun calculateTypicalWakeupTime(context: Context): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val prefs = AwarenessPreferences(context)
        val manualH = prefs.manualWakeupHour
        val manualM = prefs.manualWakeupMinute
        if (manualH != null && manualM != null) {
            return@withContext Pair(manualH, manualM)
        }

        try {
            val db = AppDatabase.getInstance(context)
            val summaries = db.activityDao().getAllDailySummariesOnce()
            val timeFormat12 = SimpleDateFormat("hh:mm a", Locale.getDefault())

            val wakeTimes = summaries.mapNotNull { it.wakeUpTime?.trim() }
                .filter { it.isNotBlank() }

            if (wakeTimes.size >= 2) {
                var totalMinutes = 0
                var count = 0
                for (wt in wakeTimes) {
                    try {
                        val parsed = timeFormat12.parse(wt)
                        if (parsed != null) {
                            val cal = Calendar.getInstance().apply { time = parsed }
                            val h = cal.get(Calendar.HOUR_OF_DAY)
                            val m = cal.get(Calendar.MINUTE)
                            totalMinutes += (h * 60 + m)
                            count++
                        }
                    } catch (_: Exception) {}
                }
                if (count >= 2) {
                    val avgMins = totalMinutes / count
                    val avgHour = avgMins / 60
                    val avgMinute = avgMins % 60
                    return@withContext Pair(avgHour, avgMinute)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error calculating historical wakeup time", e)
        }

        // Default: 04:30 AM
        Pair(4, 30)
    }

    /**
     * Reschedules all awareness alarms based on user preferences and historical sleep patterns.
     */
    suspend fun rescheduleAllAlarms(context: Context) {
        val prefs = AwarenessPreferences(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        // 1. Bedtime check alarm (at typical bedtime e.g. 21:40)
        if (prefs.isSleepReminderEnabled) {
            val (bedHour, bedMin) = calculateTypicalBedtime(context)
            scheduleDailyAlarm(context, alarmManager, ACTION_CHECK_BEDTIME_REMINDER, REQUEST_CODE_BEDTIME, bedHour, bedMin)
        } else {
            cancelAlarm(context, alarmManager, ACTION_CHECK_BEDTIME_REMINDER, REQUEST_CODE_BEDTIME)
        }

        // 2. Morning missed sleep check alarm (at typical wake time - 15 minutes, e.g. 04:15 AM)
        if (prefs.isMissedSleepPromptEnabled) {
            val (wakeHour, wakeMin) = calculateTypicalWakeupTime(context)
            // Schedule 15 minutes before typical wake up time
            var checkMin = wakeMin - 15
            var checkHour = wakeHour
            if (checkMin < 0) {
                checkMin += 60
                checkHour = (checkHour - 1 + 24) % 24
            }
            scheduleDailyAlarm(context, alarmManager, ACTION_CHECK_MORNING_MISSED_SLEEP, REQUEST_CODE_MORNING_SLEEP, checkHour, checkMin)
        } else {
            cancelAlarm(context, alarmManager, ACTION_CHECK_MORNING_MISSED_SLEEP, REQUEST_CODE_MORNING_SLEEP)
        }

        // 3. Sadhana pending reminders (Morning 8:00 AM, Afternoon 1:30 PM, Evening 7:30 PM)
        if (prefs.isSadhanaRemindersEnabled) {
            scheduleDailyAlarm(context, alarmManager, ACTION_CHECK_SADHANA_MORNING, REQUEST_CODE_SADHANA_MORNING, 8, 0)
            scheduleDailyAlarm(context, alarmManager, ACTION_CHECK_SADHANA_AFTERNOON, REQUEST_CODE_SADHANA_AFTERNOON, 13, 30)
            scheduleDailyAlarm(context, alarmManager, ACTION_CHECK_SADHANA_EVENING, REQUEST_CODE_SADHANA_EVENING, 19, 30)
        } else {
            cancelAlarm(context, alarmManager, ACTION_CHECK_SADHANA_MORNING, REQUEST_CODE_SADHANA_MORNING)
            cancelAlarm(context, alarmManager, ACTION_CHECK_SADHANA_AFTERNOON, REQUEST_CODE_SADHANA_AFTERNOON)
            cancelAlarm(context, alarmManager, ACTION_CHECK_SADHANA_EVENING, REQUEST_CODE_SADHANA_EVENING)
        }

        // 4. Reconcile active nap alarm & 2-hour stale nap check across reboots/updates
        try {
            val db = AppDatabase.getInstance(context)
            val activeNap = db.activityDao().getActiveSessionsOnce().firstOrNull {
                it.activityType == "SLEEP" && (it.subType == "NAP" || it.subType == "DAY_NAP")
            }
            if (activeNap != null) {
                val now = System.currentTimeMillis()
                val napState = prefs.getNapAlarmState()
                if (napState.activeSessionId == activeNap.id &&
                    !napState.isAlarmStoppedKeepSleeping &&
                    !napState.isRinging &&
                    napState.alarmTriggerAtMillis > 0L
                ) {
                    scheduleNapAlarm(context, activeNap.id, maxOf(napState.alarmTriggerAtMillis, now + 1000L))
                }
                scheduleStaleNapCheck(context, activeNap.id, activeNap.startTimeMillis)
            } else {
                cancelNapAlarm(context)
                cancelStaleNapCheck(context)
                val napState = prefs.getNapAlarmState()
                if (!napState.isRinging && napState.activeSessionId > 0L) {
                    prefs.clearNapAlarmState()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed reconciling nap alarms", e)
        }
    }

    fun scheduleNapAlarm(context: Context, sessionId: Long, triggerAtMillis: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, SadhanaAlarmReceiver::class.java).apply {
            action = ACTION_NAP_ALARM_TRIGGER
            putExtra(EXTRA_NAP_SESSION_ID, sessionId)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_NAP_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                val showIntent = Intent(context, NapAlarmActivity::class.java).apply {
                    putExtra(NapAlarmActivity.EXTRA_SESSION_ID, sessionId)
                }
                val showPendingIntent = PendingIntent.getActivity(
                    context,
                    REQUEST_CODE_NAP_ALARM + 10,
                    showIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAtMillis, showPendingIntent),
                    pendingIntent
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "Exact alarm restricted; using setAndAllowWhileIdle", se)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule nap alarm", e)
        }
    }

    fun cancelNapAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        cancelAlarm(context, alarmManager, ACTION_NAP_ALARM_TRIGGER, REQUEST_CODE_NAP_ALARM)
    }

    fun scheduleStaleNapCheck(context: Context, sessionId: Long, startTimeMillis: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAtMillis = maxOf(
            startTimeMillis + STALE_NAP_THRESHOLD_MS,
            System.currentTimeMillis() + 5_000L
        )
        val intent = Intent(context, SadhanaAlarmReceiver::class.java).apply {
            action = ACTION_CHECK_STALE_NAP
            putExtra(EXTRA_NAP_SESSION_ID, sessionId)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_STALE_NAP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to schedule stale nap check", e)
        }
    }

    fun cancelStaleNapCheck(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        cancelAlarm(context, alarmManager, ACTION_CHECK_STALE_NAP, REQUEST_CODE_STALE_NAP)
    }

    suspend fun checkAndTriggerStaleNapFlagIfNeeded(context: Context) = withContext(Dispatchers.IO) {
        val prefs = AwarenessPreferences(context)
        try {
            val db = AppDatabase.getInstance(context)
            val activeNap = db.activityDao().getActiveSessionsOnce().firstOrNull {
                it.activityType == "SLEEP" && (it.subType == "NAP" || it.subType == "DAY_NAP")
            }
            if (activeNap == null) {
                NotificationHelper.cancelNotification(context, NotificationHelper.NOTIFICATION_ID_STALE_NAP)
                return@withContext
            }

            val elapsedMs = (System.currentTimeMillis() - activeNap.startTimeMillis).coerceAtLeast(0L)
            if (elapsedMs >= STALE_NAP_THRESHOLD_MS && prefs.napStaleFlaggedSessionId != activeNap.id) {
                if (NotificationHelper.hasNotificationPermission(context)) {
                    NotificationHelper.showStaleNapMissingEndNotification(
                        context = context,
                        sessionId = activeNap.id,
                        startTimeMillis = activeNap.startTimeMillis,
                        elapsedMinutes = elapsedMs / 60_000L
                    )
                    prefs.napStaleFlaggedSessionId = activeNap.id
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error checking stale nap session", e)
        }
    }

    private fun scheduleDailyAlarm(
        context: Context,
        alarmManager: AlarmManager,
        action: String,
        requestCode: Int,
        hour: Int,
        minute: Int
    ) {
        val intent = Intent(context, SadhanaAlarmReceiver::class.java).apply {
            this.action = action
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            // If time has already passed today, schedule for tomorrow
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    calendar.timeInMillis,
                    pendingIntent
                )
            } else {
                alarmManager.set(
                    AlarmManager.RTC_WAKEUP,
                    calendar.timeInMillis,
                    pendingIntent
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule alarm for $action at $hour:$minute", e)
        }
    }

    private fun cancelAlarm(
        context: Context,
        alarmManager: AlarmManager,
        action: String,
        requestCode: Int
    ) {
        val intent = Intent(context, SadhanaAlarmReceiver::class.java).apply {
            this.action = action
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    suspend fun checkAndTriggerMissedSleepNotificationIfNeeded(context: Context) = withContext(Dispatchers.IO) {
        val prefs = AwarenessPreferences(context)
        if (!prefs.isMissedSleepPromptEnabled) return@withContext
        if (!NotificationHelper.hasNotificationPermission(context)) return@withContext

        try {
            val db = AppDatabase.getInstance(context)
            val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val todayStr = dateFormat.format(Date())

            val activeSessions = db.activityDao().getActiveSessionsOnce()
            val isSleepActive = activeSessions.any { it.activityType == "SLEEP" }

            if (isSleepActive) {
                NotificationHelper.cancelNotification(context, NotificationHelper.NOTIFICATION_ID_MISSED_SLEEP)
                return@withContext
            }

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
            } else {
                NotificationHelper.cancelNotification(context, NotificationHelper.NOTIFICATION_ID_MISSED_SLEEP)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error checking missed sleep notification", e)
        }
    }
}
