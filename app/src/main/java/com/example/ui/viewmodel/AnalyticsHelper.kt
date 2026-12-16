package com.example.ui.viewmodel

import com.example.data.model.ActivitySession
import com.example.data.model.DailyChecklistCompletion
import com.example.data.model.DailySummary
import com.example.ui.components.TimerHelpers
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class TrendDirection {
    INCREASING,
    DECREASING,
    STEADY
}

data class TrendSummary(
    val direction: TrendDirection,
    val deltaValue: Double,
    val badgeLabel: String,
    val detailLabel: String
) {
    companion object {
        fun steady(detail: String = "Consistent pattern"): TrendSummary = TrendSummary(
            direction = TrendDirection.STEADY,
            deltaValue = 0.0,
            badgeLabel = "Steady",
            detailLabel = detail
        )
    }
}

data class CustomDateRange(
    val startDateKey: String? = null,
    val endDateKey: String? = null,
    val lastNDays: Int? = null
)

object AnalyticsHelper {

    private const val DATE_PATTERN = "yyyy-MM-dd"
    private const val EVENING_ANCHOR_HOUR = 18

    private val timeParsers = listOf(
        "hh:mm a",
        "h:mm a",
        "HH:mm",
        "H:mm"
    )

    fun formatDateKey(millis: Long): String {
        return SimpleDateFormat(DATE_PATTERN, Locale.getDefault()).format(Date(millis))
    }

    fun parseDateKeyMillis(dateKey: String): Long? {
        return try {
            SimpleDateFormat(DATE_PATTERN, Locale.getDefault()).apply {
                isLenient = false
            }.parse(dateKey)?.time
        } catch (_: Exception) {
            null
        }
    }

