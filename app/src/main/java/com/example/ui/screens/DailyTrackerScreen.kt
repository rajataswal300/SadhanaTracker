package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ActivitySession
import com.example.data.model.ChecklistEntry
import com.example.data.model.DailySummary
import com.example.ui.components.DailyContextHeader
import com.example.ui.components.PastDaySummaryView
import com.example.ui.components.ShareReportDialog
import com.example.ui.components.TimerHelpers
import com.example.ui.theme.isAppInDarkTheme
import com.example.ui.theme.sectionCardBorder
import com.example.ui.theme.sectionCardColors
import com.example.ui.theme.sectionCardElevation
import com.example.ui.viewmodel.DailyTrackerViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DailyTrackerScreen(
    viewModel: DailyTrackerViewModel,
    selectedDateKey: String,
    sessions: List<ActivitySession>,
    activeSessions: List<ActivitySession>,
    dailySummary: DailySummary?,
    checklistEntries: List<ChecklistEntry>,
    onNavigateToSleep: () -> Unit = {},
    onNavigateToSadhana: (SadhanaSubFilter) -> Unit = {},
    onNavigateToMaya: () -> Unit = {},
    onNavigateToDailyTodo: () -> Unit = {},
    onOpenRetroactiveSleep: ((String) -> Unit)? = null,
    onOpenRetroactiveNap: ((String) -> Unit)? = null,
    onOpenAccountSheet: (() -> Unit)? = null
) {
    var showShareDialog by remember { mutableStateOf(false) }

    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    val interruptedReadingSession by viewModel.interruptedReadingSession.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val activeSleepSession = remember(activeSessions) { activeSessions.find { it.activityType == "SLEEP" } }
    val activeReadingSession = remember(activeSessions) { activeSessions.find { it.activityType == "READING" } }
    val isToday = remember(selectedDateKey) { viewModel.isToday(selectedDateKey) }
    val displayDate = remember(selectedDateKey) { viewModel.formatDisplayDate(selectedDateKey) }
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    val scrollToTop: () -> Unit = remember(scrollState) {
        { coroutineScope.launch { scrollState.animateScrollTo(0) } }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp)
            .testTag("daily_tracker_screen"),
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
                    }
                )

                if (isToday) {
                    // At-a-Glance Daily Pulse Strip linking into dedicated topic views
                    DailyPulseOverviewCard(
                        sessions = sessions,
                        activeSleepSession = activeSleepSession,
                        activeReadingSession = activeReadingSession,
                        dailySummary = dailySummary,
                        checklistEntries = checklistEntries,
                        onNavigateToSleep = onNavigateToSleep,
                        onNavigateToSadhana = onNavigateToSadhana,
                        onNavigateToMaya = onNavigateToMaya,
                        onNavigateToDailyTodo = onNavigateToDailyTodo
                    )

                    // Share Today's Sadhana Card pinned cleanly at bottom
                    ShareTodayCard(onOpenShare = { showShareDialog = true })
                } else {
                    // Past Day Full Summary & Editing Dashboard
                    PastDaySummaryView(
                        dateKey = selectedDateKey,
                        displayDate = displayDate,
                        sessions = sessions,
                        dailySummary = dailySummary,
                        checklistEntries = checklistEntries,
                        onJumpToToday = { viewModel.jumpToToday() },
                        onShareDay = { showShareDialog = true },
                        onToggleLecture = { watched -> viewModel.toggleLectureWatched(watched) },
                        onToggleChanted16Rounds = { chanted -> viewModel.toggleChanted16Rounds(chanted) },
                        onToggleMayaAttack = { attacked -> viewModel.toggleMayaAttack(attacked) },
                        onUpdateTimes = { bed, wake -> viewModel.updateBedAndWakeTimes(bed, wake) },
                        onToggleChecklistItem = { itemId, isCompleted ->
                            viewModel.toggleChecklistItem(itemId, isCompleted)
                        },
                        onUpdateNotes = { notes -> viewModel.updateDailyNotes(notes, selectedDateKey) },
                        onOpenRetroactiveSleep = onOpenRetroactiveSleep?.let { cb -> { cb(selectedDateKey) } },
                        onOpenRetroactiveNap = onOpenRetroactiveNap?.let { cb -> { cb(selectedDateKey) } },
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DailyPulseOverviewCard(
    sessions: List<ActivitySession>,
    activeSleepSession: ActivitySession?,
    activeReadingSession: ActivitySession?,
    dailySummary: DailySummary?,
    checklistEntries: List<ChecklistEntry>,
    onNavigateToSleep: () -> Unit,
    onNavigateToSadhana: (SadhanaSubFilter) -> Unit,
    onNavigateToMaya: () -> Unit,
    onNavigateToDailyTodo: () -> Unit
) {
    val sleepMinutes = remember(sessions) {
        sessions.filter { it.activityType == "SLEEP" }.sumOf { it.durationMinutes }
    }
    val readingMinutes = remember(sessions) {
        sessions.filter { it.activityType == "READING" }.sumOf { it.durationMinutes }
    }
    val chantedDone = dailySummary?.chanted16Rounds == true
    val lectureDone = dailySummary?.prabhupadaLectureWatched == true
    val mayaAttack = dailySummary?.strongMayaAttack == true
    val todoTotal = checklistEntries.size
    val todoDone = remember(checklistEntries) { checklistEntries.count { it.isCompleted } }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("daily_pulse_overview_card"),
        shape = RoundedCornerShape(18.dp),
        border = sectionCardBorder(),
        colors = sectionCardColors(),
        elevation = sectionCardElevation()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Today's Quick Pulse",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Tap any item to open",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PulseNavChip(
                    icon = Icons.Default.Bedtime,
                    label = when {
                        activeSleepSession != null -> "Sleep: Active"
                        sleepMinutes > 0L -> "Sleep: ${TimerHelpers.formatMinutes(sleepMinutes)}"
                        else -> "Sleep: Log"
                    },
                    accent = Color(0xFF3F51B5),
                    isHighlighted = sleepMinutes > 0L || activeSleepSession != null,
                    testTag = "pulse_chip_sleep",
                    onClick = onNavigateToSleep
                )
                PulseNavChip(
                    icon = Icons.Default.SelfImprovement,
                    label = if (chantedDone) "Chanting ✓" else "Chanting: No",
                    accent = Color(0xFFEF6C00),
                    isHighlighted = chantedDone,
                    testTag = "pulse_chip_chanting",
                    onClick = { onNavigateToSadhana(SadhanaSubFilter.CHANTING) }
                )
                PulseNavChip(
                    icon = Icons.Default.MenuBook,
                    label = when {
                        activeReadingSession != null -> "Reading: Active"
                        readingMinutes > 0L -> "Read: ${TimerHelpers.formatMinutes(readingMinutes)}"
                        else -> "Reading: Start"
                    },
                    accent = MaterialTheme.colorScheme.primary,
                    isHighlighted = readingMinutes > 0L || activeReadingSession != null,
                    testTag = "pulse_chip_reading",
                    onClick = { onNavigateToSadhana(SadhanaSubFilter.READING) }
                )
                PulseNavChip(
                    icon = Icons.Default.Headphones,
                    label = if (lectureDone) "Lecture ✓" else "Lecture: No",
                    accent = Color(0xFF2E7D32),
                    isHighlighted = lectureDone,
                    testTag = "pulse_chip_lecture",
                    onClick = { onNavigateToSadhana(SadhanaSubFilter.LECTURES) }
                )
                PulseNavChip(
                    icon = Icons.Default.FactCheck,
                    label = when {
                        todoTotal == 0 -> "Daily Todo: Add"
                        todoDone == todoTotal -> "Daily Todo ✓"
                        else -> "Daily Todo: $todoDone/$todoTotal"
                    },
                    accent = Color(0xFF00796B),
                    isHighlighted = todoDone > 0,
                    testTag = "pulse_chip_daily_todo",
                    onClick = onNavigateToDailyTodo
                )
                PulseNavChip(
                    icon = Icons.Default.Shield,
                    label = if (mayaAttack) "Maya Attack ⚠" else "Maya: Protected",
                    accent = if (mayaAttack) Color(0xFFD32F2F) else Color(0xFF2E7D32),
                    isHighlighted = true,
                    testTag = "pulse_chip_maya",
                    onClick = onNavigateToMaya
                )
            }
        }
    }
}

@Composable
private fun PulseNavChip(
    icon: ImageVector,
    label: String,
    accent: Color,
    isHighlighted: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(50),
        color = if (isHighlighted) {
            accent.copy(alpha = 0.12f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isHighlighted) accent.copy(alpha = 0.3f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isHighlighted) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isHighlighted) accent else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ShareTodayCard(
    onOpenShare: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenShare() }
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
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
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
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
            }

            Button(
                onClick = onOpenShare,
                modifier = Modifier.testTag("open_share_dialog_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Share", fontSize = 12.sp)
            }
        }
    }
}
