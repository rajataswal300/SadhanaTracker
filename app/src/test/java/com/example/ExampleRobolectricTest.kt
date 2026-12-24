package com.example

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.model.ActivitySession
import com.example.data.model.BookEntity
import com.example.data.model.BookStatus
import com.example.data.model.DailySummary
import com.example.data.awareness.AwarenessPreferences
import com.example.data.repository.TrackerRepository
import com.example.ui.components.TimerHelpers
import com.example.util.YouTubePlaylistHelper
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: TrackerRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = TrackerRepository(db.activityDao(), db.bookDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Daily Sadhana", appName)
    }

    @Test
    fun `start and stop sleep session calculates duration and updates summary`() = runBlocking {
        val dateKey = "2026-10-15"
        val sessionId = repository.startSession("SLEEP", "NIGHT_SLEEP", dateKey)
        assertTrue(sessionId > 0)

        val active = repository.observeActiveSessions().first()
        assertEquals(1, active.size)
        assertEquals("SLEEP", active[0].activityType)

        // 8 hours later
        val endMs = active[0].startTimeMillis + (8 * 3600 * 1000)
        repository.stopSession(sessionId, endMs)

        val activeAfter = repository.observeActiveSessions().first()
        assertEquals(0, activeAfter.size)

        val daySessions = repository.observeSessionsForDate(dateKey).first()
        assertEquals(1, daySessions.size)
        assertEquals(480L, daySessions[0].durationMinutes)

        val summary = repository.observeDailySummary(dateKey).first()
        assertNotNull(summary)
        assertNotNull(summary?.wakeUpTime)
    }

    @Test
    fun `toggle lecture watched updates daily summary`() = runBlocking {
        val dateKey = "2026-10-15"
        repository.setLectureWatched(dateKey, true)

        val summary = repository.observeDailySummary(dateKey).first()
        assertNotNull(summary)
        assertEquals(true, summary?.prabhupadaLectureWatched)
    }

    @Test
    fun `toggle strong maya attack and verify daily isolation`(): Unit = runBlocking {
        val day1 = "2026-10-29"
        val day2 = "2026-10-30"

        // Day 1: Turn on maya attack and lecture
        repository.setMayaAttack(day1, true)
        repository.setLectureWatched(day1, true)

        val day1Summary = repository.observeDailySummary(day1).first()
        assertNotNull(day1Summary)
        assertTrue(day1Summary!!.strongMayaAttack)
        assertTrue(day1Summary.prabhupadaLectureWatched)

        // Day 2: Next day, switches start OFF (false)
        val day2Summary = repository.observeDailySummary(day2).first()
        assertFalse(day2Summary?.strongMayaAttack ?: false)
        assertFalse(day2Summary?.prabhupadaLectureWatched ?: false)
    }

    @Test
    fun `checklist seeds defaults without Yoga and clears each day`(): Unit = runBlocking {
        // Seed initial items
        repository.seedDefaultChecklistItemsIfEmpty()
        val items = repository.observeChecklistItems().first()
        assertEquals(1, items.size)
        assertEquals("Chanting finished at morning", items[0].title)

        // Day 1: User checks "Chanting finished at morning"
        val day1 = "2026-10-27"
        repository.setChecklistCompletion(day1, items[0].id, true)

        val day1Completions = repository.observeChecklistCompletionsForDate(day1).first()
        assertEquals(1, day1Completions.size)
        assertTrue(day1Completions[0].isCompleted)

        // Day 2: Next day checklist is cleared / fresh
        val day2 = "2026-10-28"
        val day2Completions = repository.observeChecklistCompletionsForDate(day2).first()
        assertEquals(0, day2Completions.size)

        // User adds a new item to checklist
        val newItemId = repository.addChecklistItem("Gita Reading")
        assertTrue(newItemId > 0)
        val itemsAfterAdd = repository.observeChecklistItems().first()
        assertEquals(2, itemsAfterAdd.size)

        // Delete an item
        repository.deleteChecklistItem(newItemId)
        val itemsAfterDelete = repository.observeChecklistItems().first()
        assertEquals(1, itemsAfterDelete.size)

        // Test Yoga cleanup: if Yoga is added, re-running seed removes it
        repository.addChecklistItem("Yoga")
        assertEquals(2, repository.observeChecklistItems().first().size)
        repository.seedDefaultChecklistItemsIfEmpty()
        val cleanedItems = repository.observeChecklistItems().first()
        assertFalse(cleanedItems.any { it.title == "Yoga" })
    }

    @Test
    fun `timer formatting helpers`() {
        assertEquals("2h 15m", TimerHelpers.formatMinutes(135))
        assertEquals("45m", TimerHelpers.formatMinutes(45))
        assertEquals("01:00:00", TimerHelpers.formatElapsed(3600 * 1000))
    }

    @Test
    fun `google sheets export records formatting and csv generation`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val syncService = com.example.data.sheets.GoogleSheetsSyncService(context)

        val summaries = listOf(
            DailySummary(
                dateKey = "2026-10-30",
                prabhupadaLectureWatched = true,
                strongMayaAttack = false,
                wakeUpTime = "04:30 AM",
                bedTimePreviousNight = "10:00 PM"
            )
        )
        val sessions = listOf(
            ActivitySession(
                dateKey = "2026-10-30",
                activityType = "SLEEP",
                durationMinutes = 390
            ),
            ActivitySession(
                dateKey = "2026-10-30",
                activityType = "READING",
                durationMinutes = 60
            )
        )
        val checklistItems = listOf(
            com.example.data.model.ChecklistItem(id = 1, title = "Chanting finished at morning")
        )
        val completions = listOf(
            com.example.data.model.DailyChecklistCompletion(dateKey = "2026-10-30", itemId = 1, isCompleted = true)
        )

        val records = syncService.buildDailyExportRecords(summaries, sessions, checklistItems, completions)
        assertEquals(1, records.size)
        val r = records[0]
        assertEquals("2026-10-30", r.dateKey)
        assertEquals(6.5, r.sleepHoursDecimal, 0.01)
        assertEquals(60L, r.readingMinutes)
        assertEquals(1, r.lectureNumeric)
        assertEquals(1, r.customToggles.size)
        assertEquals("Chanting finished at morning", r.customToggles[0].title)
        assertTrue(r.customToggles[0].isCompleted)

        val uri = syncService.exportToCsvFile(records)
        assertNotNull(uri)
    }

    @Test
    fun `past day summary update and retroactive editing`() = runBlocking {
        val pastDate = "2026-10-25"
        repository.setLectureWatched(pastDate, true)
        repository.setMayaAttack(pastDate, true)
        repository.updateTimes(pastDate, "10:30 PM", "04:30 AM")

        val summary = repository.observeDailySummary(pastDate).first()
        assertNotNull(summary)
        assertTrue(summary!!.prabhupadaLectureWatched)
        assertTrue(summary.strongMayaAttack)
        assertEquals("10:30 PM", summary.bedTimePreviousNight)
        assertEquals("04:30 AM", summary.wakeUpTime)
    }

    @Test
    fun `navigation into future dates is blocked`() {
        val vm = com.example.ui.viewmodel.DailyTrackerViewModel(repository)
        val today = vm.selectedDateKey.value

        // Attempting to advance beyond today should stay on today
        vm.navigateDate(1)
        assertEquals(today, vm.selectedDateKey.value)

        // Stepping back into yesterday
        vm.navigateDate(-1)
        assertFalse(vm.isToday())

        // Stepping forward back to today works
        vm.navigateDate(1)
        assertEquals(today, vm.selectedDateKey.value)
        assertTrue(vm.isToday())
    }

    @Test
    fun `navigating to previous day persists and does not revert to today`() {
        val vm = com.example.ui.viewmodel.DailyTrackerViewModel(repository)
        val today = vm.selectedDateKey.value

        // Navigate to previous day
        vm.navigateDate(-1)
        val yesterday = vm.selectedDateKey.value
        assertTrue(today != yesterday)
        assertFalse(vm.isToday())

        // Simulate resume without active sleep during the day
        vm.checkAndRefreshDateOnResume()
        assertEquals("Selected date must remain yesterday", yesterday, vm.selectedDateKey.value)
        assertFalse(vm.isToday())

        // Can navigate back another day
        vm.navigateDate(-1)
        val dayBeforeYesterday = vm.selectedDateKey.value
        assertTrue(yesterday != dayBeforeYesterday)
        assertEquals(dayBeforeYesterday, vm.selectedDateKey.value)

        // Explicitly jumping to today returns to today
        vm.jumpToToday()
        assertEquals(today, vm.selectedDateKey.value)
        assertTrue(vm.isToday())
    }


    @Test
    fun `dynamic custom toggle title editing and daily isolation`() = runBlocking {
        repository.seedDefaultChecklistItemsIfEmpty()
        val items = repository.observeChecklistItems().first()
        val chantItem = items.first { it.title == "Chanting finished at morning" }

        // Edit heading
        repository.updateChecklistItemTitle(chantItem.id, "Morning 16 Rounds Japa")
        val updatedItems = repository.observeChecklistItems().first()
        assertTrue(updatedItems.any { it.title == "Morning 16 Rounds Japa" })
        assertFalse(updatedItems.any { it.title == "Chanting finished at morning" })
    }

    @Test
    fun `deleted default Daily Todo item does not reappear on subsequent launches or reinstalls`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("sadhana_layout_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val prefs = com.example.data.prefs.LayoutPreferences(context)

        val repoRun1 = TrackerRepository(db.activityDao(), db.bookDao(), layoutPreferences = prefs)
        repoRun1.seedDefaultChecklistItemsIfEmpty()
        val initialItems = repoRun1.observeChecklistItems().first()
        assertEquals(1, initialItems.size)
        val defaultItem = initialItems[0]
        assertEquals("Chanting finished at morning", defaultItem.title)

        // Delete the default item so checklist_items becomes empty
        repoRun1.deleteChecklistItem(defaultItem.id)
        assertTrue(repoRun1.observeChecklistItems().first().isEmpty())
        assertTrue(prefs.isChecklistDefaultsSeeded())
        assertTrue(prefs.getDeletedChecklistIds().contains(defaultItem.id))

        // Simulate app relaunch / APK reinstall over preserved app data
        val prefsRun2 = com.example.data.prefs.LayoutPreferences(context)
        val repoRun2 = TrackerRepository(db.activityDao(), db.bookDao(), layoutPreferences = prefsRun2)
        repoRun2.seedDefaultChecklistItemsIfEmpty()

        val itemsAfterRelaunch = repoRun2.observeChecklistItems().first()
        assertTrue("Deleted default todo must stay deleted", itemsAfterRelaunch.isEmpty())

        // Manually re-adding the same title later still works normally
        val manualId = repoRun2.addChecklistItem("Chanting finished at morning")
        assertTrue(manualId > 0L)
        val afterManualAdd = repoRun2.observeChecklistItems().first()
        assertEquals(1, afterManualAdd.size)
        assertEquals("Chanting finished at morning", afterManualAdd[0].title)
    }

    @Test
    fun `upgrade with existing user history and empty Daily Todo never re-seeds default item`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("sadhana_layout_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val prefs = com.example.data.prefs.LayoutPreferences(context)

        // Existing user has summary history, 0 checklist items, and fresh SharedPreferences flag
        db.activityDao().upsertDailySummary(DailySummary(dateKey = "2026-11-18", chanted16Rounds = true))
        val repo = TrackerRepository(db.activityDao(), db.bookDao(), layoutPreferences = prefs)

        repo.seedDefaultChecklistItemsIfEmpty()

        assertTrue(repo.observeChecklistItems().first().isEmpty())
        assertTrue(prefs.isChecklistDefaultsSeeded())
    }

    @Test
    fun `section reordering and layout persistence`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = com.example.data.prefs.LayoutPreferences(context)
        prefs.resetToDefault()

        val vm = com.example.ui.viewmodel.DailyTrackerViewModel(repository, prefs)
        val initialOrder = vm.sectionOrder.value
        assertEquals(com.example.data.model.SectionType.TOGGLES, initialOrder[0])
        assertEquals(com.example.data.model.SectionType.SLEEP, initialOrder[1])

        // Move Sleep (index 1) to top (index 0)
        vm.moveSection(1, 0)
        val reordered = vm.sectionOrder.value
        assertEquals(com.example.data.model.SectionType.SLEEP, reordered[0])
        assertEquals(com.example.data.model.SectionType.TOGGLES, reordered[1])

        // Verify loaded from preferences in a new ViewModel instance
        val vm2 = com.example.ui.viewmodel.DailyTrackerViewModel(repository, prefs)
        assertEquals(com.example.data.model.SectionType.SLEEP, vm2.sectionOrder.value[0])

        // Reset restores default
        vm2.resetSectionOrder()
        assertEquals(com.example.data.model.SectionType.TOGGLES, vm2.sectionOrder.value[0])
    }

    @Test
    fun `notes carry forward from previous day and google sheets export`() = runBlocking {
        // Save note on day 1
        repository.updateDailyNotes("2026-11-01", "Chanted with full attention. Read Gita chapter 3.")

        // Check carry forward lookup for day 2
        val candidate = repository.getLatestPreviousNotes("2026-11-02")
        assertNotNull(candidate)
        assertEquals("2026-11-01", candidate!!.first)
        assertEquals("Chanted with full attention. Read Gita chapter 3.", candidate.second)

        // Verify carry-forward applied to day 2
        repository.updateDailyNotes("2026-11-02", candidate.second)

        val day2Summary = repository.observeDailySummary("2026-11-02").first()
        assertNotNull(day2Summary)
        assertEquals("Chanted with full attention. Read Gita chapter 3.", day2Summary!!.notes)

        // Test building Google Sheets notes export records
        val context = ApplicationProvider.getApplicationContext<Context>()
        val allSummaries = repository.observeAllSummaries().first()
        val syncService = com.example.data.sheets.GoogleSheetsSyncService(context)
        val exportRecords = syncService.buildNotesExportRecords(allSummaries)
        assertTrue(exportRecords.isNotEmpty())
        assertEquals("2026-11-01", exportRecords[0].dateKey)
        assertEquals("Chanted with full attention. Read Gita chapter 3.", exportRecords[0].notes)
    }

    @Test
    fun `notes start cleared every day without auto carry forward from previous day`() = runBlocking {
        val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
        val cal = java.util.Calendar.getInstance()
        val todayKey = dateFormat.format(cal.time)
        cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        val yesterdayKey = dateFormat.format(cal.time)

        val yesterdayNote = "Yesterday's spiritual reflection"
        repository.updateDailyNotes(yesterdayKey, yesterdayNote)

        val vm = com.example.ui.viewmodel.DailyTrackerViewModel(repository)
        kotlinx.coroutines.delay(650L)
        vm.checkAndRefreshDateOnResume()
        kotlinx.coroutines.delay(150L)

        // Today's notes must remain empty/cleared and NOT auto-populated from yesterday
        val todaySummary = repository.observeDailySummary(todayKey).first()
        assertEquals("", todaySummary?.notes.orEmpty())
        assertEquals("", vm.currentDaySummary.value?.notes.orEmpty())

        // Yesterday's saved note must still remain intact in history
        val yesterdaySummary = repository.observeDailySummary(yesterdayKey).first()
        assertEquals(yesterdayNote, yesterdaySummary?.notes)
    }

    @Test
    fun `book library lifecycle - add, mark reading, finish increment count and re-read`() = runBlocking {
        // Seed default books
        repository.seedDefaultBooksIfEmpty()
        val initialBooks = repository.observeAllBooks().first()
        assertTrue("Expected seeded books", initialBooks.isNotEmpty())

        // Add a custom book
        val bookId = repository.addBook("Isopanisad")
        assertTrue(bookId > 0)

        val allBooks = repository.observeAllBooks().first()
        val addedBook = allBooks.find { it.id == bookId }
        assertNotNull(addedBook)
        assertEquals("Isopanisad", addedBook!!.title)
        assertEquals(BookStatus.NOT_READ, addedBook.status)
        assertEquals(0, addedBook.completionCount)

        // Mark as currently reading
        repository.markBookAsReading(bookId)
        val readingBooks = repository.observeBooksByStatus(BookStatus.READING).first()
        assertTrue(readingBooks.any { it.id == bookId })

        // Start a reading session tagged with this book
        val sessionId = repository.startSession(
            activityType = "READING",
            subType = "READING",
            dateKey = "2026-11-04",
            bookId = bookId,
            bookTitle = addedBook.title
        )
        assertTrue(sessionId > 0)

        val activeSessions = repository.observeActiveSessions().first()
        val activeReading = activeSessions.find { it.id == sessionId }
        assertNotNull(activeReading)
        assertEquals("Isopanisad", activeReading!!.bookTitle)
        assertEquals(bookId, activeReading.bookId)

        // Stop the session
        repository.stopSession(sessionId, activeReading.startTimeMillis + 30 * 60 * 1000)

        // Mark book as completed (1st finish)
        repository.markBookAsCompleted(bookId)
        val completedBooks = repository.observeBooksByStatus(BookStatus.COMPLETED).first()
        val completedBook = completedBooks.find { it.id == bookId }
        assertNotNull(completedBook)
        assertEquals(BookStatus.COMPLETED, completedBook!!.status)
        assertEquals(1, completedBook.completionCount)

        // User decides to re-read the book
        repository.rereadBook(bookId)
        val rereadBooks = repository.observeBooksByStatus(BookStatus.READING).first()
        val readingAgain = rereadBooks.find { it.id == bookId }
        assertNotNull(readingAgain)
        assertEquals(BookStatus.READING, readingAgain!!.status)
        assertEquals(1, readingAgain.completionCount) // Count preserved!

        // Finish re-reading (2nd finish)
        repository.markBookAsCompleted(bookId)
        val secondFinish = repository.observeAllBooks().first().find { it.id == bookId }
        assertNotNull(secondFinish)
        assertEquals(BookStatus.COMPLETED, secondFinish!!.status)
        assertEquals(2, secondFinish.completionCount)

        // Edit book title
        repository.updateBookTitle(bookId, "Sri Isopanisad (Full)")
        val editedBook = repository.observeAllBooks().first().find { it.id == bookId }
        assertNotNull(editedBook)
        assertEquals("Sri Isopanisad (Full)", editedBook!!.title)

        // Delete book
        repository.deleteBook(bookId)
        val booksAfterDelete = repository.observeAllBooks().first()
        assertTrue(booksAfterDelete.none { it.id == bookId })
    }

    @Test
    fun `buildBookExportRecords transforms books for Google Sheets Book Library tab`() = runBlocking {
        repository.seedDefaultBooksIfEmpty()
        val bookId = repository.addBook("Bhagavad Gita")
        repository.markBookAsReading(bookId)
        repository.markBookAsCompleted(bookId)

        val allBooks = repository.observeAllBooks().first()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val syncService = com.example.data.sheets.GoogleSheetsSyncService(context)

        val exportRecords = syncService.buildBookExportRecords(allBooks)
        assertTrue("Expected non-empty book export records", exportRecords.isNotEmpty())

        val gitaRecord = exportRecords.find { it.id == bookId }
        assertNotNull(gitaRecord)
        assertEquals("Bhagavad Gita", gitaRecord!!.title)
        assertEquals("Completed", gitaRecord.status)
        assertEquals(1, gitaRecord.completionCount)
        assertTrue(gitaRecord.dateAddedFormatted.isNotBlank())
        assertTrue(gitaRecord.lastReadFormatted != "Not started yet")
    }

    @Test
    fun `launch MainActivity directly`() {
        val scenario = androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java)
        assertNotNull(scenario)
        scenario.close()
    }

    @Test
    fun `seedDefaultBooksIfEmpty seeds all books with NOT_READ status`() = runBlocking {
        repository.seedDefaultBooksIfEmpty()
        val books = repository.observeAllBooks().first()
        val gita = books.find { it.title.contains("Bhagavad Gita", ignoreCase = true) }
        assertNotNull(gita)
        assertEquals(BookStatus.NOT_READ, gita!!.status)
    }

    @Test
    fun `google sheets apps script template preserves manual formatting and performs in-place updates`() {
        val script = com.example.data.sheets.GoogleSheetsSyncService.APPS_SCRIPT_TEMPLATE
        assertTrue(script.contains("FORMAT-PRESERVING & IN-PLACE SYNC"))
        assertFalse("Template must not clear the entire data sheet", script.contains("dataSheet.clear()"))
        assertFalse("Template must not clear notes sheet", script.contains("notesSheet.clear()"))
        assertFalse("Template must not clear book sheet", script.contains("bookSheet.clear()"))
        assertTrue("Template must index date to row for in place updates", script.contains("dateToRowMap"))
    }

    @Test
    fun `checkAndRefreshDateOnResume auto-advances to today after overnight sleep or resume`() = runBlocking {
        val vm = com.example.ui.viewmodel.DailyTrackerViewModel(repository)
        val today = vm.selectedDateKey.value

        // Simulate going to bed yesterday
        vm.navigateDate(-1)
        val yesterday = vm.selectedDateKey.value
        assertTrue(today != yesterday)

        // User starts night sleep before bed
        val sessionId = repository.startSession("SLEEP", "NIGHT_SLEEP", yesterday)
        val active = repository.observeActiveSessions().first()
        assertTrue(active.isNotEmpty())

        // Next morning: user unlocks phone and app resumes
        vm.checkAndRefreshDateOnResume()
        assertEquals("Should automatically advance to today on morning resume", today, vm.selectedDateKey.value)
        assertTrue(vm.isToday())

        // Stopping the session also preserves today
        vm.stopSession(sessionId)
        assertEquals(today, vm.selectedDateKey.value)
    }

    @Test
    fun `tagged book for timer persists and is restored across ViewModel recreation`() = runBlocking {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        val layoutPrefs = com.example.data.prefs.LayoutPreferences(appContext)
        val bookId = repository.addBook("Nectar of Devotion")
        val allBooks = repository.observeAllBooks().first()
        val book = allBooks.find { it.id == bookId }
        assertNotNull(book)

        // Select book in first ViewModel session
        val vm1 = com.example.ui.viewmodel.DailyTrackerViewModel(repository, layoutPrefs)
        vm1.selectBookForSession(book)
        assertEquals(bookId, vm1.selectedBookForSession.value?.id)

        // Simulate app restart by creating a new ViewModel with the same preferences
        val vm2 = com.example.ui.viewmodel.DailyTrackerViewModel(repository, layoutPrefs)
        val restoredBook = vm2.restoreSelectedBook()
        assertNotNull(restoredBook)
        assertEquals("Selected book must persist across app restart", bookId, restoredBook?.id)
        assertEquals("Nectar of Devotion", restoredBook?.title)
        assertEquals(bookId, vm2.selectedBookForSession.value?.id)
    }

    @Test
    fun `reading session can be tagged with book after stopping`() = runBlocking {
        val dateKey = "2026-11-07"
        val bookId = repository.addBook("Sri Caitanya Caritamrta")
        val allBooks = repository.observeAllBooks().first()
        val book = allBooks.find { it.id == bookId }
        assertNotNull(book)

        // User starts reading session WITHOUT tagging a book
        val sessionId = repository.startSession(
            activityType = "READING",
            subType = "READING",
            dateKey = dateKey,
            bookId = null,
            bookTitle = null
        )

        // User finishes session
        repository.stopSession(sessionId)
        var session = repository.observeSessionsForDate(dateKey).first().find { it.id == sessionId }
        assertNotNull(session)
        assertNull("Session should initially be untagged", session?.bookId)
        assertNull("Session title should be null", session?.bookTitle)

        // User tags book after stopping
        repository.updateSessionBook(sessionId, bookId, book!!.title)
        session = repository.observeSessionsForDate(dateKey).first().find { it.id == sessionId }
        assertNotNull(session)
        assertEquals(bookId, session?.bookId)
        assertEquals("Sri Caitanya Caritamrta", session?.bookTitle)

        // User can also untag or change
        repository.updateSessionBook(sessionId, null, null)
        session = repository.observeSessionsForDate(dateKey).first().find { it.id == sessionId }
        assertNotNull(session)
        assertNull("Session should be untagged", session?.bookId)
        assertNull("Session title should be untagged", session?.bookTitle)
    }

    @Test
    fun `recordRetroactiveNap saves session as DAY_NAP and updates sleep total`() = runBlocking {
        val dateKey = "2026-11-09"
        val startMs = 1731157200000L
        val endMs = 1731159900000L
        val durationMins = 45L
        val note = "Afternoon power nap"

        val sessionId = repository.recordRetroactiveNap(
            dateKey = dateKey,
            startMillis = startMs,
            endMillis = endMs,
            durationMinutes = durationMins,
            note = note
        )
        assertTrue(sessionId > 0)

        val sessions = repository.observeSessionsForDate(dateKey).first()
        val napSession = sessions.find { it.id == sessionId }
        assertNotNull(napSession)
        assertEquals("SLEEP", napSession?.activityType)
        assertEquals("DAY_NAP", napSession?.subType)
        assertEquals(45L, napSession?.durationMinutes)
        assertEquals(note, napSession?.note)
        assertEquals(startMs, napSession?.startTimeMillis)
        assertEquals(endMs, napSession?.endTimeMillis)

        val totalSleep = sessions.filter { it.activityType == "SLEEP" }.sumOf { it.durationMinutes }
        assertEquals(45L, totalSleep)
    }

    @Test
    fun `recordWakeUpWithoutTimer saves wakeUpTime and syncs night sleep if bedtime is present`() = runBlocking {
        val dateKey = "2026-11-10"
        // First record manual bedtime (e.g. 10:00 PM)
        repository.recordManualBedtime(dateKey, "10:00 PM")

        val summaryAfterBed = db.activityDao().getDailySummaryOnce(dateKey)
        assertNotNull(summaryAfterBed)
        assertEquals("10:00 PM", summaryAfterBed?.bedTimePreviousNight)
        assertNull(summaryAfterBed?.wakeUpTime)

        // Now user wakes up in the morning without timer
        val (wakeTimeStr, isBedMissing) = repository.recordWakeUpWithoutTimer(dateKey)
        assertFalse("Bedtime should not be missing", isBedMissing)
        assertNotNull(wakeTimeStr)

        val summaryAfterWake = db.activityDao().getDailySummaryOnce(dateKey)
        assertEquals(wakeTimeStr, summaryAfterWake?.wakeUpTime)

        // Verify a NIGHT_SLEEP session was created
        val sessions = repository.observeSessionsForDate(dateKey).first()
        val nightSleep = sessions.find { it.activityType == "SLEEP" && it.subType == "NIGHT_SLEEP" }
        assertNotNull("NIGHT_SLEEP session should be synced automatically", nightSleep)
        assertTrue("Duration should be greater than 0", (nightSleep?.durationMinutes ?: 0L) > 0L)
    }

    @Test
    fun `recordWakeUpWithoutTimer works when bedtime is initially missing`() = runBlocking {
        val dateKey = "2026-11-11"

        val (wakeTimeStr, isBedMissing) = repository.recordWakeUpWithoutTimer(dateKey)
        assertTrue("Bedtime should be flagged as missing", isBedMissing)
        assertNotNull(wakeTimeStr)

        val summary = db.activityDao().getDailySummaryOnce(dateKey)
        assertEquals(wakeTimeStr, summary?.wakeUpTime)
        assertNull(summary?.bedTimePreviousNight)

        // Then user enters bedtime later
        repository.recordManualBedtime(dateKey, "09:40 PM")
        val summaryUpdated = db.activityDao().getDailySummaryOnce(dateKey)
        assertEquals("09:40 PM", summaryUpdated?.bedTimePreviousNight)

        val sessions = repository.observeSessionsForDate(dateKey).first()
        val nightSleep = sessions.find { it.activityType == "SLEEP" && it.subType == "NIGHT_SLEEP" }
        assertNotNull("NIGHT_SLEEP session should now be synced", nightSleep)
    }

    @Test
    fun `YouTubePlaylistHelper extractPlaylistId with various URL formats`() {
        // Standard playlist URL
        assertEquals("PL1234567890abcdef", YouTubePlaylistHelper.extractPlaylistId("https://www.youtube.com/playlist?list=PL1234567890abcdef"))
        // Mobile youtube URL
        assertEquals("PL1234567890abcdef", YouTubePlaylistHelper.extractPlaylistId("https://m.youtube.com/playlist?list=PL1234567890abcdef"))
        // Watch URL with list param
        assertEquals("PL1234567890abcdef", YouTubePlaylistHelper.extractPlaylistId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL1234567890abcdef&index=4"))
        // Shortened youtu.be URL with list param
        assertEquals("PL1234567890abcdef", YouTubePlaylistHelper.extractPlaylistId("https://youtu.be/dQw4w9WgXcQ?list=PL1234567890abcdef"))
        // Raw playlist ID with spaces
        assertEquals("PL1234567890abcdef", YouTubePlaylistHelper.extractPlaylistId("  PL1234567890abcdef  "))
        // Invalid inputs
        assertNull(YouTubePlaylistHelper.extractPlaylistId("https://www.google.com"))
        assertNull(YouTubePlaylistHelper.extractPlaylistId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(YouTubePlaylistHelper.extractPlaylistId(""))
        assertNull(YouTubePlaylistHelper.extractPlaylistId(null))
    }

    @Test
    fun `YouTubePlaylistHelper URL builders format correctly`() {
        val exactVideoUrl = YouTubePlaylistHelper.buildVideoUrl("PL1234567890abcdef", 7, "dQw4w9WgXcQ")
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL1234567890abcdef&index=7", exactVideoUrl)

        val offlineFallbackUrl = YouTubePlaylistHelper.buildVideoUrl("PL1234567890abcdef", 7)
        assertEquals("https://www.youtube.com/watch?list=PL1234567890abcdef&index=6", offlineFallbackUrl)

        val overviewUrl = YouTubePlaylistHelper.buildPlaylistOverviewUrl("PL1234567890abcdef")
        assertEquals("https://www.youtube.com/playlist?list=PL1234567890abcdef", overviewUrl)
    }

    @Test
    fun `AwarenessPreferences lecture playlist configuration and sequence tracking`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AwarenessPreferences(context)

        // Save lecture playlist configuration
        prefs.saveLecturePlaylist(
            url = "https://www.youtube.com/playlist?list=PLprabhupada108",
            playlistId = "PLprabhupada108",
            title = "Bhagavad-gita Lectures 1972",
            startIndex = 1,
            totalVideos = 108
        )

        assertEquals("https://www.youtube.com/playlist?list=PLprabhupada108", prefs.lecturePlaylistUrl)
        assertEquals("PLprabhupada108", prefs.lecturePlaylistId)
        assertEquals("Bhagavad-gita Lectures 1972", prefs.lecturePlaylistTitle)
        assertEquals(1, prefs.lectureCurrentVideoIndex)
        assertEquals(108, prefs.lectureTotalVideos)

        // Increment to next video in sequence
        prefs.lectureCurrentVideoIndex = prefs.lectureCurrentVideoIndex + 1
        assertEquals(2, prefs.lectureCurrentVideoIndex)

        // Set index manually
        prefs.lectureCurrentVideoIndex = 15
        assertEquals(15, prefs.lectureCurrentVideoIndex)

        // Decrement
        prefs.lectureCurrentVideoIndex = (prefs.lectureCurrentVideoIndex - 1).coerceAtLeast(1)
        assertEquals(14, prefs.lectureCurrentVideoIndex)

        // Clear playlist
        prefs.clearLecturePlaylist()
        assertNull(prefs.lecturePlaylistUrl)
        assertNull(prefs.lecturePlaylistId)
        assertEquals(1, prefs.lectureCurrentVideoIndex)
    }

    @Test
    fun `CloudLecturePlaylist data class and AwarenessPreferences timestamp tracking`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AwarenessPreferences(context)

        val beforeTime = System.currentTimeMillis() - 100
        prefs.saveLecturePlaylist(
            url = "https://www.youtube.com/playlist?list=PLsyncTest",
            playlistId = "PLsyncTest",
            title = "Test Lectures",
            startIndex = 3,
            totalVideos = 50
        )
        val afterTime = System.currentTimeMillis() + 100

        assertTrue("Updated at should be tracked", prefs.lectureUpdatedAtMillis in beforeTime..afterTime)

        val cloudModel = com.example.data.firestore.CloudLecturePlaylist(
            url = prefs.lecturePlaylistUrl,
            playlistId = prefs.lecturePlaylistId,
            title = prefs.lecturePlaylistTitle,
            currentVideoIndex = prefs.lectureCurrentVideoIndex,
            totalVideos = prefs.lectureTotalVideos,
            lastAdvancedDate = prefs.lectureLastAdvancedDate,
            updatedAtMillis = prefs.lectureUpdatedAtMillis
        )

        assertEquals("PLsyncTest", cloudModel.playlistId)
        assertEquals(3, cloudModel.currentVideoIndex)
        assertEquals(50, cloudModel.totalVideos)
        assertEquals("Test Lectures", cloudModel.title)
    }

    @Test
    fun `YouTubePlaylistHelper extractVideoId with varied formats`() {
        assertEquals("dQw4w9WgXcQ", YouTubePlaylistHelper.extractVideoId("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YouTubePlaylistHelper.extractVideoId("https://youtu.be/dQw4w9WgXcQ?si=abcdef123"))
        assertEquals("dQw4w9WgXcQ", YouTubePlaylistHelper.extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YouTubePlaylistHelper.extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL1234567890abcdef"))
        assertEquals("dQw4w9WgXcQ", YouTubePlaylistHelper.extractVideoId("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YouTubePlaylistHelper.extractVideoId("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YouTubePlaylistHelper.extractVideoId("dQw4w9WgXcQ"))
        assertNull(YouTubePlaylistHelper.extractVideoId("https://www.google.com"))
        assertNull(YouTubePlaylistHelper.extractVideoId(""))
        assertNull(YouTubePlaylistHelper.extractVideoId(null))
    }

    @Test
    fun `YouTubePlaylistHelper extractVideoIndex parses index query param`() {
        assertEquals(5, YouTubePlaylistHelper.extractVideoIndex("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL123&index=5"))
        assertEquals(24, YouTubePlaylistHelper.extractVideoIndex("https://youtu.be/dQw4w9WgXcQ?index=24"))
        assertNull(YouTubePlaylistHelper.extractVideoIndex("https://youtu.be/dQw4w9WgXcQ"))
        assertNull(YouTubePlaylistHelper.extractVideoIndex(null))
    }

    @Test
    fun `YouTubePlaylistHelper parseVideoIdsFromPlaylistHtml finds ordered unique videos`() {
        val mockHtml = """
            <html>
                <body>
                    {"videoId":"vid01234567","title":"Lecture 1"}
                    {"videoId":"vid89abcdef","title":"Lecture 2"}
                    {"videoId":"vid01234567","title":"Duplicate of Lecture 1"}
                    {"videoId":"vidxyz98765","title":"Lecture 3"}
                </body>
            </html>
        """.trimIndent()

        val parsed = YouTubePlaylistHelper.parseVideoIdsFromPlaylistHtml(mockHtml)
        assertEquals(3, parsed.size)
        assertEquals("vid01234567", parsed[0])
        assertEquals("vid89abcdef", parsed[1])
        assertEquals("vidxyz98765", parsed[2])

        // Locate video position
        val positionOfLecture2 = parsed.indexOf("vid89abcdef") + 1
        assertEquals(2, positionOfLecture2)
    }

    @Test
    fun `YouTubePlaylistHelper parsePlaylistTitleFromHtml extracts title correctly`() {
        val htmlWithOg = """
            <html>
                <head>
                    <meta property="og:title" content="Bhagavad-gita As It Is &amp; Lectures 1972">
                </head>
            </html>
        """.trimIndent()
        assertEquals("Bhagavad-gita As It Is & Lectures 1972", YouTubePlaylistHelper.parsePlaylistTitleFromHtml(htmlWithOg))

        val htmlWithTitleTag = """
            <html>
                <head>
                    <title>Srimad Bhagavatam Canto 1 - YouTube</title>
                </head>
            </html>
        """.trimIndent()
        assertEquals("Srimad Bhagavatam Canto 1", YouTubePlaylistHelper.parsePlaylistTitleFromHtml(htmlWithTitleTag))
    }

    @Test
    fun `YouTubePlaylistHelper parseTotalVideosFromHtml extracts video counts`() {
        // Video count from JSON stats
        val htmlWithStats = """
            {"stats":[{"runs":[{"text":"108"},{"text":" videos"}]}]}
        """.trimIndent()
        assertEquals(108, YouTubePlaylistHelper.parseTotalVideosFromHtml(htmlWithStats))

        // Video count from videoCount field with commas
        val htmlWithCountField = """
            "videoCount": "1,250"
        """.trimIndent()
        assertEquals(1250, YouTubePlaylistHelper.parseTotalVideosFromHtml(htmlWithCountField))

        // Fallback to parsed video IDs count
        val htmlWithOnlyIds = """
            {"videoId":"vid11111111"}
            {"videoId":"vid22222222"}
            {"videoId":"vid33333333"}
        """.trimIndent()
        assertEquals(3, YouTubePlaylistHelper.parseTotalVideosFromHtml(htmlWithOnlyIds))
    }

    @Test
    fun `YouTubePlaylistHelper parseVideoTitleFromJson extracts and unescapes video title`() {
        val oembedJson = """
            {
                "title": "Srila Prabhupada Lecture &amp; Question Answer -- Bhagavad Gita 2.13",
                "author_name": "Prabhupada Vani",
                "type": "video"
            }
        """.trimIndent()

        val parsedTitle = YouTubePlaylistHelper.parseVideoTitleFromJson(oembedJson)
        assertEquals("Srila Prabhupada Lecture & Question Answer -- Bhagavad Gita 2.13", parsedTitle)

        // Invalid JSON returns null safely
        assertNull(YouTubePlaylistHelper.parseVideoTitleFromJson("invalid json"))
        assertNull(YouTubePlaylistHelper.parseVideoTitleFromJson("{}"))
    }

    @Test
    fun `YouTubePlaylistHelper parsePlaylistPageFromHtml ignores non-playlist header videoIds and extracts titles and indices`() {
        val mockHtml = """
            <html>
                <script>
                    var ytInitialData = {
                        "header": {
                            "playlistHeaderRenderer": {
                                "playAllButton": {"videoId": "header00001"}
                            }
                        },
                        "contents": {
                            "playlistVideoListRenderer": {
                                "contents": [
                                    {
                                        "playlistVideoRenderer": {
                                            "videoId": "vid00000001",
                                            "title": {"runs": [{"text": "BG 2.13 - Part 1"}]},
                                            "index": {"simpleText": "1"}
                                        }
                                    },
                                    {
                                        "playlistVideoRenderer": {
                                            "videoId": "vid00000002",
                                            "title": {"runs": [{"text": "BG 2.14 &amp; 2.15"}]},
                                            "index": {"simpleText": "2"}
                                        }
                                    },
                                    {
                                        "continuationItemRenderer": {
                                            "continuationEndpoint": {
                                                "continuationCommand": {
                                                    "token": "next_page_token_123"
                                                }
                                            }
                                        }
                                    }
                                ]
                            }
                        }
                    };
                </script>
            </html>
        """.trimIndent()

        val parsed = YouTubePlaylistHelper.parsePlaylistPageFromHtml(mockHtml)
        assertEquals(2, parsed.entries.size)
        assertEquals(1, parsed.entries[0].index)
        assertEquals("vid00000001", parsed.entries[0].videoId)
        assertEquals("BG 2.13 - Part 1", parsed.entries[0].title)

        assertEquals(2, parsed.entries[1].index)
        assertEquals("vid00000002", parsed.entries[1].videoId)
        assertEquals("BG 2.14 & 2.15", parsed.entries[1].title)

        assertEquals("next_page_token_123", parsed.continuationToken)
    }

    @Test
    fun `AwarenessPreferences persists and clears currentVideoId and currentVideoTitle`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AwarenessPreferences(context)

        prefs.saveLecturePlaylist(
            url = "https://www.youtube.com/playlist?list=PLtest123",
            playlistId = "PLtest123",
            title = "Gita Series",
            startIndex = 5,
            totalVideos = 72,
            currentVideoId = "abc12345678",
            currentVideoTitle = "Bhagavad Gita 2.13"
        )

        assertEquals("abc12345678", prefs.lectureCurrentVideoId)
        assertEquals("Bhagavad Gita 2.13", prefs.lectureCurrentVideoTitle)

        prefs.clearLecturePlaylist()
        assertNull(prefs.lectureCurrentVideoId)
        assertNull(prefs.lectureCurrentVideoTitle)
    }

    @Test
    fun `AwarenessPreferences supports multiple playlists switching editing removing and legacy migration`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AwarenessPreferences(context)
        prefs.clearLecturePlaylist()

        // 1. Add first playlist
        prefs.saveLecturePlaylist(
            url = "https://www.youtube.com/playlist?list=PLgita108",
            playlistId = "PLgita108",
            title = "Bhagavad Gita 1972",
            startIndex = 4,
            totalVideos = 70,
            currentVideoId = "vidGita04",
            currentVideoTitle = "BG 2.13 Lecture"
        )
        assertEquals(1, prefs.getLecturePlaylists().size)
        assertEquals("PLgita108", prefs.activeLecturePlaylistId)
        assertEquals("Bhagavad Gita 1972", prefs.lecturePlaylistTitle)

        // 2. Add second playlist (auto-becomes active and mirrors to legacy keys)
        prefs.saveLecturePlaylist(
            url = "https://www.youtube.com/playlist?list=PLsbCanto1",
            playlistId = "PLsbCanto1",
            title = "Srimad Bhagavatam Canto 1",
            startIndex = 12,
            totalVideos = 120,
            currentVideoId = "vidSb12",
            currentVideoTitle = "SB 1.2.6 Lecture"
        )
        val allPlaylists = prefs.getLecturePlaylists()
        assertEquals(2, allPlaylists.size)
        assertEquals("PLsbCanto1", prefs.activeLecturePlaylistId)
        assertEquals("PLsbCanto1", prefs.lecturePlaylistId)
        assertEquals(12, prefs.lectureCurrentVideoIndex)
        assertEquals("SB 1.2.6 Lecture", prefs.lectureCurrentVideoTitle)

        // 3. Switch back to first playlist
        val gita = allPlaylists.first { it.playlistId == "PLgita108" }
        prefs.saveLecturePlaylists(allPlaylists, activeId = gita.playlistId)
        assertEquals("PLgita108", prefs.activeLecturePlaylistId)
        assertEquals("PLgita108", prefs.lecturePlaylistId)
        assertEquals(4, prefs.lectureCurrentVideoIndex)
        assertEquals("BG 2.13 Lecture", prefs.lectureCurrentVideoTitle)

        // 4. Remove first playlist -> second playlist automatically becomes active
        val remaining = prefs.getLecturePlaylists().filterNot { it.playlistId == "PLgita108" }
        prefs.saveLecturePlaylists(remaining, activeId = remaining.firstOrNull()?.playlistId)
        assertEquals(1, prefs.getLecturePlaylists().size)
        assertEquals("PLsbCanto1", prefs.activeLecturePlaylistId)
        assertEquals(12, prefs.lectureCurrentVideoIndex)

        // 5. Legacy single-playlist migration: clear new JSON keys while keeping legacy keys
        val legacyPrefs = context.getSharedPreferences("sadhana_awareness_prefs", Context.MODE_PRIVATE)
        legacyPrefs.edit()
            .remove("lecture_playlists_json")
            .remove("lecture_active_playlist_id")
            .putString("lecture_playlist_id", "PLlegacy99")
            .putString("lecture_playlist_url", "https://www.youtube.com/playlist?list=PLlegacy99")
            .putString("lecture_playlist_title", "Legacy Lecture Series")
            .putInt("lecture_current_video_index", 7)
            .apply()

        val migrated = prefs.getLecturePlaylists()
        assertEquals(1, migrated.size)
        assertEquals("PLlegacy99", migrated[0].playlistId)
        assertEquals("Legacy Lecture Series", migrated[0].title)
        assertEquals(7, migrated[0].currentVideoIndex)
    }

    @Test
    fun `CloudLecturePlaylist stores multiple playlists and active playlist id`() {
        val item1 = com.example.data.awareness.LecturePlaylistItem(
            playlistId = "PLone",
            url = "https://www.youtube.com/playlist?list=PLone",
            title = "Morning Class",
            currentVideoIndex = 3,
            totalVideos = 30
        )
        val item2 = com.example.data.awareness.LecturePlaylistItem(
            playlistId = "PLtwo",
            url = "https://www.youtube.com/playlist?list=PLtwo",
            title = "Evening Class",
            currentVideoIndex = 9,
            totalVideos = 45
        )
        val cloud = com.example.data.firestore.CloudLecturePlaylist(
            url = item2.url,
            playlistId = item2.playlistId,
            title = item2.title,
            currentVideoIndex = item2.currentVideoIndex,
            totalVideos = item2.totalVideos,
            lastAdvancedDate = "2026-11-12",
            playlists = listOf(item1, item2),
            activePlaylistId = "PLtwo",
            lastAdvancedPlaylistId = "PLone"
        )
        assertEquals(2, cloud.playlists.size)
        assertEquals("PLtwo", cloud.activePlaylistId)
        assertEquals("PLone", cloud.lastAdvancedPlaylistId)
    }

    @Test
    fun `AwarenessPreferences and ViewModel support multiple Maya Attack playlists isolated from Lecture playlists`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AwarenessPreferences(context)
        prefs.clearLecturePlaylist()
        prefs.clearMayaPlaylists()

        // Configure a Lecture playlist to ensure isolation
        prefs.saveLecturePlaylist(
            url = "https://www.youtube.com/playlist?list=PLlecture1",
            playlistId = "PLlecture1",
            title = "Gita Class",
            startIndex = 2,
            totalVideos = 50
        )

        val vm = com.example.ui.viewmodel.DailyTrackerViewModel(
            repository = repository,
            awarenessPreferences = prefs
        )

        // Add two Maya Attack shelter playlists
        vm.configureMayaPlaylist(
            url = "https://www.youtube.com/playlist?list=PLkirtan1",
            playlistId = "PLkirtan1",
            title = "Prabhupada Kirtans",
            startIndex = 3,
            totalVideos = 25,
            currentVideoId = "kirtanVid03",
            currentVideoTitle = "Hare Krishna Maha Mantra"
        )
        vm.configureMayaPlaylist(
            url = "https://www.youtube.com/playlist?list=PLshelter2",
            playlistId = "PLshelter2",
            title = "Overcoming Maya",
            startIndex = 1,
            totalVideos = 15,
            currentVideoId = "shelterVid01",
            currentVideoTitle = "Taking Shelter of Krishna"
        )

        assertEquals(2, vm.mayaPlaylists.value.size)
        assertEquals("PLshelter2", vm.mayaPlaylistId.value)
        assertEquals("Overcoming Maya", vm.mayaPlaylistTitle.value)
        // Lecture playlist remains untouched
        assertEquals(1, vm.lecturePlaylists.value.size)
        assertEquals("PLlecture1", vm.lecturePlaylistId.value)

        // Step index up and down on active Maya playlist
        vm.incrementMayaVideoIndex()
        assertEquals(2, vm.mayaCurrentVideoIndex.value)
        vm.decrementMayaVideoIndex()
        assertEquals(1, vm.mayaCurrentVideoIndex.value)

        // Switch back to first Maya playlist
        vm.selectMayaPlaylist("PLkirtan1")
        assertEquals("PLkirtan1", vm.mayaPlaylistId.value)
        assertEquals(3, vm.mayaCurrentVideoIndex.value)
        assertEquals("Hare Krishna Maha Mantra", vm.mayaCurrentVideoTitle.value)

        // Remove active Maya playlist -> switches to remaining one
        vm.removeMayaPlaylist("PLkirtan1")
        assertEquals(1, vm.mayaPlaylists.value.size)
        assertEquals("PLshelter2", vm.mayaPlaylistId.value)
        assertEquals(1, vm.lecturePlaylists.value.size)
    }

    @Test
    fun `overnight NIGHT_SLEEP stopSession assigns session and bedtime plus waketime to wake-up morning dateKey`() = runBlocking {
        val startCal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 12, 22, 15, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val endCal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 13, 5, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }

        // Insert a NIGHT_SLEEP session that was originally tagged with start night's dateKey
        val insertedId = db.activityDao().insertSession(
            ActivitySession(
                dateKey = "2026-11-12",
                activityType = "SLEEP",
                subType = "NIGHT_SLEEP",
                startTimeMillis = startCal.timeInMillis,
                endTimeMillis = null,
                durationMinutes = 0L
            )
        )

        repository.stopSession(insertedId, endCal.timeInMillis)

        // Should have moved to wake-up morning dateKey ("2026-11-13")
        val morningSessions = repository.observeSessionsForDate("2026-11-13").first()
        val nightSleep = morningSessions.find { it.id == insertedId }
        assertNotNull("Overnight sleep should be assigned to wake-up morning date", nightSleep)
        assertEquals(435L, nightSleep?.durationMinutes)

        val morningSummary = db.activityDao().getDailySummaryOnce("2026-11-13")
        assertNotNull("Morning DailySummary should be created/updated", morningSummary)
        assertNotNull("Morning DailySummary should include bedTimePreviousNight", morningSummary?.bedTimePreviousNight)
        assertNotNull("Morning DailySummary should include wakeUpTime", morningSummary?.wakeUpTime)
    }

    @Test
    fun `CallAwarenessManager never stops active SLEEP session during phone calls`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AwarenessPreferences(context)
        val previousCallAwareness = prefs.isCallAwarenessEnabled
        prefs.isCallAwarenessEnabled = true

        val singletonDao = com.example.data.db.AppDatabase.getInstance(context).activityDao()
        val sleepId = singletonDao.insertSession(
            ActivitySession(
                dateKey = "2026-11-13",
                activityType = "SLEEP",
                subType = "NIGHT_SLEEP",
                startTimeMillis = System.currentTimeMillis() - 3600_000L,
                endTimeMillis = null
            )
        )

        try {
            com.example.data.awareness.CallAwarenessManager.onCallStateChanged(
                context,
                android.telephony.TelephonyManager.CALL_STATE_OFFHOOK
            )
            // Wait briefly for Dispatchers.IO coroutine inside CallAwarenessManager to settle
            kotlinx.coroutines.delay(300)

            val sessionAfterCall = singletonDao.getSessionById(sleepId)
            assertNotNull(sessionAfterCall)
            assertNull("Active SLEEP session must NOT be stopped by a phone call", sessionAfterCall?.endTimeMillis)
            assertTrue("Sleep timer must still be running", sessionAfterCall?.isRunning == true)
        } finally {
            singletonDao.deleteSessionById(sleepId)
            prefs.isCallAwarenessEnabled = previousCallAwareness
        }
    }

    @Test
    fun `NIGHT_SLEEP startSession on evening of realToday targets tomorrow morning summary`() = runBlocking {
        val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
        val nowCal = java.util.Calendar.getInstance()
        val realToday = dateFormat.format(nowCal.time)
        val nextCal = (nowCal.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, 1) }
        val realTomorrow = dateFormat.format(nextCal.time)

        val sessionId = repository.startSession("SLEEP", "NIGHT_SLEEP", realToday)
        val session = db.activityDao().getSessionById(sessionId)
        assertNotNull(session)
        assertTrue(session!!.isRunning)

        val expectedDateKey = if (nowCal.get(java.util.Calendar.HOUR_OF_DAY) >= 16) realTomorrow else realToday
        assertEquals(expectedDateKey, session.dateKey)

        val targetSummary = db.activityDao().getDailySummaryOnce(expectedDateKey)
        assertNotNull(targetSummary?.bedTimePreviousNight)
    }

    @Test
    fun `TimerHelpers isNightSleepWindow distinguishes daytime nap and nighttime sleep hours`() {
        fun millisAt(hour: Int, minute: Int): Long {
            return java.util.Calendar.getInstance().apply {
                set(2026, java.util.Calendar.NOVEMBER, 13, hour, minute, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        // Daytime hours (4:00 AM - 6:59 PM) -> Start Nap
        assertFalse(TimerHelpers.isNightSleepWindow(millisAt(4, 0)))
        assertFalse(TimerHelpers.isNightSleepWindow(millisAt(6, 30)))
        assertFalse(TimerHelpers.isNightSleepWindow(millisAt(13, 30)))
        assertFalse(TimerHelpers.isNightSleepWindow(millisAt(18, 59)))

        // Evening & Night hours (7:00 PM - 3:59 AM) -> Start Night Sleep
        assertTrue(TimerHelpers.isNightSleepWindow(millisAt(19, 0)))
        assertTrue(TimerHelpers.isNightSleepWindow(millisAt(22, 15)))
        assertTrue(TimerHelpers.isNightSleepWindow(millisAt(0, 30)))
        assertTrue(TimerHelpers.isNightSleepWindow(millisAt(3, 59)))
    }

    @Test
    fun `updateSleepSessionTimes updates NIGHT_SLEEP duration and syncs DailySummary`() = runBlocking {
        val dateKey = "2026-11-14"
        val (origStart, origEnd) = TrackerRepository.resolveEditedSleepTimestamps(
            dateKey = dateKey,
            isNightSleep = true,
            isRunning = false,
            originalStartMillis = System.currentTimeMillis(),
            startHour = 22,
            startMinute = 0,
            endHour = 5,
            endMinute = 0
        )
        assertNotNull(origEnd)
        val sessionId = repository.recordRetroactiveSleep(
            dateKey = dateKey,
            bedTime = "10:00 PM",
            wakeTime = "05:00 AM",
            durationMinutes = 420L,
            startMillis = origStart,
            endMillis = origEnd!!
        )

        // Edit via picker resolution: 10:30 PM to 05:15 AM (6h 45m = 405m)
        val (newStart, newEnd) = TrackerRepository.resolveEditedSleepTimestamps(
            dateKey = dateKey,
            isNightSleep = true,
            isRunning = false,
            originalStartMillis = origStart,
            startHour = 22,
            startMinute = 30,
            endHour = 5,
            endMinute = 15
        )
        repository.updateSleepSessionTimes(sessionId, newStart, newEnd)

        val updatedSession = db.activityDao().getSessionById(sessionId)
        assertNotNull(updatedSession)
        assertEquals(405L, updatedSession?.durationMinutes)
        assertEquals(newStart, updatedSession?.startTimeMillis)
        assertEquals(newEnd, updatedSession?.endTimeMillis)

        val summary = db.activityDao().getDailySummaryOnce(dateKey)
        assertNotNull(summary)
        assertEquals("10:30 PM", summary?.bedTimePreviousNight)
        assertEquals("05:15 AM", summary?.wakeUpTime)
    }

    @Test
    fun `deleteSession clears DailySummary bed and wake times when last NIGHT_SLEEP is removed`() = runBlocking {
        val dateKey = "2026-11-14"
        val (startMs, endMs) = TrackerRepository.resolveEditedSleepTimestamps(
            dateKey = dateKey,
            isNightSleep = true,
            isRunning = false,
            originalStartMillis = System.currentTimeMillis(),
            startHour = 22,
            startMinute = 0,
            endHour = 4,
            endMinute = 30
        )
        val nightId = repository.recordRetroactiveSleep(
            dateKey = dateKey,
            bedTime = "10:00 PM",
            wakeTime = "04:30 AM",
            durationMinutes = 390L,
            startMillis = startMs,
            endMillis = endMs!!
        )
        assertNotNull(db.activityDao().getDailySummaryOnce(dateKey)?.bedTimePreviousNight)

        repository.deleteSession(nightId)

        assertNull(db.activityDao().getSessionById(nightId))
        val summaryAfterDelete = db.activityDao().getDailySummaryOnce(dateKey)
        assertNull("bedTimePreviousNight should clear when last night sleep is deleted", summaryAfterDelete?.bedTimePreviousNight)
        assertNull("wakeUpTime should clear when last night sleep is deleted", summaryAfterDelete?.wakeUpTime)
    }

    @Test
    fun `resolveEditedSleepTimestamps handles overnight night sleep, after-midnight night sleep, and daytime nap`() {
        val dateKey = "2026-11-14"
        // Overnight: 10:15 PM Nov 13 -> 5:00 AM Nov 14 = 405 min
        val (s1, e1) = TrackerRepository.resolveEditedSleepTimestamps(dateKey, isNightSleep = true, isRunning = false, 0L, 22, 15, 5, 0)
        assertEquals(405L, (e1!! - s1) / 60000L)

        // After-midnight: 12:30 AM Nov 14 -> 5:30 AM Nov 14 = 300 min
        val (s2, e2) = TrackerRepository.resolveEditedSleepTimestamps(dateKey, isNightSleep = true, isRunning = false, 0L, 0, 30, 5, 30)
        assertEquals(300L, (e2!! - s2) / 60000L)

        // Daytime nap: 1:15 PM Nov 14 -> 1:45 PM Nov 14 = 30 min
        val (s3, e3) = TrackerRepository.resolveEditedSleepTimestamps(dateKey, isNightSleep = false, isRunning = false, 0L, 13, 15, 13, 45)
        assertEquals(30L, (e3!! - s3) / 60000L)
    }

    @Test
    fun `startReadingSession requires a tagged currently reading book and selection cannot be cleared while reading books exist`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val layoutPrefs = com.example.data.prefs.LayoutPreferences(context)
        layoutPrefs.saveSelectedBookId(null)

        val vm = com.example.ui.viewmodel.DailyTrackerViewModel(repository, layoutPrefs)

        // Initially no READING books exist: startReadingSession should not start an untagged session
        vm.startReadingSession(null)
        kotlinx.coroutines.delay(150)
        assertTrue("Cannot start reading session without a tagged book", repository.observeActiveSessions().first().isEmpty())

        // Add two books and mark them READING
        val book1Id = repository.addBook("Bhagavad Gita As It Is")
        val book2Id = repository.addBook("Srimad Bhagavatam")
        repository.markBookAsReading(book1Id)
        repository.markBookAsReading(book2Id)
        var attempts = 0
        while (vm.allBooks.value.count { it.status == BookStatus.READING } < 2 && attempts < 40) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            kotlinx.coroutines.delay(50)
            attempts++
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        val readingBooks = repository.observeBooksByStatus(BookStatus.READING).first()
        assertEquals(2, readingBooks.size)

        // Select book1 and attempt to clear (pass null): compulsory selection must remain non-null
        val book1 = readingBooks.first { it.id == book1Id }
        val book2 = readingBooks.first { it.id == book2Id }
        vm.selectBookForSession(book1)
        assertEquals(book1Id, vm.selectedBookForSession.value?.id)

        vm.selectBookForSession(null)
        assertNotNull("Tagged book cannot be cleared while currently reading books exist", vm.selectedBookForSession.value)

        // Switching to book2 works cleanly and startReadingSession tags that book
        vm.selectBookForSession(book2)
        assertEquals(book2Id, vm.selectedBookForSession.value?.id)

        vm.startReadingSession()
        kotlinx.coroutines.delay(200)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val activeReading = repository.observeActiveSessions().first().find { it.activityType == "READING" }
        assertNotNull("Reading session should start once a book is tagged", activeReading)
        assertEquals(book2Id, activeReading?.bookId)
        assertEquals("Srimad Bhagavatam", activeReading?.bookTitle)
    }

    @Test
    @org.robolectric.annotation.Config(sdk = [33])
    fun `NotificationHelper returns PERMISSION_REQUIRED on Android 13 until POST_NOTIFICATIONS is granted`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context as android.app.Application
        val shadowApp = org.robolectric.Shadows.shadowOf(app)
        shadowApp.denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)

        val pending = listOf(
            com.example.data.awareness.PendingSadhanaItem(1L, "CHECKLIST", "Chanting finished at morning")
        )
        val deniedResult = com.example.data.awareness.NotificationHelper.showSadhanaPendingNotification(
            context = context,
            timeOfDay = "Morning",
            pendingItems = pending,
            todayDateKey = "2026-11-14"
        )
        assertEquals(com.example.data.awareness.NotificationPostResult.PERMISSION_REQUIRED, deniedResult)

        // Grant permission and verify notification is posted
        shadowApp.grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val grantedResult = com.example.data.awareness.NotificationHelper.showSadhanaPendingNotification(
            context = context,
            timeOfDay = "Morning",
            pendingItems = pending,
            todayDateKey = "2026-11-14"
        )
        assertEquals(com.example.data.awareness.NotificationPostResult.SENT, grantedResult)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val posted = org.robolectric.Shadows.shadowOf(notificationManager).allNotifications
        assertTrue("Notification should be posted to NotificationManager after grant", posted.isNotEmpty())
    }

    @Test
    fun `Book Reading stops on answered call, notifies once after call ends, and starts new timer on continue`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context as android.app.Application
        val shadowApp = org.robolectric.Shadows.shadowOf(app)
        shadowApp.grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)

        val prefs = AwarenessPreferences(context)
        val previousCallAwareness = prefs.isCallAwarenessEnabled
        prefs.isCallAwarenessEnabled = true
        prefs.clearInterruptedSession()

        val singletonDb = com.example.data.db.AppDatabase.getInstance(context)
        val singletonDao = singletonDb.activityDao()
        val singletonBookDao = singletonDb.bookDao()
        val singletonRepo = TrackerRepository(singletonDao, singletonBookDao)

        val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
        val today = dateFormat.format(java.util.Date())
        val bookId = singletonBookDao.insertBook(com.example.data.model.BookEntity(title = "Bhagavad Gita", status = BookStatus.READING))
        val sessionId = singletonRepo.startSession(
            activityType = "READING",
            subType = "READING",
            dateKey = today,
            bookId = bookId,
            bookTitle = "Bhagavad Gita"
        )

        try {
            // 1. Incoming call answered -> READING session must stop and save interrupted state
            com.example.data.awareness.CallAwarenessManager.handleCallStateChangedSuspend(
                context,
                android.telephony.TelephonyManager.CALL_STATE_OFFHOOK
            )
            val stoppedSession = singletonDao.getSessionById(sessionId)
            assertNotNull(stoppedSession)
            assertNotNull("Active READING session should stop when call is answered", stoppedSession?.endTimeMillis)
            assertFalse("Stopped READING session should no longer be running", stoppedSession?.isRunning == true)

            val interrupted = prefs.getInterruptedSession()
            assertNotNull("InterruptedSession should be saved in preferences", interrupted)
            assertEquals("Bhagavad Gita", interrupted?.bookTitle)
            assertFalse("Notification should not be marked sent before call ends", prefs.hasNotifiedInterruptedSession)

            // 2. Call ends -> sends single notification asking to continue Book Reading
            com.example.data.awareness.CallAwarenessManager.handleCallStateChangedSuspend(
                context,
                android.telephony.TelephonyManager.CALL_STATE_IDLE
            )
            assertTrue("Call-ended notification flag should be marked sent", prefs.hasNotifiedInterruptedSession)

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            val posted = org.robolectric.Shadows.shadowOf(notificationManager).allNotifications
            assertTrue("Continue Reading notification should be posted after call ends", posted.isNotEmpty())

            // 3. In-app ViewModel shows interruptedReadingSession and starts a new timer on continue
            val vm = com.example.ui.viewmodel.DailyTrackerViewModel(
                singletonRepo,
                com.example.data.prefs.LayoutPreferences(context),
                awarenessPreferences = prefs
            )
            assertNotNull("ViewModel should expose interrupted reading session", vm.interruptedReadingSession.value)

            vm.continueInterruptedReadingSession(context)
            var newActiveReading = singletonDao.getActiveSessionsOnce().firstOrNull { it.activityType == "READING" }
            var attempts = 0
            while (newActiveReading == null && attempts < 80) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                kotlinx.coroutines.delay(50)
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                newActiveReading = singletonDao.getActiveSessionsOnce().firstOrNull { it.activityType == "READING" }
                attempts++
            }

            assertNull("Interrupted notice should clear after continuing", vm.interruptedReadingSession.value)
            assertNotNull("Continuing should start a NEW running reading session", newActiveReading)
            assertTrue("New session ID should differ from the stopped session", newActiveReading!!.id != sessionId)
            assertEquals("Bhagavad Gita", newActiveReading.bookTitle)
        } finally {
            singletonDao.getActiveSessionsOnce().filter { it.activityType == "READING" }.forEach {
                singletonDao.deleteSessionById(it.id)
            }
            singletonDao.deleteSessionById(sessionId)
            singletonBookDao.deleteBookById(bookId)
            prefs.clearInterruptedSession()
            prefs.isCallAwarenessEnabled = previousCallAwareness
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
        }
    }

    @Test
    fun `GoogleDrivePlaylistHelper extracts Drive IDs and parses public embedded folder HTML`() {
        assertEquals(
            "1AbCdEfGhIjKlMnOpQrStUvWxYz",
            com.example.util.GoogleDrivePlaylistHelper.extractDriveId(
                "https://drive.google.com/drive/folders/1AbCdEfGhIjKlMnOpQrStUvWxYz?usp=sharing"
            )
        )
        assertEquals(
            "1FolderWithUserIndex999",
            com.example.util.GoogleDrivePlaylistHelper.extractDriveId(
                "https://drive.google.com/drive/u/2/folders/1FolderWithUserIndex999"
            )
        )
        assertEquals(
            "1OpenParamId1234567",
            com.example.util.GoogleDrivePlaylistHelper.extractDriveId(
                "https://drive.google.com/open?id=1OpenParamId1234567"
            )
        )
        assertEquals(
            "1FileIdAbcDef123456",
            com.example.util.GoogleDrivePlaylistHelper.extractDriveId(
                "https://drive.google.com/file/d/1FileIdAbcDef123456/view?usp=drive_link"
            )
        )
        assertNull(com.example.util.GoogleDrivePlaylistHelper.extractDriveId("https://youtube.com/watch?v=12345678901"))

        val sampleHtml = """
            <html><head><title>Japa Inspiration Series - Google Drive</title></head>
            <body>
              <div class="flip-entry" id="entry-fileAAA111">
                <a href="https://drive.google.com/file/d/fileAAA111/view">
                  <div class="flip-entry-title">01 - Attentive Chanting.mp4</div>
                </a>
              </div>
              <div class="flip-entry" id="entry-fileBBB222">
                <a href="https://drive.google.com/file/d/fileBBB222/view">
                  <div class="flip-entry-title">02 - Offense-Free Japa.mp4</div>
                </a>
              </div>
            </body></html>
        """.trimIndent()

        val parsed = com.example.util.GoogleDrivePlaylistHelper.parseDriveFolderHtml(sampleHtml, "folderRoot1")
        assertTrue(parsed.isSuccess)
        assertEquals("Japa Inspiration Series", parsed.title)
        assertEquals(2, parsed.totalVideos)
        assertEquals(2, parsed.entries.size)
        assertEquals("fileAAA111", parsed.entries[0].fileId)
        assertEquals("01 - Attentive Chanting.mp4", parsed.entries[0].title)
        assertEquals("fileBBB222", parsed.entries[1].fileId)
        assertEquals(
            "https://drive.google.com/file/d/fileBBB222/view",
            com.example.util.GoogleDrivePlaylistHelper.buildDriveOpenUrl(
                "https://drive.google.com/drive/folders/folderRoot1",
                parsed.entries[1].fileId
            )
        )
    }

    @Test
    fun `Chanted 16 rounds and Lecture toggles persist per day and never alter playlist video selection`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AwarenessPreferences(context)
        prefs.clearChantedPlaylists()
        prefs.clearLecturePlaylist()

        val layoutPrefs = com.example.data.prefs.LayoutPreferences(context)
        val vm = com.example.ui.viewmodel.DailyTrackerViewModel(
            repository = repository,
            layoutPreferences = layoutPrefs,
            awarenessPreferences = prefs
        )

        // Configure a Google Drive playlist for Chanted 16 rounds starting at Video #3
        val driveUrl = "https://drive.google.com/drive/folders/1DriveJapaFolderXYZ?usp=sharing"
        vm.configureChantedPlaylist(
            url = driveUrl,
            playlistId = "1DriveJapaFolderXYZ",
            title = "Japa Talks",
            startIndex = 3,
            totalVideos = 20,
            currentVideoId = "file03",
            currentVideoTitle = "Day 3 Talk"
        )
        assertEquals("1DriveJapaFolderXYZ", vm.chantedPlaylistId.value)
        assertEquals(3, vm.chantedCurrentVideoIndex.value)
        assertTrue("Lecture playlists must stay isolated from Chanted Drive playlists", vm.lecturePlaylists.value.isEmpty())

        // Configure a YouTube playlist for Prabhupada Lectures starting at Video #5
        vm.configureLecturePlaylist(
            url = "https://www.youtube.com/playlist?list=PLLectureTest123",
            playlistId = "PLLectureTest123",
            title = "SB Lectures",
            startIndex = 5,
            totalVideos = 30,
            currentVideoId = "vid05",
            currentVideoTitle = "Lecture #5"
        )
        assertEquals(5, vm.lectureCurrentVideoIndex.value)

        // Toggling Chanted 16 rounds YES/NO and Lecture watched YES/NO must NOT change playlist video index
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
        vm.toggleChanted16Rounds(true)
        vm.toggleLectureWatched(true)
        var summaryAfterYes = repository.observeDailySummary(today).first()
        var attempts = 0
        while ((summaryAfterYes?.chanted16Rounds != true || summaryAfterYes.prabhupadaLectureWatched != true) && attempts < 80) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            kotlinx.coroutines.delay(50)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            summaryAfterYes = repository.observeDailySummary(today).first()
            attempts++
        }

        assertNotNull(summaryAfterYes)
        assertTrue("chanted16Rounds should be true after toggling Yes", summaryAfterYes!!.chanted16Rounds)
        assertTrue("prabhupadaLectureWatched should be true after toggling Yes", summaryAfterYes.prabhupadaLectureWatched)
        assertEquals("Chanted playlist video must remain unchanged at #3", 3, vm.chantedCurrentVideoIndex.value)
        assertEquals("Lecture playlist video must remain unchanged at #5", 5, vm.lectureCurrentVideoIndex.value)

        // Toggling OFF must also keep playlist video selection unchanged
        vm.toggleChanted16Rounds(false)
        vm.toggleLectureWatched(false)
        var summaryAfterNo = repository.observeDailySummary(today).first()
        attempts = 0
        while ((summaryAfterNo?.chanted16Rounds != false || summaryAfterNo.prabhupadaLectureWatched != false) && attempts < 80) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            kotlinx.coroutines.delay(50)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            summaryAfterNo = repository.observeDailySummary(today).first()
            attempts++
        }

        assertFalse("chanted16Rounds should be false after toggling No", summaryAfterNo!!.chanted16Rounds)
        assertFalse("prabhupadaLectureWatched should be false after toggling No", summaryAfterNo.prabhupadaLectureWatched)
        assertEquals("Chanted playlist video must stay unchanged at #3", 3, vm.chantedCurrentVideoIndex.value)
        assertEquals("Lecture playlist video must stay unchanged at #5", 5, vm.lectureCurrentVideoIndex.value)

        // Manual increment/decrement still works independently
        vm.incrementChantedVideoIndex()
        vm.incrementLectureVideoIndex()
        assertEquals(4, vm.chantedCurrentVideoIndex.value)
        assertEquals(6, vm.lectureCurrentVideoIndex.value)
        vm.decrementChantedVideoIndex()
        vm.decrementLectureVideoIndex()
        assertEquals(3, vm.chantedCurrentVideoIndex.value)
        assertEquals(5, vm.lectureCurrentVideoIndex.value)

        // Verify Sheets export includes Chanted 16 Rounds column/status
        val syncService = com.example.data.sheets.GoogleSheetsSyncService(context)
        val records = syncService.buildDailyExportRecords(
            allSummaries = listOf(DailySummary(dateKey = "2026-11-15", chanted16Rounds = true)),
            allSessions = emptyList(),
            allToggleItems = emptyList(),
            allCompletions = emptyList()
        )
        assertEquals(1, records.size)
        assertTrue(records[0].chanted16Rounds)
        assertEquals(1, records[0].chantedNumeric)
    }

    @Test
    fun `resolveEffectiveSleepStatus suppresses missing banner when Tracked Sleep has NIGHT_SLEEP even if DailySummary times are null`() {
        val bedCal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 13, 22, 15, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val wakeCal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 14, 5, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val nightSleepSession = ActivitySession(
            id = 10L,
            dateKey = "2026-11-14",
            activityType = "SLEEP",
            subType = "NIGHT_SLEEP",
            startTimeMillis = bedCal.timeInMillis,
            endTimeMillis = wakeCal.timeInMillis,
            durationMinutes = 405L
        )

        // Simulate Second Device where activity_sessions synced NIGHT_SLEEP,
        // while DailySummary has bedTimePreviousNight=null & wakeUpTime=null
        val statusWithNullSummary = com.example.ui.components.resolveEffectiveSleepStatus(
            sessions = listOf(nightSleepSession),
            dailySummary = DailySummary(dateKey = "2026-11-14", notes = "Carried note", bedTimePreviousNight = null, wakeUpTime = null),
            activeSleepSession = null,
            isCurrentDay = true
        )
        assertFalse("Bedtime should not be missing when NIGHT_SLEEP session exists", statusWithNullSummary.isBedMissing)
        assertFalse("Wake time should not be missing when completed NIGHT_SLEEP session exists", statusWithNullSummary.isWakeMissing)
        assertFalse("Sleep Details Missing banner must NOT display when Yesterday Night Sleep is in Tracked Sleep", statusWithNullSummary.isAnySleepTimeMissing)

        // Verify daytime nap alone does NOT hide missing night sleep prompt
        val napOnlySession = ActivitySession(
            id = 11L,
            dateKey = "2026-11-14",
            activityType = "SLEEP",
            subType = "DAY_NAP",
            startTimeMillis = wakeCal.timeInMillis + 3600_000L * 8,
            endTimeMillis = wakeCal.timeInMillis + 3600_000L * 8 + 1800_000L,
            durationMinutes = 30L
        )
        val statusWithNapOnly = com.example.ui.components.resolveEffectiveSleepStatus(
            sessions = listOf(napOnlySession),
            dailySummary = DailySummary(dateKey = "2026-11-14", bedTimePreviousNight = null, wakeUpTime = null),
            activeSleepSession = null,
            isCurrentDay = true
        )
        assertTrue("Night sleep banner should still appear when only a daytime nap is logged", statusWithNapOnly.isAnySleepTimeMissing)
    }

    @Test
    fun `FirestoreSyncRepository mergeDailySummary and buildDailySummaryPayload protect multi-device sleep times`() {
        // 1. Non-sleep update payload must omit null sleep times so Device 2 never wipes Device 1's Firestore sleep fields
        val device2LocalSummary = DailySummary(
            dateKey = "2026-11-14",
            notes = "Carried forward note",
            bedTimePreviousNight = null,
            wakeUpTime = null,
            updatedAtMillis = 2000L
        )
        val nonSleepPayload = com.example.data.firestore.FirestoreSyncRepository.buildDailySummaryPayload(
            summary = device2LocalSummary,
            includeNullSleepTimes = false
        )
        assertFalse("Non-sleep summary payload must omit null bedTimePreviousNight", nonSleepPayload.containsKey("bedTimePreviousNight"))
        assertFalse("Non-sleep summary payload must omit null wakeUpTime", nonSleepPayload.containsKey("wakeUpTime"))

        // Explicit deletion payload includes nulls intentionally
        val deletePayload = com.example.data.firestore.FirestoreSyncRepository.buildDailySummaryPayload(
            summary = device2LocalSummary,
            includeNullSleepTimes = true
        )
        assertTrue(deletePayload.containsKey("bedTimePreviousNight"))
        assertTrue(deletePayload.containsKey("wakeUpTime"))

        // 2. Device 2 has newer updatedAtMillis (e.g., carry-forward notes or toggle) with null sleep fields;
        //    Device 1 remote summary has earlier updatedAtMillis with logged sleep times -> merge must keep remote sleep times!
        val device1RemoteSummary = DailySummary(
            dateKey = "2026-11-14",
            bedTimePreviousNight = "10:15 PM",
            wakeUpTime = "04:45 AM",
            prabhupadaLectureWatched = true,
            notes = "",
            updatedAtMillis = 1000L
        )
        val merged = com.example.data.firestore.FirestoreSyncRepository.mergeDailySummary(
            local = device2LocalSummary,
            remote = device1RemoteSummary,
            nightSleepForDate = null
        )
        assertEquals("10:15 PM", merged.bedTimePreviousNight)
        assertEquals("04:45 AM", merged.wakeUpTime)
        assertEquals("Carried forward note", merged.notes)
    }

    @Test
    fun `FirestoreSyncRepository per-field merge and partial payload preserve chanted16Rounds across devices`() = runBlocking {
        // 1. Targeted CHANTED payload writes only chanting fields and never overwrites lecture/maya/notes/sleep
        val chantingSummary = DailySummary(
            dateKey = "2026-11-26",
            chanted16Rounds = true,
            chanted16RoundsUpdatedAtMillis = 1000L,
            updatedAtMillis = 1000L
        )
        val targetedPayload = com.example.data.firestore.FirestoreSyncRepository.buildDailySummaryPayload(
            summary = chantingSummary,
            fields = setOf(com.example.data.firestore.SummaryField.CHANTED)
        )
        assertEquals(true, targetedPayload["chanted16Rounds"])
        assertEquals(1000L, targetedPayload["chanted16RoundsUpdatedAtMillis"])
        assertFalse(targetedPayload.containsKey("prabhupadaLectureWatched"))
        assertFalse(targetedPayload.containsKey("strongMayaAttack"))
        assertFalse(targetedPayload.containsKey("notes"))
        assertFalse(targetedPayload.containsKey("wakeUpTime"))
        assertFalse(targetedPayload.containsKey("bedTimePreviousNight"))

        // 2. Device B logged wake-up & notes AFTER Device A chanted (local updatedAtMillis = 5000L > remote 1000L),
        //    but Device B never touched chanting (chanted16RoundsUpdatedAtMillis = 0L).
        //    Device B must receive chanted16Rounds = true from Device A and must NOT overwrite Firestore with false!
        val deviceBLocal = DailySummary(
            dateKey = "2026-11-26",
            chanted16Rounds = false,
            chanted16RoundsUpdatedAtMillis = 0L,
            wakeUpTime = "06:30 AM",
            notes = "Morning reflection",
            sleepTimesUpdatedAtMillis = 5000L,
            notesUpdatedAtMillis = 5000L,
            updatedAtMillis = 5000L
        )
        val deviceARemote = DailySummary(
            dateKey = "2026-11-26",
            chanted16Rounds = true,
            chanted16RoundsUpdatedAtMillis = 1000L,
            updatedAtMillis = 1000L
        )
        val mergedOnB = com.example.data.firestore.FirestoreSyncRepository.mergeDailySummary(
            local = deviceBLocal,
            remote = deviceARemote,
            nightSleepForDate = null
        )
        assertTrue("Device B must reflect Device A's chanted16Rounds = true", mergedOnB.chanted16Rounds)
        assertEquals(1000L, mergedOnB.chanted16RoundsUpdatedAtMillis)
        assertEquals("06:30 AM", mergedOnB.wakeUpTime)
        assertEquals("Morning reflection", mergedOnB.notes)

        // Incremental upload from Device B before merge must NOT include chanted16Rounds = false
        val incrementalUploadFromB = com.example.data.firestore.FirestoreSyncRepository.buildIncrementalSummaryUploadPayload(
            local = deviceBLocal,
            remote = deviceARemote
        )
        assertNotNull(incrementalUploadFromB)
        assertFalse(incrementalUploadFromB!!.containsKey("chanted16Rounds"))
        assertEquals("06:30 AM", incrementalUploadFromB["wakeUpTime"])
        assertEquals("Morning reflection", incrementalUploadFromB["notes"])

        // 3. Explicit toggle back to false on Device A (chanted16RoundsUpdatedAtMillis = 8000L) syncs to Device B
        val remoteToggledOff = deviceARemote.copy(
            chanted16Rounds = false,
            chanted16RoundsUpdatedAtMillis = 8000L,
            updatedAtMillis = 8000L
        )
        val mergedAfterOff = com.example.data.firestore.FirestoreSyncRepository.mergeDailySummary(
            local = mergedOnB,
            remote = remoteToggledOff,
            nightSleepForDate = null
        )
        assertFalse("Explicit toggle off with newer timestamp should propagate", mergedAfterOff.chanted16Rounds)

        // 4. Repository setChanted16Rounds records per-field timestamp
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = TrackerRepository(db.activityDao(), db.bookDao())
            repo.setChanted16Rounds("2026-11-26", true)
            val saved = db.activityDao().getDailySummaryOnce("2026-11-26")
            assertNotNull(saved)
            assertTrue(saved!!.chanted16Rounds)
            assertTrue(saved.chanted16RoundsUpdatedAtMillis > 0L)
        } finally {
            db.close()
        }
    }

    @Test
    fun `PlaylistSourceHelper parses and detects both YouTube and Google Drive playlists generically`() {
        // 1. YouTube playlist URLs & IDs
        val ytPlaylist = com.example.util.PlaylistSourceHelper.parsePlaylistInput(
            "https://www.youtube.com/playlist?list=PLabcdef1234567890"
        )
        assertNotNull(ytPlaylist)
        assertEquals(com.example.util.PlaylistSource.YOUTUBE, ytPlaylist!!.source)
        assertEquals("PLabcdef1234567890", ytPlaylist.playlistId)

        val ytWatchWithList = com.example.util.PlaylistSourceHelper.parsePlaylistInput(
            "https://youtu.be/dQw4w9WgXcQ?list=PLxyz987654321"
        )
        assertNotNull(ytWatchWithList)
        assertEquals(com.example.util.PlaylistSource.YOUTUBE, ytWatchWithList!!.source)
        assertEquals("PLxyz987654321", ytWatchWithList.playlistId)

        val ytRawId = com.example.util.PlaylistSourceHelper.parsePlaylistInput("  PLRawPlaylistId12345  ")
        assertNotNull(ytRawId)
        assertEquals(com.example.util.PlaylistSource.YOUTUBE, ytRawId!!.source)
        assertEquals("PLRawPlaylistId12345", ytRawId.playlistId)
        assertEquals("https://www.youtube.com/playlist?list=PLRawPlaylistId12345", ytRawId.normalizedUrl)

        // Plain YouTube video link without list= should be rejected
        assertNull(com.example.util.PlaylistSourceHelper.parsePlaylistInput("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(com.example.util.PlaylistSourceHelper.parsePlaylistInput("https://youtu.be/dQw4w9WgXcQ"))

        // 2. Google Drive folder, file, and raw IDs
        val driveFolder = com.example.util.PlaylistSourceHelper.parsePlaylistInput(
            "https://drive.google.com/drive/folders/1DriveFolderAbcDefGhIjK?usp=sharing"
        )
        assertNotNull(driveFolder)
        assertEquals(com.example.util.PlaylistSource.GOOGLE_DRIVE, driveFolder!!.source)
        assertEquals("1DriveFolderAbcDefGhIjK", driveFolder.playlistId)

        val driveFile = com.example.util.PlaylistSourceHelper.parsePlaylistInput(
            "https://drive.google.com/file/d/1DriveFileAbcDefGhIjK/view?usp=drive_link"
        )
        assertNotNull(driveFile)
        assertEquals(com.example.util.PlaylistSource.GOOGLE_DRIVE, driveFile!!.source)
        assertEquals("1DriveFileAbcDefGhIjK", driveFile.playlistId)

        val driveRawId = com.example.util.PlaylistSourceHelper.parsePlaylistInput("1DriveRawFolderId12345678")
        assertNotNull(driveRawId)
        assertEquals(com.example.util.PlaylistSource.GOOGLE_DRIVE, driveRawId!!.source)
        assertEquals("1DriveRawFolderId12345678", driveRawId.playlistId)
        assertEquals("https://drive.google.com/drive/folders/1DriveRawFolderId12345678", driveRawId.normalizedUrl)

        // 3. detectSource accuracy
        assertEquals(
            com.example.util.PlaylistSource.GOOGLE_DRIVE,
            com.example.util.PlaylistSourceHelper.detectSource(
                "https://drive.google.com/drive/folders/1FolderId12345678",
                "1FolderId12345678"
            )
        )
        assertEquals(
            com.example.util.PlaylistSource.YOUTUBE,
            com.example.util.PlaylistSourceHelper.detectSource(
                "https://www.youtube.com/playlist?list=PL1234567890",
                "PL1234567890"
            )
        )

        // Blank / unsupported inputs
        assertNull(com.example.util.PlaylistSourceHelper.parsePlaylistInput(""))
        assertNull(com.example.util.PlaylistSourceHelper.parsePlaylistInput("https://example.com/videos"))
    }

    @Test
    fun `All dashboard sections accept and mix both YouTube and Google Drive playlists`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AwarenessPreferences(context)
        prefs.clearLecturePlaylist()
        prefs.clearMayaPlaylists()
        prefs.clearChantedPlaylists()

        val vm = com.example.ui.viewmodel.DailyTrackerViewModel(
            repository = repository,
            layoutPreferences = com.example.data.prefs.LayoutPreferences(context),
            awarenessPreferences = prefs
        )

        try {
            // Prabhupada Lectures: add both a YouTube playlist AND a Google Drive folder
            vm.configureLecturePlaylist(
                url = "https://www.youtube.com/playlist?list=PLLectureYouTube123",
                playlistId = "PLLectureYouTube123",
                title = "BG Lectures YT",
                startIndex = 2,
                totalVideos = 50
            )
            vm.configureLecturePlaylist(
                url = "https://drive.google.com/drive/folders/1LectureDriveFolderXYZ",
                playlistId = "1LectureDriveFolderXYZ",
                title = "SB Class Drive",
                startIndex = 5,
                totalVideos = 30
            )
            assertEquals(2, vm.lecturePlaylists.value.size)
            assertEquals("1LectureDriveFolderXYZ", vm.lecturePlaylistId.value)
            assertEquals(
                com.example.util.PlaylistSource.GOOGLE_DRIVE,
                com.example.util.PlaylistSourceHelper.detectSource(vm.lecturePlaylistUrl.value, vm.lecturePlaylistId.value)
            )

            // Chanted 16 rounds: add a YouTube playlist alongside a Drive folder
            vm.configureChantedPlaylist(
                url = "https://drive.google.com/drive/folders/1JapaDriveFolder123",
                playlistId = "1JapaDriveFolder123",
                title = "Japa Drive",
                startIndex = 1,
                totalVideos = 12
            )
            vm.configureChantedPlaylist(
                url = "https://www.youtube.com/playlist?list=PLChantingYT999",
                playlistId = "PLChantingYT999",
                title = "Kirtan & Japa YT",
                startIndex = 4,
                totalVideos = 25
            )
            assertEquals(2, vm.chantedPlaylists.value.size)
            assertEquals("PLChantingYT999", vm.chantedPlaylistId.value)
            assertEquals(
                com.example.util.PlaylistSource.YOUTUBE,
                com.example.util.PlaylistSourceHelper.detectSource(vm.chantedPlaylistUrl.value, vm.chantedPlaylistId.value)
            )

            // Strong Maya Attack: add a Google Drive shelter link
            vm.configureMayaPlaylist(
                url = "https://drive.google.com/drive/folders/1MayaDriveShelter777",
                playlistId = "1MayaDriveShelter777",
                title = "Emergency Maya Drive",
                startIndex = 1,
                totalVideos = 10
            )
            assertEquals("1MayaDriveShelter777", vm.mayaPlaylistId.value)
            assertEquals(
                com.example.util.PlaylistSource.GOOGLE_DRIVE,
                com.example.util.PlaylistSourceHelper.detectSource(vm.mayaPlaylistUrl.value, vm.mayaPlaylistId.value)
            )
        } finally {
            prefs.clearLecturePlaylist()
            prefs.clearMayaPlaylists()
            prefs.clearChantedPlaylists()
        }
    }

    @Test
    fun `Share Today Sadhana Card defaults to bottom across updates unless manually moved`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val layoutPrefs = com.example.data.prefs.LayoutPreferences(context)
        val rawSharedPrefs = context.getSharedPreferences("sadhana_layout_prefs", Context.MODE_PRIVATE)
        layoutPrefs.resetToDefault()

        try {
            // 1. Fresh default order has SHARE strictly at the bottom
            assertEquals(com.example.data.model.SectionType.SHARE, layoutPrefs.getSectionOrder().last())
            assertFalse(layoutPrefs.getSectionOrder().contains(com.example.data.model.SectionType.SHEETS))

            // 2. Legacy saved layout from before CHANTED_16_ROUNDS existed should NOT push SHARE above new cards
            rawSharedPrefs.edit()
                .putString("key_section_order", "SLEEP,TOGGLES,READING,LECTURE,MAYA_ATTACK,NOTES,SHEETS,SHARE")
                .remove("key_share_manually_moved")
                .commit()

            val migratedOrder = layoutPrefs.getSectionOrder()
            assertEquals(com.example.data.model.SectionType.SLEEP, migratedOrder.first())
            assertEquals(com.example.data.model.SectionType.SHARE, migratedOrder.last())
            assertTrue(migratedOrder.contains(com.example.data.model.SectionType.CHANTED_16_ROUNDS))
            assertFalse(layoutPrefs.isShareManuallyMoved())

            // 3. Manually moving SHARE up preserves its custom position across restarts
            val vm = com.example.ui.viewmodel.DailyTrackerViewModel(repository, layoutPrefs)
            val shareIdx = vm.sectionOrder.value.indexOf(com.example.data.model.SectionType.SHARE)
            assertEquals(vm.sectionOrder.value.lastIndex, shareIdx)

            vm.moveSection(shareIdx, shareIdx - 1)
            assertTrue(layoutPrefs.isShareManuallyMoved())
            assertEquals(shareIdx - 1, vm.sectionOrder.value.indexOf(com.example.data.model.SectionType.SHARE))

            val vmReloaded = com.example.ui.viewmodel.DailyTrackerViewModel(repository, layoutPrefs)
            assertEquals(shareIdx - 1, vmReloaded.sectionOrder.value.indexOf(com.example.data.model.SectionType.SHARE))

            // 4. Reset restores SHARE back to the bottom
            vmReloaded.resetSectionOrder()
            assertFalse(layoutPrefs.isShareManuallyMoved())
            assertEquals(com.example.data.model.SectionType.SHARE, vmReloaded.sectionOrder.value.last())
        } finally {
            layoutPrefs.resetToDefault()
        }
    }

    @Test
    fun `AnalyticsHelper supports adjustable durations, sleep pattern trends, midnight bedtime wrap, and checklist rates`() {
        val anchorCal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 16, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val anchorMillis = anchorCal.timeInMillis

        // 1. Duration resolution: 3D, 1W, 2W, 1M, Custom N days, Custom explicit dates (always excluding current day)
        val (keys3d, _) = com.example.ui.viewmodel.AnalyticsHelper.resolveDateRange(
            period = com.example.ui.viewmodel.PeriodFilter.THREE_DAYS,
            customRange = com.example.ui.viewmodel.CustomDateRange(),
            existingDateKeys = emptyList(),
            nowMillis = anchorMillis
        )
        assertEquals(listOf("2026-11-13", "2026-11-14", "2026-11-15"), keys3d)

        val (keys7d, _) = com.example.ui.viewmodel.AnalyticsHelper.resolveDateRange(
            period = com.example.ui.viewmodel.PeriodFilter.THIS_WEEK,
            customRange = com.example.ui.viewmodel.CustomDateRange(),
            existingDateKeys = emptyList(),
            nowMillis = anchorMillis
        )
        assertEquals(7, keys7d.size)
        assertEquals("2026-11-15", keys7d.last())

        val (keys30d, _) = com.example.ui.viewmodel.AnalyticsHelper.resolveDateRange(
            period = com.example.ui.viewmodel.PeriodFilter.THIS_MONTH,
            customRange = com.example.ui.viewmodel.CustomDateRange(),
            existingDateKeys = emptyList(),
            nowMillis = anchorMillis
        )
        assertEquals(30, keys30d.size)
        assertEquals("2026-11-15", keys30d.last())

        val (keysCustom5d, _) = com.example.ui.viewmodel.AnalyticsHelper.resolveDateRange(
            period = com.example.ui.viewmodel.PeriodFilter.CUSTOM,
            customRange = com.example.ui.viewmodel.CustomDateRange(lastNDays = 5),
            existingDateKeys = emptyList(),
            nowMillis = anchorMillis
        )
        assertEquals(5, keysCustom5d.size)
        assertEquals("2026-11-11", keysCustom5d.first())
        assertEquals("2026-11-15", keysCustom5d.last())

        val (keysCustomRange, _) = com.example.ui.viewmodel.AnalyticsHelper.resolveDateRange(
            period = com.example.ui.viewmodel.PeriodFilter.CUSTOM,
            customRange = com.example.ui.viewmodel.CustomDateRange(
                startDateKey = "2026-11-10",
                endDateKey = "2026-11-13"
            ),
            existingDateKeys = emptyList(),
            nowMillis = anchorMillis
        )
        assertEquals(listOf("2026-11-10", "2026-11-11", "2026-11-12", "2026-11-13"), keysCustomRange)

        // 2. Anchor today on Nov 17 so Nov 14..16 are previous 3 days; seed extreme today (Nov 17) data to prove it is ignored
        val nextDayCal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 17, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val nextDayMillis = nextDayCal.timeInMillis

        val sessions = listOf(
            ActivitySession(dateKey = "2026-11-14", activityType = "SLEEP", subType = "NIGHT_SLEEP", durationMinutes = 330),
            ActivitySession(dateKey = "2026-11-15", activityType = "SLEEP", subType = "NIGHT_SLEEP", durationMinutes = 390),
            ActivitySession(dateKey = "2026-11-16", activityType = "SLEEP", subType = "NIGHT_SLEEP", durationMinutes = 420),
            ActivitySession(dateKey = "2026-11-16", activityType = "SLEEP", subType = "DAY_NAP", durationMinutes = 30),
            ActivitySession(dateKey = "2026-11-14", activityType = "READING", subType = "READING", durationMinutes = 60),
            ActivitySession(dateKey = "2026-11-15", activityType = "READING", subType = "READING", durationMinutes = 40),
            ActivitySession(dateKey = "2026-11-16", activityType = "READING", subType = "READING", durationMinutes = 20),
            // Current day (Nov 17) reading/sleep must NOT be included in 3D trends or totals
            ActivitySession(dateKey = "2026-11-17", activityType = "READING", subType = "READING", durationMinutes = 240),
            ActivitySession(dateKey = "2026-11-17", activityType = "SLEEP", subType = "NIGHT_SLEEP", durationMinutes = 60)
        )
        val summaries = listOf(
            DailySummary(
                dateKey = "2026-11-14",
                bedTimePreviousNight = "10:00 PM",
                wakeUpTime = "04:00 AM",
                chanted16Rounds = true,
                prabhupadaLectureWatched = true
            ),
            DailySummary(
                dateKey = "2026-11-15",
                bedTimePreviousNight = "11:15 PM",
                wakeUpTime = "04:30 AM",
                chanted16Rounds = true,
                prabhupadaLectureWatched = true
            ),
            DailySummary(
                dateKey = "2026-11-16",
                bedTimePreviousNight = "12:30 AM",
                wakeUpTime = "05:00 AM",
                chanted16Rounds = true,
                prabhupadaLectureWatched = true,
                strongMayaAttack = true
            ),
            // Today (Nov 17) unchecked toggles must NOT wipe completed-day streaks
            DailySummary(
                dateKey = "2026-11-17",
                chanted16Rounds = false,
                prabhupadaLectureWatched = false
            )
        )
        val completions = listOf(
            com.example.data.model.DailyChecklistCompletion(dateKey = "2026-11-14", itemId = 1L, isCompleted = true),
            com.example.data.model.DailyChecklistCompletion(dateKey = "2026-11-15", itemId = 1L, isCompleted = true),
            com.example.data.model.DailyChecklistCompletion(dateKey = "2026-11-15", itemId = 2L, isCompleted = true),
            com.example.data.model.DailyChecklistCompletion(dateKey = "2026-11-16", itemId = 1L, isCompleted = true),
            com.example.data.model.DailyChecklistCompletion(dateKey = "2026-11-16", itemId = 2L, isCompleted = true)
        )

        val report3d = com.example.ui.viewmodel.AnalyticsHelper.buildConsolidatedReport(
            period = com.example.ui.viewmodel.PeriodFilter.THREE_DAYS,
            customRange = com.example.ui.viewmodel.CustomDateRange(),
            sessions = sessions,
            summaries = summaries,
            checklistTotalCount = 2,
            checklistCompletions = completions,
            nowMillis = nextDayMillis
        )

        assertEquals(3, report3d.totalDays)
        assertEquals(listOf("2026-11-14", "2026-11-15", "2026-11-16"), report3d.dailyItems.map { it.dateKey })
        assertEquals(120L, report3d.totalReadingMinutes)
        assertEquals(40.0, report3d.averageReadingMinutes, 0.01)
        assertEquals(3, report3d.currentChantingStreakDays)
        assertEquals(3, report3d.currentLectureStreakDays)
        assertEquals(com.example.ui.viewmodel.TrendDirection.INCREASING, report3d.sleepTrend.direction)
        assertEquals(com.example.ui.viewmodel.TrendDirection.DECREASING, report3d.readingTrend.direction)
        // 10:00 PM -> 12:30 AM is shifting LATER (+150m), not backwards
        assertEquals(com.example.ui.viewmodel.TrendDirection.INCREASING, report3d.bedtimeTrend.direction)
        assertTrue(report3d.bedtimeTrend.badgeLabel.startsWith("Later"))
        assertEquals(com.example.ui.viewmodel.TrendDirection.INCREASING, report3d.wakeTimeTrend.direction)
        assertTrue(report3d.wakeTimeTrend.badgeLabel.startsWith("Later"))
        assertEquals(com.example.ui.viewmodel.TrendDirection.INCREASING, report3d.checklistTrend.direction)

        // Night sleep vs nap split on Nov 16
        val day3 = report3d.dailyItems.last()
        assertEquals(420L, day3.nightSleepMinutes)
        assertEquals(30L, day3.napMinutes)
        assertEquals(450L, day3.sleepMinutes)
        assertEquals(100, day3.checklistPercent)
        assertEquals(50, report3d.dailyItems.first().checklistPercent)

        // 3. Steady sleep trend check when variation is < 15m across previous 3 days (Nov 13..15 when today is Nov 16)
        val steadySessions = listOf(
            ActivitySession(dateKey = "2026-11-13", activityType = "SLEEP", subType = "NIGHT_SLEEP", durationMinutes = 420),
            ActivitySession(dateKey = "2026-11-14", activityType = "SLEEP", subType = "NIGHT_SLEEP", durationMinutes = 425),
            ActivitySession(dateKey = "2026-11-15", activityType = "SLEEP", subType = "NIGHT_SLEEP", durationMinutes = 422),
            ActivitySession(dateKey = "2026-11-16", activityType = "SLEEP", subType = "NIGHT_SLEEP", durationMinutes = 120)
        )
        val steadyReport = com.example.ui.viewmodel.AnalyticsHelper.buildConsolidatedReport(
            period = com.example.ui.viewmodel.PeriodFilter.THREE_DAYS,
            customRange = com.example.ui.viewmodel.CustomDateRange(),
            sessions = steadySessions,
            summaries = emptyList(),
            checklistTotalCount = 0,
            checklistCompletions = emptyList(),
            nowMillis = anchorMillis
        )
        assertEquals(com.example.ui.viewmodel.TrendDirection.STEADY, steadyReport.sleepTrend.direction)
    }

    @Test
    fun `AnalyticsHelper 5-tick Y-axis scale calculators and compact labels produce clean evenly spaced ticks`() {
        // Sleep 7h -> 5 ticks at 2h intervals: 8h, 6h, 4h, 2h, 0h
        val sleepScale8h = com.example.ui.viewmodel.AnalyticsHelper.computeZeroBased5TickScale(
            peakValue = 420L,
            candidateSteps = listOf(120, 180, 240, 300, 360),
            formatLabel = { "${it / 60}h" }
        )
        assertEquals(listOf("8h", "6h", "4h", "2h", "0h"), sleepScale8h.labelsTopToBottom)
        assertEquals(480f, sleepScale8h.maxValue, 0.01f)

        // Sleep 9.5h -> 5 ticks at 3h intervals: 12h, 9h, 6h, 3h, 0h
        val sleepScale12h = com.example.ui.viewmodel.AnalyticsHelper.computeZeroBased5TickScale(
            peakValue = 570L,
            candidateSteps = listOf(120, 180, 240, 300, 360),
            formatLabel = { "${it / 60}h" }
        )
        assertEquals(listOf("12h", "9h", "6h", "3h", "0h"), sleepScale12h.labelsTopToBottom)

        // Reading 45m -> 5 ticks: 60m, 45m, 30m, 15m, 0m
        val readScale = com.example.ui.viewmodel.AnalyticsHelper.computeZeroBased5TickScale(
            peakValue = 45L,
            candidateSteps = listOf(10, 15, 20, 25, 30, 45, 60, 90, 120),
            formatLabel = { "${it}m" }
        )
        assertEquals(listOf("60m", "45m", "30m", "15m", "0m"), readScale.labelsTopToBottom)

        // Wake-up times (4:15 AM to 5:35 AM) -> 5 ticks at 30m steps: 4a, 4:30a, 5a, 5:30a, 6a
        val wakeScale = com.example.ui.viewmodel.AnalyticsHelper.computeTimeWindow5TickScale(
            values = listOf(255, 335),
            defaultMin = 240,
            defaultMax = 480,
            hardMin = 120,
            hardMax = 780
        )
        assertEquals(listOf("4a", "4:30a", "5a", "5:30a", "6a"), wakeScale.labelsTopToBottom)

        // Bedtimes crossing midnight (10:15 PM = 1335, 12:30 AM = 1470) -> 5 ticks: 10p, 11p, 12a, 1a, 2a
        val bedScale = com.example.ui.viewmodel.AnalyticsHelper.computeTimeWindow5TickScale(
            values = listOf(1335, 1470),
            defaultMin = 1260,
            defaultMax = 1500,
            hardMin = 1080,
            hardMax = 1800
        )
        assertEquals(listOf("10p", "11p", "12a", "1a", "2a"), bedScale.labelsTopToBottom)

        assertEquals("7.5h", com.example.ui.viewmodel.AnalyticsHelper.formatCompactSleepValue(450L))
        assertEquals("6h", com.example.ui.viewmodel.AnalyticsHelper.formatCompactSleepValue(360L))
        assertEquals("45m", com.example.ui.viewmodel.AnalyticsHelper.formatCompactSleepValue(45L))
        assertEquals("4:30a", com.example.ui.viewmodel.AnalyticsHelper.formatCompactClockMinutes(270))
        assertEquals("10p", com.example.ui.viewmodel.AnalyticsHelper.formatCompactClockMinutes(1320))
    }

    @Test
    fun `AnalyticsHelper MayaAttackInsights computes global days since last attack, streaks, and trigger correlations`() {
        val anchorCal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 18, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val anchorMillis = anchorCal.timeInMillis

        // 1. No attacks logged across 4 tracked days
        val cleanSummaries = listOf(
            DailySummary(dateKey = "2026-11-15", chanted16Rounds = true, prabhupadaLectureWatched = true),
            DailySummary(dateKey = "2026-11-16", chanted16Rounds = true, prabhupadaLectureWatched = true),
            DailySummary(dateKey = "2026-11-17", chanted16Rounds = true, prabhupadaLectureWatched = true),
            DailySummary(dateKey = "2026-11-18", chanted16Rounds = true, prabhupadaLectureWatched = true)
        )
        val cleanReport = com.example.ui.viewmodel.AnalyticsHelper.buildConsolidatedReport(
            period = com.example.ui.viewmodel.PeriodFilter.THREE_DAYS,
            customRange = com.example.ui.viewmodel.CustomDateRange(),
            sessions = emptyList(),
            summaries = cleanSummaries,
            checklistTotalCount = 0,
            checklistCompletions = emptyList(),
            nowMillis = anchorMillis
        )
        assertNull(cleanReport.mayaInsights.daysSinceLastAttack)
        assertNull(cleanReport.mayaInsights.lastAttackDateKey)
        assertEquals(4, cleanReport.mayaInsights.currentCleanStreakDays)
        assertEquals(4, cleanReport.mayaInsights.longestCleanStreakDays)
        assertEquals(0, cleanReport.mayaInsights.totalAttacksAllTime)
        assertEquals(listOf(1, 2, 3), cleanReport.dailyItems.map { it.mayaCleanStreakDays })

        // 2. Attack 8 days ago (Nov 10) + earlier attack (Nov 4) while viewing 3D window (Nov 15..17, excluding today Nov 18)
        val attackSummaries = listOf(
            DailySummary(dateKey = "2026-11-01", chanted16Rounds = true, prabhupadaLectureWatched = true),
            DailySummary(dateKey = "2026-11-04", chanted16Rounds = false, prabhupadaLectureWatched = false, strongMayaAttack = true),
            DailySummary(dateKey = "2026-11-10", chanted16Rounds = false, prabhupadaLectureWatched = true, strongMayaAttack = true),
            DailySummary(dateKey = "2026-11-18", chanted16Rounds = true, prabhupadaLectureWatched = true)
        )
        val attackSessions = listOf(
            // Nov 4 has 5h sleep (<6h); Nov 10 has no sleep logged (should NOT count toward loggedSleep)
            ActivitySession(dateKey = "2026-11-04", activityType = "SLEEP", subType = "NIGHT_SLEEP", durationMinutes = 300L)
        )
        val attackReport3d = com.example.ui.viewmodel.AnalyticsHelper.buildConsolidatedReport(
            period = com.example.ui.viewmodel.PeriodFilter.THREE_DAYS,
            customRange = com.example.ui.viewmodel.CustomDateRange(),
            sessions = attackSessions,
            summaries = attackSummaries,
            checklistTotalCount = 0,
            checklistCompletions = emptyList(),
            nowMillis = anchorMillis
        )
        assertEquals(8, attackReport3d.mayaInsights.daysSinceLastAttack)
        assertEquals("2026-11-10", attackReport3d.mayaInsights.lastAttackDateKey)
        assertEquals(8, attackReport3d.mayaInsights.currentCleanStreakDays)
        // Nov 11..18 = 8 days > Nov 5..9 = 5 days
        assertEquals(8, attackReport3d.mayaInsights.longestCleanStreakDays)
        assertEquals(2, attackReport3d.mayaInsights.totalAttacksAllTime)
        assertEquals(0, attackReport3d.mayaInsights.attacksInPeriod)
        assertEquals(100, attackReport3d.mayaInsights.cleanRatePercentInPeriod)
        assertEquals(2, attackReport3d.mayaInsights.attacksWithMissedChanting)
        assertEquals(1, attackReport3d.mayaInsights.attacksWithMissedLecture)
        assertEquals(1, attackReport3d.mayaInsights.attacksWithLoggedSleep)
        assertEquals(1, attackReport3d.mayaInsights.attacksWithShortSleep)
        assertEquals(listOf(5, 6, 7), attackReport3d.dailyItems.map { it.mayaCleanStreakDays })

        // 3. Attack yesterday (Nov 17) -> 1 day ago, "Yesterday"
        val yestReport = com.example.ui.viewmodel.AnalyticsHelper.buildConsolidatedReport(
            period = com.example.ui.viewmodel.PeriodFilter.THREE_DAYS,
            customRange = com.example.ui.viewmodel.CustomDateRange(),
            sessions = emptyList(),
            summaries = listOf(DailySummary(dateKey = "2026-11-17", strongMayaAttack = true)),
            checklistTotalCount = 0,
            checklistCompletions = emptyList(),
            nowMillis = anchorMillis
        )
        assertEquals(1, yestReport.mayaInsights.daysSinceLastAttack)
        assertEquals("Yesterday", yestReport.mayaInsights.lastAttackDisplay)
        assertEquals(1, yestReport.mayaInsights.currentCleanStreakDays)
        assertEquals(listOf(0, 0, 0), yestReport.dailyItems.map { it.mayaCleanStreakDays })
    }

    @Test
    fun `AnalyticsHelper sleep averages divide only by logged sleep days and handle zero logged days safely`() {
        val anchorCal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 10, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val anchorMillis = anchorCal.timeInMillis

        // 7-day window is Dec 3..Dec 9 (since anchor is Dec 10).
        // Log sleep on only 4 of 7 days (3 missed sleep days: Dec 7, Dec 8, Dec 9).
        val sessions = listOf(
            ActivitySession(dateKey = "2026-12-03", activityType = "SLEEP", subType = "NIGHT_SLEEP", durationMinutes = 420),
            ActivitySession(dateKey = "2026-12-04", activityType = "SLEEP", subType = "NIGHT_SLEEP", durationMinutes = 450),
            ActivitySession(dateKey = "2026-12-05", activityType = "SLEEP", subType = "NIGHT_SLEEP", durationMinutes = 420),
            ActivitySession(dateKey = "2026-12-05", activityType = "SLEEP", subType = "DAY_NAP", durationMinutes = 30),
            ActivitySession(dateKey = "2026-12-06", activityType = "SLEEP", subType = "NIGHT_SLEEP", durationMinutes = 420),
            ActivitySession(dateKey = "2026-12-06", activityType = "SLEEP", subType = "DAY_NAP", durationMinutes = 30),
            // Reading should still average across all 7 calendar days (70 / 7 = 10.0)
            ActivitySession(dateKey = "2026-12-03", activityType = "READING", subType = "READING", durationMinutes = 35),
            ActivitySession(dateKey = "2026-12-04", activityType = "READING", subType = "READING", durationMinutes = 35)
        )

        val partialReport = com.example.ui.viewmodel.AnalyticsHelper.buildConsolidatedReport(
            period = com.example.ui.viewmodel.PeriodFilter.THIS_WEEK,
            customRange = com.example.ui.viewmodel.CustomDateRange(),
            sessions = sessions,
            summaries = emptyList(),
            checklistTotalCount = 0,
            checklistCompletions = emptyList(),
            nowMillis = anchorMillis
        )

        assertEquals(7, partialReport.totalDays)
        assertEquals(4, partialReport.loggedSleepDays)
        assertEquals(1770L, partialReport.totalSleepMinutes)
        assertEquals(442.5, partialReport.averageSleepMinutes, 0.01)
        assertEquals(427.5, partialReport.averageNightSleepMinutes, 0.01)
        assertEquals(15.0, partialReport.averageNapMinutes, 0.01)
        assertEquals(
            partialReport.averageSleepMinutes,
            partialReport.averageNightSleepMinutes + partialReport.averageNapMinutes,
            0.01
        )
        assertEquals(10.0, partialReport.averageReadingMinutes, 0.01)

        // Zero logged sleep days should safely return 0.0 without NaN
        val emptyReport = com.example.ui.viewmodel.AnalyticsHelper.buildConsolidatedReport(
            period = com.example.ui.viewmodel.PeriodFilter.THIS_WEEK,
            customRange = com.example.ui.viewmodel.CustomDateRange(),
            sessions = emptyList(),
            summaries = emptyList(),
            checklistTotalCount = 0,
            checklistCompletions = emptyList(),
            nowMillis = anchorMillis
        )

        assertEquals(7, emptyReport.totalDays)
        assertEquals(0, emptyReport.loggedSleepDays)
        assertEquals(0.0, emptyReport.averageSleepMinutes, 0.001)
        assertEquals(0.0, emptyReport.averageNightSleepMinutes, 0.001)
        assertEquals(0.0, emptyReport.averageNapMinutes, 0.001)
    }

    @Test
    fun `AppThemeMode persists across LayoutPreferences and DailyTrackerViewModel instances`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = com.example.data.prefs.LayoutPreferences(context)
        prefs.saveAppThemeMode(com.example.data.model.AppThemeMode.DEFAULT)

        val vm1 = com.example.ui.viewmodel.DailyTrackerViewModel(repository, prefs)
        assertEquals(com.example.data.model.AppThemeMode.SYSTEM, vm1.themeMode.value)

        vm1.setThemeMode(com.example.data.model.AppThemeMode.LIGHT)
        assertEquals(com.example.data.model.AppThemeMode.LIGHT, vm1.themeMode.value)
        assertEquals(com.example.data.model.AppThemeMode.LIGHT, prefs.getAppThemeMode())

        val vm2 = com.example.ui.viewmodel.DailyTrackerViewModel(repository, prefs)
        assertEquals(com.example.data.model.AppThemeMode.LIGHT, vm2.themeMode.value)

        vm2.setThemeMode(com.example.data.model.AppThemeMode.DARK)
        assertEquals(com.example.data.model.AppThemeMode.DARK, prefs.getAppThemeMode())

        // Clean up back to default
        vm2.setThemeMode(com.example.data.model.AppThemeMode.SYSTEM)
        vm1.viewModelScope.cancel()
        vm2.viewModelScope.cancel()
    }

    @Test
    fun `DismissedMissedSleep dates persist across LayoutPreferences and DailyTrackerViewModel and clear when logged`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = com.example.data.prefs.LayoutPreferences(context)
        val day1 = "2026-12-07"
        val day2 = "2026-12-08"
        val day3 = "2026-12-09"
        val futureMissedDay = "2026-12-10"
        listOf(day1, day2, day3, futureMissedDay).forEach { prefs.clearDismissedMissedSleepDate(it) }

        val vm1 = com.example.ui.viewmodel.DailyTrackerViewModel(repository, prefs)
        vm1.dismissMissedSleepDate(day1)
        assertTrue(day1 in vm1.dismissedMissedSleepDates.value)
        assertTrue(day1 in prefs.getDismissedMissedSleepDates())

        vm1.dismissAllMissedSleepDates(listOf(day2, day3))
        assertTrue(setOf(day1, day2, day3).all { it in vm1.dismissedMissedSleepDates.value })

        // Simulate app restart with fresh ViewModel
        val vm2 = com.example.ui.viewmodel.DailyTrackerViewModel(repository, prefs)
        assertTrue(setOf(day1, day2, day3).all { it in vm2.dismissedMissedSleepDates.value })
        // Newly missed future day is not dismissed
        assertFalse(futureMissedDay in vm2.dismissedMissedSleepDates.value)

        // Logging retroactive sleep for a skipped date clears its dismissed flag
        val now = System.currentTimeMillis()
        vm2.recordRetroactiveSleep(
            dateKey = day1,
            bedTime = "10:00 PM",
            wakeTime = "05:00 AM",
            durationMinutes = 420L,
            startMillis = now - 420L * 60_000L,
            endMillis = now
        )
        assertFalse(day1 in vm2.dismissedMissedSleepDates.value)
        assertFalse(day1 in prefs.getDismissedMissedSleepDates())
        assertTrue(day2 in vm2.dismissedMissedSleepDates.value)

        listOf(day1, day2, day3, futureMissedDay).forEach { prefs.clearDismissedMissedSleepDate(it) }
        vm1.viewModelScope.cancel()
        vm2.viewModelScope.cancel()
    }

    @Test
    fun `HomeClockSettings persist across LayoutPreferences and DailyTrackerViewModel instances`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("sadhana_layout_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val prefs = com.example.data.prefs.LayoutPreferences(context)

        // Fresh unset preferences default to clock disabled and seconds disabled
        val freshSettings = prefs.getHomeClockSettings()
        assertFalse(freshSettings.isEnabled)
        assertFalse(freshSettings.showSeconds)
        assertEquals(com.example.data.model.HomeClockSettings(), freshSettings)

        val vm1 = com.example.ui.viewmodel.DailyTrackerViewModel(repository, prefs)
        assertEquals(com.example.data.model.HomeClockSettings(), vm1.homeClockSettings.value)

        // Enabling the clock leaves seconds disabled until manually enabled
        vm1.setHomeClockEnabled(true)
        assertTrue(vm1.homeClockSettings.value.isEnabled)
        assertFalse(vm1.homeClockSettings.value.showSeconds)

        // Update showSeconds, fontScale, and pure white (0xFFFFFFFF == -1 signed Int)
        vm1.setHomeClockShowSeconds(true)
        vm1.setHomeClockCustomColor(0xFFFFFFFF.toInt())
        vm1.setHomeClockFontScale(1.30f)

        val expectedUpdated = com.example.data.model.HomeClockSettings(
            isEnabled = true,
            showSeconds = true,
            customColorArgb = 0xFFFFFFFF.toInt(),
            fontScale = 1.30f
        )
        assertEquals(expectedUpdated, vm1.homeClockSettings.value)
        assertEquals(expectedUpdated, prefs.getHomeClockSettings())

        // Verify out-of-range fontScale clamps cleanly within [0.50f, 1.50f]
        vm1.setHomeClockFontScale(2.50f)
        assertEquals(1.50f, vm1.homeClockSettings.value.fontScale, 0.001f)
        vm1.setHomeClockFontScale(0.10f)
        assertEquals(0.50f, vm1.homeClockSettings.value.fontScale, 0.001f)
        vm1.setHomeClockFontScale(1.30f)

        // Verify previously saved preferences stay intact across a new ViewModel instance
        val vm2 = com.example.ui.viewmodel.DailyTrackerViewModel(repository, prefs)
        assertEquals(expectedUpdated, vm2.homeClockSettings.value)

        // Reset restores defaults (isEnabled = false, showSeconds = false, fontScale = 1.0f, customColorArgb = null)
        vm2.resetHomeClockSettings()
        assertEquals(com.example.data.model.HomeClockSettings(), vm2.homeClockSettings.value)
        assertFalse(prefs.getHomeClockSettings().isEnabled)
        assertFalse(prefs.getHomeClockSettings().showSeconds)
        assertNull(prefs.getHomeClockSettings().customColorArgb)
        assertEquals(1.00f, prefs.getHomeClockSettings().fontScale, 0.001f)

        // Verify safe bounds capping prevents oversized fontScale from overflowing narrow or short gaps
        val cappedTightGapSp = com.example.ui.components.computeHomeClockFontSizeSp(
            maxWidthDp = 360f,
            maxHeightDp = 70f,
            showSeconds = true,
            fontScale = 1.50f
        )
        assertTrue("Tight vertical gap should cap font size <= 54.6sp, was $cappedTightGapSp", cappedTightGapSp <= 55f)

        val normalSp = com.example.ui.components.computeHomeClockFontSizeSp(
            maxWidthDp = 372f,
            maxHeightDp = 320f,
            showSeconds = true,
            fontScale = 1.00f
        )
        val smallSp = com.example.ui.components.computeHomeClockFontSizeSp(
            maxWidthDp = 372f,
            maxHeightDp = 320f,
            showSeconds = true,
            fontScale = 0.50f
        )
        val largeSp = com.example.ui.components.computeHomeClockFontSizeSp(
            maxWidthDp = 372f,
            maxHeightDp = 320f,
            showSeconds = true,
            fontScale = 1.50f
        )
        assertTrue("Expected small ($smallSp) < normal ($normalSp) < large ($largeSp)", smallSp < normalSp && normalSp < largeSp)

        vm1.viewModelScope.cancel()
        vm2.viewModelScope.cancel()
    }

    @Test
    fun `ReadingDimBrightness persists and clamps across LayoutPreferences and DailyTrackerViewModel`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("sadhana_layout_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val prefs = com.example.data.prefs.LayoutPreferences(context)

        assertEquals(
            com.example.data.prefs.LayoutPreferences.DEFAULT_READING_DIM_BRIGHTNESS,
            prefs.getReadingDimBrightness(),
            0.001f
        )

        val vm1 = com.example.ui.viewmodel.DailyTrackerViewModel(repository, prefs)
        assertEquals(
            com.example.data.prefs.LayoutPreferences.DEFAULT_READING_DIM_BRIGHTNESS,
            vm1.readingDimBrightness.value,
            0.001f
        )

        // Clamps out-of-range values
        vm1.setReadingDimBrightness(0.0f)
        assertEquals(com.example.data.prefs.LayoutPreferences.MIN_READING_DIM_BRIGHTNESS, vm1.readingDimBrightness.value, 0.001f)
        vm1.setReadingDimBrightness(0.99f)
        assertEquals(com.example.data.prefs.LayoutPreferences.MAX_READING_DIM_BRIGHTNESS, vm1.readingDimBrightness.value, 0.001f)

        // Persists valid level
        vm1.setReadingDimBrightness(0.18f)
        assertEquals(0.18f, prefs.getReadingDimBrightness(), 0.001f)

        val vm2 = com.example.ui.viewmodel.DailyTrackerViewModel(repository, prefs)
        assertEquals(0.18f, vm2.readingDimBrightness.value, 0.001f)

        vm1.viewModelScope.cancel()
        vm2.viewModelScope.cancel()
    }
}
