package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ActivitySession
import com.example.data.model.DailySummary
import com.example.ui.components.BookLibrarySheet
import com.example.ui.components.BookReadingTrendChartCard
import com.example.ui.components.Chanted16RoundsSection
import com.example.ui.components.CollapsibleTrendsPanel
import com.example.ui.components.DailyContextHeader
import com.example.ui.components.DurationFilterStrip
import com.example.ui.components.LectureSection
import com.example.ui.components.MorningChantingTrendChartCard
import com.example.ui.components.ReadingSection
import com.example.ui.components.SpiritualHabitsMatrixCard
import com.example.ui.components.TimerHelpers
import com.example.ui.components.TopicKpiTile
import com.example.ui.viewmodel.DailyTrackerViewModel
import kotlinx.coroutines.launch

enum class SadhanaSubFilter(val label: String) {
    CHANTING("Chanting"),
    READING("Reading"),
    LECTURES("Lectures")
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
    onSelectSubFilter: (SadhanaSubFilter) -> Unit = {},
    onOpenAccountSheet: (() -> Unit)? = null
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

    val activeReadingSession = remember(activeSessions) { activeSessions.find { it.activityType == "READING" } }
    val isToday = remember(selectedDateKey) { viewModel.isToday(selectedDateKey) }
    val displayDate = remember(selectedDateKey) { viewModel.formatDisplayDate(selectedDateKey) }
    val scrollState = rememberScrollState()
    val filterScrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    val scrollToTop: () -> Unit = remember(scrollState) {
        { coroutineScope.launch { scrollState.animateScrollTo(0) } }
    }

    LaunchedEffect(selectedDateKey) {
        if (!isToday) {
            viewModel.jumpToToday()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp)
            .testTag("sadhana_tab_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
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

            // Focus sub-filter strip: Chanting | Reading | Lectures
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(filterScrollState)
                    .testTag("sadhana_subfilter_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SadhanaSubFilter.entries.forEach { filter ->
                    val selected = filter == activeSubFilter
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectSubFilter(filter) },
                        label = { Text(filter.label) },
                        modifier = Modifier.testTag("sadhana_filter_${filter.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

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
                    interruptedReadingSession = interruptedReadingSession,
                    onContinueInterruptedReading = {
                        viewModel.continueInterruptedReadingSession(context)
                        scrollToTop()
                    },
                    onDismissInterruptedReading = {
                        viewModel.dismissInterruptedReadingSession(context)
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

            CollapsibleTrendsPanel(
                title = "Sadhana Momentum & Trends",
                summaryText = "Chanting ${consolidatedReport.chantedConsistencyPercentage}% • Read ${TimerHelpers.formatMinutes(consolidatedReport.averageReadingMinutes.toLong())}/day • Tap to view analytics",
                icon = Icons.Default.Insights,
                accentColor = Color(0xFFEF6C00),
                testTag = "sadhana_trends_panel",
                initialExpanded = false
            ) {
                DurationFilterStrip(
                    viewModel = viewModel,
                    totalDaysCount = consolidatedReport.totalDays
                )

                // Period Sadhana KPIs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TopicKpiTile(
                        value = "${consolidatedReport.chantedConsistencyPercentage}%",
                        label = "Morning Chanting",
                        accentColor = Color(0xFFEF6C00),
                        modifier = Modifier.weight(1f)
                    )
                    TopicKpiTile(
                        value = TimerHelpers.formatMinutes(consolidatedReport.averageReadingMinutes.toLong()),
                        label = "Avg Reading / day",
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    TopicKpiTile(
                        value = "${consolidatedReport.consistencyPercentage}%",
                        label = "Lectures Watched",
                        accentColor = Color(0xFF2E7D32),
                        modifier = Modifier.weight(1f)
                    )
                }

                MorningChantingTrendChartCard(report = consolidatedReport)
                BookReadingTrendChartCard(report = consolidatedReport)
                SpiritualHabitsMatrixCard(report = consolidatedReport)
            }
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
