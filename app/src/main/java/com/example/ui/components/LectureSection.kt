package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.awareness.LecturePlaylistItem
import com.example.ui.theme.sectionCardBorder
import com.example.ui.theme.sectionCardColors
import com.example.ui.theme.sectionCardElevation
import com.example.ui.util.rememberSadhanaHaptics
import com.example.util.PlaylistSource
import com.example.util.PlaylistSourceHelper

@Composable
fun LectureSection(
    lectureWatched: Boolean,
    onToggleLecture: (Boolean) -> Unit,
    playlists: List<LecturePlaylistItem> = emptyList(),
    playlistUrl: String? = null,
    playlistId: String? = null,
    playlistTitle: String? = null,
    currentVideoIndex: Int = 1,
    currentVideoId: String? = null,
    currentVideoTitle: String? = null,
    isFetchingVideoInfo: Boolean = false,
    totalVideos: Int? = null,
    onSelectPlaylist: ((String) -> Unit)? = null,
    onConfigurePlaylist: ((url: String, playlistId: String, title: String?, startIndex: Int, totalVideos: Int?, currentVideoId: String?, currentVideoTitle: String?, originalPlaylistId: String?) -> Unit)? = null,
    onRemovePlaylist: ((String) -> Unit)? = null,
    onClearPlaylist: (() -> Unit)? = null,
    onIncrementIndex: (() -> Unit)? = null,
    onDecrementIndex: (() -> Unit)? = null,
    onSetIndex: ((Int) -> Unit)? = null,
    isCurrentDay: Boolean = true,
    onOpenReorder: (() -> Unit)? = null
) {
    val haptics = rememberSadhanaHaptics()
    val hasPlaylist = playlists.isNotEmpty() || (!playlistId.isNullOrBlank() && !playlistUrl.isNullOrBlank())
    val activeSource = PlaylistSourceHelper.detectSource(playlistUrl, playlistId)
    val defaultSeriesSubtitle = if (activeSource == PlaylistSource.GOOGLE_DRIVE) {
        "Google Drive Video Series"
    } else {
        "YouTube Playlist Series"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lecture_section_card"),
        shape = RoundedCornerShape(20.dp),
        border = sectionCardBorder(),
        colors = sectionCardColors(),
        elevation = sectionCardElevation()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(Color(0xFF2E7D32).copy(alpha = 0.15f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Headphones,
                            contentDescription = null,
                            tint = Color(0xFF2E7D32),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Prabhupada Lectures",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (hasPlaylist) {
                                playlistTitle?.takeIf { it.isNotBlank() } ?: defaultSeriesSubtitle
                            } else {
                                if (isCurrentDay) "Watched today? (Resets OFF daily)" else "Logged for this date (tap switch to edit)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (lectureWatched) "Yes" else "No",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (lectureWatched) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(
                        checked = lectureWatched,
                        onCheckedChange = {
                            haptics.toggleClick()
                            onToggleLecture(it)
                        },
                        modifier = Modifier.testTag("lecture_switch_toggle"),
                        enabled = true,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF2E7D32),
                            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )

                    if (onOpenReorder != null) {
                        IconButton(
                            onClick = onOpenReorder,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("reorder_handle_lecture")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DragIndicator,
                                contentDescription = "Rearrange Sections",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Generic YouTube & Google Drive Playlist Tracker
            SectionPlaylistTracker(
                tagPrefix = "lecture",
                playlists = playlists,
                activePlaylistUrl = playlistUrl,
                activePlaylistId = playlistId,
                activePlaylistTitle = playlistTitle,
                currentVideoIndex = currentVideoIndex,
                currentVideoId = currentVideoId,
                currentVideoTitle = currentVideoTitle,
                isFetchingVideoInfo = isFetchingVideoInfo,
                totalVideos = totalVideos,
                emptyTitle = "Track Lecture Playlist",
                emptySubtitle = "Add a YouTube playlist or Google Drive link",
                dialogAddTitle = "Add Lecture Playlist",
                dialogEditTitle = "Edit Lecture Playlist",
                dialogSubtitle = "YouTube & Google Drive playlists",
                dialogDescription = "Paste a YouTube playlist URL or Google Drive folder/video link to track your lecture sequence.",
                titlePlaceholder = "e.g. Srimad Bhagavatam Lectures",
                onSelectPlaylist = onSelectPlaylist,
                onConfigurePlaylist = onConfigurePlaylist,
                onRemovePlaylist = onRemovePlaylist,
                onClearPlaylist = onClearPlaylist,
                onIncrementIndex = onIncrementIndex,
                onDecrementIndex = onDecrementIndex
            )

            AnimatedVisibility(
                visible = lectureWatched,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Column {
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = Color(0xFF2E7D32).copy(alpha = 0.1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF2E7D32),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "“By hearing the transcendental message of the Supreme Lord, one becomes purified.”",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontStyle = FontStyle.Italic,
                                    fontSize = 12.sp
                                ),
                                color = Color(0xFF1B5E20)
                            )
                        }
                    }
                }
            }
        }
    }
}
