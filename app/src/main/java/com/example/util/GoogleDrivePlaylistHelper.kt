package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class DriveVideoEntry(
    val index: Int,
    val fileId: String,
    val title: String? = null
)

data class DriveFolderMetadata(
    val folderId: String? = null,
    val title: String? = null,
    val totalVideos: Int? = null,
    val entries: List<DriveVideoEntry> = emptyList(),
    val isSuccess: Boolean = false,
    val errorMessage: String? = null
)

object GoogleDrivePlaylistHelper {

    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /**
     * Checks whether the pasted text looks like a valid Google Drive (or Docs) URL or raw Drive ID.
     */
    fun isGoogleDriveUrl(input: String?): Boolean {
        if (input == null) return false
        val trimmed = input.trim()
        if (trimmed.isBlank()) return false
        val lower = trimmed.lowercase()
        return lower.contains("drive.google.com") || lower.contains("docs.google.com")
    }

    /**
     * Extracts a stable Google Drive folder/file identifier from common Google Drive sharing links.
     * Supports:
     * - https://drive.google.com/drive/folders/<ID>?usp=sharing
     * - https://drive.google.com/drive/u/0/folders/<ID>
     * - https://drive.google.com/drive/mobile/folders/<ID>
     * - https://drive.google.com/folderview?id=<ID>
     * - https://drive.google.com/embeddedfolderview?id=<ID>
     * - https://drive.google.com/open?id=<ID>
     * - https://drive.google.com/file/d/<ID>/view
     * - Any valid drive.google.com HTTPS link (hashed deterministically if ID pattern differs)
     */
    fun extractDriveId(url: String?): String? {
        if (url == null) return null
        val trimmed = url.trim()
        if (trimmed.isBlank()) return null

        // Raw Drive ID check (typically 25-44 alphanumeric / _ / - chars with no spaces or URL slashes)
        if (!trimmed.contains("/") && !trimmed.contains("?") && !trimmed.contains(" ") &&
            trimmed.matches(Regex("^[a-zA-Z0-9_-]{15,}$"))
        ) {
            return trimmed
        }

        val folderRegex = Regex("""/folders/([a-zA-Z0-9_-]+)""")
        folderRegex.find(trimmed)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let {
            return it
        }

        val fileRegex = Regex("""/file/d/([a-zA-Z0-9_-]+)""")
        fileRegex.find(trimmed)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let {
            return it
        }

        try {
            val uri = Uri.parse(trimmed)
            val idParam = uri.getQueryParameter("id")
            if (!idParam.isNullOrBlank()) {
                return idParam.trim()
            }
        } catch (_: Exception) {
        }

        val idRegex = Regex("""[?&]id=([a-zA-Z0-9_-]+)""")
        idRegex.find(trimmed)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let {
            return it
        }

        // Accept any explicit drive.google.com or docs.google.com HTTP(S) URL gracefully
        if (isGoogleDriveUrl(trimmed) && (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true))) {
            return "gdrive_${trimmed.hashCode().toUInt().toString(16)}"
        }

