package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.model.SubScreenAlignment
import com.example.data.model.SubScreenKey
import com.example.ui.components.AlignableSubScreenLayout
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
    onOpenAccountSheet: (() -> Unit)? = null,
    onTriggerPriorityAction: (() -> Unit)? = null
) {
    var showLearningsHistory by remember { mutableStateOf(false) }
    var isArchiveExpanded by remember { mutableStateOf(false) }
    val historySheetState = rememberModalBottomSheetState()

    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val allSummariesWithNotes by viewModel.allSummariesWithNotes.collectAsStateWithLifecycle()
    val subScreenAlignments by viewModel.subScreenAlignments.collectAsStateWithLifecycle()
    val alignment = subScreenAlignments[SubScreenKey.NOTES] ?: SubScreenAlignment.DEFAULT

    val isToday = remember(selectedDateKey) { viewModel.isToday(selectedDateKey) }
    val displayDate = remember(selectedDateKey) { viewModel.formatDisplayDate(selectedDateKey) }
    val scrollState = rememberScrollState()

    val allPastNotes = remember(allSummariesWithNotes, selectedDateKey) {
        allSummariesWithNotes
            .filter { it.notes.isNotBlank() && it.dateKey != selectedDateKey }
            .sortedByDescending { it.dateKey }
    }
    val canLoadMore = allPastNotes.size > 1 || (allPastNotes.size == 1 && allPastNotes.first().notes.length > 100)

    LaunchedEffect(selectedDateKey) {
        if (!isToday) {
            viewModel.jumpToToday()
        }
    }

    if (!isArchiveExpanded) {
        AlignableSubScreenLayout(
            alignment = alignment,
            isTrendsExpanded = false,
            onCycleAlignment = { viewModel.cycleSubScreenAlignment(SubScreenKey.NOTES) },
            screenTestTag = "notes_learnings_screen",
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
                showDateSelector = false,
                calmBorderless = true
            )

            NotesAndLearningsCard(
                currentNotes = dailySummary?.notes ?: "",
                allSummariesWithNotes = allSummariesWithNotes,
                onSaveNotes = { notes -> viewModel.updateDailyNotes(notes, selectedDateKey) },
                onOpenHistory = { showLearningsHistory = true },
                dateKey = selectedDateKey,
                isCurrentDay = isToday
            )

            if (allPastNotes.isNotEmpty()) {
                val previewNotes = allPastNotes.take(1)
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
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("notes_edit_history_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Edit")
                            }
                        }

                        previewNotes.forEach { summary ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showLearningsHistory = true },
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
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
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (canLoadMore) {
                            TextButton(
                                onClick = { isArchiveExpanded = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .testTag("notes_load_more_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Load More")
                            }
                        }
                    }
                }
            }
        }
    } else {
        // Expanded scrollable view for Recent Notes & Realizations utilizing full screen space
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .testTag("notes_learnings_screen")
        ) {
            val useBoundedFullHeight = maxHeight >= 560.dp
            val expandedContent: @Composable (Modifier, Modifier) -> Unit = { cardModifier, listModifier ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .then(if (useBoundedFullHeight) Modifier.fillMaxHeight() else Modifier)
                        .padding(16.dp)
                        .testTag("notes_learnings_screen_content"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        showDateSelector = false,
                        calmBorderless = true
                    )

                    NotesAndLearningsCard(
                        currentNotes = dailySummary?.notes ?: "",
                        allSummariesWithNotes = allSummariesWithNotes,
                        onSaveNotes = { notes -> viewModel.updateDailyNotes(notes, selectedDateKey) },
                        onOpenHistory = { showLearningsHistory = true },
                        dateKey = selectedDateKey,
                        isCurrentDay = isToday
                    )

                    Card(
                        modifier = cardModifier.testTag("recent_notes_archive_card"),
                        shape = RoundedCornerShape(18.dp),
                        border = sectionCardBorder(),
                        colors = sectionCardColors(),
                        elevation = sectionCardElevation()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (useBoundedFullHeight) Modifier.fillMaxHeight() else Modifier)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Recent Notes & Realizations",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(
                                        onClick = { isArchiveExpanded = false },
                                        modifier = Modifier.testTag("notes_show_less_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ExpandLess,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Text("Show Less")
                                    }
                                    TextButton(
                                        onClick = { showLearningsHistory = true },
                                        modifier = Modifier.testTag("notes_edit_history_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Edit")
                                    }
                                }
                            }

                            LazyColumn(
                                modifier = listModifier.testTag("recent_notes_scrollable_list"),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(allPastNotes, key = { it.dateKey }) { summary ->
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
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (useBoundedFullHeight) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    expandedContent(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    expandedContent(
                        Modifier.fillMaxWidth(),
                        Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                    )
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
