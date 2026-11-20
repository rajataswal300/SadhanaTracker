package com.example.util

import android.content.Context

enum class PlaylistSource {
    YOUTUBE,
    GOOGLE_DRIVE
}

data class ResolvedPlaylistInput(
    val source: PlaylistSource,
    val playlistId: String,
    val normalizedUrl: String
)

data class ResolvedPlaylistVideoInfo(
    val source: PlaylistSource,
    val playlistTitle: String? = null,
    val totalVideos: Int? = null,
    val videoId: String? = null,
    val videoTitle: String? = null
)

object PlaylistSourceHelper {

    private val YOUTUBE_PLAYLIST_PREFIXES = listOf("PL", "OLAK", "RD", "UU")

    /**
     * Determines whether a playlist URL/ID belongs to YouTube or Google Drive.
     */
    fun detectSource(url: String?, playlistId: String? = null): PlaylistSource {
        val cleanUrl = url?.trim().orEmpty()
        if (cleanUrl.isNotBlank()) {
            if (GoogleDrivePlaylistHelper.isGoogleDriveUrl(cleanUrl)) {
                return PlaylistSource.GOOGLE_DRIVE
            }
            val lowerUrl = cleanUrl.lowercase()
            if (lowerUrl.contains("youtube.com") || lowerUrl.contains("youtu.be")) {
                return PlaylistSource.YOUTUBE
            }
            if (YouTubePlaylistHelper.extractPlaylistId(cleanUrl) != null) {
                return PlaylistSource.YOUTUBE
            }
            if (GoogleDrivePlaylistHelper.extractDriveId(cleanUrl) != null) {
                return PlaylistSource.GOOGLE_DRIVE
            }
        }

        val cleanId = playlistId?.trim().orEmpty()
        if (cleanId.isNotBlank()) {
            if (YOUTUBE_PLAYLIST_PREFIXES.any { cleanId.startsWith(it) }) {
                return PlaylistSource.YOUTUBE
            }
            if (GoogleDrivePlaylistHelper.extractDriveId(cleanId) != null) {
                return PlaylistSource.GOOGLE_DRIVE
            }
        }

        return PlaylistSource.YOUTUBE
    }

    /**
     * Parses any pasted playlist input (YouTube playlist URL/ID or Google Drive folder/file URL/ID)
     * into a unified ResolvedPlaylistInput, or null if unrecognized.
     */
    fun parsePlaylistInput(input: String?): ResolvedPlaylistInput? {
        val trimmed = input?.trim().orEmpty()
        if (trimmed.isBlank()) return null

        val lower = trimmed.lowercase()

        // Explicit Google Drive / Docs links
        if (GoogleDrivePlaylistHelper.isGoogleDriveUrl(trimmed)) {
            val driveId = GoogleDrivePlaylistHelper.extractDriveId(trimmed) ?: return null
            return ResolvedPlaylistInput(
                source = PlaylistSource.GOOGLE_DRIVE,
                playlistId = driveId,
                normalizedUrl = trimmed
            )
        }

        // Explicit YouTube links
        if (lower.contains("youtube.com") || lower.contains("youtu.be")) {
            val ytId = YouTubePlaylistHelper.extractPlaylistId(trimmed) ?: return null
            return ResolvedPlaylistInput(
                source = PlaylistSource.YOUTUBE,
                playlistId = ytId,
                normalizedUrl = trimmed
            )
        }

        // Raw playlist ID: check YouTube playlist prefixes first, then raw Google Drive ID
        val rawYtId = YouTubePlaylistHelper.extractPlaylistId(trimmed)
        if (rawYtId != null) {
            val normalized = if (trimmed == rawYtId) {
                YouTubePlaylistHelper.buildPlaylistOverviewUrl(rawYtId)
            } else {
                trimmed
            }
            return ResolvedPlaylistInput(
                source = PlaylistSource.YOUTUBE,
                playlistId = rawYtId,
                normalizedUrl = normalized
            )
        }

        val rawDriveId = GoogleDrivePlaylistHelper.extractDriveId(trimmed)
        if (rawDriveId != null) {
            val normalized = if (trimmed == rawDriveId) {
                "https://drive.google.com/drive/folders/$rawDriveId"
            } else {
                trimmed
            }
            return ResolvedPlaylistInput(
                source = PlaylistSource.GOOGLE_DRIVE,
                playlistId = rawDriveId,
                normalizedUrl = normalized
            )
        }

        return null
    }

