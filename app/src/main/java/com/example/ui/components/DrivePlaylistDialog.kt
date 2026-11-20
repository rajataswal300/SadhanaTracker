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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import kotlinx.coroutines.launch

@Composable
fun DrivePlaylistDialog(
    initialUrl: String = "",
    initialTitle: String = "",
    initialIndex: Int = 1,
    initialTotalVideos: Int? = null,
    initialVideoId: String? = null,
    initialVideoTitle: String? = null,
    addDialogTitle: String = "Add Google Drive Link",
    editDialogTitle: String = "Edit Google Drive Link",
    dialogSubtitle: String = "Sequence track videos from Google Drive",
    dialogDescription: String = "Paste your Google Drive folder or video link to track your current video number and open it directly in Google Drive.",
    titlePlaceholder: String = "e.g. Japa Inspiration & Guidance",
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
    var titleInput by remember { mutableStateOf(initialTitle) }
    var indexInput by remember { mutableStateOf(initialIndex.toString()) }
    var totalInput by remember { mutableStateOf(initialTotalVideos?.toString() ?: "") }

    var isFetchingMetadata by remember { mutableStateOf(false) }
    var fetchedDriveId by remember { mutableStateOf<String?>(null) }
    var cachedEntries by remember { mutableStateOf<List<DriveVideoEntry>>(emptyList()) }
    var lastAutoFilledTitle by remember { mutableStateOf<String?>(null) }
    var lastAutoFilledTotal by remember { mutableStateOf<String?>(null) }

    val extractedId by remember(urlInput) {
        derivedStateOf { GoogleDrivePlaylistHelper.extractDriveId(urlInput) }
    }

    val parsedIndex by remember(indexInput) {
        derivedStateOf { indexInput.trim().toIntOrNull()?.coerceAtLeast(1) ?: 1 }
    }

    val parsedTotal by remember(totalInput) {
        derivedStateOf { totalInput.trim().toIntOrNull()?.takeIf { it > 0 } }
    }

    val matchedEntryForIndex by remember(cachedEntries, parsedIndex) {
        derivedStateOf { cachedEntries.getOrNull(parsedIndex - 1) }
    }

    val displayCurrentVideoTitle = matchedEntryForIndex?.title
        ?: if (parsedIndex == initialIndex) initialVideoTitle else null

    val resolvedFileIdForSave = matchedEntryForIndex?.fileId
        ?: if (parsedIndex == initialIndex) initialVideoId else null

    val isInputValid by remember(extractedId) {
        derivedStateOf { !extractedId.isNullOrBlank() }
    }

    fun fetchMetadataForDriveLink(rawUrl: String, force: Boolean = false) {
        val id = GoogleDrivePlaylistHelper.extractDriveId(rawUrl) ?: return
        if (!force && id == fetchedDriveId) return
        isFetchingMetadata = true
        scope.launch {
            val meta = GoogleDrivePlaylistHelper.fetchDriveFolderMetadata(rawUrl)
            isFetchingMetadata = false
            fetchedDriveId = id
            cachedEntries = meta.entries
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

    LaunchedEffect(extractedId) {
        val id = extractedId
        if (id != null && id != fetchedDriveId) {
            fetchMetadataForDriveLink(urlInput)
        }
    }

    val driveBlue = Color(0xFF1A73E8)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(driveBlue.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AddToDrive,
                        contentDescription = null,
                        tint = driveBlue,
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

                // 1. Google Drive Link input
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("Google Drive Link") },
                    placeholder = { Text("https://drive.google.com/drive/folders/...") },
                    leadingIcon = {
                        Icon(Icons.Default.Link, contentDescription = null, tint = driveBlue)
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val clip = clipboardManager.getText()?.text
                                if (!clip.isNullOrBlank()) {
                                    urlInput = clip
                                }
                            }
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = "Paste from clipboard", modifier = Modifier.size(20.dp))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drive_playlist_url_input"),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = false,
                    maxLines = 3
                )

                // Drive Link Status Badge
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
                                            text = "Checking Google Drive folder...",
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
                                                append("Drive Link Ready")
                                                parsedTotal?.let { append(" • $it videos") }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF2E7D32),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        GoogleDrivePlaylistHelper.openDriveVideoOrFolder(
                                            context = context,
                                            folderUrl = urlInput.trim(),
                                            currentFileId = resolvedFileIdForSave
                                        )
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
                            text = "Please paste a valid Google Drive folder or file link (drive.google.com/...).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                // Current resolved file preview if public folder returned entries
                if (!displayCurrentVideoTitle.isNullOrBlank()) {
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
                                    text = displayCurrentVideoTitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // 2. Current video index and total count row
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
                            .testTag("drive_playlist_index_input"),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = totalInput,
                        onValueChange = { totalInput = it.filter { char -> char.isDigit() } },
                        label = { Text("Total Videos (Optional)") },
                        placeholder = { Text("e.g. 30") },
                        trailingIcon = {
                            if (isFetchingMetadata) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else if (extractedId != null) {
                                IconButton(
                                    onClick = { fetchMetadataForDriveLink(urlInput, force = true) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Refresh Drive folder info",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("drive_playlist_total_input"),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true
                    )
                }

                // 3. Drive folder note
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
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(16.dp)
                                .padding(top = 1.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Public folders auto-detect video titles. For private or shared-with-you folders, tapping Watch opens your Google Drive folder directly while tracking your video # here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }

                // 4. Playlist Name input
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("Playlist Name") },
                    placeholder = { Text(titlePlaceholder) },
                    leadingIcon = {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    trailingIcon = {
                        if (isFetchingMetadata) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else if (extractedId != null) {
                            IconButton(
                                onClick = { fetchMetadataForDriveLink(urlInput, force = true) }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh Folder Name",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drive_playlist_title_input"),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val id = extractedId ?: return@Button
                    onSave(
                        urlInput.trim(),
                        id,
                        titleInput.trim().ifBlank { null },
                        parsedIndex,
                        parsedTotal,
                        resolvedFileIdForSave,
                        displayCurrentVideoTitle?.trim()?.ifBlank { null }
                    )
                },
                enabled = isInputValid,
                modifier = Modifier.testTag("save_drive_playlist_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF2E7D32)
                )
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save Link")
            }
        },
        dismissButton = {
            Row {
                if (initialUrl.isNotBlank() && onClear != null) {
                    TextButton(
                        onClick = onClear,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("clear_drive_playlist_button")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Remove")
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("cancel_drive_playlist_button")
                ) {
                    Text("Cancel")
                }
            }
        }
    )
}
