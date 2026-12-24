package com.example.ui.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Insights
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ActivitySession
import com.example.data.model.ChecklistEntry
import com.example.data.model.SubScreenAlignment
import com.example.data.model.SubScreenKey
import com.example.ui.components.AlignableSubScreenLayout
import com.example.ui.components.ChecklistCompletionTrendCard
import com.example.ui.components.CollapsibleTrendsPanel
import com.example.ui.components.DailyContextHeader
import com.example.ui.components.DurationFilterStrip
import com.example.ui.components.DynamicToggleSection
import com.example.ui.theme.dailyTodoAccentColor
import com.example.ui.viewmodel.DailyTrackerViewModel

@Composable
fun DailyTodoTabScreen(
    viewModel: DailyTrackerViewModel,
    selectedDateKey: String,
    activeSessions: List<ActivitySession>,
    checklistEntries: List<ChecklistEntry>,
    onOpenAccountSheet: (() -> Unit)? = null,
    onTriggerPriorityAction: (() -> Unit)? = null,
    highlightedTodoItemId: Long? = null
) {
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val consolidatedReport by viewModel.consolidatedReport.collectAsStateWithLifecycle()
    val subScreenAlignments by viewModel.subScreenAlignments.collectAsStateWithLifecycle()
    val alignment = subScreenAlignments[SubScreenKey.DAILY_TODO] ?: SubScreenAlignment.DEFAULT
    var isTrendsExpanded by remember { mutableStateOf(false) }

    val isToday = remember(selectedDateKey) { viewModel.isToday(selectedDateKey) }
    val displayDate = remember(selectedDateKey) { viewModel.formatDisplayDate(selectedDateKey) }
    val scrollState = rememberScrollState()

    LaunchedEffect(selectedDateKey) {
        if (!isToday) {
            viewModel.jumpToToday()
        }
    }

    AlignableSubScreenLayout(
        alignment = alignment,
        isTrendsExpanded = isTrendsExpanded,
        onCycleAlignment = { viewModel.cycleSubScreenAlignment(SubScreenKey.DAILY_TODO) },
        screenTestTag = "daily_todo_tab_screen",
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
                showDateSelector = false
            )

            val effectiveHighlightedId = remember(highlightedTodoItemId, checklistEntries) {
                if (highlightedTodoItemId == null) {
                    null
                } else {
                    val stillPending = checklistEntries.any {
                        it.item.id == highlightedTodoItemId && !it.isCompleted
                    }
                    if (stillPending) highlightedTodoItemId
                    else viewModel.resolveTopPendingTodoItemId(checklistEntries)
                }
            }

            DynamicToggleSection(
                toggleEntries = checklistEntries,
                onToggleItem = { itemId, isCompleted ->
                    viewModel.toggleChecklistItem(itemId, isCompleted)
                },
                highlightedItemId = effectiveHighlightedId,
                onAddItem = { title -> viewModel.addChecklistItem(title) },
                onEditTitle = { itemId, newTitle ->
                    viewModel.updateChecklistItemTitle(itemId, newTitle)
                },
                onDeleteItem = { itemId -> viewModel.deleteChecklistItem(itemId) },
                isCurrentDay = isToday
            )

            CollapsibleTrendsPanel(
                title = "Momentum & Trends",
                summaryText = "Avg: ${consolidatedReport.averageChecklistPercent}% across ${consolidatedReport.totalDays}d",
                icon = Icons.Default.Insights,
                accentColor = dailyTodoAccentColor(),
                testTag = "daily_todo_trends_panel",
                initialExpanded = false,
                trend = consolidatedReport.checklistTrend,
                upIsPositive = true,
                onExpandedChange = { isTrendsExpanded = it }
            ) {
                DurationFilterStrip(
                    viewModel = viewModel,
                    totalDaysCount = consolidatedReport.totalDays
                )

                ChecklistCompletionTrendCard(
                    report = consolidatedReport,
                    embedded = true
                )
            }
    }
}
