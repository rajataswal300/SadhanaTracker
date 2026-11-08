package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.auth.AuthManager
import com.example.data.firestore.SyncStatus
import com.example.data.model.ActivitySession
import com.example.data.model.BookEntity
import com.example.data.model.BookStatus
import com.example.data.model.ChecklistEntry
import com.example.data.model.ChecklistItem
import com.example.data.model.DailyChecklistCompletion
import com.example.data.model.DailySummary
import com.example.data.model.SectionType
import com.example.data.prefs.LayoutPreferences
import com.example.data.repository.TrackerRepository
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class PeriodFilter(val label: String) {
    THIS_WEEK("This Week"),
    THIS_MONTH("This Month"),
    ALL_TIME("All-Time")
}

data class DayReportItem(
    val dateKey: String,
    val displayLabel: String,
    val sleepMinutes: Long,
    val readingMinutes: Long,
    val lectureWatched: Boolean,
    val strongMayaAttack: Boolean = false
)

data class ConsolidatedReport(
    val period: PeriodFilter,
    val averageSleepMinutes: Double,
    val totalSleepMinutes: Long,
    val averageReadingMinutes: Double,
    val totalReadingMinutes: Long,
    val lectureWatchedDays: Int,
    val mayaAttackDays: Int = 0,
    val totalDays: Int,
    val consistencyPercentage: Int,
    val dailyItems: List<DayReportItem>
)

