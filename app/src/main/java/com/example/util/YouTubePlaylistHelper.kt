package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

data class PositionLookupResult(
    val index: Int? = null,
    val totalVideos: Int? = null,
    val videoTitle: String? = null,
    val isSuccess: Boolean = false,
    val errorMessage: String? = null
)

data class PlaylistMetadata(
    val title: String? = null,
    val totalVideos: Int? = null,
    val isSuccess: Boolean = false,
    val errorMessage: String? = null
)

data class PlaylistVideoEntry(
    val index: Int,
    val videoId: String,
    val title: String? = null
)

data class ParsedPlaylistPage(
    val entries: List<PlaylistVideoEntry>,
    val continuationToken: String? = null,
    val apiKey: String? = null
)

object YouTubePlaylistHelper {

    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /**
     * Extracts the YouTube playlist ID from various URL formats or raw ID input.
     * Supports:
     * - https://www.youtube.com/playlist?list=PLxxx
     * - https://youtube.com/playlist?list=PLxxx
     * - https://www.youtube.com/watch?v=VIDEO&list=PLxxx
     * - https://youtu.be/VIDEO?list=PLxxx
     * - Raw playlist ID (e.g. PLz8hK_oVb0_4...)
     */
    fun extractPlaylistId(url: String?): String? {
        if (url == null) return null
        val trimmed = url.trim()
        if (trimmed.isBlank()) return null

        // If user directly entered a playlist ID without slashes
        if ((trimmed.startsWith("PL") || trimmed.startsWith("OLAK") || trimmed.startsWith("RD") || trimmed.startsWith("UU"))
            && !trimmed.contains("/") && !trimmed.contains("?")
        ) {
            return trimmed
        }

        try {
            val uri = Uri.parse(trimmed)
            val listParam = uri.getQueryParameter("list")
            if (!listParam.isNullOrBlank()) {
                return listParam
            }
        } catch (_: Exception) {
        }

        // Fallback regex match for list=...
        val regex = Regex("[?&]list=([a-zA-Z0-9_-]+)")
        val match = regex.find(trimmed)
        if (match != null) {
            return match.groupValues[1]
        }

        return null
    }

    /**
     * Extracts the 11-character video ID from a YouTube video URL.
     */
    fun extractVideoId(url: String?): String? {
        if (url == null) return null
        val trimmed = url.trim()
        if (trimmed.isBlank()) return null

        // Check if raw 11-character alphanumeric video ID
        if (trimmed.length == 11 && !trimmed.contains("/") && !trimmed.contains("?") && !trimmed.contains("=")) {
            return trimmed
        }

        try {
            val uri = Uri.parse(trimmed)
            val host = uri.host?.lowercase() ?: ""
            if (host.contains("youtu.be")) {
                val path = uri.path?.removePrefix("/")
                if (!path.isNullOrBlank()) {
                    val id = path.split("/")[0].split("?")[0]
                    if (id.length == 11) return id
                }
            }

            val vParam = uri.getQueryParameter("v")
            if (!vParam.isNullOrBlank() && vParam.length == 11) {
                return vParam
            }

            if (uri.path?.contains("/shorts/") == true || uri.path?.contains("/embed/") == true) {
                val parts = uri.path?.split("/") ?: emptyList()
                val idx = parts.indexOfFirst { it == "shorts" || it == "embed" }
                if (idx != -1 && idx + 1 < parts.size) {
                    val id = parts[idx + 1]
                    if (id.length == 11) return id
                }
            }
        } catch (_: Exception) {
        }

        val regex = Regex("(?:v=|youtu\\.be/|shorts/|embed/)([a-zA-Z0-9_-]{11})")
        val match = regex.find(trimmed)
        if (match != null) {
            return match.groupValues[1]
        }

        return null
    }

    /**
     * Extracts the 'index' query parameter from a video or playlist URL if present.
     */
    fun extractVideoIndex(url: String?): Int? {
        if (url == null) return null
        val trimmed = url.trim()
        if (trimmed.isBlank()) return null

        try {
            val uri = Uri.parse(trimmed)
            val indexParam = uri.getQueryParameter("index")
            val parsed = indexParam?.toIntOrNull()
            if (parsed != null && parsed >= 1) {
                return parsed
            }
        } catch (_: Exception) {
        }

        val regex = Regex("[?&]index=([0-9]+)")
        val match = regex.find(trimmed)
        if (match != null) {
            val num = match.groupValues[1].toIntOrNull()
            if (num != null && num >= 1) return num
        }

        return null
    }

