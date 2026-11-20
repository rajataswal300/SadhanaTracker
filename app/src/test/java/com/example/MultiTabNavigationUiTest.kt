package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.repository.TrackerRepository
import com.example.ui.screens.DailyTodoTabScreen
import com.example.ui.screens.DailyTrackerScreen
import com.example.ui.screens.MayaTabScreen
import com.example.ui.screens.NotesLearningsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SadhanaSubFilter
import com.example.ui.screens.SadhanaTabScreen
import com.example.ui.screens.SleepTabScreen
import com.example.ui.viewmodel.DailyTrackerViewModel
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MultiTabNavigationUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var viewModel: DailyTrackerViewModel

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repository = TrackerRepository(db.activityDao(), db.bookDao())
        viewModel = DailyTrackerViewModel(repository)
    }

    @After
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        Thread.sleep(100)
        db.close()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun MultiTabTestHost() {
        var currentScreen by remember { mutableStateOf(MainDestination.TODAY) }
        var showNotesScreen by remember { mutableStateOf(false) }
        var showDailyTodoScreen by remember { mutableStateOf(false) }
        var sadhanaSubFilter by remember { mutableStateOf(SadhanaSubFilter.CHANTING) }

        val selectedDateKey by viewModel.selectedDateKey.collectAsStateWithLifecycle()
        val activeSessions by viewModel.activeSessions.collectAsStateWithLifecycle()
        val daySessions by viewModel.currentDaySessions.collectAsStateWithLifecycle()
        val daySummary by viewModel.currentDaySummary.collectAsStateWithLifecycle()
        val checklistEntries by viewModel.currentDayChecklistEntries.collectAsStateWithLifecycle()

        MaterialTheme {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                when {
                                    showNotesScreen -> "Notes & Learnings"
                                    showDailyTodoScreen -> "Daily Todo"
                                    else -> currentScreen.label
                                }
                            )
                        },
                        navigationIcon = {
                            if (showNotesScreen || showDailyTodoScreen) {
                                IconButton(
                                    onClick = {
                                        if (showNotesScreen) showNotesScreen = false
                                        else showDailyTodoScreen = false
                                    },
                                    modifier = Modifier.testTag("top_app_bar_back_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                }
                            }
                        },
                        actions = {
                            if (!showNotesScreen) {
                                IconButton(
                                    onClick = {
                                        showDailyTodoScreen = false
                                        showNotesScreen = true
                                    },
                                    modifier = Modifier.testTag("top_app_bar_notes_button")
                                ) {
                                    Icon(Icons.Default.EditNote, contentDescription = "Notes & Learnings")
                                }
                            }
                        }
                    )
                },
                bottomBar = {
                    NavigationBar(modifier = Modifier.testTag("main_bottom_nav")) {
                        MainDestination.entries.forEach { dest ->
                            NavigationBarItem(
                                selected = !showNotesScreen && !showDailyTodoScreen && currentScreen == dest,
                                onClick = {
                                    showNotesScreen = false
                                    showDailyTodoScreen = false
                                    currentScreen = dest
                                },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("nav_tab_${dest.name.lowercase()}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (showNotesScreen) {
                        NotesLearningsScreen(
                            viewModel = viewModel,
                            selectedDateKey = selectedDateKey,
                            activeSessions = activeSessions,
                            dailySummary = daySummary
                        )
                    } else if (showDailyTodoScreen) {
                        DailyTodoTabScreen(
                            viewModel = viewModel,
                            selectedDateKey = selectedDateKey,
                            activeSessions = activeSessions,
                            checklistEntries = checklistEntries
                        )
                    } else {
                        when (currentScreen) {
                            MainDestination.TODAY -> DailyTrackerScreen(
                                viewModel = viewModel,
                                selectedDateKey = selectedDateKey,
                                sessions = daySessions,
                                activeSessions = activeSessions,
                                dailySummary = daySummary,
                                checklistEntries = checklistEntries,
                                onNavigateToSleep = { currentScreen = MainDestination.SLEEP },
                                onNavigateToSadhana = { filter ->
                                    sadhanaSubFilter = filter
                                    currentScreen = MainDestination.SADHANA
                                },
                                onNavigateToMaya = { currentScreen = MainDestination.MAYA },
                                onNavigateToDailyTodo = { showDailyTodoScreen = true }
                            )

                            MainDestination.SLEEP -> SleepTabScreen(
                                viewModel = viewModel,
                                selectedDateKey = selectedDateKey,
                                sessions = daySessions,
                                activeSessions = activeSessions,
                                dailySummary = daySummary
                            )

                            MainDestination.SADHANA -> SadhanaTabScreen(
                                viewModel = viewModel,
                                selectedDateKey = selectedDateKey,
                                sessions = daySessions,
                                activeSessions = activeSessions,
                                dailySummary = daySummary,
                                activeSubFilter = sadhanaSubFilter,
                                onSelectSubFilter = { sadhanaSubFilter = it }
                            )

                            MainDestination.MAYA -> MayaTabScreen(
                                viewModel = viewModel,
                                selectedDateKey = selectedDateKey,
                                activeSessions = activeSessions,
                                dailySummary = daySummary,
                                onNavigateToNotes = {
                                    showNotesScreen = true
                                }
                            )

                            MainDestination.ANALYTICS -> ReportsScreen(viewModel = viewModel)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `five bottom tabs switch cleanly and top Notes icon opens full screen Notes & Learnings`() {
        composeTestRule.setContent {
            MultiTabTestHost()
        }
        composeTestRule.waitForIdle()

        // All 5 bottom nav tabs exist
        composeTestRule.onNodeWithTag("nav_tab_today").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_sleep").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_sadhana").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_maya").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_analytics").assertIsDisplayed()

        // Today shows Quick Pulse (with Daily Todo chip), date selector strip, and Share card; Daily Todo is NOT part of Today tab
        composeTestRule.onNodeWithTag("daily_tracker_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("date_selector_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("today_subtab_checklist").assertDoesNotExist()
        composeTestRule.onNodeWithTag("today_subtab_notes").assertDoesNotExist()
        composeTestRule.onNodeWithTag("today_notes_preview_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("dynamic_toggles_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("daily_todo_trends_panel").assertDoesNotExist()
        composeTestRule.onNodeWithText("Daily Sadhana Toggles").assertDoesNotExist()
        composeTestRule.onNodeWithText("Today's Quick Pulse").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("pulse_chip_daily_todo").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("share_daily_card").performScrollTo().assertIsDisplayed()

        // Tapping Daily Todo in Quick Pulse opens a dedicated DailyTodoTabScreen with collapsed Trends panel
        composeTestRule.onNodeWithTag("pulse_chip_daily_todo").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_todo_tab_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("date_selector_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("daily_tracker_screen").assertDoesNotExist()
        composeTestRule.onNodeWithTag("dynamic_toggles_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Daily Todo Trends & Completion").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Daily Checklist Completion").assertDoesNotExist()

        // Expand Daily Todo Trends & Completion panel to inspect Daily Checklist Completion chart
        composeTestRule.onNodeWithTag("daily_todo_trends_panel_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Daily Checklist Completion").performScrollTo().assertIsDisplayed()

        // Tap Back button returns cleanly to Today
        composeTestRule.onNodeWithTag("top_app_bar_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_tracker_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("daily_todo_tab_screen").assertDoesNotExist()

        // Open Notes & Learnings full-screen via TopAppBar icon
        composeTestRule.onNodeWithTag("top_app_bar_notes_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notes_learnings_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notes_and_learnings_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_app_bar_back_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_app_bar_notes_button").assertDoesNotExist()

        // Tap Back button returns cleanly to Today
        composeTestRule.onNodeWithTag("top_app_bar_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_tracker_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notes_learnings_screen").assertDoesNotExist()

        // Navigate to Sleep tab: no date selector strip at top, Sleep Trends & Schedule starts collapsed initially
        composeTestRule.onNodeWithTag("nav_tab_sleep").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sleep_tab_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("date_selector_card").assertDoesNotExist()
        composeTestRule.onNodeWithText("Sleep Trends & Schedule").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Sleep Duration & Pattern").assertDoesNotExist()

        // Expand Sleep Trends & Schedule
        composeTestRule.onNodeWithTag("sleep_trends_panel_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Sleep Duration & Pattern").performScrollTo().assertIsDisplayed()

        // Navigate to Sadhana tab: no date selector strip at top & 3 sub-filter chips + collapsed Sadhana Momentum & Trends
        composeTestRule.onNodeWithTag("nav_tab_sadhana").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sadhana_tab_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("date_selector_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sadhana_filter_all").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sadhana_filter_chanting").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sadhana_filter_reading").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sadhana_filter_lectures").assertIsDisplayed()

        // Defaults to Chanting only
        composeTestRule.onNodeWithText("Chanting completed at morning").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Book Reading").assertDoesNotExist()
        composeTestRule.onNodeWithText("Prabhupada Lectures").assertDoesNotExist()

        // Sadhana Momentum & Trends starts collapsed
        composeTestRule.onNodeWithText("Sadhana Momentum & Trends").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Chanting Completed at Morning").assertDoesNotExist()
        composeTestRule.onNodeWithText("Book Reading Trend").assertDoesNotExist()

        // Expand Sadhana Momentum & Trends
        composeTestRule.onNodeWithTag("sadhana_trends_panel_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Chanting Completed at Morning").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Book Reading Trend").performScrollTo().assertIsDisplayed()

        // Switch to Reading filter
        composeTestRule.onNodeWithTag("sadhana_subfilter_row").performScrollTo()
        composeTestRule.onNodeWithTag("sadhana_filter_reading").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Book Reading").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Chanting completed at morning").assertDoesNotExist()
        composeTestRule.onNodeWithText("Prabhupada Lectures").assertDoesNotExist()

        // Switch to Lectures filter
        composeTestRule.onNodeWithTag("sadhana_subfilter_row").performScrollTo()
        composeTestRule.onNodeWithTag("sadhana_filter_lectures").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Prabhupada Lectures").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Book Reading").assertDoesNotExist()
        composeTestRule.onNodeWithText("Chanting completed at morning").assertDoesNotExist()

        // Navigate to Maya tab: no date selector strip at top & verify quick-jump to Notes & Learnings opens full screen and Back returns to Maya
        composeTestRule.onNodeWithTag("nav_tab_maya").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("maya_tab_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("date_selector_card").assertDoesNotExist()
        composeTestRule.onNodeWithText("Maya Attack & Resistance").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("maya_reflect_in_notes_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notes_learnings_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notes_and_learnings_card").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("top_app_bar_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("maya_tab_screen").assertIsDisplayed()

        // Navigate to Analytics tab: keeps period summaries (including Daily Todo Consistency), omits all duplicate graphs including Daily Checklist Completion
        composeTestRule.onNodeWithTag("nav_tab_analytics").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reports_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Consolidated Report").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Period Averages & Consistency").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Daily Todo Consistency").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Daily Checklist Completion").assertDoesNotExist()
        composeTestRule.onNodeWithText("Sleep Duration & Pattern").assertDoesNotExist()
        composeTestRule.onNodeWithText("Bedtime & Wake-Up Pattern").assertDoesNotExist()
        composeTestRule.onNodeWithText("Chanting Completed at Morning").assertDoesNotExist()
        composeTestRule.onNodeWithText("Book Reading Trend").assertDoesNotExist()
        composeTestRule.onNodeWithText("Maya Attack & Resistance").assertDoesNotExist()
        composeTestRule.onNodeWithText("Daily Sadhana Habits Timeline").assertDoesNotExist()
    }

    @Test
    fun `notes and learnings text area is cleared for today even when yesterday has saved notes`() {
        val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        val yesterdayKey = dateFormat.format(cal.time)
        val yesterdayNote = "Yesterday's sloka reflection"

        kotlinx.coroutines.runBlocking {
            val repo = TrackerRepository(db.activityDao(), db.bookDao())
            repo.updateDailyNotes(yesterdayKey, yesterdayNote)
        }

        composeTestRule.setContent {
            MultiTabTestHost()
        }
        composeTestRule.waitForIdle()

        // Open Notes & Learnings via top bar icon
        composeTestRule.onNodeWithTag("top_app_bar_notes_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notes_learnings_screen").assertIsDisplayed()

        // Today's notes text area must start cleared and not carry forward yesterday's text
        composeTestRule.onNodeWithTag("notes_and_learnings_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("daily_notes_input").assertTextContains("Write your realizations", substring = true)
        composeTestRule.onNodeWithText("Carry-forwarded from", substring = true).assertDoesNotExist()

        // Yesterday's note remains preserved in the Recent Notes & Realizations archive below
        composeTestRule.onNodeWithTag("recent_notes_archive_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(yesterdayNote).assertIsDisplayed()

        // Typing unsaved text and switching date clears/resets the input cleanly for the newly selected date
        composeTestRule.onNodeWithTag("daily_notes_input").performScrollTo().performTextInput("Draft unsaved today")
        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            viewModel.navigateDate(-1)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_notes_input").assertTextContains(yesterdayNote)

        composeTestRule.runOnUiThread {
            viewModel.jumpToToday()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_notes_input").assertTextContains("Write your realizations", substring = true)
    }

    @Test
    fun `daily context header omits Real-Time Sync Active banner when signed in`() {
        composeTestRule.setContent {
            MaterialTheme {
                com.example.ui.components.DailyContextHeader(
                    displayDate = "Nov 19, 2026",
                    isToday = true,
                    isSignedIn = true,
                    userDisplayLabel = "Test User",
                    activeSessions = emptyList(),
                    tickerTimeFlow = viewModel.currentTickerTimeMillis,
                    onNavigateDate = {},
                    onJumpToToday = {},
                    onStopSession = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("date_selector_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cloud_sync_active_pill").assertDoesNotExist()
        composeTestRule.onNodeWithText("Real-Time Sync Active", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithTag("cloud_sync_guest_banner").assertDoesNotExist()
    }
}
