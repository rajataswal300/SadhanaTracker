package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NightsStay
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.data.auth.AuthManager
import com.example.data.awareness.AwarenessPreferences
import com.example.data.awareness.CallAwarenessManager
import com.example.data.awareness.NapAlarmController
import com.example.data.awareness.NotificationHelper
import com.example.data.awareness.SmartAwarenessScheduler
import com.example.data.db.AppDatabase
import com.example.data.firestore.FirestoreSyncRepository
import com.example.data.model.AppThemeMode
import com.example.data.model.ConsolidatedShareField
import com.example.data.model.DailyShareField
import com.example.data.model.SubScreenKey
import com.example.data.repository.TrackerRepository
import com.example.ui.screens.NapAlarmLockScreenContent
import com.example.ui.components.AccountSyncSheet
import com.example.ui.components.ActivityPriorityDialog
import com.example.ui.components.AppThemePickerDialog
import com.example.ui.components.AwarenessSettingsSheet
import com.example.ui.components.HomeClockSettingsDialog
import com.example.ui.components.MultiPriorityChoiceDialog
import com.example.ui.components.ReadingOrLecturePriorityDialog
import com.example.ui.components.RetroactiveNapDialog
import com.example.ui.components.RetroactiveSleepDialog
import com.example.ui.components.ShareFieldOption
import com.example.ui.components.ShareReportDialog
import com.example.ui.components.dispatchQuickPulsePriorityAction
import com.example.ui.viewmodel.PriorityChoiceOption
import com.example.ui.viewmodel.QuickPulsePriorityAction
import com.example.ui.screens.DailyTodoTabScreen
import com.example.ui.screens.DailyTrackerScreen
import com.example.ui.screens.MayaTabScreen
import com.example.ui.screens.NotesLearningsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SadhanaSubFilter
import com.example.ui.screens.SadhanaTabScreen
import com.example.ui.screens.SleepTabScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.applyEdgeToEdgeTheme
import com.example.ui.theme.resolveDarkTheme
import com.example.ui.theme.resolveDarkThemeNonComposable
import com.example.ui.viewmodel.DailyTrackerViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_SHOW_RETROACTIVE_SLEEP = "extra_show_retroactive_sleep"
        const val EXTRA_RETROACTIVE_DATE_KEY = "extra_retroactive_date_key"
        const val EXTRA_OPEN_SLEEP_TAB = "extra_open_sleep_tab"
        const val EXTRA_EDIT_STALE_NAP_SESSION_ID = "extra_edit_stale_nap_session_id"
    }

    private var openSleepTabTrigger by mutableStateOf(false)
    private var editStaleNapSessionIdTrigger by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            if (com.google.firebase.FirebaseApp.getApps(this).isEmpty()) {
                com.google.firebase.FirebaseApp.initializeApp(this)
            }
        } catch (_: Exception) {}

        // Initialize notification channels and awareness alarms
        NotificationHelper.createNotificationChannels(this)
        lifecycleScope.launch {
            SmartAwarenessScheduler.rescheduleAllAlarms(this@MainActivity)
        }

        handleDeepLinkIntent(intent)

        val initialThemeMode = com.example.data.prefs.LayoutPreferences(this).getAppThemeMode()
        applyEdgeToEdgeTheme(
            activity = this,
            darkTheme = resolveDarkThemeNonComposable(this, initialThemeMode)
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
        hideSystemStatusBar()
        setContent {
            var activeThemeMode by remember { mutableStateOf(initialThemeMode) }
            var isReadingDimActive by remember { mutableStateOf(false) }
            val isDarkBase = resolveDarkTheme(activeThemeMode)
            MyApplicationTheme(
                themeMode = activeThemeMode,
                darkTheme = isDarkBase,
                systemBarsDark = isDarkBase || isReadingDimActive
            ) {
                MainApp(
                    initialShowRetroactiveSleep = intent?.getBooleanExtra(EXTRA_SHOW_RETROACTIVE_SLEEP, false) ?: false,
                    initialRetroactiveDateKey = intent?.getStringExtra(EXTRA_RETROACTIVE_DATE_KEY) ?: "",
                    onOpenRetroactiveSleepExplicit = { _ -> },
                    externalOpenSleepTab = openSleepTabTrigger,
                    onConsumeExternalOpenSleepTab = { openSleepTabTrigger = false },
                    externalEditStaleNapSessionId = editStaleNapSessionIdTrigger,
                    onConsumeExternalEditStaleNapSessionId = { editStaleNapSessionIdTrigger = null },
                    onThemeModeChanged = { activeThemeMode = it },
                    isReadingDimActive = isReadingDimActive,
                    onReadingDimActiveChanged = { isReadingDimActive = it }
                )
            }
        }
    }

    private fun hideSystemStatusBar() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.statusBars())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemStatusBar()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_SLEEP_TAB, false) == true) {
            openSleepTabTrigger = true
        }
        val staleId = intent?.getLongExtra(EXTRA_EDIT_STALE_NAP_SESSION_ID, -1L) ?: -1L
        if (staleId > 0L) {
            openSleepTabTrigger = true
            editStaleNapSessionIdTrigger = staleId
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val prefs = AwarenessPreferences(this)
            val napState = prefs.getNapAlarmState()
            if (napState.isRinging) {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    val snoozed = NapAlarmController.trySnoozeFromVolumeKey(
                        context = this,
                        sessionIdOverride = napState.activeSessionId.takeIf { it > 0L },
                        snoozeMinutes = AwarenessPreferences.DEFAULT_NAP_SNOOZE_MINUTES
                    )
                    if (snoozed) {
                        Toast.makeText(
                            this,
                            "Nap alarm quieted — will ring again in 10 minutes",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() {
        super.onResume()
        hideSystemStatusBar()
        CallAwarenessManager.startMonitoring(this)
        lifecycleScope.launch {
            SmartAwarenessScheduler.checkAndTriggerMissedSleepNotificationIfNeeded(this@MainActivity)
            SmartAwarenessScheduler.checkAndTriggerStaleNapFlagIfNeeded(this@MainActivity)
        }
    }

    override fun onPause() {
        super.onPause()
        CallAwarenessManager.stopMonitoring(this)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainApp(
    initialShowRetroactiveSleep: Boolean = false,
    initialRetroactiveDateKey: String = "",
    onOpenRetroactiveSleepExplicit: ((String) -> Unit)? = null,
    externalOpenSleepTab: Boolean = false,
    onConsumeExternalOpenSleepTab: () -> Unit = {},
    externalEditStaleNapSessionId: Long? = null,
    onConsumeExternalEditStaleNapSessionId: () -> Unit = {},
    onThemeModeChanged: (AppThemeMode) -> Unit = {},
    isReadingDimActive: Boolean = false,
    onReadingDimActiveChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val database = remember { AppDatabase.getInstance(context) }
    val awarenessPreferences = remember { com.example.data.awareness.AwarenessPreferences(context) }
    val layoutPreferences = remember { com.example.data.prefs.LayoutPreferences(context) }
    val firestoreSync = remember { FirestoreSyncRepository(context, database.activityDao(), database.bookDao(), awarenessPreferences, layoutPreferences) }
    val repository = remember { TrackerRepository(database.activityDao(), database.bookDao(), firestoreSync, layoutPreferences) }
    val authManager = remember { AuthManager(context) }
    val viewModel: DailyTrackerViewModel = viewModel(
        factory = DailyTrackerViewModel.Factory(
            repository = repository,
            layoutPreferences = layoutPreferences,
            authManager = authManager,
            awarenessPreferences = awarenessPreferences,
            appContext = context.applicationContext
        )
    )

    var notificationsBlocked by remember {
        mutableStateOf(!NotificationHelper.canPostNotifications(context))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        notificationsBlocked = !NotificationHelper.canPostNotifications(context)
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(context) &&
            !awarenessPreferences.hasPromptedNotificationPermission
        ) {
            awarenessPreferences.hasPromptedNotificationPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        notificationsBlocked = !NotificationHelper.canPostNotifications(context)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.checkAndRefreshDateOnResume()
        viewModel.refreshSyncOnResume()
        notificationsBlocked = !NotificationHelper.canPostNotifications(context)
    }

    var showAnalyticsScreen by remember { mutableStateOf(false) }
    var showNotesScreen by remember { mutableStateOf(false) }
    var showDailyTodoScreen by remember { mutableStateOf(false) }
    var showSleepScreen by remember { mutableStateOf(false) }
    var showMayaScreen by remember { mutableStateOf(false) }
    var activeSadhanaTopic by remember { mutableStateOf<SadhanaSubFilter?>(null) }

    LaunchedEffect(externalOpenSleepTab) {
        if (externalOpenSleepTab) {
            showAnalyticsScreen = false
            showNotesScreen = false
            showDailyTodoScreen = false
            showMayaScreen = false
            activeSadhanaTopic = null
            showSleepScreen = true
            onConsumeExternalOpenSleepTab()
        }
    }

    var showTopShareDialog by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showAwarenessSheet by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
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
            context = context,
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

    var showRetroactiveSleepDialog by remember { mutableStateOf(initialShowRetroactiveSleep) }
    var retroactiveDateKey by remember { mutableStateOf(initialRetroactiveDateKey) }
    var showRetroactiveNapDialog by remember { mutableStateOf(false) }
    var retroactiveNapDateKey by remember { mutableStateOf("") }

    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val homeClockSettings by viewModel.homeClockSettings.collectAsStateWithLifecycle()
    val isHomeMoonPhaseEnabled by viewModel.isHomeMoonPhaseEnabled.collectAsStateWithLifecycle()
    LaunchedEffect(themeMode) {
        onThemeModeChanged(themeMode)
    }

    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val lastSyncTimeMillis by viewModel.lastSyncTimeMillis.collectAsStateWithLifecycle()

    val selectedDateKey by viewModel.selectedDateKey.collectAsStateWithLifecycle()
    val activeSessions by viewModel.activeSessions.collectAsStateWithLifecycle()
    val daySessions by viewModel.currentDaySessions.collectAsStateWithLifecycle()
    val daySummary by viewModel.currentDaySummary.collectAsStateWithLifecycle()
    val checklistEntries by viewModel.currentDayChecklistEntries.collectAsStateWithLifecycle()
    val napAlarmState by viewModel.napAlarmState.collectAsStateWithLifecycle()

    val isViewingPastHistory = !viewModel.isToday(selectedDateKey) &&
        !showNotesScreen && !showDailyTodoScreen && !showSleepScreen &&
        !showMayaScreen && activeSadhanaTopic == null && !showAnalyticsScreen

    val hasActiveSubScreen = showNotesScreen || showDailyTodoScreen || showSleepScreen ||
        showMayaScreen || activeSadhanaTopic != null || showAnalyticsScreen || isViewingPastHistory

    LaunchedEffect(hasActiveSubScreen) {
        if (!hasActiveSubScreen) {
            visitedPriorityScreens = emptySet()
            pendingChoiceBaseVisited = emptySet()
            highlightedTodoItemId = null
        }
    }

    BackHandler(
        enabled = hasActiveSubScreen
    ) {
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

    val topBarTitle = when {
        showNotesScreen ||
            showDailyTodoScreen ||
            showSleepScreen ||
            showMayaScreen ||
            activeSadhanaTopic != null -> ""
        showAnalyticsScreen -> "Consolidated Analytics"
        else -> ""
    }

    val hideTopHeaderStrip = showNotesScreen || showSleepScreen || showDailyTodoScreen || showMayaScreen || activeSadhanaTopic != null

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = if (isReadingDimActive) Color(0xFF070605) else MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.navigationBars.union(
            WindowInsets.displayCutout.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
        ),
        topBar = {
            if (!hideTopHeaderStrip) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .windowInsetsPadding(
                            WindowInsets.displayCutout.union(WindowInsets.statusBars)
                                .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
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
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (topBarTitle.isNotEmpty()) {
                        Text(
                            text = topBarTitle,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .testTag("top_app_bar_title")
                        )
                    } else {
                        Spacer(modifier = Modifier.size(1.dp))
                    }
                }

                val isOnAnalyticsOnly = showAnalyticsScreen &&
                    !showNotesScreen && !showDailyTodoScreen && !showSleepScreen &&
                    !showMayaScreen && activeSadhanaTopic == null
                val accountLabel = currentUser?.displayName?.takeIf { it.isNotBlank() }
                    ?: currentUser?.email
                    ?: "Account & Cloud Sync"

                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("top_app_bar_more_button")
                    ) {
                        Box {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Menu",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                            )
                            if (notificationsBlocked) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .align(Alignment.TopEnd)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.85f))
                                )
                            }
                        }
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
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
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
                                    Icon(
                                        imageVector = Icons.Default.BarChart,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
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
                            text = {
                                Text(
                                    if (notificationsBlocked) {
                                        "Awareness & Reminders (Paused)"
                                    } else {
                                        "Awareness & Reminders"
                                    }
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = if (notificationsBlocked) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                showAwarenessSheet = true
                            },
                            modifier = Modifier.testTag("overflow_menu_awareness_item")
                        )

                        DropdownMenuItem(
                            text = { Text("Priority Order") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.SwapVert,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                showPriorityDialog = true
                            },
                            modifier = Modifier.testTag("overflow_menu_priority_item")
                        )

                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = accountLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.CloudSync,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                showAccountSheet = true
                            },
                            modifier = Modifier.testTag("overflow_menu_account_item")
                        )

                        DropdownMenuItem(
                            text = { Text("Theme: ${themeMode.label}") },
                            leadingIcon = {
                                Icon(
                                    imageVector = when (themeMode) {
                                        AppThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                                        AppThemeMode.LIGHT -> Icons.Default.LightMode
                                        AppThemeMode.DARK -> Icons.Default.DarkMode
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                showThemeDialog = true
                            },
                            modifier = Modifier.testTag("overflow_menu_theme_item")
                        )

                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (homeClockSettings.isEnabled) {
                                        "Home Clock: On"
                                    } else {
                                        "Home Clock: Off"
                                    }
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                showHomeClockDialog = true
                            },
                            modifier = Modifier.testTag("overflow_menu_home_clock_item")
                        )

                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (isHomeMoonPhaseEnabled) {
                                        "Moon Phase: On"
                                    } else {
                                        "Moon Phase: Off"
                                    }
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.NightsStay,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                viewModel.toggleHomeMoonPhaseEnabled()
                            },
                            modifier = Modifier.testTag("overflow_menu_moon_phase_item")
                        )

                        DropdownMenuItem(
                            text = { Text("Share Report") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                showTopShareDialog = true
                            },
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
                .then(
                    if (hideTopHeaderStrip) {
                        Modifier.windowInsetsPadding(
                            WindowInsets.displayCutout.union(WindowInsets.statusBars)
                                .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            if (showNotesScreen) {
                NotesLearningsScreen(
                    viewModel = viewModel,
                    selectedDateKey = selectedDateKey,
                    activeSessions = activeSessions,
                    dailySummary = daySummary,
                    onOpenAccountSheet = {
                        showAccountSheet = true
                    },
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
                    onOpenAccountSheet = {
                        showAccountSheet = true
                    },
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
                    onOpenRetroactiveSleep = { date ->
                        retroactiveDateKey = date
                        showRetroactiveSleepDialog = true
                    },
                    onOpenRetroactiveNap = { date ->
                        retroactiveNapDateKey = date
                        showRetroactiveNapDialog = true
                    },
                    onOpenAccountSheet = {
                        showAccountSheet = true
                    },
                    initialEditNapSessionId = externalEditStaleNapSessionId,
                    onConsumeInitialEditNapSession = onConsumeExternalEditStaleNapSessionId,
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
                    onOpenAccountSheet = {
                        showAccountSheet = true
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
                    onOpenAccountSheet = {
                        showAccountSheet = true
                    },
                    onReadingDimActiveChanged = onReadingDimActiveChanged,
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
                    onOpenRetroactiveSleep = { date ->
                        retroactiveDateKey = date
                        showRetroactiveSleepDialog = true
                    },
                    onOpenRetroactiveNap = { date ->
                        retroactiveNapDateKey = date
                        showRetroactiveNapDialog = true
                    },
                    onOpenAccountSheet = {
                        showAccountSheet = true
                    },
                    onTriggerPriorityAction = {
                        triggerPriorityNavigation(null)
                    }
                )
            }
        }
    }

    if (showTopShareDialog) {
        val currentPeriod by viewModel.selectedPeriod.collectAsStateWithLifecycle()
        val dailyShareFields by viewModel.dailyShareFields.collectAsStateWithLifecycle()
        val consolidatedShareFields by viewModel.consolidatedShareFields.collectAsStateWithLifecycle()
        val dailyShareHeader by viewModel.dailyShareHeader.collectAsStateWithLifecycle()
        val dailyShareFooter by viewModel.dailyShareFooter.collectAsStateWithLifecycle()
        val dailyIncludeAppFooter by viewModel.dailyIncludeAppFooter.collectAsStateWithLifecycle()
        val consolidatedShareHeader by viewModel.consolidatedShareHeader.collectAsStateWithLifecycle()
        val consolidatedShareFooter by viewModel.consolidatedShareFooter.collectAsStateWithLifecycle()
        val consolidatedIncludeAppFooter by viewModel.consolidatedIncludeAppFooter.collectAsStateWithLifecycle()
        val isViewingAnalytics = showAnalyticsScreen &&
            !showNotesScreen && !showDailyTodoScreen && !showSleepScreen && !showMayaScreen && activeSadhanaTopic == null
        val shareText = if (!isViewingAnalytics) {
            viewModel.generateDailyReportText(
                dateKey = selectedDateKey,
                includedFields = dailyShareFields,
                customHeader = dailyShareHeader,
                customFooter = dailyShareFooter,
                includeAppFooter = dailyIncludeAppFooter
            )
        } else {
            viewModel.generateConsolidatedReportText(
                period = currentPeriod,
                includedFields = consolidatedShareFields,
                customHeader = consolidatedShareHeader,
                customFooter = consolidatedShareFooter,
                includeAppFooter = consolidatedIncludeAppFooter
            )
        }
        val title = if (!isViewingAnalytics) {
            "Daily Activity Card"
        } else {
            "${currentPeriod.label} Summary"
        }
        val fieldOptions = if (!isViewingAnalytics) {
            DailyShareField.entries.map { field ->
                ShareFieldOption(
                    key = field.name,
                    label = field.label,
                    selected = field in dailyShareFields
                )
            }
        } else {
            ConsolidatedShareField.entries.map { field ->
                ShareFieldOption(
                    key = field.name,
                    label = field.label,
                    selected = field in consolidatedShareFields
                )
            }
        }
        ShareReportDialog(
            title = title,
            reportText = shareText,
            onDismiss = { showTopShareDialog = false },
            fieldOptions = fieldOptions,
            onToggleField = { key ->
                if (!isViewingAnalytics) {
                    DailyShareField.fromKey(key)?.let { viewModel.toggleDailyShareField(it) }
                } else {
                    ConsolidatedShareField.fromKey(key)?.let { viewModel.toggleConsolidatedShareField(it) }
                }
            },
            customHeader = if (!isViewingAnalytics) dailyShareHeader else consolidatedShareHeader,
            onHeaderChange = { newValue ->
                if (!isViewingAnalytics) {
                    viewModel.updateDailyShareHeader(newValue)
                } else {
                    viewModel.updateConsolidatedShareHeader(newValue)
                }
            },
            customFooter = if (!isViewingAnalytics) dailyShareFooter else consolidatedShareFooter,
            onFooterChange = { newValue ->
                if (!isViewingAnalytics) {
                    viewModel.updateDailyShareFooter(newValue)
                } else {
                    viewModel.updateConsolidatedShareFooter(newValue)
                }
            },
            includeAppFooter = if (!isViewingAnalytics) dailyIncludeAppFooter else consolidatedIncludeAppFooter,
            onToggleAppFooter = { included ->
                if (!isViewingAnalytics) {
                    viewModel.setDailyIncludeAppFooter(included)
                } else {
                    viewModel.setConsolidatedIncludeAppFooter(included)
                }
            }
        )
    }

    if (showAccountSheet) {
        AccountSyncSheet(
            viewModel = viewModel,
            currentUser = currentUser,
            syncStatus = syncStatus,
            lastSyncTimeMillis = lastSyncTimeMillis,
            onDismiss = { showAccountSheet = false }
        )
    }

    if (showAwarenessSheet) {
        AwarenessSettingsSheet(
            onDismiss = {
                showAwarenessSheet = false
                notificationsBlocked = !NotificationHelper.canPostNotifications(context)
            }
        )
    }

    if (showThemeDialog) {
        AppThemePickerDialog(
            currentMode = themeMode,
            onSelectMode = { mode ->
                viewModel.setThemeMode(mode)
                onThemeModeChanged(mode)
            },
            onDismiss = { showThemeDialog = false }
        )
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

    if (showRetroactiveSleepDialog) {
        val targetDate = retroactiveDateKey.ifBlank { selectedDateKey }
        RetroactiveSleepDialog(
            dateKey = targetDate,
            onDismiss = { showRetroactiveSleepDialog = false },
            onSaveSleep = { bed, wake, dur, startMs, endMs ->
                viewModel.recordRetroactiveSleep(
                    dateKey = targetDate,
                    bedTime = bed,
                    wakeTime = wake,
                    durationMinutes = dur,
                    startMillis = startMs,
                    endMillis = endMs
                )
                showRetroactiveSleepDialog = false
            }
        )
    }

    if (showRetroactiveNapDialog) {
        val targetDate = retroactiveNapDateKey.ifBlank { selectedDateKey }
        RetroactiveNapDialog(
            dateKey = targetDate,
            onDismiss = { showRetroactiveNapDialog = false },
            onSaveNap = { startMs, endMs, durationMinutes, note ->
                viewModel.recordRetroactiveNap(
                    dateKey = targetDate,
                    startMillis = startMs,
                    endMillis = endMs,
                    durationMinutes = durationMinutes,
                    note = note
                )
                showRetroactiveNapDialog = false
            }
        )
    }

    if (napAlarmState.isRinging) {
        val activeNap = activeSessions.firstOrNull {
            it.activityType == "SLEEP" && (it.subType == "NAP" || it.subType == "DAY_NAP")
        }
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            NapAlarmLockScreenContent(
                napStartMillis = activeNap?.startTimeMillis ?: 0L,
                onWakeUp = {
                    viewModel.wakeUpFromNapAlarm(activeNap?.id)
                },
                onSnooze10m = {
                    viewModel.snoozeNapAlarm()
                },
                onStopAlarmKeepSleeping = {
                    viewModel.stopNapAlarmKeepSleeping()
                }
            )
        }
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
        val prioritySkipRules by viewModel.prioritySkipRules.collectAsStateWithLifecycle()
        val excludedPriorityItems by viewModel.excludedPriorityItems.collectAsStateWithLifecycle()
        val checklistItems by viewModel.allChecklistItems.collectAsStateWithLifecycle()
        ActivityPriorityDialog(
            tiers = priorityTiers,
            checklistItems = checklistItems,
            skipRules = prioritySkipRules,
            excludedItems = excludedPriorityItems,
            onMoveUp = { viewModel.movePriorityItemUp(it) },
            onMoveDown = { viewModel.movePriorityItemDown(it) },
            onToggleTieWithAbove = { viewModel.togglePriorityTieWithAbove(it) },
            onUpdateSkipRule = { key, rule -> viewModel.updatePrioritySkipRule(key, rule) },
            onUpdateItemSettings = { key, included, rule ->
                viewModel.updatePriorityItemSettings(key, included, rule)
            },
            onRestoreItem = { viewModel.restorePriorityItem(it) },
            onResetDefaults = { viewModel.resetActivityPriorityTiers() },
            onDismiss = { showPriorityDialog = false }
        )
    }
}
