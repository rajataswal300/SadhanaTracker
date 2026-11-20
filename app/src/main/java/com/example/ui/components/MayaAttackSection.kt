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
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WarningAmber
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
fun MayaAttackSection(
    mayaAttackOccurred: Boolean,
    onToggleMayaAttack: (Boolean) -> Unit,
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
    val activeColor = Color(0xFFD32F2F)
    val activeBg = Color(0xFFFFEBEE)

    val hasPlaylist = playlists.isNotEmpty() || (!playlistId.isNullOrBlank() && !playlistUrl.isNullOrBlank())
    val activeSource = PlaylistSourceHelper.detectSource(playlistUrl, playlistId)
    val defaultSeriesSubtitle = if (activeSource == PlaylistSource.GOOGLE_DRIVE) {
        "Shelter Google Drive Playlist"
    } else {
        "Shelter YouTube Playlist"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("maya_attack_section_card"),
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
                                if (mayaAttackOccurred) activeColor.copy(alpha = 0.15f)
                                else Color(0xFF757575).copy(alpha = 0.12f),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (mayaAttackOccurred) Icons.Default.WarningAmber else Icons.Default.Security,
                            contentDescription = null,
                            tint = if (mayaAttackOccurred) activeColor else Color(0xFF616161),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Strong Maya Attack",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (hasPlaylist) {
                                playlistTitle?.takeIf { it.isNotBlank() } ?: defaultSeriesSubtitle
                            } else {
                                if (isCurrentDay) "Resets OFF every new day" else "Logged for this date (tap switch to edit)"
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
                        text = if (mayaAttackOccurred) "Yes" else "No",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (mayaAttackOccurred) activeColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(
                        checked = mayaAttackOccurred,
                        onCheckedChange = {
                            haptics.toggleClick()
                            onToggleMayaAttack(it)
                        },
                        modifier = Modifier.testTag("maya_attack_switch_toggle"),
                        enabled = true,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = activeColor,
                            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )

                    if (onOpenReorder != null) {
                        IconButton(
                            onClick = onOpenReorder,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("reorder_handle_maya_attack")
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

            // Generic Shelter Playlists (YouTube & Google Drive)
            SectionPlaylistTracker(
                tagPrefix = "maya",
                playlists = playlists,
                activePlaylistUrl = playlistUrl,
                activePlaylistId = playlistId,
                activePlaylistTitle = playlistTitle,
                currentVideoIndex = currentVideoIndex,
                currentVideoId = currentVideoId,
                currentVideoTitle = currentVideoTitle,
                isFetchingVideoInfo = isFetchingVideoInfo,
                totalVideos = totalVideos,
                emptyTitle = "Track Shelter Playlist",
                emptySubtitle = "Add YouTube or Google Drive playlists for shelter",
                dialogAddTitle = "Add Shelter Playlist",
                dialogEditTitle = "Edit Shelter Playlist",
                dialogSubtitle = "Take shelter in kirtan & lectures",
                dialogDescription = "Save YouTube playlists or Google Drive folders to listen for spiritual strength and shelter whenever Maya attacks.",
                titlePlaceholder = "e.g. Prabhupada Kirtans & Shelter",
                roleLabelPrefix = "Shelter",
                footerHelperText = { source ->
                    val appName = if (source == PlaylistSource.GOOGLE_DRIVE) "Google Drive" else "YouTube"
                    "Tap to open directly in $appName for shelter. Use + / − above to step through videos."
                },
                onSelectPlaylist = onSelectPlaylist,
                onConfigurePlaylist = onConfigurePlaylist,
                onRemovePlaylist = onRemovePlaylist,
                onClearPlaylist = onClearPlaylist,
                onIncrementIndex = onIncrementIndex,
                onDecrementIndex = onDecrementIndex
            )

            AnimatedVisibility(
                visible = mayaAttackOccurred,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Column {
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(activeBg, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = activeColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Take Shelter in the Holy Name!",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = activeColor
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "“mām eva ye prapadyante māyām etāṁ taranti te” — Surrender unto Krishna and chant attentively. Maya cannot touch one who takes shelter of Krishna.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontStyle = FontStyle.Italic,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp
                                ),
                                color = Color(0xFFB71C1C)
                            )
                        }
                    }
                }
            }
        }
    }
}
