package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ActivitySession
import com.example.data.model.DailySummary
import com.example.ui.components.DailyContextHeader
import com.example.ui.components.LearningsHistorySheet
import com.example.ui.components.NotesAndLearningsCard
import com.example.ui.theme.sectionCardBorder
import com.example.ui.theme.sectionCardColors
import com.example.ui.theme.sectionCardElevation
import com.example.ui.viewmodel.DailyTrackerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesLearningsScreen(
    viewModel: DailyTrackerViewModel,
    selectedDateKey: String,
    activeSessions: List<ActivitySession>,
    dailySummary: DailySummary?,
    onOpenAccountSheet: (() -> Unit)? = null
) {
    var showLearningsHistory by remember { mutableStateOf(false) }
    val historySheetState = rememberModalBottomSheetState()

    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val allSummariesWithNotes by viewModel.allSummariesWithNotes.collectAsStateWithLifecycle()

    val isToday = remember(selectedDateKey) { viewModel.isToday(selectedDateKey) }
    val displayDate = remember(selectedDateKey) { viewModel.formatDisplayDate(selectedDateKey) }
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp)
            .testTag("notes_learnings_screen"),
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
                onOpenAccountSheet = onOpenAccountSheet
            )

            NotesAndLearningsCard(
                currentNotes = dailySummary?.notes ?: "",
                allSummariesWithNotes = allSummariesWithNotes,
                onSaveNotes = { notes -> viewModel.updateDailyNotes(notes, selectedDateKey) },
                onOpenHistory = { showLearningsHistory = true },
                dateKey = selectedDateKey,
                isCurrentDay = isToday
            )

            // Recent Learnings Archive Preview
            val recentNotes = remember(allSummariesWithNotes, selectedDateKey) {
                allSummariesWithNotes
                    .filter { it.notes.isNotBlank() && it.dateKey != selectedDateKey }
                    .sortedByDescending { it.dateKey }
                    .take(5)
            }
            if (recentNotes.isNotEmpty()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recent_notes_archive_card"),
                    shape = RoundedCornerShape(18.dp),
                    border = sectionCardBorder(),
                    colors = sectionCardColors(),
                    elevation = sectionCardElevation()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Recent Notes & Realizations",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(
                                onClick = { showLearningsHistory = true },
                                modifier = Modifier.testTag("notes_view_all_history_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("View All (${allSummariesWithNotes.count { it.notes.isNotBlank() }})")
                            }
                        }

                        recentNotes.forEach { summary ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showLearningsHistory = true },
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = viewModel.formatDisplayDate(summary.dateKey),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = summary.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLearningsHistory) {
        LearningsHistorySheet(
            sheetState = historySheetState,
            allSummariesWithNotes = allSummariesWithNotes,
            onSaveNotesForDate = { dateKey, notes -> viewModel.updateDailyNotes(notes, dateKey) },
            onDismiss = { showLearningsHistory = false }
        )
    }
}
