package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.awareness.LecturePlaylistItem
import com.example.ui.util.rememberSadhanaHaptics
import com.example.util.PlaylistSource
import com.example.util.PlaylistSourceHelper
import kotlinx.coroutines.launch

@Composable
fun SectionPlaylistTracker(
    tagPrefix: String,
    playlists: List<LecturePlaylistItem>,
    activePlaylistUrl: String?,
    activePlaylistId: String?,
    activePlaylistTitle: String?,
    currentVideoIndex: Int,
    currentVideoId: String?,
    currentVideoTitle: String?,
    isFetchingVideoInfo: Boolean,
    totalVideos: Int?,
    emptyTitle: String = "Track Video Playlist",
    emptySubtitle: String = "Add a YouTube playlist or Google Drive link",
    dialogAddTitle: String = "Add Playlist",
    dialogEditTitle: String = "Edit Playlist",
    dialogSubtitle: String = "Track YouTube & Google Drive playlists",
    dialogDescription: String = "Paste a YouTube playlist URL or a Google Drive folder/video link to track your sequence and open the next video directly.",
    titlePlaceholder: String = "e.g. Lecture Series or Video Folder",
    roleLabelPrefix: String? = null,
    selectedChipAccentColor: Color? = null,
    footerHelperText: ((PlaylistSource) -> String)? = null,
    onSelectPlaylist: ((String) -> Unit)? = null,
    onConfigurePlaylist: ((url: String, playlistId: String, title: String?, startIndex: Int, totalVideos: Int?, currentVideoId: String?, currentVideoTitle: String?, originalPlaylistId: String?) -> Unit)? = null,
    onRemovePlaylist: ((String) -> Unit)? = null,
    onClearPlaylist: (() -> Unit)? = null,
    onIncrementIndex: (() -> Unit)? = null,
    onDecrementIndex: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val haptics = rememberSadhanaHaptics()
    val scope = rememberCoroutineScope()

    var showPlaylistDialog by remember { mutableStateOf(false) }
    var dialogPlaylistToEdit by remember { mutableStateOf<LecturePlaylistItem?>(null) }
    var isLaunchingVideo by remember { mutableStateOf(false) }

    val youtubeRed = Color(0xFFD32F2F)
    val driveBlue = Color(0xFF1A73E8)

    val displayPlaylists = remember(
        playlists, activePlaylistId, activePlaylistUrl, activePlaylistTitle,
        currentVideoIndex, totalVideos, currentVideoId, currentVideoTitle
    ) {
        if (playlists.isNotEmpty()) {
            playlists
        } else if (!activePlaylistId.isNullOrBlank() && !activePlaylistUrl.isNullOrBlank()) {
            listOf(
                LecturePlaylistItem(
                    playlistId = activePlaylistId,
                    url = activePlaylistUrl,
                    title = activePlaylistTitle,
                    currentVideoIndex = currentVideoIndex,
                    totalVideos = totalVideos,
                    currentVideoId = currentVideoId,
                    currentVideoTitle = currentVideoTitle
                )
            )
        } else {
            emptyList()
        }
    }

    val hasPlaylist = displayPlaylists.isNotEmpty() || (!activePlaylistId.isNullOrBlank() && !activePlaylistUrl.isNullOrBlank())
    val activeSource = PlaylistSourceHelper.detectSource(activePlaylistUrl, activePlaylistId)
    val activeSourceColor = if (activeSource == PlaylistSource.GOOGLE_DRIVE) driveBlue else youtubeRed
    val activeSourceIcon = if (activeSource == PlaylistSource.GOOGLE_DRIVE) Icons.Default.AddToDrive else Icons.Default.Subscriptions
    val activeSourceLabel = buildString {
        if (!roleLabelPrefix.isNullOrBlank()) {
            append(roleLabelPrefix)
            append(" • ")
        }
        append(if (activeSource == PlaylistSource.GOOGLE_DRIVE) "Google Drive" else "YouTube Playlist")
    }
    val defaultSeriesName = if (activeSource == PlaylistSource.GOOGLE_DRIVE) {
        "Google Drive Video Series"
    } else {
        "YouTube Playlist Series"
    }

    if (hasPlaylist) {
        // Horizontal Switcher + Generic "+ Add Playlist" Chip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            displayPlaylists.forEach { item ->
                val isSelected = item.playlistId == activePlaylistId
                val itemSource = PlaylistSourceHelper.detectSource(item.url, item.playlistId)
                val itemColor = selectedChipAccentColor
                    ?: if (itemSource == PlaylistSource.GOOGLE_DRIVE) driveBlue else youtubeRed
                val chipLabel = buildString {
                    append(item.title?.takeIf { it.isNotBlank() } ?: if (itemSource == PlaylistSource.GOOGLE_DRIVE) "Drive Folder" else "Playlist")
                    append(" • #${item.currentVideoIndex}")
                }
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        haptics.buttonClick()
                        onSelectPlaylist?.invoke(item.playlistId)
                    },
                    label = {
                        Text(
                            text = chipLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 170.dp),
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = when {
                                isSelected -> Icons.Default.Check
                                itemSource == PlaylistSource.GOOGLE_DRIVE -> Icons.Default.AddToDrive
                                else -> Icons.Default.Subscriptions
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = itemColor.copy(alpha = 0.14f),
                        selectedLabelColor = itemColor,
                        selectedLeadingIconColor = itemColor
                    ),
                    modifier = Modifier.testTag("${tagPrefix}_playlist_chip_${item.playlistId}")
                )
            }

            AssistChip(
                onClick = {
                    haptics.buttonClick()
                    dialogPlaylistToEdit = null
                    showPlaylistDialog = true
                },
                label = {
                    Text(
                        text = "Add Playlist",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add YouTube or Google Drive playlist",
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("add_${tagPrefix}_playlist_button")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Active Playlist Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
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
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(activeSourceColor.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = activeSourceIcon,
                                contentDescription = null,
                                tint = activeSourceColor,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = activeSourceLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = activePlaylistTitle?.takeIf { it.isNotBlank() } ?: defaultSeriesName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("${tagPrefix}_playlist_name_text")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    // Index Stepper & Settings Controls
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                haptics.buttonClick()
                                onDecrementIndex?.invoke()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("decrement_${tagPrefix}_index_button"),
                            enabled = currentVideoIndex > 1
                        ) {
                            Icon(
                                imageVector = Icons.Default.Remove,
                                contentDescription = "Previous Video",
                                modifier = Modifier.size(18.dp),
                                tint = if (currentVideoIndex > 1) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                            )
                        }

                        Text(
                            text = "#$currentVideoIndex",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )

                        IconButton(
                            onClick = {
                                haptics.buttonClick()
                                onIncrementIndex?.invoke()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("increment_${tagPrefix}_index_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Next Video",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        IconButton(
                            onClick = {
                                haptics.buttonClick()
                                dialogPlaylistToEdit = displayPlaylists.find { it.playlistId == activePlaylistId }
                                    ?: activePlaylistId?.let { id ->
                                        activePlaylistUrl?.let { url ->
                                            LecturePlaylistItem(
                                                playlistId = id,
                                                url = url,
                                                title = activePlaylistTitle,
                                                currentVideoIndex = currentVideoIndex,
                                                totalVideos = totalVideos,
                                                currentVideoId = currentVideoId,
                                                currentVideoTitle = currentVideoTitle
                                            )
                                        }
                                    }
                                showPlaylistDialog = true
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("edit_${tagPrefix}_playlist_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Playlist Settings",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Current Video Card
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayCircle,
                            contentDescription = null,
                            tint = activeSourceColor,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (totalVideos != null) {
                                    "Next in Sequence • Video #$currentVideoIndex of $totalVideos"
                                } else {
                                    "Next in Sequence • Video #$currentVideoIndex"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            if (isFetchingVideoInfo && currentVideoTitle.isNullOrBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(13.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (activeSource == PlaylistSource.GOOGLE_DRIVE) {
                                            "Checking Google Drive folder..."
                                        } else {
                                            "Fetching current video title..."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                Text(
                                    text = currentVideoTitle?.takeIf { it.isNotBlank() } ?: "Video #$currentVideoIndex",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("${tagPrefix}_current_video_title")
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Primary Watch Button routed to YouTube OR Google Drive
                Button(
                    onClick = {
                        haptics.buttonClick()
                        val id = activePlaylistId ?: return@Button
                        if (!isLaunchingVideo) {
                            isLaunchingVideo = true
                            scope.launch {
                                try {
                                    PlaylistSourceHelper.openPlaylistVideo(
                                        context = context,
                                        playlistUrl = activePlaylistUrl,
                                        playlistId = id,
                                        videoIndex = currentVideoIndex,
                                        currentVideoId = currentVideoId
                                    )
                                } finally {
                                    isLaunchingVideo = false
                                }
                            }
                        }
                    },
                    enabled = !isLaunchingVideo && !activePlaylistId.isNullOrBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("watch_${tagPrefix}_video_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = activeSourceColor,
                        contentColor = Color(0xFFF7F1E8)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (isLaunchingVideo) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFFF7F1E8)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Opening Video #$currentVideoIndex...",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = Color(0xFFF7F1E8)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color(0xFFF7F1E8),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Watch Video #$currentVideoIndex on ${if (activeSource == PlaylistSource.GOOGLE_DRIVE) "Google Drive" else "YouTube"}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = Color(0xFFF7F1E8)
                        )
                    }
                }

                if (footerHelperText != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = footerHelperText(activeSource),
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        // Empty Setup Prompt Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    haptics.buttonClick()
                    dialogPlaylistToEdit = null
                    showPlaylistDialog = true
                }
                .testTag("setup_${tagPrefix}_playlist_card")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.VideoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = emptyTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = emptySubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                FilledTonalButton(
                    onClick = {
                        haptics.buttonClick()
                        dialogPlaylistToEdit = null
                        showPlaylistDialog = true
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("setup_${tagPrefix}_playlist_button"),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Playlist", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showPlaylistDialog) {
        val editing = dialogPlaylistToEdit
        UnifiedPlaylistDialog(
            initialUrl = editing?.url ?: "",
            initialTitle = editing?.title ?: "",
            initialIndex = editing?.currentVideoIndex ?: 1,
            initialTotalVideos = editing?.totalVideos,
            initialVideoId = editing?.currentVideoId,
            initialVideoTitle = editing?.currentVideoTitle,
            addDialogTitle = dialogAddTitle,
            editDialogTitle = dialogEditTitle,
            dialogSubtitle = dialogSubtitle,
            dialogDescription = dialogDescription,
            titlePlaceholder = titlePlaceholder,
            urlFieldTestTag = "${tagPrefix}_playlist_url_input",
            indexFieldTestTag = "${tagPrefix}_playlist_index_input",
            totalFieldTestTag = "${tagPrefix}_playlist_total_input",
            titleFieldTestTag = "${tagPrefix}_playlist_title_input",
            saveButtonTestTag = "save_${tagPrefix}_playlist_button",
            clearButtonTestTag = "clear_${tagPrefix}_playlist_button",
            cancelButtonTestTag = "cancel_${tagPrefix}_playlist_button",
            onDismiss = { showPlaylistDialog = false },
            onSave = { url, id, title, idx, tot, vidId, vidTitle ->
                onConfigurePlaylist?.invoke(url, id, title, idx, tot, vidId, vidTitle, editing?.playlistId)
                showPlaylistDialog = false
            },
            onClear = if (editing != null) {
                {
                    if (onRemovePlaylist != null) {
                        onRemovePlaylist.invoke(editing.playlistId)
                    } else {
                        onClearPlaylist?.invoke()
                    }
                    showPlaylistDialog = false
                }
            } else null
        )
    }
}
