package com.example.data.repository

import com.example.data.db.ActivityDao
import com.example.data.db.BookDao
import com.example.data.firestore.FirestoreSyncRepository
import com.example.data.firestore.SummaryField
import com.example.data.model.ActivitySession
import com.example.data.model.BookEntity
import com.example.data.model.BookStatus
import com.example.data.model.ChecklistItem
import com.example.data.model.DailyChecklistCompletion
import com.example.data.model.DailySummary
import com.example.data.prefs.LayoutPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class TrackerRepository(
    private val dao: ActivityDao,
    private val bookDao: BookDao,
    val firestoreSync: FirestoreSyncRepository? = null,
    private val layoutPreferences: LayoutPreferences? = null
) {

    private val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
    private val summaryMutex = Mutex()
    private val checklistMutex = Mutex()

    @Volatile
    private var hasSeededChecklistInMemory = false

    fun observeSessionsForDate(dateKey: String): Flow<List<ActivitySession>> =
        dao.getSessionsForDate(dateKey)

    fun observeActiveSessions(): Flow<List<ActivitySession>> =
        dao.getActiveSessions()

    fun observeDailySummary(dateKey: String): Flow<DailySummary?> =
        dao.getDailySummary(dateKey)

    fun observeSummariesInRange(startDate: String, endDate: String): Flow<List<DailySummary>> =
        dao.getDailySummariesInRange(startDate, endDate)

    fun observeSessionsInRange(startDate: String, endDate: String): Flow<List<ActivitySession>> =
        dao.getSessionsInRange(startDate, endDate)

    fun observeAllSummaries(): Flow<List<DailySummary>> =
        dao.getAllDailySummaries()

    fun observeAllSessions(): Flow<List<ActivitySession>> =
        dao.getAllSessions()

    // Checklist Observation
    fun observeChecklistItems(): Flow<List<ChecklistItem>> =
        dao.getAllChecklistItems()

    fun observeChecklistCompletionsForDate(dateKey: String): Flow<List<DailyChecklistCompletion>> =
        dao.getChecklistCompletionsForDate(dateKey)

    fun observeAllChecklistCompletions(): Flow<List<DailyChecklistCompletion>> =
        dao.getAllChecklistCompletions()

    suspend fun seedDefaultChecklistItemsIfEmpty() {
        checklistMutex.withLock {
            // Clean up "Yoga" if present from earlier runs
            dao.deleteChecklistItemByTitle("Yoga")
            val count = dao.getChecklistItemsCount()
            if (count > 0) {
                hasSeededChecklistInMemory = true
                layoutPreferences?.markChecklistDefaultsSeeded()
                return@withLock
            }

            val alreadyInitialized = hasSeededChecklistInMemory ||
                (layoutPreferences?.isChecklistDefaultsSeeded() == true) ||
                (layoutPreferences?.getDeletedChecklistIds()?.isNotEmpty() == true)
            if (alreadyInitialized) {
                layoutPreferences?.markChecklistDefaultsSeeded()
                return@withLock
            }

            // Upgrade safety: if the user already has logged activity/summary history with 0 checklist items,
            // they previously removed their todos, so never re-insert the default item.
            val hasPriorUsage = dao.getDailySummariesCount() > 0 ||
                dao.getSessionsCount() > 0 ||
                dao.getChecklistCompletionsCount() > 0
            if (hasPriorUsage) {
                hasSeededChecklistInMemory = true
                layoutPreferences?.markChecklistDefaultsSeeded()
                return@withLock
            }

            val defaultItem = ChecklistItem(title = "Chanting finished at morning")
            val id = dao.insertChecklistItem(defaultItem)
            hasSeededChecklistInMemory = true
            layoutPreferences?.markChecklistDefaultsSeeded()
            layoutPreferences?.setAutoSeededChecklistItemId(id)
            firestoreSync?.syncChecklistItemToCloud(defaultItem.copy(id = id))
        }
    }

    suspend fun addChecklistItem(title: String): Long {
        if (title.isBlank()) return -1L
        val insertedItem = checklistMutex.withLock {
            val item = ChecklistItem(title = title.trim())
            val id = dao.insertChecklistItem(item)
            hasSeededChecklistInMemory = true
            layoutPreferences?.markChecklistDefaultsSeeded()
            layoutPreferences?.setAutoSeededChecklistItemId(null)
            layoutPreferences?.removeDeletedChecklistId(id)
            item.copy(id = id)
        }
        firestoreSync?.syncChecklistItemToCloud(insertedItem)
        return insertedItem.id
    }

    suspend fun updateChecklistItemTitle(itemId: Long, newTitle: String) {
        if (newTitle.isNotBlank()) {
            val trimmed = newTitle.trim()
            checklistMutex.withLock {
                dao.updateChecklistItemTitle(itemId, trimmed)
                hasSeededChecklistInMemory = true
                layoutPreferences?.markChecklistDefaultsSeeded()
                if (layoutPreferences?.getAutoSeededChecklistItemId() == itemId) {
                    layoutPreferences.setAutoSeededChecklistItemId(null)
                }
            }
            firestoreSync?.syncChecklistItemToCloud(ChecklistItem(id = itemId, title = trimmed))
        }
    }

    suspend fun deleteChecklistItem(itemId: Long) {
        checklistMutex.withLock {
            dao.deleteChecklistItem(itemId)
            dao.deleteCompletionsForItem(itemId)
            hasSeededChecklistInMemory = true
            layoutPreferences?.markChecklistDefaultsSeeded()
            if (layoutPreferences?.getAutoSeededChecklistItemId() == itemId) {
                layoutPreferences.setAutoSeededChecklistItemId(null)
            }
            layoutPreferences?.addDeletedChecklistId(itemId)
        }
        firestoreSync?.deleteChecklistItemFromCloud(itemId)
    }

    suspend fun setChecklistCompletion(dateKey: String, itemId: Long, isCompleted: Boolean) {
        val completion = DailyChecklistCompletion(
            dateKey = dateKey,
            itemId = itemId,
            isCompleted = isCompleted,
            completedAtMillis = System.currentTimeMillis()
        )
        checklistMutex.withLock {
            hasSeededChecklistInMemory = true
            layoutPreferences?.markChecklistDefaultsSeeded()
            if (layoutPreferences?.getAutoSeededChecklistItemId() == itemId) {
                layoutPreferences.setAutoSeededChecklistItemId(null)
            }
            dao.upsertChecklistCompletion(completion)
        }
        firestoreSync?.syncChecklistCompletionToCloud(completion)
    }

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    suspend fun startSession(
        activityType: String,
        subType: String,
        dateKey: String,
        note: String = "",
        bookId: Long? = null,
        bookTitle: String? = null
    ): Long {
        val now = System.currentTimeMillis()
        val nowCal = Calendar.getInstance().apply { timeInMillis = now }
        val realTodayStr = dateFormat.format(nowCal.time)

        // Evening/night sleep started on Today (4 PM or later) belongs to tomorrow morning's sleep summary
        val effectiveDateKey = if (
            activityType == "SLEEP" &&
            subType == "NIGHT_SLEEP" &&
            dateKey == realTodayStr &&
            nowCal.get(Calendar.HOUR_OF_DAY) >= 16
        ) {
            val nextCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
            dateFormat.format(nextCal.time)
        } else {
            dateKey
        }

        val session = ActivitySession(
            dateKey = effectiveDateKey,
            activityType = activityType,
            subType = subType,
            startTimeMillis = now,
            endTimeMillis = null,
            durationMinutes = 0,
            note = note,
            bookId = bookId,
            bookTitle = bookTitle
        )
        val id = dao.insertSession(session)
        val insertedSession = session.copy(id = id)
        firestoreSync?.syncSessionToCloud(insertedSession)

        // If this reading session is tagged with a book, ensure lastReadTimestamp is updated
        if (activityType == "READING" && bookId != null) {
            val book = bookDao.getBookById(bookId)
            if (book != null && book.status == BookStatus.NOT_READ) {
                bookDao.updateBookStatus(bookId, BookStatus.READING, now)
                bookDao.getBookById(bookId)?.let { firestoreSync?.syncBookToCloud(it) }
            }
        }

        // If this is night sleep starting, also record bedTimePreviousNight on effectiveDateKey
        if (activityType == "SLEEP" && subType == "NIGHT_SLEEP") {
            val updatedSummary = summaryMutex.withLock {
                val existing = dao.getDailySummaryOnce(effectiveDateKey) ?: DailySummary(dateKey = effectiveDateKey)
                existing.copy(
                    bedTimePreviousNight = timeFormat.format(Date(now)),
                    updatedAtMillis = now,
                    sleepTimesUpdatedAtMillis = now
                ).also { dao.upsertDailySummary(it) }
            }
            firestoreSync?.syncSummaryToCloud(updatedSummary, fields = setOf(SummaryField.SLEEP_TIMES))
        }
        return id
    }

    suspend fun stopSession(sessionId: Long, endTimeMillis: Long = System.currentTimeMillis()) {
        val session = dao.getSessionById(sessionId) ?: return
        val durationMs = (endTimeMillis - session.startTimeMillis).coerceAtLeast(0L)
        val durationMins = durationMs / (1000 * 60)

        val startDateStr = dateFormat.format(Date(session.startTimeMillis))
        val endDateStr = dateFormat.format(Date(endTimeMillis))

        // If a real NIGHT_SLEEP session was originally tagged with startDateStr and crossed midnight into endDateStr,
        // move it onto the wake-up morning dateKey so Today's sleep & summary reflect last night's sleep.
        val resolvedDateKey = if (
            session.activityType == "SLEEP" &&
            session.subType == "NIGHT_SLEEP" &&
            session.dateKey == startDateStr &&
            endDateStr > startDateStr
        ) {
            endDateStr
        } else {
            session.dateKey
        }

        val updated = session.copy(
            dateKey = resolvedDateKey,
            endTimeMillis = endTimeMillis,
            durationMinutes = durationMins
        )
        dao.updateSession(updated)
        firestoreSync?.syncSessionToCloud(updated)

        // If this was sleep waking up in morning, set wakeUpTime (and bedTimePreviousNight if missing) in DailySummary
        if (session.activityType == "SLEEP") {
            val updatedSummary = summaryMutex.withLock {
                val existing = dao.getDailySummaryOnce(resolvedDateKey) ?: DailySummary(dateKey = resolvedDateKey)
                if (existing.wakeUpTime == null || session.subType == "NIGHT_SLEEP") {
                    val now = System.currentTimeMillis()
                    val resolvedBedTime = if (session.subType == "NIGHT_SLEEP" && existing.bedTimePreviousNight.isNullOrBlank()) {
                        timeFormat.format(Date(session.startTimeMillis))
                    } else {
                        existing.bedTimePreviousNight
                    }
                    existing.copy(
                        bedTimePreviousNight = resolvedBedTime,
                        wakeUpTime = timeFormat.format(Date(endTimeMillis)),
                        updatedAtMillis = now,
                        sleepTimesUpdatedAtMillis = now
                    ).also { dao.upsertDailySummary(it) }
                } else {
                    null
                }
            }
            if (updatedSummary != null) {
                firestoreSync?.syncSummaryToCloud(updatedSummary, fields = setOf(SummaryField.SLEEP_TIMES))
            }
        }
    }

    suspend fun updateSessionBook(sessionId: Long, bookId: Long?, bookTitle: String?) {
        val session = dao.getSessionById(sessionId) ?: return
        val updated = session.copy(
            bookId = bookId,
            bookTitle = bookTitle
        )
        dao.updateSession(updated)
        firestoreSync?.syncSessionToCloud(updated)

        if (bookId != null) {
            val book = bookDao.getBookById(bookId)
            if (book != null && book.status == BookStatus.NOT_READ) {
                bookDao.updateBookStatus(bookId, BookStatus.READING, System.currentTimeMillis())
                bookDao.getBookById(bookId)?.let { firestoreSync?.syncBookToCloud(it) }
            }
        }
    }

    suspend fun setLectureWatched(dateKey: String, watched: Boolean) {
        val now = System.currentTimeMillis()
        val updatedSummary = summaryMutex.withLock {
            val existing = dao.getDailySummaryOnce(dateKey) ?: DailySummary(dateKey = dateKey)
            existing.copy(
                prabhupadaLectureWatched = watched,
                updatedAtMillis = now,
                prabhupadaLectureWatchedUpdatedAtMillis = now
            ).also { dao.upsertDailySummary(it) }
        }
        firestoreSync?.syncSummaryToCloud(updatedSummary, fields = setOf(SummaryField.LECTURE))
    }

    suspend fun setChanted16Rounds(dateKey: String, chanted: Boolean) {
        val now = System.currentTimeMillis()
        val updatedSummary = summaryMutex.withLock {
            val existing = dao.getDailySummaryOnce(dateKey) ?: DailySummary(dateKey = dateKey)
            existing.copy(
                chanted16Rounds = chanted,
                updatedAtMillis = now,
                chanted16RoundsUpdatedAtMillis = now
            ).also { dao.upsertDailySummary(it) }
        }
        firestoreSync?.syncSummaryToCloud(updatedSummary, fields = setOf(SummaryField.CHANTED))
    }

    suspend fun setMayaAttack(dateKey: String, attacked: Boolean) {
        val now = System.currentTimeMillis()
        val updatedSummary = summaryMutex.withLock {
            val existing = dao.getDailySummaryOnce(dateKey) ?: DailySummary(dateKey = dateKey)
            existing.copy(
                strongMayaAttack = attacked,
                updatedAtMillis = now,
                strongMayaAttackUpdatedAtMillis = now
            ).also { dao.upsertDailySummary(it) }
        }
        firestoreSync?.syncSummaryToCloud(updatedSummary, fields = setOf(SummaryField.MAYA))
    }

    suspend fun updateTimes(dateKey: String, bedTime: String?, wakeTime: String?) {
        val now = System.currentTimeMillis()
        val updatedSummary = summaryMutex.withLock {
            val existing = dao.getDailySummaryOnce(dateKey) ?: DailySummary(dateKey = dateKey)
            existing.copy(
                bedTimePreviousNight = bedTime,
                wakeUpTime = wakeTime,
                updatedAtMillis = now,
                sleepTimesUpdatedAtMillis = now
            ).also { dao.upsertDailySummary(it) }
        }
        firestoreSync?.syncSummaryToCloud(
            updatedSummary,
            syncNullSleepTimes = true,
            fields = setOf(SummaryField.SLEEP_TIMES)
        )

        if (!bedTime.isNullOrBlank() && !wakeTime.isNullOrBlank()) {
            syncNightSleepSessionFromTimes(dateKey, bedTime, wakeTime)
        }
    }

    suspend fun syncNightSleepSessionFromTimes(dateKey: String, bedTime: String, wakeTime: String): Long? {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val parsedDate = try { dateFormat.parse(dateKey) ?: Date() } catch (_: Exception) { Date() }

        val bedDate = try { timeFormat.parse(bedTime.trim()) } catch (_: Exception) { null } ?: return null
        val wakeDate = try { timeFormat.parse(wakeTime.trim()) } catch (_: Exception) { null } ?: return null

        val wakeCal = Calendar.getInstance().apply {
            time = parsedDate
            val wCal = Calendar.getInstance().apply { time = wakeDate }
            set(Calendar.HOUR_OF_DAY, wCal.get(Calendar.HOUR_OF_DAY))
            set(Calendar.MINUTE, wCal.get(Calendar.MINUTE))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val bedCal = Calendar.getInstance().apply {
            time = parsedDate
            val bCal = Calendar.getInstance().apply { time = bedDate }
            set(Calendar.HOUR_OF_DAY, bCal.get(Calendar.HOUR_OF_DAY))
            set(Calendar.MINUTE, bCal.get(Calendar.MINUTE))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis >= wakeCal.timeInMillis) {
                add(Calendar.DAY_OF_YEAR, -1)
            }
        }

        val durationMinutes = ((wakeCal.timeInMillis - bedCal.timeInMillis) / (1000 * 60)).coerceAtLeast(0L)

        val existingSessions = dao.getSessionsForDateOnce(dateKey)
        val existingNightSleep = existingSessions.find { it.activityType == "SLEEP" && it.subType == "NIGHT_SLEEP" }

        return if (existingNightSleep != null) {
            val updated = existingNightSleep.copy(
                startTimeMillis = bedCal.timeInMillis,
                endTimeMillis = wakeCal.timeInMillis,
                durationMinutes = durationMinutes
            )
            dao.updateSession(updated)
            firestoreSync?.syncSessionToCloud(updated)
            updated.id
        } else {
            val session = ActivitySession(
                dateKey = dateKey,
                activityType = "SLEEP",
                subType = "NIGHT_SLEEP",
                startTimeMillis = bedCal.timeInMillis,
                endTimeMillis = wakeCal.timeInMillis,
                durationMinutes = durationMinutes
            )
            val id = dao.insertSession(session)
            val inserted = session.copy(id = id)
            firestoreSync?.syncSessionToCloud(inserted)
            id
        }
    }

    suspend fun recordWakeUpWithoutTimer(dateKey: String): Pair<String, Boolean> {
        val now = System.currentTimeMillis()
        val wakeTimeStr = timeFormat.format(Date(now))

        val updatedSummary = summaryMutex.withLock {
            val existing = dao.getDailySummaryOnce(dateKey) ?: DailySummary(dateKey = dateKey)
            existing.copy(
                wakeUpTime = wakeTimeStr,
                updatedAtMillis = now,
                sleepTimesUpdatedAtMillis = now
            ).also { dao.upsertDailySummary(it) }
        }
        firestoreSync?.syncSummaryToCloud(updatedSummary, fields = setOf(SummaryField.SLEEP_TIMES))

        val isBedMissing = updatedSummary.bedTimePreviousNight.isNullOrBlank()
        if (!isBedMissing) {
            syncNightSleepSessionFromTimes(dateKey, updatedSummary.bedTimePreviousNight!!, wakeTimeStr)
        }
        return Pair(wakeTimeStr, isBedMissing)
    }

    suspend fun recordManualBedtime(dateKey: String, bedTime: String): Boolean {
        val now = System.currentTimeMillis()
        val updatedSummary = summaryMutex.withLock {
            val existing = dao.getDailySummaryOnce(dateKey) ?: DailySummary(dateKey = dateKey)
            existing.copy(
                bedTimePreviousNight = bedTime,
                updatedAtMillis = now,
                sleepTimesUpdatedAtMillis = now
            ).also { dao.upsertDailySummary(it) }
        }
        firestoreSync?.syncSummaryToCloud(updatedSummary, fields = setOf(SummaryField.SLEEP_TIMES))

        val isWakeMissing = updatedSummary.wakeUpTime.isNullOrBlank()
        if (!isWakeMissing) {
            syncNightSleepSessionFromTimes(dateKey, bedTime, updatedSummary.wakeUpTime!!)
        }
        return isWakeMissing
    }

    suspend fun recordRetroactiveSleep(
        dateKey: String,
        bedTime: String,
        wakeTime: String,
        durationMinutes: Long,
        startMillis: Long,
        endMillis: Long
    ): Long {
        val session = ActivitySession(
            dateKey = dateKey,
            activityType = "SLEEP",
            subType = "NIGHT_SLEEP",
            startTimeMillis = startMillis,
            endTimeMillis = endMillis,
            durationMinutes = durationMinutes
        )
        val id = dao.insertSession(session)
        val inserted = session.copy(id = id)
        firestoreSync?.syncSessionToCloud(inserted)

        val now = System.currentTimeMillis()
        val updatedSummary = summaryMutex.withLock {
            val existing = dao.getDailySummaryOnce(dateKey) ?: DailySummary(dateKey = dateKey)
            existing.copy(
                bedTimePreviousNight = bedTime,
                wakeUpTime = wakeTime,
                updatedAtMillis = now,
                sleepTimesUpdatedAtMillis = now
            ).also { dao.upsertDailySummary(it) }
        }
        firestoreSync?.syncSummaryToCloud(updatedSummary, fields = setOf(SummaryField.SLEEP_TIMES))
        return id
    }

    suspend fun recordRetroactiveNap(
        dateKey: String,
        startMillis: Long,
        endMillis: Long,
        durationMinutes: Long,
        note: String = ""
    ): Long {
        val session = ActivitySession(
            dateKey = dateKey,
            activityType = "SLEEP",
            subType = "DAY_NAP",
            startTimeMillis = startMillis,
            endTimeMillis = endMillis,
            durationMinutes = durationMinutes,
            note = note
        )
        val id = dao.insertSession(session)
        val inserted = session.copy(id = id)
        firestoreSync?.syncSessionToCloud(inserted)
        return id
    }

    suspend fun updateSleepSessionTimes(
        sessionId: Long,
        startTimeMillis: Long,
        endTimeMillis: Long?
    ) {
        val session = dao.getSessionById(sessionId) ?: return
        val normalizedEnd = if (endTimeMillis != null && endTimeMillis >= startTimeMillis) endTimeMillis else endTimeMillis?.let { startTimeMillis }
        val durationMins = if (normalizedEnd != null) {
            ((normalizedEnd - startTimeMillis).coerceAtLeast(0L)) / (1000 * 60)
        } else {
            0L
        }

        val updated = session.copy(
            startTimeMillis = startTimeMillis,
            endTimeMillis = normalizedEnd,
            durationMinutes = durationMins
        )
        dao.updateSession(updated)
        firestoreSync?.syncSessionToCloud(updated)

        if (session.activityType == "SLEEP" && session.subType == "NIGHT_SLEEP") {
            val now = System.currentTimeMillis()
            val updatedSummary = summaryMutex.withLock {
                val existing = dao.getDailySummaryOnce(session.dateKey) ?: DailySummary(dateKey = session.dateKey)
                existing.copy(
                    bedTimePreviousNight = timeFormat.format(Date(startTimeMillis)),
                    wakeUpTime = normalizedEnd?.let { timeFormat.format(Date(it)) },
                    updatedAtMillis = now,
                    sleepTimesUpdatedAtMillis = now
                ).also { dao.upsertDailySummary(it) }
            }
            firestoreSync?.syncSummaryToCloud(
                updatedSummary,
                syncNullSleepTimes = normalizedEnd == null,
                fields = setOf(SummaryField.SLEEP_TIMES)
            )
        }
    }

    suspend fun updateReadingSessionTimes(
        sessionId: Long,
        startTimeMillis: Long,
        endTimeMillis: Long?
    ) {
        val session = dao.getSessionById(sessionId) ?: return
        val normalizedEnd = if (endTimeMillis != null) {
            maxOf(startTimeMillis, endTimeMillis)
        } else {
            null
        }
        val durationMins = if (normalizedEnd != null) {
            ((normalizedEnd - startTimeMillis).coerceAtLeast(0L)) / (1000L * 60L)
        } else {
            0L
        }

        val updated = session.copy(
            startTimeMillis = startTimeMillis,
            endTimeMillis = normalizedEnd,
            durationMinutes = durationMins
        )
        dao.updateSession(updated)
        firestoreSync?.syncSessionToCloud(updated)
    }

    suspend fun deleteSession(sessionId: Long) {
        val session = dao.getSessionById(sessionId)
        dao.deleteSessionById(sessionId)
        firestoreSync?.deleteSessionFromCloud(sessionId)

        if (session != null && session.activityType == "SLEEP" && session.subType == "NIGHT_SLEEP") {
            val remainingNightSleep = dao.getSessionsForDateOnce(session.dateKey)
                .firstOrNull { it.activityType == "SLEEP" && it.subType == "NIGHT_SLEEP" }
            val now = System.currentTimeMillis()
            val updatedSummary = summaryMutex.withLock {
                val existing = dao.getDailySummaryOnce(session.dateKey)
                if (existing != null) {
                    val updated = if (remainingNightSleep != null) {
                        existing.copy(
                            bedTimePreviousNight = timeFormat.format(Date(remainingNightSleep.startTimeMillis)),
                            wakeUpTime = remainingNightSleep.endTimeMillis?.let { timeFormat.format(Date(it)) },
                            updatedAtMillis = now,
                            sleepTimesUpdatedAtMillis = now
                        )
                    } else {
                        existing.copy(
                            bedTimePreviousNight = null,
                            wakeUpTime = null,
                            updatedAtMillis = now,
                            sleepTimesUpdatedAtMillis = now
                        )
                    }
                    dao.upsertDailySummary(updated)
                    updated
                } else {
                    null
                }
            }
            if (updatedSummary != null) {
                firestoreSync?.syncSummaryToCloud(
                    updatedSummary,
                    syncNullSleepTimes = remainingNightSleep == null,
                    fields = setOf(SummaryField.SLEEP_TIMES)
                )
            }
        }
    }

    companion object {
        fun resolveEditedSleepTimestamps(
            dateKey: String,
            isNightSleep: Boolean,
            isRunning: Boolean,
            originalStartMillis: Long,
            startHour: Int,
            startMinute: Int,
            endHour: Int,
            endMinute: Int
        ): Pair<Long, Long?> {
            val df = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val baseDate = try { df.parse(dateKey) ?: Date(originalStartMillis) } catch (_: Exception) { Date(originalStartMillis) }

            if (isRunning) {
                val startCal = Calendar.getInstance().apply {
                    if (isNightSleep) {
                        time = baseDate
                        if (startHour >= 16) add(Calendar.DAY_OF_YEAR, -1)
                    } else {
                        timeInMillis = originalStartMillis
                    }
                    set(Calendar.HOUR_OF_DAY, startHour)
                    set(Calendar.MINUTE, startMinute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                return Pair(startCal.timeInMillis, null)
            }

            val endCal = Calendar.getInstance().apply {
                time = baseDate
                set(Calendar.HOUR_OF_DAY, endHour)
                set(Calendar.MINUTE, endMinute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            val startCal = Calendar.getInstance().apply {
                time = baseDate
                set(Calendar.HOUR_OF_DAY, startHour)
                set(Calendar.MINUTE, startMinute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (isNightSleep && timeInMillis >= endCal.timeInMillis) {
                    add(Calendar.DAY_OF_YEAR, -1)
                }
            }

            return Pair(startCal.timeInMillis, endCal.timeInMillis)
        }

        fun resolveEditedReadingTimestamps(
            dateKey: String,
            isRunning: Boolean,
            originalStartMillis: Long,
            startHour: Int,
            startMinute: Int,
            endHour: Int,
            endMinute: Int
        ): Pair<Long, Long?> {
            val df = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val baseDate = try { df.parse(dateKey) ?: Date(originalStartMillis) } catch (_: Exception) { Date(originalStartMillis) }

            val startCal = Calendar.getInstance().apply {
                time = baseDate
                set(Calendar.HOUR_OF_DAY, startHour)
                set(Calendar.MINUTE, startMinute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            if (isRunning) {
                return Pair(startCal.timeInMillis, null)
            }

            val endCal = Calendar.getInstance().apply {
                time = baseDate
                set(Calendar.HOUR_OF_DAY, endHour)
                set(Calendar.MINUTE, endMinute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            return Pair(startCal.timeInMillis, endCal.timeInMillis)
        }
    }

    suspend fun getLatestPreviousNotes(beforeDateKey: String): Pair<String, String>? {
        val prevSummary = dao.getLatestPreviousSummaryWithNotes(beforeDateKey)
        return if (prevSummary != null && prevSummary.notes.isNotBlank()) {
            Pair(prevSummary.dateKey, prevSummary.notes)
        } else {
            null
        }
    }

    suspend fun updateDailyNotes(dateKey: String, notes: String) {
        val now = System.currentTimeMillis()
        val updatedSummary = summaryMutex.withLock {
            val existing = dao.getDailySummaryOnce(dateKey) ?: DailySummary(dateKey = dateKey)
            existing.copy(
                notes = notes,
                updatedAtMillis = now,
                notesUpdatedAtMillis = now
            ).also { dao.upsertDailySummary(it) }
        }
        firestoreSync?.syncSummaryToCloud(updatedSummary, fields = setOf(SummaryField.NOTES))
    }

    fun observeAllSummariesWithNotes(): Flow<List<DailySummary>> =
        dao.getAllSummariesWithNotes()

    // Book Library Operations
    fun observeAllBooks(): Flow<List<BookEntity>> =
        bookDao.getAllBooks()

    fun observeBooksByStatus(status: BookStatus): Flow<List<BookEntity>> =
        bookDao.getBooksByStatus(status)

    suspend fun seedDefaultBooksIfEmpty() {
        val count = bookDao.getBooksCount()
        if (count == 0) {
            val defaultBooks = listOf(
                BookEntity(title = "Bhagavad Gita As It Is", status = BookStatus.NOT_READ),
                BookEntity(title = "Srimad Bhagavatam - Canto 1", status = BookStatus.NOT_READ),
                BookEntity(title = "The Science of Self-Realization", status = BookStatus.NOT_READ),
                BookEntity(title = "Nectar of Devotion", status = BookStatus.NOT_READ)
            )
            for (b in defaultBooks) {
                bookDao.insertBook(b)
            }
        }
    }

    suspend fun addBook(title: String): Long {
        if (title.isBlank()) return -1L
        val book = BookEntity(
            title = title.trim(),
            status = BookStatus.NOT_READ,
            completionCount = 0
        )
        val id = bookDao.insertBook(book)
        val inserted = book.copy(id = id)
        firestoreSync?.syncBookToCloud(inserted)
        return id
    }

    suspend fun updateBookTitle(id: Long, newTitle: String) {
        if (newTitle.isNotBlank()) {
            bookDao.updateBookTitle(id, newTitle.trim())
            bookDao.getBookById(id)?.let { firestoreSync?.syncBookToCloud(it) }
        }
    }

    suspend fun updateBookStatus(id: Long, status: BookStatus) {
        bookDao.updateBookStatus(id, status, System.currentTimeMillis())
        bookDao.getBookById(id)?.let { firestoreSync?.syncBookToCloud(it) }
    }

    suspend fun markBookAsReading(id: Long) {
        bookDao.updateBookStatus(id, BookStatus.READING, System.currentTimeMillis())
        bookDao.getBookById(id)?.let { firestoreSync?.syncBookToCloud(it) }
    }

    suspend fun markBookAsCompleted(id: Long) {
        // Increments completionCount by 1 and marks status as COMPLETED
        bookDao.markBookCompleted(id, BookStatus.COMPLETED, System.currentTimeMillis())
        bookDao.getBookById(id)?.let { firestoreSync?.syncBookToCloud(it) }
    }

    suspend fun rereadBook(id: Long) {
        // Moves back to READING while preserving completionCount
        bookDao.updateBookStatus(id, BookStatus.READING, System.currentTimeMillis())
        bookDao.getBookById(id)?.let { firestoreSync?.syncBookToCloud(it) }
    }

    suspend fun incrementBookCompletion(id: Long) {
        bookDao.incrementCompletionCount(id, System.currentTimeMillis())
        bookDao.getBookById(id)?.let { firestoreSync?.syncBookToCloud(it) }
    }

    suspend fun getBookById(id: Long): BookEntity? = bookDao.getBookById(id)

    suspend fun deleteBook(id: Long) {
        bookDao.deleteBookById(id)
        firestoreSync?.deleteBookFromCloud(id)
    }
}
