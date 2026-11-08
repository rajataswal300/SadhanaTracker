package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import com.example.ui.theme.isAppInDarkTheme
import com.example.ui.theme.sectionCardBorder
import com.example.ui.theme.sectionCardColors
import com.example.ui.theme.sectionCardElevation
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ActivitySession
import com.example.data.model.ChecklistEntry
import com.example.data.model.DailySummary
import com.example.data.model.SectionType
import com.example.ui.components.ActiveSessionBanner
import com.example.ui.components.DynamicToggleSection
import com.example.ui.components.BookLibrarySheet
import com.example.ui.components.LectureSection
import com.example.ui.components.LearningsHistorySheet
import com.example.ui.components.MayaAttackSection
import com.example.ui.components.NotesAndLearningsCard
import com.example.ui.components.PastDaySummaryView
import com.example.ui.components.ReadingSection
import com.example.ui.components.ReorderSectionsSheet
import com.example.ui.components.ShareReportDialog
import com.example.ui.components.SleepSection
import com.example.ui.viewmodel.DailyTrackerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyTrackerScreen(
    viewModel: DailyTrackerViewModel,
    selectedDateKey: String,
    currentTickerTime: Long,
    sessions: List<ActivitySession>,
    activeSessions: List<ActivitySession>,
    dailySummary: DailySummary?,
    checklistEntries: List<ChecklistEntry>,
    onOpenRetroactiveSleep: ((String) -> Unit)? = null,
    onOpenAwarenessSettings: (() -> Unit)? = null,
    onOpenAccountSheet: (() -> Unit)? = null
) {
    var showShareDialog by remember { mutableStateOf(false) }
    var showReorderSheet by remember { mutableStateOf(false) }
    var showLearningsHistory by remember { mutableStateOf(false) }
    var showBookLibrarySheet by remember { mutableStateOf(false) }
    val reorderSheetState = rememberModalBottomSheetState()
    val historySheetState = rememberModalBottomSheetState()
    val bookLibrarySheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val sectionOrder by viewModel.sectionOrder.collectAsStateWithLifecycle()
    val allSummariesWithNotes by viewModel.allSummariesWithNotes.collectAsStateWithLifecycle()
    val carryForwardCandidate by viewModel.latestPreviousNotesCandidate.collectAsStateWithLifecycle()
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    val currentlyReadingBooks by viewModel.currentlyReadingBooks.collectAsStateWithLifecycle()
    val selectedBookForSession by viewModel.selectedBookForSession.collectAsStateWithLifecycle()

    val activeSleepSession = activeSessions.find { it.activityType == "SLEEP" }
    val activeReadingSession = activeSessions.find { it.activityType == "READING" }
    val isToday = viewModel.isToday(selectedDateKey)
    val displayDate = viewModel.formatDisplayDate(selectedDateKey)

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val scrollToTopOfScreen = {
        coroutineScope.launch {
            listState.animateScrollToItem(index = 0)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("daily_tracker_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Date Selector & Reorder Header
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("date_selector_card"),
                shape = RoundedCornerShape(16.dp),
                border = sectionCardBorder(),
                colors = sectionCardColors(),
                elevation = sectionCardElevation()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { viewModel.navigateDate(-1) },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("prev_date_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous Day")
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable { viewModel.jumpToToday() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isToday) "Today ($displayDate)" else displayDate,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isToday) {
                            IconButton(
                                onClick = { showReorderSheet = true },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("reorder_sections_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapVert,
                                    contentDescription = "Rearrange Sections",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        IconButton(
                            onClick = { viewModel.navigateDate(1) },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("next_date_button"),
                            enabled = !isToday
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Next Day",
                                tint = if (!isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                            )
                        }
                    }
                }
            }
        }

        // Real-Time Cloud Sync Status Pill / Guest Mode Banner
        item {
            if (currentUser == null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAccountSheet?.invoke() }
                        .testTag("cloud_sync_guest_banner"),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cloud Sync is Disconnected",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "Sign in to sync your sadhana and books across all your Android devices in real-time.",
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Sign In",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            } else {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAccountSheet?.invoke() }
                        .testTag("cloud_sync_active_pill"),
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF2E7D32).copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color(0xFF2E7D32).copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDone,
                            contentDescription = null,
                            tint = Color(0xFF2E7D32),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Real-Time Sync Active (${currentUser?.displayName ?: currentUser?.email ?: "Signed In"})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF2E7D32),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (isToday) {
            // Active Session Pulsing Live Banner
            if (activeSessions.isNotEmpty()) {
                item {
                    ActiveSessionBanner(
                        activeSessions = activeSessions,
                        currentTickerTime = currentTickerTime,
                        onStopSession = { sessionId -> viewModel.stopSession(sessionId) }
                    )
                }
            }

            // Draggable & Reorderable Sections in user's custom order
            items(
                items = sectionOrder,
                key = { it.name }
            ) { section ->
                Box(modifier = Modifier.animateItem()) {
                    when (section) {
                        SectionType.TOGGLES -> DynamicToggleSection(
                            toggleEntries = checklistEntries,
                            onToggleItem = { itemId, isCompleted -> viewModel.toggleChecklistItem(itemId, isCompleted) },
                            onAddItem = { title -> viewModel.addChecklistItem(title) },
                            onEditTitle = { itemId, newTitle -> viewModel.updateChecklistItemTitle(itemId, newTitle) },
                            onDeleteItem = { itemId -> viewModel.deleteChecklistItem(itemId) },
                            isCurrentDay = true,
                            onOpenReorder = { showReorderSheet = true }
                        )
                        SectionType.SLEEP -> SleepSection(
                            sessions = sessions,
                            dailySummary = dailySummary,
                            activeSleepSession = activeSleepSession,
                            onStartSleep = { isNight ->
                                viewModel.startSleepSession(isNight)
                                scrollToTopOfScreen()
                            },
                            onWakeUp = { id -> viewModel.stopSession(id) },
                            onUpdateTimes = { bed, wake -> viewModel.updateBedAndWakeTimes(bed, wake) },
                            onDeleteSession = { id -> viewModel.deleteSession(id) },
                            isCurrentDay = true,
                            onOpenReorder = { showReorderSheet = true },
                            onOpenRetroactiveSleep = onOpenRetroactiveSleep?.let { cb -> { cb(selectedDateKey) } }
                        )
                        SectionType.READING -> ReadingSection(
                            sessions = sessions,
                            activeReadingSession = activeReadingSession,
                            books = books,
                            currentlyReadingBooks = currentlyReadingBooks,
                            selectedBookForSession = selectedBookForSession,
                            onSelectBookForSession = { book -> viewModel.selectBookForSession(book) },
                            onOpenBookLibrary = { showBookLibrarySheet = true },
                            onStartReading = {
                                viewModel.startReadingSession()
                                scrollToTopOfScreen()
                            },
                            onStopReading = { id -> viewModel.stopSession(id) },
                            onDeleteSession = { id -> viewModel.deleteSession(id) },
                            isCurrentDay = true,
                            onOpenReorder = { showReorderSheet = true },
                            onTagSessionBook = { sessionId, book -> viewModel.updateSessionBook(sessionId, book) },
                            onAddNewBookAndTag = { sessionId, title -> viewModel.addBookAndTagSession(sessionId, title) }
                        )
                        SectionType.LECTURE -> LectureSection(
                            lectureWatched = dailySummary?.prabhupadaLectureWatched ?: false,
                            onToggleLecture = { watched -> viewModel.toggleLectureWatched(watched) },
                            isCurrentDay = true,
                            onOpenReorder = { showReorderSheet = true }
                        )
                        SectionType.MAYA_ATTACK -> MayaAttackSection(
                            mayaAttackOccurred = dailySummary?.strongMayaAttack ?: false,
                            onToggleMayaAttack = { attacked -> viewModel.toggleMayaAttack(attacked) },
                            isCurrentDay = true,
                            onOpenReorder = { showReorderSheet = true }
                        )
                        SectionType.NOTES -> NotesAndLearningsCard(
                            currentNotes = dailySummary?.notes ?: "",
                            allSummariesWithNotes = allSummariesWithNotes,
                            previousNotesCandidate = carryForwardCandidate,
                            onSaveNotes = { notes -> viewModel.updateDailyNotes(notes) },
                            onOpenHistory = { showLearningsHistory = true },
                            isCurrentDay = true,
                            onOpenReorder = { showReorderSheet = true }
                        )
                        SectionType.SHARE -> Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showShareDialog = true }
                                .testTag("share_daily_card"),
                            shape = RoundedCornerShape(16.dp),
                            border = if (isAppInDarkTheme()) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                            } else {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                            },
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Share Today's Sadhana Card",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = "Send summary with checklist to friends via WhatsApp or copy",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Button(
                                        onClick = { showShareDialog = true },
                                        modifier = Modifier.testTag("open_share_dialog_button"),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Share", fontSize = 12.sp)
                                    }

                                    Spacer(modifier = Modifier.width(4.dp))
                                    IconButton(
                                        onClick = { showReorderSheet = true },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("reorder_handle_share")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DragIndicator,
                                            contentDescription = "Rearrange Sections",
                                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                        SectionType.SHEETS -> {}
                    }
                }
            }
        } else {
            // Active Session Banner safeguard if session is running
            if (activeSessions.isNotEmpty()) {
                item {
                    ActiveSessionBanner(
                        activeSessions = activeSessions,
                        currentTickerTime = currentTickerTime,
                        onStopSession = { sessionId -> viewModel.stopSession(sessionId) }
                    )
                }
            }

            // Dedicated Past Day Summary Dashboard
            item {
                PastDaySummaryView(
                    dateKey = selectedDateKey,
                    displayDate = displayDate,
                    sessions = sessions,
                    dailySummary = dailySummary,
                    checklistEntries = checklistEntries,
                    onJumpToToday = { viewModel.jumpToToday() },
                    onShareDay = { showShareDialog = true },
                    onToggleLecture = { watched -> viewModel.toggleLectureWatched(watched) },
                    onToggleMayaAttack = { attacked -> viewModel.toggleMayaAttack(attacked) },
                    onUpdateTimes = { bed, wake -> viewModel.updateBedAndWakeTimes(bed, wake) },
                    onToggleChecklistItem = { itemId, isCompleted -> viewModel.toggleChecklistItem(itemId, isCompleted) },
                    onUpdateNotes = { notes -> viewModel.updateDailyNotes(notes, selectedDateKey) },
                    onOpenRetroactiveSleep = onOpenRetroactiveSleep?.let { cb -> { cb(selectedDateKey) } },
                    books = books,
                    onTagSessionBook = { sessionId, book -> viewModel.updateSessionBook(sessionId, book) },
                    onAddNewBookAndTag = { sessionId, title -> viewModel.addBookAndTagSession(sessionId, title) }
                )
            }
        }
    }

    if (showShareDialog) {
        val report = viewModel.generateDailyReportText(selectedDateKey)
        ShareReportDialog(
            title = "Daily Activity Card",
            reportText = report,
            onDismiss = { showShareDialog = false }
        )
    }

    if (showReorderSheet) {
        ReorderSectionsSheet(
            sheetState = reorderSheetState,
            currentOrder = sectionOrder,
            onMoveSection = { from, to -> viewModel.moveSection(from, to) },
            onResetOrder = { viewModel.resetSectionOrder() },
            onDismiss = { showReorderSheet = false }
        )
    }

    if (showLearningsHistory) {
        LearningsHistorySheet(
            sheetState = historySheetState,
            allSummariesWithNotes = allSummariesWithNotes,
            onSaveNotesForDate = { dateKey, notes -> viewModel.updateDailyNotes(notes, dateKey) },
            onDismiss = { showLearningsHistory = false }
        )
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
