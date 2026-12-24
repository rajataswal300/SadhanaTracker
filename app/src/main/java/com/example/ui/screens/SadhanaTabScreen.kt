package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ActivitySession
import com.example.data.model.DailySummary
import com.example.data.model.SubScreenAlignment
import com.example.data.model.SubScreenKey
import com.example.data.prefs.LayoutPreferences
import com.example.ui.components.AlignableSubScreenLayout
import com.example.ui.components.BookLibrarySheet
import com.example.ui.components.BookReadingTrendChartCard
import com.example.ui.components.Chanted16RoundsSection
import com.example.ui.components.CollapsibleTrendsPanel
import com.example.ui.components.DailyContextHeader
import com.example.ui.components.DurationFilterStrip
import com.example.ui.components.LectureSection
import com.example.ui.components.LectureTrendChartCard
import com.example.ui.components.MorningChantingTrendChartCard
import com.example.ui.components.ReadingDimOverlay
import com.example.ui.components.ReadingSection
import com.example.ui.components.TimerHelpers
import com.example.ui.theme.chantingAccentColor
import com.example.ui.theme.lectureAccentColor
import com.example.ui.viewmodel.DailyTrackerViewModel
import kotlinx.coroutines.launch

private tailrec fun Context.findSadhanaActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findSadhanaActivity()
    else -> null
}

enum class SadhanaSubFilter(val label: String, val screenTitle: String) {
    CHANTING("Chanting", "Chanting"),
    READING("Reading", "Book Reading"),
    LECTURES("Lectures", "Prabhupada Lectures")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SadhanaTabScreen(
    viewModel: DailyTrackerViewModel,
    selectedDateKey: String,
    sessions: List<ActivitySession>,
    activeSessions: List<ActivitySession>,
    dailySummary: DailySummary?,
    activeSubFilter: SadhanaSubFilter = SadhanaSubFilter.CHANTING,
    onOpenAccountSheet: (() -> Unit)? = null,
    onReadingDimActiveChanged: (Boolean) -> Unit = {},
    onTriggerPriorityAction: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var showBookLibrarySheet by remember { mutableStateOf(false) }
    val bookLibrarySheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    val currentlyReadingBooks by viewModel.currentlyReadingBooks.collectAsStateWithLifecycle()
    val selectedBookForSession by viewModel.selectedBookForSession.collectAsStateWithLifecycle()

    val lecturePlaylists by viewModel.lecturePlaylists.collectAsStateWithLifecycle()
    val lecturePlaylistUrl by viewModel.lecturePlaylistUrl.collectAsStateWithLifecycle()
    val lecturePlaylistId by viewModel.lecturePlaylistId.collectAsStateWithLifecycle()
    val lecturePlaylistTitle by viewModel.lecturePlaylistTitle.collectAsStateWithLifecycle()
    val lectureCurrentVideoIndex by viewModel.lectureCurrentVideoIndex.collectAsStateWithLifecycle()
    val lectureCurrentVideoId by viewModel.lectureCurrentVideoId.collectAsStateWithLifecycle()
    val lectureCurrentVideoTitle by viewModel.lectureCurrentVideoTitle.collectAsStateWithLifecycle()
    val isFetchingCurrentVideoInfo by viewModel.isFetchingCurrentVideoInfo.collectAsStateWithLifecycle()
    val lectureTotalVideos by viewModel.lectureTotalVideos.collectAsStateWithLifecycle()

    val chantedPlaylists by viewModel.chantedPlaylists.collectAsStateWithLifecycle()
    val chantedPlaylistUrl by viewModel.chantedPlaylistUrl.collectAsStateWithLifecycle()
    val chantedPlaylistId by viewModel.chantedPlaylistId.collectAsStateWithLifecycle()
    val chantedPlaylistTitle by viewModel.chantedPlaylistTitle.collectAsStateWithLifecycle()
    val chantedCurrentVideoIndex by viewModel.chantedCurrentVideoIndex.collectAsStateWithLifecycle()
    val chantedCurrentVideoId by viewModel.chantedCurrentVideoId.collectAsStateWithLifecycle()
    val chantedCurrentVideoTitle by viewModel.chantedCurrentVideoTitle.collectAsStateWithLifecycle()
    val isFetchingChantedVideoInfo by viewModel.isFetchingChantedVideoInfo.collectAsStateWithLifecycle()
    val chantedTotalVideos by viewModel.chantedTotalVideos.collectAsStateWithLifecycle()

    val interruptedReadingSession by viewModel.interruptedReadingSession.collectAsStateWithLifecycle()
    val consolidatedReport by viewModel.consolidatedReport.collectAsStateWithLifecycle()
    val subScreenAlignments by viewModel.subScreenAlignments.collectAsStateWithLifecycle()
    val subScreenKey = when (activeSubFilter) {
        SadhanaSubFilter.CHANTING -> SubScreenKey.CHANTING
        SadhanaSubFilter.READING -> SubScreenKey.READING
        SadhanaSubFilter.LECTURES -> SubScreenKey.LECTURES
    }
    val alignment = subScreenAlignments[subScreenKey] ?: SubScreenAlignment.DEFAULT
    var isTrendsExpanded by remember(activeSubFilter) { mutableStateOf(false) }

    val activeReadingSession = remember(activeSessions) { activeSessions.find { it.activityType == "READING" } }
    val readingDimBrightness by viewModel.readingDimBrightness.collectAsStateWithLifecycle()
    var isTemporarilyUndimmed by remember(activeReadingSession?.id) { mutableStateOf(false) }
    var isLifecyclePaused by remember { mutableStateOf(false) }
    var savedWindowBrightness by remember { mutableStateOf<Float?>(null) }

    val isReadingDimActive = activeSubFilter == SadhanaSubFilter.READING &&
        activeReadingSession != null &&
        !isTemporarilyUndimmed
    val shouldDimWindowBrightness = isReadingDimActive && !isLifecyclePaused

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        isLifecyclePaused = true
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        isLifecyclePaused = false
    }

