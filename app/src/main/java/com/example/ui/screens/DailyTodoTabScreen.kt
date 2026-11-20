package com.example.ui.screens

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ActivitySession
import com.example.data.model.ChecklistEntry
import com.example.ui.components.ChecklistCompletionTrendCard
import com.example.ui.components.CollapsibleTrendsPanel
import com.example.ui.components.DailyContextHeader
import com.example.ui.components.DurationFilterStrip
import com.example.ui.components.DynamicToggleSection
import com.example.ui.components.TopicKpiTile
import com.example.ui.viewmodel.DailyTrackerViewModel

@Composable
fun DailyTodoTabScreen(
    viewModel: DailyTrackerViewModel,
    selectedDateKey: String,
    activeSessions: List<ActivitySession>,
    checklistEntries: List<ChecklistEntry>,
    onOpenAccountSheet: (() -> Unit)? = null
) {
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val consolidatedReport by viewModel.consolidatedReport.collectAsStateWithLifecycle()

    val isToday = remember(selectedDateKey) { viewModel.isToday(selectedDateKey) }
    val displayDate = remember(selectedDateKey) { viewModel.formatDisplayDate(selectedDateKey) }
    val scrollState = rememberScrollState()

    val todoDoneCount = remember(checklistEntries) { checklistEntries.count { it.isCompleted } }
    val todayTodoPercent = remember(checklistEntries) {
        if (checklistEntries.isEmpty()) 0
        else (todoDoneCount * 100) / checklistEntries.size
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp)
            .testTag("daily_todo_tab_screen"),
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

            DynamicToggleSection(
                toggleEntries = checklistEntries,
                onToggleItem = { itemId, isCompleted ->
                    viewModel.toggleChecklistItem(itemId, isCompleted)
                },
                onAddItem = { title -> viewModel.addChecklistItem(title) },
                onEditTitle = { itemId, newTitle ->
                    viewModel.updateChecklistItemTitle(itemId, newTitle)
                },
                onDeleteItem = { itemId -> viewModel.deleteChecklistItem(itemId) },
                isCurrentDay = isToday
            )

            CollapsibleTrendsPanel(
                title = "Daily Todo Trends & Completion",
                summaryText = "Avg ${consolidatedReport.averageChecklistPercent}% completion • Tap to view analytics",
                icon = Icons.Default.Insights,
                accentColor = Color(0xFF00796B),
                testTag = "daily_todo_trends_panel",
                initialExpanded = false
            ) {
                DurationFilterStrip(
                    viewModel = viewModel,
                    totalDaysCount = consolidatedReport.totalDays
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TopicKpiTile(
                        value = "${consolidatedReport.averageChecklistPercent}%",
                        label = "Avg Todo Done",
                        accentColor = Color(0xFF00796B),
                        modifier = Modifier.weight(1f)
                    )
                    TopicKpiTile(
                        value = if (checklistEntries.isEmpty()) "0" else "$todoDoneCount/${checklistEntries.size}",
                        label = "Today ($todayTodoPercent%)",
                        accentColor = Color(0xFF2E7D32),
                        modifier = Modifier.weight(1f)
                    )
                    TopicKpiTile(
                        value = consolidatedReport.checklistTrend.badgeLabel,
                        label = "Trend (${consolidatedReport.totalDays}d)",
                        accentColor = Color(0xFF00897B),
                        modifier = Modifier.weight(1f)
                    )
                }

                ChecklistCompletionTrendCard(report = consolidatedReport)
            }
        }
    }
}