class DailyTrackerViewModel(
    private val repository: TrackerRepository,
    private val layoutPreferences: LayoutPreferences? = null,
    private val authManager: AuthManager? = null
) : ViewModel() {

    val currentUser: StateFlow<FirebaseUser?> = authManager?.currentUser
        ?: MutableStateFlow(null)

    val syncStatus: StateFlow<SyncStatus> = repository.firestoreSync?.syncStatus
        ?: MutableStateFlow(SyncStatus.IDLE)

    val lastSyncTimeMillis: StateFlow<Long?> = repository.firestoreSync?.lastSyncTimeMillis
        ?: MutableStateFlow(null)

    fun signInWithGoogle(activityContext: Context, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            if (authManager == null) {
                onResult(false, "Authentication manager not initialized")
                return@launch
            }
            val result = authManager.signInWithGoogle(activityContext)
            result.fold(
                onSuccess = { user ->
                    onResult(true, null)
                },
                onFailure = { error ->
                    onResult(false, error.message ?: "Sign-in failed")
                }
            )
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authManager?.signOut()
        }
    }

    fun triggerManualSync() {
        viewModelScope.launch {
            val user = currentUser.value ?: return@launch
            repository.firestoreSync?.manualSyncNow(user.uid)
        }
    }

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val displayDateFormat = SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault())
    private val dayOfWeekFormat = SimpleDateFormat("EEE", Locale.getDefault())

    private val _sectionOrder = MutableStateFlow(
        layoutPreferences?.getSectionOrder() ?: SectionType.DEFAULT_ORDER
    )
    val sectionOrder: StateFlow<List<SectionType>> = _sectionOrder.asStateFlow()

    fun moveSection(fromIndex: Int, toIndex: Int) {
        val current = _sectionOrder.value.toMutableList()
        if (fromIndex in current.indices && toIndex in current.indices && fromIndex != toIndex) {
            val item = current.removeAt(fromIndex)
            current.add(toIndex, item)
            _sectionOrder.value = current
            layoutPreferences?.saveSectionOrder(current)
        }
    }

    fun setSectionOrder(newOrder: List<SectionType>) {
        _sectionOrder.value = newOrder
        layoutPreferences?.saveSectionOrder(newOrder)
    }

    fun resetSectionOrder() {
        val defaultList = layoutPreferences?.resetToDefault() ?: SectionType.DEFAULT_ORDER
        _sectionOrder.value = defaultList
    }

    private var lastKnownTodayDate: String = dateFormat.format(Date())
    private var isUserExplicitlyViewingPastDate: Boolean = false

    private val _selectedDateKey = MutableStateFlow(dateFormat.format(Date()))
    val selectedDateKey: StateFlow<String> = _selectedDateKey.asStateFlow()

    private val _selectedPeriod = MutableStateFlow(PeriodFilter.THIS_WEEK)
    val selectedPeriod: StateFlow<PeriodFilter> = _selectedPeriod.asStateFlow()

    private val _currentTickerTimeMillis = MutableStateFlow(System.currentTimeMillis())
    val currentTickerTimeMillis: StateFlow<Long> = _currentTickerTimeMillis.asStateFlow()

    // Book Library Streams
    val allBooks: StateFlow<List<BookEntity>> = repository.observeAllBooks()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val currentlyReadingBooks: StateFlow<List<BookEntity>> = allBooks
        .map { books -> books.filter { it.status == BookStatus.READING } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedBookForSession = MutableStateFlow<BookEntity?>(null)
    val selectedBookForSession: StateFlow<BookEntity?> = _selectedBookForSession.asStateFlow()

    fun selectBookForSession(book: BookEntity?) {
        _selectedBookForSession.value = book
        layoutPreferences?.saveSelectedBookId(book?.id)
        repository.firestoreSync?.syncSelectedTimerBook(book?.id, book?.title)
        if (book != null && book.status == BookStatus.NOT_READ) {
            viewModelScope.launch {
                repository.markBookAsReading(book.id)
            }
        }
    }

    suspend fun restoreSelectedBook(): BookEntity? {
        val savedId = layoutPreferences?.getSelectedBookId()
        if (savedId != null && savedId > 0) {
            val direct = repository.getBookById(savedId)
            if (direct != null) {
                _selectedBookForSession.value = direct
                return direct
            }
        }
        return null
    }

    val activeSessions: StateFlow<List<ActivitySession>> = repository.observeActiveSessions()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val currentDaySessions: StateFlow<List<ActivitySession>> = _selectedDateKey
        .flatMapLatest { dateKey -> repository.observeSessionsForDate(dateKey) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentDaySummary: StateFlow<DailySummary?> = _selectedDateKey
        .flatMapLatest { dateKey -> repository.observeDailySummary(dateKey) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val allSessions: StateFlow<List<ActivitySession>> = repository.observeAllSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSummaries: StateFlow<List<DailySummary>> = repository.observeAllSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSummariesWithNotes: StateFlow<List<DailySummary>> = repository.observeAllSummariesWithNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val latestPreviousNotesCandidate: StateFlow<Pair<String, String>?> = _selectedDateKey
        .flatMapLatest { dateKey ->
            flow {
                emit(repository.getLatestPreviousNotes(dateKey))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Checklist streams
    val allChecklistItems: StateFlow<List<ChecklistItem>> = repository.observeChecklistItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentDayChecklistCompletions: StateFlow<List<DailyChecklistCompletion>> = _selectedDateKey
        .flatMapLatest { dateKey -> repository.observeChecklistCompletionsForDate(dateKey) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allChecklistCompletions: StateFlow<List<DailyChecklistCompletion>> = repository.observeAllChecklistCompletions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Combines master checklist items with completions for the currently selected dateKey.
    // Unchecked items are automatically cleared for each new day!
    val currentDayChecklistEntries: StateFlow<List<ChecklistEntry>> = combine(
        allChecklistItems,
        currentDayChecklistCompletions
    ) { items, completions ->
        val completedMap = completions.associate { it.itemId to it.isCompleted }
        items.map { item ->
            ChecklistEntry(
                item = item,
                isCompleted = completedMap[item.id] == true
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Consolidated report calculation derived from all records & selected period
    val consolidatedReport: StateFlow<ConsolidatedReport> = combine(
        _selectedPeriod,
        allSessions,
        allSummaries
    ) { period, sessions, summaries ->
        computeConsolidatedReport(period, sessions, summaries)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ConsolidatedReport(PeriodFilter.THIS_WEEK, 0.0, 0, 0.0, 0, 0, 0, 0, 0, emptyList())
    )

    init {
        // Seed initial checklist items (Chanting) if database is empty
        viewModelScope.launch {
            repository.seedDefaultChecklistItemsIfEmpty()
        }

        // Seed initial canonical books if library is empty
        viewModelScope.launch {
            repository.seedDefaultBooksIfEmpty()
        }

        // Ticker coroutine updating current time every second for live timer display and midnight rollover
        viewModelScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                _currentTickerTimeMillis.value = now
                val currentToday = dateFormat.format(Date(now))
                
                // Only trigger rollover if a real calendar day change (midnight) occurred
                if (currentToday != lastKnownTodayDate) {
                    val wasViewingPreviousToday = (_selectedDateKey.value == lastKnownTodayDate)
                    lastKnownTodayDate = currentToday
                    if (wasViewingPreviousToday && !isUserExplicitlyViewingPastDate) {
                        _selectedDateKey.value = currentToday
                        checkAndApplyCarryForwardIfEmpty(currentToday)
                    }
                }
                delay(1000L)
            }
        }

        // Auto carry-forward notes from previous day if Today's note is empty
        viewModelScope.launch {
            delay(400L)
            checkAndApplyCarryForwardIfEmpty()
        }

        // Real-time Firestore cloud sync when logged in
        viewModelScope.launch {
            currentUser.collect { user ->
                if (user != null) {
                    repository.firestoreSync?.startSync(user.uid, viewModelScope)
                } else {
                    repository.firestoreSync?.stopSync()
                }
            }
        }

        // Restore and maintain persisted book selection for reading timer tag
        viewModelScope.launch {
            restoreSelectedBook()
            repository.observeAllBooks().collect { books ->
                val currentSavedId = layoutPreferences?.getSelectedBookId()
                val currentSelected = _selectedBookForSession.value
                val targetId = currentSelected?.id ?: currentSavedId
                if (targetId != null && books.isNotEmpty()) {
                    val matched = books.find { it.id == targetId }
                    if (matched != null) {
                        _selectedBookForSession.value = matched
                    } else if (currentSelected != null) {
                        _selectedBookForSession.value = null
                        layoutPreferences?.saveSelectedBookId(null)
                    }
                }
            }
        }

        // Real-time multi-device sync for selected reading timer book
        viewModelScope.launch {
            repository.firestoreSync?.cloudSelectedTimerBook?.collect { pair ->
                if (pair != null) {
                    val (cloudId, cloudTitle) = pair
                    if (cloudTitle != null || cloudId != null) {
                        val currentBooks = allBooks.value
                        val matched = currentBooks.find { (cloudId != null && it.id == cloudId) || (cloudTitle != null && it.title.equals(cloudTitle, ignoreCase = true)) }
                        if (matched != null) {
                            if (_selectedBookForSession.value?.id != matched.id) {
                                _selectedBookForSession.value = matched
                                layoutPreferences?.saveSelectedBookId(matched.id)
                            }
                        } else {
                            val dbMatch = if (cloudId != null) repository.getBookById(cloudId) else null
                            if (dbMatch != null) {
                                _selectedBookForSession.value = dbMatch
                                layoutPreferences?.saveSelectedBookId(dbMatch.id)
                            }
                        }
                    } else if (_selectedBookForSession.value != null) {
                        _selectedBookForSession.value = null
                        layoutPreferences?.saveSelectedBookId(null)
                    }
                }
            }
        }
    }

    fun setSelectedDate(dateKey: String) {
        val todayStr = dateFormat.format(Date())
        lastKnownTodayDate = todayStr
        isUserExplicitlyViewingPastDate = (dateKey < todayStr)
        _selectedDateKey.value = dateKey
    }

    fun setPeriod(period: PeriodFilter) {
        _selectedPeriod.value = period
    }

    fun navigateDate(daysDelta: Int) {
        val todayStr = dateFormat.format(Date())
        lastKnownTodayDate = todayStr
        if (daysDelta > 0 && _selectedDateKey.value >= todayStr) {
            _selectedDateKey.value = todayStr
            isUserExplicitlyViewingPastDate = false
            return
        }
        try {
            val date = dateFormat.parse(_selectedDateKey.value) ?: Date()
            val cal = Calendar.getInstance().apply {
                time = date
                add(Calendar.DAY_OF_YEAR, daysDelta)
            }
            val newDateStr = dateFormat.format(cal.time)
            if (daysDelta > 0 && newDateStr >= todayStr) {
                _selectedDateKey.value = todayStr
                isUserExplicitlyViewingPastDate = false
            } else {
                _selectedDateKey.value = newDateStr
                isUserExplicitlyViewingPastDate = (newDateStr < todayStr)
            }
        } catch (_: Exception) {
            _selectedDateKey.value = todayStr
            isUserExplicitlyViewingPastDate = false
        }
    }

    fun jumpToToday() {
        val today = dateFormat.format(Date())
        lastKnownTodayDate = today
        _selectedDateKey.value = today
        isUserExplicitlyViewingPastDate = false
    }

    fun checkAndRefreshDateOnResume() {
        val currentToday = dateFormat.format(Date())
        val hasActiveSleep = try {
            kotlinx.coroutines.runBlocking {
                repository.observeActiveSessions().first().any { it.activityType == "SLEEP" }
            }
        } catch (_: Exception) {
            activeSessions.value.any { it.activityType == "SLEEP" }
        }

        if (currentToday != lastKnownTodayDate || hasActiveSleep) {
            val wasViewingPreviousToday = (_selectedDateKey.value == lastKnownTodayDate)
            lastKnownTodayDate = currentToday
            if ((wasViewingPreviousToday && !isUserExplicitlyViewingPastDate) || hasActiveSleep) {
                _selectedDateKey.value = currentToday
                isUserExplicitlyViewingPastDate = false
                checkAndApplyCarryForwardIfEmpty(currentToday)
            }
        }
    }

    fun isToday(dateKey: String = _selectedDateKey.value): Boolean {
        return dateKey == dateFormat.format(Date())
    }

    fun formatDisplayDate(dateKey: String = _selectedDateKey.value): String {
        return try {
            val date = dateFormat.parse(dateKey) ?: return dateKey
            displayDateFormat.format(date)
        } catch (_: Exception) {
            dateKey
        }
    }

    fun startSleepSession(isNightSleep: Boolean) {
        viewModelScope.launch {
            val subType = if (isNightSleep) "NIGHT_SLEEP" else "NAP"
            repository.startSession("SLEEP", subType, _selectedDateKey.value)
        }
    }

    fun recordRetroactiveSleep(
        dateKey: String,
        bedTime: String,
        wakeTime: String,
        durationMinutes: Long,
        startMillis: Long,
        endMillis: Long
    ) {
        viewModelScope.launch {
            repository.recordRetroactiveSleep(
                dateKey = dateKey,
                bedTime = bedTime,
                wakeTime = wakeTime,
                durationMinutes = durationMinutes,
                startMillis = startMillis,
                endMillis = endMillis
            )
        }
    }

    fun startReadingSession(book: BookEntity? = _selectedBookForSession.value) {
        viewModelScope.launch {
            repository.startSession(
                activityType = "READING",
                subType = "READING",
                dateKey = _selectedDateKey.value,
                bookId = book?.id,
                bookTitle = book?.title
            )
        }
    }

    // Book Management Actions
    fun addBook(title: String) {
        viewModelScope.launch {
            repository.addBook(title)
        }
    }

    fun addBookAndTagSession(sessionId: Long, title: String) {
        viewModelScope.launch {
            val bookId = repository.addBook(title)
            if (bookId > 0) {
                repository.updateSessionBook(sessionId, bookId, title.trim())
            }
        }
    }

    fun updateBookTitle(id: Long, newTitle: String) {
        viewModelScope.launch {
            repository.updateBookTitle(id, newTitle)
        }
    }

    fun markBookAsReading(id: Long) {
        viewModelScope.launch {
            repository.markBookAsReading(id)
        }
    }

    fun markBookAsCompleted(id: Long) {
        viewModelScope.launch {
            repository.markBookAsCompleted(id)
            if (_selectedBookForSession.value?.id == id) {
                _selectedBookForSession.value = null
                layoutPreferences?.saveSelectedBookId(null)
            }
        }
    }

    fun rereadBook(id: Long) {
        viewModelScope.launch {
            repository.rereadBook(id)
        }
    }

    fun incrementBookCompletion(id: Long) {
        viewModelScope.launch {
            repository.incrementBookCompletion(id)
        }
    }

    fun deleteBook(id: Long) {
        viewModelScope.launch {
            repository.deleteBook(id)
            if (_selectedBookForSession.value?.id == id) {
                _selectedBookForSession.value = null
                layoutPreferences?.saveSelectedBookId(null)
            }
        }
    }

    fun updateSessionBook(sessionId: Long, book: BookEntity?) {
        viewModelScope.launch {
            repository.updateSessionBook(
                sessionId = sessionId,
                bookId = book?.id,
                bookTitle = book?.title
            )
        }
    }

    fun stopSession(sessionId: Long) {
        viewModelScope.launch {
            repository.stopSession(sessionId)
            val todayStr = dateFormat.format(Date())
            if (_selectedDateKey.value < todayStr) {
                _selectedDateKey.value = todayStr
                isUserExplicitlyViewingPastDate = false
                checkAndApplyCarryForwardIfEmpty(todayStr)
            }
        }
    }

    fun toggleLectureWatched(watched: Boolean) {
        viewModelScope.launch {
            repository.setLectureWatched(_selectedDateKey.value, watched)
        }
    }

    fun toggleMayaAttack(attacked: Boolean) {
        viewModelScope.launch {
            repository.setMayaAttack(_selectedDateKey.value, attacked)
        }
    }

    fun updateBedAndWakeTimes(bedTime: String?, wakeTime: String?) {
        viewModelScope.launch {
            repository.updateTimes(_selectedDateKey.value, bedTime, wakeTime)
        }
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
        }
    }

    fun updateDailyNotes(notes: String, dateKey: String = _selectedDateKey.value) {
        viewModelScope.launch {
            repository.updateDailyNotes(dateKey, notes)
        }
    }

    fun checkAndApplyCarryForwardIfEmpty(targetDateKey: String = dateFormat.format(Date())) {
        viewModelScope.launch {
            val candidate = repository.getLatestPreviousNotes(targetDateKey)
            if (candidate != null && candidate.second.isNotBlank()) {
                val current = repository.observeDailySummary(targetDateKey).first()
                if (current == null || current.notes.isBlank()) {
                    repository.updateDailyNotes(targetDateKey, candidate.second)
                }
            }
        }
    }

    fun applyCarryForwardManually() {
        val candidate = latestPreviousNotesCandidate.value ?: return
        updateDailyNotes(candidate.second)
    }

    // Checklist Operations
    fun addChecklistItem(title: String) {
        viewModelScope.launch {
            repository.addChecklistItem(title)
        }
    }

    fun deleteChecklistItem(itemId: Long) {
        viewModelScope.launch {
            repository.deleteChecklistItem(itemId)
        }
    }

    fun updateChecklistItemTitle(itemId: Long, newTitle: String) {
        viewModelScope.launch {
            repository.updateChecklistItemTitle(itemId, newTitle)
        }
    }

    fun toggleChecklistItem(itemId: Long, isCompleted: Boolean) {
        viewModelScope.launch {
            repository.setChecklistCompletion(_selectedDateKey.value, itemId, isCompleted)
        }
    }

    private fun computeConsolidatedReport(
        period: PeriodFilter,
        sessions: List<ActivitySession>,
        summaries: List<DailySummary>
    ): ConsolidatedReport {
        val today = Calendar.getInstance()
        val startDateCal = Calendar.getInstance()

        when (period) {
            PeriodFilter.THIS_WEEK -> {
                startDateCal.add(Calendar.DAY_OF_YEAR, -6) // Last 7 days including today
            }
            PeriodFilter.THIS_MONTH -> {
                startDateCal.set(Calendar.DAY_OF_MONTH, 1) // First day of current month
            }
            PeriodFilter.ALL_TIME -> {
                val allDates = (sessions.map { it.dateKey } + summaries.map { it.dateKey }).sorted()
                if (allDates.isNotEmpty()) {
                    try {
                        val earliest = dateFormat.parse(allDates.first())
                        if (earliest != null) startDateCal.time = earliest
                    } catch (_: Exception) {}
                } else {
                    startDateCal.add(Calendar.DAY_OF_YEAR, -29)
                }
            }
        }

        val dateList = mutableListOf<String>()
        val iterateCal = startDateCal.clone() as Calendar
        while (!iterateCal.after(today)) {
            dateList.add(dateFormat.format(iterateCal.time))
            iterateCal.add(Calendar.DAY_OF_YEAR, 1)
        }

        val summariesByDate = summaries.associateBy { it.dateKey }
        val sessionsByDate = sessions.groupBy { it.dateKey }

        val dailyItems = dateList.map { dateStr ->
            val daySessions = sessionsByDate[dateStr] ?: emptyList()
            val sleepMins = daySessions.filter { it.activityType == "SLEEP" }
                .sumOf { it.durationMinutes }
            val readMins = daySessions.filter { it.activityType == "READING" }
                .sumOf { it.durationMinutes }
            val lecture = summariesByDate[dateStr]?.prabhupadaLectureWatched ?: false
            val maya = summariesByDate[dateStr]?.strongMayaAttack ?: false

            val shortLabel = try {
                val d = dateFormat.parse(dateStr)
                if (d != null) dayOfWeekFormat.format(d) else dateStr
            } catch (_: Exception) {
                dateStr
            }

            DayReportItem(
                dateKey = dateStr,
                displayLabel = shortLabel,
                sleepMinutes = sleepMins,
                readingMinutes = readMins,
                lectureWatched = lecture,
                strongMayaAttack = maya
            )
        }

        val totalSleepMins = dailyItems.sumOf { it.sleepMinutes }
        val totalReadMins = dailyItems.sumOf { it.readingMinutes }
        val daysCount = dailyItems.size.coerceAtLeast(1)
        val lectureDays = dailyItems.count { it.lectureWatched }
        val mayaDays = dailyItems.count { it.strongMayaAttack }

        val avgSleep = totalSleepMins.toDouble() / daysCount
        val avgRead = totalReadMins.toDouble() / daysCount
        val consistency = ((lectureDays.toDouble() / daysCount) * 100).toInt()

        return ConsolidatedReport(
            period = period,
            averageSleepMinutes = avgSleep,
            totalSleepMinutes = totalSleepMins,
            averageReadingMinutes = avgRead,
            totalReadingMinutes = totalReadMins,
            lectureWatchedDays = lectureDays,
            mayaAttackDays = mayaDays,
            totalDays = daysCount,
            consistencyPercentage = consistency,
            dailyItems = dailyItems
        )
    }

    fun generateDailyReportText(
        dateKey: String = _selectedDateKey.value,
        userName: String = "Friend"
    ): String {
        val sessions = currentDaySessions.value
        val summary = currentDaySummary.value
        val checklist = currentDayChecklistEntries.value

        val sleepSessions = sessions.filter { it.activityType == "SLEEP" }
        val readingSessions = sessions.filter { it.activityType == "READING" }

        val totalSleepMins = sleepSessions.sumOf { it.durationMinutes }
        val totalReadMins = readingSessions.sumOf { it.durationMinutes }

        val sleepHours = totalSleepMins / 60
        val sleepRemainMins = totalSleepMins % 60

        val readHours = totalReadMins / 60
        val readRemainMins = totalReadMins % 60

        val lectureStatus = if (summary?.prabhupadaLectureWatched == true) "✅ Completed" else "❌ Not yet"
        val mayaStatus = if (summary?.strongMayaAttack == true) "⚠️ Yes (Faced strong attack)" else "🛡️ No"
        val wake = summary?.wakeUpTime ?: "Logged via sessions"
        val bed = summary?.bedTimePreviousNight ?: "Logged via sessions"

        val formattedDate = formatDisplayDate(dateKey)

        return buildString {
            appendLine("🌅 Daily Sadhana & Activity Log")
            appendLine("📅 $formattedDate")
            appendLine("👤 $userName")
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("🛌 Total Sleep: ${sleepHours}h ${sleepRemainMins}m")
            if (summary?.wakeUpTime != null || summary?.bedTimePreviousNight != null) {
                appendLine("   • Bedtime: $bed | Wake: $wake")
            }
            if (sleepSessions.size > 1) {
                appendLine("   • Sessions: ${sleepSessions.size} (incl. naps)")
            }
            appendLine("📖 Book Reading: ${readHours}h ${readRemainMins}m (${readingSessions.size} sessions)")
            appendLine("🎧 Prabhupada Lecture: $lectureStatus")
            appendLine("⚔️ Strong Maya Attack: $mayaStatus")

            if (checklist.isNotEmpty()) {
                val completedCount = checklist.count { it.isCompleted }
                appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━")
                appendLine("📋 Daily Checklist: $completedCount/${checklist.size} completed")
                checklist.forEach { entry ->
                    val statusMark = if (entry.isCompleted) "✅" else "⬜"
                    appendLine("   $statusMark ${entry.item.title}")
                }
            }

            if (!summary?.notes.isNullOrBlank()) {
                appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━")
                appendLine("📝 Notes & Learnings:")
                appendLine(summary?.notes?.trim())
            }

            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("✨ Logged with Daily Sadhana Tracker")
        }
    }

    fun generateConsolidatedReportText(
        period: PeriodFilter = _selectedPeriod.value,
        userName: String = "Friend"
    ): String {
        val report = consolidatedReport.value
        val avgSleepHours = (report.averageSleepMinutes / 60).toInt()
        val avgSleepRemainMins = (report.averageSleepMinutes % 60).toInt()

        val totalSleepHours = report.totalSleepMinutes / 60
        val totalSleepRemainMins = report.totalSleepMinutes % 60

        val avgReadHours = (report.averageReadingMinutes / 60).toInt()
        val avgReadRemainMins = (report.averageReadingMinutes % 60).toInt()

        val totalReadHours = report.totalReadingMinutes / 60
        val totalReadRemainMins = report.totalReadingMinutes % 60

        return buildString {
            appendLine("📊 Consolidated Sadhana Report (${period.label})")
            appendLine("👤 $userName | 📅 Across ${report.totalDays} Days")
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("🛌 Sleep Average: ${avgSleepHours}h ${avgSleepRemainMins}m / day")
            appendLine("   • Total Sleep: ${totalSleepHours}h ${totalSleepRemainMins}m")
            appendLine("📖 Reading Average: ${avgReadHours}h ${avgReadRemainMins}m / day")
            appendLine("   • Total Reading: ${totalReadHours}h ${totalReadRemainMins}m")
            appendLine("🎧 Lecture Consistency: ${report.lectureWatchedDays}/${report.totalDays} days (${report.consistencyPercentage}%)")
            appendLine("⚔️ Maya Attack Days: ${report.mayaAttackDays}/${report.totalDays} days")
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("✨ Keep up the steady sadhana! Daily Sadhana Tracker")
        }
    }

    class Factory(
        private val repository: TrackerRepository,
        private val layoutPreferences: LayoutPreferences? = null,
        private val authManager: AuthManager? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DailyTrackerViewModel(repository, layoutPreferences, authManager) as T
        }
    }
}