    LaunchedEffect(isReadingDimActive) {
        onReadingDimActiveChanged(isReadingDimActive)
    }

    DisposableEffect(context, shouldDimWindowBrightness, readingDimBrightness) {
        val window = context.findSadhanaActivity()?.window
        if (window != null) {
            if (shouldDimWindowBrightness) {
                if (savedWindowBrightness == null) {
                    savedWindowBrightness = window.attributes.screenBrightness
                }
                val attrs = window.attributes
                attrs.screenBrightness = readingDimBrightness.coerceIn(
                    LayoutPreferences.MIN_READING_DIM_BRIGHTNESS,
                    LayoutPreferences.MAX_READING_DIM_BRIGHTNESS
                )
                window.attributes = attrs
            } else if (savedWindowBrightness != null) {
                val attrs = window.attributes
                attrs.screenBrightness = savedWindowBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = attrs
                savedWindowBrightness = null
            }
        }
        onDispose {}
    }

    DisposableEffect(context) {
        onDispose {
            val window = context.findSadhanaActivity()?.window
            val priorBrightness = savedWindowBrightness
            if (window != null && priorBrightness != null) {
                val attrs = window.attributes
                attrs.screenBrightness = priorBrightness
                window.attributes = attrs
                savedWindowBrightness = null
            }
            onReadingDimActiveChanged(false)
        }
    }

    val isToday = remember(selectedDateKey) { viewModel.isToday(selectedDateKey) }
    val displayDate = remember(selectedDateKey) { viewModel.formatDisplayDate(selectedDateKey) }
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    val scrollToTop: () -> Unit = remember(scrollState) {
        { coroutineScope.launch { scrollState.animateScrollTo(0) } }
    }

