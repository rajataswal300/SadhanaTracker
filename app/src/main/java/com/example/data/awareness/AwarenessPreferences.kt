package com.example.data.awareness

import android.content.Context
import android.content.SharedPreferences

data class InterruptedSession(
    val sessionId: Long,
    val activityType: String, // "SLEEP" or "READING"
    val subType: String,
    val bookId: Long?,
    val bookTitle: String?,
    val dateKey: String,
    val startTimeMillis: Long,
    val pausedAtMillis: Long
)

class AwarenessPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("sadhana_awareness_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_SLEEP_REMINDER_ENABLED = "sleep_reminder_enabled"
        private const val KEY_MISSED_SLEEP_PROMPT_ENABLED = "missed_sleep_prompt_enabled"
        private const val KEY_SADHANA_REMINDERS_ENABLED = "sadhana_reminders_enabled"
        private const val KEY_CALL_AWARENESS_ENABLED = "call_awareness_enabled"

        private const val KEY_MANUAL_BEDTIME_HOUR = "manual_bedtime_hour"
        private const val KEY_MANUAL_BEDTIME_MINUTE = "manual_bedtime_minute"
        private const val KEY_MANUAL_WAKEUP_HOUR = "manual_wakeup_hour"
        private const val KEY_MANUAL_WAKEUP_MINUTE = "manual_wakeup_minute"

        private const val KEY_INTERRUPTED_SESSION_ID = "interrupted_session_id"
        private const val KEY_INTERRUPTED_TYPE = "interrupted_type"
        private const val KEY_INTERRUPTED_SUBTYPE = "interrupted_subtype"
        private const val KEY_INTERRUPTED_BOOK_ID = "interrupted_book_id"
        private const val KEY_INTERRUPTED_BOOK_TITLE = "interrupted_book_title"
        private const val KEY_INTERRUPTED_DATE_KEY = "interrupted_date_key"
        private const val KEY_INTERRUPTED_START_MS = "interrupted_start_ms"
        private const val KEY_INTERRUPTED_PAUSED_MS = "interrupted_paused_ms"
    }

    var isSleepReminderEnabled: Boolean
        get() = prefs.getBoolean(KEY_SLEEP_REMINDER_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SLEEP_REMINDER_ENABLED, value).apply()

    var isMissedSleepPromptEnabled: Boolean
        get() = prefs.getBoolean(KEY_MISSED_SLEEP_PROMPT_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_MISSED_SLEEP_PROMPT_ENABLED, value).apply()

    var isSadhanaRemindersEnabled: Boolean
        get() = prefs.getBoolean(KEY_SADHANA_REMINDERS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SADHANA_REMINDERS_ENABLED, value).apply()

    var isCallAwarenessEnabled: Boolean
        get() = prefs.getBoolean(KEY_CALL_AWARENESS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_CALL_AWARENESS_ENABLED, value).apply()

    var manualBedtimeHour: Int?
        get() {
            val v = prefs.getInt(KEY_MANUAL_BEDTIME_HOUR, -1)
            return if (v != -1) v else null
        }
        set(value) {
            if (value != null) prefs.edit().putInt(KEY_MANUAL_BEDTIME_HOUR, value).apply()
            else prefs.edit().remove(KEY_MANUAL_BEDTIME_HOUR).apply()
        }

    var manualBedtimeMinute: Int?
        get() {
            val v = prefs.getInt(KEY_MANUAL_BEDTIME_MINUTE, -1)
            return if (v != -1) v else null
        }
        set(value) {
            if (value != null) prefs.edit().putInt(KEY_MANUAL_BEDTIME_MINUTE, value).apply()
            else prefs.edit().remove(KEY_MANUAL_BEDTIME_MINUTE).apply()
        }

    var manualWakeupHour: Int?
        get() {
            val v = prefs.getInt(KEY_MANUAL_WAKEUP_HOUR, -1)
            return if (v != -1) v else null
        }
        set(value) {
            if (value != null) prefs.edit().putInt(KEY_MANUAL_WAKEUP_HOUR, value).apply()
            else prefs.edit().remove(KEY_MANUAL_WAKEUP_HOUR).apply()
        }

    var manualWakeupMinute: Int?
        get() {
            val v = prefs.getInt(KEY_MANUAL_WAKEUP_MINUTE, -1)
            return if (v != -1) v else null
        }
        set(value) {
            if (value != null) prefs.edit().putInt(KEY_MANUAL_WAKEUP_MINUTE, value).apply()
            else prefs.edit().remove(KEY_MANUAL_WAKEUP_MINUTE).apply()
        }

    fun saveInterruptedSession(session: InterruptedSession) {
        prefs.edit()
            .putLong(KEY_INTERRUPTED_SESSION_ID, session.sessionId)
            .putString(KEY_INTERRUPTED_TYPE, session.activityType)
            .putString(KEY_INTERRUPTED_SUBTYPE, session.subType)
            .putLong(KEY_INTERRUPTED_BOOK_ID, session.bookId ?: -1L)
            .putString(KEY_INTERRUPTED_BOOK_TITLE, session.bookTitle ?: "")
            .putString(KEY_INTERRUPTED_DATE_KEY, session.dateKey)
            .putLong(KEY_INTERRUPTED_START_MS, session.startTimeMillis)
            .putLong(KEY_INTERRUPTED_PAUSED_MS, session.pausedAtMillis)
            .apply()
    }

    fun getInterruptedSession(): InterruptedSession? {
        val id = prefs.getLong(KEY_INTERRUPTED_SESSION_ID, -1L)
        if (id == -1L) return null
        val type = prefs.getString(KEY_INTERRUPTED_TYPE, null) ?: return null
        val subType = prefs.getString(KEY_INTERRUPTED_SUBTYPE, "") ?: ""
        val rawBookId = prefs.getLong(KEY_INTERRUPTED_BOOK_ID, -1L)
        val bookId = if (rawBookId != -1L) rawBookId else null
        val bookTitle = prefs.getString(KEY_INTERRUPTED_BOOK_TITLE, null)?.ifEmpty { null }
        val dateKey = prefs.getString(KEY_INTERRUPTED_DATE_KEY, "") ?: ""
        val startMs = prefs.getLong(KEY_INTERRUPTED_START_MS, 0L)
        val pausedMs = prefs.getLong(KEY_INTERRUPTED_PAUSED_MS, 0L)

        return InterruptedSession(
            sessionId = id,
            activityType = type,
            subType = subType,
            bookId = bookId,
            bookTitle = bookTitle,
            dateKey = dateKey,
            startTimeMillis = startMs,
            pausedAtMillis = pausedMs
        )
    }

    fun clearInterruptedSession() {
        prefs.edit()
            .remove(KEY_INTERRUPTED_SESSION_ID)
            .remove(KEY_INTERRUPTED_TYPE)
            .remove(KEY_INTERRUPTED_SUBTYPE)
            .remove(KEY_INTERRUPTED_BOOK_ID)
            .remove(KEY_INTERRUPTED_BOOK_TITLE)
            .remove(KEY_INTERRUPTED_DATE_KEY)
            .remove(KEY_INTERRUPTED_START_MS)
            .remove(KEY_INTERRUPTED_PAUSED_MS)
            .apply()
    }
}
