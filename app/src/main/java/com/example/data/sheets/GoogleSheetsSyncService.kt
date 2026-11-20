package com.example.data.sheets

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.ActivitySession
import com.example.data.model.BookEntity
import com.example.data.model.BookStatus
import com.example.data.model.ChecklistItem
import com.example.data.model.DailyChecklistCompletion
import com.example.data.model.DailySummary
import com.example.ui.components.TimerHelpers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class CustomToggleExport(
    val title: String,
    val isCompleted: Boolean
)

data class DailyExportRecord(
    val dateKey: String,
    val bedtime: String,
    val wakeTime: String,
    val sleepHoursDecimal: Double,
    val sleepFormatted: String,
    val readingMinutes: Long,
    val readingFormatted: String,
    val lectureWatched: Boolean,
    val lectureNumeric: Int,
    val chanted16Rounds: Boolean = false,
    val chantedNumeric: Int = 0,
    val strongMayaAttack: Boolean,
    val mayaAttackNumeric: Int,
    val customToggles: List<CustomToggleExport>
)

data class NoteExportRecord(
    val dateKey: String,
    val dayOfWeek: String,
    val notes: String,
    val lastUpdated: String
)

data class BookExportRecord(
    val id: Long,
    val title: String,
    val status: String,
    val completionCount: Int,
    val lastReadFormatted: String,
    val dateAddedFormatted: String
)

sealed class SheetsSyncResult {
    data class Success(val message: String, val rowsSynced: Int) : SheetsSyncResult()
    data class Error(val errorMessage: String) : SheetsSyncResult()
}

