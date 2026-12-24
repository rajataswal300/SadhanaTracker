package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ActivitySession
import com.example.data.model.DailySummary
import com.example.data.model.SubScreenAlignment
import com.example.data.model.SubScreenKey
import com.example.ui.components.AlignableSubScreenLayout
import com.example.ui.components.DailyContextHeader
import com.example.ui.components.DurationFilterStrip
import com.example.ui.components.MayaAttackSection
import com.example.ui.components.MayaAttackTrendChartCard
import com.example.ui.theme.mayaAlertAccentColor
import com.example.ui.viewmodel.DailyTrackerViewModel

@Composable
fun MayaTabScreen(
    viewModel: DailyTrackerViewModel,
    selectedDateKey: String,
    activeSessions: List<ActivitySession>,
    dailySummary: DailySummary?,
    onNavigateToNotes: () -> Unit = {},
    onOpenAccountSheet: (() -> Unit)? = null,
    onTriggerPriorityAction: (() -> Unit)? = null
) {
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val mayaPlaylists by viewModel.mayaPlaylists.collectAsStateWithLifecycle()
    val mayaPlaylistUrl by viewModel.mayaPlaylistUrl.collectAsStateWithLifecycle()
    val mayaPlaylistId by viewModel.mayaPlaylistId.collectAsStateWithLifecycle()
    val mayaPlaylistTitle by viewModel.mayaPlaylistTitle.collectAsStateWithLifecycle()
    val mayaCurrentVideoIndex by viewModel.mayaCurrentVideoIndex.collectAsStateWithLifecycle()
    val mayaCurrentVideoId by viewModel.mayaCurrentVideoId.collectAsStateWithLifecycle()
    val mayaCurrentVideoTitle by viewModel.mayaCurrentVideoTitle.collectAsStateWithLifecycle()
    val isFetchingMayaVideoInfo by viewModel.isFetchingMayaVideoInfo.collectAsStateWithLifecycle()
    val mayaTotalVideos by viewModel.mayaTotalVideos.collectAsStateWithLifecycle()
    val consolidatedReport by viewModel.consolidatedReport.collectAsStateWithLifecycle()
    val subScreenAlignments by viewModel.subScreenAlignments.collectAsStateWithLifecycle()
    val alignment = subScreenAlignments[SubScreenKey.MAYA] ?: SubScreenAlignment.DEFAULT
    var isTrendsExpanded by remember { mutableStateOf(false) }

    val isToday = remember(selectedDateKey) { viewModel.isToday(selectedDateKey) }
    val displayDate = remember(selectedDateKey) { viewModel.formatDisplayDate(selectedDateKey) }
    val scrollState = rememberScrollState()
    val isAttackedToday = dailySummary?.strongMayaAttack == true

    LaunchedEffect(selectedDateKey) {
        if (!isToday) {
            viewModel.jumpToToday()
        }
    }

    AlignableSubScreenLayout(
        alignment = alignment,
        isTrendsExpanded = isTrendsExpanded,
        onCycleAlignment = { viewModel.cycleSubScreenAlignment(SubScreenKey.MAYA) },
        screenTestTag = "maya_tab_screen",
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

            MayaAttackSection(
                mayaAttackOccurred = isAttackedToday,
                onToggleMayaAttack = { attacked -> viewModel.toggleMayaAttack(attacked) },
                playlists = mayaPlaylists,
                playlistUrl = mayaPlaylistUrl,
                playlistId = mayaPlaylistId,
                playlistTitle = mayaPlaylistTitle,
                currentVideoIndex = mayaCurrentVideoIndex,
                currentVideoId = mayaCurrentVideoId,
                currentVideoTitle = mayaCurrentVideoTitle,
                isFetchingVideoInfo = isFetchingMayaVideoInfo,
                totalVideos = mayaTotalVideos,
                onSelectPlaylist = { id -> viewModel.selectMayaPlaylist(id) },
                onConfigurePlaylist = { url, id, title, idx, tot, vidId, vidTitle, origId ->
                    viewModel.configureMayaPlaylist(url, id, title, idx, tot, vidId, vidTitle, origId)
                },
                onRemovePlaylist = { id -> viewModel.removeMayaPlaylist(id) },
                onClearPlaylist = { viewModel.clearMayaPlaylist() },
                onIncrementIndex = { viewModel.incrementMayaVideoIndex() },
                onDecrementIndex = { viewModel.decrementMayaVideoIndex() },
                isCurrentDay = isToday
            )

            // Quick link into Notes & Learnings for journaling triggers or shelter realizations
            val alertAccent = mayaAlertAccentColor()
            val promptBg = if (isAttackedToday) {
                alertAccent.copy(alpha = 0.09f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            }
            val promptBorder = if (isAttackedToday) {
                alertAccent.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateToNotes() }
                    .testTag("maya_reflect_in_notes_button"),
                shape = RoundedCornerShape(14.dp),
                color = promptBg,
                border = BorderStroke(1.dp, promptBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.EditNote,
                        contentDescription = null,
                        tint = if (isAttackedToday) alertAccent else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isAttackedToday) "Note What Triggered This Attack" else "Journal Shelter Reflections",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (isAttackedToday) alertAccent else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Open Notes & Learnings for $displayDate",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Open Notes & Learnings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Maya Resistance & Clean Streaks",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Tap card to expand",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            DurationFilterStrip(
                viewModel = viewModel,
                totalDaysCount = consolidatedReport.totalDays
            )

            MayaAttackTrendChartCard(
                report = consolidatedReport,
                onExpandedChange = { isTrendsExpanded = it }
            )
    }
}