    /**
     * Fetches playlist metadata & video details for a given index from whichever source owns the playlist.
     */
    suspend fun fetchVideoInfo(
        playlistUrl: String?,
        playlistId: String,
        targetIndex: Int
    ): ResolvedPlaylistVideoInfo? {
        val cleanId = playlistId.trim()
        if (cleanId.isBlank()) return null
        val safeTarget = targetIndex.coerceAtLeast(1)
        val source = detectSource(playlistUrl, cleanId)

        return when (source) {
            PlaylistSource.YOUTUBE -> {
                val entry = YouTubePlaylistHelper.fetchVideoInPlaylist(cleanId, safeTarget)
                if (entry != null) {
                    ResolvedPlaylistVideoInfo(
                        source = PlaylistSource.YOUTUBE,
                        videoId = entry.videoId,
                        videoTitle = entry.title
                    )
                } else {
                    null
                }
            }
            PlaylistSource.GOOGLE_DRIVE -> {
                val targetUrl = playlistUrl?.trim()?.takeIf { it.isNotBlank() }
                    ?: "https://drive.google.com/drive/folders/$cleanId"
                val meta = GoogleDrivePlaylistHelper.fetchDriveFolderMetadata(targetUrl)
                val entry = meta.entries.getOrNull(safeTarget - 1)
                if (meta.isSuccess && (entry != null || meta.totalVideos != null || !meta.title.isNullOrBlank())) {
                    ResolvedPlaylistVideoInfo(
                        source = PlaylistSource.GOOGLE_DRIVE,
                        playlistTitle = meta.title,
                        totalVideos = meta.totalVideos,
                        videoId = entry?.fileId,
                        videoTitle = entry?.title
                    )
                } else {
                    null
                }
            }
        }
    }

    /**
     * Opens the current video (or folder fallback) in either YouTube or Google Drive.
     */
    suspend fun openPlaylistVideo(
        context: Context,
        playlistUrl: String?,
        playlistId: String,
        videoIndex: Int,
        currentVideoId: String?
    ) {
        val source = detectSource(playlistUrl, playlistId)
        val safeIndex = videoIndex.coerceAtLeast(1)
        when (source) {
            PlaylistSource.GOOGLE_DRIVE -> {
                val targetUrl = playlistUrl?.trim()?.takeIf { it.isNotBlank() }
                    ?: "https://drive.google.com/drive/folders/$playlistId"
                if (!currentVideoId.isNullOrBlank()) {
                    GoogleDrivePlaylistHelper.openDriveVideoOrFolder(context, targetUrl, currentVideoId)
                } else {
                    val resolved = GoogleDrivePlaylistHelper.fetchVideoAtIndex(targetUrl, safeIndex)
                    GoogleDrivePlaylistHelper.openDriveVideoOrFolder(context, targetUrl, resolved?.fileId)
                }
            }
            PlaylistSource.YOUTUBE -> {
                if (!currentVideoId.isNullOrBlank()) {
                    YouTubePlaylistHelper.openVideoInYouTube(context, playlistId, safeIndex, currentVideoId)
                } else {
                    val resolved = YouTubePlaylistHelper.fetchVideoInPlaylist(playlistId, safeIndex)
                    YouTubePlaylistHelper.openVideoInYouTube(context, playlistId, safeIndex, resolved?.videoId)
                }
            }
        }
    }
}