class GoogleSheetsSyncService(private val context: Context) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val prefs = context.getSharedPreferences("google_sheets_sync_prefs", Context.MODE_PRIVATE)

    fun getSavedWebhookUrl(): String {
        return prefs.getString("webhook_url", "") ?: ""
    }

    fun saveWebhookUrl(url: String) {
        prefs.edit().putString("webhook_url", url.trim()).apply()
    }

    fun getLastSyncTimestamp(): Long {
        return prefs.getLong("last_sync_timestamp", 0L)
    }

    fun setLastSyncTimestamp(timestamp: Long) {
        prefs.edit().putLong("last_sync_timestamp", timestamp).apply()
    }

    fun buildDailyExportRecords(
        allSummaries: List<DailySummary>,
        allSessions: List<ActivitySession>,
        allToggleItems: List<ChecklistItem>,
        allCompletions: List<DailyChecklistCompletion>
    ): List<DailyExportRecord> {
        val allDates = (allSummaries.map { it.dateKey } +
                allSessions.map { it.dateKey } +
                allCompletions.map { it.dateKey }).distinct().sorted()

        val summariesByDate = allSummaries.associateBy { it.dateKey }
        val sessionsByDate = allSessions.groupBy { it.dateKey }
        val completionsByDate = allCompletions.groupBy { it.dateKey }

        return allDates.map { date ->
            val summary = summariesByDate[date]
            val daySessions = sessionsByDate[date] ?: emptyList()
            val dayCompletions = completionsByDate[date] ?: emptyList()

            val sleepSessions = daySessions.filter { it.activityType == "SLEEP" }
            val readSessions = daySessions.filter { it.activityType == "READING" }

            val totalSleepMinutes = sleepSessions.sumOf { it.durationMinutes }
            val totalReadMinutes = readSessions.sumOf { it.durationMinutes }

            val sleepHoursDecimal = Math.round((totalSleepMinutes / 60.0) * 100.0) / 100.0

            val nightSleepSession = sleepSessions
                .filter { it.subType != "NAP" && it.subType != "DAY_NAP" }
                .maxByOrNull { it.endTimeMillis ?: it.startTimeMillis }
            val bedtime = summary?.bedTimePreviousNight?.takeIf { it.isNotBlank() }
                ?: nightSleepSession?.let { TimerHelpers.formatTime(it.startTimeMillis) }
                ?: "--"
            val wakeTime = summary?.wakeUpTime?.takeIf { it.isNotBlank() }
                ?: nightSleepSession?.endTimeMillis?.let { TimerHelpers.formatTime(it) }
                ?: "--"

            val lecture = summary?.prabhupadaLectureWatched ?: false
            val chanted = summary?.chanted16Rounds ?: false
            val maya = summary?.strongMayaAttack ?: false

            val customToggles = allToggleItems.map { item ->
                val isDone = dayCompletions.any { it.itemId == item.id && it.isCompleted }
                CustomToggleExport(title = item.title, isCompleted = isDone)
            }

            DailyExportRecord(
                dateKey = date,
                bedtime = bedtime,
                wakeTime = wakeTime,
                sleepHoursDecimal = sleepHoursDecimal,
                sleepFormatted = TimerHelpers.formatMinutes(totalSleepMinutes),
                readingMinutes = totalReadMinutes,
                readingFormatted = TimerHelpers.formatMinutes(totalReadMinutes),
                lectureWatched = lecture,
                lectureNumeric = if (lecture) 1 else 0,
                chanted16Rounds = chanted,
                chantedNumeric = if (chanted) 1 else 0,
                strongMayaAttack = maya,
                mayaAttackNumeric = if (maya) 1 else 0,
                customToggles = customToggles
            )
        }
    }

    fun exportToCsvFile(records: List<DailyExportRecord>): Uri? {
        val allCustomTitles = records.flatMap { it.customToggles.map { t -> t.title } }.distinct()

        val headerBuilder = StringBuilder("Date,Bedtime,Wake Time,Sleep Duration,Reading Time,Prabhupada Lecture,Chanted 16 Rounds,Strong Maya Attack")
        allCustomTitles.forEach { title ->
            headerBuilder.append(",\"${title.replace("\"", "\"\"")}\"")
        }
        headerBuilder.append("\n")

        val csvContent = StringBuilder(headerBuilder.toString())

        records.forEach { r ->
            csvContent.append(
                "\"${r.dateKey}\"," +
                "\"${r.bedtime}\"," +
                "\"${r.wakeTime}\"," +
                "\"${r.sleepFormatted}\"," +
                "\"${r.readingFormatted}\"," +
                "\"${if (r.lectureWatched) "Yes" else "No"}\"," +
                "\"${if (r.chanted16Rounds) "Yes" else "No"}\"," +
                "\"${if (r.strongMayaAttack) "Yes" else "No"}\""
            )

            allCustomTitles.forEach { title ->
                val toggle = r.customToggles.find { it.title == title }
                val isChecked = toggle?.isCompleted == true
                csvContent.append(",\"${if (isChecked) "Yes" else "No"}\"")
            }
            csvContent.append("\n")
        }

        return try {
            val file = File(context.cacheDir, "Daily_Sadhana_Export.csv")
            FileOutputStream(file).use { out ->
                out.write(csvContent.toString().toByteArray())
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun shareCsvIntent(uri: Uri): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Daily Sadhana Data for Google Sheets")
            putExtra(Intent.EXTRA_TEXT, "Here is your Daily Sadhana export with clean single-column metrics. Each row is unique by date!")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun syncToWebhook(
        webhookUrl: String,
        records: List<DailyExportRecord>,
        notesRecords: List<NoteExportRecord> = emptyList(),
        bookRecords: List<BookExportRecord> = emptyList()
    ): SheetsSyncResult =
        withContext(Dispatchers.IO) {
            if (webhookUrl.isBlank() || !webhookUrl.startsWith("http")) {
                return@withContext SheetsSyncResult.Error("Please enter a valid Google Apps Script Web App URL")
            }

            try {
                val allCustomTitles = records.flatMap { it.customToggles.map { t -> t.title } }.distinct()
                val customHeadersJson = JSONArray()
                allCustomTitles.forEach { customHeadersJson.put(it) }

                val jsonArray = JSONArray()
                records.forEach { r ->
                    val obj = JSONObject().apply {
                        put("dateKey", r.dateKey)
                        put("bedtime", r.bedtime)
                        put("wakeTime", r.wakeTime)
                        put("sleepDuration", r.sleepFormatted)
                        put("readingTime", r.readingFormatted)
                        put("lectureWatched", if (r.lectureWatched) "Yes" else "No")
                        put("chanted16Rounds", if (r.chanted16Rounds) "Yes" else "No")
                        put("strongMayaAttack", if (r.strongMayaAttack) "Yes" else "No")

                        val togglesObj = JSONObject()
                        r.customToggles.forEach { toggle ->
                            togglesObj.put(toggle.title, if (toggle.isCompleted) "Yes" else "No")
                        }
                        put("customToggles", togglesObj)
                    }
                    jsonArray.put(obj)
                }

                val notesJsonArray = JSONArray()
                notesRecords.forEach { nr ->
                    notesJsonArray.put(JSONObject().apply {
                        put("dateKey", nr.dateKey)
                        put("dayOfWeek", nr.dayOfWeek)
                        put("notes", nr.notes)
                        put("lastUpdated", nr.lastUpdated)
                    })
                }

                val booksJsonArray = JSONArray()
                bookRecords.forEach { br ->
                    booksJsonArray.put(JSONObject().apply {
                        put("title", br.title)
                        put("status", br.status)
                        put("completionCount", br.completionCount)
                        put("lastRead", br.lastReadFormatted)
                        put("dateAdded", br.dateAddedFormatted)
                    })
                }

                val payload = JSONObject().apply {
                    put("action", "sync_sadhana")
                    put("customHeaders", customHeadersJson)
                    put("records", jsonArray)
                    if (notesJsonArray.length() > 0) {
                        put("notesRecords", notesJsonArray)
                    }
                    if (booksJsonArray.length() > 0) {
                        put("bookRecords", booksJsonArray)
                    }
                    put("syncDate", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date()))
                }

                val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val request = Request.Builder()
                    .url(webhookUrl)
                    .post(body)
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        setLastSyncTimestamp(System.currentTimeMillis())
                        val summaryParts = mutableListOf<String>()
                        if (records.isNotEmpty()) summaryParts.add("${records.size} days")
                        if (notesRecords.isNotEmpty()) summaryParts.add("${notesRecords.size} notes")
                        if (bookRecords.isNotEmpty()) summaryParts.add("${bookRecords.size} books")
                        val summaryText = if (summaryParts.isNotEmpty()) summaryParts.joinToString(", ") else "${records.size} records"

                        SheetsSyncResult.Success(
                            message = "Synced $summaryText to Google Sheets!",
                            rowsSynced = records.size + notesRecords.size + bookRecords.size
                        )
                    } else {
                        SheetsSyncResult.Error("Sync failed: HTTP ${response.code}")
                    }
                }
            } catch (e: Exception) {
                SheetsSyncResult.Error(e.message ?: "Network error connecting to Google Sheets Web App")
            }
        }

    fun buildBookExportRecords(allBooks: List<BookEntity>): List<BookExportRecord> {
        val dateFormat = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
        val dateTimeFormat = SimpleDateFormat("MMM d, yyyy h:mm a", Locale.getDefault())

        return allBooks.map { book ->
            val statusLabel = when (book.status) {
                BookStatus.READING -> "Currently Reading"
                BookStatus.COMPLETED -> "Completed"
                BookStatus.NOT_READ -> "To Read"
            }
            val lastReadStr = if (book.lastReadTimestamp != null && book.lastReadTimestamp > 0) {
                dateTimeFormat.format(Date(book.lastReadTimestamp))
            } else {
                "Not started yet"
            }
            val dateAddedStr = dateFormat.format(Date(book.createdAtMillis))

            BookExportRecord(
                id = book.id,
                title = book.title,
                status = statusLabel,
                completionCount = book.completionCount,
                lastReadFormatted = lastReadStr,
                dateAddedFormatted = dateAddedStr
            )
        }
    }

    fun buildNotesExportRecords(allSummaries: List<DailySummary>): List<NoteExportRecord> {
        val dayFormat = SimpleDateFormat("EEEE", Locale.getDefault())
        val parseFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val updateFormat = SimpleDateFormat("MMM d, yyyy h:mm a", Locale.getDefault())

        return allSummaries
            .filter { it.notes.isNotBlank() }
            .sortedBy { it.dateKey }
            .map { s ->
                val dayName = try {
                    val parsed = parseFormat.parse(s.dateKey)
                    if (parsed != null) dayFormat.format(parsed) else ""
                } catch (e: Exception) {
                    ""
                }
                val updateStr = updateFormat.format(Date(s.updatedAtMillis))
                NoteExportRecord(
                    dateKey = s.dateKey,
                    dayOfWeek = dayName,
                    notes = s.notes,
                    lastUpdated = updateStr
                )
            }
    }

    suspend fun syncNotesToWebhook(webhookUrl: String, notes: List<NoteExportRecord>): SheetsSyncResult =
        withContext(Dispatchers.IO) {
            if (webhookUrl.isBlank() || !webhookUrl.startsWith("http")) {
                return@withContext SheetsSyncResult.Error("Please enter a valid Google Apps Script Web App URL")
            }

            try {
                val jsonArray = JSONArray()
                notes.forEach { n ->
                    val obj = JSONObject().apply {
                        put("dateKey", n.dateKey)
                        put("dayOfWeek", n.dayOfWeek)
                        put("notes", n.notes)
                        put("lastUpdated", n.lastUpdated)
                    }
                    jsonArray.put(obj)
                }

                val payload = JSONObject().apply {
                    put("action", "sync_notes")
                    put("notesRecords", jsonArray)
                    put("syncDate", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date()))
                }

                val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val request = Request.Builder()
                    .url(webhookUrl)
                    .post(body)
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        setLastSyncTimestamp(System.currentTimeMillis())
                        SheetsSyncResult.Success(
                            message = "Synced ${notes.size} note${if (notes.size == 1) "" else "s"} date-wise to 'Learnings & Notes' tab!",
                            rowsSynced = notes.size
                        )
                    } else {
                        SheetsSyncResult.Error("Sync failed: HTTP ${response.code}")
                    }
                }
            } catch (e: Exception) {
                SheetsSyncResult.Error(e.message ?: "Network error connecting to Google Sheets Web App")
            }
        }

    companion object {
        const val APPS_SCRIPT_TEMPLATE = """
// ─── DAILY SADHANA GOOGLE APPS SCRIPT TEMPLATE (FORMAT-PRESERVING & IN-PLACE SYNC) ───
// 1. Open your Google Sheet at sheets.google.com
// 2. Click Extensions > Apps Script
// 3. Paste this code completely, overwriting all existing code.
// 4. Click Deploy > Manage deployments > Edit > New version > Deploy (or New deployment > Web app)
// 5. Execute as: 'Me' | Who has access: 'Anyone'
// 6. Click Deploy and copy the Web App URL into the Android App!

function doPost(e) {
  var lock = LockService.getScriptLock();
  lock.tryLock(30000); // Thread-safe lock to prevent concurrent execution conflicts
  
  try {
    var data = JSON.parse(e.postData.contents);
    var ss = SpreadsheetApp.getActiveSpreadsheet();
    
    // A. Handle Dedicated 'sync_notes' Action (Writes to 'Learnings & Notes' tab)
    if (data.action === "sync_notes" || data.notesRecords) {
      var notesSheet = ss.getSheetByName("Learnings & Notes");
      if (!notesSheet) {
        notesSheet = ss.insertSheet("Learnings & Notes");
      }
      
      var notesHeaders = ["Date", "Day", "Learnings & Notes", "Last Updated"];
      var nLastRow = notesSheet.getLastRow();
      var nLastCol = notesSheet.getLastColumn();
      
      // If brand new sheet, initialize headers with default styling once
      if (nLastRow === 0 || nLastCol === 0) {
        notesSheet.getRange(1, 1, 1, notesHeaders.length).setValues([notesHeaders]);
        notesSheet.getRange(1, 1, 1, notesHeaders.length)
          .setBackground("#1B5E20")
          .setFontColor("#FFFFFF")
          .setFontWeight("bold");
        notesSheet.setFrozenRows(1);
        notesSheet.getRange("A:A").setNumberFormat("@");
        notesSheet.autoResizeColumns(1, notesHeaders.length);
        notesSheet.setColumnWidth(3, 450);
        notesSheet.getRange("C:C").setWrap(true);
      }
      
      // Index existing date rows in Notes sheet (column 1)
      var notesDateToRowMap = {};
      var curNRow = notesSheet.getLastRow();
      if (curNRow >= 2) {
        var nDisplayVals = notesSheet.getRange(2, 1, curNRow - 1, 1).getDisplayValues();
        for (var ni = 0; ni < nDisplayVals.length; ni++) {
          var nDateKey = normalizeDate(nDisplayVals[ni][0]);
          if (nDateKey) {
            notesDateToRowMap[nDateKey] = ni + 2;
          }
        }
      }
      
      var notesRecords = data.notesRecords || [];
      var newNoteRows = [];
      for (var nj = 0; nj < notesRecords.length; nj++) {
        var nr = notesRecords[nj];
        var nKey = normalizeDate(nr.dateKey);
        if (!nKey) continue;
        var noteRowData = [
          nKey,
          nr.dayOfWeek || "",
          nr.notes || "",
          nr.lastUpdated || ""
        ];
        
        if (notesDateToRowMap[nKey]) {
          // Update in-place: preserves user formatting!
          notesSheet.getRange(notesDateToRowMap[nKey], 1, 1, noteRowData.length).setValues([noteRowData]);
        } else {
          newNoteRows.push(noteRowData);
        }
      }
      
      if (newNoteRows.length > 0) {
        var startNRow = notesSheet.getLastRow() + 1;
        notesSheet.getRange(startNRow, 1, newNoteRows.length, notesHeaders.length).setValues(newNoteRows);
      }
      
      if (notesSheet.getLastRow() >= 3) {
        notesSheet.getRange(2, 1, notesSheet.getLastRow() - 1, notesHeaders.length).sort({ column: 1, ascending: true });
      }
      
      if (data.action === "sync_notes") {
        return ContentService.createTextOutput(JSON.stringify({
          status: "success",
          tab: "Learnings & Notes",
          syncedNotes: notesRecords.length
        })).setMimeType(ContentService.MimeType.JSON);
      }
    }
    
    // B. Handle 'Book Library' Tab Sync
    if (data.bookRecords && data.bookRecords.length > 0) {
      var bookSheet = ss.getSheetByName("Book Library");
      if (!bookSheet) {
        bookSheet = ss.insertSheet("Book Library");
      }
      
      var bookHeaders = ["Book Title", "Status", "Times Read", "Last Read Date", "Date Added"];
      var bLastRow = bookSheet.getLastRow();
      var bLastCol = bookSheet.getLastColumn();
      
      if (bLastRow === 0 || bLastCol === 0) {
        bookSheet.getRange(1, 1, 1, bookHeaders.length).setValues([bookHeaders]);
        bookSheet.getRange(1, 1, 1, bookHeaders.length)
          .setBackground("#1A237E")
          .setFontColor("#FFFFFF")
          .setFontWeight("bold");
        bookSheet.setFrozenRows(1);
        bookSheet.autoResizeColumns(1, bookHeaders.length);
        bookSheet.setColumnWidth(1, 320);
        bookSheet.getRange("A:A").setWrap(true);
      }
      
      // Index existing book titles (column 1)
      var bookTitleToRowMap = {};
      var curBRow = bookSheet.getLastRow();
      if (curBRow >= 2) {
        var bDisplayVals = bookSheet.getRange(2, 1, curBRow - 1, 1).getDisplayValues();
        for (var bi = 0; bi < bDisplayVals.length; bi++) {
          var bTitleKey = String(bDisplayVals[bi][0] || "").trim().toLowerCase();
          if (bTitleKey) {
            bookTitleToRowMap[bTitleKey] = bi + 2;
          }
        }
      }
      
      var bRecords = data.bookRecords;
      var newBookRows = [];
      for (var bj = 0; bj < bRecords.length; bj++) {
        var b = bRecords[bj];
        var bTitle = String(b.title || "").trim();
        if (!bTitle) continue;
        var bKey = bTitle.toLowerCase();
        var bookRowData = [
          bTitle,
          b.status || "",
          b.completionCount || 0,
          b.lastRead || "",
          b.dateAdded || ""
        ];
        
        if (bookTitleToRowMap[bKey]) {
          // Update in place preserving formatting
          bookSheet.getRange(bookTitleToRowMap[bKey], 1, 1, bookRowData.length).setValues([bookRowData]);
        } else {
          newBookRows.push(bookRowData);
        }
      }
      
      if (newBookRows.length > 0) {
        var startBRow = bookSheet.getLastRow() + 1;
        bookSheet.getRange(startBRow, 1, newBookRows.length, bookHeaders.length).setValues(newBookRows);
      }
    }
    
    // C. Setup or update 'Daily Data' sheet (FORMAT-PRESERVING & IN-PLACE SYNC)
    var dataSheet = ss.getSheetByName("Daily Data");
    if (!dataSheet) {
      dataSheet = ss.insertSheet("Daily Data");
    }
    
    // Clean core headers
    var coreHeaders = [
      "Date", "Bedtime", "Wake Time", "Sleep Duration",
      "Reading Time", "Prabhupada Lecture", "Chanted 16 Rounds", "Strong Maya Attack"
    ];
    
    var customHeaders = data.customHeaders || [];
    var fullHeaders = coreHeaders.concat(customHeaders);
    
    var dLastRow = dataSheet.getLastRow();
    var dLastCol = dataSheet.getLastColumn();
    var existingHeaders = [];
    
    if (dLastRow >= 1 && dLastCol >= 1) {
      existingHeaders = dataSheet.getRange(1, 1, 1, dLastCol).getValues()[0].map(function(h) { return String(h || "").trim(); });
    }
    
    // If brand new sheet: write initial headers with default style
    if (existingHeaders.length === 0 || existingHeaders[0] === "") {
      dataSheet.getRange(1, 1, 1, fullHeaders.length).setValues([fullHeaders]);
      dataSheet.getRange(1, 1, 1, fullHeaders.length)
        .setBackground("#D84315")
        .setFontColor("#FFFFFF")
        .setFontWeight("bold");
      dataSheet.setFrozenRows(1);
      dataSheet.getRange("A:A").setNumberFormat("@");
      if (fullHeaders.length >= 6) {
        dataSheet.getRange(1, 6, 2, fullHeaders.length - 5).setHorizontalAlignment("center");
      }
      dataSheet.autoResizeColumns(1, fullHeaders.length);
    } else {
      // Row 1 already exists! DO NOT overwrite background color, font, or manual styles!
      // If there are new custom toggle columns from the app not yet in the sheet, append them to the right:
      for (var ch = 0; ch < fullHeaders.length; ch++) {
        var headerName = fullHeaders[ch];
        if (existingHeaders.indexOf(headerName) === -1) {
          var nextCol = existingHeaders.length + 1;
          dataSheet.getRange(1, nextCol).setValue(headerName);
          existingHeaders.push(headerName);
        }
      }
      fullHeaders = existingHeaders;
    }
    
    // Index existing date rows (Column 1)
    var dateToRowMap = {};
    var currentDataLastRow = dataSheet.getLastRow();
    if (currentDataLastRow >= 2) {
      var dateDisplayVals = dataSheet.getRange(2, 1, currentDataLastRow - 1, 1).getDisplayValues();
      for (var di = 0; di < dateDisplayVals.length; di++) {
        var curDateKey = normalizeDate(dateDisplayVals[di][0]);
        if (curDateKey) {
          dateToRowMap[curDateKey] = di + 2; // actual row index in Google Sheet
        }
      }
    }
    
    var records = data.records || [];
    var updatedCount = 0;
    var insertedCount = 0;
    var newRowsToAppend = [];
    
    for (var j = 0; j < records.length; j++) {
      var r = records[j];
      var dateKey = normalizeDate(r.dateKey);
      if (!dateKey) continue;
      
      // Build row data aligned with fullHeaders
      var rowData = [];
      for (var cIdx = 0; cIdx < fullHeaders.length; cIdx++) {
        var colName = fullHeaders[cIdx];
        if (colName === "Date") rowData.push(dateKey);
        else if (colName === "Bedtime") rowData.push(r.bedtime || "--");
        else if (colName === "Wake Time") rowData.push(r.wakeTime || "--");
        else if (colName === "Sleep Duration") rowData.push(r.sleepDuration || "0m");
        else if (colName === "Reading Time") rowData.push(r.readingTime || "0m");
        else if (colName === "Prabhupada Lecture") rowData.push(r.lectureWatched || "No");
        else if (colName === "Chanted 16 Rounds") rowData.push(r.chanted16Rounds || "No");
        else if (colName === "Strong Maya Attack") rowData.push(r.strongMayaAttack || "No");
        else {
          var toggles = r.customToggles || {};
          var itemVal = toggles[colName];
          rowData.push(itemVal || "No");
        }
      }
      
      if (dateToRowMap[dateKey]) {
        // IN-PLACE UPDATE: Updates values only, keeping all manual colors, fonts, widths 100% intact!
        dataSheet.getRange(dateToRowMap[dateKey], 1, 1, fullHeaders.length).setValues([rowData]);
        updatedCount++;
      } else {
        newRowsToAppend.push(rowData);
        insertedCount++;
      }
    }
    
    // Append any new date rows that didn't exist in the sheet
    if (newRowsToAppend.length > 0) {
      var appendStartRow = dataSheet.getLastRow() + 1;
      dataSheet.getRange(appendStartRow, 1, newRowsToAppend.length, fullHeaders.length).setValues(newRowsToAppend);
      // Ensure column A format for new rows is plain text
      dataSheet.getRange(appendStartRow, 1, newRowsToAppend.length, 1).setNumberFormat("@");
    }
    
    // Sort rows by Date (Column 1) chronologically without wiping any cell formatting
    if (dataSheet.getLastRow() >= 3) {
      dataSheet.getRange(2, 1, dataSheet.getLastRow() - 1, fullHeaders.length).sort({ column: 1, ascending: true });
    }
    
    // Setup or refresh 'Visual Dashboard' sheet with automated analytics
    setupDashboard(ss, dataSheet, customHeaders);
    
    return ContentService.createTextOutput(JSON.stringify({
      status: "success",
      totalRows: dataSheet.getLastRow() - 1,
      columnsCount: fullHeaders.length,
      updatedRows: updatedCount,
      insertedRows: insertedCount
    })).setMimeType(ContentService.MimeType.JSON);
    
  } catch (err) {
    return ContentService.createTextOutput(JSON.stringify({status: "error", message: err.toString()}))
      .setMimeType(ContentService.MimeType.JSON);
  } finally {
    lock.releaseLock();
  }
}

function normalizeDate(val) {
  if (!val) return "";
  if (val instanceof Date) {
    var y = val.getFullYear();
    var m = ("0" + (val.getMonth() + 1)).slice(-2);
    var d = ("0" + val.getDate()).slice(-2);
    return y + "-" + m + "-" + d;
  }
  var s = String(val).trim();
  var match = s.match(/(\d{4})-(\d{1,2})-(\d{1,2})/);
  if (match) {
    var y = match[1];
    var m = ("0" + match[2]).slice(-2);
    var d = ("0" + match[3]).slice(-2);
    return y + "-" + m + "-" + d;
  }
  return s;
}

function setupDashboard(ss, dataSheet, customHeaders) {
  var dash = ss.getSheetByName("Visual Dashboard");
  if (!dash) {
    dash = ss.insertSheet("Visual Dashboard");
  }
  
  // Clean prior charts to re-render fresh
  var existingCharts = dash.getCharts();
  for (var k = 0; k < existingCharts.length; k++) {
    dash.removeChart(existingCharts[k]);
  }
  
  // KPI Header block
  dash.getRange("A1:H1").merge().setValue("🧘 DAILY SADHANA ANALYTICS DASHBOARD")
    .setBackground("#5D4037").setFontColor("#FFFFFF").setFontWeight("bold").setFontSize(14).setHorizontalAlignment("center");
    
  var totalRowsFormula = "COUNTA('Daily Data'!A2:A100)";
  
  dash.getRange("A3").setValue("Total Logged Days:").setFontWeight("bold");
  dash.getRange("B3").setFormula('=' + totalRowsFormula);
  
  dash.getRange("D3").setValue("Lecture Completed Days:").setFontWeight("bold");
  dash.getRange("E3").setFormula('=COUNTIF(\'Daily Data\'!F2:F100, "Yes")');
  
  dash.getRange("G3").setValue("Strong Maya Attack Faced:").setFontWeight("bold");
  dash.getRange("H3").setFormula('=COUNTIF(\'Daily Data\'!G2:G100, "Yes")');
  
  dash.getRange("A5").setValue("Lecture Consistency:").setFontWeight("bold");
  dash.getRange("B5").setFormula('=IF(' + totalRowsFormula + '>0, TEXT(COUNTIF(\'Daily Data\'!F2:F100, "Yes")/' + totalRowsFormula + ',"0%"), "0%")');
}
"""
    }
}