        return null
    }

    fun isSingleFileUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.contains("/file/d/", ignoreCase = true)
    }

    fun buildDriveOpenUrl(folderOrPlaylistUrl: String, fileId: String? = null): String {
        val cleanFileId = fileId?.trim()
        return if (!cleanFileId.isNullOrBlank() && !cleanFileId.startsWith("gdrive_")) {
            "https://drive.google.com/file/d/$cleanFileId/view"
        } else {
            folderOrPlaylistUrl.trim()
        }
    }

    /**
     * Parses folder title & ordered entries from Google Drive embeddedfolderview / folder HTML.
     */
    fun parseDriveFolderHtml(html: String, folderId: String): DriveFolderMetadata {
        val parsedTitle = parseFolderTitleFromHtml(html)
        val entries = mutableListOf<DriveVideoEntry>()
        val seenIds = mutableSetOf<String>()

        // 1. Parse embeddedfolderview HTML blocks:
        //    <div class="flip-entry" id="entry-<FILE_ID>"> ... <a href=".../file/d/<FILE_ID>/view..."> ... <div class="flip-entry-title">Title</div>
        val entryBlockRegex = Regex(
            """class="flip-entry"[^>]*id="entry-([a-zA-Z0-9_-]+)"(.*?)(?=class="flip-entry"|</div>\s*</div>\s*<script|$)""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        for (match in entryBlockRegex.findAll(html)) {
            val fileId = match.groupValues[1].trim()
            if (fileId.isNotBlank() && fileId != folderId && seenIds.add(fileId)) {
                val block = match.groupValues[2]
                val titleMatch = Regex("""class="flip-entry-title"[^>]*>([^<]+)<""", RegexOption.IGNORE_CASE).find(block)
                val title = titleMatch?.groupValues?.getOrNull(1)?.trim()?.let { unescapeHtml(it) }?.takeIf { it.isNotBlank() }
                entries.add(
                    DriveVideoEntry(
                        index = entries.size + 1,
                        fileId = fileId,
                        title = title
                    )
                )
            }
        }

        // 2. Fallback: direct /file/d/<FILE_ID> links inside embeddedfolderview
        if (entries.isEmpty()) {
            val linkRegex = Regex(
                """href="[^"]*?/file/d/([a-zA-Z0-9_-]+)[^"]*"[^>]*>(.*?)</a>""",
                setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
            )
            for (match in linkRegex.findAll(html)) {
                val fileId = match.groupValues[1].trim()
                if (fileId.isNotBlank() && fileId != folderId && seenIds.add(fileId)) {
                    val innerText = match.groupValues[2]
                        .replace(Regex("<[^>]+>"), " ")
                        .replace(Regex("\\s+"), " ")
                        .trim()
                        .let { unescapeHtml(it) }
                        .takeIf { it.isNotBlank() }
                    entries.add(
                        DriveVideoEntry(
                            index = entries.size + 1,
                            fileId = fileId,
                            title = innerText
                        )
                    )
                }
            }
        }

        return DriveFolderMetadata(
            folderId = folderId,
            title = parsedTitle,
            totalVideos = entries.size.takeIf { it > 0 },
            entries = entries,
            isSuccess = (parsedTitle != null || entries.isNotEmpty())
        )
    }

    fun parseFolderTitleFromHtml(html: String): String? {
        val ogMatch = Regex(
            """<meta\s+property=["']og:title["']\s+content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        ).find(html)
            ?: Regex(
                """<meta\s+content=["']([^"']+)["']\s+property=["']og:title["']""",
                RegexOption.IGNORE_CASE
            ).find(html)

        if (ogMatch != null) {
            val raw = unescapeHtml(ogMatch.groupValues[1].trim())
                .removeSuffix("- Google Drive")
                .trim()
            if (raw.isNotBlank() && !raw.equals("Google Drive", ignoreCase = true) && !raw.equals("Error", ignoreCase = true)) {
                return raw
            }
        }

        val titleMatch = Regex("""<title>([^<]+)</title>""", RegexOption.IGNORE_CASE).find(html)
        if (titleMatch != null) {
            val raw = unescapeHtml(titleMatch.groupValues[1].trim())
                .removeSuffix("- Google Drive")
                .trim()
            if (raw.isNotBlank() &&
                !raw.equals("Google Drive", ignoreCase = true) &&
                !raw.contains("Sign in", ignoreCase = true) &&
                !raw.contains("Access Denied", ignoreCase = true)
            ) {
                return raw
            }
        }

        return null
    }

    /**
     * Best-effort fetch of public Google Drive folder contents & folder title.
     * Falls back cleanly without failing if the Drive link is private or link-restricted.
     */
    suspend fun fetchDriveFolderMetadata(folderUrlOrId: String): DriveFolderMetadata = withContext(Dispatchers.IO) {
        val folderId = extractDriveId(folderUrlOrId)
        if (folderId.isNullOrBlank() || folderId.startsWith("gdrive_")) {
            return@withContext DriveFolderMetadata(folderId = folderId, errorMessage = "No direct folder ID to query")
        }

        var title: String? = null
        var entries: List<DriveVideoEntry> = emptyList()

        // Try embedded folder list first (lightweight static HTML for public folders)
        if (!isSingleFileUrl(folderUrlOrId)) {
            try {
                val embeddedUrl = "https://drive.google.com/embeddedfolderview?id=$folderId#list"
                val request = Request.Builder()
                    .url(embeddedUrl)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val html = response.body?.string()
                        if (!html.isNullOrBlank()) {
                            val parsed = parseDriveFolderHtml(html, folderId)
                            if (!parsed.title.isNullOrBlank()) title = parsed.title
                            if (parsed.entries.isNotEmpty()) entries = parsed.entries
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("DrivePlaylistHelper", "embeddedfolderview fetch skipped for $folderId", e)
            }
        }

        // Fallback/supplement: fetch main folder or file page <title> if folder title wasn't found
        if (title.isNullOrBlank()) {
            try {
                val pageUrl = if (isSingleFileUrl(folderUrlOrId)) {
                    "https://drive.google.com/file/d/$folderId/view"
                } else {
                    "https://drive.google.com/drive/folders/$folderId"
                }
                val request = Request.Builder()
                    .url(pageUrl)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val html = response.body?.string()
                        if (!html.isNullOrBlank()) {
                            title = parseFolderTitleFromHtml(html)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("DrivePlaylistHelper", "Folder title fetch skipped for $folderId", e)
            }
        }

        return@withContext DriveFolderMetadata(
            folderId = folderId,
            title = title,
            totalVideos = entries.size.takeIf { it > 0 },
            entries = entries,
            isSuccess = (title != null || entries.isNotEmpty())
        )
    }

    suspend fun fetchVideoAtIndex(folderUrlOrId: String, targetIndex: Int): DriveVideoEntry? = withContext(Dispatchers.IO) {
        val safeTarget = targetIndex.coerceAtLeast(1)
        val meta = fetchDriveFolderMetadata(folderUrlOrId)
        return@withContext meta.entries.getOrNull(safeTarget - 1)
    }

    /**
     * Opens the resolved video file (if public folder scraping found its file ID) or the configured
     * Google Drive folder link directly in the Google Drive app, falling back to browser.
     */
    fun openDriveVideoOrFolder(context: Context, folderUrl: String, currentFileId: String? = null) {
        val targetUrl = buildDriveOpenUrl(folderUrl, currentFileId)
        val uri = Uri.parse(targetUrl)

        val driveAppIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.docs")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(driveAppIntent)
        } catch (_: ActivityNotFoundException) {
            val webIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(webIntent)
            } catch (e: Exception) {
                Toast.makeText(context, "Unable to open Google Drive link: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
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
