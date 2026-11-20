package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.util.DriveVideoEntry
import com.example.util.GoogleDrivePlaylistHelper
import com.example.util.PlaylistSource
import com.example.util.PlaylistSourceHelper
import com.example.util.YouTubePlaylistHelper
import kotlinx.coroutines.launch

@Composable
fun UnifiedPlaylistDialog(
    initialUrl: String = "",
    initialTitle: String = "",
    initialIndex: Int = 1,
    initialTotalVideos: Int? = null,
    initialVideoId: String? = null,
    initialVideoTitle: String? = null,
    addDialogTitle: String = "Add Playlist",
    editDialogTitle: String = "Edit Playlist",
    dialogSubtitle: String = "Track YouTube & Google Drive playlists",
    dialogDescription: String = "Paste a YouTube playlist URL or a Google Drive folder/video link to track your sequence and open the next video directly.",
    titlePlaceholder: String = "e.g. Lecture Series or Video Folder",
    urlFieldTestTag: String = "playlist_url_input",
    indexFieldTestTag: String = "playlist_index_input",
    totalFieldTestTag: String = "playlist_total_input",
    titleFieldTestTag: String = "playlist_title_input",
    saveButtonTestTag: String = "save_playlist_button",
    clearButtonTestTag: String = "clear_playlist_button",
    cancelButtonTestTag: String = "cancel_playlist_button",
    onDismiss: () -> Unit,
    onSave: (
        url: String,
        playlistId: String,
        title: String?,
        startIndex: Int,
        totalVideos: Int?,
        currentVideoId: String?,
        currentVideoTitle: String?
    ) -> Unit,
    onClear: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val youtubeRed = Color(0xFFE53935)
    val driveBlue = Color(0xFF1A73E8)
    val successGreen = Color(0xFF2E7D32)

    var urlInput by remember { mutableStateOf(initialUrl) }
    var currentVideoLinkInput by remember { mutableStateOf("") }
    var titleInput by remember { mutableStateOf(initialTitle) }
    var indexInput by remember { mutableStateOf(initialIndex.toString()) }
    var totalInput by remember { mutableStateOf(initialTotalVideos?.toString() ?: "") }

    // Shared metadata & lookup states
    var isFetchingMetadata by remember { mutableStateOf(false) }
    var fetchedKey by remember { mutableStateOf<String?>(null) }
    var lastAutoFilledTitle by remember { mutableStateOf<String?>(null) }
    var lastAutoFilledTotal by remember { mutableStateOf<String?>(null) }

    // YouTube auto-find states
    var isFindingPosition by remember { mutableStateOf(false) }
    var positionLookupMessage by remember { mutableStateOf<String?>(null) }
    var isPositionLookupSuccess by remember { mutableStateOf(false) }
    var currentVideoTitle by remember { mutableStateOf(initialVideoTitle ?: "") }
    var isFetchingVideoTitle by remember { mutableStateOf(false) }
    var resolvedVideoId by remember { mutableStateOf(initialVideoId) }
    var resolvedVideoIndex by remember { mutableStateOf<Int?>(if (initialVideoId != null) initialIndex else null) }

    // Google Drive cached entries
    var cachedDriveEntries by remember { mutableStateOf<List<DriveVideoEntry>>(emptyList()) }

    val parsedInput by remember(urlInput) {
        derivedStateOf { PlaylistSourceHelper.parsePlaylistInput(urlInput) }
    }

    val detectedSource by remember(urlInput, parsedInput) {
        derivedStateOf {
            when {
                parsedInput != null -> parsedInput!!.source
                GoogleDrivePlaylistHelper.isGoogleDriveUrl(urlInput) -> PlaylistSource.GOOGLE_DRIVE
                urlInput.contains("youtube", ignoreCase = true) || urlInput.contains("youtu.be", ignoreCase = true) -> PlaylistSource.YOUTUBE
                else -> null
            }
        }
    }

    val parsedIndex by remember(indexInput) {
        derivedStateOf { indexInput.trim().toIntOrNull()?.coerceAtLeast(1) ?: 1 }
    }

    val parsedTotal by remember(totalInput) {
        derivedStateOf { totalInput.trim().toIntOrNull()?.takeIf { it > 0 } }
    }

    val isInputValid by remember(parsedInput) {
        derivedStateOf { parsedInput != null }
    }

    val matchedDriveEntry by remember(cachedDriveEntries, parsedIndex) {
        derivedStateOf { cachedDriveEntries.getOrNull(parsedIndex - 1) }
    }

    val headerColor = when (detectedSource) {
        PlaylistSource.YOUTUBE -> youtubeRed
        PlaylistSource.GOOGLE_DRIVE -> driveBlue
        null -> MaterialTheme.colorScheme.primary
    }

    val headerIcon = when (detectedSource) {
        PlaylistSource.YOUTUBE -> Icons.Default.Subscriptions
        PlaylistSource.GOOGLE_DRIVE -> Icons.Default.AddToDrive
        null -> Icons.Default.VideoLibrary
    }

    fun fetchTitleForYouTubeVideo(videoUrlOrId: String) {
        val videoId = YouTubePlaylistHelper.extractVideoId(videoUrlOrId.trim()) ?: return
        isFetchingVideoTitle = true
        scope.launch {
            val vTitle = YouTubePlaylistHelper.fetchVideoTitle(videoId)
            isFetchingVideoTitle = false
            if (!vTitle.isNullOrBlank()) currentVideoTitle = vTitle
        }
    }

    fun fetchMetadata(force: Boolean = false) {
        val parsed = parsedInput ?: return
        val key = "${parsed.source.name}:${parsed.playlistId}"
        if (!force && key == fetchedKey) return
        isFetchingMetadata = true
        scope.launch {
            if (parsed.source == PlaylistSource.YOUTUBE) {
                val meta = YouTubePlaylistHelper.fetchPlaylistMetadata(parsed.playlistId)
                isFetchingMetadata = false
                fetchedKey = key
                cachedDriveEntries = emptyList()
                if (meta.isSuccess) {
                    if (meta.title != null && (titleInput.isBlank() || titleInput == lastAutoFilledTitle)) {
                        titleInput = meta.title
                        lastAutoFilledTitle = meta.title
                    }
                    if (meta.totalVideos != null && (totalInput.isBlank() || totalInput == lastAutoFilledTotal)) {
                        totalInput = meta.totalVideos.toString()
                        lastAutoFilledTotal = meta.totalVideos.toString()
                    }
                }
            } else {
                val meta = GoogleDrivePlaylistHelper.fetchDriveFolderMetadata(urlInput.trim().ifBlank { parsed.normalizedUrl })
                isFetchingMetadata = false
                fetchedKey = key
                cachedDriveEntries = meta.entries
                if (meta.isSuccess) {
                    if (!meta.title.isNullOrBlank() && (titleInput.isBlank() || titleInput == lastAutoFilledTitle)) {
                        titleInput = meta.title
                        lastAutoFilledTitle = meta.title
                    }
                    if (meta.totalVideos != null && (totalInput.isBlank() || totalInput == lastAutoFilledTotal)) {
                        totalInput = meta.totalVideos.toString()
                        lastAutoFilledTotal = meta.totalVideos.toString()
                    }
                }
            }
        }
    }

    LaunchedEffect(parsedInput?.source, parsedInput?.playlistId) {
        val parsed = parsedInput
        if (parsed != null) {
            val key = "${parsed.source.name}:${parsed.playlistId}"
            if (key != fetchedKey) {
                fetchMetadata()
            }
        }
    }

    fun resolveYouTubeVideoPosition(videoUrlOrId: String) {
        val trimmed = videoUrlOrId.trim()
        if (trimmed.isBlank()) return
        fetchTitleForYouTubeVideo(trimmed)

        val directIndex = YouTubePlaylistHelper.extractVideoIndex(trimmed)
        val directVidId = YouTubePlaylistHelper.extractVideoId(trimmed)
        if (directIndex != null) {
            indexInput = directIndex.toString()
            if (directVidId != null) {
                resolvedVideoId = directVidId
                resolvedVideoIndex = directIndex
            }
            positionLookupMessage = "Auto-detected Video #$directIndex directly from link!"
            isPositionLookupSuccess = true
            return
        }

        val videoId = YouTubePlaylistHelper.extractVideoId(trimmed)
        if (videoId == null) {
            positionLookupMessage = "Could not extract video ID from link. Please check the URL."
            isPositionLookupSuccess = false
            return
        }

        val playlistId = parsedInput?.takeIf { it.source == PlaylistSource.YOUTUBE }?.playlistId
            ?: YouTubePlaylistHelper.extractPlaylistId(trimmed)
        if (playlistId == null) {
            positionLookupMessage = "Please paste your YouTube Playlist URL above first, then tap Find."
            isPositionLookupSuccess = false
            return
        }

        if (urlInput.isBlank()) {
            urlInput = "https://www.youtube.com/playlist?list=$playlistId"
        }

        isFindingPosition = true
        positionLookupMessage = "Looking up position in playlist..."
        isPositionLookupSuccess = false

        scope.launch {
            val result = YouTubePlaylistHelper.findVideoPositionInPlaylist(playlistId, videoId)
            isFindingPosition = false
            if (result.isSuccess && result.index != null) {
                indexInput = result.index.toString()
                resolvedVideoId = videoId
                resolvedVideoIndex = result.index
                if (currentVideoTitle.isBlank() && !result.videoTitle.isNullOrBlank()) {
                    currentVideoTitle = result.videoTitle
                }
                if (totalInput.isBlank() && result.totalVideos != null && result.totalVideos > 0) {
                    totalInput = result.totalVideos.toString()
                }
                val displayTotal = parsedTotal ?: result.totalVideos
                positionLookupMessage = "Located Video #${result.index}${if (displayTotal != null && displayTotal > 0) " of $displayTotal" else ""} in this playlist!"
                isPositionLookupSuccess = true
            } else {
                positionLookupMessage = result.errorMessage ?: "Video not found in this playlist."
                isPositionLookupSuccess = false
            }
        }
    }

    fun handleUrlChange(newUrl: String) {
        urlInput = newUrl
        val listId = YouTubePlaylistHelper.extractPlaylistId(newUrl)
        val vId = YouTubePlaylistHelper.extractVideoId(newUrl)
        val vIdx = YouTubePlaylistHelper.extractVideoIndex(newUrl)
        if (vIdx != null) {
            indexInput = vIdx.toString()
            if (vId != null) {
                resolvedVideoId = vId
                resolvedVideoIndex = vIdx
            }
            positionLookupMessage = "Auto-detected Video #$vIdx from link!"
            isPositionLookupSuccess = true
        } else if (listId != null && vId != null && vId != listId && currentVideoLinkInput.isBlank()) {
            currentVideoLinkInput = newUrl
            resolveYouTubeVideoPosition(newUrl)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(headerColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = headerIcon,
                        contentDescription = null,
                        tint = headerColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = if (initialUrl.isNotBlank()) editDialogTitle else addDialogTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = dialogSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = dialogDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Supported Sources Visual Indicator Pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SourceSupportBadge(
                        label = "YouTube Playlist",
                        icon = Icons.Default.Subscriptions,
                        accentColor = youtubeRed,
                        isHighlighted = detectedSource == null || detectedSource == PlaylistSource.YOUTUBE,
                        isSelected = detectedSource == PlaylistSource.YOUTUBE,
                        modifier = Modifier.weight(1f)
                    )
                    SourceSupportBadge(
                        label = "Google Drive",
                        icon = Icons.Default.AddToDrive,
                        accentColor = driveBlue,
                        isHighlighted = detectedSource == null || detectedSource == PlaylistSource.GOOGLE_DRIVE,
                        isSelected = detectedSource == PlaylistSource.GOOGLE_DRIVE,
                        modifier = Modifier.weight(1f)
                    )
                }

                // 1. Generic Playlist URL Input
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { handleUrlChange(it) },
                    label = { Text("YouTube or Google Drive URL") },
                    placeholder = { Text("youtube.com/playlist?list=... or drive.google.com/...") },
                    leadingIcon = {
                        Icon(Icons.Default.Link, contentDescription = null, tint = headerColor)
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val clip = clipboardManager.getText()?.text
                                if (!clip.isNullOrBlank()) {
                                    handleUrlChange(clip)
                                }
                            }
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = "Paste from clipboard", modifier = Modifier.size(20.dp))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(urlFieldTestTag),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = false,
                    maxLines = 3
                )

                // Link Status Badge + Test Button
                if (urlInput.isNotBlank()) {
                    val resolved = parsedInput
                    if (resolved != null) {
                        val isDrive = resolved.source == PlaylistSource.GOOGLE_DRIVE
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = successGreen.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, successGreen.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isFetchingMetadata) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                            color = successGreen
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isDrive) "Checking Google Drive folder..." else "Fetching playlist info...",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = successGreen,
                                            fontWeight = FontWeight.Medium
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = successGreen,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = buildString {
                                                append(if (isDrive) "Google Drive Ready" else "YouTube Playlist Ready")
                                                parsedTotal?.let { append(" • $it videos") }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = successGreen,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        val testVideoId = if (isDrive) {
                                            matchedDriveEntry?.fileId ?: if (parsedIndex == initialIndex) initialVideoId else null
                                        } else {
                                            if (resolvedVideoIndex == parsedIndex) resolvedVideoId else null
                                        }
                                        scope.launch {
                                            PlaylistSourceHelper.openPlaylistVideo(
                                                context = context,
                                                playlistUrl = urlInput.trim().ifBlank { resolved.normalizedUrl },
                                                playlistId = resolved.playlistId,
                                                videoIndex = parsedIndex,
                                                currentVideoId = testVideoId
                                            )
                                        }
                                    },
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Test", fontSize = 11.sp)
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Couldn't recognize link. Paste a YouTube playlist URL ('list=...') or Google Drive link ('drive.google.com/...').",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                // 2. Source-Specific Helpers
                if (detectedSource == PlaylistSource.GOOGLE_DRIVE) {
                    val displayDriveVideoTitle = matchedDriveEntry?.title
                        ?: if (parsedIndex == initialIndex) initialVideoTitle else null
                    if (!displayDriveVideoTitle.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = driveBlue.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, driveBlue.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayCircle,
                                    contentDescription = null,
                                    tint = driveBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Video #$parsedIndex Detected",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = driveBlue,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = displayDriveVideoTitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // YouTube Auto-Find Current Video Position Card
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.VideoLibrary,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Auto-Find YouTube Video Position",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Text(
                                text = "For YouTube playlists, paste your current video link to find its exact # without counting:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = currentVideoLinkInput,
                                    onValueChange = {
                                        currentVideoLinkInput = it
                                        fetchTitleForYouTubeVideo(it)
                                    },
                                    placeholder = { Text("https://youtu.be/... (current video)", fontSize = 12.sp) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("current_video_link_input"),
                                    shape = RoundedCornerShape(8.dp),
                                    singleLine = true,
                                    trailingIcon = {
                                        IconButton(
                                            onClick = {
                                                val clip = clipboardManager.getText()?.text
                                                if (!clip.isNullOrBlank()) {
                                                    currentVideoLinkInput = clip
                                                    resolveYouTubeVideoPosition(clip)
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Default.ContentPaste, contentDescription = "Paste", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                )

                                FilledTonalButton(
                                    onClick = { resolveYouTubeVideoPosition(currentVideoLinkInput) },
                                    enabled = currentVideoLinkInput.isNotBlank() && !isFindingPosition,
                                    modifier = Modifier.testTag("find_video_position_button"),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    if (isFindingPosition) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Find", fontSize = 12.sp)
                                    }
                                }
                            }

                            if (currentVideoTitle.isNotBlank() || isFetchingVideoTitle) {
                                OutlinedTextField(
                                    value = currentVideoTitle,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Current Video Title (Auto-detected)") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.PlayCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    trailingIcon = {
                                        if (isFetchingVideoTitle) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = successGreen,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("current_video_title_read_only"),
                                    shape = RoundedCornerShape(8.dp),
                                    singleLine = false,
                                    maxLines = 2
                                )
                            }

                            if (positionLookupMessage != null) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isPositionLookupSuccess) successGreen.copy(alpha = 0.12f) else MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isPositionLookupSuccess) Icons.Default.Check else Icons.AutoMirrored.Filled.HelpOutline,
                                            contentDescription = null,
                                            tint = if (isPositionLookupSuccess) successGreen else MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = positionLookupMessage ?: "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isPositionLookupSuccess) successGreen else MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Current video # and Total videos row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = indexInput,
                        onValueChange = { indexInput = it.filter { char -> char.isDigit() } },
                        label = { Text("Current Video #") },
                        placeholder = { Text("1") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag(indexFieldTestTag),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = totalInput,
                        onValueChange = { totalInput = it.filter { char -> char.isDigit() } },
                        label = { Text("Total Videos") },
                        placeholder = { Text("Auto-filled") },
                        trailingIcon = {
                            if (isFetchingMetadata) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else if (parsedInput != null) {
                                IconButton(onClick = { fetchMetadata(force = true) }) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Refresh Total Videos",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag(totalFieldTestTag),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true
                    )
                }

                // 4. Contextual helper tip
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = if (detectedSource == PlaylistSource.GOOGLE_DRIVE) Icons.Default.Info else Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(16.dp)
                                .padding(top = 1.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (detectedSource == PlaylistSource.GOOGLE_DRIVE) {
                                "Public Google Drive folders auto-detect video titles. For private or shared folders, Watch opens the folder directly while tracking your video # here."
                            } else {
                                "Works with both YouTube playlists and Google Drive folder/file links. In YouTube, tap the playlist bar under the player to check your video #."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }

                // 5. Playlist Name input
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("Playlist Name (Auto-filled)") },
                    placeholder = { Text(titlePlaceholder) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (detectedSource == PlaylistSource.GOOGLE_DRIVE) Icons.Default.FolderOpen else Icons.Default.VideoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (isFetchingMetadata) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else if (parsedInput != null) {
                            IconButton(onClick = { fetchMetadata(force = true) }) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh Playlist Name",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(titleFieldTestTag),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val resolved = parsedInput ?: return@Button
                    val urlToSave = urlInput.trim().let { raw ->
                        if (raw.contains("http", ignoreCase = true) || raw.contains("/")) raw else resolved.normalizedUrl
                    }
                    val finalVideoId: String?
                    val finalVideoTitle: String?
                    if (resolved.source == PlaylistSource.GOOGLE_DRIVE) {
                        finalVideoId = matchedDriveEntry?.fileId ?: if (parsedIndex == initialIndex) initialVideoId else null
                        finalVideoTitle = (matchedDriveEntry?.title ?: if (parsedIndex == initialIndex) initialVideoTitle else null)
                            ?.trim()?.ifBlank { null }
                    } else {
                        finalVideoId = if (resolvedVideoIndex == parsedIndex) resolvedVideoId else null
                        finalVideoTitle = if (resolvedVideoIndex == parsedIndex) {
                            currentVideoTitle.trim().ifBlank { null }
                        } else null
                    }
                    onSave(
                        urlToSave,
                        resolved.playlistId,
                        titleInput.trim().ifBlank { null },
                        parsedIndex,
                        parsedTotal,
                        finalVideoId,
                        finalVideoTitle
                    )
                },
                enabled = isInputValid,
                modifier = Modifier.testTag(saveButtonTestTag),
                colors = ButtonDefaults.buttonColors(containerColor = successGreen)
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save Playlist")
            }
        },
        dismissButton = {
            Row {
                if (initialUrl.isNotBlank() && onClear != null) {
                    TextButton(
                        onClick = onClear,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag(clearButtonTestTag)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Remove")
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag(cancelButtonTestTag)
                ) {
                    Text("Cancel")
                }
            }
        }
    )
}

@Composable
private fun SourceSupportBadge(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    isHighlighted: Boolean,
    isSelected: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) {
            accentColor.copy(alpha = 0.14f)
        } else if (isHighlighted) {
            accentColor.copy(alpha = 0.06f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        },
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) {
                accentColor.copy(alpha = 0.7f)
            } else if (isHighlighted) {
                accentColor.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            }
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isHighlighted) accentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) accentColor else if (isHighlighted) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            )
        }
    }
}
