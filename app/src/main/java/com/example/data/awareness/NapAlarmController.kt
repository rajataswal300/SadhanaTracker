package com.example.data.awareness

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.data.db.AppDatabase
import com.example.data.firestore.FirestoreSyncRepository
import com.example.data.repository.TrackerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Coordinates nap alarm lifecycle: triggering sound/vibration, volume-key/button snooze (10 min),
 * stopping alarm without stopping the nap timer, and waking up (stopping alarm + saving nap).
 */
object NapAlarmController {

    fun triggerNapAlarm(context: Context, sessionId: Long) {
        val appContext = context.applicationContext
        val prefs = AwarenessPreferences(appContext)
        prefs.setNapAlarmRinging(sessionId)

        val serviceIntent = Intent(appContext, NapAlarmService::class.java).apply {
            action = NapAlarmService.ACTION_START_ALARM
            putExtra(NapAlarmService.EXTRA_SESSION_ID, sessionId)
        }
        try {
            ContextCompat.startForegroundService(appContext, serviceIntent)
        } catch (_: Exception) {
            // Fallback to posting notification directly if FGS cannot start from background restriction
            NotificationHelper.showNapAlarmFallbackNotification(appContext, sessionId)
        }
    }

    fun stopAlarmAudioService(context: Context) {
        val appContext = context.applicationContext
        try {
            appContext.stopService(Intent(appContext, NapAlarmService::class.java))
        } catch (_: Exception) {
        }
        NotificationHelper.cancelNotification(appContext, NotificationHelper.NOTIFICATION_ID_NAP_ALARM)
    }

    @Synchronized
    fun trySnoozeFromVolumeKey(
        context: Context,
        sessionIdOverride: Long? = null,
        snoozeMinutes: Int = AwarenessPreferences.DEFAULT_NAP_SNOOZE_MINUTES,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val appContext = context.applicationContext
        val prefs = AwarenessPreferences(appContext)
        val state = prefs.getNapAlarmState()
        if (!state.isRinging) return false
        snoozeNapAlarm(
            context = appContext,
            sessionIdOverride = sessionIdOverride?.takeIf { it > 0L }
                ?: state.activeSessionId.takeIf { it > 0L },
            snoozeMinutes = snoozeMinutes,
            nowMillis = nowMillis
        )
        return true
    }

    @Synchronized
    fun snoozeNapAlarm(
        context: Context,
        sessionIdOverride: Long? = null,
        snoozeMinutes: Int = AwarenessPreferences.DEFAULT_NAP_SNOOZE_MINUTES,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val appContext = context.applicationContext
        val prefs = AwarenessPreferences(appContext)
        val resolvedSessionId = sessionIdOverride?.takeIf { it > 0L }
            ?: prefs.getNapAlarmState().activeSessionId
        val nextTriggerAtMillis = nowMillis + snoozeMinutes.coerceAtLeast(1) * 60_000L

        stopAlarmAudioService(appContext)

        if (resolvedSessionId > 0L) {
            prefs.setNapAlarmSnoozed(resolvedSessionId, nextTriggerAtMillis)
            SmartAwarenessScheduler.scheduleNapAlarm(appContext, resolvedSessionId, nextTriggerAtMillis)
            NotificationHelper.showNapSnoozedNotification(
                context = appContext,
                sessionId = resolvedSessionId,
                nextTriggerAtMillis = nextTriggerAtMillis
            )
        } else {
            prefs.clearNapAlarmState()
        }
        return nextTriggerAtMillis
    }

    fun stopAlarmKeepSleeping(
        context: Context,
        sessionIdOverride: Long? = null
    ) {
        val appContext = context.applicationContext
        val prefs = AwarenessPreferences(appContext)
        val resolvedSessionId = sessionIdOverride?.takeIf { it > 0L }
            ?: prefs.getNapAlarmState().activeSessionId

        stopAlarmAudioService(appContext)
        SmartAwarenessScheduler.cancelNapAlarm(appContext)

        if (resolvedSessionId > 0L) {
            prefs.setNapAlarmStoppedKeepSleeping(resolvedSessionId)
        } else {
            prefs.clearNapAlarmState()
        }
    }

    suspend fun wakeUpAndStopNap(
        context: Context,
        sessionIdOverride: Long? = null,
        endTimeMillis: Long = System.currentTimeMillis()
    ) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val prefs = AwarenessPreferences(appContext)
        val stateSessionId = prefs.getNapAlarmState().activeSessionId

        stopAlarmAudioService(appContext)
        SmartAwarenessScheduler.cancelNapAlarm(appContext)
        SmartAwarenessScheduler.cancelStaleNapCheck(appContext)
        prefs.clearNapAlarmState()
        NotificationHelper.cancelNotification(appContext, NotificationHelper.NOTIFICATION_ID_STALE_NAP)
        NotificationHelper.cancelNotification(appContext, NotificationHelper.NOTIFICATION_ID_MISSED_SLEEP)

        val db = AppDatabase.getInstance(appContext)
        val firestoreSync = FirestoreSyncRepository(appContext, db.activityDao(), db.bookDao())
        val trackerRepo = TrackerRepository(
            dao = db.activityDao(),
            bookDao = db.bookDao(),
            firestoreSync = firestoreSync
        )

        val targetId = sessionIdOverride?.takeIf { it > 0L }
            ?: stateSessionId.takeIf { it > 0L }
            ?: db.activityDao().getActiveSessionsOnce()
                .firstOrNull { it.activityType == "SLEEP" && (it.subType == "NAP" || it.subType == "DAY_NAP") }?.id

        if (targetId != null && targetId > 0L) {
            trackerRepo.stopSession(targetId, endTimeMillis)
        }
    }

    fun onNapSessionEnded(context: Context, sessionId: Long) {
        val appContext = context.applicationContext
        val prefs = AwarenessPreferences(appContext)
        val state = prefs.getNapAlarmState()
        if (state.activeSessionId == sessionId || state.activeSessionId <= 0L) {
            stopAlarmAudioService(appContext)
            SmartAwarenessScheduler.cancelNapAlarm(appContext)
            SmartAwarenessScheduler.cancelStaleNapCheck(appContext)
            prefs.clearNapAlarmState()
        }
        NotificationHelper.cancelNotification(appContext, NotificationHelper.NOTIFICATION_ID_STALE_NAP)
    }
}
