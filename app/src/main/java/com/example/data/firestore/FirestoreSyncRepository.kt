package com.example.data.firestore

import android.content.Context
import android.util.Log
import com.example.data.awareness.AwarenessPreferences
import com.example.data.awareness.LecturePlaylistItem
import com.example.data.db.ActivityDao
import com.example.data.db.BookDao
import com.example.data.model.ActivitySession
import com.example.data.model.BookEntity
import com.example.data.model.BookStatus
import com.example.data.model.ChecklistItem
import com.example.data.model.DailyChecklistCompletion
import com.example.data.model.DailySummary
import com.example.data.prefs.LayoutPreferences
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale

enum class SummaryField {
    CHANTED,
    LECTURE,
    MAYA,
    SLEEP_TIMES,
    NOTES
}

enum class SyncStatus {
    IDLE,
    SYNCING,
    SYNCED,
    ERROR
}

data class CloudLecturePlaylist(
    val url: String?,
    val playlistId: String?,
    val title: String?,
    val currentVideoIndex: Int,
    val totalVideos: Int?,
    val lastAdvancedDate: String?,
    val updatedAtMillis: Long = 0L,
    val currentVideoId: String? = null,
    val currentVideoTitle: String? = null,
    val playlists: List<LecturePlaylistItem> = emptyList(),
    val activePlaylistId: String? = playlistId,
    val lastAdvancedPlaylistId: String? = null
)

