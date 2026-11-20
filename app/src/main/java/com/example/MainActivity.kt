package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.data.auth.AuthManager
import com.example.data.awareness.CallAwarenessManager
import com.example.data.awareness.NotificationHelper
import com.example.data.awareness.SmartAwarenessScheduler
import com.example.data.db.AppDatabase
import com.example.data.firestore.FirestoreSyncRepository
import com.example.data.repository.TrackerRepository
import com.example.ui.components.AccountSyncSheet
import com.example.ui.components.AwarenessSettingsSheet
import com.example.ui.components.RetroactiveNapDialog
import com.example.ui.components.RetroactiveSleepDialog
import com.example.ui.components.ShareReportDialog
import com.example.ui.screens.DailyTodoTabScreen
import com.example.ui.screens.DailyTrackerScreen
import com.example.ui.screens.MayaTabScreen
import com.example.ui.screens.NotesLearningsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SadhanaSubFilter
import com.example.ui.screens.SadhanaTabScreen
import com.example.ui.screens.SleepTabScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.DailyTrackerViewModel
import kotlinx.coroutines.launch

enum class MainDestination(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Default.Today),
    SLEEP("Sleep", Icons.Default.Bedtime),
    SADHANA("Sadhana", Icons.Default.SelfImprovement),
    MAYA("Maya", Icons.Default.Shield),
    ANALYTICS("Analytics", Icons.Default.BarChart)
}

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_SHOW_RETROACTIVE_SLEEP = "extra_show_retroactive_sleep"
        const val EXTRA_RETROACTIVE_DATE_KEY = "extra_retroactive_date_key"
    }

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

        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                MainApp(
                    initialShowRetroactiveSleep = intent?.getBooleanExtra(EXTRA_SHOW_RETROACTIVE_SLEEP, false) ?: false,
                    initialRetroactiveDateKey = intent?.getStringExtra(EXTRA_RETROACTIVE_DATE_KEY) ?: "",
                    onOpenRetroactiveSleepExplicit = { _ -> }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        CallAwarenessManager.startMonitoring(this)
        lifecycleScope.launch {
            SmartAwarenessScheduler.checkAndTriggerMissedSleepNotificationIfNeeded(this@MainActivity)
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
    onOpenRetroactiveSleepExplicit: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val database = remember { AppDatabase.getInstance(context) }
    val awarenessPreferences = remember { com.example.data.awareness.AwarenessPreferences(context) }
    val layoutPreferences = remember { com.example.data.prefs.LayoutPreferences(context) }
    val firestoreSync = remember { FirestoreSyncRepository(context, database.activityDao(), database.bookDao(), awarenessPreferences, layoutPreferences) }
    val repository = remember { TrackerRepository(database.activityDao(), database.bookDao(), firestoreSync, layoutPreferences) }
    val authManager = remember { AuthManager(context) }
    val viewModel: DailyTrackerViewModel = viewModel(
        factory = DailyTrackerViewModel.Factory(repository, layoutPreferences, authManager, awarenessPreferences)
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
        notificationsBlocked = !NotificationHelper.canPostNotifications(context)
    }

    var currentScreen by remember { mutableStateOf(MainDestination.TODAY) }
    var showNotesScreen by remember { mutableStateOf(false) }
    var showDailyTodoScreen by remember { mutableStateOf(false) }
    var sadhanaSubFilter by remember { mutableStateOf(SadhanaSubFilter.CHANTING) }

    var showTopShareDialog by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showAwarenessSheet by remember { mutableStateOf(false) }

    var showRetroactiveSleepDialog by remember { mutableStateOf(initialShowRetroactiveSleep) }
    var retroactiveDateKey by remember { mutableStateOf(initialRetroactiveDateKey) }
    var showRetroactiveNapDialog by remember { mutableStateOf(false) }
    var retroactiveNapDateKey by remember { mutableStateOf("") }

    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val lastSyncTimeMillis by viewModel.lastSyncTimeMillis.collectAsStateWithLifecycle()

    val selectedDateKey by viewModel.selectedDateKey.collectAsStateWithLifecycle()
    val activeSessions by viewModel.activeSessions.collectAsStateWithLifecycle()
    val daySessions by viewModel.currentDaySessions.collectAsStateWithLifecycle()
    val daySummary by viewModel.currentDaySummary.collectAsStateWithLifecycle()
    val checklistEntries by viewModel.currentDayChecklistEntries.collectAsStateWithLifecycle()

    BackHandler(
        enabled = showNotesScreen || showDailyTodoScreen || currentScreen != MainDestination.TODAY
    ) {
        if (showNotesScreen) {
            showNotesScreen = false
        } else if (showDailyTodoScreen) {
            showDailyTodoScreen = false
        } else {
            currentScreen = MainDestination.TODAY
        }
    }

    val topBarTitle = when {
        showNotesScreen -> "Notes & Learnings"
        showDailyTodoScreen -> "Daily Todo"
        else -> when (currentScreen) {
            MainDestination.TODAY -> "Daily Sadhana"
            MainDestination.SLEEP -> "Sleep & Rest"
            MainDestination.SADHANA -> "Chanting & Study"
            MainDestination.MAYA -> "Maya Attack"
            MainDestination.ANALYTICS -> "Consolidated Analytics"
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = topBarTitle,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        if (showNotesScreen || showDailyTodoScreen) {
                            IconButton(
                                onClick = {
                                    if (showNotesScreen) {
                                        showNotesScreen = false
                                    } else {
                                        showDailyTodoScreen = false
                                    }
                                },
                                modifier = Modifier.testTag("top_app_bar_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back"
                                )
                            }
                        }
                    },
                    actions = {
                        if (!showNotesScreen) {
                            // Open Notes & Learnings full-screen view
                            IconButton(
                                onClick = {
                                    showDailyTodoScreen = false
                                    showNotesScreen = true
                                },
                                modifier = Modifier.testTag("top_app_bar_notes_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EditNote,
                                    contentDescription = "Notes & Learnings",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        // Smart Awareness & Reminders Settings
                        IconButton(
                            onClick = { showAwarenessSheet = true },
                            modifier = Modifier.testTag("top_app_bar_awareness_button")
                        ) {
                            Box {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = "Smart Awareness & Reminders",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                if (notificationsBlocked) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .align(Alignment.TopEnd)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.error)
                                    )
                                }
                            }
                        }

                        // Account & Cloud Sync
                        IconButton(
                            onClick = { showAccountSheet = true },
                            modifier = Modifier.testTag("top_app_bar_account_button")
                        ) {
                            if (currentUser != null) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val initial = (currentUser?.displayName ?: currentUser?.email ?: "U")
                                        .firstOrNull()?.uppercase() ?: "U"
                                    Text(
                                        text = initial,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Default.CloudSync,
                                    contentDescription = "Cloud Sync & Google Login",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        // Share Report
                        IconButton(
                            onClick = { showTopShareDialog = true },
                            modifier = Modifier.testTag("top_app_bar_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share Report",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.testTag("main_bottom_nav")
                    ) {
                        MainDestination.entries.forEach { dest ->
                            NavigationBarItem(
                                selected = !showNotesScreen && !showDailyTodoScreen && currentScreen == dest,
                                onClick = {
                                    showNotesScreen = false
                                    showDailyTodoScreen = false
                                    currentScreen = dest
                                },
                                icon = {
                                    Icon(
                                        imageVector = dest.icon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 11.sp
                                    )
                                },
                                modifier = Modifier.testTag("nav_tab_${dest.name.lowercase()}"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .testTag("main_nav_rail")
                    ) {
                        MainDestination.entries.forEach { dest ->
                            NavigationRailItem(
                                selected = !showNotesScreen && !showDailyTodoScreen && currentScreen == dest,
                                onClick = {
                                    showNotesScreen = false
                                    showDailyTodoScreen = false
                                    currentScreen = dest
                                },
                                icon = {
                                    Icon(
                                        imageVector = dest.icon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_tab_${dest.name.lowercase()}"),
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    if (showNotesScreen) {
                        NotesLearningsScreen(
                            viewModel = viewModel,
                            selectedDateKey = selectedDateKey,
                            activeSessions = activeSessions,
                            dailySummary = daySummary,
                            onOpenAccountSheet = {
                                showAccountSheet = true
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
                            }
                        )
                    } else {
                        when (currentScreen) {
                            MainDestination.TODAY -> {
                                DailyTrackerScreen(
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
                                    onNavigateToDailyTodo = { showDailyTodoScreen = true },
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
                                }
                            )
                        }

                        MainDestination.SLEEP -> {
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
                                }
                            )
                        }

                        MainDestination.SADHANA -> {
                            SadhanaTabScreen(
                                viewModel = viewModel,
                                selectedDateKey = selectedDateKey,
                                sessions = daySessions,
                                activeSessions = activeSessions,
                                dailySummary = daySummary,
                                activeSubFilter = sadhanaSubFilter,
                                onSelectSubFilter = { sadhanaSubFilter = it },
                                onOpenAccountSheet = {
                                    showAccountSheet = true
                                }
                            )
                        }

                        MainDestination.MAYA -> {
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
                                }
                            )
                        }

                        MainDestination.ANALYTICS -> {
                            ReportsScreen(viewModel = viewModel)
                        }
                    }
                    }
                }
            }
        }
    }

    if (showTopShareDialog) {
        val currentPeriod by viewModel.selectedPeriod.collectAsStateWithLifecycle()
        val shareText = if (showNotesScreen || showDailyTodoScreen || currentScreen != MainDestination.ANALYTICS) {
            viewModel.generateDailyReportText(selectedDateKey)
        } else {
            viewModel.generateConsolidatedReportText(currentPeriod)
        }
        val title = if (showNotesScreen || showDailyTodoScreen || currentScreen != MainDestination.ANALYTICS) {
            "Daily Activity Card"
        } else {
            "${currentPeriod.label} Summary"
        }
        ShareReportDialog(
            title = title,
            reportText = shareText,
            onDismiss = { showTopShareDialog = false }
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
}
