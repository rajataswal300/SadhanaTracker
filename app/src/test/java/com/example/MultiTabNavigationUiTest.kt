package com.example

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.model.ActivitySession
import com.example.data.model.ChecklistEntry
import com.example.data.model.ChecklistItem
import com.example.data.model.ConsolidatedShareField
import com.example.data.model.DailyShareField
import com.example.data.model.DailySummary
import com.example.data.model.QuickPulsePosition
import com.example.data.model.SubScreenAlignment
import com.example.data.model.SubScreenKey
import com.example.data.prefs.LayoutPreferences
import com.example.data.repository.TrackerRepository
import com.example.data.model.ActivityPriorityOrder
import com.example.data.model.PriorityItemKey
import com.example.ui.components.ActivityPriorityDialog
import com.example.ui.components.HomeClockSettingsDialog
import com.example.ui.components.MSG_ONLY_CURRENT_PRIORITY_REMAINING
import com.example.ui.components.MultiPriorityChoiceDialog
import com.example.ui.components.ReadingOrLecturePriorityDialog
import com.example.ui.components.dispatchQuickPulsePriorityAction
import com.example.ui.screens.DailyTodoTabScreen
import com.example.ui.screens.DailyTrackerScreen
import com.example.ui.screens.MayaTabScreen
import com.example.ui.screens.NotesLearningsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SadhanaSubFilter
import com.example.ui.screens.SadhanaTabScreen
import com.example.ui.screens.SleepTabScreen
import com.example.ui.viewmodel.DailyTrackerViewModel
import com.example.ui.viewmodel.PriorityChoiceOption
import com.example.ui.viewmodel.QuickPulsePriorityAction
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    private var onSystemBackTrigger: (() -> Unit)? = null

    private var testHostWindow: android.view.Window? = null

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun MultiTabTestHost() {
        val hostContext = androidx.compose.ui.platform.LocalContext.current
        testHostWindow = (hostContext as? android.app.Activity)?.window
        var isReadingDimActive by remember { mutableStateOf(false) }

        var showAnalyticsScreen by remember { mutableStateOf(false) }
        var showNotesScreen by remember { mutableStateOf(false) }
        var showDailyTodoScreen by remember { mutableStateOf(false) }
        var showSleepScreen by remember { mutableStateOf(false) }
        var showMayaScreen by remember { mutableStateOf(false) }
        var activeSadhanaTopic by remember { mutableStateOf<SadhanaSubFilter?>(null) }

        val selectedDateKey by viewModel.selectedDateKey.collectAsStateWithLifecycle()
        val activeSessions by viewModel.activeSessions.collectAsStateWithLifecycle()
        val daySessions by viewModel.currentDaySessions.collectAsStateWithLifecycle()
        val daySummary by viewModel.currentDaySummary.collectAsStateWithLifecycle()
        val checklistEntries by viewModel.currentDayChecklistEntries.collectAsStateWithLifecycle()

        val isViewingPastHistory = !viewModel.isToday(selectedDateKey) &&
            !showNotesScreen && !showDailyTodoScreen && !showSleepScreen &&
            !showMayaScreen && activeSadhanaTopic == null && !showAnalyticsScreen

        val hasActiveSubScreen = showNotesScreen || showDailyTodoScreen || showSleepScreen ||
            showMayaScreen || activeSadhanaTopic != null || showAnalyticsScreen || isViewingPastHistory

        val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
        onSystemBackTrigger = { backDispatcher?.onBackPressed() }

        BackHandler(enabled = hasActiveSubScreen) {
            when {
                showNotesScreen -> showNotesScreen = false
                showDailyTodoScreen -> showDailyTodoScreen = false
                showSleepScreen -> showSleepScreen = false
                showMayaScreen -> showMayaScreen = false
                activeSadhanaTopic != null -> activeSadhanaTopic = null
                showAnalyticsScreen -> showAnalyticsScreen = false
                isViewingPastHistory -> viewModel.jumpToToday()
            }
        }

        var showOverflowMenu by remember { mutableStateOf(false) }
        var showHomeClockDialog by remember { mutableStateOf(false) }
        var showPriorityDialog by remember { mutableStateOf(false) }
        var pendingReadingOrLectureChoice by remember {
            mutableStateOf<QuickPulsePriorityAction.ChooseReadingOrLecture?>(null)
        }
        var pendingMultiPriorityChoice by remember {
            mutableStateOf<QuickPulsePriorityAction.ChoosePriorityOptions?>(null)
        }
        var highlightedTodoItemId by remember { mutableStateOf<Long?>(null) }
        var visitedPriorityScreens by remember { mutableStateOf<Set<SubScreenKey>>(emptySet()) }
        var pendingChoiceBaseVisited by remember { mutableStateOf<Set<SubScreenKey>>(emptySet()) }
        val homeClockSettings by viewModel.homeClockSettings.collectAsStateWithLifecycle()

        androidx.compose.runtime.LaunchedEffect(hasActiveSubScreen) {
            if (!hasActiveSubScreen) {
                visitedPriorityScreens = emptySet()
                pendingChoiceBaseVisited = emptySet()
                highlightedTodoItemId = null
            }
        }

        val navigateToSadhana: (SadhanaSubFilter) -> Unit = { filter ->
            showAnalyticsScreen = false
            showNotesScreen = false
            showDailyTodoScreen = false
            showSleepScreen = false
            showMayaScreen = false
            highlightedTodoItemId = null
            activeSadhanaTopic = filter
        }
        val navigateToDailyTodo: (Long?) -> Unit = { highlightId ->
            showAnalyticsScreen = false
            showNotesScreen = false
            showSleepScreen = false
            showMayaScreen = false
            activeSadhanaTopic = null
            highlightedTodoItemId = highlightId
            showDailyTodoScreen = true
        }
        val triggerPriorityNavigation: (SubScreenKey?) -> Unit = { currentScreen ->
            val step = viewModel.resolveQuickPulsePriorityStep(
                currentScreen = currentScreen,
                visitedScreens = visitedPriorityScreens
            )
            when (step.action) {
                is QuickPulsePriorityAction.ChooseReadingOrLecture,
                is QuickPulsePriorityAction.ChoosePriorityOptions -> {
                    pendingChoiceBaseVisited = step.visitedScreens
                }
                QuickPulsePriorityAction.OnlyCurrentRemaining -> {
                    visitedPriorityScreens = step.visitedScreens
                    if (currentScreen == SubScreenKey.DAILY_TODO) {
                        highlightedTodoItemId = step.highlightedTodoItemId
                    }
                }
                else -> {
                    visitedPriorityScreens = step.visitedScreens
                }
            }
            dispatchQuickPulsePriorityAction(
                context = hostContext,
                action = step.action,
                onNavigateToSadhana = navigateToSadhana,
                onNavigateToDailyTodo = { navigateToDailyTodo(step.highlightedTodoItemId) },
                onShowReadingOrLectureDialog = { choice ->
                    pendingReadingOrLectureChoice = choice
                },
                onShowMultiPriorityDialog = { choice ->
                    pendingMultiPriorityChoice = choice
                }
            )
        }

        val hideTopHeaderStrip = showNotesScreen || showSleepScreen || showDailyTodoScreen || showMayaScreen || activeSadhanaTopic != null

        MaterialTheme {
            Scaffold(
                containerColor = if (isReadingDimActive) androidx.compose.ui.graphics.Color(0xFF070605) else MaterialTheme.colorScheme.background,
                topBar = {
                    if (!hideTopHeaderStrip) {
                        val hostTopBarTitle = when {
                            showNotesScreen ||
                                showDailyTodoScreen ||
                                showSleepScreen ||
                                showMayaScreen ||
                                activeSadhanaTopic != null -> ""
                            showAnalyticsScreen -> "Consolidated Analytics"
                            else -> ""
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.background)
                                .height(if (hasActiveSubScreen) 56.dp else 48.dp)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (hasActiveSubScreen) {
                                IconButton(
                                    onClick = {
                                        when {
                                            showNotesScreen -> showNotesScreen = false
                                            showDailyTodoScreen -> showDailyTodoScreen = false
                                            showSleepScreen -> showSleepScreen = false
                                            showMayaScreen -> showMayaScreen = false
                                            activeSadhanaTopic != null -> activeSadhanaTopic = null
                                            showAnalyticsScreen -> showAnalyticsScreen = false
                                            isViewingPastHistory -> viewModel.jumpToToday()
                                        }
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("top_app_bar_back_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                }
                            }
                            if (hostTopBarTitle.isNotEmpty()) {
                                Text(
                                    text = hostTopBarTitle,
                                    modifier = Modifier.testTag("top_app_bar_title")
                                )
                            } else {
                                Spacer(modifier = Modifier.size(1.dp))
                            }
                        }

                        val isOnAnalyticsOnly = showAnalyticsScreen &&
                            !showNotesScreen && !showDailyTodoScreen && !showSleepScreen &&
                            !showMayaScreen && activeSadhanaTopic == null

                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("top_app_bar_more_button")
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Menu")
                            }

                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                                modifier = Modifier.testTag("top_app_bar_overflow_menu")
                            ) {
                                if (!isViewingPastHistory) {
                                    DropdownMenuItem(
                                        text = { Text("Past History") },
                                        leadingIcon = {
                                            Icon(Icons.Default.History, contentDescription = null)
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            showNotesScreen = false
                                            showDailyTodoScreen = false
                                            showSleepScreen = false
                                            showMayaScreen = false
                                            activeSadhanaTopic = null
                                            showAnalyticsScreen = false
                                            viewModel.openYesterdayHistory()
                                        },
                                        modifier = Modifier.testTag("overflow_menu_past_history_item")
                                    )
                                }
                                if (!isOnAnalyticsOnly) {
                                    DropdownMenuItem(
                                        text = { Text("Consolidated Analytics") },
                                        leadingIcon = {
                                            Icon(Icons.Default.BarChart, contentDescription = null)
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            showNotesScreen = false
                                            showDailyTodoScreen = false
                                            showSleepScreen = false
                                            showMayaScreen = false
                                            activeSadhanaTopic = null
                                            showAnalyticsScreen = true
                                        },
                                        modifier = Modifier.testTag("overflow_menu_analytics_item")
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Awareness & Reminders") },
                                    leadingIcon = {
                                        Icon(Icons.Default.NotificationsActive, contentDescription = null)
                                    },
                                    onClick = { showOverflowMenu = false },
                                    modifier = Modifier.testTag("overflow_menu_awareness_item")
                                )
                                DropdownMenuItem(
                                    text = { Text("Priority Order") },
                                    leadingIcon = {
                                        Icon(Icons.Default.SwapVert, contentDescription = null)
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        showPriorityDialog = true
                                    },
                                    modifier = Modifier.testTag("overflow_menu_priority_item")
                                )
                                DropdownMenuItem(
                                    text = { Text("Account & Cloud Sync") },
                                    leadingIcon = {
                                        Icon(Icons.Default.CloudSync, contentDescription = null)
                                    },
                                    onClick = { showOverflowMenu = false },
                                    modifier = Modifier.testTag("overflow_menu_account_item")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(if (homeClockSettings.isEnabled) "Home Clock: On" else "Home Clock: Off")
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.Schedule, contentDescription = null)
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        showHomeClockDialog = true
                                    },
                                    modifier = Modifier.testTag("overflow_menu_home_clock_item")
                                )
                                DropdownMenuItem(
                                    text = { Text("Share Report") },
                                    leadingIcon = {
                                        Icon(Icons.Default.Share, contentDescription = null)
                                    },
                                    onClick = { showOverflowMenu = false },
                                    modifier = Modifier.testTag("overflow_menu_share_item")
                                )
                            }
                        }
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
                            dailySummary = daySummary,
                            onTriggerPriorityAction = {
                                triggerPriorityNavigation(SubScreenKey.NOTES)
                            }
                        )
                    } else if (showDailyTodoScreen) {
                        DailyTodoTabScreen(
                            viewModel = viewModel,
                            selectedDateKey = selectedDateKey,
                            activeSessions = activeSessions,
                            checklistEntries = checklistEntries,
                            onTriggerPriorityAction = {
                                triggerPriorityNavigation(SubScreenKey.DAILY_TODO)
                            },
                            highlightedTodoItemId = highlightedTodoItemId
                        )
                    } else if (showSleepScreen) {
                        SleepTabScreen(
                            viewModel = viewModel,
                            selectedDateKey = selectedDateKey,
                            sessions = daySessions,
                            activeSessions = activeSessions,
                            dailySummary = daySummary,
                            onTriggerPriorityAction = {
                                triggerPriorityNavigation(SubScreenKey.SLEEP)
                            }
                        )
                    } else if (showMayaScreen) {
                        MayaTabScreen(
                            viewModel = viewModel,
                            selectedDateKey = selectedDateKey,
                            activeSessions = activeSessions,
                            dailySummary = daySummary,
                            onNavigateToNotes = {
                                showNotesScreen = true
                            },
                            onTriggerPriorityAction = {
                                triggerPriorityNavigation(SubScreenKey.MAYA)
                            }
                        )
                    } else if (activeSadhanaTopic != null) {
                        val currentSadhanaFilter = activeSadhanaTopic!!
                        val currentSadhanaKey = when (currentSadhanaFilter) {
                            SadhanaSubFilter.CHANTING -> SubScreenKey.CHANTING
                            SadhanaSubFilter.READING -> SubScreenKey.READING
                            SadhanaSubFilter.LECTURES -> SubScreenKey.LECTURES
                        }
                        SadhanaTabScreen(
                            viewModel = viewModel,
                            selectedDateKey = selectedDateKey,
                            sessions = daySessions,
                            activeSessions = activeSessions,
                            dailySummary = daySummary,
                            activeSubFilter = currentSadhanaFilter,
                            onReadingDimActiveChanged = { isReadingDimActive = it },
                            onTriggerPriorityAction = {
                                triggerPriorityNavigation(currentSadhanaKey)
                            }
                        )
                    } else if (showAnalyticsScreen) {
                        ReportsScreen(viewModel = viewModel)
                    } else {
                        DailyTrackerScreen(
                            viewModel = viewModel,
                            selectedDateKey = selectedDateKey,
                            sessions = daySessions,
                            activeSessions = activeSessions,
                            dailySummary = daySummary,
                            checklistEntries = checklistEntries,
                            onNavigateToSleep = {
                                showAnalyticsScreen = false
                                showNotesScreen = false
                                showDailyTodoScreen = false
                                showMayaScreen = false
                                activeSadhanaTopic = null
                                showSleepScreen = true
                            },
                            onNavigateToSadhana = navigateToSadhana,
                            onNavigateToMaya = {
                                showAnalyticsScreen = false
                                showNotesScreen = false
                                showDailyTodoScreen = false
                                showSleepScreen = false
                                activeSadhanaTopic = null
                                showMayaScreen = true
                            },
                            onNavigateToDailyTodo = { navigateToDailyTodo(null) },
                            onNavigateToNotes = {
                                showAnalyticsScreen = false
                                showDailyTodoScreen = false
                                showSleepScreen = false
                                showMayaScreen = false
                                activeSadhanaTopic = null
                                showNotesScreen = true
                            },
                            onTriggerPriorityAction = {
                                triggerPriorityNavigation(null)
                            }
                        )
                    }
                }
            }
            if (showHomeClockDialog) {
                val previewTimeMillis by viewModel.homeClockTimeMillis.collectAsStateWithLifecycle()
                HomeClockSettingsDialog(
                    settings = homeClockSettings,
                    previewTimeMillis = previewTimeMillis,
                    onToggleEnabled = { viewModel.setHomeClockEnabled(it) },
                    onToggleShowSeconds = { viewModel.setHomeClockShowSeconds(it) },
                    onSelectColor = { viewModel.setHomeClockCustomColor(it) },
                    onChangeFontScale = { viewModel.setHomeClockFontScale(it) },
                    onResetDefaults = { viewModel.resetHomeClockSettings() },
                    onDismiss = { showHomeClockDialog = false }
                )
            }
            pendingReadingOrLectureChoice?.let { tieChoice ->
                ReadingOrLecturePriorityDialog(
                    todayReadingMinutes = tieChoice.todayReadingMinutes,
                    targetReadingMinutes = tieChoice.targetReadingMinutes,
                    onChooseReading = {
                        pendingReadingOrLectureChoice = null
                        visitedPriorityScreens = pendingChoiceBaseVisited + SubScreenKey.READING
                        navigateToSadhana(SadhanaSubFilter.READING)
                    },
                    onChooseLecture = {
                        pendingReadingOrLectureChoice = null
                        visitedPriorityScreens = pendingChoiceBaseVisited + SubScreenKey.LECTURES
                        navigateToSadhana(SadhanaSubFilter.LECTURES)
                    },
                    onDismiss = { pendingReadingOrLectureChoice = null }
                )
            }
            pendingMultiPriorityChoice?.let { multiChoice ->
                MultiPriorityChoiceDialog(
                    options = multiChoice.options,
                    onSelectOption = { option ->
                        pendingMultiPriorityChoice = null
                        when (option) {
                            PriorityChoiceOption.Chanting -> {
                                visitedPriorityScreens = pendingChoiceBaseVisited + SubScreenKey.CHANTING
                                navigateToSadhana(SadhanaSubFilter.CHANTING)
                            }
                            is PriorityChoiceOption.Reading -> {
                                visitedPriorityScreens = pendingChoiceBaseVisited + SubScreenKey.READING
                                navigateToSadhana(SadhanaSubFilter.READING)
                            }
                            PriorityChoiceOption.Lecture -> {
                                visitedPriorityScreens = pendingChoiceBaseVisited + SubScreenKey.LECTURES
                                navigateToSadhana(SadhanaSubFilter.LECTURES)
                            }
                            is PriorityChoiceOption.TodoItem -> {
                                visitedPriorityScreens = pendingChoiceBaseVisited + SubScreenKey.DAILY_TODO
                                navigateToDailyTodo(option.itemId)
                            }
                        }
                    },
                    onDismiss = { pendingMultiPriorityChoice = null }
                )
            }
            if (showPriorityDialog) {
                val priorityTiers by viewModel.activityPriorityTiers.collectAsStateWithLifecycle()
                val checklistItems by viewModel.allChecklistItems.collectAsStateWithLifecycle()
                ActivityPriorityDialog(
                    tiers = priorityTiers,
                    checklistItems = checklistItems,
                    onMoveUp = { viewModel.movePriorityItemUp(it) },
                    onMoveDown = { viewModel.movePriorityItemDown(it) },
                    onToggleTieWithAbove = { viewModel.togglePriorityTieWithAbove(it) },
                    onResetDefaults = { viewModel.resetActivityPriorityTiers() },
                    onDismiss = { showPriorityDialog = false }
                )
            }
        }
    }

    @Test
    fun `bottom bar is removed, Analytics opens from top bar with Back returning Home, and Quick Pulse opens all dedicated screens`() {
        composeTestRule.setContent {
            MultiTabTestHost()
        }
        composeTestRule.waitForIdle()

        // Bottom nav tabs and individual TopAppBar utility icons do not clutter Home; title is hidden and overflow menu is shown
        composeTestRule.onNodeWithTag("main_bottom_nav").assertDoesNotExist()
        composeTestRule.onNodeWithTag("main_nav_rail").assertDoesNotExist()
        composeTestRule.onNodeWithTag("nav_tab_home").assertDoesNotExist()
        composeTestRule.onNodeWithTag("nav_tab_analytics").assertDoesNotExist()
        composeTestRule.onNodeWithTag("nav_tab_today").assertDoesNotExist()
        composeTestRule.onNodeWithTag("nav_tab_sleep").assertDoesNotExist()
        composeTestRule.onNodeWithTag("nav_tab_sadhana").assertDoesNotExist()
        composeTestRule.onNodeWithTag("nav_tab_maya").assertDoesNotExist()
        composeTestRule.onNodeWithText("Daily Sadhana").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_title").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_analytics_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_more_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_app_bar_back_button").assertDoesNotExist()

        // Today shows Quick Pulse (with Daily Todo & Notes pills) and quiet Share icon, with NO date strip on Home
        composeTestRule.onNodeWithTag("daily_tracker_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("date_selector_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("prev_date_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("next_date_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("today_subtab_checklist").assertDoesNotExist()
        composeTestRule.onNodeWithTag("today_subtab_notes").assertDoesNotExist()
        composeTestRule.onNodeWithTag("today_notes_preview_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("dynamic_toggles_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("daily_todo_trends_panel").assertDoesNotExist()
        composeTestRule.onNodeWithText("Daily Sadhana Toggles").assertDoesNotExist()
        composeTestRule.onNodeWithText("Today's Quick Pulse").assertDoesNotExist()
        composeTestRule.onNodeWithTag("quick_pulse_header_row").assertDoesNotExist()
        composeTestRule.onNodeWithText("Tap any item to open").assertDoesNotExist()
        composeTestRule.onNodeWithText("Share Today's Sadhana Card").assertDoesNotExist()
        composeTestRule.onNodeWithText("Send summary with checklist to friends via WhatsApp or copy").assertDoesNotExist()
        composeTestRule.onNodeWithTag("pulse_chip_daily_todo").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("share_daily_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("open_share_dialog_button").assertIsDisplayed()

        // Past History opens from top-right overflow menu directly onto Yesterday with day arrows + calendar picker, and Back returns Home
        composeTestRule.onNodeWithTag("top_app_bar_more_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overflow_menu_past_history_item").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("past_day_summary_view").assertIsDisplayed()
        composeTestRule.onNodeWithTag("date_selector_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("prev_date_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("next_date_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("date_selector_calendar_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("past_history_date_picker_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("top_app_bar_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_pulse_overview_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("date_selector_card").assertDoesNotExist()

        // Tapping Daily Todo in Quick Pulse opens a dedicated DailyTodoTabScreen with no top header strip (no back or menu buttons)
        composeTestRule.onNodeWithTag("pulse_chip_daily_todo").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_todo_tab_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_app_bar_title").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_back_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_more_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("date_selector_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("daily_tracker_screen").assertDoesNotExist()
        composeTestRule.onNodeWithTag("dynamic_toggles_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Resets OFF every new day").assertDoesNotExist()
        composeTestRule.onNodeWithText("Daily Todo Trends & Completion").assertDoesNotExist()
        composeTestRule.onNodeWithText("Momentum & Trends").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Avg:", substring = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("daily_todo_trends_panel_trend_badge", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("checklist_trend_chart_card").assertDoesNotExist()

        // Single tap on Momentum & Trends reveals embedded checklist chart with no nested toggle button or big KPI tiles
        composeTestRule.onNodeWithTag("daily_todo_trends_panel_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("checklist_trend_chart_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("checklist_trend_chart_card_toggle").assertDoesNotExist()
        composeTestRule.onNodeWithText("Daily Checklist Completion").assertDoesNotExist()
        composeTestRule.onNodeWithText("Avg Todo Done").assertDoesNotExist()

        // System Back returns cleanly to Today
        composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_tracker_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("daily_todo_tab_screen").assertDoesNotExist()

        // TopAppBar no longer shows Notes & Learnings button anywhere; Notes & Learnings opens from Quick Pulse light yellow pill with no top header strip
        composeTestRule.onNodeWithTag("top_app_bar_notes_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("pulse_chip_notes").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notes_learnings_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_app_bar_title").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_back_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_more_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("date_selector_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("notes_and_learnings_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("subscreen_alignment_glow_dot").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_app_bar_notes_button").assertDoesNotExist()

        // System Back returns cleanly to Today
        composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_tracker_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notes_learnings_screen").assertDoesNotExist()

        // Open Sleep via Quick Pulse: no top bar strip (no back or menu buttons), no date selector strip, Momentum & Trends starts collapsed initially, system Back returns to Home
        composeTestRule.onNodeWithTag("pulse_chip_sleep").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sleep_tab_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_app_bar_title").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_back_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_more_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("date_selector_card").assertDoesNotExist()
        composeTestRule.onNodeWithText("Sleep Trends & Schedule").assertDoesNotExist()
        composeTestRule.onNodeWithText("Momentum & Trends").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Sleep Duration & Pattern").assertDoesNotExist()

        // Expand Momentum & Trends
        composeTestRule.onNodeWithTag("sleep_trends_panel_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Sleep Duration & Pattern").performScrollTo().assertIsDisplayed()

        composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_tracker_screen").assertIsDisplayed()

        // Quick Pulse -> Chanting opens dedicated screen with no top bar strip and unified Momentum & Trends
        composeTestRule.onNodeWithTag("pulse_chip_chanting").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sadhana_tab_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_app_bar_title").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_back_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_more_button").assertDoesNotExist()
        composeTestRule.onNodeWithText("Chanting").assertDoesNotExist()
        composeTestRule.onNodeWithTag("date_selector_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sadhana_subfilter_row").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sadhana_filter_chanting").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sadhana_filter_reading").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sadhana_filter_lectures").assertDoesNotExist()
        composeTestRule.onNodeWithText("Chanting completed at morning").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Completed today? (Resets OFF daily)").assertDoesNotExist()
        composeTestRule.onNodeWithText("Book Reading").assertDoesNotExist()
        composeTestRule.onNodeWithText("Prabhupada Lectures").assertDoesNotExist()

        // Momentum & Trends starts collapsed with compact summary + trend pill; Reading & Lecture panels do not exist here
        composeTestRule.onNodeWithTag("chanting_trends_panel").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Momentum & Trends").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Morning:", substring = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("chanting_trends_panel_trend_badge", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("reading_trends_panel").assertDoesNotExist()
        composeTestRule.onNodeWithTag("lecture_trends_panel").assertDoesNotExist()
        composeTestRule.onNodeWithText("Chanting Momentum & Trends").assertDoesNotExist()
        composeTestRule.onNodeWithText("Reading Momentum & Trends").assertDoesNotExist()
        composeTestRule.onNodeWithText("Lecture Momentum & Trends").assertDoesNotExist()
        composeTestRule.onNodeWithText("Sadhana Momentum & Trends").assertDoesNotExist()
        composeTestRule.onNodeWithTag("morning_chanting_trend_chart_card").assertDoesNotExist()

        // Single tap on Momentum & Trends -> immediately reveals chart content without a second inner toggle button or bulky KPI tiles
        composeTestRule.onNodeWithTag("chanting_trends_panel_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("morning_chanting_trend_chart_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("morning_chanting_trend_chart_card_toggle").assertDoesNotExist()
        composeTestRule.onNodeWithText("Chanting Completed at Morning").assertDoesNotExist()
        composeTestRule.onNodeWithText("Morning Chanting").assertDoesNotExist()
        composeTestRule.onNodeWithText("Chanted Days").assertDoesNotExist()
        composeTestRule.onNodeWithText("Book Reading Trend").assertDoesNotExist()
        composeTestRule.onNodeWithText("Lectures Watched Trend").assertDoesNotExist()
        composeTestRule.onNodeWithText("Daily Sadhana Habits Timeline").assertDoesNotExist()

        composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_tracker_screen").assertIsDisplayed()

        // Quick Pulse -> Reading opens Book Reading with no top bar strip and Reading-only Momentum & Trends
        composeTestRule.onNodeWithTag("pulse_chip_reading").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sadhana_tab_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_app_bar_title").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_back_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_more_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sadhana_subfilter_row").assertDoesNotExist()
        composeTestRule.onNodeWithTag("reading_section_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Multiple Sessions in Day").assertDoesNotExist()
        composeTestRule.onNodeWithText("Chanting completed at morning").assertDoesNotExist()
        composeTestRule.onNodeWithText("Prabhupada Lectures").assertDoesNotExist()
        composeTestRule.onNodeWithTag("reading_trends_panel").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Momentum & Trends").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Avg:", substring = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("reading_trends_panel_trend_badge", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("chanting_trends_panel").assertDoesNotExist()
        composeTestRule.onNodeWithTag("lecture_trends_panel").assertDoesNotExist()
        composeTestRule.onNodeWithText("Reading Momentum & Trends").assertDoesNotExist()
        composeTestRule.onNodeWithText("Chanting Momentum & Trends").assertDoesNotExist()
        composeTestRule.onNodeWithText("Lecture Momentum & Trends").assertDoesNotExist()
        composeTestRule.onNodeWithTag("reading_trend_chart_card").assertDoesNotExist()

        // Single tap reveals reading trend area immediately with no "Book Reading Trend" toggle button or big KPI tiles
        composeTestRule.onNodeWithTag("reading_trends_panel_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reading_trend_chart_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("reading_trend_chart_card_toggle").assertDoesNotExist()
        composeTestRule.onNodeWithText("Book Reading Trend").assertDoesNotExist()
        composeTestRule.onNodeWithText("Avg Reading / day").assertDoesNotExist()
        composeTestRule.onNodeWithText("Total Read").assertDoesNotExist()
        composeTestRule.onNodeWithText("Chanting Completed at Morning").assertDoesNotExist()
        composeTestRule.onNodeWithText("Lectures Watched Trend").assertDoesNotExist()

        composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_tracker_screen").assertIsDisplayed()

        // Quick Pulse -> Lecture opens Prabhupada Lectures with no top bar strip and Lecture-only Momentum & Trends
        composeTestRule.onNodeWithTag("pulse_chip_lecture").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sadhana_tab_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_app_bar_title").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_back_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_more_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sadhana_subfilter_row").assertDoesNotExist()
        composeTestRule.onNodeWithTag("lecture_section_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Watched today? (Resets OFF daily)").assertDoesNotExist()
        composeTestRule.onNodeWithText("Book Reading").assertDoesNotExist()
        composeTestRule.onNodeWithText("Chanting completed at morning").assertDoesNotExist()
        composeTestRule.onNodeWithTag("lecture_trends_panel").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Momentum & Trends").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Watched:", substring = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("lecture_trends_panel_trend_badge", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("chanting_trends_panel").assertDoesNotExist()
        composeTestRule.onNodeWithTag("reading_trends_panel").assertDoesNotExist()
        composeTestRule.onNodeWithText("Lecture Momentum & Trends").assertDoesNotExist()
        composeTestRule.onNodeWithText("Chanting Momentum & Trends").assertDoesNotExist()
        composeTestRule.onNodeWithText("Reading Momentum & Trends").assertDoesNotExist()
        composeTestRule.onNodeWithTag("lecture_trend_chart_card").assertDoesNotExist()

        // Single tap reveals lecture trend area immediately with no "Lectures Watched Trend" toggle button or big KPI tiles
        composeTestRule.onNodeWithTag("lecture_trends_panel_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lecture_trend_chart_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("lecture_trend_chart_card_toggle").assertDoesNotExist()
        composeTestRule.onNodeWithText("Lectures Watched Trend").assertDoesNotExist()
        composeTestRule.onNodeWithText("Lectures Watched").assertDoesNotExist()
        composeTestRule.onNodeWithText("Watched Days").assertDoesNotExist()
        composeTestRule.onNodeWithText("Chanting Completed at Morning").assertDoesNotExist()
        composeTestRule.onNodeWithText("Book Reading Trend").assertDoesNotExist()
        composeTestRule.onNodeWithText("Daily Sadhana Habits Timeline").assertDoesNotExist()

        composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_tracker_screen").assertIsDisplayed()

        // Quick Pulse -> Maya opens Maya screen with no top bar strip and no date selector strip & verify quick-jump to Notes & Learnings returns to Maya
        composeTestRule.onNodeWithTag("pulse_chip_maya").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("maya_tab_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_app_bar_title").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_back_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_more_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("date_selector_card").assertDoesNotExist()
        composeTestRule.onNodeWithText("Maya Attack & Resistance").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("maya_reflect_in_notes_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notes_learnings_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_app_bar_back_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_more_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("notes_and_learnings_card").performScrollTo().assertIsDisplayed()

        composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("maya_tab_screen").assertIsDisplayed()

        composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_tracker_screen").assertIsDisplayed()

        // Open Analytics via collapsed top-bar overflow menu: hides Analytics menu item, shows Back arrow & Analytics screen, and top-left Back returns Home
        composeTestRule.onNodeWithTag("top_app_bar_more_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("top_app_bar_overflow_menu").assertIsDisplayed()
        composeTestRule.onNodeWithTag("overflow_menu_awareness_item").assertIsDisplayed()
        composeTestRule.onNodeWithTag("overflow_menu_account_item").assertIsDisplayed()
        composeTestRule.onNodeWithTag("overflow_menu_share_item").assertIsDisplayed()
        composeTestRule.onNodeWithTag("overflow_menu_analytics_item").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reports_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Consolidated Analytics").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_app_bar_back_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Consolidated Report").assertDoesNotExist()
        composeTestRule.onNodeWithTag("share_consolidated_report_button").assertDoesNotExist()
        composeTestRule.onNodeWithText("Period Averages & Consistency").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("analytics_range_subtitle").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Daily Todo Consistency").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Daily Checklist Completion").assertDoesNotExist()
        composeTestRule.onNodeWithText("Sleep Duration & Pattern").assertDoesNotExist()
        composeTestRule.onNodeWithText("Bedtime & Wake-Up Pattern").assertDoesNotExist()
        composeTestRule.onNodeWithText("Chanting Completed at Morning").assertDoesNotExist()
        composeTestRule.onNodeWithText("Book Reading Trend").assertDoesNotExist()
        composeTestRule.onNodeWithText("Maya Attack & Resistance").assertDoesNotExist()
        composeTestRule.onNodeWithText("Daily Sadhana Habits Timeline").assertDoesNotExist()
        composeTestRule.onNodeWithTag("google_sheets_card").assertDoesNotExist()
        composeTestRule.onNodeWithText("Google Sheets & Visual Graphs").assertDoesNotExist()

        composeTestRule.onNodeWithTag("top_app_bar_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_tracker_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_app_bar_more_button").assertIsDisplayed()

        // Open Analytics again via overflow menu and verify Android system Back button returns cleanly to Home
        composeTestRule.onNodeWithTag("top_app_bar_more_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overflow_menu_analytics_item").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reports_screen").assertIsDisplayed()

        composeTestRule.runOnUiThread {
            onSystemBackTrigger?.invoke()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_tracker_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reports_screen").assertDoesNotExist()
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

        // Open Notes & Learnings via Quick Pulse pill (always opens on Today with no date selector strip)
        composeTestRule.onNodeWithTag("top_app_bar_notes_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("pulse_chip_notes").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notes_learnings_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("date_selector_card").assertDoesNotExist()

        // Today's notes text area must start cleared and not carry forward yesterday's text
        composeTestRule.onNodeWithTag("notes_and_learnings_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("daily_notes_input").assertTextContains("Write your realizations", substring = true)
        composeTestRule.onNodeWithText("Carry-forwarded from", substring = true).assertDoesNotExist()

        // Yesterday's note remains preserved in the Recent Notes & Realizations archive below
        composeTestRule.onNodeWithTag("recent_notes_archive_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(yesterdayNote).assertIsDisplayed()

        // If user navigated to yesterday on Home first, jumping back to Today and opening Notes & Learnings resets cleanly to Today
        composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            viewModel.navigateDate(-1)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("past_day_summary_view").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_app_bar_notes_button").assertDoesNotExist()
        composeTestRule.runOnUiThread {
            viewModel.jumpToToday()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pulse_chip_notes").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notes_learnings_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("date_selector_card").assertDoesNotExist()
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

    @Test
    fun `book reading trend displays header arrow badge and reveals chart canvas on one click`() {
        val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
        val sessions = listOf(4, 3, 2, 1, 0).mapIndexed { idx, daysAgo ->
            val cal = java.util.Calendar.getInstance().apply {
                add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
            }
            val mins = when (daysAgo) {
                0 -> 120L // Current day must be ignored by trends & totals
                4, 3 -> 45L
                else -> 10L
            }
            com.example.data.model.ActivitySession(
                dateKey = dateFormat.format(cal.time),
                activityType = "READING",
                subType = "READING",
                durationMinutes = mins,
                startTimeMillis = cal.timeInMillis - mins * 60_000L,
                endTimeMillis = cal.timeInMillis
            )
        }

        kotlinx.coroutines.runBlocking {
            sessions.forEach { db.activityDao().insertSession(it) }
        }

        composeTestRule.setContent {
            MultiTabTestHost()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("pulse_chip_reading").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Collapsed panel header shows previous days only (45+45+10+10 = 1h 50m, NOT 3h 50m) and Decreasing arrow badge
        composeTestRule.onNodeWithText("Momentum & Trends").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Avg:", substring = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Total: 1h 50m", substring = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("reading_trends_panel_trend_badge", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Decreasing", substring = true).assertIsDisplayed()

        // Chart is hidden until single tap
        composeTestRule.onNodeWithText("Daily Reading").assertDoesNotExist()

        // Single tap immediately expands chart legend & canvas without a second "Book Reading Trend" toggle click
        composeTestRule.onNodeWithTag("reading_trends_panel_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Daily Reading").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Trend & Avg").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("reading_trend_chart_card_toggle").assertDoesNotExist()
        composeTestRule.onNodeWithText("Book Reading Trend").assertDoesNotExist()
    }

    @Test
    fun `chanting and lecture trend strips reflect selected period duration instead of hardcoded 7d`() {
        val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
        val summaries = listOf(3, 2, 1).map { daysAgo ->
            val cal = java.util.Calendar.getInstance().apply {
                add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
            }
            com.example.data.model.DailySummary(
                dateKey = dateFormat.format(cal.time),
                chanted16Rounds = true,
                prabhupadaLectureWatched = true
            )
        }

        kotlinx.coroutines.runBlocking {
            summaries.forEach { db.activityDao().upsertDailySummary(it) }
        }

        composeTestRule.setContent {
            MultiTabTestHost()
        }
        composeTestRule.waitForIdle()

        // 1. Check Chanting Momentum & Trends: default 1 Week -> 7d, switching to 3 Days -> 3d
        composeTestRule.onNodeWithTag("pulse_chip_chanting").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chanting_trends_panel_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("7d trend:", substring = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("7d Consistency Trend").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("chanting_trends_panel_toggle").performScrollTo()
        composeTestRule.onNodeWithTag("filter_chip_three_days").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("3d trend:", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("3d trend:", substring = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("3d Consistency Trend").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("7d trend:", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("7d Consistency Trend").assertDoesNotExist()

        composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
        composeTestRule.waitForIdle()

        // 2. Check Lecture Momentum & Trends: currently 3 Days -> 3d, switching to 1 Week -> 7d
        composeTestRule.onNodeWithTag("pulse_chip_lecture").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lecture_trends_panel_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("3d trend:", substring = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("3d Consistency Trend").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("lecture_trends_panel_toggle").performScrollTo()
        composeTestRule.onNodeWithTag("filter_chip_this_week").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("7d trend:", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("7d trend:", substring = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("7d Consistency Trend").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("3d trend:", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("3d Consistency Trend").assertDoesNotExist()
    }

    @Test
    fun `daily todo pulse button on Home is highlighted only when all items are checked`() {
        val repo = TrackerRepository(db.activityDao(), db.bookDao())
        val todayKey = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
            .format(java.util.Date())

        val (item1Id, item2Id) = kotlinx.coroutines.runBlocking {
            val id1 = repo.addChecklistItem("Read 1 chapter")
            val id2 = repo.addChecklistItem("Review sloka")
            id1 to id2
        }

        composeTestRule.setContent {
            MultiTabTestHost()
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Daily Todo: 0/2").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()

        // 0/2 checked -> not highlighted
        composeTestRule.onNodeWithTag("pulse_chip_daily_todo").performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Daily Todo: 0/2")
            .assertIsNotSelected()

        // 1/2 checked -> still NOT highlighted
        kotlinx.coroutines.runBlocking<Unit> {
            repo.setChecklistCompletion(todayKey, item1Id, true)
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Daily Todo: 1/2").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pulse_chip_daily_todo").performScrollTo()
            .assertTextContains("Daily Todo: 1/2")
            .assertIsNotSelected()

        // 2/2 checked -> all items checked, now highlighted!
        kotlinx.coroutines.runBlocking<Unit> {
            repo.setChecklistCompletion(todayKey, item2Id, true)
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Daily Todo ✓").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pulse_chip_daily_todo").performScrollTo()
            .assertTextContains("Daily Todo ✓")
            .assertIsSelected()

        // Unchecking all / empty state -> not highlighted
        kotlinx.coroutines.runBlocking<Unit> {
            repo.deleteChecklistItem(item1Id)
            repo.deleteChecklistItem(item2Id)
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Daily Todo: Add").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pulse_chip_daily_todo").performScrollTo()
            .assertTextContains("Daily Todo: Add")
            .assertIsNotSelected()
    }

    @Test
    fun `google sheets card renders inside AccountSyncSheet for both signed-in and guest views`() {
        var isSignedInState by mutableStateOf(true)
        composeTestRule.setContent {
            MaterialTheme {
                com.example.ui.components.AccountSyncSheetContent(
                    isSignedIn = isSignedInState,
                    displayName = "Test Sadhaka",
                    email = "test@example.com",
                    syncStatus = com.example.data.firestore.SyncStatus.SYNCED,
                    lastSyncTimeMillis = null,
                    isSigningIn = false,
                    onTriggerManualSync = {},
                    onSignInWithGoogle = {},
                    onSignOut = {},
                    allSummaries = emptyList(),
                    allSessions = emptyList(),
                    allChecklistItems = emptyList(),
                    allCompletions = emptyList(),
                    allBooks = emptyList()
                )
            }
        }
        composeTestRule.waitForIdle()

        // Signed-in state shows Real-time sync active, Sync Now, and Google Sheets & Visual Graphs
        composeTestRule.onNodeWithText("Real-time sync active").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("manual_sync_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("google_sheets_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Google Sheets & Visual Graphs").performScrollTo().assertIsDisplayed()

        // Guest state also shows Sign in with Google AND Google Sheets & Visual Graphs
        isSignedInState = false
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("google_sheets_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Google Sheets & Visual Graphs").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `share report hides Friend for guest, uses name when signed in, and persists daily vs consolidated fields separately`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("sadhana_layout_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val prefs1 = LayoutPreferences(context)
        val repo = TrackerRepository(db.activityDao(), db.bookDao())
        val vm1 = DailyTrackerViewModel(repo, layoutPreferences = prefs1)

        // Guest mode: omits "Friend" and person icon
        val guestDaily = vm1.generateDailyReportText()
        val guestConsolidated = vm1.generateConsolidatedReportText()
        assertFalse(guestDaily.contains("Friend"))
        assertFalse(guestDaily.contains("👤"))
        assertFalse(guestConsolidated.contains("Friend"))
        assertFalse(guestConsolidated.contains("👤"))

        // Explicit signed-in name renders cleanly
        val namedDaily = vm1.generateDailyReportText(userName = "Rajat")
        val namedConsolidated = vm1.generateConsolidatedReportText(userName = "Rajat")
        assertTrue(namedDaily.contains("👤 Rajat"))
        assertTrue(namedConsolidated.contains("👤 Rajat |"))

        // Deselect Lectures and Maya Attack ONLY in Daily; Consolidated remains unaffected
        vm1.toggleDailyShareField(DailyShareField.LECTURES)
        vm1.toggleDailyShareField(DailyShareField.MAYA_ATTACK)

        val filteredDaily = vm1.generateDailyReportText()
        assertFalse(filteredDaily.contains("Prabhupada Lectures"))
        assertFalse(filteredDaily.contains("Strong Maya Attack"))
        assertTrue(filteredDaily.contains("Total Sleep"))

        val untouchedConsolidated = vm1.generateConsolidatedReportText()
        assertTrue(untouchedConsolidated.contains("Lecture Consistency"))
        assertTrue(untouchedConsolidated.contains("Maya Attack Days"))

        // Deselect Reading only in Consolidated
        vm1.toggleConsolidatedShareField(ConsolidatedShareField.READING)

        // Recreate LayoutPreferences and ViewModel to verify persistence across restarts
        val vm2 = DailyTrackerViewModel(repo, layoutPreferences = LayoutPreferences(context))
        val persistedDaily = vm2.generateDailyReportText()
        assertFalse(persistedDaily.contains("Prabhupada Lectures"))
        assertFalse(persistedDaily.contains("Strong Maya Attack"))
        assertTrue(persistedDaily.contains("Book Reading"))

        val persistedConsolidated = vm2.generateConsolidatedReportText()
        assertFalse(persistedConsolidated.contains("Reading Average"))
        assertTrue(persistedConsolidated.contains("Lecture Consistency"))

        vm1.viewModelScope.cancel()
        vm2.viewModelScope.cancel()
    }

    @Test
    fun `share dialog customize panel toggles fields and updates preview live`() {
        composeTestRule.setContent {
            MultiTabTestHost()
        }
        composeTestRule.waitForIdle()

        // Open Daily Activity Card Share dialog from Home bottom card
        composeTestRule.onNodeWithTag("open_share_dialog_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Customize toggle starts collapsed (7/7), preview hides Friend, shows Lectures & Maya Attack
        composeTestRule.onNodeWithText("Customize fields (7/7)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("share_field_chip_lectures").assertDoesNotExist()
        composeTestRule.onNodeWithText("Friend", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Prabhupada Lectures:", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Strong Maya Attack:", substring = true).assertIsDisplayed()

        // Expand Customize fields and uncheck Lectures + Maya Attack
        composeTestRule.onNodeWithTag("share_customize_toggle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("share_field_chip_lectures").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("share_field_chip_maya_attack").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Count updates to 5/7 and live preview omits deselected fields immediately
        composeTestRule.onNodeWithText("Customize fields (5/7)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("share_report_preview_text").performScrollTo()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Prabhupada Lectures:", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Strong Maya Attack:", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Total Sleep:", substring = true).assertIsDisplayed()
    }

    @Test
    fun `consolidated footer matches daily attribution and header footer settings persist independently`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("sadhana_layout_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val repo = TrackerRepository(db.activityDao(), db.bookDao())
        val vm1 = DailyTrackerViewModel(repo, layoutPreferences = LayoutPreferences(context))

        // Unified default footer line for both Daily and Consolidated
        val defaultDaily = vm1.generateDailyReportText()
        val defaultConsolidated = vm1.generateConsolidatedReportText()
        assertTrue(defaultDaily.contains("✨ Logged with Daily Sadhana Tracker"))
        assertTrue(defaultConsolidated.contains("✨ Logged with Daily Sadhana Tracker"))
        assertFalse(defaultConsolidated.contains("Keep up the steady sadhana!"))

        // Configure Daily header/footer and keep app footer ON
        vm1.updateDailyShareHeader("Haribol Group!")
        vm1.updateDailyShareFooter("Please share your updates")

        // Configure Consolidated header/footer and turn app footer OFF
        vm1.updateConsolidatedShareHeader("Weekly Sadhana Circle")
        vm1.updateConsolidatedShareFooter("Staying steady together")
        vm1.setConsolidatedIncludeAppFooter(false)

        val customDaily = vm1.generateDailyReportText()
        assertTrue(customDaily.startsWith("Haribol Group!"))
        assertTrue(customDaily.contains("Please share your updates"))
        assertTrue(customDaily.contains("✨ Logged with Daily Sadhana Tracker"))

        val customConsolidated = vm1.generateConsolidatedReportText()
        assertTrue(customConsolidated.startsWith("Weekly Sadhana Circle"))
        assertTrue(customConsolidated.contains("Staying steady together"))
        assertFalse(customConsolidated.contains("✨ Logged with Daily Sadhana Tracker"))

        // Recreate ViewModel & LayoutPreferences to verify automatic persistence across sessions
        val vm2 = DailyTrackerViewModel(repo, layoutPreferences = LayoutPreferences(context))
        val persistedDaily = vm2.generateDailyReportText()
        assertTrue(persistedDaily.startsWith("Haribol Group!"))
        assertTrue(persistedDaily.contains("Please share your updates"))
        assertTrue(persistedDaily.contains("✨ Logged with Daily Sadhana Tracker"))

        val persistedConsolidated = vm2.generateConsolidatedReportText()
        assertTrue(persistedConsolidated.startsWith("Weekly Sadhana Circle"))
        assertTrue(persistedConsolidated.contains("Staying steady together"))
        assertFalse(persistedConsolidated.contains("✨ Logged with Daily Sadhana Tracker"))

        // Clearing custom footer with app footer OFF leaves no trailing divider
        vm2.updateConsolidatedShareFooter("   ")
        val noFooterConsolidated = vm2.generateConsolidatedReportText()
        assertFalse(noFooterConsolidated.trimEnd().endsWith("━━━━━━━━━━━━━━━━━━━━━━━━━"))

        vm1.viewModelScope.cancel()
        vm2.viewModelScope.cancel()
    }

    @Test
    fun `share dialog header footer inputs and app footer switch update preview live`() {
        composeTestRule.setContent {
            MultiTabTestHost()
        }
        composeTestRule.waitForIdle()

        // Open Daily Activity Card Share dialog
        composeTestRule.onNodeWithTag("open_share_dialog_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Expand Customize panel
        composeTestRule.onNodeWithTag("share_customize_toggle").performClick()
        composeTestRule.waitForIdle()

        // Enter custom header & footer and verify live preview updates
        composeTestRule.onNodeWithTag("share_header_input").performScrollTo().performTextInput("Hare Krishna!")
        composeTestRule.onNodeWithTag("share_footer_input").performScrollTo().performTextInput("Inspiring day")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("share_report_preview_text").assertTextContains("Hare Krishna!", substring = true)
        composeTestRule.onNodeWithTag("share_report_preview_text").assertTextContains("Inspiring day", substring = true)
        composeTestRule.onNodeWithTag("share_report_preview_text").assertTextContains("✨ Logged with Daily Sadhana Tracker", substring = true)

        // Toggle off built-in app footer and verify preview drops it immediately
        composeTestRule.onNodeWithTag("share_app_footer_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("share_report_preview_text").assertTextContains("Inspiring day", substring = true)
        composeTestRule.onNodeWithText("✨ Logged with Daily Sadhana Tracker", substring = true).assertDoesNotExist()

        // Clear custom header via clear icon button
        composeTestRule.onNodeWithTag("share_clear_header_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Hare Krishna!", substring = true).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w420dp-h840dp")
    fun `glowing dot cycles quick pulse with fixed heading, full-height card, and bottom share card`() {
        composeTestRule.setContent {
            Box(modifier = Modifier.size(width = 400.dp, height = 780.dp)) {
                MultiTabTestHost()
            }
        }
        composeTestRule.waitForIdle()

        val cardBounds = composeTestRule.onNodeWithTag("daily_pulse_overview_card")
            .fetchSemanticsNode()
            .boundsInRoot
        val shareCardBounds = composeTestRule.onNodeWithTag("share_daily_card")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val rootHeightPx = with(composeTestRule.density) { 780.dp.toPx() }
        val innerPaddingPx = with(composeTestRule.density) { 14.dp.toPx() }
        val screenPadPx = with(composeTestRule.density) { 16.dp.toPx() }
        val minHeightPx = with(composeTestRule.density) { 56.dp.toPx() } - 0.5f
        val dotExpectedPx = with(composeTestRule.density) { 32.dp.toPx() }

        // ShareTodayCard rests anchored near the bottom of the screen
        assertTrue(
            "ShareTodayCard should sit anchored at the bottom of the screen",
            kotlin.math.abs((rootHeightPx - screenPadPx) - shareCardBounds.bottom) < 16f
        )
        // Quick Pulse card extends vertically down to meet ShareTodayCard
        assertTrue(
            "Quick Pulse card should stretch down near ShareTodayCard",
            (shareCardBounds.top - cardBounds.bottom) <= with(composeTestRule.density) { 20.dp.toPx() }
        )

        // Check pill heights >= 56dp and glowing dot size == 32dp centered at bottom inside card
        val chipTags = listOf(
            "pulse_chip_sleep",
            "pulse_chip_chanting",
            "pulse_chip_reading",
            "pulse_chip_lecture",
            "pulse_chip_daily_todo",
            "pulse_chip_maya",
            "pulse_chip_notes"
        )
        chipTags.forEach { tag ->
            val bounds = composeTestRule.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue("Expected pill height >= 56dp, was ${bounds.height}", bounds.height >= minHeightPx)
        }

        val dotNode = composeTestRule.onNodeWithTag("pulse_position_glow_dot").assertIsDisplayed()
        val priorityDotNode = composeTestRule.onNodeWithTag("pulse_priority_glow_dot").assertIsDisplayed()
        val dotBounds = dotNode.fetchSemanticsNode().boundsInRoot
        val priorityBounds = priorityDotNode.fetchSemanticsNode().boundsInRoot
        assertTrue("Expected 32dp dot width, was ${dotBounds.width}", kotlin.math.abs(dotBounds.width - dotExpectedPx) < 2f)
        assertTrue("Expected 32dp dot height, was ${dotBounds.height}", kotlin.math.abs(dotBounds.height - dotExpectedPx) < 2f)
        assertTrue("Expected 32dp priority dot width, was ${priorityBounds.width}", kotlin.math.abs(priorityBounds.width - dotExpectedPx) < 2f)
        assertTrue("Expected 32dp priority dot height, was ${priorityBounds.height}", kotlin.math.abs(priorityBounds.height - dotExpectedPx) < 2f)
        assertTrue("Priority red dot should sit to the right of the position dot", priorityBounds.left > dotBounds.right)
        val pairCenterX = (dotBounds.left + priorityBounds.right) / 2f
        val cardCenterX = (cardBounds.left + cardBounds.right) / 2f
        assertTrue("Glowing dot pair should sit horizontally centered", kotlin.math.abs(pairCenterX - cardCenterX) < 6f)

        composeTestRule.onNodeWithText("Today's Quick Pulse").assertDoesNotExist()
        composeTestRule.onNodeWithTag("quick_pulse_header_row").assertDoesNotExist()

        fun assertPillsAtTopOfCanvas() {
            val canvasBounds = composeTestRule.onNodeWithTag("quick_pulse_canvas_box").fetchSemanticsNode().boundsInRoot
            val flowBounds = composeTestRule.onNodeWithTag("quick_pulse_pills_flow").fetchSemanticsNode().boundsInRoot
            assertTrue("Pills should anchor at top of canvas", kotlin.math.abs(flowBounds.top - canvasBounds.top) < 6f)
        }

        fun assertPillsAtBottomOfCanvas() {
            val canvasBounds = composeTestRule.onNodeWithTag("quick_pulse_canvas_box").fetchSemanticsNode().boundsInRoot
            val flowBounds = composeTestRule.onNodeWithTag("quick_pulse_pills_flow").fetchSemanticsNode().boundsInRoot
            assertTrue("Pills should anchor at bottom of canvas", kotlin.math.abs(flowBounds.bottom - canvasBounds.bottom) < 6f)
        }

        fun firstRowBounds(): List<androidx.compose.ui.geometry.Rect> {
            val all = chipTags.map { composeTestRule.onNodeWithTag(it).fetchSemanticsNode().boundsInRoot }
            val topY = all.first().top
            return all.filter { kotlin.math.abs(it.top - topY) < 4f }
        }

        fun assertRightAligned() {
            val firstRowRight = firstRowBounds().maxOf { it.right }
            assertTrue(
                "First row should align flush to right edge",
                kotlin.math.abs((cardBounds.right - innerPaddingPx) - firstRowRight) < 8f
            )
        }

        fun assertLeftAligned() {
            val firstRowLeft = firstRowBounds().minOf { it.left }
            assertTrue(
                "First row should align flush to left edge",
                kotlin.math.abs((cardBounds.left + innerPaddingPx) - firstRowLeft) < 8f
            )
        }

        fun assertCenterAligned() {
            val row = firstRowBounds()
            val leftGap = row.minOf { it.left } - (cardBounds.left + innerPaddingPx)
            val rightGap = (cardBounds.right - innerPaddingPx) - row.maxOf { it.right }
            assertTrue("First row should be horizontally centered", kotlin.math.abs(leftGap - rightGap) < 8f)
        }

        // Initial: CENTER (pills centered at bottom of canvas)
        assertPillsAtBottomOfCanvas()
        assertCenterAligned()

        // Press 1 -> RIGHT_TOP (pills at top-right of canvas)
        dotNode.performClick()
        composeTestRule.waitForIdle()
        assertPillsAtTopOfCanvas()
        assertRightAligned()

        // Press 2 -> RIGHT_BOTTOM (pills at bottom-right of canvas)
        dotNode.performClick()
        composeTestRule.waitForIdle()
        assertPillsAtBottomOfCanvas()
        assertRightAligned()

        // Press 3 -> LEFT_BOTTOM (pills at bottom-left of canvas)
        dotNode.performClick()
        composeTestRule.waitForIdle()
        assertPillsAtBottomOfCanvas()
        assertLeftAligned()

        // Press 4 -> LEFT_TOP (pills at top-left of canvas)
        dotNode.performClick()
        composeTestRule.waitForIdle()
        assertPillsAtTopOfCanvas()
        assertLeftAligned()

        // Press 5 -> back to CENTER (pills centered at bottom of canvas)
        dotNode.performClick()
        composeTestRule.waitForIdle()
        assertPillsAtBottomOfCanvas()
        assertCenterAligned()
    }

    @Test
    fun `quick pulse position persists automatically across viewmodel restarts`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("sadhana_layout_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val repo = TrackerRepository(db.activityDao(), db.bookDao())
        val vm1 = DailyTrackerViewModel(repo, layoutPreferences = LayoutPreferences(context))

        org.junit.Assert.assertEquals(QuickPulsePosition.CENTER, vm1.quickPulsePosition.value)
        vm1.cycleQuickPulsePosition()
        org.junit.Assert.assertEquals(QuickPulsePosition.RIGHT_TOP, vm1.quickPulsePosition.value)
        vm1.cycleQuickPulsePosition()
        org.junit.Assert.assertEquals(QuickPulsePosition.RIGHT_BOTTOM, vm1.quickPulsePosition.value)

        // Restart ViewModel with persisted LayoutPreferences
        val vm2 = DailyTrackerViewModel(repo, layoutPreferences = LayoutPreferences(context))
        org.junit.Assert.assertEquals(QuickPulsePosition.RIGHT_BOTTOM, vm2.quickPulsePosition.value)

        vm2.cycleQuickPulsePosition()
        org.junit.Assert.assertEquals(QuickPulsePosition.LEFT_BOTTOM, vm2.quickPulsePosition.value)

        val vm3 = DailyTrackerViewModel(repo, layoutPreferences = LayoutPreferences(context))
        org.junit.Assert.assertEquals(QuickPulsePosition.LEFT_BOTTOM, vm3.quickPulsePosition.value)

        vm1.viewModelScope.cancel()
        vm2.viewModelScope.cancel()
        vm3.viewModelScope.cancel()
    }

    @Test
    fun `priority logic enforces chanting first, two-week reading target average, lecture tie, and daily todo last`() {
        val nowCal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 10)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val nowMillis = nowCal.timeInMillis
        val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
        val todayKey = dateFormat.format(nowCal.time)

        // Build 14 prior days of reading averaging 30 min/day (420 min / 14 days = 30m)
        val priorSessions = (1..14).map { daysAgo ->
            val cal = (nowCal.clone() as java.util.Calendar).apply {
                add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
            }
            ActivitySession(
                dateKey = dateFormat.format(cal.time),
                activityType = "READING",
                subType = "READING",
                durationMinutes = 30L,
                startTimeMillis = cal.timeInMillis,
                endTimeMillis = cal.timeInMillis + 30 * 60_000L
            )
        }

        val targetMinutes = DailyTrackerViewModel.computeReadingTargetMinutes(
            sessions = priorSessions,
            summaries = emptyList(),
            checklistCompletions = emptyList(),
            nowMillis = nowMillis
        )
        assertEquals(30L, targetMinutes)

        val pendingTodo = ChecklistEntry(ChecklistItem(id = 1L, title = "Ekadashi prep"), isCompleted = false)
        val doneTodo = ChecklistEntry(ChecklistItem(id = 1L, title = "Ekadashi prep"), isCompleted = true)
        val completedReadingToday = listOf(
            ActivitySession(
                dateKey = todayKey,
                activityType = "READING",
                subType = "READING",
                durationMinutes = 30L,
                startTimeMillis = nowMillis - 30 * 60_000L,
                endTimeMillis = nowMillis
            )
        )
        val partialReadingToday = listOf(
            ActivitySession(
                dateKey = todayKey,
                activityType = "READING",
                subType = "READING",
                durationMinutes = 20L,
                startTimeMillis = nowMillis - 20 * 60_000L,
                endTimeMillis = nowMillis
            )
        )

        // 1. Chanting incomplete -> always OpenChanting regardless of reading/lecture/todo
        assertEquals(
            QuickPulsePriorityAction.OpenChanting,
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = DailySummary(dateKey = todayKey, chanted16Rounds = false, prabhupadaLectureWatched = false),
                sessionsToday = emptyList(),
                checklistToday = listOf(pendingTodo),
                targetReadingMinutes = targetMinutes,
                nowMillis = nowMillis
            )
        )

        // 2. Chanting done + BOTH Reading (< 30m avg) and Lecture pending -> ChooseReadingOrLecture
        assertEquals(
            QuickPulsePriorityAction.ChooseReadingOrLecture(todayReadingMinutes = 20L, targetReadingMinutes = 30L),
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = DailySummary(dateKey = todayKey, chanted16Rounds = true, prabhupadaLectureWatched = false),
                sessionsToday = partialReadingToday,
                checklistToday = listOf(pendingTodo),
                targetReadingMinutes = targetMinutes,
                nowMillis = nowMillis
            )
        )

        // 3. Chanting done + Lecture done + Reading below 2-week average -> OpenReading
        assertEquals(
            QuickPulsePriorityAction.OpenReading,
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = DailySummary(dateKey = todayKey, chanted16Rounds = true, prabhupadaLectureWatched = true),
                sessionsToday = partialReadingToday,
                checklistToday = listOf(pendingTodo),
                targetReadingMinutes = targetMinutes,
                nowMillis = nowMillis
            )
        )

        // 4. Chanting done + Reading meets 2-week average (>= 30m) + Lecture pending -> OpenLecture
        assertEquals(
            QuickPulsePriorityAction.OpenLecture,
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = DailySummary(dateKey = todayKey, chanted16Rounds = true, prabhupadaLectureWatched = false),
                sessionsToday = completedReadingToday,
                checklistToday = listOf(pendingTodo),
                targetReadingMinutes = targetMinutes,
                nowMillis = nowMillis
            )
        )

        // 5. Chanting, Reading (>= target), and Lecture all done + unchecked Todo -> OpenDailyTodo
        assertEquals(
            QuickPulsePriorityAction.OpenDailyTodo,
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = DailySummary(dateKey = todayKey, chanted16Rounds = true, prabhupadaLectureWatched = true),
                sessionsToday = completedReadingToday,
                checklistToday = listOf(pendingTodo),
                targetReadingMinutes = targetMinutes,
                nowMillis = nowMillis
            )
        )

        // 6. All completed -> AllCompleted
        assertEquals(
            QuickPulsePriorityAction.AllCompleted,
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = DailySummary(dateKey = todayKey, chanted16Rounds = true, prabhupadaLectureWatched = true),
                sessionsToday = completedReadingToday,
                checklistToday = listOf(doneTodo),
                targetReadingMinutes = targetMinutes,
                nowMillis = nowMillis
            )
        )
    }

    @Test
    fun `red priority dot routes to Chanting first and offers Reading or Lecture dialog once Chanting is completed`() {
        val morningCal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 10)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        viewModel.priorityClockMillisProvider = { morningCal.timeInMillis }

        composeTestRule.setContent {
            MultiTabTestHost()
        }
        composeTestRule.waitForIdle()

        // Chanting incomplete by default -> tapping red priority dot opens Chanting directly
        composeTestRule.onNodeWithTag("pulse_priority_glow_dot").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chanted_16_rounds_section_card").performScrollTo().assertIsDisplayed()

        // Return Home via system Back and mark Chanting completed
        composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            viewModel.toggleChanted16Rounds(true)
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Chanting ✓").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()

        // Both Reading and Lecture are now pending -> tapping red priority dot opens minimal chooser dialog
        composeTestRule.onNodeWithTag("pulse_priority_glow_dot").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reading_or_lecture_priority_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Choose Next Activity").assertDoesNotExist()
        composeTestRule.onNodeWithText("Book Reading and Prabhupada Lectures both have equal priority right now.").assertDoesNotExist()
        composeTestRule.onNodeWithTag("priority_choice_reading_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("priority_choice_lecture_button").assertIsDisplayed()

        // Tapping Book Reading routes to Reading screen
        composeTestRule.onNodeWithTag("priority_choice_reading_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reading_section_card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `updateReadingSessionTimes fixes forgotten timer duration for both running and completed sessions`() {
        val repo = TrackerRepository(db.activityDao(), db.bookDao())
        val todayKey = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
            .format(java.util.Date())
        val baseCal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 8)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val startMs = baseCal.timeInMillis
        val forgottenEndMs = startMs + 240L * 60_000L // 4 hours left running by mistake
        val correctedEndMs = startMs + 35L * 60_000L

        kotlinx.coroutines.runBlocking {
            val completedId = db.activityDao().insertSession(
                ActivitySession(
                    dateKey = todayKey,
                    activityType = "READING",
                    subType = "READING",
                    startTimeMillis = startMs,
                    endTimeMillis = forgottenEndMs,
                    durationMinutes = 240L,
                    bookTitle = "Bhagavad Gita As It Is"
                )
            )
            repo.updateReadingSessionTimes(completedId, startMs, correctedEndMs)
            val updatedCompleted = db.activityDao().getSessionById(completedId)
            assertEquals(35L, updatedCompleted?.durationMinutes)
            assertEquals(correctedEndMs, updatedCompleted?.endTimeMillis)

            // Active running session where user forgot to stop timer can also be finished with actual duration
            val activeId = db.activityDao().insertSession(
                ActivitySession(
                    dateKey = todayKey,
                    activityType = "READING",
                    subType = "READING",
                    startTimeMillis = startMs,
                    endTimeMillis = null,
                    durationMinutes = 0L,
                    bookTitle = "Srimad Bhagavatam - Canto 1"
                )
            )
            val actualEndMs = startMs + 20L * 60_000L
            repo.updateReadingSessionTimes(activeId, startMs, actualEndMs)
            val finishedActive = db.activityDao().getSessionById(activeId)
            assertFalse(finishedActive?.isRunning ?: true)
            assertEquals(20L, finishedActive?.durationMinutes)
            assertEquals(actualEndMs, finishedActive?.endTimeMillis)
        }
    }

    @Test
    fun `book reading session edit dialog updates completed and running session durations in UI`() {
        val todayKey = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
            .format(java.util.Date())
        val baseCal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 7)
            set(java.util.Calendar.MINUTE, 30)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val startMs = baseCal.timeInMillis
        val forgottenEndMs = startMs + 180L * 60_000L // 3h accidentally left running

        val sessionId = kotlinx.coroutines.runBlocking {
            db.activityDao().insertSession(
                ActivitySession(
                    dateKey = todayKey,
                    activityType = "READING",
                    subType = "READING",
                    startTimeMillis = startMs,
                    endTimeMillis = forgottenEndMs,
                    durationMinutes = 180L,
                    bookTitle = "Bhagavad Gita As It Is"
                )
            )
        }

        composeTestRule.setContent {
            MultiTabTestHost()
        }
        composeTestRule.waitForIdle()

        // Navigate to Book Reading screen
        composeTestRule.onNodeWithTag("pulse_chip_reading").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reading_section_card").performScrollTo().assertIsDisplayed()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("3h", substring = false).fetchSemanticsNodes().size >= 2
        }

        // Tap Edit on the reading session and correct duration via "Set mins"
        composeTestRule.onNodeWithTag("edit_reading_session_$sessionId").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("edit_reading_session_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("edit_reading_start_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("edit_reading_end_card").assertIsDisplayed()

        composeTestRule.onNodeWithTag("edit_reading_set_duration_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("edit_reading_duration_minutes_input").performTextReplacement("25")
        composeTestRule.onNodeWithTag("edit_reading_apply_duration_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("edit_reading_save_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("25m", substring = false).fetchSemanticsNodes().size >= 2
        }
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithText("3h", substring = false).fetchSemanticsNodes().isEmpty())
    }

    @Test
    @Config(qualifiers = "w420dp-h840dp")
    fun `green alignment dot appears on all 6 sub-screens, cycles top center bottom, and uses full screen when Momentum & Trends expands`() {
        composeTestRule.setContent {
            Box(modifier = Modifier.size(width = 400.dp, height = 780.dp)) {
                MultiTabTestHost()
            }
        }
        composeTestRule.waitForIdle()

        // 1. Chanting: verify Top -> Center -> Bottom alignment cycling and Momentum & Trends full-screen expansion
        composeTestRule.onNodeWithTag("pulse_chip_chanting").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sadhana_tab_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sadhana_tab_screen_alignment_footer").assertIsDisplayed()
        val dotNode = composeTestRule.onNodeWithTag("subscreen_alignment_glow_dot").assertIsDisplayed()
        val footerBounds = composeTestRule.onNodeWithTag("sadhana_tab_screen_alignment_footer").fetchSemanticsNode().boundsInRoot
        val padPx = with(composeTestRule.density) { 16.dp.toPx() }

        val topBounds = composeTestRule.onNodeWithTag("sadhana_tab_screen_content").fetchSemanticsNode().boundsInRoot
        assertTrue("Default TOP alignment should place content near top", topBounds.top <= padPx + 8f)

        // Tap 1 -> CENTER
        dotNode.performClick()
        composeTestRule.waitForIdle()
        val centerBounds = composeTestRule.onNodeWithTag("sadhana_tab_screen_content").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "CENTER alignment should move content down from top (top=${topBounds.top}, center=${centerBounds.top})",
            centerBounds.top > topBounds.top + 40f
        )
        val topGap = centerBounds.top
        val bottomGap = footerBounds.top - centerBounds.bottom
        assertTrue(
            "CENTER alignment should roughly balance top and bottom gaps (topGap=$topGap, bottomGap=$bottomGap)",
            kotlin.math.abs(topGap - bottomGap) < 40f
        )

        // Tap 2 -> BOTTOM
        dotNode.performClick()
        composeTestRule.waitForIdle()
        val bottomBounds = composeTestRule.onNodeWithTag("sadhana_tab_screen_content").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "BOTTOM alignment should move content lower than CENTER (center=${centerBounds.bottom}, bottom=${bottomBounds.bottom})",
            bottomBounds.bottom > centerBounds.bottom + 40f
        )
        assertTrue(
            "BOTTOM alignment should rest right above alignment footer (contentBottom=${bottomBounds.bottom}, footerTop=${footerBounds.top})",
            kotlin.math.abs((footerBounds.top - padPx) - bottomBounds.bottom) < 12f
        )

        // Expand Momentum & Trends while in BOTTOM alignment -> footer disappears and content uses full screen from top
        composeTestRule.onNodeWithTag("chanting_trends_panel_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sadhana_tab_screen_alignment_footer").assertDoesNotExist()
        composeTestRule.onNodeWithTag("subscreen_alignment_glow_dot").assertDoesNotExist()
        val expandedTopBounds = composeTestRule.onNodeWithTag("sadhana_tab_screen_content").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expanded Momentum & Trends should utilize full screen from top (expandedTop=${expandedTopBounds.top}, bottomTop=${bottomBounds.top})",
            expandedTopBounds.top < bottomBounds.top - 40f
        )

        // Collapse Momentum & Trends -> restores footer and saved BOTTOM alignment
        composeTestRule.onNodeWithTag("chanting_trends_panel_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sadhana_tab_screen_alignment_footer").assertIsDisplayed()
        composeTestRule.onNodeWithTag("subscreen_alignment_glow_dot").assertIsDisplayed()
        val restoredBottomBounds = composeTestRule.onNodeWithTag("sadhana_tab_screen_content").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Collapsing Momentum & Trends should restore BOTTOM alignment",
            restoredBottomBounds.bottom > centerBounds.bottom + 40f
        )

        // Tap 3 -> back to TOP
        composeTestRule.onNodeWithTag("subscreen_alignment_glow_dot").performClick()
        composeTestRule.waitForIdle()
        val cycledTopBounds = composeTestRule.onNodeWithTag("sadhana_tab_screen_content").fetchSemanticsNode().boundsInRoot
        assertTrue("Cycling past BOTTOM should return to TOP", cycledTopBounds.top <= padPx + 8f)

        composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
        composeTestRule.waitForIdle()

        // 2. Verify green alignment dot is present on Sleep, Reading, Lecture, Daily TODO, Maya, and Notes
        val screenChecks = listOf(
            "pulse_chip_sleep" to "sleep_tab_screen",
            "pulse_chip_reading" to "sadhana_tab_screen",
            "pulse_chip_lecture" to "sadhana_tab_screen",
            "pulse_chip_daily_todo" to "daily_todo_tab_screen",
            "pulse_chip_maya" to "maya_tab_screen",
            "pulse_chip_notes" to "notes_learnings_screen"
        )
        screenChecks.forEach { (chipTag, screenTag) ->
            composeTestRule.onNodeWithTag(chipTag).assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag(screenTag).assertIsDisplayed()
            composeTestRule.onNodeWithTag("subscreen_alignment_glow_dot").assertIsDisplayed()

            if (screenTag == "maya_tab_screen") {
                // Expanding Maya trend card also utilizes full screen space without alignment footer
                composeTestRule.onNodeWithTag("maya_attack_chart_card_toggle").performScrollTo().performClick()
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("maya_tab_screen_alignment_footer").assertDoesNotExist()
                composeTestRule.onNodeWithTag("maya_attack_chart_card_toggle").performScrollTo().performClick()
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("maya_tab_screen_alignment_footer").assertIsDisplayed()
            }

            composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
            composeTestRule.waitForIdle()
        }
    }

    @Test
    @Config(qualifiers = "w420dp-h840dp")
    fun `notes and learnings view hides top bar, aligns via green dot, renames View All to Edit, and Load More makes all old notes scrollable`() {
        val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
        kotlinx.coroutines.runBlocking {
            val repo = TrackerRepository(db.activityDao(), db.bookDao())
            for (daysAgo in 1..7) {
                val cal = java.util.Calendar.getInstance().apply {
                    add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
                }
                repo.updateDailyNotes(dateFormat.format(cal.time), "Realization from day $daysAgo")
            }
        }

        composeTestRule.setContent {
            Box(modifier = Modifier.size(width = 400.dp, height = 780.dp)) {
                MultiTabTestHost()
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("pulse_chip_notes").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Consistent with other sub-screens: no top back button or menu, green dot at bottom, and compact fixed content
        composeTestRule.onNodeWithTag("notes_learnings_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_app_bar_back_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("top_app_bar_more_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("notes_learnings_screen_alignment_footer").assertIsDisplayed()
        val dotNode = composeTestRule.onNodeWithTag("subscreen_alignment_glow_dot").assertIsDisplayed()
        val footerBounds = composeTestRule.onNodeWithTag("notes_learnings_screen_alignment_footer").fetchSemanticsNode().boundsInRoot
        val padPx = with(composeTestRule.density) { 16.dp.toPx() }

        val topBounds = composeTestRule.onNodeWithTag("notes_learnings_screen_content").fetchSemanticsNode().boundsInRoot
        assertTrue("Compact Notes & Learnings should fit above footer without overflowing", topBounds.bottom <= footerBounds.top + 2f)

        // Tap green dot -> cycles to CENTER then BOTTOM
        dotNode.performClick()
        composeTestRule.waitForIdle()
        val centerBounds = composeTestRule.onNodeWithTag("notes_learnings_screen_content").fetchSemanticsNode().boundsInRoot
        assertTrue("CENTER alignment should move Notes & Learnings down", centerBounds.top > topBounds.top + 20f)

        dotNode.performClick()
        composeTestRule.waitForIdle()
        val bottomBounds = composeTestRule.onNodeWithTag("notes_learnings_screen_content").fetchSemanticsNode().boundsInRoot
        assertTrue("BOTTOM alignment should align Notes & Learnings to bottom", bottomBounds.bottom > centerBounds.bottom + 20f)
        assertTrue(kotlin.math.abs((footerBounds.top - padPx) - bottomBounds.bottom) < 12f)

        // Recent Notes & Realizations uses "Edit" instead of "View All" and offers "Load More" for older notes
        composeTestRule.onNodeWithTag("recent_notes_archive_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("View All", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithTag("notes_edit_history_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Edit").assertIsDisplayed()
        composeTestRule.onNodeWithText("Realization from day 1").assertIsDisplayed()
        composeTestRule.onNodeWithText("Realization from day 7").assertDoesNotExist()

        // Clicking "Load More" turns Recent Notes & Realizations into a full-screen scrollable archive with all old notes
        composeTestRule.onNodeWithTag("notes_load_more_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notes_learnings_screen_alignment_footer").assertDoesNotExist()
        composeTestRule.onNodeWithTag("recent_notes_scrollable_list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("recent_notes_scrollable_list").performScrollToIndex(6)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Realization from day 7").assertIsDisplayed()

        // "Show Less" collapses back to fixed aligned view with green dot restored
        composeTestRule.onNodeWithTag("notes_show_less_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notes_learnings_screen_alignment_footer").assertIsDisplayed()
        composeTestRule.onNodeWithTag("subscreen_alignment_glow_dot").assertIsDisplayed()

        // Tapping "Edit" opens the Learnings & Notes History editing sheet
        composeTestRule.onNodeWithTag("notes_edit_history_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("learnings_history_sheet").assertIsDisplayed()
    }

    @Test
    fun `sub-screen alignments persist permanently per screen across viewmodel restarts`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("sadhana_layout_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val repo = TrackerRepository(db.activityDao(), db.bookDao())
        val vm1 = DailyTrackerViewModel(repo, layoutPreferences = LayoutPreferences(context))

        SubScreenKey.entries.forEach { key ->
            assertEquals(SubScreenAlignment.TOP, vm1.subScreenAlignments.value[key])
        }

        vm1.cycleSubScreenAlignment(SubScreenKey.SLEEP) // TOP -> CENTER
        vm1.cycleSubScreenAlignment(SubScreenKey.CHANTING) // TOP -> CENTER
        vm1.cycleSubScreenAlignment(SubScreenKey.CHANTING) // CENTER -> BOTTOM
        vm1.cycleSubScreenAlignment(SubScreenKey.READING) // TOP -> CENTER
        vm1.cycleSubScreenAlignment(SubScreenKey.LECTURES) // TOP -> CENTER
        vm1.cycleSubScreenAlignment(SubScreenKey.LECTURES) // CENTER -> BOTTOM
        vm1.cycleSubScreenAlignment(SubScreenKey.DAILY_TODO) // TOP -> CENTER
        vm1.cycleSubScreenAlignment(SubScreenKey.MAYA) // TOP -> CENTER
        vm1.cycleSubScreenAlignment(SubScreenKey.MAYA) // CENTER -> BOTTOM
        vm1.cycleSubScreenAlignment(SubScreenKey.NOTES) // TOP -> CENTER
        vm1.cycleSubScreenAlignment(SubScreenKey.NOTES) // CENTER -> BOTTOM

        // Simulate app restart with fresh ViewModel backed by LayoutPreferences
        val vm2 = DailyTrackerViewModel(repo, layoutPreferences = LayoutPreferences(context))
        assertEquals(SubScreenAlignment.CENTER, vm2.subScreenAlignments.value[SubScreenKey.SLEEP])
        assertEquals(SubScreenAlignment.BOTTOM, vm2.subScreenAlignments.value[SubScreenKey.CHANTING])
        assertEquals(SubScreenAlignment.CENTER, vm2.subScreenAlignments.value[SubScreenKey.READING])
        assertEquals(SubScreenAlignment.BOTTOM, vm2.subScreenAlignments.value[SubScreenKey.LECTURES])
        assertEquals(SubScreenAlignment.CENTER, vm2.subScreenAlignments.value[SubScreenKey.DAILY_TODO])
        assertEquals(SubScreenAlignment.BOTTOM, vm2.subScreenAlignments.value[SubScreenKey.MAYA])
        assertEquals(SubScreenAlignment.BOTTOM, vm2.subScreenAlignments.value[SubScreenKey.NOTES])

        vm2.cycleSubScreenAlignment(SubScreenKey.SLEEP) // CENTER -> BOTTOM
        vm2.cycleSubScreenAlignment(SubScreenKey.CHANTING) // BOTTOM -> TOP
        vm2.cycleSubScreenAlignment(SubScreenKey.NOTES) // BOTTOM -> TOP

        val vm3 = DailyTrackerViewModel(repo, layoutPreferences = LayoutPreferences(context))
        assertEquals(SubScreenAlignment.BOTTOM, vm3.subScreenAlignments.value[SubScreenKey.SLEEP])
        assertEquals(SubScreenAlignment.TOP, vm3.subScreenAlignments.value[SubScreenKey.CHANTING])
        assertEquals(SubScreenAlignment.TOP, vm3.subScreenAlignments.value[SubScreenKey.NOTES])

        vm1.viewModelScope.cancel()
        vm2.viewModelScope.cancel()
        vm3.viewModelScope.cancel()
    }

    @Test
    @Config(qualifiers = "w420dp-h840dp")
    fun `sleep screen displays logged-day average, transparent count, and quick backfill logs missed days`() {
        val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
        val todayCal = java.util.Calendar.getInstance()
        val yesterdayKey = (todayCal.clone() as java.util.Calendar).apply {
            add(java.util.Calendar.DAY_OF_YEAR, -1)
        }.let { dateFormat.format(it.time) }

        // Log 7h (420m) sleep for daysAgo = 4..7 (4 of 7 days logged); daysAgo = 1..3 are missed
        kotlinx.coroutines.runBlocking {
            val dao = db.activityDao()
            for (daysAgo in 4..7) {
                val cal = (todayCal.clone() as java.util.Calendar).apply {
                    add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
                }
                val key = dateFormat.format(cal.time)
                val startMs = cal.timeInMillis - 420L * 60_000L
                val endMs = cal.timeInMillis
                dao.insertSession(
                    ActivitySession(
                        dateKey = key,
                        activityType = "SLEEP",
                        subType = "NIGHT_SLEEP",
                        startTimeMillis = startMs,
                        endTimeMillis = endMs,
                        durationMinutes = 420L
                    )
                )
            }
        }

        composeTestRule.setContent {
            Box(modifier = Modifier.size(width = 400.dp, height = 780.dp)) {
                MultiTabTestHost()
            }
        }
        composeTestRule.waitForIdle()

        // Navigate to Sleep screen
        composeTestRule.onNodeWithTag("pulse_chip_sleep").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Collapsed Momentum & Trends shows 7h 0m (not 4h) and transparent "4 of 7 days logged"
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("4 of 7 days logged", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Avg 7h/day • 4 of 7 days logged", substring = true)
            .performScrollTo()
            .assertIsDisplayed()

        // Quick backfill shortcut shows 3 unlogged sleep days
        composeTestRule.onNodeWithTag("sleep_quick_backfill_shortcut")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("3 unlogged sleep days in period", substring = true)
            .assertIsDisplayed()

        // Tap quick backfill shortcut -> picker dialog lists missed dates -> select Yesterday
        composeTestRule.onNodeWithTag("sleep_quick_backfill_shortcut").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("missed_sleep_picker_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("missed_sleep_date_$yesterdayKey")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        // RetroactiveSleepDialog opens targeted to yesterday
        composeTestRule.onNodeWithText("For Night of $yesterdayKey").assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_retroactive_sleep_button").performClick()
        composeTestRule.waitForIdle()

        // After saving yesterday's sleep, logged count updates to 5 of 7 days and missed count drops to 2
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("5 of 7 days logged", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("2 unlogged sleep days in period", substring = true)
            .performScrollTo()
            .assertIsDisplayed()

        // Expand Momentum & Trends -> transparent caption & chart subtitle both show 5 of 7 days logged
        composeTestRule.onNodeWithTag("sleep_trends_panel_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sleep_logged_days_caption").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "Averages based on 5 of 7 days with logged sleep",
            substring = true
        ).assertIsDisplayed()

        // Return to Home and check Reports screen Sleep Summary card as well
        composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("top_app_bar_more_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overflow_menu_analytics_item").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reports_sleep_summary_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("5 of 7 days logged", substring = true).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w420dp-h840dp")
    fun `sleep screen supports skipping individual missed days, dismissing all, and logging via Trends`() {
        val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
        val todayCal = java.util.Calendar.getInstance()
        val yesterdayKey = (todayCal.clone() as java.util.Calendar).apply {
            add(java.util.Calendar.DAY_OF_YEAR, -1)
        }.let { dateFormat.format(it.time) }
        val twoDaysAgoKey = (todayCal.clone() as java.util.Calendar).apply {
            add(java.util.Calendar.DAY_OF_YEAR, -2)
        }.let { dateFormat.format(it.time) }
        val threeDaysAgoKey = (todayCal.clone() as java.util.Calendar).apply {
            add(java.util.Calendar.DAY_OF_YEAR, -3)
        }.let { dateFormat.format(it.time) }

        // Ensure clean preference state
        val prefs = LayoutPreferences(ApplicationProvider.getApplicationContext())
        listOf(yesterdayKey, twoDaysAgoKey, threeDaysAgoKey).forEach {
            prefs.clearDismissedMissedSleepDate(it)
        }

        // Log 7h sleep for daysAgo = 4..7 (4 of 7 days logged); daysAgo = 1..3 are missed
        kotlinx.coroutines.runBlocking {
            val dao = db.activityDao()
            for (daysAgo in 4..7) {
                val cal = (todayCal.clone() as java.util.Calendar).apply {
                    add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
                }
                val key = dateFormat.format(cal.time)
                val startMs = cal.timeInMillis - 420L * 60_000L
                val endMs = cal.timeInMillis
                dao.insertSession(
                    ActivitySession(
                        dateKey = key,
                        activityType = "SLEEP",
                        subType = "NIGHT_SLEEP",
                        startTimeMillis = startMs,
                        endTimeMillis = endMs,
                        durationMinutes = 420L
                    )
                )
            }
        }

        composeTestRule.setContent {
            Box(modifier = Modifier.size(width = 400.dp, height = 780.dp)) {
                MultiTabTestHost()
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("pulse_chip_sleep").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("4 of 7 days logged", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Open picker and skip yesterday individually -> count drops from 3 to 2
        composeTestRule.onNodeWithTag("sleep_quick_backfill_shortcut").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("missed_sleep_picker_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("missed_sleep_skip_$yesterdayKey")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("missed_sleep_picker_close_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("2 unlogged sleep days in period", substring = true)
            .performScrollTo()
            .assertIsDisplayed()

        // Dismiss all remaining missed sleep reminders -> banner hides cleanly
        composeTestRule.onNodeWithTag("sleep_quick_backfill_dismiss_all_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("sleep_quick_backfill_shortcut")
                .fetchSemanticsNodes().isEmpty()
        }
        composeTestRule.onNodeWithText("4 of 7 days logged", substring = true).assertIsDisplayed()

        // Expand Trends and Sleep Duration card, then tap the skipped unlogged day bar -> "Log sleep" appears and opens dialog
        composeTestRule.onNodeWithTag("sleep_trends_panel_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sleep_duration_chart_card_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Inspect $yesterdayKey")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("trends_log_missed_sleep_button")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("For Night of $yesterdayKey").assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_retroactive_sleep_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("5 of 7 days logged", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    @Config(qualifiers = "w420dp-h840dp")
    fun `sleep screen still surfaces newly missed day when older days were dismissed`() {
        val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
        val todayCal = java.util.Calendar.getInstance()
        val yesterdayKey = (todayCal.clone() as java.util.Calendar).apply {
            add(java.util.Calendar.DAY_OF_YEAR, -1)
        }.let { dateFormat.format(it.time) }
        val twoDaysAgoKey = (todayCal.clone() as java.util.Calendar).apply {
            add(java.util.Calendar.DAY_OF_YEAR, -2)
        }.let { dateFormat.format(it.time) }
        val threeDaysAgoKey = (todayCal.clone() as java.util.Calendar).apply {
            add(java.util.Calendar.DAY_OF_YEAR, -3)
        }.let { dateFormat.format(it.time) }

        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = LayoutPreferences(context)
        prefs.clearDismissedMissedSleepDate(yesterdayKey)
        prefs.dismissMissedSleepDates(listOf(twoDaysAgoKey, threeDaysAgoKey))
        viewModel.viewModelScope.cancel()
        viewModel = DailyTrackerViewModel(TrackerRepository(db.activityDao(), db.bookDao()), prefs)

        kotlinx.coroutines.runBlocking {
            val dao = db.activityDao()
            for (daysAgo in 4..7) {
                val cal = (todayCal.clone() as java.util.Calendar).apply {
                    add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
                }
                val key = dateFormat.format(cal.time)
                dao.insertSession(
                    ActivitySession(
                        dateKey = key,
                        activityType = "SLEEP",
                        subType = "NIGHT_SLEEP",
                        startTimeMillis = cal.timeInMillis - 420L * 60_000L,
                        endTimeMillis = cal.timeInMillis,
                        durationMinutes = 420L
                    )
                )
            }
        }

        composeTestRule.setContent {
            Box(modifier = Modifier.size(width = 400.dp, height = 780.dp)) {
                MultiTabTestHost()
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("pulse_chip_sleep").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("1 unlogged day", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("sleep_quick_backfill_shortcut")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("1 unlogged day", substring = true).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w420dp-h840dp")
    fun `home screen displays 12-hour digital clock with seconds in open space opposite quick pulse chips`() {
        // Verify 12-hour hh:mm:ss formatting across AM and PM hours
        val morningCal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 15, 11, 22, 43)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val nightCal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 15, 23, 22, 43)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        assertEquals("11:22:43", com.example.ui.components.formatHomeClockTime(morningCal.timeInMillis))
        assertEquals("11:22:43", com.example.ui.components.formatHomeClockTime(nightCal.timeInMillis))

        viewModel.setHomeClockEnabled(true)
        viewModel.setHomeClockShowSeconds(true)

        composeTestRule.setContent {
            Box(modifier = Modifier.size(width = 400.dp, height = 780.dp)) {
                MultiTabTestHost()
            }
        }
        composeTestRule.waitForIdle()

        val clockNode = composeTestRule.onNodeWithTag("home_digital_clock").assertIsDisplayed()
        val clockText = clockNode.fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.Text]
            .joinToString("") { it.text }
        assertTrue(
            "Expected hh:mm:ss 12-hour clock format, was '$clockText'",
            Regex("^\\d{2}:\\d{2}:\\d{2}$").matches(clockText)
        )

        // Initial CENTER position -> chips at bottom, clock centered above chips with no overlap
        val canvasCenterX = composeTestRule.onNodeWithTag("quick_pulse_canvas_box")
            .fetchSemanticsNode().boundsInRoot.let { (it.left + it.right) / 2f }
        var clockBounds = composeTestRule.onNodeWithTag("home_digital_clock")
            .fetchSemanticsNode().boundsInRoot
        var flowBounds = composeTestRule.onNodeWithTag("quick_pulse_pills_flow")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Clock (${clockBounds.bottom}) should sit above bottom-anchored chips (${flowBounds.top})",
            clockBounds.bottom <= flowBounds.top + 1f
        )
        assertTrue(
            "Clock should be horizontally centered",
            kotlin.math.abs(((clockBounds.left + clockBounds.right) / 2f) - canvasCenterX) < 6f
        )

        // Tap green dot once -> RIGHT_TOP (chips at top), clock moves below chips cleanly
        composeTestRule.onNodeWithTag("pulse_position_glow_dot").performClick()
        composeTestRule.waitForIdle()

        clockBounds = composeTestRule.onNodeWithTag("home_digital_clock")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        flowBounds = composeTestRule.onNodeWithTag("quick_pulse_pills_flow")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Clock (${clockBounds.top}) should sit below top-anchored chips (${flowBounds.bottom})",
            clockBounds.top >= flowBounds.bottom - 1f
        )

        // Navigating to Past Day hides the live Today digital clock; jumping back shows it again
        composeTestRule.runOnIdle { viewModel.navigateDate(-1) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_digital_clock").assertDoesNotExist()

        composeTestRule.runOnIdle { viewModel.jumpToToday() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_digital_clock").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w420dp-h840dp")
    fun `home clock settings menu toggles seconds, updates color via preset and sliders, resets, and hides clock while keeping chip position`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = LayoutPreferences(context)
        prefs.saveHomeClockSettings(com.example.data.model.HomeClockSettings())
        viewModel.viewModelScope.cancel()
        viewModel = DailyTrackerViewModel(TrackerRepository(db.activityDao(), db.bookDao()), prefs)

        composeTestRule.setContent {
            Box(modifier = Modifier.size(width = 400.dp, height = 780.dp)) {
                MultiTabTestHost()
            }
        }
        composeTestRule.waitForIdle()

        // Clock starts disabled by default and chips remain anchored in selected position
        composeTestRule.onNodeWithTag("home_digital_clock").assertDoesNotExist()

        // Move Quick Pulse chips to RIGHT_TOP so chips stay anchored at top when clock toggles off
        composeTestRule.onNodeWithTag("pulse_position_glow_dot").performClick()
        composeTestRule.waitForIdle()

        val initialCanvasBounds = composeTestRule.onNodeWithTag("quick_pulse_canvas_box")
            .fetchSemanticsNode().boundsInRoot
        val initialFlowBounds = composeTestRule.onNodeWithTag("quick_pulse_pills_flow")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Chips should start top-anchored in RIGHT_TOP",
            kotlin.math.abs(initialFlowBounds.top - initialCanvasBounds.top) < 6f
        )

        // Open Home Clock dialog from top-right overflow menu (defaults to Off and seconds Off)
        composeTestRule.onNodeWithTag("top_app_bar_more_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overflow_menu_home_clock_item")
            .assertTextContains("Home Clock: Off")
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("home_clock_settings_dialog").assertIsDisplayed()
        val initialPreview = composeTestRule.onNodeWithTag("home_clock_preview_text")
            .fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.Text]
            .joinToString("") { it.text }
        assertTrue("Initial preview should have seconds disabled (hh:mm), was '$initialPreview'", Regex("^\\d{2}:\\d{2}$").matches(initialPreview))

        // Enable clock -> seconds stay disabled (hh:mm) by default
        composeTestRule.onNodeWithTag("home_clock_enabled_switch").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertFalse("Seconds should stay disabled upon enabling clock", viewModel.homeClockSettings.value.showSeconds)
        val enabledNoSecPreview = composeTestRule.onNodeWithTag("home_clock_preview_text")
            .fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.Text]
            .joinToString("") { it.text }
        assertTrue("Enabled preview should default to hh:mm, was '$enabledNoSecPreview'", Regex("^\\d{2}:\\d{2}$").matches(enabledNoSecPreview))

        // Select Cyan preset swatch
        composeTestRule.onNodeWithTag("home_clock_color_cyan").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(0xFF00ACC1.toInt(), viewModel.homeClockSettings.value.customColorArgb)
        composeTestRule.onNodeWithTag("home_clock_active_color_label").assertTextContains("Cyan")

        // Adjust Hue slider -> active color label switches to Custom and customColorArgb updates
        composeTestRule.onNodeWithTag("home_clock_hue_slider")
            .performScrollTo()
            .let { node ->
                node.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.SetProgress]
                    .action?.invoke(210f)
            }
        composeTestRule.waitForIdle()
        val hueAdjustedArgb = viewModel.homeClockSettings.value.customColorArgb
        assertTrue("Hue slider should set a non-null custom color", hueAdjustedArgb != null && hueAdjustedArgb != 0xFF00ACC1.toInt())

        // Adjust Brightness slider -> customColorArgb updates
        composeTestRule.onNodeWithTag("home_clock_brightness_slider")
            .performScrollTo()
            .let { node ->
                node.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.SetProgress]
                    .action?.invoke(0.5f)
            }
        composeTestRule.waitForIdle()
        val brightnessAdjustedArgb = viewModel.homeClockSettings.value.customColorArgb
        assertTrue("Brightness slider should update color", brightnessAdjustedArgb != null && brightnessAdjustedArgb != hueAdjustedArgb)

        // Close and verify hh:mm format is applied on Home clock when enabled
        composeTestRule.onNodeWithTag("home_clock_close_button").performClick()
        composeTestRule.waitForIdle()
        val homeClockText = composeTestRule.onNodeWithTag("home_digital_clock")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.Text]
            .joinToString("") { it.text }
        assertTrue("Home clock should show hh:mm by default when enabled, was '$homeClockText'", Regex("^\\d{2}:\\d{2}$").matches(homeClockText))

        // Re-open menu and manually toggle Show Seconds ON -> Home clock shows hh:mm:ss
        composeTestRule.onNodeWithTag("top_app_bar_more_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overflow_menu_home_clock_item")
            .assertTextContains("Home Clock: On")
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_clock_show_seconds_switch").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_clock_close_button").performClick()
        composeTestRule.waitForIdle()
        val homeClockWithSecText = composeTestRule.onNodeWithTag("home_digital_clock")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.Text]
            .joinToString("") { it.text }
        assertTrue("Home clock should show hh:mm:ss when seconds toggled ON, was '$homeClockWithSecText'", Regex("^\\d{2}:\\d{2}:\\d{2}$").matches(homeClockWithSecText))

        // Disable clock -> clock disappears while chips remain top-anchored
        composeTestRule.onNodeWithTag("top_app_bar_more_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overflow_menu_home_clock_item").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_clock_enabled_switch").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_clock_close_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("home_digital_clock").assertDoesNotExist()
        val hiddenCanvasBounds = composeTestRule.onNodeWithTag("quick_pulse_canvas_box")
            .fetchSemanticsNode().boundsInRoot
        val hiddenFlowBounds = composeTestRule.onNodeWithTag("quick_pulse_pills_flow")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Chips must stay top-anchored when clock is disabled",
            kotlin.math.abs(hiddenFlowBounds.top - hiddenCanvasBounds.top) < 6f
        )

        // Reset restores defaults (isEnabled = false, showSeconds = false, Auto Green, 100%)
        composeTestRule.onNodeWithTag("top_app_bar_more_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overflow_menu_home_clock_item")
            .assertTextContains("Home Clock: Off")
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_clock_reset_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_clock_close_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("home_digital_clock").assertDoesNotExist()
        assertEquals(com.example.data.model.HomeClockSettings(), viewModel.homeClockSettings.value)
    }

    @Test
    @Config(qualifiers = "w420dp-h840dp")
    fun `home clock font size slider and step buttons scale preview and home clock without overlapping chips`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = LayoutPreferences(context)
        prefs.saveHomeClockSettings(com.example.data.model.HomeClockSettings(isEnabled = true))
        viewModel.viewModelScope.cancel()
        viewModel = DailyTrackerViewModel(TrackerRepository(db.activityDao(), db.bookDao()), prefs)

        composeTestRule.setContent {
            Box(modifier = Modifier.size(width = 400.dp, height = 780.dp)) {
                MultiTabTestHost()
            }
        }
        composeTestRule.waitForIdle()

        fun readTextFontSizeSp(tag: String): Float {
            val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            composeTestRule.onNodeWithTag(tag)
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult]
                .action?.invoke(results)
            return results.first().layoutInput.style.fontSize.value
        }

        val defaultFontSizeSp = readTextFontSizeSp("home_digital_clock")

        // Open Home Clock dialog
        composeTestRule.onNodeWithTag("top_app_bar_more_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overflow_menu_home_clock_item").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("home_clock_font_size_label")
            .performScrollTo()
            .assertTextContains("100%")

        // Tap + step button twice -> 120%
        composeTestRule.onNodeWithTag("home_clock_font_increase_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_clock_font_increase_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_clock_font_size_label").assertTextContains("120%")
        assertEquals(1.20f, viewModel.homeClockSettings.value.fontScale, 0.01f)

        // Tap - step button once -> 110%
        composeTestRule.onNodeWithTag("home_clock_font_decrease_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_clock_font_size_label").assertTextContains("110%")

        // Set slider to minimum (50%) -> decrease button disables cleanly and preview/Home clock shrink
        composeTestRule.onNodeWithTag("home_clock_font_size_slider")
            .performScrollTo()
            .let { node ->
                node.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.SetProgress]
                    .action?.invoke(0.50f)
            }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_clock_font_size_label").assertTextContains("50%")
        assertTrue(
            "Decrease button should be disabled at minimum scale",
            composeTestRule.onNodeWithTag("home_clock_font_decrease_button")
                .fetchSemanticsNode().config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled)
        )
        val previewSmallSp = readTextFontSizeSp("home_clock_preview_text")

        composeTestRule.onNodeWithTag("home_clock_close_button").performClick()
        composeTestRule.waitForIdle()

        val smallHomeFontSizeSp = readTextFontSizeSp("home_digital_clock")
        assertTrue(
            "Small Home clock (${smallHomeFontSizeSp}sp) should be smaller than default (${defaultFontSizeSp}sp)",
            smallHomeFontSizeSp < defaultFontSizeSp
        )

        // Re-open dialog and set slider to maximum (150%) -> increase button disables, preview & Home clock grow, chips stay non-overlapping
        composeTestRule.onNodeWithTag("top_app_bar_more_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overflow_menu_home_clock_item").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_clock_font_size_slider")
            .performScrollTo()
            .let { node ->
                node.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.SetProgress]
                    .action?.invoke(1.50f)
            }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_clock_font_size_label").assertTextContains("150%")
        assertTrue(
            "Increase button should be disabled at maximum scale",
            composeTestRule.onNodeWithTag("home_clock_font_increase_button")
                .fetchSemanticsNode().config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled)
        )
        val previewLargeSp = readTextFontSizeSp("home_clock_preview_text")
        assertTrue(
            "Large preview (${previewLargeSp}sp) should be larger than small preview (${previewSmallSp}sp)",
            previewLargeSp > previewSmallSp
        )

        composeTestRule.onNodeWithTag("home_clock_close_button").performClick()
        composeTestRule.waitForIdle()

        val largeHomeFontSizeSp = readTextFontSizeSp("home_digital_clock")
        val largeClockBounds = composeTestRule.onNodeWithTag("home_digital_clock")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val flowBounds = composeTestRule.onNodeWithTag("quick_pulse_pills_flow")
            .fetchSemanticsNode().boundsInRoot
        val canvasBounds = composeTestRule.onNodeWithTag("quick_pulse_canvas_box")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Large Home clock (${largeHomeFontSizeSp}sp) should be larger than default (${defaultFontSizeSp}sp)",
            largeHomeFontSizeSp > defaultFontSizeSp
        )
        assertTrue(
            "Max-scale Home clock must stay capped above chips without overlapping",
            largeClockBounds.bottom <= flowBounds.top + 1f
        )
        assertTrue(
            "Max-scale Home clock must stay within horizontal canvas bounds",
            largeClockBounds.left >= canvasBounds.left - 1f && largeClockBounds.right <= canvasBounds.right + 1f
        )

        // Reset restores 100% font scale
        composeTestRule.onNodeWithTag("top_app_bar_more_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overflow_menu_home_clock_item").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_clock_reset_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_clock_font_size_label").performScrollTo().assertTextContains("100%")
        assertEquals(1.00f, viewModel.homeClockSettings.value.fontScale, 0.001f)
    }

    @Test
    @Config(qualifiers = "w420dp-h840dp")
    fun `book reading timer lowers screen brightness, shows dark dim screen, adjusts level, undims, and restores on exit or finish`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = LayoutPreferences(context)
        prefs.saveReadingDimBrightness(LayoutPreferences.DEFAULT_READING_DIM_BRIGHTNESS)
        com.example.data.awareness.AwarenessPreferences(context).hasPromptedPhoneStatePermission = true

        viewModel.viewModelScope.cancel()
        viewModel = DailyTrackerViewModel(TrackerRepository(db.activityDao(), db.bookDao()), prefs)

        kotlinx.coroutines.runBlocking {
            db.bookDao().insertBook(
                com.example.data.model.BookEntity(
                    title = "Bhagavad Gita As It Is",
                    status = com.example.data.model.BookStatus.READING
                )
            )
        }

        composeTestRule.setContent {
            Box(modifier = Modifier.size(width = 400.dp, height = 780.dp)) {
                MultiTabTestHost()
            }
        }
        composeTestRule.waitForIdle()

        // Navigate to Book Reading screen
        composeTestRule.onNodeWithTag("pulse_chip_reading").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Before starting timer: dim overlay is absent and window brightness is normal (< 0)
        composeTestRule.onNodeWithTag("reading_dim_overlay").assertDoesNotExist()
        assertTrue(
            "Brightness should be untouched before starting reading timer",
            (testHostWindow?.attributes?.screenBrightness ?: -1f) < 0f
        )

        // Wait for book chip to load and start Book Reading timer
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Start Reading \"Bhagavad Gita As It Is\"")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("start_reading_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Dim Mode activates automatically: dark dim screen shown and window brightness lowered to 5%
        composeTestRule.onNodeWithTag("reading_dim_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reading_dim_book_title").assertTextContains("Bhagavad Gita As It Is")
        composeTestRule.onNodeWithTag("reading_dim_timer_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reading_dim_brightness_label").assertTextContains("5%")
        assertEquals(0.05f, testHostWindow?.attributes?.screenBrightness ?: -1f, 0.005f)

        // Adjust Dim Brightness slider to 20% -> label, ViewModel, and window brightness update live
        composeTestRule.onNodeWithTag("reading_dim_brightness_slider")
            .fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.SetProgress]
            .action?.invoke(0.20f)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reading_dim_brightness_label").assertTextContains("20%")
        assertEquals(0.20f, viewModel.readingDimBrightness.value, 0.01f)
        assertEquals(0.20f, testHostWindow?.attributes?.screenBrightness ?: -1f, 0.01f)

        // Tap Undim Screen -> returns to normal Book Reading view, restores brightness, and shows Dim Screen button
        composeTestRule.onNodeWithTag("reading_dim_undim_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reading_dim_overlay").assertDoesNotExist()
        assertTrue(
            "Brightness should restore when temporarily undimmed",
            (testHostWindow?.attributes?.screenBrightness ?: -1f) < 0f
        )
        composeTestRule.onNodeWithTag("reading_redim_button").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Re-dimmed via Dim Screen button
        composeTestRule.onNodeWithTag("reading_dim_overlay").assertIsDisplayed()
        assertEquals(0.20f, testHostWindow?.attributes?.screenBrightness ?: -1f, 0.01f)

        // Leaving Book Reading via Back restores normal brightness even while timer stays running
        composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_tracker_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reading_dim_overlay").assertDoesNotExist()
        assertTrue(
            "Brightness must restore when leaving Book Reading screen",
            (testHostWindow?.attributes?.screenBrightness ?: -1f) < 0f
        )

        // Re-entering Book Reading while timer is running re-engages Dim Mode automatically
        composeTestRule.onNodeWithTag("pulse_chip_reading").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reading_dim_overlay").assertIsDisplayed()
        assertEquals(0.20f, testHostWindow?.attributes?.screenBrightness ?: -1f, 0.01f)

        // Finishing reading from dim screen stops session, exits dim mode, and restores normal brightness
        composeTestRule.onNodeWithTag("reading_dim_finish_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("reading_dim_overlay").fetchSemanticsNodes().isEmpty()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reading_section_card").performScrollTo().assertIsDisplayed()
        assertTrue(
            "Brightness must restore after finishing reading session",
            (testHostWindow?.attributes?.screenBrightness ?: -1f) < 0f
        )
    }

    @Test
    fun `afternoon chanting cutoff skips chanting at and after 12 PM and cycles pending screens in priority order`() {
        fun timeAt(hour: Int, minute: Int): Long = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, minute)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val beforeNoon = timeAt(11, 59)
        val exactNoon = timeAt(12, 0)
        val night = timeAt(20, 30)
        val todayKey = com.example.ui.viewmodel.AnalyticsHelper.formatDateKey(night)

        val pendingTodo = ChecklistEntry(
            item = ChecklistItem(id = 1L, title = "Clean altar", createdAtMillis = 0L),
            isCompleted = false
        )
        val doneTodo = ChecklistEntry(
            item = ChecklistItem(id = 1L, title = "Clean altar", createdAtMillis = 0L),
            isCompleted = true
        )
        val partialReading = listOf(
            ActivitySession(
                dateKey = todayKey,
                activityType = "READING",
                subType = "READING",
                durationMinutes = 10L,
                startTimeMillis = night - 10 * 60_000L,
                endTimeMillis = night
            )
        )
        val completedReading = listOf(
            ActivitySession(
                dateKey = todayKey,
                activityType = "READING",
                subType = "READING",
                durationMinutes = 30L,
                startTimeMillis = night - 30 * 60_000L,
                endTimeMillis = night
            )
        )
        val uncheckedAll = DailySummary(
            dateKey = todayKey,
            chanted16Rounds = false,
            prabhupadaLectureWatched = false
        )
        val onlyChantingUnchecked = DailySummary(
            dateKey = todayKey,
            chanted16Rounds = false,
            prabhupadaLectureWatched = true
        )

        // 11:59 AM still includes Chanting as Priority 1
        assertEquals(
            QuickPulsePriorityAction.OpenChanting,
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = uncheckedAll,
                sessionsToday = partialReading,
                checklistToday = listOf(pendingTodo),
                targetReadingMinutes = 30L,
                nowMillis = beforeNoon
            )
        )

        // At 12:00 PM exact and at night, unchecked Chanting is skipped completely
        assertEquals(
            QuickPulsePriorityAction.ChooseReadingOrLecture(todayReadingMinutes = 10L, targetReadingMinutes = 30L),
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = uncheckedAll,
                sessionsToday = partialReading,
                checklistToday = listOf(pendingTodo),
                targetReadingMinutes = 30L,
                nowMillis = exactNoon
            )
        )
        assertEquals(
            QuickPulsePriorityAction.OpenReading,
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = onlyChantingUnchecked,
                sessionsToday = partialReading,
                checklistToday = listOf(pendingTodo),
                targetReadingMinutes = 30L,
                nowMillis = night
            )
        )
        assertEquals(
            QuickPulsePriorityAction.OpenDailyTodo,
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = onlyChantingUnchecked,
                sessionsToday = completedReading,
                checklistToday = listOf(pendingTodo),
                targetReadingMinutes = 30L,
                nowMillis = night
            )
        )
        assertEquals(
            QuickPulsePriorityAction.AllCompleted,
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = onlyChantingUnchecked,
                sessionsToday = completedReading,
                checklistToday = listOf(doneTodo),
                targetReadingMinutes = 30L,
                nowMillis = night
            )
        )

        // Cycling from sub-screens in the morning (11:59 AM)
        assertEquals(
            QuickPulsePriorityAction.ChooseReadingOrLecture(todayReadingMinutes = 10L, targetReadingMinutes = 30L),
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = uncheckedAll,
                sessionsToday = partialReading,
                checklistToday = listOf(pendingTodo),
                targetReadingMinutes = 30L,
                nowMillis = beforeNoon,
                currentScreen = SubScreenKey.CHANTING
            )
        )
        assertEquals(
            QuickPulsePriorityAction.OpenChanting,
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = uncheckedAll,
                sessionsToday = partialReading,
                checklistToday = listOf(pendingTodo),
                targetReadingMinutes = 30L,
                nowMillis = beforeNoon,
                currentScreen = SubScreenKey.READING
            )
        )
        assertEquals(
            QuickPulsePriorityAction.OpenLecture,
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = uncheckedAll,
                sessionsToday = partialReading,
                checklistToday = listOf(pendingTodo),
                targetReadingMinutes = 30L,
                nowMillis = beforeNoon,
                currentScreen = SubScreenKey.READING,
                visitedScreens = setOf(SubScreenKey.CHANTING)
            )
        )
        assertEquals(
            QuickPulsePriorityAction.OpenReading,
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = uncheckedAll,
                sessionsToday = partialReading,
                checklistToday = listOf(pendingTodo),
                targetReadingMinutes = 30L,
                nowMillis = beforeNoon,
                currentScreen = SubScreenKey.LECTURES,
                visitedScreens = setOf(SubScreenKey.CHANTING)
            )
        )
        assertEquals(
            QuickPulsePriorityAction.OpenChanting,
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = uncheckedAll,
                sessionsToday = partialReading,
                checklistToday = listOf(pendingTodo),
                targetReadingMinutes = 30L,
                nowMillis = beforeNoon,
                currentScreen = SubScreenKey.DAILY_TODO
            )
        )
        assertEquals(
            QuickPulsePriorityAction.OnlyCurrentRemaining,
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = onlyChantingUnchecked,
                sessionsToday = completedReading,
                checklistToday = listOf(doneTodo),
                targetReadingMinutes = 30L,
                nowMillis = beforeNoon,
                currentScreen = SubScreenKey.CHANTING
            )
        )

        // Cycling from Daily Todo at night skips unchecked Chanting and goes to Reading/Lecture chooser
        assertEquals(
            QuickPulsePriorityAction.ChooseReadingOrLecture(todayReadingMinutes = 10L, targetReadingMinutes = 30L),
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = uncheckedAll,
                sessionsToday = partialReading,
                checklistToday = listOf(pendingTodo),
                targetReadingMinutes = 30L,
                nowMillis = night,
                currentScreen = SubScreenKey.DAILY_TODO
            )
        )
        // Only Todo remaining at night (even though Chanting is unchecked) -> OnlyCurrentRemaining
        assertEquals(
            QuickPulsePriorityAction.OnlyCurrentRemaining,
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = onlyChantingUnchecked,
                sessionsToday = completedReading,
                checklistToday = listOf(pendingTodo),
                targetReadingMinutes = 30L,
                nowMillis = night,
                currentScreen = SubScreenKey.DAILY_TODO
            )
        )
        // Non-priority sub-screens act like Home (top priority, skipping Chanting at night)
        listOf(SubScreenKey.SLEEP, SubScreenKey.MAYA, SubScreenKey.NOTES).forEach { nonPriorityScreen ->
            assertEquals(
                QuickPulsePriorityAction.OpenReading,
                DailyTrackerViewModel.resolvePriorityActionFromData(
                    summaryToday = onlyChantingUnchecked,
                    sessionsToday = partialReading,
                    checklistToday = listOf(pendingTodo),
                    targetReadingMinutes = 30L,
                    nowMillis = night,
                    currentScreen = nonPriorityScreen
                )
            )
        }
    }

    @Test
    @Config(qualifiers = "w420dp-h840dp")
    fun `red priority dot appears on all activity sub-screens, skips chanting after 12 PM, and cycles pending screens`() {
        val nightCal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 20)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        viewModel.priorityClockMillisProvider = { nightCal.timeInMillis }

        // Seed one unchecked Daily Todo item so Todo tier is active
        kotlinx.coroutines.runBlocking {
            db.activityDao().insertChecklistItem(ChecklistItem(title = "Evening prep", createdAtMillis = 0L))
        }

        composeTestRule.setContent {
            Box(modifier = Modifier.size(width = 400.dp, height = 780.dp)) {
                MultiTabTestHost()
            }
        }
        composeTestRule.waitForIdle()

        // 1. After 12 PM with Chanting unchecked -> Home red dot skips Chanting and opens Reading/Lecture chooser
        composeTestRule.onNodeWithTag("pulse_priority_glow_dot").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reading_or_lecture_priority_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("priority_choice_reading_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reading_section_card").performScrollTo().assertIsDisplayed()

        // 2. Red priority dot sits next to green alignment dot on Reading -> tapping cycles to Lecture
        composeTestRule.onNodeWithTag("subscreen_alignment_glow_dot").assertIsDisplayed()
        composeTestRule.onNodeWithTag("subscreen_priority_glow_dot").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lecture_section_card").performScrollTo().assertIsDisplayed()

        // 3. Tapping red dot on Lecture advances to Daily Todo (does NOT bounce back to Reading!)
        composeTestRule.onNodeWithTag("subscreen_priority_glow_dot").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_todo_tab_screen").assertIsDisplayed()

        // 3b. All pending screens visited -> tapping red dot on Daily Todo wraps cleanly to Reading/Lecture chooser (skipping Chanting after 12 PM)
        composeTestRule.onNodeWithTag("subscreen_priority_glow_dot").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reading_or_lecture_priority_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("priority_choice_dismiss_button").performClick()
        composeTestRule.waitForIdle()

        // 4. Verify red dot exists on all remaining activity sub-screens (Sleep, Chanting, Daily Todo, Maya, Notes)
        composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
        composeTestRule.waitForIdle()
        val chipsAndScreens = listOf(
            "pulse_chip_sleep" to "sleep_tab_screen",
            "pulse_chip_chanting" to "sadhana_tab_screen",
            "pulse_chip_daily_todo" to "daily_todo_tab_screen",
            "pulse_chip_maya" to "maya_tab_screen",
            "pulse_chip_notes" to "notes_learnings_screen"
        )
        chipsAndScreens.forEach { (chipTag, screenTag) ->
            composeTestRule.onNodeWithTag(chipTag).assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag(screenTag).assertIsDisplayed()
            composeTestRule.onNodeWithTag("subscreen_alignment_glow_dot").assertIsDisplayed()
            composeTestRule.onNodeWithTag("subscreen_priority_glow_dot").assertIsDisplayed()
            composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
            composeTestRule.waitForIdle()
        }

        // 5. Complete Reading & Lecture (leave Chanting unchecked & Todo pending) -> tapping red dot on Daily Todo shows single-remaining toast
        val todayKey = com.example.ui.viewmodel.AnalyticsHelper.formatDateKey(nightCal.timeInMillis)
        kotlinx.coroutines.runBlocking {
            db.activityDao().insertSession(
                ActivitySession(
                    dateKey = todayKey,
                    activityType = "READING",
                    subType = "READING",
                    durationMinutes = 30L,
                    startTimeMillis = nightCal.timeInMillis - 30 * 60_000L,
                    endTimeMillis = nightCal.timeInMillis
                )
            )
            val existing = db.activityDao().getDailySummaryOnce(todayKey) ?: DailySummary(dateKey = todayKey)
            db.activityDao().upsertDailySummary(existing.copy(prabhupadaLectureWatched = true))
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Lecture ✓").fetchSemanticsNodes().isNotEmpty() &&
                viewModel.resolveQuickPulsePriorityAction() == QuickPulsePriorityAction.OpenDailyTodo
        }
        composeTestRule.onNodeWithTag("pulse_priority_glow_dot").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_todo_tab_screen").assertIsDisplayed()

        org.robolectric.shadows.ShadowToast.reset()
        composeTestRule.onNodeWithTag("subscreen_priority_glow_dot").performClick()
        composeTestRule.waitForIdle()
        assertEquals(
            MSG_ONLY_CURRENT_PRIORITY_REMAINING,
            org.robolectric.shadows.ShadowToast.getTextOfLatestToast()
        )
    }

    @Test
    fun `no-repeat priority cycle visits every pending screen before repeating and handles wrap and mid-cycle completion`() {
        fun timeAt(hour: Int, minute: Int): Long = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, minute)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val morning = timeAt(9, 30)
        val evening = timeAt(20, 30)
        val todayKey = com.example.ui.viewmodel.AnalyticsHelper.formatDateKey(evening)
        val pendingTodo = ChecklistEntry(
            item = ChecklistItem(id = 1L, title = "Plan tomorrow", createdAtMillis = 0L),
            isCompleted = false
        )
        val partialReading = listOf(
            ActivitySession(
                dateKey = todayKey,
                activityType = "READING",
                subType = "READING",
                durationMinutes = 5L,
                startTimeMillis = evening - 5 * 60_000L,
                endTimeMillis = evening
            )
        )
        val completedReading = listOf(
            ActivitySession(
                dateKey = todayKey,
                activityType = "READING",
                subType = "READING",
                durationMinutes = 30L,
                startTimeMillis = evening - 30 * 60_000L,
                endTimeMillis = evening
            )
        )
        val chantingDoneAllElsePending = DailySummary(
            dateKey = todayKey,
            chanted16Rounds = true,
            prabhupadaLectureWatched = false
        )
        val allUnchecked = DailySummary(
            dateKey = todayKey,
            chanted16Rounds = false,
            prabhupadaLectureWatched = false
        )

        // Exact user scenario: Chanting done, starting on Lectures -> Reading -> Daily Todo -> wrap to chooser
        val step1FromLecture = DailyTrackerViewModel.resolvePriorityStepFromData(
            summaryToday = chantingDoneAllElsePending,
            sessionsToday = partialReading,
            checklistToday = listOf(pendingTodo),
            targetReadingMinutes = 30L,
            nowMillis = evening,
            currentScreen = SubScreenKey.LECTURES,
            visitedScreens = emptySet()
        )
        assertEquals(QuickPulsePriorityAction.OpenReading, step1FromLecture.action)
        assertEquals(setOf(SubScreenKey.LECTURES, SubScreenKey.READING), step1FromLecture.visitedScreens)

        val step2FromReading = DailyTrackerViewModel.resolvePriorityStepFromData(
            summaryToday = chantingDoneAllElsePending,
            sessionsToday = partialReading,
            checklistToday = listOf(pendingTodo),
            targetReadingMinutes = 30L,
            nowMillis = evening,
            currentScreen = SubScreenKey.READING,
            visitedScreens = step1FromLecture.visitedScreens
        )
        assertEquals(QuickPulsePriorityAction.OpenDailyTodo, step2FromReading.action)
        assertEquals(
            setOf(SubScreenKey.LECTURES, SubScreenKey.READING, SubScreenKey.DAILY_TODO),
            step2FromReading.visitedScreens
        )

        val step3WrapFromTodo = DailyTrackerViewModel.resolvePriorityStepFromData(
            summaryToday = chantingDoneAllElsePending,
            sessionsToday = partialReading,
            checklistToday = listOf(pendingTodo),
            targetReadingMinutes = 30L,
            nowMillis = evening,
            currentScreen = SubScreenKey.DAILY_TODO,
            visitedScreens = step2FromReading.visitedScreens
        )
        assertEquals(
            QuickPulsePriorityAction.ChooseReadingOrLecture(todayReadingMinutes = 5L, targetReadingMinutes = 30L),
            step3WrapFromTodo.action
        )
        assertEquals(emptySet<SubScreenKey>(), step3WrapFromTodo.visitedScreens)

        // Morning full cycle: Home -> Chanting -> Chooser (pick Reading) -> Lecture -> Todo -> wrap to Chanting
        val m1 = DailyTrackerViewModel.resolvePriorityStepFromData(
            summaryToday = allUnchecked,
            sessionsToday = partialReading,
            checklistToday = listOf(pendingTodo),
            targetReadingMinutes = 30L,
            nowMillis = morning,
            currentScreen = null,
            visitedScreens = emptySet()
        )
        assertEquals(QuickPulsePriorityAction.OpenChanting, m1.action)
        assertEquals(setOf(SubScreenKey.CHANTING), m1.visitedScreens)

        val m2 = DailyTrackerViewModel.resolvePriorityStepFromData(
            summaryToday = allUnchecked,
            sessionsToday = partialReading,
            checklistToday = listOf(pendingTodo),
            targetReadingMinutes = 30L,
            nowMillis = morning,
            currentScreen = SubScreenKey.CHANTING,
            visitedScreens = m1.visitedScreens
        )
        assertEquals(
            QuickPulsePriorityAction.ChooseReadingOrLecture(todayReadingMinutes = 5L, targetReadingMinutes = 30L),
            m2.action
        )
        assertEquals(setOf(SubScreenKey.CHANTING), m2.visitedScreens)

        val afterPickReading = m2.visitedScreens + SubScreenKey.READING
        val m3 = DailyTrackerViewModel.resolvePriorityStepFromData(
            summaryToday = allUnchecked,
            sessionsToday = partialReading,
            checklistToday = listOf(pendingTodo),
            targetReadingMinutes = 30L,
            nowMillis = morning,
            currentScreen = SubScreenKey.READING,
            visitedScreens = afterPickReading
        )
        assertEquals(QuickPulsePriorityAction.OpenLecture, m3.action)
        assertEquals(setOf(SubScreenKey.CHANTING, SubScreenKey.READING, SubScreenKey.LECTURES), m3.visitedScreens)

        val m4 = DailyTrackerViewModel.resolvePriorityStepFromData(
            summaryToday = allUnchecked,
            sessionsToday = partialReading,
            checklistToday = listOf(pendingTodo),
            targetReadingMinutes = 30L,
            nowMillis = morning,
            currentScreen = SubScreenKey.LECTURES,
            visitedScreens = m3.visitedScreens
        )
        assertEquals(QuickPulsePriorityAction.OpenDailyTodo, m4.action)
        assertEquals(
            setOf(SubScreenKey.CHANTING, SubScreenKey.READING, SubScreenKey.LECTURES, SubScreenKey.DAILY_TODO),
            m4.visitedScreens
        )

        val m5Wrap = DailyTrackerViewModel.resolvePriorityStepFromData(
            summaryToday = allUnchecked,
            sessionsToday = partialReading,
            checklistToday = listOf(pendingTodo),
            targetReadingMinutes = 30L,
            nowMillis = morning,
            currentScreen = SubScreenKey.DAILY_TODO,
            visitedScreens = m4.visitedScreens
        )
        assertEquals(QuickPulsePriorityAction.OpenChanting, m5Wrap.action)
        assertEquals(setOf(SubScreenKey.CHANTING), m5Wrap.visitedScreens)

        // Mid-cycle completion: if Reading is completed while on Lectures, next tap jumps straight to Daily Todo
        val midCycleSkip = DailyTrackerViewModel.resolvePriorityStepFromData(
            summaryToday = chantingDoneAllElsePending,
            sessionsToday = completedReading,
            checklistToday = listOf(pendingTodo),
            targetReadingMinutes = 30L,
            nowMillis = evening,
            currentScreen = SubScreenKey.LECTURES,
            visitedScreens = emptySet()
        )
        assertEquals(QuickPulsePriorityAction.OpenDailyTodo, midCycleSkip.action)
        assertEquals(setOf(SubScreenKey.LECTURES, SubScreenKey.DAILY_TODO), midCycleSkip.visitedScreens)

        // Non-priority screen (Sleep) picks highest unvisited pending screen
        val fromSleep = DailyTrackerViewModel.resolvePriorityStepFromData(
            summaryToday = chantingDoneAllElsePending,
            sessionsToday = partialReading,
            checklistToday = listOf(pendingTodo),
            targetReadingMinutes = 30L,
            nowMillis = evening,
            currentScreen = SubScreenKey.SLEEP,
            visitedScreens = setOf(SubScreenKey.READING, SubScreenKey.LECTURES)
        )
        assertEquals(QuickPulsePriorityAction.OpenDailyTodo, fromSleep.action)
    }

    @Test
    fun `custom priority tiers reorder, tie, persist, honor noon cutoff, and highlight top pending todo item`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("sadhana_layout_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val prefs = LayoutPreferences(context)

        val defaultTiers = ActivityPriorityOrder.defaultTiers(listOf(10L, 20L))
        assertEquals(
            listOf(
                listOf(PriorityItemKey.Chanting),
                listOf(PriorityItemKey.Reading, PriorityItemKey.Lecture),
                listOf(PriorityItemKey.TodoItem(10L), PriorityItemKey.TodoItem(20L))
            ),
            defaultTiers
        )

        // Promote Todo 20 above Chanting using moveItemUp
        var tiers = ActivityPriorityOrder.moveItemUp(defaultTiers, PriorityItemKey.TodoItem(20L))
        tiers = ActivityPriorityOrder.moveItemUp(tiers, PriorityItemKey.TodoItem(20L))
        tiers = ActivityPriorityOrder.moveItemUp(tiers, PriorityItemKey.TodoItem(20L))
        assertEquals(listOf(PriorityItemKey.TodoItem(20L)), tiers.first())

        // Persist and reload, ensuring deleted todo 10 is pruned and new todo 30 appends at bottom
        prefs.saveActivityPriorityTiers(tiers)
        val reloaded = ActivityPriorityOrder.normalizeTiers(
            savedTiers = prefs.getActivityPriorityTiers()!!,
            activeTodoIds = listOf(20L, 30L)
        )
        assertEquals(listOf(PriorityItemKey.TodoItem(20L)), reloaded.first())
        assertTrue(reloaded.last().contains(PriorityItemKey.TodoItem(30L)))
        assertFalse(reloaded.flatten().contains(PriorityItemKey.TodoItem(10L)))

        // Tie Todo 20 with Reading at the top
        val tiedWithReading = ActivityPriorityOrder.toggleTieWithAbove(
            listOf(
                listOf(PriorityItemKey.Reading),
                listOf(PriorityItemKey.TodoItem(20L)),
                listOf(PriorityItemKey.Chanting),
                listOf(PriorityItemKey.Lecture)
            ),
            PriorityItemKey.TodoItem(20L)
        )
        assertEquals(2, tiedWithReading.first().size)

        val morning = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 9)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val night = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 20)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val todayKey = com.example.ui.viewmodel.AnalyticsHelper.formatDateKey(morning)

        val todo10 = ChecklistEntry(ChecklistItem(id = 10L, title = "Low todo", createdAtMillis = 0L), false)
        val todo20 = ChecklistEntry(ChecklistItem(id = 20L, title = "Urgent seva", createdAtMillis = 1L), false)
        val allUnchecked = DailySummary(dateKey = todayKey, chanted16Rounds = false, prabhupadaLectureWatched = false)

        // With Todo 20 at Priority 1, Home opens Daily Todo first and highlights item 20 (NOT item 10)
        val stepTodoFirst = DailyTrackerViewModel.resolvePriorityStepFromData(
            summaryToday = allUnchecked,
            sessionsToday = emptyList(),
            checklistToday = listOf(todo10, todo20),
            targetReadingMinutes = 30L,
            nowMillis = morning,
            priorityTiers = tiers
        )
        assertEquals(QuickPulsePriorityAction.OpenDailyTodo, stepTodoFirst.action)
        assertEquals(20L, stepTodoFirst.highlightedTodoItemId)

        // Next tap from Daily Todo moves to Chanting (morning), then Reading/Lecture chooser without repeating Todo
        val stepChanting = DailyTrackerViewModel.resolvePriorityStepFromData(
            summaryToday = allUnchecked,
            sessionsToday = emptyList(),
            checklistToday = listOf(todo10, todo20),
            targetReadingMinutes = 30L,
            nowMillis = morning,
            currentScreen = SubScreenKey.DAILY_TODO,
            visitedScreens = stepTodoFirst.visitedScreens,
            priorityTiers = tiers
        )
        assertEquals(QuickPulsePriorityAction.OpenChanting, stepChanting.action)

        // Mixed tie between Reading and Urgent seva -> ChoosePriorityOptions with both
        val mixedTieAction = DailyTrackerViewModel.resolvePriorityActionFromData(
            summaryToday = allUnchecked,
            sessionsToday = emptyList(),
            checklistToday = listOf(todo10, todo20),
            targetReadingMinutes = 30L,
            nowMillis = morning,
            priorityTiers = listOf(
                listOf(PriorityItemKey.Reading, PriorityItemKey.TodoItem(20L)),
                listOf(PriorityItemKey.Chanting),
                listOf(PriorityItemKey.Lecture),
                listOf(PriorityItemKey.TodoItem(10L))
            )
        )
        assertTrue(
            "Expected ChoosePriorityOptions for mixed Reading + Todo tie, got $mixedTieAction",
            mixedTieAction is QuickPulsePriorityAction.ChoosePriorityOptions
        )
        assertEquals(2, (mixedTieAction as QuickPulsePriorityAction.ChoosePriorityOptions).options.size)

        // Noon cutoff still skips Chanting even when Chanting is placed at Priority 1
        val afterNoonStep = DailyTrackerViewModel.resolvePriorityStepFromData(
            summaryToday = allUnchecked,
            sessionsToday = emptyList(),
            checklistToday = listOf(todo10, todo20),
            targetReadingMinutes = 30L,
            nowMillis = night,
            priorityTiers = listOf(
                listOf(PriorityItemKey.Chanting),
                listOf(PriorityItemKey.TodoItem(20L)),
                listOf(PriorityItemKey.Reading),
                listOf(PriorityItemKey.Lecture),
                listOf(PriorityItemKey.TodoItem(10L))
            )
        )
        assertEquals(QuickPulsePriorityAction.OpenDailyTodo, afterNoonStep.action)
        assertEquals(20L, afterNoonStep.highlightedTodoItemId)
    }

    @Test
    @Config(qualifiers = "w420dp-h840dp")
    fun `Priority Order menu lets user promote a Daily Todo item above Chanting and highlights it on open`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("sadhana_layout_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val prefs = LayoutPreferences(context)
        val repo = TrackerRepository(db.activityDao(), db.bookDao())
        viewModel.viewModelScope.cancel()
        viewModel = DailyTrackerViewModel(repo, layoutPreferences = prefs)

        val morning = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 9)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        viewModel.priorityClockMillisProvider = { morning }

        val ids = kotlinx.coroutines.runBlocking {
            val firstId = db.activityDao().insertChecklistItem(ChecklistItem(title = "Regular task", createdAtMillis = 0L))
            val urgentId = db.activityDao().insertChecklistItem(ChecklistItem(title = "Urgent seva", createdAtMillis = 1L))
            firstId to urgentId
        }
        val urgentId = ids.second
        val regularId = ids.first

        composeTestRule.setContent {
            Box(modifier = Modifier.size(width = 400.dp, height = 780.dp)) {
                MultiTabTestHost()
            }
        }
        composeTestRule.waitForIdle()

        // Open Priority Order from top-right overflow menu
        composeTestRule.onNodeWithTag("top_app_bar_more_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overflow_menu_priority_item").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("activity_priority_dialog").assertIsDisplayed()

        // Promote Urgent seva above Chanting (split from default todo tier -> above Reading/Lecture -> above Chanting)
        repeat(3) {
            composeTestRule.onNodeWithTag("priority_up_todo_$urgentId").performScrollTo().performClick()
            composeTestRule.waitForIdle()
        }
        composeTestRule.onNodeWithTag("priority_dialog_done_button").performClick()
        composeTestRule.waitForIdle()

        // Red priority dot on Home now opens Daily Todo FIRST and highlights ONLY Urgent seva
        composeTestRule.onNodeWithTag("pulse_priority_glow_dot").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_todo_tab_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("priority_highlight_badge_$urgentId").assertIsDisplayed()
        composeTestRule.onNodeWithTag("priority_highlight_badge_$regularId").assertDoesNotExist()

        // Next red dot tap on Daily Todo advances to Chanting (morning 9 AM)
        composeTestRule.onNodeWithTag("subscreen_priority_glow_dot").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chanted_16_rounds_section_card").performScrollTo().assertIsDisplayed()

        // Return Home, open Priority Order, Reset to default -> red dot now opens Chanting first again
        composeTestRule.runOnUiThread { onSystemBackTrigger?.invoke() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("top_app_bar_more_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overflow_menu_priority_item").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("priority_dialog_reset_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("priority_dialog_done_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("pulse_priority_glow_dot").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chanted_16_rounds_section_card").performScrollTo().assertIsDisplayed()
    }
}