class FirestoreSyncRepository(
    private val context: Context,
    private val activityDao: ActivityDao,
    private val bookDao: BookDao,
    private val awarenessPreferences: AwarenessPreferences? = null,
    private val layoutPreferences: LayoutPreferences? = null
) {
    private val tag = "FirestoreSync"

    companion object {
        internal fun parseDailySummaryDoc(doc: DocumentSnapshot): DailySummary {
            val dateKey = doc.getString("dateKey") ?: doc.id
            val updatedAt = doc.getLong("updatedAtMillis") ?: 0L
            return DailySummary(
                dateKey = dateKey,
                prabhupadaLectureWatched = doc.getBoolean("prabhupadaLectureWatched") ?: false,
                chanted16Rounds = doc.getBoolean("chanted16Rounds") ?: false,
                strongMayaAttack = doc.getBoolean("strongMayaAttack") ?: false,
                wakeUpTime = doc.getString("wakeUpTime"),
                bedTimePreviousNight = doc.getString("bedTimePreviousNight"),
                notes = doc.getString("notes") ?: "",
                updatedAtMillis = updatedAt,
                prabhupadaLectureWatchedUpdatedAtMillis = doc.getLong("prabhupadaLectureWatchedUpdatedAtMillis") ?: 0L,
                chanted16RoundsUpdatedAtMillis = doc.getLong("chanted16RoundsUpdatedAtMillis") ?: 0L,
                strongMayaAttackUpdatedAtMillis = doc.getLong("strongMayaAttackUpdatedAtMillis") ?: 0L,
                sleepTimesUpdatedAtMillis = doc.getLong("sleepTimesUpdatedAtMillis") ?: 0L,
                notesUpdatedAtMillis = doc.getLong("notesUpdatedAtMillis") ?: 0L
            )
        }

        internal fun buildDailySummaryPayload(
            summary: DailySummary,
            includeNullSleepTimes: Boolean = false,
            fields: Set<SummaryField>? = null
        ): HashMap<String, Any?> {
            if (fields != null && fields.isNotEmpty()) {
                val data = hashMapOf<String, Any?>(
                    "dateKey" to summary.dateKey,
                    "updatedAtMillis" to summary.updatedAtMillis
                )
                if (SummaryField.CHANTED in fields) {
                    data["chanted16Rounds"] = summary.chanted16Rounds
                    data["chanted16RoundsUpdatedAtMillis"] = maxOf(summary.chanted16RoundsUpdatedAtMillis, summary.updatedAtMillis)
                }
                if (SummaryField.LECTURE in fields) {
                    data["prabhupadaLectureWatched"] = summary.prabhupadaLectureWatched
                    data["prabhupadaLectureWatchedUpdatedAtMillis"] = maxOf(summary.prabhupadaLectureWatchedUpdatedAtMillis, summary.updatedAtMillis)
                }
                if (SummaryField.MAYA in fields) {
                    data["strongMayaAttack"] = summary.strongMayaAttack
                    data["strongMayaAttackUpdatedAtMillis"] = maxOf(summary.strongMayaAttackUpdatedAtMillis, summary.updatedAtMillis)
                }
                if (SummaryField.NOTES in fields) {
                    data["notes"] = summary.notes
                    data["notesUpdatedAtMillis"] = maxOf(summary.notesUpdatedAtMillis, summary.updatedAtMillis)
                }
                if (SummaryField.SLEEP_TIMES in fields) {
                    if (summary.wakeUpTime != null || includeNullSleepTimes) {
                        data["wakeUpTime"] = summary.wakeUpTime
                    }
                    if (summary.bedTimePreviousNight != null || includeNullSleepTimes) {
                        data["bedTimePreviousNight"] = summary.bedTimePreviousNight
                    }
                    data["sleepTimesUpdatedAtMillis"] = maxOf(summary.sleepTimesUpdatedAtMillis, summary.updatedAtMillis)
                }
                return data
            }

            val data = hashMapOf<String, Any?>(
                "dateKey" to summary.dateKey,
                "prabhupadaLectureWatched" to summary.prabhupadaLectureWatched,
                "chanted16Rounds" to summary.chanted16Rounds,
                "strongMayaAttack" to summary.strongMayaAttack,
                "notes" to summary.notes,
                "updatedAtMillis" to summary.updatedAtMillis
            )
            if (summary.prabhupadaLectureWatchedUpdatedAtMillis > 0L) {
                data["prabhupadaLectureWatchedUpdatedAtMillis"] = summary.prabhupadaLectureWatchedUpdatedAtMillis
            }
            if (summary.chanted16RoundsUpdatedAtMillis > 0L) {
                data["chanted16RoundsUpdatedAtMillis"] = summary.chanted16RoundsUpdatedAtMillis
            }
            if (summary.strongMayaAttackUpdatedAtMillis > 0L) {
                data["strongMayaAttackUpdatedAtMillis"] = summary.strongMayaAttackUpdatedAtMillis
            }
            if (summary.sleepTimesUpdatedAtMillis > 0L) {
                data["sleepTimesUpdatedAtMillis"] = summary.sleepTimesUpdatedAtMillis
            }
            if (summary.notesUpdatedAtMillis > 0L) {
                data["notesUpdatedAtMillis"] = summary.notesUpdatedAtMillis
            }
            if (summary.wakeUpTime != null || includeNullSleepTimes) {
                data["wakeUpTime"] = summary.wakeUpTime
            }
            if (summary.bedTimePreviousNight != null || includeNullSleepTimes) {
                data["bedTimePreviousNight"] = summary.bedTimePreviousNight
            }
            return data
        }

        internal fun buildIncrementalSummaryUploadPayload(
            local: DailySummary,
            remote: DailySummary?
        ): HashMap<String, Any?>? {
            if (remote == null) {
                return buildDailySummaryPayload(local, includeNullSleepTimes = false)
            }
            val data = hashMapOf<String, Any?>()

            val localChantedNewer = local.chanted16RoundsUpdatedAtMillis > remote.chanted16RoundsUpdatedAtMillis ||
                (local.chanted16RoundsUpdatedAtMillis == 0L && remote.chanted16RoundsUpdatedAtMillis == 0L &&
                    local.updatedAtMillis > remote.updatedAtMillis && local.chanted16Rounds != remote.chanted16Rounds)
            if (localChantedNewer) {
                data["chanted16Rounds"] = local.chanted16Rounds
                if (local.chanted16RoundsUpdatedAtMillis > 0L) {
                    data["chanted16RoundsUpdatedAtMillis"] = local.chanted16RoundsUpdatedAtMillis
                }
            }

            val localLectureNewer = local.prabhupadaLectureWatchedUpdatedAtMillis > remote.prabhupadaLectureWatchedUpdatedAtMillis ||
                (local.prabhupadaLectureWatchedUpdatedAtMillis == 0L && remote.prabhupadaLectureWatchedUpdatedAtMillis == 0L &&
                    local.updatedAtMillis > remote.updatedAtMillis && local.prabhupadaLectureWatched != remote.prabhupadaLectureWatched)
            if (localLectureNewer) {
                data["prabhupadaLectureWatched"] = local.prabhupadaLectureWatched
                if (local.prabhupadaLectureWatchedUpdatedAtMillis > 0L) {
                    data["prabhupadaLectureWatchedUpdatedAtMillis"] = local.prabhupadaLectureWatchedUpdatedAtMillis
                }
            }

            val localMayaNewer = local.strongMayaAttackUpdatedAtMillis > remote.strongMayaAttackUpdatedAtMillis ||
                (local.strongMayaAttackUpdatedAtMillis == 0L && remote.strongMayaAttackUpdatedAtMillis == 0L &&
                    local.updatedAtMillis > remote.updatedAtMillis && local.strongMayaAttack != remote.strongMayaAttack)
            if (localMayaNewer) {
                data["strongMayaAttack"] = local.strongMayaAttack
                if (local.strongMayaAttackUpdatedAtMillis > 0L) {
                    data["strongMayaAttackUpdatedAtMillis"] = local.strongMayaAttackUpdatedAtMillis
                }
            }

            val localNotesNewer = local.notesUpdatedAtMillis > remote.notesUpdatedAtMillis ||
                (remote.notes.isBlank() && local.notes.isNotBlank()) ||
                (local.notesUpdatedAtMillis == 0L && remote.notesUpdatedAtMillis == 0L &&
                    local.updatedAtMillis > remote.updatedAtMillis && local.notes.isNotBlank() && local.notes != remote.notes)
            if (localNotesNewer) {
                data["notes"] = local.notes
                if (local.notesUpdatedAtMillis > 0L) {
                    data["notesUpdatedAtMillis"] = local.notesUpdatedAtMillis
                }
            }

            val localSleepNewer = local.sleepTimesUpdatedAtMillis > remote.sleepTimesUpdatedAtMillis ||
                (remote.bedTimePreviousNight.isNullOrBlank() && !local.bedTimePreviousNight.isNullOrBlank()) ||
                (remote.wakeUpTime.isNullOrBlank() && !local.wakeUpTime.isNullOrBlank())
            if (localSleepNewer) {
                if (!local.bedTimePreviousNight.isNullOrBlank()) {
                    data["bedTimePreviousNight"] = local.bedTimePreviousNight
                }
                if (!local.wakeUpTime.isNullOrBlank()) {
                    data["wakeUpTime"] = local.wakeUpTime
                }
                if (local.sleepTimesUpdatedAtMillis > 0L) {
                    data["sleepTimesUpdatedAtMillis"] = local.sleepTimesUpdatedAtMillis
                }
            }

            if (data.isEmpty()) return null
            data["dateKey"] = local.dateKey
            data["updatedAtMillis"] = maxOf(local.updatedAtMillis, remote.updatedAtMillis)
            return data
        }

        private fun mergeBooleanField(
            localValue: Boolean,
            localFieldTs: Long,
            remoteValue: Boolean,
            remoteFieldTs: Long,
            localDocTs: Long,
            remoteDocTs: Long
        ): Boolean = when {
            localFieldTs > 0L && remoteFieldTs > 0L -> when {
                remoteFieldTs > localFieldTs -> remoteValue
                localFieldTs > remoteFieldTs -> localValue
                else -> localValue || remoteValue
            }
            remoteFieldTs > 0L && localFieldTs == 0L -> remoteValue
            localFieldTs > 0L && remoteFieldTs == 0L ->
                if (remoteValue && !localValue && remoteDocTs > localFieldTs) true else localValue
            else ->
                if (remoteDocTs > localDocTs) {
                    remoteValue
                } else {
                    localValue || (remoteValue && localDocTs == remoteDocTs)
                }
        }

        internal fun findPreferredNightSleepByDate(sessions: List<ActivitySession>): Map<String, ActivitySession> {
            return sessions
                .filter { it.activityType == "SLEEP" && it.subType != "NAP" && it.subType != "DAY_NAP" }
                .groupBy { it.dateKey }
                .mapValues { (_, list) ->
                    list.filter { !it.isRunning && it.endTimeMillis != null }
                        .maxByOrNull { it.endTimeMillis ?: it.startTimeMillis }
                        ?: list.maxByOrNull { it.startTimeMillis }!!
                }
        }

        internal fun mergeDailySummary(
            local: DailySummary?,
            remote: DailySummary,
            nightSleepForDate: ActivitySession? = null,
            formatTime: (Long) -> String = { millis ->
                SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(millis))
            }
        ): DailySummary {
            val sessionBed = nightSleepForDate?.let { formatTime(it.startTimeMillis) }
            val sessionWake = nightSleepForDate?.endTimeMillis?.let { formatTime(it) }

            if (local == null) {
                return remote.copy(
                    bedTimePreviousNight = remote.bedTimePreviousNight?.takeIf { it.isNotBlank() } ?: sessionBed,
                    wakeUpTime = remote.wakeUpTime?.takeIf { it.isNotBlank() } ?: sessionWake
                )
            }

            val remoteIsNewer = remote.updatedAtMillis > local.updatedAtMillis

            val mergedLecture = mergeBooleanField(
                localValue = local.prabhupadaLectureWatched,
                localFieldTs = local.prabhupadaLectureWatchedUpdatedAtMillis,
                remoteValue = remote.prabhupadaLectureWatched,
                remoteFieldTs = remote.prabhupadaLectureWatchedUpdatedAtMillis,
                localDocTs = local.updatedAtMillis,
                remoteDocTs = remote.updatedAtMillis
            )
            val mergedChanted = mergeBooleanField(
                localValue = local.chanted16Rounds,
                localFieldTs = local.chanted16RoundsUpdatedAtMillis,
                remoteValue = remote.chanted16Rounds,
                remoteFieldTs = remote.chanted16RoundsUpdatedAtMillis,
                localDocTs = local.updatedAtMillis,
                remoteDocTs = remote.updatedAtMillis
            )
            val mergedMaya = mergeBooleanField(
                localValue = local.strongMayaAttack,
                localFieldTs = local.strongMayaAttackUpdatedAtMillis,
                remoteValue = remote.strongMayaAttack,
                remoteFieldTs = remote.strongMayaAttackUpdatedAtMillis,
                localDocTs = local.updatedAtMillis,
                remoteDocTs = remote.updatedAtMillis
            )

            val mergedNotes = when {
                local.notesUpdatedAtMillis > 0L || remote.notesUpdatedAtMillis > 0L -> when {
                    remote.notesUpdatedAtMillis > local.notesUpdatedAtMillis && (remote.notes.isNotBlank() || local.notes.isBlank()) -> remote.notes
                    local.notesUpdatedAtMillis > remote.notesUpdatedAtMillis && (local.notes.isNotBlank() || remote.notes.isBlank()) -> local.notes
                    remote.notes.isNotBlank() && local.notes.isBlank() -> remote.notes
                    local.notes.isNotBlank() -> local.notes
                    else -> remote.notes
                }
                remoteIsNewer && remote.notes.isNotBlank() -> remote.notes
                local.notes.isNotBlank() -> local.notes
                else -> remote.notes
            }

            val remoteBed = remote.bedTimePreviousNight?.takeIf { it.isNotBlank() }
            val localBed = local.bedTimePreviousNight?.takeIf { it.isNotBlank() }
            val remoteWake = remote.wakeUpTime?.takeIf { it.isNotBlank() }
            val localWake = local.wakeUpTime?.takeIf { it.isNotBlank() }

            val remoteSleepNewer = when {
                local.sleepTimesUpdatedAtMillis > 0L || remote.sleepTimesUpdatedAtMillis > 0L ->
                    remote.sleepTimesUpdatedAtMillis > local.sleepTimesUpdatedAtMillis
                else -> remoteIsNewer
            }

            val mergedBed = if (nightSleepForDate != null) {
                (if (remoteSleepNewer) remoteBed ?: localBed else localBed ?: remoteBed) ?: sessionBed
            } else {
                if (remoteSleepNewer) remoteBed ?: localBed else (localBed ?: remoteBed)
            }

            val mergedWake = if (nightSleepForDate != null) {
                (if (remoteSleepNewer) remoteWake ?: localWake else localWake ?: remoteWake) ?: sessionWake
            } else {
                if (remoteSleepNewer) remoteWake ?: localWake else (localWake ?: remoteWake)
            }

            return DailySummary(
                dateKey = remote.dateKey,
                prabhupadaLectureWatched = mergedLecture,
                chanted16Rounds = mergedChanted,
                strongMayaAttack = mergedMaya,
                wakeUpTime = mergedWake,
                bedTimePreviousNight = mergedBed,
                notes = mergedNotes,
                updatedAtMillis = maxOf(local.updatedAtMillis, remote.updatedAtMillis),
                prabhupadaLectureWatchedUpdatedAtMillis = maxOf(
                    local.prabhupadaLectureWatchedUpdatedAtMillis,
                    remote.prabhupadaLectureWatchedUpdatedAtMillis
                ),
                chanted16RoundsUpdatedAtMillis = maxOf(
                    local.chanted16RoundsUpdatedAtMillis,
                    remote.chanted16RoundsUpdatedAtMillis
                ),
                strongMayaAttackUpdatedAtMillis = maxOf(
                    local.strongMayaAttackUpdatedAtMillis,
                    remote.strongMayaAttackUpdatedAtMillis
                ),
                sleepTimesUpdatedAtMillis = maxOf(
                    local.sleepTimesUpdatedAtMillis,
                    remote.sleepTimesUpdatedAtMillis
                ),
                notesUpdatedAtMillis = maxOf(
                    local.notesUpdatedAtMillis,
                    remote.notesUpdatedAtMillis
                )
            )
        }
    }

    private val awarenessPrefs: AwarenessPreferences by lazy {
        awarenessPreferences ?: AwarenessPreferences(context)
    }

    val firestore: FirebaseFirestore?
        get() {
            return try {
                if (FirebaseApp.getApps(context).isEmpty()) {
                    FirebaseApp.initializeApp(context)
                }
                val dbId = try {
                    context.getString(com.example.R.string.firestore_database_id)
                } catch (e: Exception) {
                    null
                }
                val app = FirebaseApp.getInstance()
                if (!dbId.isNullOrEmpty() && dbId != "(default)") {
                    FirebaseFirestore.getInstance(app, dbId)
                } else {
                    FirebaseFirestore.getInstance(app)
                }
            } catch (e: Exception) {
                Log.e(tag, "Failed to initialize FirebaseFirestore", e)
                null
            }
        }

    private val _syncStatus = MutableStateFlow(SyncStatus.IDLE)
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    private val _lastSyncTimeMillis = MutableStateFlow<Long?>(null)
    val lastSyncTimeMillis: StateFlow<Long?> = _lastSyncTimeMillis.asStateFlow()

    private val _cloudSelectedTimerBook = MutableStateFlow<Pair<Long?, String?>?>(null)
    val cloudSelectedTimerBook: StateFlow<Pair<Long?, String?>?> = _cloudSelectedTimerBook.asStateFlow()

    private val _cloudLecturePlaylist = MutableStateFlow<CloudLecturePlaylist?>(null)
    val cloudLecturePlaylist: StateFlow<CloudLecturePlaylist?> = _cloudLecturePlaylist.asStateFlow()

    private val _cloudMayaPlaylist = MutableStateFlow<CloudLecturePlaylist?>(null)
    val cloudMayaPlaylist: StateFlow<CloudLecturePlaylist?> = _cloudMayaPlaylist.asStateFlow()

    private val _cloudChantedPlaylist = MutableStateFlow<CloudLecturePlaylist?>(null)
    val cloudChantedPlaylist: StateFlow<CloudLecturePlaylist?> = _cloudChantedPlaylist.asStateFlow()

    private val activeListeners = mutableListOf<ListenerRegistration>()
    private val pendingChecklistUploadIds = Collections.synchronizedSet(mutableSetOf<Long>())
    private val dailySummarySyncMutex = Mutex()
    private var activeUserId: String? = null

    fun hasActiveSyncListeners(userId: String): Boolean =
        activeUserId == userId && activeListeners.isNotEmpty()

    private fun resolveUid(): String? = activeUserId ?: try {
        FirebaseAuth.getInstance().currentUser?.uid
    } catch (_: Exception) {
        null
    }

    fun startSync(userId: String, scope: CoroutineScope) {
        if (activeUserId == userId && activeListeners.isNotEmpty()) {
            return
        }
        stopSync()
        activeUserId = userId
        _syncStatus.value = SyncStatus.SYNCING

        // Attach real-time snapshot listeners immediately so cloud updates flow even if initial upload hits a transient error
        attachListeners(userId, scope)

        scope.launch(Dispatchers.IO) {
            try {
                // Initial bidirectional merge: push existing local records to Firestore & pull missing cloud data
                uploadLocalDataToCloud(userId)
                _syncStatus.value = SyncStatus.SYNCED
                _lastSyncTimeMillis.value = System.currentTimeMillis()
            } catch (e: Exception) {
                Log.e(tag, "Error during initial sync", e)
                _syncStatus.value = SyncStatus.ERROR
            }
        }
    }

    fun stopSync() {
        for (listener in activeListeners) {
            listener.remove()
        }
        activeListeners.clear()
        activeUserId = null
        _syncStatus.value = SyncStatus.IDLE
        _cloudSelectedTimerBook.value = null
        _cloudLecturePlaylist.value = null
        _cloudMayaPlaylist.value = null
        _cloudChantedPlaylist.value = null
    }

    private suspend fun uploadLocalDataToCloud(userId: String) = withContext(Dispatchers.IO) {
        try {
            val fs = firestore ?: return@withContext
            val userDoc = fs.collection("users").document(userId)

            // 1. Bidirectional activity_sessions sync (pull remote sessions first, then push local-only sessions)
            val remoteSessionsList = try {
                val remoteSessionsSnap = userDoc.collection("activity_sessions").get().await()
                remoteSessionsSnap.documents.mapNotNull { doc ->
                    try {
                        val id = doc.getLong("id") ?: doc.id.toLongOrNull() ?: return@mapNotNull null
                        val dateKey = doc.getString("dateKey") ?: return@mapNotNull null
                        val activityType = doc.getString("activityType") ?: "SLEEP"
                        ActivitySession(
                            id = id,
                            dateKey = dateKey,
                            activityType = activityType,
                            subType = doc.getString("subType") ?: "",
                            startTimeMillis = doc.getLong("startTimeMillis") ?: System.currentTimeMillis(),
                            endTimeMillis = doc.getLong("endTimeMillis"),
                            durationMinutes = doc.getLong("durationMinutes") ?: 0L,
                            note = doc.getString("note") ?: "",
                            bookId = doc.getLong("bookId"),
                            bookTitle = doc.getString("bookTitle")
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
            } catch (e: Exception) {
                Log.w(tag, "Initial activity sessions pull error", e)
                emptyList()
            }

            if (remoteSessionsList.isNotEmpty()) {
                val localActiveById = activityDao.getActiveSessionsOnce().associateBy { it.id }
                val safeRemoteSessions = remoteSessionsList.filter { remote ->
                    val localActive = localActiveById[remote.id]
                    when {
                        localActive == null -> true
                        localActive.startTimeMillis != remote.startTimeMillis -> false
                        remote.endTimeMillis == null -> false
                        else -> remote.endTimeMillis >= localActive.startTimeMillis
                    }
                }
                if (safeRemoteSessions.isNotEmpty()) {
                    activityDao.upsertSessions(safeRemoteSessions)
                }
            }

            val remoteSessionIds = remoteSessionsList.map { it.id }.toSet()
            val localSessions = activityDao.getAllSessionsOnce()
            for (session in localSessions) {
                if (!remoteSessionIds.contains(session.id) || session.endTimeMillis == null) {
                    val data = hashMapOf(
                        "id" to session.id,
                        "dateKey" to session.dateKey,
                        "activityType" to session.activityType,
                        "subType" to session.subType,
                        "startTimeMillis" to session.startTimeMillis,
                        "endTimeMillis" to session.endTimeMillis,
                        "durationMinutes" to session.durationMinutes,
                        "note" to session.note,
                        "bookId" to session.bookId,
                        "bookTitle" to session.bookTitle
                    )
                    userDoc.collection("activity_sessions")
                        .document(session.id.toString())
                        .set(data, SetOptions.merge())
                }
            }

            // 2. Bidirectional daily_summaries sync (merge field-by-field before uploading, never wipe sleep times or remote toggles)
            val remoteSummariesMap = try {
                val remoteSummariesSnap = userDoc.collection("daily_summaries").get().await()
                remoteSummariesSnap.documents.mapNotNull { doc ->
                    try {
                        val summary = parseDailySummaryDoc(doc)
                        summary.dateKey to summary
                    } catch (_: Exception) {
                        null
                    }
                }.toMap()
            } catch (e: Exception) {
                Log.w(tag, "Initial daily summaries pull error", e)
                emptyMap()
            }

            val summariesToUpload = dailySummarySyncMutex.withLock {
                val allLocalSessionsNow = activityDao.getAllSessionsOnce()
                val nightSleepByDate = findPreferredNightSleepByDate(allLocalSessionsNow)
                val localSummariesByDate = activityDao.getAllDailySummariesOnce().associateBy { it.dateKey }
                val mergedFromRemote = mutableListOf<DailySummary>()
                for ((dateKey, remote) in remoteSummariesMap) {
                    val local = localSummariesByDate[dateKey]
                    val merged = mergeDailySummary(local, remote, nightSleepByDate[dateKey])
                    if (local == null || merged != local) {
                        mergedFromRemote.add(merged)
                    }
                }
                if (mergedFromRemote.isNotEmpty()) {
                    activityDao.upsertDailySummaries(mergedFromRemote)
                }

                // Upload only fields that are new or genuinely newer on local
                activityDao.getAllDailySummariesOnce().mapNotNull { summary ->
                    val remote = remoteSummariesMap[summary.dateKey]
                    val payload = buildIncrementalSummaryUploadPayload(summary, remote)
                    if (payload != null) summary.dateKey to payload else null
                }
            }

            for ((dateKey, payload) in summariesToUpload) {
                userDoc.collection("daily_summaries")
                    .document(dateKey)
                    .set(payload, SetOptions.merge())
            }

            // 3. Reconcile any NIGHT_SLEEP sessions whose summary sleep times are missing
            reconcileNightSleepSummaries()

            // Sync books: if cloud already has books for this user, pull them into local Room instead of overwriting!
            val remoteBooksSnap = userDoc.collection("books").get().await()
            if (!remoteBooksSnap.isEmpty) {
                val remoteBooks = remoteBooksSnap.documents.mapNotNull { doc ->
                    try {
                        val id = doc.getLong("id") ?: doc.id.toLongOrNull() ?: return@mapNotNull null
                        val title = doc.getString("title") ?: return@mapNotNull null
                        val statusStr = doc.getString("status") ?: "NOT_READ"
                        val status = try {
                            BookStatus.valueOf(statusStr)
                        } catch (e: Exception) {
                            BookStatus.NOT_READ
                        }
                        BookEntity(
                            id = id,
                            title = title,
                            status = status,
                            completionCount = (doc.getLong("completionCount") ?: 0L).toInt(),
                            createdAtMillis = doc.getLong("createdAtMillis") ?: System.currentTimeMillis(),
                            lastReadTimestamp = doc.getLong("lastReadTimestamp")
                        )
                    } catch (e: Exception) {
                        null
                    }
                }
                if (remoteBooks.isNotEmpty()) {
                    bookDao.upsertBooks(remoteBooks)
                }
            } else {
                // Cloud has no books yet: upload local books
                val books = bookDao.getAllBooksOnce()
                for (book in books) {
                    val data = hashMapOf(
                        "id" to book.id,
                        "title" to book.title,
                        "status" to book.status.name,
                        "completionCount" to book.completionCount,
                        "createdAtMillis" to book.createdAtMillis,
                        "lastReadTimestamp" to book.lastReadTimestamp
                    )
                    userDoc.collection("books")
                        .document(book.id.toString())
                        .set(data, SetOptions.merge())
                }
            }

            // Bidirectional checklist items reconciliation (pull cloud & deleted tombstones first so deleted items don't return)
            val checklistPrefsRef = userDoc.collection("preferences").document("checklist_settings")
            val checklistPrefsSnap = try {
                checklistPrefsRef.get().await()
            } catch (_: Exception) {
                null
            }
            val cloudDefaultsSeeded = checklistPrefsSnap?.getBoolean("defaultsSeeded") == true
            val cloudDeletedIds = (checklistPrefsSnap?.get("deletedIds") as? List<*>)
                ?.mapNotNull { (it as? Number)?.toLong() }
                ?.toSet()
                ?: emptySet()

            val remoteItemsSnap = try {
                userDoc.collection("checklist_items").get().await()
            } catch (e: Exception) {
                Log.w(tag, "Initial checklist items pull error", e)
                null
            }
            val remoteChecklistItems = remoteItemsSnap?.documents?.mapNotNull { doc ->
                try {
                    val id = doc.getLong("id") ?: doc.id.toLongOrNull() ?: return@mapNotNull null
                    val title = doc.getString("title") ?: return@mapNotNull null
                    ChecklistItem(
                        id = id,
                        title = title,
                        createdAtMillis = doc.getLong("createdAtMillis") ?: System.currentTimeMillis()
                    )
                } catch (_: Exception) {
                    null
                }
            } ?: emptyList()

            val remoteChecklistIds = remoteChecklistItems.map { it.id }.toSet()
            val localDeletedIds = layoutPreferences?.getDeletedChecklistIds() ?: emptySet()
            val allDeletedIds = cloudDeletedIds + localDeletedIds

            // Apply cloud deletions to local Room
            for (delId in cloudDeletedIds) {
                layoutPreferences?.addDeletedChecklistId(delId)
                activityDao.deleteChecklistItem(delId)
                activityDao.deleteCompletionsForItem(delId)
            }

            // If cloud already initialized/edited/deleted todos, discard any fresh-install untouched default auto-seed
            val untouchedAutoSeedId = layoutPreferences?.getAutoSeededChecklistItemId()
            val cloudAlreadyInitialized = cloudDefaultsSeeded || remoteChecklistItems.isNotEmpty() || cloudDeletedIds.isNotEmpty()
            if (cloudAlreadyInitialized) {
                layoutPreferences?.markChecklistDefaultsSeeded()
                if (untouchedAutoSeedId != null && !remoteChecklistIds.contains(untouchedAutoSeedId)) {
                    activityDao.deleteChecklistItem(untouchedAutoSeedId)
                    activityDao.deleteCompletionsForItem(untouchedAutoSeedId)
                    layoutPreferences?.setAutoSeededChecklistItemId(null)
                }
            }

            // Propagate offline local deletions up to cloud
            for (delId in localDeletedIds) {
                if (remoteChecklistIds.contains(delId)) {
                    userDoc.collection("checklist_items").document(delId.toString()).delete()
                }
            }

            // Pull surviving remote checklist items into local Room
            val effectiveRemoteItems = remoteChecklistItems.filter { it.id !in localDeletedIds }
            if (effectiveRemoteItems.isNotEmpty()) {
                activityDao.upsertChecklistItems(effectiveRemoteItems)
                layoutPreferences?.markChecklistDefaultsSeeded()
            }

            // Upload local-only items that aren't deleted or already in remote
            val currentLocalItems = activityDao.getAllChecklistItemsOnce()
            val effectiveRemoteIds = effectiveRemoteItems.map { it.id }.toSet()
            for (item in currentLocalItems) {
                if (item.id !in effectiveRemoteIds && item.id !in allDeletedIds) {
                    val data = hashMapOf(
                        "id" to item.id,
                        "title" to item.title,
                        "createdAtMillis" to item.createdAtMillis
                    )
                    userDoc.collection("checklist_items")
                        .document(item.id.toString())
                        .set(data, SetOptions.merge())
                }
            }

            // Persist merged defaultsSeeded + deletedIds tombstones in cloud preferences
            val shouldMarkCloudSeeded = cloudAlreadyInitialized ||
                (layoutPreferences?.isChecklistDefaultsSeeded() == true) ||
                currentLocalItems.isNotEmpty() ||
                allDeletedIds.isNotEmpty()
            if (shouldMarkCloudSeeded) {
                val prefsPayload = hashMapOf<String, Any>(
                    "defaultsSeeded" to true,
                    "updatedAtMillis" to System.currentTimeMillis()
                )
                if (allDeletedIds.isNotEmpty()) {
                    prefsPayload["deletedIds"] = allDeletedIds.toList()
                }
                checklistPrefsRef.set(prefsPayload, SetOptions.merge())
            }

            // Upload checklist completions
            val completions = activityDao.getAllChecklistCompletionsOnce()
            for (comp in completions) {
                val docKey = "${comp.dateKey}_${comp.itemId}"
                val data = hashMapOf(
                    "dateKey" to comp.dateKey,
                    "itemId" to comp.itemId,
                    "isCompleted" to comp.isCompleted,
                    "completedAtMillis" to comp.completedAtMillis
                )
                userDoc.collection("checklist_completions")
                    .document(docKey)
                    .set(data, SetOptions.merge())
            }

            // Initial fetch of active timer book selection
            try {
                val timerSnap = userDoc.collection("preferences").document("timer_selection").get().await()
                if (timerSnap.exists()) {
                    val bookId = timerSnap.getLong("selectedBookId")
                    val bookTitle = timerSnap.getString("selectedBookTitle")
                    _cloudSelectedTimerBook.value = Pair(bookId, bookTitle)
                }
            } catch (e: Exception) {
                Log.w(tag, "Initial timer selection fetch error", e)
            }

            // Initial bidirectional sync of Prabhupada Lecture Playlist preferences
            try {
                val lectureDocRef = userDoc.collection("preferences").document("lecture_playlist")
                val lectureSnap = lectureDocRef.get().await()
                val localPlaylists = awarenessPrefs.getLecturePlaylists()
                val localActiveId = awarenessPrefs.activeLecturePlaylistId
                val localUpdated = awarenessPrefs.lectureUpdatedAtMillis

                if (lectureSnap.exists() && (!lectureSnap.getString("playlistId").isNullOrEmpty() || lectureSnap.get("playlists") != null)) {
                    val cloudUpdated = lectureSnap.getLong("updatedAtMillis") ?: 0L
                    if (localPlaylists.isNotEmpty() && localUpdated > cloudUpdated) {
                        val payload = buildLectureCloudPayload(
                            playlists = localPlaylists,
                            activePlaylistId = localActiveId,
                            lastAdvancedDate = awarenessPrefs.lectureLastAdvancedDate,
                            lastAdvancedPlaylistId = awarenessPrefs.lectureLastAdvancedPlaylistId,
                            updatedAtMillis = localUpdated
                        )
                        lectureDocRef.set(payload, SetOptions.merge())
                    } else {
                        val cloudModel = parseCloudLecturePlaylist(lectureSnap)
                        if (cloudModel != null) {
                            if (cloudModel.playlists.isNotEmpty()) {
                                awarenessPrefs.saveLecturePlaylists(cloudModel.playlists, cloudModel.activePlaylistId)
                            }
                            awarenessPrefs.lectureLastAdvancedDate = cloudModel.lastAdvancedDate
                            awarenessPrefs.lectureLastAdvancedPlaylistId = cloudModel.lastAdvancedPlaylistId
                            awarenessPrefs.lectureUpdatedAtMillis = cloudUpdated
                            _cloudLecturePlaylist.value = cloudModel
                        }
                    }
                } else if (localPlaylists.isNotEmpty()) {
                    val now = if (localUpdated > 0L) localUpdated else System.currentTimeMillis()
                    awarenessPrefs.lectureUpdatedAtMillis = now
                    val payload = buildLectureCloudPayload(
                        playlists = localPlaylists,
                        activePlaylistId = localActiveId,
                        lastAdvancedDate = awarenessPrefs.lectureLastAdvancedDate,
                        lastAdvancedPlaylistId = awarenessPrefs.lectureLastAdvancedPlaylistId,
                        updatedAtMillis = now
                    )
                    lectureDocRef.set(payload, SetOptions.merge())
                }
            } catch (e: Exception) {
                Log.w(tag, "Initial lecture playlist fetch/upload error", e)
            }

            // Initial bidirectional sync of Strong Maya Attack Shelter Playlists
            try {
                val mayaDocRef = userDoc.collection("preferences").document("maya_playlist")
                val mayaSnap = mayaDocRef.get().await()
                val localMayaPlaylists = awarenessPrefs.getMayaPlaylists()
                val localMayaActiveId = awarenessPrefs.activeMayaPlaylistId
                val localMayaUpdated = awarenessPrefs.mayaUpdatedAtMillis

                if (mayaSnap.exists() && (!mayaSnap.getString("playlistId").isNullOrEmpty() || mayaSnap.get("playlists") != null)) {
                    val cloudUpdated = mayaSnap.getLong("updatedAtMillis") ?: 0L
                    if (localMayaPlaylists.isNotEmpty() && localMayaUpdated > cloudUpdated) {
                        val payload = buildLectureCloudPayload(
                            playlists = localMayaPlaylists,
                            activePlaylistId = localMayaActiveId,
                            lastAdvancedDate = null,
                            lastAdvancedPlaylistId = null,
                            updatedAtMillis = localMayaUpdated
                        )
                        mayaDocRef.set(payload, SetOptions.merge())
                    } else {
                        val cloudModel = parseCloudLecturePlaylist(mayaSnap)
                        if (cloudModel != null) {
                            if (cloudModel.playlists.isNotEmpty()) {
                                awarenessPrefs.saveMayaPlaylists(cloudModel.playlists, cloudModel.activePlaylistId)
                            }
                            awarenessPrefs.mayaUpdatedAtMillis = cloudUpdated
                            _cloudMayaPlaylist.value = cloudModel
                        }
                    }
                } else if (localMayaPlaylists.isNotEmpty()) {
                    val now = if (localMayaUpdated > 0L) localMayaUpdated else System.currentTimeMillis()
                    awarenessPrefs.mayaUpdatedAtMillis = now
                    val payload = buildLectureCloudPayload(
                        playlists = localMayaPlaylists,
                        activePlaylistId = localMayaActiveId,
                        lastAdvancedDate = null,
                        lastAdvancedPlaylistId = null,
                        updatedAtMillis = now
                    )
                    mayaDocRef.set(payload, SetOptions.merge())
                }
            } catch (e: Exception) {
                Log.w(tag, "Initial maya playlist fetch/upload error", e)
            }

            // Initial bidirectional sync of Chanted 16 Rounds Google Drive Playlists
            try {
                val chantedDocRef = userDoc.collection("preferences").document("chanted_playlist")
                val chantedSnap = chantedDocRef.get().await()
                val localChantedPlaylists = awarenessPrefs.getChantedPlaylists()
                val localChantedActiveId = awarenessPrefs.activeChantedPlaylistId
                val localChantedUpdated = awarenessPrefs.chantedUpdatedAtMillis

                if (chantedSnap.exists() && (!chantedSnap.getString("playlistId").isNullOrEmpty() || chantedSnap.get("playlists") != null)) {
                    val cloudUpdated = chantedSnap.getLong("updatedAtMillis") ?: 0L
                    if (localChantedPlaylists.isNotEmpty() && localChantedUpdated > cloudUpdated) {
                        val payload = buildLectureCloudPayload(
                            playlists = localChantedPlaylists,
                            activePlaylistId = localChantedActiveId,
                            lastAdvancedDate = awarenessPrefs.chantedLastAdvancedDate,
                            lastAdvancedPlaylistId = awarenessPrefs.chantedLastAdvancedPlaylistId,
                            updatedAtMillis = localChantedUpdated
                        )
                        chantedDocRef.set(payload, SetOptions.merge())
                    } else {
                        val cloudModel = parseCloudLecturePlaylist(chantedSnap)
                        if (cloudModel != null) {
                            if (cloudModel.playlists.isNotEmpty()) {
                                awarenessPrefs.saveChantedPlaylists(cloudModel.playlists, cloudModel.activePlaylistId)
                            }
                            awarenessPrefs.chantedLastAdvancedDate = cloudModel.lastAdvancedDate
                            awarenessPrefs.chantedLastAdvancedPlaylistId = cloudModel.lastAdvancedPlaylistId
                            awarenessPrefs.chantedUpdatedAtMillis = cloudUpdated
                            _cloudChantedPlaylist.value = cloudModel
                        }
                    }
                } else if (localChantedPlaylists.isNotEmpty()) {
                    val now = if (localChantedUpdated > 0L) localChantedUpdated else System.currentTimeMillis()
                    awarenessPrefs.chantedUpdatedAtMillis = now
                    val payload = buildLectureCloudPayload(
                        playlists = localChantedPlaylists,
                        activePlaylistId = localChantedActiveId,
                        lastAdvancedDate = awarenessPrefs.chantedLastAdvancedDate,
                        lastAdvancedPlaylistId = awarenessPrefs.chantedLastAdvancedPlaylistId,
                        updatedAtMillis = now
                    )
                    chantedDocRef.set(payload, SetOptions.merge())
                }
            } catch (e: Exception) {
                Log.w(tag, "Initial chanted playlist fetch/upload error", e)
            }
        } catch (e: Exception) {
            Log.e(tag, "Failed to upload local data to cloud", e)
        }
    }

    private fun attachListeners(userId: String, scope: CoroutineScope) {
        val fs = firestore ?: return
        val userDoc = fs.collection("users").document(userId)

        // 1. Daily Summaries listener
        val summarySub = userDoc.collection("daily_summaries")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(tag, "Daily summaries listen error", error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    scope.launch(Dispatchers.IO) {
                        val list = snapshot.documents.mapNotNull { doc ->
                            try {
                                parseDailySummaryDoc(doc)
                            } catch (e: Exception) {
                                null
                            }
                        }
                        if (list.isNotEmpty()) {
                            dailySummarySyncMutex.withLock {
                                val localByDate = activityDao.getAllDailySummariesOnce().associateBy { it.dateKey }
                                val nightSleepByDate = findPreferredNightSleepByDate(activityDao.getAllSessionsOnce())
                                val safeList = list.mapNotNull { remote ->
                                    val local = localByDate[remote.dateKey]
                                    val merged = mergeDailySummary(local, remote, nightSleepByDate[remote.dateKey])
                                    if (local == null || merged != local) merged else null
                                }
                                if (safeList.isNotEmpty()) {
                                    activityDao.upsertDailySummaries(safeList)
                                }
                            }
                        }
                        _syncStatus.value = SyncStatus.SYNCED
                        _lastSyncTimeMillis.value = System.currentTimeMillis()
                    }
                }
            }
        activeListeners.add(summarySub)

        // 2. Activity Sessions listener
        val sessionSub = userDoc.collection("activity_sessions")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(tag, "Sessions listen error", error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    scope.launch(Dispatchers.IO) {
                        val list = snapshot.documents.mapNotNull { doc ->
                            try {
                                val id = doc.getLong("id") ?: doc.id.toLongOrNull() ?: return@mapNotNull null
                                val dateKey = doc.getString("dateKey") ?: return@mapNotNull null
                                val activityType = doc.getString("activityType") ?: "SLEEP"
                                ActivitySession(
                                    id = id,
                                    dateKey = dateKey,
                                    activityType = activityType,
                                    subType = doc.getString("subType") ?: "",
                                    startTimeMillis = doc.getLong("startTimeMillis") ?: System.currentTimeMillis(),
                                    endTimeMillis = doc.getLong("endTimeMillis"),
                                    durationMinutes = doc.getLong("durationMinutes") ?: 0L,
                                    note = doc.getString("note") ?: "",
                                    bookId = doc.getLong("bookId"),
                                    bookTitle = doc.getString("bookTitle")
                                )
                            } catch (e: Exception) {
                                null
                            }
                        }
                        if (list.isNotEmpty()) {
                            val localActiveById = activityDao.getActiveSessionsOnce().associateBy { it.id }
                            val safeList = list.filter { remote ->
                                val localActive = localActiveById[remote.id]
                                when {
                                    localActive == null -> true
                                    localActive.startTimeMillis != remote.startTimeMillis -> {
                                        // Protect running local session from ID-colliding historical cloud records
                                        false
                                    }
                                    remote.endTimeMillis == null -> false
                                    else -> remote.endTimeMillis >= localActive.startTimeMillis
                                }
                            }
                            if (safeList.isNotEmpty()) {
                                activityDao.upsertSessions(safeList)
                                val affectedSleepDates = safeList
                                    .filter { it.activityType == "SLEEP" && it.subType != "NAP" && it.subType != "DAY_NAP" }
                                    .map { it.dateKey }
                                    .distinct()
                                if (affectedSleepDates.isNotEmpty()) {
                                    reconcileNightSleepSummaries(affectedSleepDates)
                                }
                            }
                        }
                        _syncStatus.value = SyncStatus.SYNCED
                        _lastSyncTimeMillis.value = System.currentTimeMillis()
                    }
                }
            }
        activeListeners.add(sessionSub)

        // 3. Books listener
        val booksSub = userDoc.collection("books")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(tag, "Books listen error", error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    scope.launch(Dispatchers.IO) {
                        val list = snapshot.documents.mapNotNull { doc ->
                            try {
                                val id = doc.getLong("id") ?: doc.id.toLongOrNull() ?: return@mapNotNull null
                                val title = doc.getString("title") ?: return@mapNotNull null
                                val statusStr = doc.getString("status") ?: "NOT_READ"
                                val status = try {
                                    BookStatus.valueOf(statusStr)
                                } catch (e: Exception) {
                                    BookStatus.NOT_READ
                                }
                                BookEntity(
                                    id = id,
                                    title = title,
                                    status = status,
                                    completionCount = (doc.getLong("completionCount") ?: 0L).toInt(),
                                    createdAtMillis = doc.getLong("createdAtMillis") ?: System.currentTimeMillis(),
                                    lastReadTimestamp = doc.getLong("lastReadTimestamp")
                                )
                            } catch (e: Exception) {
                                null
                            }
                        }
                        if (list.isNotEmpty()) {
                            val existingBooks = bookDao.getAllBooksOnce()
                            val resolvedList = list.map { remoteBook ->
                                val localMatch = existingBooks.find { it.title.equals(remoteBook.title, ignoreCase = true) }
                                if (localMatch != null) {
                                    remoteBook.copy(id = localMatch.id)
                                } else {
                                    remoteBook
                                }
                            }
                            bookDao.upsertBooks(resolvedList)
                        }
                        _syncStatus.value = SyncStatus.SYNCED
                        _lastSyncTimeMillis.value = System.currentTimeMillis()
                    }
                }
            }
        activeListeners.add(booksSub)

        // 4. Checklist Items listener
        val checklistSub = userDoc.collection("checklist_items")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(tag, "Checklist items listen error", error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    scope.launch(Dispatchers.IO) {
                        val list = snapshot.documents.mapNotNull { doc ->
                            try {
                                val id = doc.getLong("id") ?: doc.id.toLongOrNull() ?: return@mapNotNull null
                                val title = doc.getString("title") ?: return@mapNotNull null
                                ChecklistItem(
                                    id = id,
                                    title = title,
                                    createdAtMillis = doc.getLong("createdAtMillis") ?: System.currentTimeMillis()
                                )
                            } catch (e: Exception) {
                                null
                            }
                        }
                        val remoteIds = list.map { it.id }.toSet()
                        val localItems = activityDao.getAllChecklistItemsOnce()
                        for (localItem in localItems) {
                            if (localItem.id !in remoteIds && !pendingChecklistUploadIds.contains(localItem.id)) {
                                activityDao.deleteChecklistItem(localItem.id)
                                activityDao.deleteCompletionsForItem(localItem.id)
                            }
                        }
                        if (list.isNotEmpty()) {
                            activityDao.upsertChecklistItems(list)
                            layoutPreferences?.markChecklistDefaultsSeeded()
                        }
                        _syncStatus.value = SyncStatus.SYNCED
                        _lastSyncTimeMillis.value = System.currentTimeMillis()
                    }
                }
            }
        activeListeners.add(checklistSub)

        // 5. Checklist Completions listener
        val completionSub = userDoc.collection("checklist_completions")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(tag, "Checklist completions listen error", error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    scope.launch(Dispatchers.IO) {
                        val list = snapshot.documents.mapNotNull { doc ->
                            try {
                                val dateKey = doc.getString("dateKey") ?: return@mapNotNull null
                                val itemId = doc.getLong("itemId") ?: return@mapNotNull null
                                DailyChecklistCompletion(
                                    dateKey = dateKey,
                                    itemId = itemId,
                                    isCompleted = doc.getBoolean("isCompleted") ?: false,
                                    completedAtMillis = doc.getLong("completedAtMillis") ?: System.currentTimeMillis()
                                )
                            } catch (e: Exception) {
                                null
                            }
                        }
                        if (list.isNotEmpty()) {
                            activityDao.upsertChecklistCompletions(list)
                        }
                        _syncStatus.value = SyncStatus.SYNCED
                        _lastSyncTimeMillis.value = System.currentTimeMillis()
                    }
                }
            }
        activeListeners.add(completionSub)

        // 6. Timer Selection Preference listener
        val timerPrefSub = userDoc.collection("preferences").document("timer_selection")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(tag, "Timer pref listen error", error)
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    val bookId = snapshot.getLong("selectedBookId")
                    val bookTitle = snapshot.getString("selectedBookTitle")
                    _cloudSelectedTimerBook.value = Pair(bookId, bookTitle)
                } else {
                    _cloudSelectedTimerBook.value = null
                }
            }
        activeListeners.add(timerPrefSub)

        // 7. Lecture Playlist Preference listener (Real-time cross-device sync)
        val lecturePrefSub = userDoc.collection("preferences").document("lecture_playlist")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(tag, "Lecture playlist listen error", error)
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    val cloudModel = parseCloudLecturePlaylist(snapshot)
                    if (cloudModel != null) {
                        if (cloudModel.playlists.isNotEmpty()) {
                            awarenessPrefs.saveLecturePlaylists(cloudModel.playlists, cloudModel.activePlaylistId)
                        }
                        awarenessPrefs.lectureLastAdvancedDate = cloudModel.lastAdvancedDate
                        awarenessPrefs.lectureLastAdvancedPlaylistId = cloudModel.lastAdvancedPlaylistId
                        awarenessPrefs.lectureUpdatedAtMillis = cloudModel.updatedAtMillis
                        _cloudLecturePlaylist.value = cloudModel
                    }
                } else if (snapshot != null && !snapshot.exists()) {
                    if (awarenessPrefs.getLecturePlaylists().isNotEmpty()) {
                        awarenessPrefs.clearLecturePlaylist()
                    }
                    _cloudLecturePlaylist.value = null
                }
            }
        activeListeners.add(lecturePrefSub)

        // 8. Strong Maya Attack Shelter Playlist Preference listener (Real-time cross-device sync)
        val mayaPrefSub = userDoc.collection("preferences").document("maya_playlist")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(tag, "Maya playlist listen error", error)
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    val cloudModel = parseCloudLecturePlaylist(snapshot)
                    if (cloudModel != null) {
                        if (cloudModel.playlists.isNotEmpty()) {
                            awarenessPrefs.saveMayaPlaylists(cloudModel.playlists, cloudModel.activePlaylistId)
                        }
                        awarenessPrefs.mayaUpdatedAtMillis = cloudModel.updatedAtMillis
                        _cloudMayaPlaylist.value = cloudModel
                    }
                } else if (snapshot != null && !snapshot.exists()) {
                    if (awarenessPrefs.getMayaPlaylists().isNotEmpty()) {
                        awarenessPrefs.clearMayaPlaylists()
                    }
                    _cloudMayaPlaylist.value = null
                }
            }
        activeListeners.add(mayaPrefSub)

        // 9. Chanted 16 Rounds Drive Playlist Preference listener (Real-time cross-device sync)
        val chantedPrefSub = userDoc.collection("preferences").document("chanted_playlist")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(tag, "Chanted playlist listen error", error)
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    val cloudModel = parseCloudLecturePlaylist(snapshot)
                    if (cloudModel != null) {
                        if (cloudModel.playlists.isNotEmpty()) {
                            awarenessPrefs.saveChantedPlaylists(cloudModel.playlists, cloudModel.activePlaylistId)
                        }
                        awarenessPrefs.chantedLastAdvancedDate = cloudModel.lastAdvancedDate
                        awarenessPrefs.chantedLastAdvancedPlaylistId = cloudModel.lastAdvancedPlaylistId
                        awarenessPrefs.chantedUpdatedAtMillis = cloudModel.updatedAtMillis
                        _cloudChantedPlaylist.value = cloudModel
                    }
                } else if (snapshot != null && !snapshot.exists()) {
                    if (awarenessPrefs.getChantedPlaylists().isNotEmpty()) {
                        awarenessPrefs.clearChantedPlaylists()
                    }
                    _cloudChantedPlaylist.value = null
                }
            }
        activeListeners.add(chantedPrefSub)
    }

    private suspend fun reconcileNightSleepSummaries(targetDateKeys: List<String>? = null) {
        val repaired = dailySummarySyncMutex.withLock {
            val timeFormatter = SimpleDateFormat("hh:mm a", Locale.getDefault())
            val allSessions = activityDao.getAllSessionsOnce()
            val nightSleepByDate = findPreferredNightSleepByDate(allSessions)
            val datesToCheck = targetDateKeys ?: nightSleepByDate.keys.toList()
            if (datesToCheck.isEmpty()) return@withLock emptyList()

            val summariesByDate = activityDao.getAllDailySummariesOnce().associateBy { it.dateKey }
            val result = mutableListOf<DailySummary>()

            for (dateKey in datesToCheck) {
                val nightSession = nightSleepByDate[dateKey] ?: continue
                val existing = summariesByDate[dateKey]
                val expectedBed = timeFormatter.format(Date(nightSession.startTimeMillis))
                val expectedWake = nightSession.endTimeMillis?.let { timeFormatter.format(Date(it)) }

                val needsBedRepair = existing?.bedTimePreviousNight.isNullOrBlank()
                val needsWakeRepair = existing?.wakeUpTime.isNullOrBlank() && expectedWake != null

                if (existing == null || needsBedRepair || needsWakeRepair) {
                    val repairTs = maxOf(existing?.sleepTimesUpdatedAtMillis ?: 0L, nightSession.endTimeMillis ?: nightSession.startTimeMillis)
                    val updated = (existing ?: DailySummary(dateKey = dateKey)).copy(
                        bedTimePreviousNight = existing?.bedTimePreviousNight?.takeIf { it.isNotBlank() } ?: expectedBed,
                        wakeUpTime = existing?.wakeUpTime?.takeIf { it.isNotBlank() } ?: expectedWake,
                        updatedAtMillis = maxOf(existing?.updatedAtMillis ?: 0L, repairTs),
                        sleepTimesUpdatedAtMillis = repairTs
                    )
                    result.add(updated)
                }
            }

            if (result.isNotEmpty()) {
                activityDao.upsertDailySummaries(result)
            }
            result
        }
        repaired.forEach {
            syncSummaryToCloud(it, syncNullSleepTimes = false, fields = setOf(SummaryField.SLEEP_TIMES))
        }
    }

    suspend fun refreshSummariesFromCloud(userId: String) = withContext(Dispatchers.IO) {
        try {
            val fs = firestore ?: return@withContext
            val snap = fs.collection("users").document(userId)
                .collection("daily_summaries")
                .get()
                .await()
            val list = snap.documents.mapNotNull { doc ->
                try {
                    parseDailySummaryDoc(doc)
                } catch (_: Exception) {
                    null
                }
            }
            if (list.isNotEmpty()) {
                dailySummarySyncMutex.withLock {
                    val localByDate = activityDao.getAllDailySummariesOnce().associateBy { it.dateKey }
                    val nightSleepByDate = findPreferredNightSleepByDate(activityDao.getAllSessionsOnce())
                    val safeList = list.mapNotNull { remote ->
                        val local = localByDate[remote.dateKey]
                        val merged = mergeDailySummary(local, remote, nightSleepByDate[remote.dateKey])
                        if (local == null || merged != local) merged else null
                    }
                    if (safeList.isNotEmpty()) {
                        activityDao.upsertDailySummaries(safeList)
                    }
                }
            }
            _syncStatus.value = SyncStatus.SYNCED
            _lastSyncTimeMillis.value = System.currentTimeMillis()
        } catch (e: Exception) {
            Log.w(tag, "Resume summaries pull error", e)
        }
    }

    // Direct write helpers to immediately mirror local changes to Firestore
    fun syncSummaryToCloud(
        summary: DailySummary,
        syncNullSleepTimes: Boolean = false,
        fields: Set<SummaryField>? = null
    ) {
        val uid = resolveUid() ?: return
        val data = buildDailySummaryPayload(
            summary = summary,
            includeNullSleepTimes = syncNullSleepTimes,
            fields = fields
        )
        firestore?.collection("users")?.document(uid)
            ?.collection("daily_summaries")
            ?.document(summary.dateKey)
            ?.set(data, SetOptions.merge())
            ?.addOnSuccessListener {
                _syncStatus.value = SyncStatus.SYNCED
                _lastSyncTimeMillis.value = System.currentTimeMillis()
            }
            ?.addOnFailureListener { e ->
                Log.w(tag, "Failed to sync DailySummary ${summary.dateKey}", e)
                _syncStatus.value = SyncStatus.ERROR
            }
    }

    fun syncSessionToCloud(session: ActivitySession) {
        val uid = resolveUid() ?: return
        val data = hashMapOf(
            "id" to session.id,
            "dateKey" to session.dateKey,
            "activityType" to session.activityType,
            "subType" to session.subType,
            "startTimeMillis" to session.startTimeMillis,
            "endTimeMillis" to session.endTimeMillis,
            "durationMinutes" to session.durationMinutes,
            "note" to session.note,
            "bookId" to session.bookId,
            "bookTitle" to session.bookTitle
        )
        firestore?.collection("users")?.document(uid)
            ?.collection("activity_sessions")
            ?.document(session.id.toString())
            ?.set(data, SetOptions.merge())
    }

    fun deleteSessionFromCloud(sessionId: Long) {
        val uid = resolveUid() ?: return
        firestore?.collection("users")?.document(uid)
            ?.collection("activity_sessions")
            ?.document(sessionId.toString())
            ?.delete()
    }

    fun syncBookToCloud(book: BookEntity) {
        val uid = resolveUid() ?: return
        val data = hashMapOf(
            "id" to book.id,
            "title" to book.title,
            "status" to book.status.name,
            "completionCount" to book.completionCount,
            "createdAtMillis" to book.createdAtMillis,
            "lastReadTimestamp" to book.lastReadTimestamp
        )
        firestore?.collection("users")?.document(uid)
            ?.collection("books")
            ?.document(book.id.toString())
            ?.set(data, SetOptions.merge())
    }

    fun deleteBookFromCloud(bookId: Long) {
        val uid = resolveUid() ?: return
        firestore?.collection("users")?.document(uid)
            ?.collection("books")
            ?.document(bookId.toString())
            ?.delete()
    }

    fun syncChecklistItemToCloud(item: ChecklistItem) {
        val uid = resolveUid() ?: return
        val fs = firestore ?: return
        pendingChecklistUploadIds.add(item.id)
        val data = hashMapOf(
            "id" to item.id,
            "title" to item.title,
            "createdAtMillis" to item.createdAtMillis
        )
        val userDoc = fs.collection("users").document(uid)
        userDoc.collection("checklist_items")
            .document(item.id.toString())
            .set(data, SetOptions.merge())
            .addOnCompleteListener {
                pendingChecklistUploadIds.remove(item.id)
            }
        userDoc.collection("preferences")
            .document("checklist_settings")
            .set(
                hashMapOf(
                    "defaultsSeeded" to true,
                    "updatedAtMillis" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            )
    }

    fun deleteChecklistItemFromCloud(itemId: Long) {
        pendingChecklistUploadIds.remove(itemId)
        val uid = resolveUid() ?: return
        val fs = firestore ?: return
        val userDoc = fs.collection("users").document(uid)
        userDoc.collection("checklist_items")
            .document(itemId.toString())
            .delete()
        userDoc.collection("checklist_completions")
            .whereEqualTo("itemId", itemId)
            .get()
            .addOnSuccessListener { snap ->
                for (doc in snap.documents) {
                    doc.reference.delete()
                }
            }
        userDoc.collection("preferences")
            .document("checklist_settings")
            .set(
                hashMapOf(
                    "defaultsSeeded" to true,
                    "deletedIds" to FieldValue.arrayUnion(itemId),
                    "updatedAtMillis" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            )
    }

    fun syncChecklistCompletionToCloud(completion: DailyChecklistCompletion) {
        val uid = resolveUid() ?: return
        val docKey = "${completion.dateKey}_${completion.itemId}"
        val data = hashMapOf(
            "dateKey" to completion.dateKey,
            "itemId" to completion.itemId,
            "isCompleted" to completion.isCompleted,
            "completedAtMillis" to completion.completedAtMillis
        )
        firestore?.collection("users")?.document(uid)
            ?.collection("checklist_completions")
            ?.document(docKey)
            ?.set(data, SetOptions.merge())
    }

    fun syncSelectedTimerBook(bookId: Long?, bookTitle: String?) {
        val uid = resolveUid() ?: return
        val data = hashMapOf(
            "selectedBookId" to bookId,
            "selectedBookTitle" to bookTitle,
            "updatedAtMillis" to System.currentTimeMillis()
        )
        firestore?.collection("users")?.document(uid)
            ?.collection("preferences")
            ?.document("timer_selection")
            ?.set(data, SetOptions.merge())
    }

    private fun parseCloudLecturePlaylist(snapshot: com.google.firebase.firestore.DocumentSnapshot): CloudLecturePlaylist? {
        val rawPlaylists = snapshot.get("playlists") as? List<*>
        val parsedPlaylists = rawPlaylists?.mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            val pId = (map["playlistId"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val pUrl = (map["url"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            LecturePlaylistItem(
                playlistId = pId,
                url = pUrl,
                title = map["title"] as? String,
                currentVideoIndex = ((map["currentVideoIndex"] as? Number)?.toInt() ?: 1).coerceAtLeast(1),
                totalVideos = (map["totalVideos"] as? Number)?.toInt()?.takeIf { it > 0 },
                currentVideoId = map["currentVideoId"] as? String,
                currentVideoTitle = map["currentVideoTitle"] as? String,
                updatedAtMillis = (map["updatedAtMillis"] as? Number)?.toLong() ?: System.currentTimeMillis()
            )
        } ?: emptyList()

        val url = snapshot.getString("url")
        val playlistId = snapshot.getString("playlistId")
        val title = snapshot.getString("title")
        val index = (snapshot.getLong("currentVideoIndex") ?: 1L).toInt().coerceAtLeast(1)
        val total = snapshot.getLong("totalVideos")?.toInt()
        val videoId = snapshot.getString("currentVideoId")
        val videoTitle = snapshot.getString("currentVideoTitle")
        val lastAdvanced = snapshot.getString("lastAdvancedDate")
        val lastAdvancedPlaylist = snapshot.getString("lastAdvancedPlaylistId")
        val updatedAt = snapshot.getLong("updatedAtMillis") ?: System.currentTimeMillis()

        val finalPlaylists = if (parsedPlaylists.isNotEmpty()) {
            parsedPlaylists
        } else if (!url.isNullOrEmpty() && !playlistId.isNullOrEmpty()) {
            listOf(
                LecturePlaylistItem(
                    playlistId = playlistId,
                    url = url,
                    title = title,
                    currentVideoIndex = index,
                    totalVideos = total,
                    currentVideoId = videoId,
                    currentVideoTitle = videoTitle,
                    updatedAtMillis = updatedAt
                )
            )
        } else {
            return null
        }

        val activeId = snapshot.getString("activePlaylistId") ?: playlistId ?: finalPlaylists.firstOrNull()?.playlistId
        val activeItem = finalPlaylists.find { it.playlistId == activeId } ?: finalPlaylists.firstOrNull()

        return CloudLecturePlaylist(
            url = activeItem?.url ?: url,
            playlistId = activeItem?.playlistId ?: playlistId,
            title = activeItem?.title ?: title,
            currentVideoIndex = activeItem?.currentVideoIndex ?: index,
            totalVideos = activeItem?.totalVideos ?: total,
            lastAdvancedDate = lastAdvanced,
            updatedAtMillis = updatedAt,
            currentVideoId = activeItem?.currentVideoId ?: videoId,
            currentVideoTitle = activeItem?.currentVideoTitle ?: videoTitle,
            playlists = finalPlaylists,
            activePlaylistId = activeItem?.playlistId,
            lastAdvancedPlaylistId = lastAdvancedPlaylist
        )
    }

    private fun buildLectureCloudPayload(
        playlists: List<LecturePlaylistItem>,
        activePlaylistId: String?,
        lastAdvancedDate: String?,
        lastAdvancedPlaylistId: String?,
        updatedAtMillis: Long
    ): HashMap<String, Any?> {
        val active = playlists.find { it.playlistId == activePlaylistId } ?: playlists.firstOrNull()
        val serializedPlaylists = playlists.map { item ->
            hashMapOf<String, Any?>(
                "playlistId" to item.playlistId,
                "url" to item.url,
                "title" to item.title,
                "currentVideoIndex" to item.currentVideoIndex.coerceAtLeast(1),
                "totalVideos" to item.totalVideos,
                "currentVideoId" to item.currentVideoId,
                "currentVideoTitle" to item.currentVideoTitle,
                "updatedAtMillis" to item.updatedAtMillis
            )
        }
        return hashMapOf(
            "url" to active?.url,
            "playlistId" to active?.playlistId,
            "title" to active?.title,
            "currentVideoIndex" to (active?.currentVideoIndex ?: 1).coerceAtLeast(1),
            "currentVideoId" to active?.currentVideoId,
            "currentVideoTitle" to active?.currentVideoTitle,
            "totalVideos" to active?.totalVideos,
            "activePlaylistId" to active?.playlistId,
            "playlists" to serializedPlaylists,
            "lastAdvancedDate" to lastAdvancedDate,
            "lastAdvancedPlaylistId" to lastAdvancedPlaylistId,
            "updatedAtMillis" to updatedAtMillis
        )
    }

    fun syncLecturePlaylistsToCloud(
        playlists: List<LecturePlaylistItem>,
        activePlaylistId: String?,
        lastAdvancedDate: String?,
        lastAdvancedPlaylistId: String?
    ) {
        val uid = resolveUid() ?: return
        val now = System.currentTimeMillis()
        awarenessPrefs.lectureUpdatedAtMillis = now
        val data = buildLectureCloudPayload(
            playlists = playlists,
            activePlaylistId = activePlaylistId,
            lastAdvancedDate = lastAdvancedDate,
            lastAdvancedPlaylistId = lastAdvancedPlaylistId,
            updatedAtMillis = now
        )
        firestore?.collection("users")?.document(uid)
            ?.collection("preferences")
            ?.document("lecture_playlist")
            ?.set(data, SetOptions.merge())
    }

    fun syncLecturePlaylistToCloud(
        url: String?,
        playlistId: String?,
        title: String?,
        currentVideoIndex: Int,
        totalVideos: Int?,
        lastAdvancedDate: String?,
        currentVideoId: String? = null,
        currentVideoTitle: String? = null
    ) {
        val playlists = awarenessPrefs.getLecturePlaylists()
        if (playlists.isNotEmpty()) {
            syncLecturePlaylistsToCloud(
                playlists = playlists,
                activePlaylistId = playlistId ?: awarenessPrefs.activeLecturePlaylistId,
                lastAdvancedDate = lastAdvancedDate,
                lastAdvancedPlaylistId = awarenessPrefs.lectureLastAdvancedPlaylistId
            )
            return
        }
        val uid = resolveUid() ?: return
        val now = System.currentTimeMillis()
        awarenessPrefs.lectureUpdatedAtMillis = now
        val data = hashMapOf(
            "url" to url,
            "playlistId" to playlistId,
            "title" to title,
            "currentVideoIndex" to currentVideoIndex.coerceAtLeast(1),
            "currentVideoId" to currentVideoId,
            "currentVideoTitle" to currentVideoTitle,
            "totalVideos" to totalVideos,
            "lastAdvancedDate" to lastAdvancedDate,
            "updatedAtMillis" to now
        )
        firestore?.collection("users")?.document(uid)
            ?.collection("preferences")
            ?.document("lecture_playlist")
            ?.set(data, SetOptions.merge())
    }

    fun deleteLecturePlaylistFromCloud() {
        val uid = resolveUid() ?: return
        firestore?.collection("users")?.document(uid)
            ?.collection("preferences")
            ?.document("lecture_playlist")
            ?.delete()
    }

    fun syncMayaPlaylistsToCloud(
        playlists: List<LecturePlaylistItem>,
        activePlaylistId: String?
    ) {
        val uid = resolveUid() ?: return
        val now = System.currentTimeMillis()
        awarenessPrefs.mayaUpdatedAtMillis = now
        val data = buildLectureCloudPayload(
            playlists = playlists,
            activePlaylistId = activePlaylistId,
            lastAdvancedDate = null,
            lastAdvancedPlaylistId = null,
            updatedAtMillis = now
        )
        firestore?.collection("users")?.document(uid)
            ?.collection("preferences")
            ?.document("maya_playlist")
            ?.set(data, SetOptions.merge())
    }

    fun deleteMayaPlaylistsFromCloud() {
        val uid = resolveUid() ?: return
        firestore?.collection("users")?.document(uid)
            ?.collection("preferences")
            ?.document("maya_playlist")
            ?.delete()
    }

    fun syncChantedPlaylistsToCloud(
        playlists: List<LecturePlaylistItem>,
        activePlaylistId: String?,
        lastAdvancedDate: String?,
        lastAdvancedPlaylistId: String?
    ) {
        val uid = resolveUid() ?: return
        val now = System.currentTimeMillis()
        awarenessPrefs.chantedUpdatedAtMillis = now
        val data = buildLectureCloudPayload(
            playlists = playlists,
            activePlaylistId = activePlaylistId,
            lastAdvancedDate = lastAdvancedDate,
            lastAdvancedPlaylistId = lastAdvancedPlaylistId,
            updatedAtMillis = now
        )
        firestore?.collection("users")?.document(uid)
            ?.collection("preferences")
            ?.document("chanted_playlist")
            ?.set(data, SetOptions.merge())
    }

    fun deleteChantedPlaylistsFromCloud() {
        val uid = resolveUid() ?: return
        firestore?.collection("users")?.document(uid)
            ?.collection("preferences")
            ?.document("chanted_playlist")
            ?.delete()
    }

    suspend fun manualSyncNow(userId: String) = withContext(Dispatchers.IO) {
        _syncStatus.value = SyncStatus.SYNCING
        try {
            uploadLocalDataToCloud(userId)
            _syncStatus.value = SyncStatus.SYNCED
            _lastSyncTimeMillis.value = System.currentTimeMillis()
        } catch (e: Exception) {
            Log.e(tag, "Manual sync failed", e)
            _syncStatus.value = SyncStatus.ERROR
        }
    }
}