    fun daysBetweenDateKeys(startKey: String, endKey: String): Int {
        val startMs = parseDateKeyMillis(startKey) ?: return 0
        val endMs = parseDateKeyMillis(endKey) ?: return 0
        val startCal = Calendar.getInstance().apply {
            timeInMillis = startMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = Calendar.getInstance().apply {
            timeInMillis = endMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffMs = endCal.timeInMillis - startCal.timeInMillis
        if (diffMs <= 0L) return 0
        return ((diffMs + 43_200_000L) / 86_400_000L).toInt()
    }

    fun formatMayaAttackDateLabels(dateKey: String, todayKey: String): Pair<String, String> {
        val diff = daysBetweenDateKeys(dateKey, todayKey)
        if (dateKey == todayKey || diff == 0) {
            return "Today" to "Today"
        }
        if (diff == 1) {
            return "Yesterday" to "Yest"
        }
        val parsed = parseDateKeyMillis(dateKey) ?: return dateKey to dateKey
        val fullFmt = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
        val shortFmt = SimpleDateFormat("MMM d", Locale.getDefault())
        return fullFmt.format(Date(parsed)) to shortFmt.format(Date(parsed))
    }

    fun formatMissedSleepDateLabel(dateKey: String, todayKey: String): String {
        val diff = daysBetweenDateKeys(dateKey, todayKey)
        val parsed = parseDateKeyMillis(dateKey)
        val formatted = parsed?.let {
            SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(it))
        } ?: dateKey
        return when {
            diff == 1 -> "Yesterday • $formatted"
            diff > 1 -> "$formatted ($diff days ago)"
            else -> formatted
        }
    }

    /**
     * Parses a saved clock time string (e.g. "10:30 PM", "04:45 AM", "22:15") into minutes since midnight [0..1439].
     */
    fun parseClockTimeMinutes(rawTime: String?): Int? {
        val cleaned = rawTime?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val locales = listOf(Locale.US, Locale.getDefault())
        for (pattern in timeParsers) {
            for (locale in locales) {
                try {
                    val fmt = SimpleDateFormat(pattern, locale).apply { isLenient = false }
                    val parsed = fmt.parse(cleaned)
                    if (parsed != null) {
                        val cal = Calendar.getInstance().apply { time = parsed }
                        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
                    }
                } catch (_: Exception) {
                }
            }
        }
        return null
    }

    fun extractClockMinutesFromMillis(millis: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    /**
     * Converts minutes since midnight [0..1439] into a continuous evening-anchored scale
     * so bedtimes crossing midnight (e.g., 10:30 PM -> 12:15 AM) increase smoothly without wrapping.
     * Example: 18:00 -> 1080, 22:30 -> 1350, 00:30 -> 1470, 02:00 -> 1560.
     */
    fun toEveningLinearMinutes(minutesFromMidnight: Int): Int {
        return if (minutesFromMidnight < EVENING_ANCHOR_HOUR * 60) {
            minutesFromMidnight + 24 * 60
        } else {
            minutesFromMidnight
        }
    }

    fun formatClockMinutes(minutes: Int): String {
        val normalized = ((minutes % 1440) + 1440) % 1440
        val hour24 = normalized / 60
        val min = normalized % 60
        val amPm = if (hour24 < 12) "AM" else "PM"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%d:%02d %s", hour12, min, amPm)
    }

    fun formatCompactClockMinutes(minutes: Int): String {
        val normalized = ((minutes % 1440) + 1440) % 1440
        val hour24 = normalized / 60
        val min = normalized % 60
        val amPm = if (hour24 < 12) "a" else "p"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return if (min == 0) {
            String.format(Locale.US, "%d%s", hour12, amPm)
        } else {
            String.format(Locale.US, "%d:%02d%s", hour12, min, amPm)
        }
    }

    fun formatCompactSleepValue(minutes: Long): String {
        if (minutes <= 0L) return "0h"
        if (minutes < 60L) return "${minutes}m"
        val wholeHours = minutes / 60L
        val rem = minutes % 60L
        return if (rem == 0L) {
            "${wholeHours}h"
        } else {
            String.format(Locale.US, "%.1fh", minutes / 60.0)
        }
    }

    data class AxisScale(
        val minValue: Float,
        val maxValue: Float,
        val ticksTopToBottom: List<Float>,
        val labelsTopToBottom: List<String>
    )

    /**
     * Computes a 5-tick (4-interval) scale starting at 0 with clean integer step sizes.
     */
    fun computeZeroBased5TickScale(
        peakValue: Long,
        candidateSteps: List<Int>,
        formatLabel: (Int) -> String
    ): AxisScale {
        val safePeak = peakValue.coerceAtLeast(1L)
        val chosenStep = candidateSteps.firstOrNull { step -> 4L * step >= safePeak }
            ?: run {
                val baseStep = candidateSteps.lastOrNull()?.coerceAtLeast(1) ?: 10
                val raw = ((safePeak + 3) / 4).toInt()
                ((raw + baseStep - 1) / baseStep) * baseStep
            }
        val maxVal = chosenStep * 4
        val ticks = (4 downTo 0).map { (it * chosenStep).toFloat() }
        val labels = (4 downTo 0).map { formatLabel(it * chosenStep) }
        return AxisScale(
            minValue = 0f,
            maxValue = maxVal.toFloat(),
            ticksTopToBottom = ticks,
            labelsTopToBottom = labels
        )
    }

    /**
     * Computes a 5-tick (4-interval) time-of-day axis scale rounded to clean 30m/60m/90m/120m steps.
     */
    fun computeTimeWindow5TickScale(
        values: List<Int>,
        defaultMin: Int,
        defaultMax: Int,
        hardMin: Int,
        hardMax: Int
    ): AxisScale {
        if (values.isEmpty()) {
            val step = ((defaultMax - defaultMin) / 4).coerceAtLeast(30)
            val ticks = (0..4).map { (defaultMin + it * step).toFloat() }
            val labels = (0..4).map { formatCompactClockMinutes(defaultMin + it * step) }
            return AxisScale(defaultMin.toFloat(), (defaultMin + 4 * step).toFloat(), ticks, labels)
        }

        val rawMin = values.min()
        val rawMax = values.max()
        val candidateSteps = listOf(30, 60, 90, 120, 180)
        var selectedMin = defaultMin
        var selectedStep = 60

        for (step in candidateSteps) {
            val roundedDown = ((rawMin / step) * step).coerceIn(hardMin, hardMax)
            val spanTop = roundedDown + 4 * step
            if (spanTop >= rawMax && spanTop <= hardMax) {
                selectedMin = roundedDown
                selectedStep = step
                break
            } else if (step == candidateSteps.last()) {
                selectedMin = roundedDown.coerceAtMost((hardMax - 4 * step).coerceAtLeast(hardMin))
                selectedStep = step
            }
        }

        val ticks = (0..4).map { (selectedMin + it * selectedStep).toFloat() }
        val labels = (0..4).map { formatCompactClockMinutes(selectedMin + it * selectedStep) }
        return AxisScale(
            minValue = ticks.first(),
            maxValue = ticks.last(),
            ticksTopToBottom = ticks,
            labelsTopToBottom = labels
        )
    }

    /**
     * Resolves an ordered chronological list of YYYY-MM-DD date keys and a human-readable range subtitle
     * for the selected PeriodFilter and optional CustomDateRange.
     */
    fun resolveDateRange(
        period: PeriodFilter,
        customRange: CustomDateRange,
        existingDateKeys: List<String>,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<List<String>, String> {
        val dateFormat = SimpleDateFormat(DATE_PATTERN, Locale.getDefault())
        val shortFormat = SimpleDateFormat("MMM d", Locale.getDefault())

        val todayCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val yesterdayCal = (todayCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val startCal = (yesterdayCal.clone() as Calendar)
        val endCal = (yesterdayCal.clone() as Calendar)

        when (period) {
            PeriodFilter.THREE_DAYS -> {
                startCal.add(Calendar.DAY_OF_YEAR, -2)
            }
            PeriodFilter.THIS_WEEK -> {
                startCal.add(Calendar.DAY_OF_YEAR, -6)
            }
            PeriodFilter.TWO_WEEKS -> {
                startCal.add(Calendar.DAY_OF_YEAR, -13)
            }
            PeriodFilter.THIS_MONTH -> {
                startCal.add(Calendar.DAY_OF_YEAR, -29)
            }
            PeriodFilter.ALL_TIME -> {
                val yesterdayKey = dateFormat.format(yesterdayCal.time)
                val sorted = existingDateKeys.filter { it.isNotBlank() && it <= yesterdayKey }.sorted()
                val earliestMillis = sorted.firstOrNull()?.let { parseDateKeyMillis(it) }
                if (earliestMillis != null && earliestMillis <= endCal.timeInMillis) {
                    startCal.timeInMillis = earliestMillis
                } else {
                    startCal.add(Calendar.DAY_OF_YEAR, -29)
                }
            }
            PeriodFilter.CUSTOM -> {
                val nDays = customRange.lastNDays
                val parsedStart = customRange.startDateKey?.let { parseDateKeyMillis(it) }
                val parsedEnd = customRange.endDateKey?.let { parseDateKeyMillis(it) }
                when {
                    parsedStart != null && parsedEnd != null -> {
                        val minMillis = minOf(parsedStart, parsedEnd)
                        val maxMillis = maxOf(parsedStart, parsedEnd)
                        startCal.timeInMillis = minMillis
                        endCal.timeInMillis = maxMillis
                    }
                    nDays != null && nDays >= 1 -> {
                        val safeDays = nDays.coerceIn(1, 365)
                        startCal.add(Calendar.DAY_OF_YEAR, -(safeDays - 1))
                    }
                    else -> {
                        startCal.add(Calendar.DAY_OF_YEAR, -9) // Default 10-day custom view ending yesterday
                    }
                }
            }
        }

        val keys = mutableListOf<String>()
        val iterCal = (startCal.clone() as Calendar)
        var guard = 0
        while (!iterCal.after(endCal) && guard < 730) {
            keys.add(dateFormat.format(iterCal.time))
            iterCal.add(Calendar.DAY_OF_YEAR, 1)
            guard++
        }

        val startLabel = shortFormat.format(startCal.time)
        val endLabel = shortFormat.format(endCal.time)
        val subtitle = if (keys.size <= 1) {
            startLabel
        } else {
            "$startLabel – $endLabel (${keys.size} days)"
        }
        return keys to subtitle
    }

    /**
     * Computes linear regression trend direction across nullable series values.
     * Only non-null points participate in regression, preserving their chronological X positions.
     */
    fun computeTrend(
        values: List<Double?>,
        minChangeThreshold: Double,
        increasingLabel: String = "Increasing",
        decreasingLabel: String = "Decreasing",
        formatDelta: (Double) -> String
    ): TrendSummary {
        val points = values.mapIndexedNotNull { index, value ->
            value?.let { index.toDouble() to it }
        }
        if (points.size < 2) {
            return TrendSummary.steady("Log 2+ days to see pattern")
        }

        val meanX = points.sumOf { it.first } / points.size
        val meanY = points.sumOf { it.second } / points.size
        val numerator = points.sumOf { (x, y) -> (x - meanX) * (y - meanY) }
        val denominator = points.sumOf { (x, _) -> (x - meanX) * (x - meanX) }

        if (denominator <= 0.0001) {
            return TrendSummary.steady()
        }

        val slope = numerator / denominator
        val xSpan = (points.last().first - points.first().first).coerceAtLeast(1.0)
        val totalDelta = slope * xSpan

        return when {
            totalDelta >= minChangeThreshold -> {
                val deltaText = formatDelta(abs(totalDelta))
                TrendSummary(
                    direction = TrendDirection.INCREASING,
                    deltaValue = totalDelta,
                    badgeLabel = "$increasingLabel (+$deltaText)",
                    detailLabel = "Up by ~$deltaText over period"
                )
            }
            totalDelta <= -minChangeThreshold -> {
                val deltaText = formatDelta(abs(totalDelta))
                TrendSummary(
                    direction = TrendDirection.DECREASING,
                    deltaValue = totalDelta,
                    badgeLabel = "$decreasingLabel (-$deltaText)",
                    detailLabel = "Down by ~$deltaText over period"
                )
            }
            else -> TrendSummary.steady("Within ±${formatDelta(minChangeThreshold)} range")
        }
    }

    fun buildConsolidatedReport(
        period: PeriodFilter,
        customRange: CustomDateRange,
        sessions: List<ActivitySession>,
        summaries: List<DailySummary>,
        checklistTotalCount: Int,
        checklistCompletions: List<DailyChecklistCompletion>,
        nowMillis: Long = System.currentTimeMillis()
    ): ConsolidatedReport {
        val dateFormat = SimpleDateFormat(DATE_PATTERN, Locale.getDefault())
        val dayOfWeekFormat = SimpleDateFormat("EEE", Locale.getDefault())
        val shortDateFormat = SimpleDateFormat("M/d", Locale.getDefault())

        val allExistingDates = (sessions.map { it.dateKey } +
            summaries.map { it.dateKey } +
            checklistCompletions.map { it.dateKey }).distinct()

        val (dateList, rangeSubtitle) = resolveDateRange(
            period = period,
            customRange = customRange,
            existingDateKeys = allExistingDates,
            nowMillis = nowMillis
        )

        val todayKey = formatDateKey(nowMillis)
        val yesterdayKey = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }.let { formatDateKey(it.timeInMillis) }
        val summariesByDate = summaries.associateBy { it.dateKey }
        val sessionsByDate = sessions.groupBy { it.dateKey }
        val completionsByDate = checklistCompletions.groupBy { it.dateKey }

        // Global Maya Attack timeline scan from earliest tracked date up to today
        val earliestGlobalDateKey = allExistingDates
            .filter { it.isNotBlank() && it <= todayKey && parseDateKeyMillis(it) != null }
            .minOrNull()

        val streakByDate = mutableMapOf<String, Int>()
        var globalRunningStreak = 0
        var globalLongestStreak = 0
        var chantingRunningStreak = 0
        var chantingLongestStreak = 0
        var lectureRunningStreak = 0
        var lectureLongestStreak = 0
        var lastAttackKey: String? = null
        var totalAttacksAllTime = 0
        var attacksWithMissedChanting = 0
        var attacksWithMissedLecture = 0
        var attacksWithShortSleep = 0
        var attacksWithLoggedSleep = 0

        if (earliestGlobalDateKey != null) {
            val iterCal = Calendar.getInstance().apply {
                timeInMillis = parseDateKeyMillis(earliestGlobalDateKey) ?: nowMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val endCal = Calendar.getInstance().apply {
                timeInMillis = parseDateKeyMillis(todayKey) ?: nowMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            var guard = 0
            while (!iterCal.after(endCal) && guard < 3650) {
                val key = dateFormat.format(iterCal.time)
                val summary = summariesByDate[key]
                val isChantedMorning = summary?.chanted16Rounds == true
                val isLectureWatched = summary?.prabhupadaLectureWatched == true

                // Chanting and lecture streaks count completed days up through yesterday only
                if (key <= yesterdayKey) {
                    if (isChantedMorning) {
                        chantingRunningStreak++
                        if (chantingRunningStreak > chantingLongestStreak) {
                            chantingLongestStreak = chantingRunningStreak
                        }
                    } else {
                        chantingRunningStreak = 0
                    }

                    if (isLectureWatched) {
                        lectureRunningStreak++
                        if (lectureRunningStreak > lectureLongestStreak) {
                            lectureLongestStreak = lectureRunningStreak
                        }
                    } else {
                        lectureRunningStreak = 0
                    }
                }

                val isAttack = summary?.strongMayaAttack == true
                if (isAttack) {
                    totalAttacksAllTime++
                    lastAttackKey = key
                    globalRunningStreak = 0
                    streakByDate[key] = 0

                    if (!isChantedMorning) attacksWithMissedChanting++
                    if (summary?.prabhupadaLectureWatched != true) attacksWithMissedLecture++
                    val sleepForDay = sessionsByDate[key]
                        ?.filter { it.activityType == "SLEEP" }
                        ?.sumOf { it.durationMinutes } ?: 0L
                    if (sleepForDay > 0L) {
                        attacksWithLoggedSleep++
                        if (sleepForDay < 360L) {
                            attacksWithShortSleep++
                        }
                    }
                } else {
                    globalRunningStreak++
                    if (globalRunningStreak > globalLongestStreak) {
                        globalLongestStreak = globalRunningStreak
                    }
                    streakByDate[key] = globalRunningStreak
                }
                iterCal.add(Calendar.DAY_OF_YEAR, 1)
                guard++
            }
        }

        val dailyItems = dateList.map { dateStr ->
            val daySessions = sessionsByDate[dateStr] ?: emptyList()
            val sleepSessions = daySessions.filter { it.activityType == "SLEEP" }
            val napMins = sleepSessions
                .filter { it.subType == "NAP" || it.subType == "DAY_NAP" }
                .sumOf { it.durationMinutes }
            val nightMins = sleepSessions
                .filter { it.subType != "NAP" && it.subType != "DAY_NAP" }
                .sumOf { it.durationMinutes }
            val totalSleepMins = nightMins + napMins

            val readMins = daySessions
                .filter { it.activityType == "READING" }
                .sumOf { it.durationMinutes }

            val daySummary = summariesByDate[dateStr]
            val nightSleepSession = sleepSessions
                .filter { it.subType != "NAP" && it.subType != "DAY_NAP" }
                .maxByOrNull { it.endTimeMillis ?: it.startTimeMillis }

            val parsedBedMins = parseClockTimeMinutes(daySummary?.bedTimePreviousNight)
                ?: nightSleepSession?.let { extractClockMinutesFromMillis(it.startTimeMillis) }
            val bedtimeLinear = parsedBedMins?.let { toEveningLinearMinutes(it) }
            val bedtimeDisplay = bedtimeLinear?.let { formatClockMinutes(it) }

            val parsedWakeMins = parseClockTimeMinutes(daySummary?.wakeUpTime)
                ?: nightSleepSession?.endTimeMillis?.let { extractClockMinutesFromMillis(it) }
            val wakeDisplay = parsedWakeMins?.let { formatClockMinutes(it) }

            val completedCount = completionsByDate[dateStr]
                ?.count { it.isCompleted }
                ?.coerceAtMost(checklistTotalCount.coerceAtLeast(0)) ?: 0
            val checklistPct = if (checklistTotalCount > 0) {
                ((completedCount.toDouble() / checklistTotalCount) * 100.0).roundToInt().coerceIn(0, 100)
            } else {
                0
            }

            val parsedDate = try {
                dateFormat.parse(dateStr)
            } catch (_: Exception) {
                null
            }
            val dowLabel = parsedDate?.let { dayOfWeekFormat.format(it) } ?: dateStr
            val compactDate = parsedDate?.let { shortDateFormat.format(it) } ?: dateStr

            DayReportItem(
                dateKey = dateStr,
                displayLabel = dowLabel,
                sleepMinutes = totalSleepMins,
                readingMinutes = readMins,
                lectureWatched = daySummary?.prabhupadaLectureWatched ?: false,
                chanted16Rounds = daySummary?.chanted16Rounds ?: false,
                strongMayaAttack = daySummary?.strongMayaAttack ?: false,
                shortDateLabel = compactDate,
                nightSleepMinutes = nightMins,
                napMinutes = napMins,
                bedtimeEveningMinutes = bedtimeLinear,
                bedtimeDisplay = bedtimeDisplay,
                wakeTimeMinutes = parsedWakeMins,
                wakeTimeDisplay = wakeDisplay,
                checklistCompletedCount = completedCount,
                checklistTotalCount = checklistTotalCount,
                checklistPercent = checklistPct,
                mayaCleanStreakDays = streakByDate[dateStr] ?: 0
            )
        }

        val totalSleepMins = dailyItems.sumOf { it.sleepMinutes }
        val totalNightSleepMins = dailyItems.sumOf { it.nightSleepMinutes }
        val totalNapMins = dailyItems.sumOf { it.napMinutes }
        val totalReadMins = dailyItems.sumOf { it.readingMinutes }
        val daysCount = dailyItems.size.coerceAtLeast(1)

        val lectureDays = dailyItems.count { it.lectureWatched }
        val chantedDays = dailyItems.count { it.chanted16Rounds }
        val mayaDays = dailyItems.count { it.strongMayaAttack }
        val loggedSleepDays = dailyItems.count { it.sleepMinutes > 0 }

        val avgSleep = if (loggedSleepDays > 0) totalSleepMins.toDouble() / loggedSleepDays else 0.0
        val avgNight = if (loggedSleepDays > 0) totalNightSleepMins.toDouble() / loggedSleepDays else 0.0
        val avgNap = if (loggedSleepDays > 0) totalNapMins.toDouble() / loggedSleepDays else 0.0
        val avgRead = totalReadMins.toDouble() / daysCount
        val consistency = ((lectureDays.toDouble() / daysCount) * 100).toInt()
        val chantedConsistency = ((chantedDays.toDouble() / daysCount) * 100).toInt()

        val firstActiveIndex = dailyItems.indexOfFirst { item ->
            item.sleepMinutes > 0 ||
                item.readingMinutes > 0 ||
                item.lectureWatched ||
                item.chanted16Rounds ||
                item.strongMayaAttack ||
                item.checklistCompletedCount > 0 ||
                item.bedtimeEveningMinutes != null ||
                item.wakeTimeMinutes != null
        }

        // Sleep duration trend evaluates days where sleep was logged
        val sleepTrend = computeTrend(
            values = dailyItems.map { if (it.sleepMinutes > 0) it.sleepMinutes.toDouble() else null },
            minChangeThreshold = 15.0,
            formatDelta = { TimerHelpers.formatMinutes(it.roundToInt().toLong()) }
        )

        // Reading trend evaluates days starting from the user's first active day in the window
        val readingSeries = dailyItems.mapIndexed { idx, item ->
            if (firstActiveIndex in 0..idx) item.readingMinutes.toDouble() else null
        }
        val readingTrend = computeTrend(
            values = readingSeries,
            minChangeThreshold = 5.0,
            formatDelta = { "${it.roundToInt()}m" }
        )

        // Bedtime & Wake-up trends ("Later" when linear clock value increases, "Earlier" when it decreases)
        val bedtimeTrend = computeTrend(
            values = dailyItems.map { it.bedtimeEveningMinutes?.toDouble() },
            minChangeThreshold = 15.0,
            increasingLabel = "Later",
            decreasingLabel = "Earlier",
            formatDelta = { TimerHelpers.formatMinutes(it.roundToInt().toLong()) }
        )

        val wakeTimeTrend = computeTrend(
            values = dailyItems.map { it.wakeTimeMinutes?.toDouble() },
            minChangeThreshold = 15.0,
            increasingLabel = "Later",
            decreasingLabel = "Earlier",
            formatDelta = { TimerHelpers.formatMinutes(it.roundToInt().toLong()) }
        )

        val checklistSeries = dailyItems.mapIndexed { idx, item ->
            if (checklistTotalCount > 0 && firstActiveIndex in 0..idx) {
                item.checklistPercent.toDouble()
            } else {
                null
            }
        }
        val checklistTrend = computeTrend(
            values = checklistSeries,
            minChangeThreshold = 8.0,
            formatDelta = { "${it.roundToInt()}%" }
        )
        val avgChecklistPct = if (checklistTotalCount > 0) {
            (dailyItems.sumOf { it.checklistPercent }.toDouble() / daysCount).roundToInt()
        } else {
            0
        }

        // Maya Attack trend across tracked days in the window
        val mayaSeries = dailyItems.map { item ->
            if (streakByDate.containsKey(item.dateKey)) item.mayaCleanStreakDays.toDouble() else null
        }
        val mayaTrend = computeTrend(
            values = mayaSeries,
            minChangeThreshold = 1.0,
            increasingLabel = "Stronger",
            decreasingLabel = "Reset",
            formatDelta = { "${it.roundToInt()}d" }
        )

        val chantingSeries = dailyItems.mapIndexed { idx, item ->
            if (firstActiveIndex in 0..idx) {
                if (item.chanted16Rounds) 100.0 else 0.0
            } else {
                null
            }
        }
        val chantingTrend = computeTrend(
            values = chantingSeries,
            minChangeThreshold = 8.0,
            formatDelta = { "${it.roundToInt()}%" }
        )

        val lectureSeries = dailyItems.mapIndexed { idx, item ->
            if (firstActiveIndex in 0..idx) {
                if (item.lectureWatched) 100.0 else 0.0
            } else {
                null
            }
        }
        val lectureTrend = computeTrend(
            values = lectureSeries,
            minChangeThreshold = 8.0,
            formatDelta = { "${it.roundToInt()}%" }
        )

        val daysSinceLastAttack = lastAttackKey?.let { daysBetweenDateKeys(it, todayKey) }
        val (lastAttackDisplay, lastAttackShortDisplay) = if (lastAttackKey != null) {
            formatMayaAttackDateLabels(lastAttackKey, todayKey)
        } else {
            "None yet" to "None"
        }
        val cleanDaysInPeriod = (daysCount - mayaDays).coerceAtLeast(0)
        val cleanRatePercentInPeriod = ((cleanDaysInPeriod.toDouble() / daysCount) * 100.0).roundToInt().coerceIn(0, 100)

        val mayaInsights = MayaAttackInsights(
            daysSinceLastAttack = daysSinceLastAttack,
            lastAttackDateKey = lastAttackKey,
            lastAttackDisplay = lastAttackDisplay,
            lastAttackShortDisplay = lastAttackShortDisplay,
            currentCleanStreakDays = globalRunningStreak,
            longestCleanStreakDays = globalLongestStreak,
            totalAttacksAllTime = totalAttacksAllTime,
            attacksInPeriod = mayaDays,
            cleanRatePercentInPeriod = cleanRatePercentInPeriod,
            attacksWithMissedChanting = attacksWithMissedChanting,
            attacksWithMissedLecture = attacksWithMissedLecture,
            attacksWithShortSleep = attacksWithShortSleep,
            attacksWithLoggedSleep = attacksWithLoggedSleep
        )

        return ConsolidatedReport(
            period = period,
            averageSleepMinutes = avgSleep,
            totalSleepMinutes = totalSleepMins,
            averageReadingMinutes = avgRead,
            totalReadingMinutes = totalReadMins,
            lectureWatchedDays = lectureDays,
            chanted16RoundsDays = chantedDays,
            mayaAttackDays = mayaDays,
            totalDays = daysCount,
            loggedSleepDays = loggedSleepDays,
            consistencyPercentage = consistency,
            chantedConsistencyPercentage = chantedConsistency,
            dailyItems = dailyItems,
            rangeSubtitle = rangeSubtitle,
            averageNightSleepMinutes = avgNight,
            averageNapMinutes = avgNap,
            averageChecklistPercent = avgChecklistPct,
            sleepTrend = sleepTrend,
            readingTrend = readingTrend,
            bedtimeTrend = bedtimeTrend,
            wakeTimeTrend = wakeTimeTrend,
            checklistTrend = checklistTrend,
            mayaTrend = mayaTrend,
            chantingTrend = chantingTrend,
            currentChantingStreakDays = chantingRunningStreak,
            longestChantingStreakDays = chantingLongestStreak,
            lectureTrend = lectureTrend,
            currentLectureStreakDays = lectureRunningStreak,
            longestLectureStreakDays = lectureLongestStreak,
            mayaInsights = mayaInsights
        )
    }
}
