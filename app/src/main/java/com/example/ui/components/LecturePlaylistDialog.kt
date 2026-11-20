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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Headphones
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
import androidx.compose.material3.OutlinedButton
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
import com.example.util.YouTubePlaylistHelper
import kotlinx.coroutines.launch

@Composable
fun LecturePlaylistDialog(
    initialUrl: String = "",
    initialTitle: String = "",
    initialIndex: Int = 1,
    initialTotalVideos: Int? = null,
    initialVideoId: String? = null,
    initialVideoTitle: String? = null,
    addDialogTitle: String = "Setup Lecture Playlist",
    editDialogTitle: String = "Edit Lecture Playlist",
    dialogSubtitle: String = "Sequence track YouTube videos",
    dialogDescription: String = "Track which lecture video you are on and open the next video directly in YouTube each day.",
    titlePlaceholder: String = "e.g. Srimad Bhagavatam Lectures",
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

    var urlInput by remember { mutableStateOf(initialUrl) }
    var currentVideoLinkInput by remember { mutableStateOf("") }
    var titleInput by remember { mutableStateOf(initialTitle) }
    var indexInput by remember { mutableStateOf(initialIndex.toString()) }
    var totalInput by remember { mutableStateOf(initialTotalVideos?.toString() ?: "") }

    var isFindingPosition by remember { mutableStateOf(false) }
    var positionLookupMessage by remember { mutableStateOf<String?>(null) }
    var isPositionLookupSuccess by remember { mutableStateOf(false) }

    var currentVideoTitle by remember { mutableStateOf(initialVideoTitle ?: "") }
    var isFetchingVideoTitle by remember { mutableStateOf(false) }
    var resolvedVideoId by remember { mutableStateOf(initialVideoId) }
    var resolvedVideoIndex by remember { mutableStateOf<Int?>(if (initialVideoId != null) initialIndex else null) }

    var isFetchingMetadata by remember { mutableStateOf(false) }
    var fetchedPlaylistId by remember { mutableStateOf<String?>(null) }
    var lastAutoFilledTitle by remember { mutableStateOf<String?>(null) }
    var lastAutoFilledTotal by remember { mutableStateOf<String?>(null) }

    val extractedId by remember(urlInput) {
        derivedStateOf { YouTubePlaylistHelper.extractPlaylistId(urlInput) }
    }

    val parsedIndex by remember(indexInput) {
        derivedStateOf { indexInput.trim().toIntOrNull()?.coerceAtLeast(1) ?: 1 }
    }

    val parsedTotal by remember(totalInput) {
        derivedStateOf { totalInput.trim().toIntOrNull()?.takeIf { it > 0 } }
    }

    val isInputValid by remember(extractedId) {
        derivedStateOf { !extractedId.isNullOrBlank() }
    }

    fun fetchTitleForVideo(videoUrlOrId: String) {
        val clean = videoUrlOrId.trim()
        val videoId = YouTubePlaylistHelper.extractVideoId(clean) ?: return
        isFetchingVideoTitle = true
        scope.launch {
            val vTitle = YouTubePlaylistHelper.fetchVideoTitle(videoId)
            isFetchingVideoTitle = false
            if (!vTitle.isNullOrBlank()) {
                currentVideoTitle = vTitle
            }
        }
    }

    fun fetchMetadataForPlaylist(id: String, force: Boolean = false) {
        val cleanId = id.trim()
        if (cleanId.isBlank() || (!force && cleanId == fetchedPlaylistId)) return
        isFetchingMetadata = true
        scope.launch {
            val meta = YouTubePlaylistHelper.fetchPlaylistMetadata(cleanId)
            isFetchingMetadata = false
            fetchedPlaylistId = cleanId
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
        }
    }

    LaunchedEffect(extractedId) {
        val id = extractedId
        if (id != null && id != fetchedPlaylistId) {
            fetchMetadataForPlaylist(id)
        }
    }

    // Function to trigger automatic video position lookup
    fun resolveVideoPosition(videoUrlOrId: String) {
        val trimmed = videoUrlOrId.trim()
        if (trimmed.isBlank()) return

        // Proactively fetch video title whenever resolving
        fetchTitleForVideo(trimmed)

        // 1. If the link directly contains an index parameter (e.g. &index=24)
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

        // 2. Extract video ID
        val videoId = YouTubePlaylistHelper.extractVideoId(trimmed)
        if (videoId == null) {
            positionLookupMessage = "Could not extract video ID from link. Please check the URL."
            isPositionLookupSuccess = false
            return
        }

        // 3. Check playlist ID
        val playlistId = extractedId ?: YouTubePlaylistHelper.extractPlaylistId(trimmed)
        if (playlistId == null) {
            positionLookupMessage = "Please paste your Playlist URL above first, then search position."
            isPositionLookupSuccess = false
            return
        }

        // If playlist ID was also in the video URL and not yet in the playlist field, auto-populate
        if (urlInput.isBlank()) {
            urlInput = "https://www.youtube.com/playlist?list=$playlistId"
        }

        // 4. Run background position lookup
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
                // Only populate totalInput if it is currently blank - never disturb an already established total!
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE53935).copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Subscriptions,
                        contentDescription = null,
                        tint = Color(0xFFE53935),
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

                // 1. Playlist URL input
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { newUrl ->
                        urlInput = newUrl
                        // If user pasted a watch link containing video and list, check for index or position
                        val listId = YouTubePlaylistHelper.extractPlaylistId(newUrl)
                        val vId = YouTubePlaylistHelper.extractVideoId(newUrl)
                        val vIdx = YouTubePlaylistHelper.extractVideoIndex(newUrl)
                        if (vIdx != null) {
                            indexInput = vIdx.toString()
                            positionLookupMessage = "Auto-detected Video #$vIdx from link!"
                            isPositionLookupSuccess = true
                        } else if (listId != null && vId != null && vId != listId && currentVideoLinkInput.isBlank()) {
                            currentVideoLinkInput = newUrl
                            resolveVideoPosition(newUrl)
                        }
                    },
                    label = { Text("YouTube Playlist URL") },
                    placeholder = { Text("https://www.youtube.com/playlist?list=PL...") },
                    leadingIcon = {
                        Icon(Icons.Default.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val clip = clipboardManager.getText()?.text
                                if (!clip.isNullOrBlank()) {
                                    urlInput = clip
                                    val listId = YouTubePlaylistHelper.extractPlaylistId(clip)
                                    val vId = YouTubePlaylistHelper.extractVideoId(clip)
                                    val vIdx = YouTubePlaylistHelper.extractVideoIndex(clip)
                                    if (vIdx != null) {
                                        indexInput = vIdx.toString()
                                        positionLookupMessage = "Auto-detected Video #$vIdx from link!"
                                        isPositionLookupSuccess = true
                                    } else if (listId != null && vId != null) {
                                        currentVideoLinkInput = clip
                                        resolveVideoPosition(clip)
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = "Paste from clipboard", modifier = Modifier.size(20.dp))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lecture_playlist_url_input"),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = false,
                    maxLines = 2
                )

                // Playlist Status Badge
                if (urlInput.isNotBlank()) {
                    if (extractedId != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF2E7D32).copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color(0xFF2E7D32).copy(alpha = 0.35f)),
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
                                            color = Color(0xFF2E7D32)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Fetching playlist info...",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF2E7D32),
                                            fontWeight = FontWeight.Medium
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = Color(0xFF2E7D32),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = buildString {
                                                append("Playlist: ")
                                                parsedTotal?.let { append("$it videos • ") }
                                                append(extractedId?.take(16) ?: "")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF2E7D32),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        extractedId?.let { id ->
                                            val cachedVidId = if (resolvedVideoIndex == parsedIndex) resolvedVideoId else null
                                            if (!cachedVidId.isNullOrBlank()) {
                                                YouTubePlaylistHelper.openVideoInYouTube(context, id, parsedIndex, cachedVidId)
                                            } else {
                                                scope.launch {
                                                    val entry = YouTubePlaylistHelper.fetchVideoInPlaylist(id, parsedIndex)
                                                    if (entry != null) {
                                                        resolvedVideoId = entry.videoId
                                                        resolvedVideoIndex = parsedIndex
                                                        if (!entry.title.isNullOrBlank()) {
                                                            currentVideoTitle = entry.title
                                                        }
                                                    }
                                                    YouTubePlaylistHelper.openVideoInYouTube(
                                                        context,
                                                        id,
                                                        parsedIndex,
                                                        entry?.videoId
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Test", fontSize = 11.sp)
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Couldn't find playlist ID. Make sure link contains 'list=PL...'",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                // 2. Automated Video Position Finder Card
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
                                text = "Auto-Find Current Video Position",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Text(
                            text = "Paste the link of your current video. The app will search the playlist to find its exact number without counting:",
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
                                    fetchTitleForVideo(it)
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
                                                resolveVideoPosition(clip)
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.ContentPaste, contentDescription = "Paste", modifier = Modifier.size(18.dp))
                                    }
                                }
                            )

                            FilledTonalButton(
                                onClick = { resolveVideoPosition(currentVideoLinkInput) },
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

                        // Read-only Current Video Title field (similar to Playlist Name)
                        OutlinedTextField(
                            value = currentVideoTitle,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Current Video Title (Auto-detected)") },
                            placeholder = { Text("Video title will appear here after pasting link") },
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
                                } else if (currentVideoTitle.isNotBlank()) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = Color(0xFF2E7D32),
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

                        // Position lookup result message
                        if (positionLookupMessage != null) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isPositionLookupSuccess) Color(0xFF2E7D32).copy(alpha = 0.12f) else MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isPositionLookupSuccess) Icons.Default.Check else Icons.AutoMirrored.Filled.HelpOutline,
                                        contentDescription = null,
                                        tint = if (isPositionLookupSuccess) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = positionLookupMessage ?: "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isPositionLookupSuccess) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Current video index and total count row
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
                            .testTag("lecture_playlist_index_input"),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = totalInput,
                        onValueChange = { totalInput = it.filter { char -> char.isDigit() } },
                        label = { Text("Total Videos (Auto-filled)") },
                        placeholder = { Text("e.g. 108") },
                        trailingIcon = {
                            if (isFetchingMetadata) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else if (extractedId != null) {
                                IconButton(
                                    onClick = { extractedId?.let { fetchMetadataForPlaylist(it, force = true) } }
                                ) {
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
                            .testTag("lecture_playlist_total_input"),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true
                    )
                }

                // 4. In-App YouTube Helper Tip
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
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(16.dp)
                                .padding(top = 1.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Tip: When playing a video from a playlist in the YouTube app, tap the playlist bar right below the video player. YouTube displays your number (e.g. '24 / 150') at the top.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }

                // 5. Title input (Auto-filled from YouTube, editable)
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("Playlist Name (Auto-filled)") },
                    placeholder = { Text(titlePlaceholder) },
                    leadingIcon = {
                        Icon(Icons.Default.Headphones, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    trailingIcon = {
                        if (isFetchingMetadata) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else if (extractedId != null) {
                            IconButton(
                                onClick = { extractedId?.let { fetchMetadataForPlaylist(it, force = true) } }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh Title",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lecture_playlist_title_input"),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val id = extractedId ?: return@Button
                    val matchingVideoId = if (resolvedVideoIndex == parsedIndex) resolvedVideoId else null
                    val matchingVideoTitle = if (resolvedVideoIndex == parsedIndex) {
                        currentVideoTitle.trim().ifBlank { null }
                    } else null
                    onSave(
                        urlInput.trim(),
                        id,
                        titleInput.trim().ifBlank { null },
                        parsedIndex,
                        parsedTotal,
                        matchingVideoId,
                        matchingVideoTitle
                    )
                },
                enabled = isInputValid,
                modifier = Modifier.testTag("save_lecture_playlist_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF2E7D32)
                )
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
                        modifier = Modifier.testTag("clear_lecture_playlist_button")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Remove")
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("cancel_lecture_playlist_button")
                ) {
                    Text("Cancel")
                }
            }
        }
    )
}