    LaunchedEffect(selectedDateKey) {
        if (!isToday) {
            viewModel.jumpToToday()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AlignableSubScreenLayout(
            alignment = alignment,
            isTrendsExpanded = isTrendsExpanded,
            onCycleAlignment = { viewModel.cycleSubScreenAlignment(subScreenKey) },
            screenTestTag = "sadhana_tab_screen",
            onTriggerPriorityAction = onTriggerPriorityAction,
            scrollState = scrollState
        ) {
            DailyContextHeader(
                displayDate = displayDate,
                isToday = isToday,
                isSignedIn = currentUser != null,
                userDisplayLabel = currentUser?.displayName ?: currentUser?.email,
                activeSessions = activeSessions,
                tickerTimeFlow = viewModel.currentTickerTimeMillis,
                onNavigateDate = { viewModel.navigateDate(it) },
                onJumpToToday = { viewModel.jumpToToday() },
                onStopSession = { viewModel.stopSession(it) },
                onOpenAccountSheet = onOpenAccountSheet,
                interruptedReadingSession = interruptedReadingSession,
                activeReadingSession = activeReadingSession,
                onContinueInterruptedReading = {
                    viewModel.continueInterruptedReadingSession(context)
                    scrollToTop()
                },
                onDismissInterruptedReading = {
                    viewModel.dismissInterruptedReadingSession(context)
                },
                showDateSelector = false
            )

            if (activeSubFilter == SadhanaSubFilter.CHANTING) {
                Chanted16RoundsSection(
                    chanted16Rounds = dailySummary?.chanted16Rounds ?: false,
                    onToggleChanted = { chanted -> viewModel.toggleChanted16Rounds(chanted) },
                    playlists = chantedPlaylists,
                    playlistUrl = chantedPlaylistUrl,
                    playlistId = chantedPlaylistId,
                    playlistTitle = chantedPlaylistTitle,
                    currentVideoIndex = chantedCurrentVideoIndex,
                    currentVideoId = chantedCurrentVideoId,
                    currentVideoTitle = chantedCurrentVideoTitle,
                    isFetchingVideoInfo = isFetchingChantedVideoInfo,
                    totalVideos = chantedTotalVideos,
                    onSelectPlaylist = { id -> viewModel.selectChantedPlaylist(id) },
                    onConfigurePlaylist = { url, id, title, idx, tot, vidId, vidTitle, origId ->
                        viewModel.configureChantedPlaylist(url, id, title, idx, tot, vidId, vidTitle, origId)
                    },
                    onRemovePlaylist = { id -> viewModel.removeChantedPlaylist(id) },
                    onClearPlaylist = { viewModel.clearChantedPlaylist() },
                    onIncrementIndex = { viewModel.incrementChantedVideoIndex() },
                    onDecrementIndex = { viewModel.decrementChantedVideoIndex() },
                    isCurrentDay = isToday
                )
            }

            if (activeSubFilter == SadhanaSubFilter.READING) {
                ReadingSection(
                    sessions = sessions,
                    activeReadingSession = activeReadingSession,
                    books = books,
                    currentlyReadingBooks = currentlyReadingBooks,
                    selectedBookForSession = selectedBookForSession,
                    onSelectBookForSession = { book -> viewModel.selectBookForSession(book) },
                    onOpenBookLibrary = { showBookLibrarySheet = true },
                    onStartReading = {
                        viewModel.startReadingSession(context = context)
                        scrollToTop()
                    },
                    onStopReading = { id -> viewModel.stopSession(id) },
                    onDeleteSession = { id -> viewModel.deleteSession(id) },
                    isCurrentDay = isToday,
                    onTagSessionBook = { sessionId, book -> viewModel.updateSessionBook(sessionId, book) },
                    onAddNewBookAndTag = { sessionId, title -> viewModel.addBookAndTagSession(sessionId, title) },
                    onUpdateReadingSessionTimes = { sessionId, startMs, endMs ->
                        viewModel.updateReadingSessionTimes(sessionId, startMs, endMs)
                    },
                    interruptedReadingSession = interruptedReadingSession,
                    onContinueInterruptedReading = {
                        viewModel.continueInterruptedReadingSession(context)
                        scrollToTop()
                    },
                    onDismissInterruptedReading = {
                        viewModel.dismissInterruptedReadingSession(context)
                    },
                    showRedimButton = activeReadingSession != null && isTemporarilyUndimmed,
                    onRedimScreen = {
                        isTemporarilyUndimmed = false
                    }
                )
            }

            if (activeSubFilter == SadhanaSubFilter.LECTURES) {
                LectureSection(
                    lectureWatched = dailySummary?.prabhupadaLectureWatched ?: false,
                    onToggleLecture = { watched -> viewModel.toggleLectureWatched(watched) },
                    playlists = lecturePlaylists,
                    playlistUrl = lecturePlaylistUrl,
                    playlistId = lecturePlaylistId,
                    playlistTitle = lecturePlaylistTitle,
                    currentVideoIndex = lectureCurrentVideoIndex,
                    currentVideoId = lectureCurrentVideoId,
                    currentVideoTitle = lectureCurrentVideoTitle,
                    isFetchingVideoInfo = isFetchingCurrentVideoInfo,
                    totalVideos = lectureTotalVideos,
                    onSelectPlaylist = { id -> viewModel.selectLecturePlaylist(id) },
                    onConfigurePlaylist = { url, id, title, idx, tot, vidId, vidTitle, origId ->
                        viewModel.configureLecturePlaylist(url, id, title, idx, tot, vidId, vidTitle, origId)
                    },
                    onRemovePlaylist = { id -> viewModel.removeLecturePlaylist(id) },
                    onClearPlaylist = { viewModel.clearLecturePlaylist() },
                    onIncrementIndex = { viewModel.incrementLectureVideoIndex() },
                    onDecrementIndex = { viewModel.decrementLectureVideoIndex() },
                    onSetIndex = { idx -> viewModel.setLectureVideoIndex(idx) },
                    isCurrentDay = isToday
                )
            }

            when (activeSubFilter) {
                SadhanaSubFilter.CHANTING -> {
                    CollapsibleTrendsPanel(
                        title = "Momentum & Trends",
                        summaryText = "Morning: ${consolidatedReport.chantedConsistencyPercentage}% (${consolidatedReport.chanted16RoundsDays}/${consolidatedReport.totalDays}d) • Streak: ${consolidatedReport.currentChantingStreakDays}d",
                        icon = Icons.Default.Insights,
                        accentColor = chantingAccentColor(),
                        testTag = "chanting_trends_panel",
                        initialExpanded = false,
                        trend = consolidatedReport.chantingTrend,
                        upIsPositive = true,
                        onExpandedChange = { isTrendsExpanded = it }
                    ) {
                        DurationFilterStrip(
                            viewModel = viewModel,
                            totalDaysCount = consolidatedReport.totalDays
                        )

                        MorningChantingTrendChartCard(
                            report = consolidatedReport,
                            embedded = true
                        )
                    }
                }

                SadhanaSubFilter.READING -> {
                    CollapsibleTrendsPanel(
                        title = "Momentum & Trends",
                        summaryText = "Avg: ${TimerHelpers.formatMinutes(consolidatedReport.averageReadingMinutes.toLong())}/day • Total: ${TimerHelpers.formatMinutes(consolidatedReport.totalReadingMinutes)}",
                        icon = Icons.Default.Insights,
                        accentColor = MaterialTheme.colorScheme.primary,
                        testTag = "reading_trends_panel",
                        initialExpanded = false,
                        trend = consolidatedReport.readingTrend,
                        upIsPositive = true,
                        onExpandedChange = { isTrendsExpanded = it }
                    ) {
                        DurationFilterStrip(
                            viewModel = viewModel,
                            totalDaysCount = consolidatedReport.totalDays
                        )

                        BookReadingTrendChartCard(
                            report = consolidatedReport,
                            embedded = true
                        )
                    }
                }

                SadhanaSubFilter.LECTURES -> {
                    CollapsibleTrendsPanel(
                        title = "Momentum & Trends",
                        summaryText = "Watched: ${consolidatedReport.consistencyPercentage}% (${consolidatedReport.lectureWatchedDays}/${consolidatedReport.totalDays}d) • Streak: ${consolidatedReport.currentLectureStreakDays}d",
                        icon = Icons.Default.Insights,
                        accentColor = lectureAccentColor(),
                        testTag = "lecture_trends_panel",
                        initialExpanded = false,
                        trend = consolidatedReport.lectureTrend,
                        upIsPositive = true,
                        onExpandedChange = { isTrendsExpanded = it }
                    ) {
                        DurationFilterStrip(
                            viewModel = viewModel,
                            totalDaysCount = consolidatedReport.totalDays
                        )

                        LectureTrendChartCard(
                            report = consolidatedReport,
                            embedded = true
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isReadingDimActive && activeReadingSession != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val runningSession = activeReadingSession ?: return@AnimatedVisibility
            ReadingDimOverlay(
                activeReadingSession = runningSession,
                tickerTimeFlow = viewModel.currentTickerTimeMillis,
                dimBrightness = readingDimBrightness,
                onDimBrightnessChange = { level -> viewModel.setReadingDimBrightness(level) },
                onUndimTemporarily = { isTemporarilyUndimmed = true },
                onFinishReading = { id -> viewModel.stopSession(id) }
            )
        }
    }

    if (showBookLibrarySheet) {
        BookLibrarySheet(
            sheetState = bookLibrarySheetState,
            books = books,
            onDismiss = { showBookLibrarySheet = false },
            onAddBook = { title -> viewModel.addBook(title) },
            onUpdateTitle = { id, title -> viewModel.updateBookTitle(id, title) },
            onMarkAsReading = { id -> viewModel.markBookAsReading(id) },
            onMarkAsCompleted = { id -> viewModel.markBookAsCompleted(id) },
            onRereadBook = { id -> viewModel.rereadBook(id) },
            onIncrementCompletion = { id -> viewModel.incrementBookCompletion(id) },
            onDeleteBook = { id -> viewModel.deleteBook(id) },
            onSelectBookForActiveSession = { book ->
                viewModel.selectBookForSession(book)
                showBookLibrarySheet = false
            }
        )
    }
}