    /**
     * Extracts the balanced JSON string assigned to ytInitialData in YouTube playlist HTML.
     */
    fun extractYtInitialDataJson(html: String): String? {
        val markers = listOf(
            "var ytInitialData = ",
            "window[\"ytInitialData\"] = ",
            "ytInitialData = "
        )
        var startIdx = -1
        for (marker in markers) {
            val idx = html.indexOf(marker)
            if (idx != -1) {
                val braceIdx = html.indexOf('{', idx + marker.length)
                if (braceIdx != -1) {
                    startIdx = braceIdx
                    break
                }
            }
        }
        if (startIdx == -1) return null

        var depth = 0
        var inString = false
        var escaped = false
        for (i in startIdx until html.length) {
            val c = html[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\' && inString) {
                escaped = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (c == '{') {
                    depth++
                } else if (c == '}') {
                    depth--
                    if (depth == 0) {
                        return html.substring(startIdx, i + 1)
                    }
                }
            }
        }
        return null
    }

    private fun extractInnertubeApiKey(html: String): String? {
        val match = Regex(""""INNERTUBE_API_KEY":\s*"([^"]+)"""").find(html)
        return match?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    private fun extractYouTubeText(obj: JSONObject?): String? {
        if (obj == null) return null
        val simple = obj.optString("simpleText").trim()
        if (simple.isNotBlank()) return unescapeHtml(simple)

        val runs = obj.optJSONArray("runs") ?: return null
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            val runObj = runs.optJSONObject(i) ?: continue
            sb.append(runObj.optString("text"))
        }
        val combined = sb.toString().trim()
        return if (combined.isNotBlank()) unescapeHtml(combined) else null
    }

    private fun collectRenderersAndToken(
        node: Any?,
        entries: MutableList<PlaylistVideoEntry>,
        seenIds: MutableSet<String>,
        startOffset: Int = 0
    ): String? {
        var continuationToken: String? = null
        when (node) {
            is JSONObject -> {
                if (node.has("playlistVideoRenderer")) {
                    val renderer = node.optJSONObject("playlistVideoRenderer")
                    if (renderer != null) {
                        val videoId = renderer.optString("videoId").trim()
                        if (videoId.length == 11 && seenIds.add(videoId)) {
                            val title = extractYouTubeText(renderer.optJSONObject("title"))
                            val explicitIdx = renderer.optJSONObject("index")
                                ?.optString("simpleText")
                                ?.replace(",", "")
                                ?.trim()
                                ?.toIntOrNull()
                            val computedIndex = explicitIdx?.takeIf { it >= 1 }
                                ?: (startOffset + entries.size + 1)
                            entries.add(
                                PlaylistVideoEntry(
                                    index = computedIndex,
                                    videoId = videoId,
                                    title = title
                                )
                            )
                        }
                    }
                }
                if (node.has("continuationCommand")) {
                    val cmd = node.optJSONObject("continuationCommand")
                    val token = cmd?.optString("token")?.trim()
                    if (!token.isNullOrBlank()) {
                        continuationToken = token
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key == "playlistVideoRenderer" || key == "continuationCommand") continue
                    val childToken = collectRenderersAndToken(
                        node.opt(key),
                        entries,
                        seenIds,
                        startOffset
                    )
                    if (childToken != null) {
                        continuationToken = childToken
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val childToken = collectRenderersAndToken(
                        node.opt(i),
                        entries,
                        seenIds,
                        startOffset
                    )
                    if (childToken != null) {
                        continuationToken = childToken
                    }
                }
            }
        }
        return continuationToken
    }

    /**
     * Parses structured playlist video entries (1-based index, videoId, title) and continuation token
     * from a YouTube playlist HTML page.
     */
    fun parsePlaylistPageFromHtml(html: String): ParsedPlaylistPage {
        val apiKey = extractInnertubeApiKey(html)
        val entries = mutableListOf<PlaylistVideoEntry>()
        val seenIds = mutableSetOf<String>()
        var continuationToken: String? = null

        val ytJsonStr = extractYtInitialDataJson(html)
        if (ytJsonStr != null) {
            try {
                val root = JSONObject(ytJsonStr)
                continuationToken = collectRenderersAndToken(root, entries, seenIds)
            } catch (e: Exception) {
                Log.w("YouTubeHelper", "Failed parsing ytInitialData JSON", e)
            }
        }

        // Fallback if ytInitialData wasn't present (e.g. simplified HTML or unit test fixtures)
        if (entries.isEmpty()) {
            val fallbackIds = parseFallbackVideoIdsFromHtml(html)
            fallbackIds.forEachIndexed { idx, id ->
                entries.add(PlaylistVideoEntry(index = idx + 1, videoId = id, title = null))
            }
        }

        return ParsedPlaylistPage(
            entries = entries,
            continuationToken = continuationToken,
            apiKey = apiKey
        )
    }

    /**
     * Parses playlist entries and next continuation token from a YouTube browse continuation JSON response.
     */
    fun parsePlaylistContinuationJson(
        jsonStr: String,
        seenIds: MutableSet<String> = mutableSetOf(),
        startOffset: Int = 0
    ): ParsedPlaylistPage {
        val entries = mutableListOf<PlaylistVideoEntry>()
        var nextToken: String? = null
        try {
            val root = JSONObject(jsonStr)
            nextToken = collectRenderersAndToken(root, entries, seenIds, startOffset)
        } catch (e: Exception) {
            Log.w("YouTubeHelper", "Failed parsing continuation JSON", e)
        }
        return ParsedPlaylistPage(entries = entries, continuationToken = nextToken)
    }

    private fun parseFallbackVideoIdsFromHtml(html: String): List<String> {
        val orderedList = mutableListOf<String>()
        val seen = mutableSetOf<String>()

        // Prefer playlistVideoRenderer videoIds if present in snippet
        val rendererPattern = Pattern.compile(""""playlistVideoRenderer"\s*:\s*\{[^}]*?"videoId"\s*:\s*"([a-zA-Z0-9_-]{11})"""")
        val rendererMatcher = rendererPattern.matcher(html)
        while (rendererMatcher.find()) {
            val id = rendererMatcher.group(1)
            if (id != null && id.length == 11 && seen.add(id)) {
                orderedList.add(id)
            }
        }

        if (orderedList.isEmpty()) {
            val pattern = Pattern.compile(""""videoId":"([a-zA-Z0-9_-]{11})"""")
            val matcher = pattern.matcher(html)
            while (matcher.find()) {
                val id = matcher.group(1)
                if (id != null && id.length == 11 && seen.add(id)) {
                    orderedList.add(id)
                }
            }
        }

        if (orderedList.isEmpty()) {
            val hrefPattern = Pattern.compile("""/watch\?v=([a-zA-Z0-9_-]{11})""")
            val hrefMatcher = hrefPattern.matcher(html)
            while (hrefMatcher.find()) {
                val id = hrefMatcher.group(1)
                if (id != null && id.length == 11 && seen.add(id)) {
                    orderedList.add(id)
                }
            }
        }

        return orderedList
    }

    /**
     * Parses the ordered list of video IDs from YouTube playlist HTML.
     */
    fun parseVideoIdsFromPlaylistHtml(html: String): List<String> {
        val parsed = parsePlaylistPageFromHtml(html)
        return parsed.entries.map { it.videoId }
    }

    private fun fetchContinuationPage(
        apiKey: String?,
        token: String,
        seenIds: MutableSet<String>,
        currentCount: Int
    ): ParsedPlaylistPage? {
        val browseUrl = if (!apiKey.isNullOrBlank()) {
            "https://www.youtube.com/youtubei/v1/browse?key=$apiKey"
        } else {
            "https://www.youtube.com/youtubei/v1/browse"
        }
        val payload = JSONObject().apply {
            put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "WEB")
                        .put("clientVersion", "2.20240101.00.00")
                )
            )
            put("continuation", token)
        }.toString()

        return try {
            val request = Request.Builder()
                .url(browseUrl)
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                parsePlaylistContinuationJson(body, seenIds, currentCount)
            }
        } catch (e: Exception) {
            Log.w("YouTubeHelper", "Error fetching playlist continuation", e)
            null
        }
    }

