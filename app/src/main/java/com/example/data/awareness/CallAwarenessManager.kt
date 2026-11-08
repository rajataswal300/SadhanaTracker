package com.example.data.awareness

import android.content.Context
import android.os.Build
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import com.example.data.db.AppDatabase
import com.example.data.firestore.FirestoreSyncRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object CallAwarenessManager {

    private const val TAG = "CallAwareness"
    private var isListening = false
    private var callbackApi31: Any? = null

    /**
     * Handles call state transitions (either from PhoneCallReceiver or TelephonyCallback)
     */
    fun onCallStateChanged(context: Context, state: Int) {
        val prefs = AwarenessPreferences(context)
        if (!prefs.isCallAwarenessEnabled) return

        when (state) {
            TelephonyManager.CALL_STATE_OFFHOOK -> {
                // Call answered / in progress
                handleCallAnswered(context, prefs)
            }
            TelephonyManager.CALL_STATE_IDLE -> {
                // Call finished
                handleCallEnded(context, prefs)
            }
        }
    }

    private fun handleCallAnswered(context: Context, prefs: AwarenessPreferences) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getInstance(context)
                val activeSessions = db.activityDao().getActiveSessionsOnce()

                // Check for active READING or SLEEP session
                val activeSession = activeSessions.firstOrNull { it.activityType == "READING" || it.activityType == "SLEEP" }
                if (activeSession != null) {
                    val now = System.currentTimeMillis()
                    val durationMs = (now - activeSession.startTimeMillis).coerceAtLeast(0L)
                    val durationMins = durationMs / (1000 * 60)

                    // 1. Save state so it can be resumed
                    val interrupted = InterruptedSession(
                        sessionId = activeSession.id,
                        activityType = activeSession.activityType,
                        subType = activeSession.subType,
                        bookId = activeSession.bookId,
                        bookTitle = activeSession.bookTitle,
                        dateKey = activeSession.dateKey,
                        startTimeMillis = activeSession.startTimeMillis,
                        pausedAtMillis = now
                    )
                    prefs.saveInterruptedSession(interrupted)

                    // 2. Stop and safely record the elapsed session
                    val updated = activeSession.copy(
                        endTimeMillis = now,
                        durationMinutes = durationMins
                    )
                    db.activityDao().updateSession(updated)

                    val firestoreSync = FirestoreSyncRepository(context, db.activityDao(), db.bookDao())
                    firestoreSync.syncSessionToCloud(updated)

                    Log.d(TAG, "Stopped ${activeSession.activityType} session due to incoming/answered call (elapsed $durationMins min)")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling call answered in CallAwarenessManager", e)
            }
        }
    }

    private fun handleCallEnded(context: Context, prefs: AwarenessPreferences) {
        val interrupted = prefs.getInterruptedSession() ?: return
        Log.d(TAG, "Call ended, prompting resume for ${interrupted.activityType}")

        NotificationHelper.showCallInterruptedNotification(
            context = context,
            activityType = interrupted.activityType,
            subType = interrupted.subType,
            bookId = interrupted.bookId,
            bookTitle = interrupted.bookTitle
        )
    }

    /**
     * Registers TelephonyCallback on Android 12+ for instant active call state updates while app is active.
     */
    fun startMonitoring(context: Context) {
        if (isListening) return
        val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) {
                        CallAwarenessManager.onCallStateChanged(context, state)
                    }
                }
                telephonyManager.registerTelephonyCallback(context.mainExecutor, callback)
                callbackApi31 = callback
                isListening = true
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "READ_PHONE_STATE permission not granted for TelephonyCallback: ${e.message}")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register TelephonyCallback: ${e.message}")
        }
    }

    fun stopMonitoring(context: Context) {
        if (!isListening) return
        val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val callback = callbackApi31 as? TelephonyCallback
                if (callback != null) {
                    telephonyManager.unregisterTelephonyCallback(callback)
                }
            }
        } catch (_: Exception) {}
        callbackApi31 = null
        isListening = false
    }
}
