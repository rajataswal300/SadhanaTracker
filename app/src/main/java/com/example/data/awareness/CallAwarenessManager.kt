package com.example.data.awareness

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.db.AppDatabase
import com.example.data.firestore.FirestoreSyncRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object CallAwarenessManager {

    private const val TAG = "CallAwareness"
    private var isListening = false
    private var callbackApi31: Any? = null
    private val callStateMutex = Mutex()

    fun hasPhoneStatePermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {}
    }

    /**
     * Handles call state transitions asynchronously (used by TelephonyCallback and unit tests).
     */
    fun onCallStateChanged(context: Context, state: Int) {
        val appContext = context.applicationContext ?: context
        CoroutineScope(Dispatchers.IO).launch {
            handleCallStateChangedSuspend(appContext, state)
        }
    }

    /**
     * Serialized suspend entry point used directly by PhoneCallReceiver with goAsync()
     * so Room/SharedPreferences/Notification updates complete reliably even in background.
     */
    suspend fun handleCallStateChangedSuspend(context: Context, state: Int) {
        val appContext = context.applicationContext ?: context
        val prefs = AwarenessPreferences(appContext)
        if (!prefs.isCallAwarenessEnabled) return

        callStateMutex.withLock {
            when (state) {
                TelephonyManager.CALL_STATE_OFFHOOK -> {
                    handleCallAnsweredLocked(appContext, prefs)
                }
                TelephonyManager.CALL_STATE_IDLE -> {
                    handleCallEndedLocked(appContext, prefs)
                }
            }
        }
    }

    private suspend fun handleCallAnsweredLocked(context: Context, prefs: AwarenessPreferences) {
        try {
            val db = AppDatabase.getInstance(context)
            val activeSessions = db.activityDao().getActiveSessionsOnce()

            // Only auto-pause active READING sessions (never stop overnight SLEEP timers)
            val activeSession = activeSessions.firstOrNull { it.activityType == "READING" }
            if (activeSession != null) {
                val now = System.currentTimeMillis()
                val durationMs = (now - activeSession.startTimeMillis).coerceAtLeast(0L)
                val durationMins = durationMs / (1000 * 60)

                // 1. Save state so user is prompted to continue after the call finishes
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

                val firestoreSync = FirestoreSyncRepository(context, db.activityDao(), db.bookDao(), prefs)
                firestoreSync.syncSessionToCloud(updated)

                Log.d(TAG, "Stopped ${activeSession.activityType} session due to answered call (elapsed $durationMins min)")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error handling call answered in CallAwarenessManager", e)
        }
    }

    private fun handleCallEndedLocked(context: Context, prefs: AwarenessPreferences) {
        val interrupted = prefs.getInterruptedSession() ?: return
        if (prefs.hasNotifiedInterruptedSession) return

        prefs.hasNotifiedInterruptedSession = true
        Log.d(TAG, "Call ended, prompting continue for ${interrupted.activityType}")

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
        if (!hasPhoneStatePermission(context)) return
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