    /**
     * Given a playlist ID, fetches the public YouTube playlist page and parses video IDs in order.
     */
    suspend fun fetchPlaylistVideoIds(playlistId: String): List<String> = withContext(Dispatchers.IO) {
        val cleanPlaylistId = playlistId.trim()
        val url = "https://www.youtube.com/playlist?list=$cleanPlaylistId"

        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w("YouTubeHelper", "Failed to fetch playlist: HTTP ${response.code}")
                    return@withContext emptyList()
                }

                val html = response.body?.string() ?: return@withContext emptyList()
                return@withContext parseVideoIdsFromPlaylistHtml(html)
            }
        } catch (e: Exception) {
            Log.w("YouTubeHelper", "Exception fetching playlist page", e)
            return@withContext emptyList()
        }
    }

    /**
     * Fetches the exact video entry (videoId and title) at a 1-based playlist index.
     * Supports playlists over 100 videos via continuation requests.
     */
    suspend fun fetchVideoInPlaylist(playlistId: String, targetIndex: Int): PlaylistVideoEntry? = withContext(Dispatchers.IO) {
        val cleanPlaylist = playlistId.trim()
        val safeTarget = targetIndex.coerceAtLeast(1)
        if (cleanPlaylist.isBlank()) return@withContext null

        val url = "https://www.youtube.com/playlist?list=$cleanPlaylist"
        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val html = response.body?.string() ?: return@withContext null

                val firstPage = parsePlaylistPageFromHtml(html)
                val allEntries = firstPage.entries.toMutableList()
                val seenIds = allEntries.mapTo(mutableSetOf()) { it.videoId }

                var match = allEntries.find { it.index == safeTarget }
                    ?: allEntries.getOrNull(safeTarget - 1)

                var token = firstPage.continuationToken
                var pagesFetched = 0
                while (match == null && token != null && pagesFetched < 15) {
                    pagesFetched++
                    val nextPage = fetchContinuationPage(firstPage.apiKey, token, seenIds, allEntries.size)
                        ?: break
                    if (nextPage.entries.isEmpty()) break
                    allEntries.addAll(nextPage.entries)
                    match = allEntries.find { it.index == safeTarget }
                        ?: allEntries.getOrNull(safeTarget - 1)
                    token = nextPage.continuationToken
                }

                if (match != null) {
                    val resolvedTitle = if (!match.title.isNullOrBlank()) {
                        match.title
                    } else {
                        fetchVideoTitle(match.videoId)
                    }
                    return@withContext match.copy(title = resolvedTitle)
                }
            }
        } catch (e: Exception) {
            Log.w("YouTubeHelper", "Error fetching video #$safeTarget in playlist $cleanPlaylist", e)
        }
        return@withContext null
    }

    /**
     * Looks up the 1-based position of a video within a YouTube playlist.
     * Supports playlists over 100 videos via continuation pages.
     */
    suspend fun findVideoPositionInPlaylist(playlistId: String, videoId: String): PositionLookupResult = withContext(Dispatchers.IO) {
        val cleanPlaylist = playlistId.trim()
        val cleanVideo = videoId.trim()

        if (cleanPlaylist.isBlank()) {
            return@withContext PositionLookupResult(errorMessage = "Playlist ID is required")
        }
        if (cleanVideo.isBlank()) {
            return@withContext PositionLookupResult(errorMessage = "Video ID is required")
        }

        val url = "https://www.youtube.com/playlist?list=$cleanPlaylist"
        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext PositionLookupResult(
                        errorMessage = "Could not retrieve playlist (HTTP ${response.code})"
                    )
                }

                val html = response.body?.string() ?: return@withContext PositionLookupResult(
                    errorMessage = "Empty playlist response"
                )

                val trueTotal = parseTotalVideosFromHtml(html)
                val firstPage = parsePlaylistPageFromHtml(html)
                val allEntries = firstPage.entries.toMutableList()
                val seenIds = allEntries.mapTo(mutableSetOf()) { it.videoId }

                if (allEntries.isEmpty()) {
                    return@withContext PositionLookupResult(
                        totalVideos = trueTotal,
                        errorMessage = "Could not parse videos from playlist. Check playlist URL."
                    )
                }

                var matchedPos = allEntries.indexOfFirst { it.videoId == cleanVideo }
                var token = firstPage.continuationToken
                var pagesFetched = 0
                while (matchedPos == -1 && token != null && pagesFetched < 15) {
                    pagesFetched++
                    val nextPage = fetchContinuationPage(firstPage.apiKey, token, seenIds, allEntries.size)
                        ?: break
                    if (nextPage.entries.isEmpty()) break
                    allEntries.addAll(nextPage.entries)
                    matchedPos = allEntries.indexOfFirst { it.videoId == cleanVideo }
                    token = nextPage.continuationToken
                }

                val totalCount = trueTotal ?: allEntries.size

                if (matchedPos == -1) {
                    return@withContext PositionLookupResult(
                        totalVideos = totalCount,
                        errorMessage = "This video was not found in the playlist ($cleanPlaylist contains $totalCount videos)"
                    )
                }

                val matchedEntry = allEntries[matchedPos]
                val oneBasedIndex = matchedEntry.index.takeIf { it >= 1 } ?: (matchedPos + 1)
                return@withContext PositionLookupResult(
                    index = oneBasedIndex,
                    totalVideos = totalCount,
                    videoTitle = matchedEntry.title,
                    isSuccess = true
                )
            }
        } catch (e: Exception) {
            Log.w("YouTubeHelper", "Error in findVideoPositionInPlaylist", e)
            return@withContext PositionLookupResult(errorMessage = e.localizedMessage)
        }
    }

    /**
     * Constructs the direct watch URL for a specific video index in the playlist.
     *
     * Including `v=VIDEO_ID` anchors the exact video so YouTube opens the intended item instead of
     * treating `index=` as 0-based (which shifts playback by +1 in the YouTube Android app when `v=` is omitted).
     */
    fun buildVideoUrl(playlistId: String, videoIndex: Int, videoId: String? = null): String {
        val safeIndex = videoIndex.coerceAtLeast(1)
        return if (!videoId.isNullOrBlank()) {
            "https://www.youtube.com/watch?v=${videoId.trim()}&list=$playlistId&index=$safeIndex"
        } else {
            val zeroBasedFallback = (safeIndex - 1).coerceAtLeast(0)
            "https://www.youtube.com/watch?list=$playlistId&index=$zeroBasedFallback"
        }
    }

    /**
     * Constructs the overview playlist URL.
     */
    fun buildPlaylistOverviewUrl(playlistId: String): String {
        return "https://www.youtube.com/playlist?list=$playlistId"
    }

    /**
     * Opens the specific video in the playlist directly in the YouTube app,
     * falling back to the browser if YouTube app is not available.
     */
    fun openVideoInYouTube(context: Context, playlistId: String, videoIndex: Int, videoId: String? = null) {
        val url = buildVideoUrl(playlistId, videoIndex, videoId)
        val uri = Uri.parse(url)

        val appIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.youtube")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(appIntent)
        } catch (_: ActivityNotFoundException) {
            // Fallback to default browser or any available intent handler
            val webIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(webIntent)
            } catch (e: Exception) {
                Toast.makeText(context, "Unable to open YouTube: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * Parses the playlist title from YouTube playlist HTML.
     */
    fun parsePlaylistTitleFromHtml(html: String): String? {
        // 1. Try og:title meta tag
        val ogMatch = Regex("""<meta\s+property=["']og:title["']\s+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(html)
            ?: Regex("""<meta\s+content=["']([^"']+)["']\s+property=["']og:title["']""", RegexOption.IGNORE_CASE).find(html)
        if (ogMatch != null) {
            val title = unescapeHtml(ogMatch.groupValues[1].trim())
            if (title.isNotBlank() && title != "YouTube") return title
        }

        // 2. Try <title> tag
        val titleMatch = Regex("""<title>([^<]+?)(?:\s*-\s*YouTube)?</title>""", RegexOption.IGNORE_CASE).find(html)
        if (titleMatch != null) {
            val title = unescapeHtml(titleMatch.groupValues[1].trim())
            if (title.isNotBlank() && title != "YouTube") return title
        }

        // 3. Try JSON header pattern
        val jsonMatch = Regex(""""playlistHeaderRenderer":\{.*?"title":\{"simpleText":"([^"]+)"""").find(html)
        if (jsonMatch != null) {
            val title = unescapeHtml(jsonMatch.groupValues[1].trim())
            if (title.isNotBlank()) return title
        }

        return null
    }

    /**
     * Parses the total video count from YouTube playlist HTML.
     */
    fun parseTotalVideosFromHtml(html: String): Int? {
        // 1. "videoCount":"108"
        val countMatch1 = Regex(""""videoCount":\s*"([0-9,]+)"""").find(html)
        if (countMatch1 != null) {
            val num = countMatch1.groupValues[1].replace(",", "").toIntOrNull()
            if (num != null && num > 0) return num
        }

        // 2. "videoCountText":{"runs":[{"text":"108"}
        val countMatch2 = Regex(""""videoCountText":\s*\{.*?"text":\s*"([0-9,]+)"""").find(html)
        if (countMatch2 != null) {
            val num = countMatch2.groupValues[1].replace(",", "").toIntOrNull()
            if (num != null && num > 0) return num
        }

        // 3. "stats":[{"runs":[{"text":"108"}
        val countMatch3 = Regex(""""stats":\s*\[\s*\{.*?"text":\s*"([0-9,]+)"""").find(html)
        if (countMatch3 != null) {
            val num = countMatch3.groupValues[1].replace(",", "").toIntOrNull()
            if (num != null && num > 0) return num
        }

        // 4. Fallback: count parsed video IDs in page
        val videoIds = parseVideoIdsFromPlaylistHtml(html)
        if (videoIds.isNotEmpty()) {
            return videoIds.size
        }

        return null
    }

    /**
     * Fetches public playlist metadata (title and total video count) given a playlist ID.
     */
    suspend fun fetchPlaylistMetadata(playlistId: String): PlaylistMetadata = withContext(Dispatchers.IO) {
        val cleanId = playlistId.trim()
        if (cleanId.isBlank()) {
            return@withContext PlaylistMetadata(errorMessage = "Playlist ID is blank")
        }

        val url = "https://www.youtube.com/playlist?list=$cleanId"
        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext PlaylistMetadata(errorMessage = "HTTP ${response.code}")
                }
                val html = response.body?.string() ?: return@withContext PlaylistMetadata(errorMessage = "Empty response")
                val title = parsePlaylistTitleFromHtml(html)
                val total = parseTotalVideosFromHtml(html)

                return@withContext PlaylistMetadata(
                    title = title,
                    totalVideos = total,
                    isSuccess = (title != null || total != null)
                )
            }
        } catch (e: Exception) {
            Log.w("YouTubeHelper", "Error fetching playlist metadata", e)
            return@withContext PlaylistMetadata(errorMessage = e.localizedMessage)
        }
    }

    /**
     * Parses a video title from a YouTube oEmbed JSON response.
     */
    fun parseVideoTitleFromJson(jsonStr: String): String? {
        return try {
            val json = JSONObject(jsonStr)
            if (json.has("title")) {
                val title = json.getString("title").trim()
                if (title.isNotBlank()) unescapeHtml(title) else null
            } else null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Fetches the video title from YouTube's public oEmbed API.
     * Fast, lightweight, zero API key required.
     */
    suspend fun fetchVideoTitle(videoId: String): String? = withContext(Dispatchers.IO) {
        val cleanId = videoId.trim()
        if (cleanId.isBlank()) return@withContext null

        val oEmbedUrl = "https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=$cleanId&format=json"
        try {
            val request = Request.Builder()
                .url(oEmbedUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val jsonStr = response.body?.string() ?: return@withContext null
                    val title = parseVideoTitleFromJson(jsonStr)
                    if (!title.isNullOrBlank()) return@withContext title
                }
            }
        } catch (e: Exception) {
            Log.w("YouTubeHelper", "Error fetching oEmbed for video $cleanId", e)
        }

        // Fallback: fetch watch page HTML and parse <title> or <meta property="og:title">
        try {
            val watchUrl = "https://www.youtube.com/watch?v=$cleanId"
            val request = Request.Builder()
                .url(watchUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val html = response.body?.string() ?: return@withContext null
                    val ogMatch = Regex("""<meta\s+property=["']og:title["']\s+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(html)
                    if (ogMatch != null) {
                        val title = unescapeHtml(ogMatch.groupValues[1].trim())
                        if (title.isNotBlank() && title != "YouTube") return@withContext title
                    }
                    val titleMatch = Regex("""<title>([^<]+?)(?:\s*-\s*YouTube)?</title>""", RegexOption.IGNORE_CASE).find(html)
                    if (titleMatch != null) {
                        val title = unescapeHtml(titleMatch.groupValues[1].trim())
                        if (title.isNotBlank() && title != "YouTube") return@withContext title
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("YouTubeHelper", "Error in watch page fallback for video $cleanId", e)
        }

        return@withContext null
    }

    private fun unescapeHtml(input: String): String {
        return input.replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
    }
}
