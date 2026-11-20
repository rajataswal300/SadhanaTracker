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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.awareness.LecturePlaylistItem
import com.example.ui.theme.sectionCardBorder
import com.example.ui.theme.sectionCardColors
import com.example.ui.theme.sectionCardElevation
import com.example.ui.util.rememberSadhanaHaptics
import com.example.util.PlaylistSource
import com.example.util.PlaylistSourceHelper

@Composable
fun Chanted16RoundsSection(
    chanted16Rounds: Boolean,
    onToggleChanted: (Boolean) -> Unit,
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
    isCurrentDay: Boolean = true,
    onOpenReorder: (() -> Unit)? = null
) {
    val haptics = rememberSadhanaHaptics()
    val japaSaffron = Color(0xFFEF6C00)
    val doneGreen = Color(0xFF2E7D32)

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
            .testTag("chanted_16_rounds_section_card"),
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
                            .background(
                                color = (if (chanted16Rounds) doneGreen else japaSaffron).copy(alpha = 0.15f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_japamala),
                            contentDescription = "Japamala beads",
                            tint = if (chanted16Rounds) doneGreen else japaSaffron,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Chanting completed at morning",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (hasPlaylist) {
                                playlistTitle?.takeIf { it.isNotBlank() } ?: defaultSeriesSubtitle
                            } else {
                                if (isCurrentDay) "Completed today? (Resets OFF daily)" else "Logged for this date (tap switch to edit)"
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
                        text = if (chanted16Rounds) "Yes" else "No",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (chanted16Rounds) doneGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(
                        checked = chanted16Rounds,
                        onCheckedChange = {
                            haptics.toggleClick()
                            onToggleChanted(it)
                        },
                        modifier = Modifier.testTag("chanted_switch_toggle"),
                        enabled = true,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = doneGreen,
                            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )

                    if (onOpenReorder != null) {
                        IconButton(
                            onClick = onOpenReorder,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("reorder_handle_chanted")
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

            // Generic Google Drive & YouTube Playlist Tracker
            SectionPlaylistTracker(
                tagPrefix = "chanted",
                playlists = playlists,
                activePlaylistUrl = playlistUrl,
                activePlaylistId = playlistId,
                activePlaylistTitle = playlistTitle,
                currentVideoIndex = currentVideoIndex,
                currentVideoId = currentVideoId,
                currentVideoTitle = currentVideoTitle,
                isFetchingVideoInfo = isFetchingVideoInfo,
                totalVideos = totalVideos,
                emptyTitle = "Track Japa Video Playlist",
                emptySubtitle = "Add a Google Drive link or YouTube playlist",
                dialogAddTitle = "Add Chanting Playlist",
                dialogEditTitle = "Edit Chanting Playlist",
                dialogSubtitle = "Google Drive & YouTube playlists",
                dialogDescription = "Paste a Google Drive folder/video link or YouTube playlist URL to track your daily japa inspiration series.",
                titlePlaceholder = "e.g. Japa Inspiration & Guidance",
                onSelectPlaylist = onSelectPlaylist,
                onConfigurePlaylist = onConfigurePlaylist,
                onRemovePlaylist = onRemovePlaylist,
                onClearPlaylist = onClearPlaylist,
                onIncrementIndex = onIncrementIndex,
                onDecrementIndex = onDecrementIndex
            )

            AnimatedVisibility(
                visible = chanted16Rounds,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Column {
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = doneGreen.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = doneGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "“Chant Hare Krishna and your life will be sublime.” — Srila Prabhupada",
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
