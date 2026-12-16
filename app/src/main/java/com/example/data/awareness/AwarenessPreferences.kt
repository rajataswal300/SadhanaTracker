package com.example.data.awareness

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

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

data class LecturePlaylistItem(
    val playlistId: String,
    val url: String,
    val title: String? = null,
    val currentVideoIndex: Int = 1,
    val totalVideos: Int? = null,
    val currentVideoId: String? = null,
    val currentVideoTitle: String? = null,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class NapAlarmState(
    val napDurationMinutes: Int = AwarenessPreferences.DEFAULT_NAP_DURATION_MINUTES,
    val activeSessionId: Long = -1L,
    val alarmTriggerAtMillis: Long = 0L,
    val isRinging: Boolean = false,
    val isSnoozed: Boolean = false,
    val isAlarmStoppedKeepSleeping: Boolean = false,
    val staleFlaggedSessionId: Long = -1L
) {
    val hasScheduledAlarm: Boolean
        get() = activeSessionId > 0L && alarmTriggerAtMillis > 0L && !isRinging && !isAlarmStoppedKeepSleeping
}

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
        private const val KEY_INTERRUPTED_NOTIFIED = "interrupted_notified"

        private const val KEY_LECTURE_PLAYLIST_URL = "lecture_playlist_url"
        private const val KEY_LECTURE_PLAYLIST_ID = "lecture_playlist_id"
        private const val KEY_LECTURE_PLAYLIST_TITLE = "lecture_playlist_title"
        private const val KEY_LECTURE_CURRENT_VIDEO_INDEX = "lecture_current_video_index"
        private const val KEY_LECTURE_CURRENT_VIDEO_ID = "lecture_current_video_id"
        private const val KEY_LECTURE_CURRENT_VIDEO_TITLE = "lecture_current_video_title"
        private const val KEY_LECTURE_TOTAL_VIDEOS = "lecture_total_videos"
        private const val KEY_LECTURE_LAST_ADVANCED_DATE = "lecture_last_advanced_date"
        private const val KEY_LECTURE_LAST_ADVANCED_PLAYLIST_ID = "lecture_last_advanced_playlist_id"
        private const val KEY_LECTURE_UPDATED_AT_MILLIS = "lecture_updated_at_millis"
        private const val KEY_LECTURE_PLAYLISTS_JSON = "lecture_playlists_json"
        private const val KEY_LECTURE_ACTIVE_PLAYLIST_ID = "lecture_active_playlist_id"

        private const val KEY_MAYA_PLAYLISTS_JSON = "maya_playlists_json"
        private const val KEY_MAYA_ACTIVE_PLAYLIST_ID = "maya_active_playlist_id"
        private const val KEY_MAYA_UPDATED_AT_MILLIS = "maya_updated_at_millis"

        private const val KEY_CHANTED_PLAYLISTS_JSON = "chanted_playlists_json"
        private const val KEY_CHANTED_ACTIVE_PLAYLIST_ID = "chanted_active_playlist_id"
        private const val KEY_CHANTED_LAST_ADVANCED_DATE = "chanted_last_advanced_date"
        private const val KEY_CHANTED_LAST_ADVANCED_PLAYLIST_ID = "chanted_last_advanced_playlist_id"
        private const val KEY_CHANTED_UPDATED_AT_MILLIS = "chanted_updated_at_millis"

        private const val KEY_NOTIFICATION_PERMISSION_PROMPTED = "notification_permission_prompted"
        private const val KEY_PHONE_STATE_PERMISSION_PROMPTED = "phone_state_permission_prompted"

        const val DEFAULT_NAP_DURATION_MINUTES = 25
        const val MIN_NAP_DURATION_MINUTES = 1
        const val MAX_NAP_DURATION_MINUTES = 240
        const val DEFAULT_NAP_SNOOZE_MINUTES = 10

        private const val KEY_NAP_DURATION_MINUTES = "nap_duration_minutes"
        private const val KEY_NAP_ALARM_SESSION_ID = "nap_alarm_session_id"
        private const val KEY_NAP_ALARM_TRIGGER_AT_MS = "nap_alarm_trigger_at_ms"
        private const val KEY_NAP_ALARM_IS_RINGING = "nap_alarm_is_ringing"
        private const val KEY_NAP_ALARM_IS_SNOOZED = "nap_alarm_is_snoozed"
        private const val KEY_NAP_ALARM_STOPPED_KEEP_SLEEPING = "nap_alarm_stopped_keep_sleeping"
        private const val KEY_NAP_STALE_FLAGGED_SESSION_ID = "nap_stale_flagged_session_id"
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

    var hasPromptedNotificationPermission: Boolean
        get() = prefs.getBoolean(KEY_NOTIFICATION_PERMISSION_PROMPTED, false)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFICATION_PERMISSION_PROMPTED, value).apply()

    var hasPromptedPhoneStatePermission: Boolean
        get() = prefs.getBoolean(KEY_PHONE_STATE_PERMISSION_PROMPTED, false)
        set(value) = prefs.edit().putBoolean(KEY_PHONE_STATE_PERMISSION_PROMPTED, value).apply()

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

    var hasNotifiedInterruptedSession: Boolean
        get() = prefs.getBoolean(KEY_INTERRUPTED_NOTIFIED, false)
        set(value) = prefs.edit().putBoolean(KEY_INTERRUPTED_NOTIFIED, value).apply()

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
            .putBoolean(KEY_INTERRUPTED_NOTIFIED, false)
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
            .remove(KEY_INTERRUPTED_NOTIFIED)
            .apply()
    }

    fun registerPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener
    ) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener
    ) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    var napDurationMinutes: Int
        get() = prefs.getInt(KEY_NAP_DURATION_MINUTES, DEFAULT_NAP_DURATION_MINUTES)
            .coerceIn(MIN_NAP_DURATION_MINUTES, MAX_NAP_DURATION_MINUTES)
        set(value) {
            val clamped = value.coerceIn(MIN_NAP_DURATION_MINUTES, MAX_NAP_DURATION_MINUTES)
            prefs.edit().putInt(KEY_NAP_DURATION_MINUTES, clamped).apply()
        }

    var napStaleFlaggedSessionId: Long
        get() = prefs.getLong(KEY_NAP_STALE_FLAGGED_SESSION_ID, -1L)
        set(value) {
            prefs.edit().putLong(KEY_NAP_STALE_FLAGGED_SESSION_ID, value).apply()
        }

    fun getNapAlarmState(): NapAlarmState {
        return NapAlarmState(
            napDurationMinutes = napDurationMinutes,
            activeSessionId = prefs.getLong(KEY_NAP_ALARM_SESSION_ID, -1L),
            alarmTriggerAtMillis = prefs.getLong(KEY_NAP_ALARM_TRIGGER_AT_MS, 0L),
            isRinging = prefs.getBoolean(KEY_NAP_ALARM_IS_RINGING, false),
            isSnoozed = prefs.getBoolean(KEY_NAP_ALARM_IS_SNOOZED, false),
            isAlarmStoppedKeepSleeping = prefs.getBoolean(KEY_NAP_ALARM_STOPPED_KEEP_SLEEPING, false),
            staleFlaggedSessionId = napStaleFlaggedSessionId
        )
    }

    fun setTimedNapScheduled(sessionId: Long, triggerAtMillis: Long) {
        prefs.edit()
            .putLong(KEY_NAP_ALARM_SESSION_ID, sessionId)
            .putLong(KEY_NAP_ALARM_TRIGGER_AT_MS, triggerAtMillis)
            .putBoolean(KEY_NAP_ALARM_IS_RINGING, false)
            .putBoolean(KEY_NAP_ALARM_IS_SNOOZED, false)
            .putBoolean(KEY_NAP_ALARM_STOPPED_KEEP_SLEEPING, false)
            .apply()
    }

    fun setNapAlarmRinging(sessionId: Long) {
        prefs.edit()
            .putLong(KEY_NAP_ALARM_SESSION_ID, sessionId)
            .putLong(KEY_NAP_ALARM_TRIGGER_AT_MS, 0L)
            .putBoolean(KEY_NAP_ALARM_IS_RINGING, true)
            .putBoolean(KEY_NAP_ALARM_IS_SNOOZED, false)
            .putBoolean(KEY_NAP_ALARM_STOPPED_KEEP_SLEEPING, false)
            .apply()
    }

    fun setNapAlarmSnoozed(sessionId: Long, nextTriggerAtMillis: Long) {
        prefs.edit()
            .putLong(KEY_NAP_ALARM_SESSION_ID, sessionId)
            .putLong(KEY_NAP_ALARM_TRIGGER_AT_MS, nextTriggerAtMillis)
            .putBoolean(KEY_NAP_ALARM_IS_RINGING, false)
            .putBoolean(KEY_NAP_ALARM_IS_SNOOZED, true)
            .putBoolean(KEY_NAP_ALARM_STOPPED_KEEP_SLEEPING, false)
            .apply()
    }

    fun setNapAlarmStoppedKeepSleeping(sessionId: Long) {
        prefs.edit()
            .putLong(KEY_NAP_ALARM_SESSION_ID, sessionId)
            .putLong(KEY_NAP_ALARM_TRIGGER_AT_MS, 0L)
            .putBoolean(KEY_NAP_ALARM_IS_RINGING, false)
            .putBoolean(KEY_NAP_ALARM_IS_SNOOZED, false)
            .putBoolean(KEY_NAP_ALARM_STOPPED_KEEP_SLEEPING, true)
            .apply()
    }

    fun clearNapAlarmState() {
        prefs.edit()
            .remove(KEY_NAP_ALARM_SESSION_ID)
            .remove(KEY_NAP_ALARM_TRIGGER_AT_MS)
            .remove(KEY_NAP_ALARM_IS_RINGING)
            .remove(KEY_NAP_ALARM_IS_SNOOZED)
            .remove(KEY_NAP_ALARM_STOPPED_KEEP_SLEEPING)
            .remove(KEY_NAP_STALE_FLAGGED_SESSION_ID)
            .apply()
    }

    var lecturePlaylistUrl: String?
        get() = prefs.getString(KEY_LECTURE_PLAYLIST_URL, null)
        set(value) {
            if (value != null) prefs.edit().putString(KEY_LECTURE_PLAYLIST_URL, value).apply()
            else prefs.edit().remove(KEY_LECTURE_PLAYLIST_URL).apply()
        }

    var lecturePlaylistId: String?
        get() = prefs.getString(KEY_LECTURE_PLAYLIST_ID, null)
        set(value) {
            if (value != null) prefs.edit().putString(KEY_LECTURE_PLAYLIST_ID, value).apply()
            else prefs.edit().remove(KEY_LECTURE_PLAYLIST_ID).apply()
        }

    var lecturePlaylistTitle: String?
        get() = prefs.getString(KEY_LECTURE_PLAYLIST_TITLE, null)
        set(value) {
            if (value != null) prefs.edit().putString(KEY_LECTURE_PLAYLIST_TITLE, value).apply()
            else prefs.edit().remove(KEY_LECTURE_PLAYLIST_TITLE).apply()
        }

    var lectureCurrentVideoIndex: Int
        get() = prefs.getInt(KEY_LECTURE_CURRENT_VIDEO_INDEX, 1).coerceAtLeast(1)
        set(value) {
            prefs.edit()
                .putInt(KEY_LECTURE_CURRENT_VIDEO_INDEX, value.coerceAtLeast(1))
                .putLong(KEY_LECTURE_UPDATED_AT_MILLIS, System.currentTimeMillis())
                .apply()
        }

    var lectureTotalVideos: Int?
        get() {
            val v = prefs.getInt(KEY_LECTURE_TOTAL_VIDEOS, -1)
            return if (v != -1) v else null
        }
        set(value) {
            val editor = prefs.edit()
            if (value != null) editor.putInt(KEY_LECTURE_TOTAL_VIDEOS, value)
            else editor.remove(KEY_LECTURE_TOTAL_VIDEOS)
            editor.putLong(KEY_LECTURE_UPDATED_AT_MILLIS, System.currentTimeMillis())
            editor.apply()
        }

    var lectureLastAdvancedDate: String?
        get() = prefs.getString(KEY_LECTURE_LAST_ADVANCED_DATE, null)
        set(value) {
            val editor = prefs.edit()
            if (value != null) editor.putString(KEY_LECTURE_LAST_ADVANCED_DATE, value)
            else editor.remove(KEY_LECTURE_LAST_ADVANCED_DATE)
            editor.putLong(KEY_LECTURE_UPDATED_AT_MILLIS, System.currentTimeMillis())
            editor.apply()
        }

    var lectureCurrentVideoId: String?
        get() = prefs.getString(KEY_LECTURE_CURRENT_VIDEO_ID, null)
        set(value) {
            val editor = prefs.edit()
            if (value != null) editor.putString(KEY_LECTURE_CURRENT_VIDEO_ID, value)
            else editor.remove(KEY_LECTURE_CURRENT_VIDEO_ID)
            editor.apply()
        }

    var lectureCurrentVideoTitle: String?
        get() = prefs.getString(KEY_LECTURE_CURRENT_VIDEO_TITLE, null)
        set(value) {
            val editor = prefs.edit()
            if (value != null) editor.putString(KEY_LECTURE_CURRENT_VIDEO_TITLE, value)
            else editor.remove(KEY_LECTURE_CURRENT_VIDEO_TITLE)
            editor.apply()
        }

    var lectureLastAdvancedPlaylistId: String?
        get() = prefs.getString(KEY_LECTURE_LAST_ADVANCED_PLAYLIST_ID, null)
        set(value) {
            val editor = prefs.edit()
            if (value != null) editor.putString(KEY_LECTURE_LAST_ADVANCED_PLAYLIST_ID, value)
            else editor.remove(KEY_LECTURE_LAST_ADVANCED_PLAYLIST_ID)
            editor.apply()
        }

    var activeLecturePlaylistId: String?
        get() = prefs.getString(KEY_LECTURE_ACTIVE_PLAYLIST_ID, null) ?: lecturePlaylistId
        set(value) {
            val editor = prefs.edit()
            if (value != null) editor.putString(KEY_LECTURE_ACTIVE_PLAYLIST_ID, value)
            else editor.remove(KEY_LECTURE_ACTIVE_PLAYLIST_ID)
            editor.apply()
        }

    var lectureUpdatedAtMillis: Long
        get() = prefs.getLong(KEY_LECTURE_UPDATED_AT_MILLIS, 0L)
        set(value) = prefs.edit().putLong(KEY_LECTURE_UPDATED_AT_MILLIS, value).apply()

    private fun parsePlaylistsJson(rawJson: String?): List<LecturePlaylistItem> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(rawJson)
            val list = mutableListOf<LecturePlaylistItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val playlistId = obj.optString("playlistId").trim()
                val url = obj.optString("url").trim()
                if (playlistId.isBlank() || url.isBlank()) continue
                list.add(
                    LecturePlaylistItem(
                        playlistId = playlistId,
                        url = url,
                        title = obj.optString("title").takeIf { it.isNotBlank() },
                        currentVideoIndex = obj.optInt("currentVideoIndex", 1).coerceAtLeast(1),
                        totalVideos = if (obj.has("totalVideos") && !obj.isNull("totalVideos")) obj.optInt("totalVideos").takeIf { it > 0 } else null,
                        currentVideoId = obj.optString("currentVideoId").takeIf { it.isNotBlank() },
                        currentVideoTitle = obj.optString("currentVideoTitle").takeIf { it.isNotBlank() },
                        updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun serializePlaylistsJson(playlists: List<LecturePlaylistItem>): String {
        val arr = JSONArray()
        playlists.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("playlistId", item.playlistId)
                    put("url", item.url)
                    if (item.title != null) put("title", item.title)
                    put("currentVideoIndex", item.currentVideoIndex.coerceAtLeast(1))
                    if (item.totalVideos != null) put("totalVideos", item.totalVideos)
                    if (item.currentVideoId != null) put("currentVideoId", item.currentVideoId)
                    if (item.currentVideoTitle != null) put("currentVideoTitle", item.currentVideoTitle)
                    put("updatedAtMillis", item.updatedAtMillis)
                }
            )
        }
        return arr.toString()
    }

    fun getLecturePlaylists(): List<LecturePlaylistItem> {
        val parsed = parsePlaylistsJson(prefs.getString(KEY_LECTURE_PLAYLISTS_JSON, null))
        if (parsed.isNotEmpty()) return parsed

        // Backward-compatible migration from single stored playlist
        val legacyId = lecturePlaylistId
        val legacyUrl = lecturePlaylistUrl
        if (!legacyId.isNullOrBlank() && !legacyUrl.isNullOrBlank()) {
            return listOf(
                LecturePlaylistItem(
                    playlistId = legacyId,
                    url = legacyUrl,
                    title = lecturePlaylistTitle,
                    currentVideoIndex = lectureCurrentVideoIndex,
                    totalVideos = lectureTotalVideos,
                    currentVideoId = lectureCurrentVideoId,
                    currentVideoTitle = lectureCurrentVideoTitle,
                    updatedAtMillis = lectureUpdatedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
                )
            )
        }
        return emptyList()
    }

    fun saveLecturePlaylists(playlists: List<LecturePlaylistItem>, activeId: String? = null) {
        val cleanList = playlists.distinctBy { it.playlistId }
        val resolvedActive = cleanList.find { it.playlistId == activeId } ?: cleanList.firstOrNull()
        val now = System.currentTimeMillis()
        val editor = prefs.edit()
            .putString(KEY_LECTURE_PLAYLISTS_JSON, serializePlaylistsJson(cleanList))
            .putLong(KEY_LECTURE_UPDATED_AT_MILLIS, now)

        if (resolvedActive != null) {
            editor.putString(KEY_LECTURE_ACTIVE_PLAYLIST_ID, resolvedActive.playlistId)
            editor.putString(KEY_LECTURE_PLAYLIST_URL, resolvedActive.url)
            editor.putString(KEY_LECTURE_PLAYLIST_ID, resolvedActive.playlistId)
            editor.putInt(KEY_LECTURE_CURRENT_VIDEO_INDEX, resolvedActive.currentVideoIndex.coerceAtLeast(1))

            if (resolvedActive.title != null) editor.putString(KEY_LECTURE_PLAYLIST_TITLE, resolvedActive.title)
            else editor.remove(KEY_LECTURE_PLAYLIST_TITLE)

            if (resolvedActive.totalVideos != null) editor.putInt(KEY_LECTURE_TOTAL_VIDEOS, resolvedActive.totalVideos)
            else editor.remove(KEY_LECTURE_TOTAL_VIDEOS)

            if (resolvedActive.currentVideoId != null) editor.putString(KEY_LECTURE_CURRENT_VIDEO_ID, resolvedActive.currentVideoId)
            else editor.remove(KEY_LECTURE_CURRENT_VIDEO_ID)

            if (resolvedActive.currentVideoTitle != null) editor.putString(KEY_LECTURE_CURRENT_VIDEO_TITLE, resolvedActive.currentVideoTitle)
            else editor.remove(KEY_LECTURE_CURRENT_VIDEO_TITLE)
        } else {
            editor.remove(KEY_LECTURE_ACTIVE_PLAYLIST_ID)
            editor.remove(KEY_LECTURE_PLAYLIST_URL)
            editor.remove(KEY_LECTURE_PLAYLIST_ID)
            editor.remove(KEY_LECTURE_PLAYLIST_TITLE)
            editor.remove(KEY_LECTURE_CURRENT_VIDEO_INDEX)
            editor.remove(KEY_LECTURE_CURRENT_VIDEO_ID)
            editor.remove(KEY_LECTURE_CURRENT_VIDEO_TITLE)
            editor.remove(KEY_LECTURE_TOTAL_VIDEOS)
        }

        editor.apply()
    }

    fun saveLecturePlaylist(
        url: String,
        playlistId: String,
        title: String?,
        startIndex: Int,
        totalVideos: Int?,
        currentVideoId: String? = null,
        currentVideoTitle: String? = null
    ) {
        val currentList = getLecturePlaylists().toMutableList()
        val newItem = LecturePlaylistItem(
            playlistId = playlistId,
            url = url,
            title = title,
            currentVideoIndex = startIndex.coerceAtLeast(1),
            totalVideos = totalVideos,
            currentVideoId = currentVideoId,
            currentVideoTitle = currentVideoTitle,
            updatedAtMillis = System.currentTimeMillis()
        )
        val existingIdx = currentList.indexOfFirst { it.playlistId == playlistId }
        if (existingIdx >= 0) {
            currentList[existingIdx] = newItem
        } else {
            currentList.add(newItem)
        }
        saveLecturePlaylists(currentList, playlistId)
    }

    fun clearLecturePlaylist() {
        prefs.edit()
            .remove(KEY_LECTURE_PLAYLISTS_JSON)
            .remove(KEY_LECTURE_ACTIVE_PLAYLIST_ID)
            .remove(KEY_LECTURE_PLAYLIST_URL)
            .remove(KEY_LECTURE_PLAYLIST_ID)
            .remove(KEY_LECTURE_PLAYLIST_TITLE)
            .remove(KEY_LECTURE_CURRENT_VIDEO_INDEX)
            .remove(KEY_LECTURE_CURRENT_VIDEO_ID)
            .remove(KEY_LECTURE_CURRENT_VIDEO_TITLE)
            .remove(KEY_LECTURE_TOTAL_VIDEOS)
            .remove(KEY_LECTURE_LAST_ADVANCED_DATE)
            .remove(KEY_LECTURE_LAST_ADVANCED_PLAYLIST_ID)
            .remove(KEY_LECTURE_UPDATED_AT_MILLIS)
            .apply()
    }

    // Strong Maya Attack Shelter Playlists
    var activeMayaPlaylistId: String?
        get() = prefs.getString(KEY_MAYA_ACTIVE_PLAYLIST_ID, null)
        set(value) {
            val editor = prefs.edit()
            if (value != null) editor.putString(KEY_MAYA_ACTIVE_PLAYLIST_ID, value)
            else editor.remove(KEY_MAYA_ACTIVE_PLAYLIST_ID)
            editor.apply()
        }

    var mayaUpdatedAtMillis: Long
        get() = prefs.getLong(KEY_MAYA_UPDATED_AT_MILLIS, 0L)
        set(value) = prefs.edit().putLong(KEY_MAYA_UPDATED_AT_MILLIS, value).apply()

    fun getMayaPlaylists(): List<LecturePlaylistItem> {
        return parsePlaylistsJson(prefs.getString(KEY_MAYA_PLAYLISTS_JSON, null))
    }

    fun saveMayaPlaylists(playlists: List<LecturePlaylistItem>, activeId: String? = null) {
        val cleanList = playlists.distinctBy { it.playlistId }
        val resolvedActive = cleanList.find { it.playlistId == activeId } ?: cleanList.firstOrNull()
        val now = System.currentTimeMillis()
        val editor = prefs.edit()
            .putString(KEY_MAYA_PLAYLISTS_JSON, serializePlaylistsJson(cleanList))
            .putLong(KEY_MAYA_UPDATED_AT_MILLIS, now)

        if (resolvedActive != null) {
            editor.putString(KEY_MAYA_ACTIVE_PLAYLIST_ID, resolvedActive.playlistId)
        } else {
            editor.remove(KEY_MAYA_ACTIVE_PLAYLIST_ID)
        }
        editor.apply()
    }

    fun saveMayaPlaylist(
        url: String,
        playlistId: String,
        title: String?,
        startIndex: Int,
        totalVideos: Int?,
        currentVideoId: String? = null,
        currentVideoTitle: String? = null
    ) {
        val currentList = getMayaPlaylists().toMutableList()
        val newItem = LecturePlaylistItem(
            playlistId = playlistId,
            url = url,
            title = title,
            currentVideoIndex = startIndex.coerceAtLeast(1),
            totalVideos = totalVideos,
            currentVideoId = currentVideoId,
            currentVideoTitle = currentVideoTitle,
            updatedAtMillis = System.currentTimeMillis()
        )
        val existingIdx = currentList.indexOfFirst { it.playlistId == playlistId }
        if (existingIdx >= 0) {
            currentList[existingIdx] = newItem
        } else {
            currentList.add(newItem)
        }
        saveMayaPlaylists(currentList, playlistId)
    }

    fun clearMayaPlaylists() {
        prefs.edit()
            .remove(KEY_MAYA_PLAYLISTS_JSON)
            .remove(KEY_MAYA_ACTIVE_PLAYLIST_ID)
            .remove(KEY_MAYA_UPDATED_AT_MILLIS)
            .apply()
    }

    // Chanted 16 Rounds Google Drive Playlists
    var activeChantedPlaylistId: String?
        get() = prefs.getString(KEY_CHANTED_ACTIVE_PLAYLIST_ID, null)
        set(value) {
            val editor = prefs.edit()
            if (value != null) editor.putString(KEY_CHANTED_ACTIVE_PLAYLIST_ID, value)
            else editor.remove(KEY_CHANTED_ACTIVE_PLAYLIST_ID)
            editor.apply()
        }

    var chantedLastAdvancedDate: String?
        get() = prefs.getString(KEY_CHANTED_LAST_ADVANCED_DATE, null)
        set(value) {
            val editor = prefs.edit()
            if (value != null) editor.putString(KEY_CHANTED_LAST_ADVANCED_DATE, value)
            else editor.remove(KEY_CHANTED_LAST_ADVANCED_DATE)
            editor.apply()
        }

    var chantedLastAdvancedPlaylistId: String?
        get() = prefs.getString(KEY_CHANTED_LAST_ADVANCED_PLAYLIST_ID, null)
        set(value) {
            val editor = prefs.edit()
            if (value != null) editor.putString(KEY_CHANTED_LAST_ADVANCED_PLAYLIST_ID, value)
            else editor.remove(KEY_CHANTED_LAST_ADVANCED_PLAYLIST_ID)
            editor.apply()
        }

    var chantedUpdatedAtMillis: Long
        get() = prefs.getLong(KEY_CHANTED_UPDATED_AT_MILLIS, 0L)
        set(value) = prefs.edit().putLong(KEY_CHANTED_UPDATED_AT_MILLIS, value).apply()

    fun getChantedPlaylists(): List<LecturePlaylistItem> {
        return parsePlaylistsJson(prefs.getString(KEY_CHANTED_PLAYLISTS_JSON, null))
    }

    fun saveChantedPlaylists(playlists: List<LecturePlaylistItem>, activeId: String? = null) {
        val cleanList = playlists.distinctBy { it.playlistId }
        val resolvedActive = cleanList.find { it.playlistId == activeId } ?: cleanList.firstOrNull()
        val now = System.currentTimeMillis()
        val editor = prefs.edit()
            .putString(KEY_CHANTED_PLAYLISTS_JSON, serializePlaylistsJson(cleanList))
            .putLong(KEY_CHANTED_UPDATED_AT_MILLIS, now)

        if (resolvedActive != null) {
            editor.putString(KEY_CHANTED_ACTIVE_PLAYLIST_ID, resolvedActive.playlistId)
        } else {
            editor.remove(KEY_CHANTED_ACTIVE_PLAYLIST_ID)
        }
        editor.apply()
    }

    fun saveChantedPlaylist(
        url: String,
        playlistId: String,
        title: String?,
        startIndex: Int,
        totalVideos: Int?,
        currentVideoId: String? = null,
        currentVideoTitle: String? = null
    ) {
        val currentList = getChantedPlaylists().toMutableList()
        val newItem = LecturePlaylistItem(
            playlistId = playlistId,
            url = url,
            title = title,
            currentVideoIndex = startIndex.coerceAtLeast(1),
            totalVideos = totalVideos,
            currentVideoId = currentVideoId,
            currentVideoTitle = currentVideoTitle,
            updatedAtMillis = System.currentTimeMillis()
        )
        val existingIdx = currentList.indexOfFirst { it.playlistId == playlistId }
        if (existingIdx >= 0) {
            currentList[existingIdx] = newItem
        } else {
            currentList.add(newItem)
        }
        saveChantedPlaylists(currentList, playlistId)
    }

    fun clearChantedPlaylists() {
        prefs.edit()
            .remove(KEY_CHANTED_PLAYLISTS_JSON)
            .remove(KEY_CHANTED_ACTIVE_PLAYLIST_ID)
            .remove(KEY_CHANTED_LAST_ADVANCED_DATE)
            .remove(KEY_CHANTED_LAST_ADVANCED_PLAYLIST_ID)
            .remove(KEY_CHANTED_UPDATED_AT_MILLIS)
            .apply()
    }
}
