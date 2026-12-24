package com.example.ui.viewmodel

import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.auth.AuthManager
import com.example.data.awareness.AwarenessPreferences
import com.example.data.awareness.InterruptedSession
import com.example.data.awareness.LecturePlaylistItem
import com.example.data.awareness.NapAlarmController
import com.example.data.awareness.NapAlarmState
import com.example.data.awareness.NotificationHelper
import com.example.data.awareness.SmartAwarenessScheduler
import com.example.data.firestore.SyncStatus
import com.example.data.model.ActivitySession
import com.example.data.model.AppThemeMode
import com.example.data.model.BookEntity
import com.example.data.model.BookStatus
import com.example.data.model.ChecklistEntry
import com.example.data.model.ChecklistItem
import com.example.data.model.ConsolidatedShareField
import com.example.data.model.DailyChecklistCompletion
import com.example.data.model.DailyShareField
import com.example.data.model.DailySummary
import com.example.data.model.ActivityPriorityOrder
import com.example.data.model.HomeClockSettings
import com.example.data.model.PriorityExcludedItems
import com.example.data.model.PriorityItemKey
import com.example.data.model.PrioritySkipRule
import com.example.data.model.PrioritySkipRules
import com.example.data.model.QuickPulsePosition
import com.example.data.model.SectionType
import com.example.data.model.SubScreenAlignment
import com.example.data.model.SubScreenKey
import com.example.data.prefs.LayoutPreferences
import com.example.data.repository.TrackerRepository
import com.example.ui.components.TimerHelpers
import com.example.util.PlaylistSourceHelper
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class PeriodFilter(val label: String, val shortLabel: String) {
    THREE_DAYS("3 Days", "3D"),
    THIS_WEEK("1 Week", "1W"),
    TWO_WEEKS("2 Weeks", "2W"),
    THIS_MONTH("1 Month", "1M"),
    ALL_TIME("All-Time", "All"),
    CUSTOM("Custom", "Custom")
}

sealed class PriorityChoiceOption {
    data object Chanting : PriorityChoiceOption()
    data class Reading(
        val todayReadingMinutes: Long,
        val targetReadingMinutes: Long
    ) : PriorityChoiceOption()
    data object Lecture : PriorityChoiceOption()
    data class TodoItem(
        val itemId: Long,
        val title: String
    ) : PriorityChoiceOption()
}

sealed class QuickPulsePriorityAction {
    data object OpenChanting : QuickPulsePriorityAction()
    data object OpenReading : QuickPulsePriorityAction()
    data object OpenLecture : QuickPulsePriorityAction()
    data class ChooseReadingOrLecture(
        val todayReadingMinutes: Long,
        val targetReadingMinutes: Long
    ) : QuickPulsePriorityAction()
    data class ChoosePriorityOptions(
        val options: List<PriorityChoiceOption>
    ) : QuickPulsePriorityAction()
    data object OpenDailyTodo : QuickPulsePriorityAction()
    data object OnlyCurrentRemaining : QuickPulsePriorityAction()
    data object AllCompleted : QuickPulsePriorityAction()
}

data class QuickPulsePriorityResolution(
    val action: QuickPulsePriorityAction,
    val visitedScreens: Set<SubScreenKey>,
    val highlightedTodoItemId: Long? = null
)

data class DayReportItem(
    val dateKey: String,
    val displayLabel: String,
    val sleepMinutes: Long,
    val readingMinutes: Long,
    val lectureWatched: Boolean,
    val chanted16Rounds: Boolean = false,
    val strongMayaAttack: Boolean = false,
    val shortDateLabel: String = "",
    val nightSleepMinutes: Long = sleepMinutes,
    val napMinutes: Long = 0L,
    val bedtimeEveningMinutes: Int? = null,
    val bedtimeDisplay: String? = null,
    val wakeTimeMinutes: Int? = null,
    val wakeTimeDisplay: String? = null,
    val checklistCompletedCount: Int = 0,
    val checklistTotalCount: Int = 0,
    val checklistPercent: Int = 0,
    val mayaCleanStreakDays: Int = 0
)

data class MayaAttackInsights(
    val daysSinceLastAttack: Int? = null,
    val lastAttackDateKey: String? = null,
    val lastAttackDisplay: String = "None yet",
    val lastAttackShortDisplay: String = "None",
    val currentCleanStreakDays: Int = 0,
    val longestCleanStreakDays: Int = 0,
    val totalAttacksAllTime: Int = 0,
    val attacksInPeriod: Int = 0,
    val cleanRatePercentInPeriod: Int = 100,
    val attacksWithMissedChanting: Int = 0,
    val attacksWithMissedLecture: Int = 0,
    val attacksWithShortSleep: Int = 0,
    val attacksWithLoggedSleep: Int = 0
)

data class ConsolidatedReport(
    val period: PeriodFilter,
    val averageSleepMinutes: Double,
    val totalSleepMinutes: Long,
    val averageReadingMinutes: Double,
    val totalReadingMinutes: Long,
    val lectureWatchedDays: Int,
    val chanted16RoundsDays: Int = 0,
    val mayaAttackDays: Int = 0,
    val totalDays: Int,
    val loggedSleepDays: Int = 0,
    val consistencyPercentage: Int,
    val chantedConsistencyPercentage: Int = 0,
    val dailyItems: List<DayReportItem>,
    val rangeSubtitle: String = period.label,
    val averageNightSleepMinutes: Double = 0.0,
    val averageNapMinutes: Double = 0.0,
    val averageChecklistPercent: Int = 0,
    val sleepTrend: TrendSummary = TrendSummary.steady(),
    val readingTrend: TrendSummary = TrendSummary.steady(),
    val bedtimeTrend: TrendSummary = TrendSummary.steady(),
    val wakeTimeTrend: TrendSummary = TrendSummary.steady(),
    val checklistTrend: TrendSummary = TrendSummary.steady(),
    val mayaTrend: TrendSummary = TrendSummary.steady(),
    val chantingTrend: TrendSummary = TrendSummary.steady(),
    val currentChantingStreakDays: Int = 0,
    val longestChantingStreakDays: Int = 0,
    val lectureTrend: TrendSummary = TrendSummary.steady(),
    val currentLectureStreakDays: Int = 0,
    val longestLectureStreakDays: Int = 0,
    val mayaInsights: MayaAttackInsights = MayaAttackInsights()
)

class DailyTrackerViewModel(
    private val repository: TrackerRepository,
    private val layoutPreferences: LayoutPreferences? = null,
    private val authManager: AuthManager? = null,
    private val awarenessPreferences: AwarenessPreferences? = null,
    private val appContext: Context? = null
) : ViewModel() {

    val currentUser: StateFlow<FirebaseUser?> = authManager?.currentUser
        ?: MutableStateFlow(null)

    val syncStatus: StateFlow<SyncStatus> = repository.firestoreSync?.syncStatus
        ?: MutableStateFlow(SyncStatus.IDLE)

    val lastSyncTimeMillis: StateFlow<Long?> = repository.firestoreSync?.lastSyncTimeMillis
        ?: MutableStateFlow(null)

    fun signInWithGoogle(activityContext: Context, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            if (authManager == null) {
                onResult(false, "Authentication manager not initialized")
                return@launch
            }
            val result = authManager.signInWithGoogle(activityContext)
            result.fold(
                onSuccess = { user ->
                    onResult(true, null)
                },
                onFailure = { error ->
                    onResult(false, error.message ?: "Sign-in failed")
                }
            )
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authManager?.signOut()
        }
    }

    fun triggerManualSync() {
        viewModelScope.launch {
            val user = currentUser.value ?: return@launch
            repository.firestoreSync?.manualSyncNow(user.uid)
        }
    }

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val displayDateFormat = SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault())
    private val dayOfWeekFormat = SimpleDateFormat("EEE", Locale.getDefault())

    private val _interruptedReadingSession = MutableStateFlow(
        awarenessPreferences?.getInterruptedSession()?.takeIf { it.activityType == "READING" }
    )
    val interruptedReadingSession: StateFlow<InterruptedSession?> = _interruptedReadingSession.asStateFlow()

    private val _napAlarmState = MutableStateFlow(
        awarenessPreferences?.getNapAlarmState() ?: NapAlarmState()
    )
    val napAlarmState: StateFlow<NapAlarmState> = _napAlarmState.asStateFlow()

    private val awarenessPrefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        refreshCallInterruptionState()
        refreshNapAlarmState()
    }

    fun refreshCallInterruptionState() {
        _interruptedReadingSession.value =
            awarenessPreferences?.getInterruptedSession()?.takeIf { it.activityType == "READING" }
    }

    fun refreshNapAlarmState() {
        _napAlarmState.value = awarenessPreferences?.getNapAlarmState() ?: NapAlarmState()
    }

    private val _sectionOrder = MutableStateFlow(
        layoutPreferences?.getSectionOrder() ?: SectionType.DEFAULT_ORDER
    )
    val sectionOrder: StateFlow<List<SectionType>> = _sectionOrder.asStateFlow()

    private val _dailyShareFields = MutableStateFlow(
        layoutPreferences?.getDailyShareFields() ?: DailyShareField.entries.toSet()
    )
    val dailyShareFields: StateFlow<Set<DailyShareField>> = _dailyShareFields.asStateFlow()

    private val _consolidatedShareFields = MutableStateFlow(
        layoutPreferences?.getConsolidatedShareFields() ?: ConsolidatedShareField.entries.toSet()
    )
    val consolidatedShareFields: StateFlow<Set<ConsolidatedShareField>> = _consolidatedShareFields.asStateFlow()

    fun toggleDailyShareField(field: DailyShareField) {
        val current = _dailyShareFields.value
        val updated = if (field in current) current - field else current + field
        _dailyShareFields.value = updated
        layoutPreferences?.saveDailyShareFields(updated)
    }

    fun toggleConsolidatedShareField(field: ConsolidatedShareField) {
        val current = _consolidatedShareFields.value
        val updated = if (field in current) current - field else current + field
        _consolidatedShareFields.value = updated
        layoutPreferences?.saveConsolidatedShareFields(updated)
    }

    private val _dailyShareHeader = MutableStateFlow(
        layoutPreferences?.getDailyShareHeader().orEmpty()
    )
    val dailyShareHeader: StateFlow<String> = _dailyShareHeader.asStateFlow()

    private val _dailyShareFooter = MutableStateFlow(
        layoutPreferences?.getDailyShareFooter().orEmpty()
    )
    val dailyShareFooter: StateFlow<String> = _dailyShareFooter.asStateFlow()

    private val _dailyIncludeAppFooter = MutableStateFlow(
        layoutPreferences?.isDailyAppFooterIncluded() ?: true
    )
    val dailyIncludeAppFooter: StateFlow<Boolean> = _dailyIncludeAppFooter.asStateFlow()

    private val _consolidatedShareHeader = MutableStateFlow(
        layoutPreferences?.getConsolidatedShareHeader().orEmpty()
    )
    val consolidatedShareHeader: StateFlow<String> = _consolidatedShareHeader.asStateFlow()

    private val _consolidatedShareFooter = MutableStateFlow(
        layoutPreferences?.getConsolidatedShareFooter().orEmpty()
    )
    val consolidatedShareFooter: StateFlow<String> = _consolidatedShareFooter.asStateFlow()

    private val _consolidatedIncludeAppFooter = MutableStateFlow(
        layoutPreferences?.isConsolidatedAppFooterIncluded() ?: true
    )
    val consolidatedIncludeAppFooter: StateFlow<Boolean> = _consolidatedIncludeAppFooter.asStateFlow()

    fun updateDailyShareHeader(header: String) {
        _dailyShareHeader.value = header
        layoutPreferences?.saveDailyShareHeader(header)
    }

    fun updateDailyShareFooter(footer: String) {
        _dailyShareFooter.value = footer
        layoutPreferences?.saveDailyShareFooter(footer)
    }

    fun setDailyIncludeAppFooter(included: Boolean) {
        _dailyIncludeAppFooter.value = included
        layoutPreferences?.saveDailyAppFooterIncluded(included)
    }

    fun updateConsolidatedShareHeader(header: String) {
        _consolidatedShareHeader.value = header
        layoutPreferences?.saveConsolidatedShareHeader(header)
    }

    fun updateConsolidatedShareFooter(footer: String) {
        _consolidatedShareFooter.value = footer
        layoutPreferences?.saveConsolidatedShareFooter(footer)
    }

    fun setConsolidatedIncludeAppFooter(included: Boolean) {
        _consolidatedIncludeAppFooter.value = included
        layoutPreferences?.saveConsolidatedAppFooterIncluded(included)
    }

    private val _quickPulsePosition = MutableStateFlow(
        layoutPreferences?.getQuickPulsePosition() ?: QuickPulsePosition.DEFAULT
    )
    val quickPulsePosition: StateFlow<QuickPulsePosition> = _quickPulsePosition.asStateFlow()

    fun cycleQuickPulsePosition() {
        val next = _quickPulsePosition.value.next()
        _quickPulsePosition.value = next
        layoutPreferences?.saveQuickPulsePosition(next)
    }

    private val _subScreenAlignments = MutableStateFlow(
        SubScreenKey.entries.associateWith { screen ->
            layoutPreferences?.getSubScreenAlignment(screen) ?: SubScreenAlignment.DEFAULT
        }
    )
    val subScreenAlignments: StateFlow<Map<SubScreenKey, SubScreenAlignment>> = _subScreenAlignments.asStateFlow()

    fun cycleSubScreenAlignment(screen: SubScreenKey) {
        val current = _subScreenAlignments.value[screen] ?: SubScreenAlignment.DEFAULT
        val next = current.next()
        _subScreenAlignments.value = _subScreenAlignments.value + (screen to next)
        layoutPreferences?.saveSubScreenAlignment(screen, next)
    }

    private val _themeMode = MutableStateFlow(
        layoutPreferences?.getAppThemeMode() ?: AppThemeMode.DEFAULT
    )
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: AppThemeMode) {
        _themeMode.value = mode
        layoutPreferences?.saveAppThemeMode(mode)
    }

    private val _homeClockSettings = MutableStateFlow(
        layoutPreferences?.getHomeClockSettings() ?: HomeClockSettings()
    )
    val homeClockSettings: StateFlow<HomeClockSettings> = _homeClockSettings.asStateFlow()

    fun setHomeClockEnabled(enabled: Boolean) {
        val updated = _homeClockSettings.value.copy(isEnabled = enabled)
        _homeClockSettings.value = updated
        layoutPreferences?.saveHomeClockSettings(updated)
    }

    fun setHomeClockShowSeconds(showSeconds: Boolean) {
        val updated = _homeClockSettings.value.copy(showSeconds = showSeconds)
        _homeClockSettings.value = updated
        layoutPreferences?.saveHomeClockSettings(updated)
    }

    fun setHomeClockCustomColor(colorArgb: Int?) {
        val updated = _homeClockSettings.value.copy(customColorArgb = colorArgb)
        _homeClockSettings.value = updated
        layoutPreferences?.saveHomeClockSettings(updated)
    }

    fun setHomeClockFontScale(fontScale: Float) {
        val clamped = HomeClockSettings.clampFontScale(fontScale)
        val rounded = kotlin.math.round(clamped * 100f) / 100f
        val updated = _homeClockSettings.value.copy(fontScale = rounded)
        _homeClockSettings.value = updated
        layoutPreferences?.saveHomeClockSettings(updated)
    }

    fun resetHomeClockSettings() {
        val defaults = HomeClockSettings()
        _homeClockSettings.value = defaults
        layoutPreferences?.saveHomeClockSettings(defaults)
    }

    private val _isHomeMoonPhaseEnabled = MutableStateFlow(
        layoutPreferences?.isHomeMoonPhaseEnabled() ?: true
    )
    val isHomeMoonPhaseEnabled: StateFlow<Boolean> = _isHomeMoonPhaseEnabled.asStateFlow()

    fun setHomeMoonPhaseEnabled(enabled: Boolean) {
        _isHomeMoonPhaseEnabled.value = enabled
        layoutPreferences?.saveHomeMoonPhaseEnabled(enabled)
    }

    fun toggleHomeMoonPhaseEnabled() {
        setHomeMoonPhaseEnabled(!_isHomeMoonPhaseEnabled.value)
    }

    private val _readingDimBrightness = MutableStateFlow(
        layoutPreferences?.getReadingDimBrightness() ?: LayoutPreferences.DEFAULT_READING_DIM_BRIGHTNESS
    )
    val readingDimBrightness: StateFlow<Float> = _readingDimBrightness.asStateFlow()

    fun setReadingDimBrightness(brightness: Float) {
        val clamped = brightness.coerceIn(
            LayoutPreferences.MIN_READING_DIM_BRIGHTNESS,
            LayoutPreferences.MAX_READING_DIM_BRIGHTNESS
        )
        val rounded = kotlin.math.round(clamped * 100f) / 100f
        _readingDimBrightness.value = rounded
        layoutPreferences?.saveReadingDimBrightness(rounded)
    }

    private val _rawPriorityTiers = MutableStateFlow<List<List<PriorityItemKey>>?>(
        layoutPreferences?.getActivityPriorityTiers()
    )

    private val _rawExcludedPriorityItems = MutableStateFlow<Set<PriorityItemKey>>(
        layoutPreferences?.getExcludedPriorityItems() ?: emptySet()
    )

    private fun currentNormalizedExcludedPriorityItems(
        activeTodoIds: List<Long> = allChecklistItems.value.map { it.id }
    ): Set<PriorityItemKey> {
        return PriorityExcludedItems.normalize(_rawExcludedPriorityItems.value, activeTodoIds)
    }

    private fun currentNormalizedPriorityTiers(
        activeTodoIds: List<Long> = allChecklistItems.value.map { it.id },
        excludedItems: Set<PriorityItemKey> = currentNormalizedExcludedPriorityItems(activeTodoIds)
    ): List<List<PriorityItemKey>> {
        val base = _rawPriorityTiers.value ?: ActivityPriorityOrder.defaultTiers(activeTodoIds)
        return ActivityPriorityOrder.normalizeTiers(base, activeTodoIds, excludedItems)
    }

    private fun savePriorityTiers(tiers: List<List<PriorityItemKey>>) {
        val activeIds = allChecklistItems.value.map { it.id }
        val excluded = currentNormalizedExcludedPriorityItems(activeIds)
        val normalized = ActivityPriorityOrder.normalizeTiers(tiers, activeIds, excluded)
        _rawPriorityTiers.value = normalized
        layoutPreferences?.saveActivityPriorityTiers(normalized)
    }

    fun movePriorityItemUp(key: PriorityItemKey) {
        savePriorityTiers(ActivityPriorityOrder.moveItemUp(currentNormalizedPriorityTiers(), key))
    }

    fun movePriorityItemDown(key: PriorityItemKey) {
        savePriorityTiers(ActivityPriorityOrder.moveItemDown(currentNormalizedPriorityTiers(), key))
    }

    fun togglePriorityTieWithAbove(key: PriorityItemKey) {
        savePriorityTiers(ActivityPriorityOrder.toggleTieWithAbove(currentNormalizedPriorityTiers(), key))
    }

    private val _rawPrioritySkipRules = MutableStateFlow<Map<PriorityItemKey, PrioritySkipRule>?>(
        layoutPreferences?.getPrioritySkipRules()
    )

    private fun currentNormalizedPrioritySkipRules(
        activeTodoIds: List<Long> = allChecklistItems.value.map { it.id }
    ): Map<PriorityItemKey, PrioritySkipRule> {
        return PrioritySkipRules.normalize(_rawPrioritySkipRules.value, activeTodoIds)
    }

    fun updatePrioritySkipRule(key: PriorityItemKey, rule: PrioritySkipRule) {
        val activeIds = allChecklistItems.value.map { it.id }
        val updated = currentNormalizedPrioritySkipRules(activeIds).toMutableMap()
        updated[key] = rule.copy(cutoffMinutesOfDay = rule.clampedMinutesOfDay)
        val normalized = PrioritySkipRules.normalize(updated, activeIds)
        _rawPrioritySkipRules.value = normalized
        layoutPreferences?.savePrioritySkipRules(normalized)
    }

    fun setPriorityItemIncluded(key: PriorityItemKey, included: Boolean) {
        val activeIds = allChecklistItems.value.map { it.id }
        val currentExcluded = currentNormalizedExcludedPriorityItems(activeIds)
        val updatedExcluded = if (included) currentExcluded - key else currentExcluded + key
        val normalizedExcluded = PriorityExcludedItems.normalize(updatedExcluded, activeIds)
        _rawExcludedPriorityItems.value = normalizedExcluded
        layoutPreferences?.saveExcludedPriorityItems(normalizedExcluded)

        val currentBase = _rawPriorityTiers.value ?: ActivityPriorityOrder.defaultTiers(activeIds)
        val updatedTiers = if (included && currentBase.flatten().none { it == key }) {
            currentBase + listOf(listOf(key))
        } else {
            currentBase
        }
        val normalizedTiers = ActivityPriorityOrder.normalizeTiers(updatedTiers, activeIds, normalizedExcluded)
        _rawPriorityTiers.value = normalizedTiers
        layoutPreferences?.saveActivityPriorityTiers(normalizedTiers)
    }

    fun updatePriorityItemSettings(
        key: PriorityItemKey,
        includedInPriority: Boolean,
        skipRule: PrioritySkipRule
    ) {
        setPriorityItemIncluded(key, includedInPriority)
        if (includedInPriority) {
            updatePrioritySkipRule(key, skipRule)
        }
    }

    fun restorePriorityItem(key: PriorityItemKey) {
        setPriorityItemIncluded(key, included = true)
    }

    fun resetActivityPriorityTiers() {
        _rawPriorityTiers.value = null
        _rawPrioritySkipRules.value = null
        _rawExcludedPriorityItems.value = emptySet()
        layoutPreferences?.clearActivityPriorityTiers()
        layoutPreferences?.clearPrioritySkipRules()
        layoutPreferences?.clearExcludedPriorityItems()
    }

    private val _dismissedMissedSleepDates = MutableStateFlow(
        layoutPreferences?.getDismissedMissedSleepDates() ?: emptySet()
    )
    val dismissedMissedSleepDates: StateFlow<Set<String>> = _dismissedMissedSleepDates.asStateFlow()

    fun dismissMissedSleepDate(dateKey: String) {
        val clean = dateKey.trim()
        if (clean.isEmpty()) return
        _dismissedMissedSleepDates.value = _dismissedMissedSleepDates.value + clean
        layoutPreferences?.dismissMissedSleepDate(clean)
    }

    fun dismissAllMissedSleepDates(dateKeys: Collection<String>) {
        val cleaned = dateKeys.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return
        _dismissedMissedSleepDates.value = _dismissedMissedSleepDates.value + cleaned
        layoutPreferences?.dismissMissedSleepDates(cleaned)
    }

    fun resolveShareDisplayName(overrideUserName: String? = null): String? {
        if (!overrideUserName.isNullOrBlank()) return overrideUserName.trim()
        val user = currentUser.value ?: return null
        val display = user.displayName?.trim().takeIf { !it.isNullOrBlank() }
        if (display != null) return display
        return user.email?.substringBefore("@")?.trim().takeIf { !it.isNullOrBlank() }
    }

    fun moveSection(fromIndex: Int, toIndex: Int) {
        val current = _sectionOrder.value.toMutableList()
        if (fromIndex in current.indices && toIndex in current.indices && fromIndex != toIndex) {
            val previousShareIndex = current.indexOf(SectionType.SHARE)
            val item = current.removeAt(fromIndex)
            current.add(toIndex, item)
            val newShareIndex = current.indexOf(SectionType.SHARE)
            val shareTouched = item == SectionType.SHARE || newShareIndex != previousShareIndex
            val manualFlag = when {
                shareTouched && current.lastOrNull() != SectionType.SHARE -> true
                item == SectionType.SHARE && current.lastOrNull() == SectionType.SHARE -> false
                shareTouched -> true
                else -> null
            }
            _sectionOrder.value = current
            layoutPreferences?.saveSectionOrder(current, shareManuallyMoved = manualFlag)
        }
    }

    fun setSectionOrder(newOrder: List<SectionType>) {
        val cleaned = newOrder.filter { it != SectionType.SHEETS }.distinct()
        _sectionOrder.value = cleaned
        val shareMovedFromBottom = cleaned.lastOrNull() != SectionType.SHARE
        layoutPreferences?.saveSectionOrder(
            order = cleaned,
            shareManuallyMoved = shareMovedFromBottom
        )
    }

    fun resetSectionOrder() {
        val defaultList = layoutPreferences?.resetToDefault() ?: SectionType.DEFAULT_ORDER
        _sectionOrder.value = defaultList
    }

    // Lecture YouTube Playlist Sequence Tracking (supports multiple playlists)
    private val initialPlaylists = awarenessPreferences?.getLecturePlaylists() ?: emptyList()
    private val initialActivePlaylist = initialPlaylists.find {
        it.playlistId == awarenessPreferences?.activeLecturePlaylistId
    } ?: initialPlaylists.firstOrNull()

    private val _lecturePlaylists = MutableStateFlow(initialPlaylists)
    val lecturePlaylists: StateFlow<List<LecturePlaylistItem>> = _lecturePlaylists.asStateFlow()

    private val _lecturePlaylistUrl = MutableStateFlow(initialActivePlaylist?.url ?: awarenessPreferences?.lecturePlaylistUrl)
    val lecturePlaylistUrl: StateFlow<String?> = _lecturePlaylistUrl.asStateFlow()

    private val _lecturePlaylistId = MutableStateFlow(initialActivePlaylist?.playlistId ?: awarenessPreferences?.lecturePlaylistId)
    val lecturePlaylistId: StateFlow<String?> = _lecturePlaylistId.asStateFlow()

    private val _lecturePlaylistTitle = MutableStateFlow(initialActivePlaylist?.title ?: awarenessPreferences?.lecturePlaylistTitle)
    val lecturePlaylistTitle: StateFlow<String?> = _lecturePlaylistTitle.asStateFlow()

    private val _lectureCurrentVideoIndex = MutableStateFlow(initialActivePlaylist?.currentVideoIndex ?: awarenessPreferences?.lectureCurrentVideoIndex ?: 1)
    val lectureCurrentVideoIndex: StateFlow<Int> = _lectureCurrentVideoIndex.asStateFlow()

    private val _lectureCurrentVideoId = MutableStateFlow(initialActivePlaylist?.currentVideoId ?: awarenessPreferences?.lectureCurrentVideoId)
    val lectureCurrentVideoId: StateFlow<String?> = _lectureCurrentVideoId.asStateFlow()

    private val _lectureCurrentVideoTitle = MutableStateFlow(initialActivePlaylist?.currentVideoTitle ?: awarenessPreferences?.lectureCurrentVideoTitle)
    val lectureCurrentVideoTitle: StateFlow<String?> = _lectureCurrentVideoTitle.asStateFlow()

    private val _isFetchingCurrentVideoInfo = MutableStateFlow(false)
    val isFetchingCurrentVideoInfo: StateFlow<Boolean> = _isFetchingCurrentVideoInfo.asStateFlow()

    private val _lectureTotalVideos = MutableStateFlow(initialActivePlaylist?.totalVideos ?: awarenessPreferences?.lectureTotalVideos)
    val lectureTotalVideos: StateFlow<Int?> = _lectureTotalVideos.asStateFlow()

    private fun applyLecturePlaylistsState(
        playlists: List<LecturePlaylistItem>,
        activePlaylistId: String?,
        persistAndSync: Boolean = true
    ) {
        val cleanList = playlists.distinctBy { it.playlistId }
        val active = cleanList.find { it.playlistId == activePlaylistId } ?: cleanList.firstOrNull()

        _lecturePlaylists.value = cleanList
        _lecturePlaylistUrl.value = active?.url
        _lecturePlaylistId.value = active?.playlistId
        _lecturePlaylistTitle.value = active?.title
        _lectureCurrentVideoIndex.value = active?.currentVideoIndex ?: 1
        _lectureCurrentVideoId.value = active?.currentVideoId
        _lectureCurrentVideoTitle.value = active?.currentVideoTitle
        _lectureTotalVideos.value = active?.totalVideos

        if (persistAndSync) {
            if (cleanList.isEmpty()) {
                awarenessPreferences?.clearLecturePlaylist()
                repository.firestoreSync?.deleteLecturePlaylistFromCloud()
            } else {
                awarenessPreferences?.saveLecturePlaylists(cleanList, active?.playlistId)
                repository.firestoreSync?.syncLecturePlaylistsToCloud(
                    playlists = cleanList,
                    activePlaylistId = active?.playlistId,
                    lastAdvancedDate = awarenessPreferences?.lectureLastAdvancedDate,
                    lastAdvancedPlaylistId = awarenessPreferences?.lectureLastAdvancedPlaylistId
                )
            }
        }
    }

    private fun refreshCurrentVideoInfo(playlistId: String?, targetIndex: Int) {
        val cleanId = playlistId?.trim()
        if (cleanId.isNullOrBlank()) return
        val safeTarget = targetIndex.coerceAtLeast(1)
        val targetUrl = _lecturePlaylists.value.find { it.playlistId == cleanId }?.url
            ?: _lecturePlaylistUrl.value

        viewModelScope.launch {
            _isFetchingCurrentVideoInfo.value = true
            try {
                val info = PlaylistSourceHelper.fetchVideoInfo(targetUrl, cleanId, safeTarget)
                if (info != null) {
                    val updatedList = _lecturePlaylists.value.map { item ->
                        if (item.playlistId == cleanId && item.currentVideoIndex == safeTarget) {
                            item.copy(
                                title = item.title?.takeIf { it.isNotBlank() } ?: info.playlistTitle,
                                totalVideos = info.totalVideos ?: item.totalVideos,
                                currentVideoId = info.videoId ?: item.currentVideoId,
                                currentVideoTitle = info.videoTitle ?: item.currentVideoTitle,
                                updatedAtMillis = System.currentTimeMillis()
                            )
                        } else item
                    }
                    if (updatedList.isNotEmpty()) {
                        val activeId = _lecturePlaylistId.value
                        applyLecturePlaylistsState(updatedList, activeId, persistAndSync = true)
                    } else if (_lecturePlaylistId.value == cleanId && _lectureCurrentVideoIndex.value == safeTarget) {
                        info.videoId?.let { vid ->
                            _lectureCurrentVideoId.value = vid
                            awarenessPreferences?.lectureCurrentVideoId = vid
                        }
                        info.videoTitle?.let { vTitle ->
                            _lectureCurrentVideoTitle.value = vTitle
                            awarenessPreferences?.lectureCurrentVideoTitle = vTitle
                        }
                    }
                }
            } finally {
                if (_lecturePlaylistId.value == cleanId && _lectureCurrentVideoIndex.value == safeTarget) {
                    _isFetchingCurrentVideoInfo.value = false
                }
            }
        }
    }

    fun selectLecturePlaylist(playlistId: String) {
        val target = _lecturePlaylists.value.find { it.playlistId == playlistId } ?: return
        applyLecturePlaylistsState(_lecturePlaylists.value, target.playlistId, persistAndSync = true)
        if (target.currentVideoId.isNullOrBlank() || target.currentVideoTitle.isNullOrBlank()) {
            refreshCurrentVideoInfo(target.playlistId, target.currentVideoIndex)
        }
    }

    fun configureLecturePlaylist(
        url: String,
        playlistId: String,
        title: String?,
        startIndex: Int,
        totalVideos: Int?,
        currentVideoId: String? = null,
        currentVideoTitle: String? = null,
        originalPlaylistId: String? = null
    ) {
        val safeIndex = startIndex.coerceAtLeast(1)
        val newItem = LecturePlaylistItem(
            playlistId = playlistId,
            url = url,
            title = title,
            currentVideoIndex = safeIndex,
            totalVideos = totalVideos,
            currentVideoId = currentVideoId,
            currentVideoTitle = currentVideoTitle,
            updatedAtMillis = System.currentTimeMillis()
        )
        val currentList = _lecturePlaylists.value.toMutableList()
        val replaceTargetId = originalPlaylistId ?: playlistId
        val existingIdx = currentList.indexOfFirst { it.playlistId == replaceTargetId }
        if (existingIdx >= 0) {
            currentList[existingIdx] = newItem
        } else {
            val dupIdx = currentList.indexOfFirst { it.playlistId == playlistId }
            if (dupIdx >= 0) currentList[dupIdx] = newItem
            else currentList.add(newItem)
        }

        applyLecturePlaylistsState(currentList, playlistId, persistAndSync = true)

        if (currentVideoId.isNullOrBlank() || currentVideoTitle.isNullOrBlank()) {
            refreshCurrentVideoInfo(playlistId, safeIndex)
        }
    }

    fun removeLecturePlaylist(playlistId: String) {
        val remaining = _lecturePlaylists.value.filterNot { it.playlistId == playlistId }
        val nextActiveId = if (_lecturePlaylistId.value == playlistId) {
            remaining.firstOrNull()?.playlistId
        } else {
            _lecturePlaylistId.value
        }
        _isFetchingCurrentVideoInfo.value = false
        applyLecturePlaylistsState(remaining, nextActiveId, persistAndSync = true)
        val nextActive = remaining.find { it.playlistId == nextActiveId }
        if (nextActive != null && (nextActive.currentVideoId.isNullOrBlank() || nextActive.currentVideoTitle.isNullOrBlank())) {
            refreshCurrentVideoInfo(nextActive.playlistId, nextActive.currentVideoIndex)
        }
    }

    fun clearLecturePlaylist() {
        _isFetchingCurrentVideoInfo.value = false
        applyLecturePlaylistsState(emptyList(), null, persistAndSync = true)
    }

    fun setLectureVideoIndex(index: Int) {
        val safe = index.coerceAtLeast(1)
        val activeId = _lecturePlaylistId.value ?: return
        val updated = _lecturePlaylists.value.map { item ->
            if (item.playlistId == activeId) {
                item.copy(
                    currentVideoIndex = safe,
                    currentVideoId = null,
                    currentVideoTitle = null,
                    updatedAtMillis = System.currentTimeMillis()
                )
            } else item
        }
        applyLecturePlaylistsState(updated, activeId, persistAndSync = true)
        refreshCurrentVideoInfo(activeId, safe)
    }

    fun incrementLectureVideoIndex() {
        val next = _lectureCurrentVideoIndex.value + 1
        setLectureVideoIndex(next)
    }

    fun decrementLectureVideoIndex() {
        val prev = (_lectureCurrentVideoIndex.value - 1).coerceAtLeast(1)
        setLectureVideoIndex(prev)
    }

    // Strong Maya Attack Shelter YouTube Playlists (supports multiple playlists)
    private val initialMayaPlaylists = awarenessPreferences?.getMayaPlaylists() ?: emptyList()
    private val initialActiveMayaPlaylist = initialMayaPlaylists.find {
        it.playlistId == awarenessPreferences?.activeMayaPlaylistId
    } ?: initialMayaPlaylists.firstOrNull()

    private val _mayaPlaylists = MutableStateFlow(initialMayaPlaylists)
    val mayaPlaylists: StateFlow<List<LecturePlaylistItem>> = _mayaPlaylists.asStateFlow()

    private val _mayaPlaylistUrl = MutableStateFlow(initialActiveMayaPlaylist?.url)
    val mayaPlaylistUrl: StateFlow<String?> = _mayaPlaylistUrl.asStateFlow()

    private val _mayaPlaylistId = MutableStateFlow(initialActiveMayaPlaylist?.playlistId)
    val mayaPlaylistId: StateFlow<String?> = _mayaPlaylistId.asStateFlow()

    private val _mayaPlaylistTitle = MutableStateFlow(initialActiveMayaPlaylist?.title)
    val mayaPlaylistTitle: StateFlow<String?> = _mayaPlaylistTitle.asStateFlow()

    private val _mayaCurrentVideoIndex = MutableStateFlow(initialActiveMayaPlaylist?.currentVideoIndex ?: 1)
    val mayaCurrentVideoIndex: StateFlow<Int> = _mayaCurrentVideoIndex.asStateFlow()

    private val _mayaCurrentVideoId = MutableStateFlow(initialActiveMayaPlaylist?.currentVideoId)
    val mayaCurrentVideoId: StateFlow<String?> = _mayaCurrentVideoId.asStateFlow()

    private val _mayaCurrentVideoTitle = MutableStateFlow(initialActiveMayaPlaylist?.currentVideoTitle)
    val mayaCurrentVideoTitle: StateFlow<String?> = _mayaCurrentVideoTitle.asStateFlow()

    private val _isFetchingMayaVideoInfo = MutableStateFlow(false)
    val isFetchingMayaVideoInfo: StateFlow<Boolean> = _isFetchingMayaVideoInfo.asStateFlow()

    private val _mayaTotalVideos = MutableStateFlow(initialActiveMayaPlaylist?.totalVideos)
    val mayaTotalVideos: StateFlow<Int?> = _mayaTotalVideos.asStateFlow()

    private fun applyMayaPlaylistsState(
        playlists: List<LecturePlaylistItem>,
        activePlaylistId: String?,
        persistAndSync: Boolean = true
    ) {
        val cleanList = playlists.distinctBy { it.playlistId }
        val active = cleanList.find { it.playlistId == activePlaylistId } ?: cleanList.firstOrNull()

        _mayaPlaylists.value = cleanList
        _mayaPlaylistUrl.value = active?.url
        _mayaPlaylistId.value = active?.playlistId
        _mayaPlaylistTitle.value = active?.title
        _mayaCurrentVideoIndex.value = active?.currentVideoIndex ?: 1
        _mayaCurrentVideoId.value = active?.currentVideoId
        _mayaCurrentVideoTitle.value = active?.currentVideoTitle
        _mayaTotalVideos.value = active?.totalVideos

        if (persistAndSync) {
            if (cleanList.isEmpty()) {
                awarenessPreferences?.clearMayaPlaylists()
                repository.firestoreSync?.deleteMayaPlaylistsFromCloud()
            } else {
                awarenessPreferences?.saveMayaPlaylists(cleanList, active?.playlistId)
                repository.firestoreSync?.syncMayaPlaylistsToCloud(
                    playlists = cleanList,
                    activePlaylistId = active?.playlistId
                )
            }
        }
    }

    private fun refreshMayaVideoInfo(playlistId: String?, targetIndex: Int) {
        val cleanId = playlistId?.trim()
        if (cleanId.isNullOrBlank()) return
        val safeTarget = targetIndex.coerceAtLeast(1)
        val targetUrl = _mayaPlaylists.value.find { it.playlistId == cleanId }?.url
            ?: _mayaPlaylistUrl.value

        viewModelScope.launch {
            _isFetchingMayaVideoInfo.value = true
            try {
                val info = PlaylistSourceHelper.fetchVideoInfo(targetUrl, cleanId, safeTarget)
                if (info != null) {
                    val updatedList = _mayaPlaylists.value.map { item ->
                        if (item.playlistId == cleanId && item.currentVideoIndex == safeTarget) {
                            item.copy(
                                title = item.title?.takeIf { it.isNotBlank() } ?: info.playlistTitle,
                                totalVideos = info.totalVideos ?: item.totalVideos,
                                currentVideoId = info.videoId ?: item.currentVideoId,
                                currentVideoTitle = info.videoTitle ?: item.currentVideoTitle,
                                updatedAtMillis = System.currentTimeMillis()
                            )
                        } else item
                    }
                    if (updatedList.isNotEmpty()) {
                        val activeId = _mayaPlaylistId.value
                        applyMayaPlaylistsState(updatedList, activeId, persistAndSync = true)
                    }
                }
            } finally {
                if (_mayaPlaylistId.value == cleanId && _mayaCurrentVideoIndex.value == safeTarget) {
                    _isFetchingMayaVideoInfo.value = false
                }
            }
        }
    }

    fun selectMayaPlaylist(playlistId: String) {
        val target = _mayaPlaylists.value.find { it.playlistId == playlistId } ?: return
        applyMayaPlaylistsState(_mayaPlaylists.value, target.playlistId, persistAndSync = true)
        if (target.currentVideoId.isNullOrBlank() || target.currentVideoTitle.isNullOrBlank()) {
            refreshMayaVideoInfo(target.playlistId, target.currentVideoIndex)
        }
    }

    fun configureMayaPlaylist(
        url: String,
        playlistId: String,
        title: String?,
        startIndex: Int,
        totalVideos: Int?,
        currentVideoId: String? = null,
        currentVideoTitle: String? = null,
        originalPlaylistId: String? = null
    ) {
        val safeIndex = startIndex.coerceAtLeast(1)
        val newItem = LecturePlaylistItem(
            playlistId = playlistId,
            url = url,
            title = title,
            currentVideoIndex = safeIndex,
            totalVideos = totalVideos,
            currentVideoId = currentVideoId,
            currentVideoTitle = currentVideoTitle,
            updatedAtMillis = System.currentTimeMillis()
        )
        val currentList = _mayaPlaylists.value.toMutableList()
        val replaceTargetId = originalPlaylistId ?: playlistId
        val existingIdx = currentList.indexOfFirst { it.playlistId == replaceTargetId }
        if (existingIdx >= 0) {
            currentList[existingIdx] = newItem
        } else {
            val dupIdx = currentList.indexOfFirst { it.playlistId == playlistId }
            if (dupIdx >= 0) currentList[dupIdx] = newItem
            else currentList.add(newItem)
        }

        applyMayaPlaylistsState(currentList, playlistId, persistAndSync = true)

        if (currentVideoId.isNullOrBlank() || currentVideoTitle.isNullOrBlank()) {
            refreshMayaVideoInfo(playlistId, safeIndex)
        }
    }

    fun removeMayaPlaylist(playlistId: String) {
        val remaining = _mayaPlaylists.value.filterNot { it.playlistId == playlistId }
        val nextActiveId = if (_mayaPlaylistId.value == playlistId) {
            remaining.firstOrNull()?.playlistId
        } else {
            _mayaPlaylistId.value
        }
        _isFetchingMayaVideoInfo.value = false
        applyMayaPlaylistsState(remaining, nextActiveId, persistAndSync = true)
        val nextActive = remaining.find { it.playlistId == nextActiveId }
        if (nextActive != null && (nextActive.currentVideoId.isNullOrBlank() || nextActive.currentVideoTitle.isNullOrBlank())) {
            refreshMayaVideoInfo(nextActive.playlistId, nextActive.currentVideoIndex)
        }
    }

    fun clearMayaPlaylist() {
        _isFetchingMayaVideoInfo.value = false
        applyMayaPlaylistsState(emptyList(), null, persistAndSync = true)
    }

    fun setMayaVideoIndex(index: Int) {
        val safe = index.coerceAtLeast(1)
        val activeId = _mayaPlaylistId.value ?: return
        val updated = _mayaPlaylists.value.map { item ->
            if (item.playlistId == activeId) {
                item.copy(
                    currentVideoIndex = safe,
                    currentVideoId = null,
                    currentVideoTitle = null,
                    updatedAtMillis = System.currentTimeMillis()
                )
            } else item
        }
        applyMayaPlaylistsState(updated, activeId, persistAndSync = true)
        refreshMayaVideoInfo(activeId, safe)
    }

    fun incrementMayaVideoIndex() {
        val next = _mayaCurrentVideoIndex.value + 1
        setMayaVideoIndex(next)
    }

    fun decrementMayaVideoIndex() {
        val prev = (_mayaCurrentVideoIndex.value - 1).coerceAtLeast(1)
        setMayaVideoIndex(prev)
    }

    // Chanted 16 Rounds Google Drive Playlists (supports multiple playlists)
    private val initialChantedPlaylists = awarenessPreferences?.getChantedPlaylists() ?: emptyList()
    private val initialActiveChantedPlaylist = initialChantedPlaylists.find {
        it.playlistId == awarenessPreferences?.activeChantedPlaylistId
    } ?: initialChantedPlaylists.firstOrNull()

    private val _chantedPlaylists = MutableStateFlow(initialChantedPlaylists)
    val chantedPlaylists: StateFlow<List<LecturePlaylistItem>> = _chantedPlaylists.asStateFlow()

    private val _chantedPlaylistUrl = MutableStateFlow(initialActiveChantedPlaylist?.url)
    val chantedPlaylistUrl: StateFlow<String?> = _chantedPlaylistUrl.asStateFlow()

    private val _chantedPlaylistId = MutableStateFlow(initialActiveChantedPlaylist?.playlistId)
    val chantedPlaylistId: StateFlow<String?> = _chantedPlaylistId.asStateFlow()

    private val _chantedPlaylistTitle = MutableStateFlow(initialActiveChantedPlaylist?.title)
    val chantedPlaylistTitle: StateFlow<String?> = _chantedPlaylistTitle.asStateFlow()

    private val _chantedCurrentVideoIndex = MutableStateFlow(initialActiveChantedPlaylist?.currentVideoIndex ?: 1)
    val chantedCurrentVideoIndex: StateFlow<Int> = _chantedCurrentVideoIndex.asStateFlow()

    private val _chantedCurrentVideoId = MutableStateFlow(initialActiveChantedPlaylist?.currentVideoId)
    val chantedCurrentVideoId: StateFlow<String?> = _chantedCurrentVideoId.asStateFlow()

    private val _chantedCurrentVideoTitle = MutableStateFlow(initialActiveChantedPlaylist?.currentVideoTitle)
    val chantedCurrentVideoTitle: StateFlow<String?> = _chantedCurrentVideoTitle.asStateFlow()

    private val _isFetchingChantedVideoInfo = MutableStateFlow(false)
    val isFetchingChantedVideoInfo: StateFlow<Boolean> = _isFetchingChantedVideoInfo.asStateFlow()

    private val _chantedTotalVideos = MutableStateFlow(initialActiveChantedPlaylist?.totalVideos)
    val chantedTotalVideos: StateFlow<Int?> = _chantedTotalVideos.asStateFlow()

    private fun applyChantedPlaylistsState(
        playlists: List<LecturePlaylistItem>,
        activePlaylistId: String?,
        persistAndSync: Boolean = true
    ) {
        val cleanList = playlists.distinctBy { it.playlistId }
        val active = cleanList.find { it.playlistId == activePlaylistId } ?: cleanList.firstOrNull()

        _chantedPlaylists.value = cleanList
        _chantedPlaylistUrl.value = active?.url
        _chantedPlaylistId.value = active?.playlistId
        _chantedPlaylistTitle.value = active?.title
        _chantedCurrentVideoIndex.value = active?.currentVideoIndex ?: 1
        _chantedCurrentVideoId.value = active?.currentVideoId
        _chantedCurrentVideoTitle.value = active?.currentVideoTitle
        _chantedTotalVideos.value = active?.totalVideos

        if (persistAndSync) {
            if (cleanList.isEmpty()) {
                awarenessPreferences?.clearChantedPlaylists()
                repository.firestoreSync?.deleteChantedPlaylistsFromCloud()
            } else {
                awarenessPreferences?.saveChantedPlaylists(cleanList, active?.playlistId)
                repository.firestoreSync?.syncChantedPlaylistsToCloud(
                    playlists = cleanList,
                    activePlaylistId = active?.playlistId,
                    lastAdvancedDate = awarenessPreferences?.chantedLastAdvancedDate,
                    lastAdvancedPlaylistId = awarenessPreferences?.chantedLastAdvancedPlaylistId
                )
            }
        }
    }

    private fun refreshChantedVideoInfo(playlistId: String?, playlistUrl: String?, targetIndex: Int) {
        val cleanId = playlistId?.trim()
        if (cleanId.isNullOrBlank()) return
        val targetUrl = playlistUrl?.trim()?.takeIf { it.isNotBlank() }
            ?: _chantedPlaylists.value.find { it.playlistId == cleanId }?.url
            ?: _chantedPlaylistUrl.value
        val safeTarget = targetIndex.coerceAtLeast(1)

        viewModelScope.launch {
            _isFetchingChantedVideoInfo.value = true
            try {
                val info = PlaylistSourceHelper.fetchVideoInfo(targetUrl, cleanId, safeTarget)
                if (info != null) {
                    val updatedList = _chantedPlaylists.value.map { item ->
                        if (item.playlistId == cleanId && item.currentVideoIndex == safeTarget) {
                            item.copy(
                                title = item.title?.takeIf { it.isNotBlank() } ?: info.playlistTitle,
                                totalVideos = info.totalVideos ?: item.totalVideos,
                                currentVideoId = info.videoId ?: item.currentVideoId,
                                currentVideoTitle = info.videoTitle ?: item.currentVideoTitle,
                                updatedAtMillis = System.currentTimeMillis()
                            )
                        } else item
                    }
                    if (updatedList.isNotEmpty()) {
                        val activeId = _chantedPlaylistId.value
                        applyChantedPlaylistsState(updatedList, activeId, persistAndSync = true)
                    }
                }
            } finally {
                if (_chantedPlaylistId.value == cleanId && _chantedCurrentVideoIndex.value == safeTarget) {
                    _isFetchingChantedVideoInfo.value = false
                }
            }
        }
    }

    fun selectChantedPlaylist(playlistId: String) {
        val target = _chantedPlaylists.value.find { it.playlistId == playlistId } ?: return
        applyChantedPlaylistsState(_chantedPlaylists.value, target.playlistId, persistAndSync = true)
        if (target.currentVideoId.isNullOrBlank() || target.currentVideoTitle.isNullOrBlank()) {
            refreshChantedVideoInfo(target.playlistId, target.url, target.currentVideoIndex)
        }
    }

    fun configureChantedPlaylist(
        url: String,
        playlistId: String,
        title: String?,
        startIndex: Int,
        totalVideos: Int?,
        currentVideoId: String? = null,
        currentVideoTitle: String? = null,
        originalPlaylistId: String? = null
    ) {
        val safeIndex = startIndex.coerceAtLeast(1)
        val newItem = LecturePlaylistItem(
            playlistId = playlistId,
            url = url,
            title = title,
            currentVideoIndex = safeIndex,
            totalVideos = totalVideos,
            currentVideoId = currentVideoId,
            currentVideoTitle = currentVideoTitle,
            updatedAtMillis = System.currentTimeMillis()
        )
        val currentList = _chantedPlaylists.value.toMutableList()
        val replaceTargetId = originalPlaylistId ?: playlistId
        val existingIdx = currentList.indexOfFirst { it.playlistId == replaceTargetId }
        if (existingIdx >= 0) {
            currentList[existingIdx] = newItem
        } else {
            val dupIdx = currentList.indexOfFirst { it.playlistId == playlistId }
            if (dupIdx >= 0) currentList[dupIdx] = newItem
            else currentList.add(newItem)
        }

        applyChantedPlaylistsState(currentList, playlistId, persistAndSync = true)

        if (currentVideoId.isNullOrBlank() || currentVideoTitle.isNullOrBlank()) {
            refreshChantedVideoInfo(playlistId, url, safeIndex)
        }
    }

    fun removeChantedPlaylist(playlistId: String) {
        val remaining = _chantedPlaylists.value.filterNot { it.playlistId == playlistId }
        val nextActiveId = if (_chantedPlaylistId.value == playlistId) {
            remaining.firstOrNull()?.playlistId
        } else {
            _chantedPlaylistId.value
        }
        _isFetchingChantedVideoInfo.value = false
        applyChantedPlaylistsState(remaining, nextActiveId, persistAndSync = true)
        val nextActive = remaining.find { it.playlistId == nextActiveId }
        if (nextActive != null && (nextActive.currentVideoId.isNullOrBlank() || nextActive.currentVideoTitle.isNullOrBlank())) {
            refreshChantedVideoInfo(nextActive.playlistId, nextActive.url, nextActive.currentVideoIndex)
        }
    }

    fun clearChantedPlaylist() {
        _isFetchingChantedVideoInfo.value = false
        applyChantedPlaylistsState(emptyList(), null, persistAndSync = true)
    }

    fun setChantedVideoIndex(index: Int) {
        val safe = index.coerceAtLeast(1)
        val activeId = _chantedPlaylistId.value ?: return
        val activeItem = _chantedPlaylists.value.find { it.playlistId == activeId } ?: return
        val updated = _chantedPlaylists.value.map { item ->
            if (item.playlistId == activeId) {
                item.copy(
                    currentVideoIndex = safe,
                    currentVideoId = null,
                    currentVideoTitle = null,
                    updatedAtMillis = System.currentTimeMillis()
                )
            } else item
        }
        applyChantedPlaylistsState(updated, activeId, persistAndSync = true)
        refreshChantedVideoInfo(activeId, activeItem.url, safe)
    }

    fun incrementChantedVideoIndex() {
        val next = _chantedCurrentVideoIndex.value + 1
        setChantedVideoIndex(next)
    }

    fun decrementChantedVideoIndex() {
        val prev = (_chantedCurrentVideoIndex.value - 1).coerceAtLeast(1)
        setChantedVideoIndex(prev)
    }

    private var lastKnownTodayDate: String = dateFormat.format(Date())
    private var isUserExplicitlyViewingPastDate: Boolean = false

    private val _selectedDateKey = MutableStateFlow(dateFormat.format(Date()))
    val selectedDateKey: StateFlow<String> = _selectedDateKey.asStateFlow()

    private val _selectedPeriod = MutableStateFlow(PeriodFilter.THIS_WEEK)
    val selectedPeriod: StateFlow<PeriodFilter> = _selectedPeriod.asStateFlow()

    private val _customDateRange = MutableStateFlow(CustomDateRange(lastNDays = 10))
    val customDateRange: StateFlow<CustomDateRange> = _customDateRange.asStateFlow()

    private val _currentTickerTimeMillis = MutableStateFlow(System.currentTimeMillis())
    val currentTickerTimeMillis: StateFlow<Long> = _currentTickerTimeMillis.asStateFlow()

    private val _homeClockTimeMillis = MutableStateFlow(System.currentTimeMillis())
    val homeClockTimeMillis: StateFlow<Long> = _homeClockTimeMillis.asStateFlow()

    private val _isNightSleepWindow = MutableStateFlow(TimerHelpers.isNightSleepWindow(System.currentTimeMillis()))
    val isNightSleepWindow: StateFlow<Boolean> = _isNightSleepWindow.asStateFlow()

    // Book Library Streams
    val allBooks: StateFlow<List<BookEntity>> = repository.observeAllBooks()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val currentlyReadingBooks: StateFlow<List<BookEntity>> = allBooks
        .map { books -> books.filter { it.status == BookStatus.READING } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _selectedBookForSession = MutableStateFlow<BookEntity?>(null)
    val selectedBookForSession: StateFlow<BookEntity?> = _selectedBookForSession.asStateFlow()

    fun selectBookForSession(book: BookEntity?) {
        val resolvedBook = book
            ?: _selectedBookForSession.value?.takeIf { selected ->
                allBooks.value.any { it.id == selected.id && it.status == BookStatus.READING }
            }
            ?: allBooks.value.firstOrNull { it.status == BookStatus.READING }
        _selectedBookForSession.value = resolvedBook
        layoutPreferences?.saveSelectedBookId(resolvedBook?.id)
        repository.firestoreSync?.syncSelectedTimerBook(resolvedBook?.id, resolvedBook?.title)
        if (resolvedBook != null && resolvedBook.status == BookStatus.NOT_READ) {
            viewModelScope.launch {
                repository.markBookAsReading(resolvedBook.id)
            }
        }
    }

    suspend fun restoreSelectedBook(): BookEntity? {
        val savedId = layoutPreferences?.getSelectedBookId()
        if (savedId != null && savedId > 0) {
            val direct = repository.getBookById(savedId)
            if (direct != null && direct.status != BookStatus.COMPLETED) {
                _selectedBookForSession.value = direct
                return direct
            }
        }
        val fallbackReading = allBooks.value.firstOrNull { it.status == BookStatus.READING }
        if (fallbackReading != null) {
            _selectedBookForSession.value = fallbackReading
            layoutPreferences?.saveSelectedBookId(fallbackReading.id)
        }
        return fallbackReading
    }

    val activeSessions: StateFlow<List<ActivitySession>> = repository.observeActiveSessions()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val currentDaySessions: StateFlow<List<ActivitySession>> = _selectedDateKey
        .flatMapLatest { dateKey -> repository.observeSessionsForDate(dateKey) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentDaySummary: StateFlow<DailySummary?> = _selectedDateKey
        .flatMapLatest { dateKey -> repository.observeDailySummary(dateKey) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val allSessions: StateFlow<List<ActivitySession>> = repository.observeAllSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSummaries: StateFlow<List<DailySummary>> = repository.observeAllSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSummariesWithNotes: StateFlow<List<DailySummary>> = repository.observeAllSummariesWithNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Checklist streams
    val allChecklistItems: StateFlow<List<ChecklistItem>> = repository.observeChecklistItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val excludedPriorityItems: StateFlow<Set<PriorityItemKey>> = combine(
        _rawExcludedPriorityItems,
        allChecklistItems
    ) { rawExcluded, items ->
        PriorityExcludedItems.normalize(rawExcluded, items.map { it.id })
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptySet()
    )

    val activityPriorityTiers: StateFlow<List<List<PriorityItemKey>>> = combine(
        _rawPriorityTiers,
        _rawExcludedPriorityItems,
        allChecklistItems
    ) { raw, rawExcluded, items ->
        val activeIds = items.map { it.id }
        val excluded = PriorityExcludedItems.normalize(rawExcluded, activeIds)
        val base = raw ?: ActivityPriorityOrder.defaultTiers(activeIds)
        ActivityPriorityOrder.normalizeTiers(base, activeIds, excluded)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ActivityPriorityOrder.defaultTiers(emptyList())
    )

    val prioritySkipRules: StateFlow<Map<PriorityItemKey, PrioritySkipRule>> = combine(
        _rawPrioritySkipRules,
        allChecklistItems
    ) { raw, items ->
        PrioritySkipRules.normalize(raw, items.map { it.id })
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        PrioritySkipRules.defaultRules()
    )

    val currentDayChecklistCompletions: StateFlow<List<DailyChecklistCompletion>> = _selectedDateKey
        .flatMapLatest { dateKey -> repository.observeChecklistCompletionsForDate(dateKey) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allChecklistCompletions: StateFlow<List<DailyChecklistCompletion>> = repository.observeAllChecklistCompletions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Combines master checklist items with completions for the currently selected dateKey.
    // Unchecked items are automatically cleared for each new day!
    val currentDayChecklistEntries: StateFlow<List<ChecklistEntry>> = combine(
        allChecklistItems,
        currentDayChecklistCompletions
    ) { items, completions ->
        val completedMap = completions.associate { it.itemId to it.isCompleted }
        items.map { item ->
            ChecklistEntry(
                item = item,
                isCompleted = completedMap[item.id] == true
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Consolidated report calculation derived from all records, checklist items & selected duration
    val consolidatedReport: StateFlow<ConsolidatedReport> = combine(
        combine(_selectedPeriod, _customDateRange) { period, custom -> period to custom },
        allSessions,
        allSummaries,
        allChecklistItems,
        allChecklistCompletions
    ) { (period, custom), sessions, summaries, checklistItems, checklistCompletions ->
        AnalyticsHelper.buildConsolidatedReport(
            period = period,
            customRange = custom,
            sessions = sessions,
            summaries = summaries,
            checklistTotalCount = checklistItems.size,
            checklistCompletions = checklistCompletions
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            ConsolidatedReport(
                period = PeriodFilter.THIS_WEEK,
                averageSleepMinutes = 0.0,
                totalSleepMinutes = 0,
                averageReadingMinutes = 0.0,
                totalReadingMinutes = 0,
                lectureWatchedDays = 0,
                chanted16RoundsDays = 0,
                mayaAttackDays = 0,
                totalDays = 0,
                loggedSleepDays = 0,
                consistencyPercentage = 0,
                chantedConsistencyPercentage = 0,
                dailyItems = emptyList()
            )
        )

    val twoWeekReadingTargetMinutes: StateFlow<Long> = combine(
        allSessions,
        allSummaries,
        allChecklistCompletions,
        _selectedDateKey
    ) { sessions, summaries, completions, _ ->
        computeReadingTargetMinutes(
            sessions = sessions,
            summaries = summaries,
            checklistCompletions = completions
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1L)

    init {
        awarenessPreferences?.registerPreferenceChangeListener(awarenessPrefsListener)

        // Seed initial checklist items (Chanting) if database is empty
        viewModelScope.launch {
            repository.seedDefaultChecklistItemsIfEmpty()
        }

        // Seed initial canonical books if library is empty
        viewModelScope.launch {
            repository.seedDefaultBooksIfEmpty()
        }

        // Ticker coroutine updating live timer display only while an active timer runs, plus midnight/window checks
        viewModelScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                _homeClockTimeMillis.value = now
                if (activeSessions.value.isNotEmpty()) {
                    _currentTickerTimeMillis.value = now
                    val activeNap = activeSessions.value.firstOrNull {
                        it.activityType == "SLEEP" && (it.subType == "NAP" || it.subType == "DAY_NAP")
                    }
                    if (activeNap != null) {
                        val currentNapState = _napAlarmState.value
                        if (currentNapState.hasScheduledAlarm &&
                            currentNapState.activeSessionId == activeNap.id &&
                            now >= currentNapState.alarmTriggerAtMillis
                        ) {
                            appContext?.let { ctx ->
                                NapAlarmController.triggerNapAlarm(ctx, activeNap.id)
                            } ?: run {
                                awarenessPreferences?.setNapAlarmRinging(activeNap.id)
                                refreshNapAlarmState()
                            }
                        }
                        val elapsedMs = (now - activeNap.startTimeMillis).coerceAtLeast(0L)
                        if (elapsedMs >= SmartAwarenessScheduler.STALE_NAP_THRESHOLD_MS &&
                            currentNapState.staleFlaggedSessionId != activeNap.id &&
                            appContext != null
                        ) {
                            viewModelScope.launch {
                                SmartAwarenessScheduler.checkAndTriggerStaleNapFlagIfNeeded(appContext)
                            }
                        }
                    }
                }
                val nightNow = TimerHelpers.isNightSleepWindow(now)
                if (_isNightSleepWindow.value != nightNow) {
                    _isNightSleepWindow.value = nightNow
                }
                val currentToday = dateFormat.format(Date(now))
                
                // Only trigger rollover if a real calendar day change (midnight) occurred
                if (currentToday != lastKnownTodayDate) {
                    val wasViewingPreviousToday = (_selectedDateKey.value == lastKnownTodayDate)
                    lastKnownTodayDate = currentToday
                    if (wasViewingPreviousToday && !isUserExplicitlyViewingPastDate) {
                        _selectedDateKey.value = currentToday
                    }
                }
                delay(1000L)
            }
        }

        // Real-time Firestore cloud sync when logged in
        viewModelScope.launch {
            currentUser.collect { user ->
                if (user != null) {
                    repository.firestoreSync?.startSync(user.uid, viewModelScope)
                } else {
                    repository.firestoreSync?.stopSync()
                }
            }
        }

        // Restore and maintain persisted book selection for reading timer tag (compulsory when any book is READING)
        viewModelScope.launch {
            restoreSelectedBook()
            repository.observeAllBooks().collect { books ->
                val readingBooks = books.filter { it.status == BookStatus.READING }
                val currentSavedId = layoutPreferences?.getSelectedBookId()
                val currentSelected = _selectedBookForSession.value
                val targetId = currentSelected?.id ?: currentSavedId
                val matched = targetId?.let { id -> readingBooks.find { it.id == id } }
                    ?: readingBooks.firstOrNull()

                if (matched != null) {
                    if (_selectedBookForSession.value?.id != matched.id || _selectedBookForSession.value != matched) {
                        _selectedBookForSession.value = matched
                    }
                    if (currentSavedId != matched.id) {
                        layoutPreferences?.saveSelectedBookId(matched.id)
                    }
                } else if (currentSelected != null) {
                    _selectedBookForSession.value = null
                    layoutPreferences?.saveSelectedBookId(null)
                }
            }
        }

        // Real-time multi-device sync for selected reading timer book
        viewModelScope.launch {
            repository.firestoreSync?.cloudSelectedTimerBook?.collect { pair ->
                if (pair != null) {
                    val (cloudId, cloudTitle) = pair
                    if (cloudTitle != null || cloudId != null) {
                        val currentBooks = allBooks.value
                        val matched = currentBooks.find { (cloudId != null && it.id == cloudId) || (cloudTitle != null && it.title.equals(cloudTitle, ignoreCase = true)) }
                        if (matched != null) {
                            if (_selectedBookForSession.value?.id != matched.id) {
                                _selectedBookForSession.value = matched
                                layoutPreferences?.saveSelectedBookId(matched.id)
                            }
                        } else {
                            val dbMatch = if (cloudId != null) repository.getBookById(cloudId) else null
                            if (dbMatch != null) {
                                _selectedBookForSession.value = dbMatch
                                layoutPreferences?.saveSelectedBookId(dbMatch.id)
                            }
                        }
                    } else if (_selectedBookForSession.value != null) {
                        _selectedBookForSession.value = null
                        layoutPreferences?.saveSelectedBookId(null)
                    }
                }
            }
        }

        // Real-time multi-device sync for Prabhupada Lecture Playlists
        viewModelScope.launch {
            repository.firestoreSync?.cloudLecturePlaylist?.collect { cloudLecture ->
                if (cloudLecture != null && cloudLecture.playlists.isNotEmpty()) {
                    applyLecturePlaylistsState(
                        playlists = cloudLecture.playlists,
                        activePlaylistId = cloudLecture.activePlaylistId ?: cloudLecture.playlistId,
                        persistAndSync = false
                    )
                    val active = cloudLecture.playlists.find { it.playlistId == (cloudLecture.activePlaylistId ?: cloudLecture.playlistId) }
                        ?: cloudLecture.playlists.firstOrNull()
                    if (active != null && (active.currentVideoId.isNullOrBlank() || active.currentVideoTitle.isNullOrBlank())) {
                        refreshCurrentVideoInfo(active.playlistId, active.currentVideoIndex)
                    }
                } else if (cloudLecture == null && (awarenessPreferences?.getLecturePlaylists()?.isEmpty() != false)) {
                    applyLecturePlaylistsState(emptyList(), null, persistAndSync = false)
                }
            }
        }

        // Proactively resolve video ID & title on startup if active playlist is missing them
        val activeAtStart = _lecturePlaylists.value.find { it.playlistId == _lecturePlaylistId.value }
            ?: _lecturePlaylists.value.firstOrNull()
        if (activeAtStart != null &&
            (activeAtStart.currentVideoId.isNullOrBlank() || activeAtStart.currentVideoTitle.isNullOrBlank())
        ) {
            refreshCurrentVideoInfo(activeAtStart.playlistId, activeAtStart.currentVideoIndex)
        }

        // Real-time multi-device sync for Strong Maya Attack Shelter Playlists
        viewModelScope.launch {
            repository.firestoreSync?.cloudMayaPlaylist?.collect { cloudMaya ->
                if (cloudMaya != null && cloudMaya.playlists.isNotEmpty()) {
                    applyMayaPlaylistsState(
                        playlists = cloudMaya.playlists,
                        activePlaylistId = cloudMaya.activePlaylistId ?: cloudMaya.playlistId,
                        persistAndSync = false
                    )
                    val active = cloudMaya.playlists.find { it.playlistId == (cloudMaya.activePlaylistId ?: cloudMaya.playlistId) }
                        ?: cloudMaya.playlists.firstOrNull()
                    if (active != null && (active.currentVideoId.isNullOrBlank() || active.currentVideoTitle.isNullOrBlank())) {
                        refreshMayaVideoInfo(active.playlistId, active.currentVideoIndex)
                    }
                } else if (cloudMaya == null && (awarenessPreferences?.getMayaPlaylists()?.isEmpty() != false)) {
                    applyMayaPlaylistsState(emptyList(), null, persistAndSync = false)
                }
            }
        }

        // Proactively resolve Maya video ID & title on startup if active playlist is missing them
        val activeMayaAtStart = _mayaPlaylists.value.find { it.playlistId == _mayaPlaylistId.value }
            ?: _mayaPlaylists.value.firstOrNull()
        if (activeMayaAtStart != null &&
            (activeMayaAtStart.currentVideoId.isNullOrBlank() || activeMayaAtStart.currentVideoTitle.isNullOrBlank())
        ) {
            refreshMayaVideoInfo(activeMayaAtStart.playlistId, activeMayaAtStart.currentVideoIndex)
        }

        // Real-time multi-device sync for Chanted 16 Rounds Google Drive Playlists
        viewModelScope.launch {
            repository.firestoreSync?.cloudChantedPlaylist?.collect { cloudChanted ->
                if (cloudChanted != null && cloudChanted.playlists.isNotEmpty()) {
                    applyChantedPlaylistsState(
                        playlists = cloudChanted.playlists,
                        activePlaylistId = cloudChanted.activePlaylistId ?: cloudChanted.playlistId,
                        persistAndSync = false
                    )
                    val active = cloudChanted.playlists.find { it.playlistId == (cloudChanted.activePlaylistId ?: cloudChanted.playlistId) }
                        ?: cloudChanted.playlists.firstOrNull()
                    if (active != null && (active.currentVideoId.isNullOrBlank() || active.currentVideoTitle.isNullOrBlank())) {
                        refreshChantedVideoInfo(active.playlistId, active.url, active.currentVideoIndex)
                    }
                } else if (cloudChanted == null && (awarenessPreferences?.getChantedPlaylists()?.isEmpty() != false)) {
                    applyChantedPlaylistsState(emptyList(), null, persistAndSync = false)
                }
            }
        }

        // Proactively resolve active Google Drive video ID & title on startup if missing
        val activeChantedAtStart = _chantedPlaylists.value.find { it.playlistId == _chantedPlaylistId.value }
            ?: _chantedPlaylists.value.firstOrNull()
        if (activeChantedAtStart != null &&
            (activeChantedAtStart.currentVideoId.isNullOrBlank() || activeChantedAtStart.currentVideoTitle.isNullOrBlank())
        ) {
            refreshChantedVideoInfo(activeChantedAtStart.playlistId, activeChantedAtStart.url, activeChantedAtStart.currentVideoIndex)
        }
    }

    fun setSelectedDate(dateKey: String) {
        val todayStr = dateFormat.format(Date())
        lastKnownTodayDate = todayStr
        isUserExplicitlyViewingPastDate = (dateKey < todayStr)
        _selectedDateKey.value = dateKey
    }

    fun setPeriod(period: PeriodFilter) {
        _selectedPeriod.value = period
    }

    fun setCustomLastNDays(days: Int) {
        val safeDays = days.coerceIn(1, 365)
        _customDateRange.value = CustomDateRange(lastNDays = safeDays)
        _selectedPeriod.value = PeriodFilter.CUSTOM
    }

    fun setCustomDateRange(startDateKey: String, endDateKey: String) {
        _customDateRange.value = CustomDateRange(
            startDateKey = startDateKey,
            endDateKey = endDateKey,
            lastNDays = null
        )
        _selectedPeriod.value = PeriodFilter.CUSTOM
    }

    fun navigateDate(daysDelta: Int) {
        val todayStr = dateFormat.format(Date())
        lastKnownTodayDate = todayStr
        if (daysDelta > 0 && _selectedDateKey.value >= todayStr) {
            _selectedDateKey.value = todayStr
            isUserExplicitlyViewingPastDate = false
            return
        }
        try {
            val date = dateFormat.parse(_selectedDateKey.value) ?: Date()
            val cal = Calendar.getInstance().apply {
                time = date
                add(Calendar.DAY_OF_YEAR, daysDelta)
            }
            val newDateStr = dateFormat.format(cal.time)
            if (daysDelta > 0 && newDateStr >= todayStr) {
                _selectedDateKey.value = todayStr
                isUserExplicitlyViewingPastDate = false
            } else {
                _selectedDateKey.value = newDateStr
                isUserExplicitlyViewingPastDate = (newDateStr < todayStr)
            }
        } catch (_: Exception) {
            _selectedDateKey.value = todayStr
            isUserExplicitlyViewingPastDate = false
        }
    }

    fun jumpToToday() {
        val today = dateFormat.format(Date())
        lastKnownTodayDate = today
        _selectedDateKey.value = today
        isUserExplicitlyViewingPastDate = false
    }

    fun openYesterdayHistory() {
        val today = dateFormat.format(Date())
        lastKnownTodayDate = today
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val yesterdayKey = dateFormat.format(cal.time)
        _selectedDateKey.value = yesterdayKey
        isUserExplicitlyViewingPastDate = true
    }

    fun selectDateKey(dateKey: String) {
        val today = dateFormat.format(Date())
        lastKnownTodayDate = today
        if (dateKey >= today) {
            _selectedDateKey.value = today
            isUserExplicitlyViewingPastDate = false
        } else {
            _selectedDateKey.value = dateKey
            isUserExplicitlyViewingPastDate = true
        }
    }

    fun checkAndRefreshDateOnResume() {
        refreshCallInterruptionState()
        val currentToday = dateFormat.format(Date())
        val hasActiveSleep = try {
            kotlinx.coroutines.runBlocking {
                repository.observeActiveSessions().first().any { it.activityType == "SLEEP" }
            }
        } catch (_: Exception) {
            activeSessions.value.any { it.activityType == "SLEEP" }
        }

        if (currentToday != lastKnownTodayDate || hasActiveSleep) {
            val wasViewingPreviousToday = (_selectedDateKey.value == lastKnownTodayDate)
            lastKnownTodayDate = currentToday
            if ((wasViewingPreviousToday && !isUserExplicitlyViewingPastDate) || hasActiveSleep) {
                _selectedDateKey.value = currentToday
                isUserExplicitlyViewingPastDate = false
            }
        }
    }

    fun refreshSyncOnResume() {
        val user = currentUser.value ?: authManager?.auth?.currentUser ?: return
        val sync = repository.firestoreSync ?: return
        if (!sync.hasActiveSyncListeners(user.uid)) {
            sync.startSync(user.uid, viewModelScope)
        } else {
            viewModelScope.launch {
                sync.refreshSummariesFromCloud(user.uid)
            }
        }
    }

    fun isToday(dateKey: String = _selectedDateKey.value): Boolean {
        return dateKey == dateFormat.format(Date())
    }

    fun formatDisplayDate(dateKey: String = _selectedDateKey.value): String {
        return try {
            val date = dateFormat.parse(dateKey) ?: return dateKey
            displayDateFormat.format(date)
        } catch (_: Exception) {
            dateKey
        }
    }

    fun startSleepSession(isNightSleep: Boolean, context: Context? = appContext) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val subType = if (isNightSleep) "NIGHT_SLEEP" else "NAP"
            val sessionId = repository.startSession("SLEEP", subType, _selectedDateKey.value)
            if (!isNightSleep) {
                awarenessPreferences?.clearNapAlarmState()
                refreshNapAlarmState()
                context?.let { ctx ->
                    SmartAwarenessScheduler.cancelNapAlarm(ctx)
                    SmartAwarenessScheduler.scheduleStaleNapCheck(ctx, sessionId, now)
                }
            }
        }
    }

    fun updateNapDurationMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(
            AwarenessPreferences.MIN_NAP_DURATION_MINUTES,
            AwarenessPreferences.MAX_NAP_DURATION_MINUTES
        )
        awarenessPreferences?.napDurationMinutes = clamped
        _napAlarmState.value = _napAlarmState.value.copy(napDurationMinutes = clamped)
    }

    fun startTimedNapSession(
        minutes: Int = _napAlarmState.value.napDurationMinutes,
        context: Context? = appContext
    ) {
        val clamped = minutes.coerceIn(
            AwarenessPreferences.MIN_NAP_DURATION_MINUTES,
            AwarenessPreferences.MAX_NAP_DURATION_MINUTES
        )
        awarenessPreferences?.napDurationMinutes = clamped
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val sessionId = repository.startSession("SLEEP", "NAP", _selectedDateKey.value)
            val triggerAt = now + clamped * 60_000L
            awarenessPreferences?.setTimedNapScheduled(sessionId, triggerAt)
            refreshNapAlarmState()
            context?.let { ctx ->
                SmartAwarenessScheduler.scheduleNapAlarm(ctx, sessionId, triggerAt)
                SmartAwarenessScheduler.scheduleStaleNapCheck(ctx, sessionId, now)
            }
        }
    }

    fun wakeUpFromNapAlarm(sessionId: Long? = null, context: Context? = appContext) {
        viewModelScope.launch {
            val targetId = sessionId?.takeIf { it > 0L }
                ?: _napAlarmState.value.activeSessionId.takeIf { it > 0L }
                ?: activeSessions.value.firstOrNull {
                    it.activityType == "SLEEP" && (it.subType == "NAP" || it.subType == "DAY_NAP")
                }?.id
            context?.let { ctx ->
                NapAlarmController.stopAlarmAudioService(ctx)
                SmartAwarenessScheduler.cancelNapAlarm(ctx)
                SmartAwarenessScheduler.cancelStaleNapCheck(ctx)
                NotificationHelper.cancelNotification(ctx, NotificationHelper.NOTIFICATION_ID_STALE_NAP)
            }
            awarenessPreferences?.clearNapAlarmState()
            refreshNapAlarmState()
            if (targetId != null && targetId > 0L) {
                repository.stopSession(targetId)
            }
            val todayStr = dateFormat.format(Date())
            if (_selectedDateKey.value < todayStr) {
                _selectedDateKey.value = todayStr
                isUserExplicitlyViewingPastDate = false
            }
        }
    }

    fun snoozeNapAlarm(
        snoozeMinutes: Int = AwarenessPreferences.DEFAULT_NAP_SNOOZE_MINUTES,
        context: Context? = appContext
    ) {
        val activeId = _napAlarmState.value.activeSessionId.takeIf { it > 0L }
            ?: activeSessions.value.firstOrNull {
                it.activityType == "SLEEP" && (it.subType == "NAP" || it.subType == "DAY_NAP")
            }?.id
            ?: return
        if (context != null) {
            NapAlarmController.snoozeNapAlarm(context, activeId, snoozeMinutes)
            refreshNapAlarmState()
        } else {
            val next = System.currentTimeMillis() + snoozeMinutes.coerceAtLeast(1) * 60_000L
            awarenessPreferences?.setNapAlarmSnoozed(activeId, next)
            _napAlarmState.value = _napAlarmState.value.copy(
                activeSessionId = activeId,
                alarmTriggerAtMillis = next,
                isRinging = false,
                isSnoozed = true,
                isAlarmStoppedKeepSleeping = false
            )
        }
    }

    fun stopNapAlarmKeepSleeping(context: Context? = appContext) {
        val activeId = _napAlarmState.value.activeSessionId.takeIf { it > 0L }
            ?: activeSessions.value.firstOrNull {
                it.activityType == "SLEEP" && (it.subType == "NAP" || it.subType == "DAY_NAP")
            }?.id
            ?: return
        if (context != null) {
            NapAlarmController.stopAlarmKeepSleeping(context, activeId)
            refreshNapAlarmState()
        } else {
            awarenessPreferences?.setNapAlarmStoppedKeepSleeping(activeId)
            _napAlarmState.value = _napAlarmState.value.copy(
                activeSessionId = activeId,
                alarmTriggerAtMillis = 0L,
                isRinging = false,
                isSnoozed = false,
                isAlarmStoppedKeepSleeping = true
            )
        }
    }

    fun recordRetroactiveSleep(
        dateKey: String,
        bedTime: String,
        wakeTime: String,
        durationMinutes: Long,
        startMillis: Long,
        endMillis: Long
    ) {
        if (dateKey in _dismissedMissedSleepDates.value) {
            _dismissedMissedSleepDates.value = _dismissedMissedSleepDates.value - dateKey
            layoutPreferences?.clearDismissedMissedSleepDate(dateKey)
        }
        viewModelScope.launch {
            repository.recordRetroactiveSleep(
                dateKey = dateKey,
                bedTime = bedTime,
                wakeTime = wakeTime,
                durationMinutes = durationMinutes,
                startMillis = startMillis,
                endMillis = endMillis
            )
        }
    }

    fun recordRetroactiveNap(
        dateKey: String,
        startMillis: Long,
        endMillis: Long,
        durationMinutes: Long,
        note: String = ""
    ) {
        viewModelScope.launch {
            repository.recordRetroactiveNap(
                dateKey = dateKey,
                startMillis = startMillis,
                endMillis = endMillis,
                durationMinutes = durationMinutes,
                note = note
            )
        }
    }

    fun recordWakeUpWithoutTimer(
        dateKey: String = _selectedDateKey.value,
        onWakeRecorded: ((wakeTimeStr: String, isBedMissing: Boolean) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val result = repository.recordWakeUpWithoutTimer(dateKey)
            onWakeRecorded?.invoke(result.first, result.second)
        }
    }

    fun recordManualBedtime(
        dateKey: String = _selectedDateKey.value,
        bedTime: String,
        onBedtimeRecorded: ((isWakeMissing: Boolean) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val isWakeMissing = repository.recordManualBedtime(dateKey, bedTime)
            onBedtimeRecorded?.invoke(isWakeMissing)
        }
    }

    fun startReadingSession(book: BookEntity? = _selectedBookForSession.value, context: Context? = null) {
        val targetBook = book
            ?: _selectedBookForSession.value
            ?: allBooks.value.firstOrNull { it.status == BookStatus.READING }
            ?: return
        dismissInterruptedReadingSession(context)
        viewModelScope.launch {
            repository.startSession(
                activityType = "READING",
                subType = "READING",
                dateKey = _selectedDateKey.value,
                bookId = targetBook.id,
                bookTitle = targetBook.title
            )
        }
    }

    fun continueInterruptedReadingSession(context: Context? = null) {
        val interrupted = _interruptedReadingSession.value
            ?: awarenessPreferences?.getInterruptedSession()?.takeIf { it.activityType == "READING" }
            ?: return

        val matchedBook = interrupted.bookId?.let { id -> allBooks.value.find { it.id == id } }
            ?: allBooks.value.firstOrNull { it.status == BookStatus.READING }

        if (matchedBook != null) {
            selectBookForSession(matchedBook)
        }

        val targetBookId = interrupted.bookId ?: matchedBook?.id
        val targetBookTitle = interrupted.bookTitle ?: matchedBook?.title

        dismissInterruptedReadingSession(context)
        viewModelScope.launch {
            val activeReading = repository.observeActiveSessions().first().any { it.activityType == "READING" }
            if (!activeReading) {
                repository.startSession(
                    activityType = "READING",
                    subType = "READING",
                    dateKey = dateFormat.format(Date()),
                    bookId = targetBookId,
                    bookTitle = targetBookTitle
                )
            }
        }
    }

    fun dismissInterruptedReadingSession(context: Context? = null) {
        awarenessPreferences?.clearInterruptedSession()
        _interruptedReadingSession.value = null
        if (context != null) {
            NotificationHelper.cancelNotification(context, NotificationHelper.NOTIFICATION_ID_CALL_PAUSE)
        }
    }

    override fun onCleared() {
        awarenessPreferences?.unregisterPreferenceChangeListener(awarenessPrefsListener)
        super.onCleared()
    }

    // Book Management Actions
    fun addBook(title: String) {
        viewModelScope.launch {
            repository.addBook(title)
        }
    }

    fun addBookAndTagSession(sessionId: Long, title: String) {
        viewModelScope.launch {
            val bookId = repository.addBook(title)
            if (bookId > 0) {
                repository.updateSessionBook(sessionId, bookId, title.trim())
            }
        }
    }

    fun updateBookTitle(id: Long, newTitle: String) {
        viewModelScope.launch {
            repository.updateBookTitle(id, newTitle)
        }
    }

    fun markBookAsReading(id: Long) {
        viewModelScope.launch {
            repository.markBookAsReading(id)
        }
    }

    fun markBookAsCompleted(id: Long) {
        viewModelScope.launch {
            repository.markBookAsCompleted(id)
            if (_selectedBookForSession.value?.id == id) {
                val nextReading = allBooks.value.firstOrNull { it.id != id && it.status == BookStatus.READING }
                _selectedBookForSession.value = nextReading
                layoutPreferences?.saveSelectedBookId(nextReading?.id)
                repository.firestoreSync?.syncSelectedTimerBook(nextReading?.id, nextReading?.title)
            }
        }
    }

    fun rereadBook(id: Long) {
        viewModelScope.launch {
            repository.rereadBook(id)
        }
    }

    fun incrementBookCompletion(id: Long) {
        viewModelScope.launch {
            repository.incrementBookCompletion(id)
        }
    }

    fun deleteBook(id: Long) {
        viewModelScope.launch {
            repository.deleteBook(id)
            if (_selectedBookForSession.value?.id == id) {
                val nextReading = allBooks.value.firstOrNull { it.id != id && it.status == BookStatus.READING }
                _selectedBookForSession.value = nextReading
                layoutPreferences?.saveSelectedBookId(nextReading?.id)
                repository.firestoreSync?.syncSelectedTimerBook(nextReading?.id, nextReading?.title)
            }
        }
    }

    fun updateSessionBook(sessionId: Long, book: BookEntity?) {
        viewModelScope.launch {
            repository.updateSessionBook(
                sessionId = sessionId,
                bookId = book?.id,
                bookTitle = book?.title
            )
        }
    }

    fun stopSession(sessionId: Long) {
        viewModelScope.launch {
            if (_napAlarmState.value.activeSessionId == sessionId ||
                activeSessions.value.any { it.id == sessionId && it.activityType == "SLEEP" && (it.subType == "NAP" || it.subType == "DAY_NAP") }
            ) {
                appContext?.let { NapAlarmController.onNapSessionEnded(it, sessionId) }
                awarenessPreferences?.clearNapAlarmState()
                refreshNapAlarmState()
            }
            repository.stopSession(sessionId)
            val todayStr = dateFormat.format(Date())
            if (_selectedDateKey.value < todayStr) {
                _selectedDateKey.value = todayStr
                isUserExplicitlyViewingPastDate = false
            }
        }
    }

    fun toggleLectureWatched(watched: Boolean) {
        viewModelScope.launch {
            repository.setLectureWatched(_selectedDateKey.value, watched)
        }
    }

    fun toggleChanted16Rounds(chanted: Boolean) {
        viewModelScope.launch {
            repository.setChanted16Rounds(_selectedDateKey.value, chanted)
        }
    }

    fun toggleMayaAttack(attacked: Boolean) {
        viewModelScope.launch {
            repository.setMayaAttack(_selectedDateKey.value, attacked)
        }
    }

    fun updateBedAndWakeTimes(bedTime: String?, wakeTime: String?) {
        viewModelScope.launch {
            repository.updateTimes(_selectedDateKey.value, bedTime, wakeTime)
        }
    }

    fun updateSleepSessionTimes(sessionId: Long, startTimeMillis: Long, endTimeMillis: Long?) {
        viewModelScope.launch {
            if (endTimeMillis != null &&
                (_napAlarmState.value.activeSessionId == sessionId ||
                    activeSessions.value.any { it.id == sessionId && it.activityType == "SLEEP" && (it.subType == "NAP" || it.subType == "DAY_NAP") })
            ) {
                appContext?.let { NapAlarmController.onNapSessionEnded(it, sessionId) }
                awarenessPreferences?.clearNapAlarmState()
                refreshNapAlarmState()
            }
            repository.updateSleepSessionTimes(sessionId, startTimeMillis, endTimeMillis)
        }
    }

    fun updateReadingSessionTimes(sessionId: Long, startTimeMillis: Long, endTimeMillis: Long?) {
        viewModelScope.launch {
            repository.updateReadingSessionTimes(sessionId, startTimeMillis, endTimeMillis)
        }
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            if (_napAlarmState.value.activeSessionId == sessionId ||
                activeSessions.value.any { it.id == sessionId && it.activityType == "SLEEP" && (it.subType == "NAP" || it.subType == "DAY_NAP") }
            ) {
                appContext?.let { NapAlarmController.onNapSessionEnded(it, sessionId) }
                awarenessPreferences?.clearNapAlarmState()
                refreshNapAlarmState()
            }
            repository.deleteSession(sessionId)
        }
    }

    fun updateDailyNotes(notes: String, dateKey: String = _selectedDateKey.value) {
        viewModelScope.launch {
            repository.updateDailyNotes(dateKey, notes)
        }
    }

    // Checklist Operations
    fun addChecklistItem(title: String) {
        viewModelScope.launch {
            repository.addChecklistItem(title)
        }
    }

    fun deleteChecklistItem(itemId: Long) {
        viewModelScope.launch {
            repository.deleteChecklistItem(itemId)
        }
    }

    fun updateChecklistItemTitle(itemId: Long, newTitle: String) {
        viewModelScope.launch {
            repository.updateChecklistItemTitle(itemId, newTitle)
        }
    }

    fun toggleChecklistItem(itemId: Long, isCompleted: Boolean) {
        viewModelScope.launch {
            repository.setChecklistCompletion(_selectedDateKey.value, itemId, isCompleted)
        }
    }



    fun generateDailyReportText(
        dateKey: String = _selectedDateKey.value,
        userName: String? = resolveShareDisplayName(),
        includedFields: Set<DailyShareField> = _dailyShareFields.value,
        customHeader: String = _dailyShareHeader.value,
        customFooter: String = _dailyShareFooter.value,
        includeAppFooter: Boolean = _dailyIncludeAppFooter.value
    ): String {
        val sessions = currentDaySessions.value
        val summary = currentDaySummary.value
        val checklist = currentDayChecklistEntries.value

        val sleepSessions = sessions.filter { it.activityType == "SLEEP" }
        val readingSessions = sessions.filter { it.activityType == "READING" }

        val totalSleepMins = sleepSessions.sumOf { it.durationMinutes }
        val totalReadMins = readingSessions.sumOf { it.durationMinutes }

        val sleepHours = totalSleepMins / 60
        val sleepRemainMins = totalSleepMins % 60

        val readHours = totalReadMins / 60
        val readRemainMins = totalReadMins % 60

        val lectureStatus = if (summary?.prabhupadaLectureWatched == true) "✅ Completed" else "❌ Not yet"
        val chantedStatus = if (summary?.chanted16Rounds == true) "✅ Completed" else "❌ Not yet"
        val mayaStatus = if (summary?.strongMayaAttack == true) "⚠️ Yes (Faced strong attack)" else "🛡️ No"
        val nightSleepSession = sleepSessions
            .filter { it.subType != "NAP" && it.subType != "DAY_NAP" }
            .maxByOrNull { it.endTimeMillis ?: it.startTimeMillis }
        val wake = summary?.wakeUpTime?.takeIf { it.isNotBlank() }
            ?: nightSleepSession?.endTimeMillis?.let { TimerHelpers.formatTime(it) }
            ?: "Logged via sessions"
        val bed = summary?.bedTimePreviousNight?.takeIf { it.isNotBlank() }
            ?: nightSleepSession?.let { TimerHelpers.formatTime(it.startTimeMillis) }
            ?: "Logged via sessions"

        val formattedDate = formatDisplayDate(dateKey)
        val trimmedHeader = customHeader.trim()
        val trimmedFooter = customFooter.trim()

        return buildString {
            if (trimmedHeader.isNotEmpty()) {
                appendLine(trimmedHeader)
                appendLine()
            }
            appendLine("🌅 Daily Sadhana & Activity Log")
            appendLine("📅 $formattedDate")
            if (!userName.isNullOrBlank()) {
                appendLine("👤 $userName")
            }
            val hasCoreFields = includedFields.any {
                it == DailyShareField.SLEEP ||
                    it == DailyShareField.READING ||
                    it == DailyShareField.CHANTING ||
                    it == DailyShareField.LECTURES ||
                    it == DailyShareField.MAYA_ATTACK
            }
            if (hasCoreFields) {
                appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━")
            }
            if (DailyShareField.SLEEP in includedFields) {
                appendLine("🛌 Total Sleep: ${sleepHours}h ${sleepRemainMins}m")
                if (summary?.wakeUpTime != null || summary?.bedTimePreviousNight != null || nightSleepSession != null) {
                    appendLine("   • Bedtime: $bed | Wake: $wake")
                }
                if (sleepSessions.size > 1) {
                    appendLine("   • Sessions: ${sleepSessions.size} (incl. naps)")
                }
            }
            if (DailyShareField.READING in includedFields) {
                appendLine("📖 Book Reading: ${readHours}h ${readRemainMins}m (${readingSessions.size} sessions)")
            }
            if (DailyShareField.CHANTING in includedFields) {
                appendLine("📿 Chanting completed at morning: $chantedStatus")
            }
            if (DailyShareField.LECTURES in includedFields) {
                appendLine("🎧 Prabhupada Lectures: $lectureStatus")
            }
            if (DailyShareField.MAYA_ATTACK in includedFields) {
                appendLine("⚔️ Strong Maya Attack: $mayaStatus")
            }

            if (DailyShareField.CHECKLIST in includedFields && checklist.isNotEmpty()) {
                val completedCount = checklist.count { it.isCompleted }
                appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━")
                appendLine("📋 Daily Checklist: $completedCount/${checklist.size} completed")
                checklist.forEach { entry ->
                    val statusMark = if (entry.isCompleted) "✅" else "⬜"
                    appendLine("   $statusMark ${entry.item.title}")
                }
            }

            if (DailyShareField.NOTES in includedFields && !summary?.notes.isNullOrBlank()) {
                appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━")
                appendLine("📝 Notes & Learnings:")
                appendLine(summary?.notes?.trim())
            }

            if (trimmedFooter.isNotEmpty() || includeAppFooter) {
                appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━")
                if (trimmedFooter.isNotEmpty()) {
                    appendLine(trimmedFooter)
                }
                if (includeAppFooter) {
                    appendLine("✨ Logged with Daily Sadhana Tracker")
                }
            }
        }
    }

    fun generateConsolidatedReportText(
        period: PeriodFilter = _selectedPeriod.value,
        userName: String? = resolveShareDisplayName(),
        includedFields: Set<ConsolidatedShareField> = _consolidatedShareFields.value,
        customHeader: String = _consolidatedShareHeader.value,
        customFooter: String = _consolidatedShareFooter.value,
        includeAppFooter: Boolean = _consolidatedIncludeAppFooter.value
    ): String {
        val report = consolidatedReport.value
        val avgSleepHours = (report.averageSleepMinutes / 60).toInt()
        val avgSleepRemainMins = (report.averageSleepMinutes % 60).toInt()

        val totalSleepHours = report.totalSleepMinutes / 60
        val totalSleepRemainMins = report.totalSleepMinutes % 60

        val avgReadHours = (report.averageReadingMinutes / 60).toInt()
        val avgReadRemainMins = (report.averageReadingMinutes % 60).toInt()

        val totalReadHours = report.totalReadingMinutes / 60
        val totalReadRemainMins = report.totalReadingMinutes % 60

        val trimmedHeader = customHeader.trim()
        val trimmedFooter = customFooter.trim()

        return buildString {
            if (trimmedHeader.isNotEmpty()) {
                appendLine(trimmedHeader)
                appendLine()
            }
            appendLine("📊 Consolidated Sadhana Report (${report.rangeSubtitle})")
            if (!userName.isNullOrBlank()) {
                appendLine("👤 $userName | 📅 Across ${report.totalDays} Days")
            } else {
                appendLine("📅 Across ${report.totalDays} Days")
            }
            if (includedFields.isNotEmpty()) {
                appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━")
            }
            if (ConsolidatedShareField.SLEEP in includedFields) {
                appendLine("🛌 Sleep Average: ${avgSleepHours}h ${avgSleepRemainMins}m / day (${report.loggedSleepDays} of ${report.totalDays} days logged • ${report.sleepTrend.badgeLabel})")
                appendLine("   • Total Sleep: ${totalSleepHours}h ${totalSleepRemainMins}m")
            }
            if (ConsolidatedShareField.READING in includedFields) {
                appendLine("📖 Reading Average: ${avgReadHours}h ${avgReadRemainMins}m / day (${report.readingTrend.badgeLabel})")
                appendLine("   • Total Reading: ${totalReadHours}h ${totalReadRemainMins}m")
            }
            if (ConsolidatedShareField.LECTURES in includedFields) {
                appendLine("🎧 Lecture Consistency: ${report.lectureWatchedDays}/${report.totalDays} days (${report.consistencyPercentage}%)")
            }
            if (ConsolidatedShareField.CHANTING in includedFields) {
                appendLine("📿 Chanting completed at morning: ${report.chanted16RoundsDays}/${report.totalDays} days (${report.chantedConsistencyPercentage}%)")
            }
            if (ConsolidatedShareField.CHECKLIST in includedFields) {
                appendLine("✅ Daily Checklist Avg: ${report.averageChecklistPercent}% (${report.checklistTrend.badgeLabel})")
            }
            if (ConsolidatedShareField.MAYA_ATTACK in includedFields) {
                appendLine("⚔️ Maya Attack Days: ${report.mayaAttackDays}/${report.totalDays} days")
                val daysSince = report.mayaInsights.daysSinceLastAttack
                if (daysSince != null) {
                    appendLine("🛡️ Clean Streak: $daysSince days since last attack (${report.mayaInsights.lastAttackDisplay})")
                } else if (report.mayaInsights.currentCleanStreakDays > 0) {
                    appendLine("🛡️ Clean Streak: ${report.mayaInsights.currentCleanStreakDays} days attack-free")
                }
            }
            if (trimmedFooter.isNotEmpty() || includeAppFooter) {
                appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━")
                if (trimmedFooter.isNotEmpty()) {
                    appendLine(trimmedFooter)
                }
                if (includeAppFooter) {
                    appendLine("✨ Logged with Daily Sadhana Tracker")
                }
            }
        }
    }

    @androidx.annotation.VisibleForTesting
    internal var priorityClockMillisProvider: () -> Long = { System.currentTimeMillis() }

    fun resolveTopPendingTodoItemId(
        checklistToday: List<ChecklistEntry> = currentDayChecklistEntries.value,
        nowMillis: Long = priorityClockMillisProvider()
    ): Long? {
        val activeIds = checklistToday.map { it.item.id }
        val excluded = currentNormalizedExcludedPriorityItems(activeIds)
        val tiers = currentNormalizedPriorityTiers(activeIds, excluded)
        val skipRules = currentNormalizedPrioritySkipRules(activeIds)
        return resolveTopPendingTodoIdFromData(
            checklistToday = checklistToday,
            priorityTiers = tiers,
            skipRules = skipRules,
            nowMillis = nowMillis,
            excludedItems = excluded
        )
    }

    fun resolveQuickPulsePriorityAction(
        nowMillis: Long = priorityClockMillisProvider(),
        currentScreen: SubScreenKey? = null,
        visitedScreens: Set<SubScreenKey> = emptySet()
    ): QuickPulsePriorityAction = resolveQuickPulsePriorityStep(
        nowMillis = nowMillis,
        currentScreen = currentScreen,
        visitedScreens = visitedScreens
    ).action

    fun resolveQuickPulsePriorityStep(
        nowMillis: Long = priorityClockMillisProvider(),
        currentScreen: SubScreenKey? = null,
        visitedScreens: Set<SubScreenKey> = emptySet()
    ): QuickPulsePriorityResolution {
        val todayKey = AnalyticsHelper.formatDateKey(nowMillis)
        val sessionsToday = if (_selectedDateKey.value == todayKey) {
            currentDaySessions.value
        } else {
            allSessions.value.filter { it.dateKey == todayKey }
        }
        val summaryToday = if (_selectedDateKey.value == todayKey) {
            currentDaySummary.value
        } else {
            allSummaries.value.firstOrNull { it.dateKey == todayKey }
        }
        val checklistToday = currentDayChecklistEntries.value
        val targetReadingMinutes = computeReadingTargetMinutes(
            sessions = allSessions.value,
            summaries = allSummaries.value,
            checklistCompletions = allChecklistCompletions.value,
            nowMillis = nowMillis
        )
        val activeIds = checklistToday.map { it.item.id }
        val excluded = currentNormalizedExcludedPriorityItems(activeIds)
        val priorityTiers = currentNormalizedPriorityTiers(activeIds, excluded)
        val skipRules = currentNormalizedPrioritySkipRules(activeIds)
        return resolvePriorityStepFromData(
            summaryToday = summaryToday,
            sessionsToday = sessionsToday,
            checklistToday = checklistToday,
            targetReadingMinutes = targetReadingMinutes,
            nowMillis = nowMillis,
            currentScreen = currentScreen,
            visitedScreens = visitedScreens,
            priorityTiers = priorityTiers,
            skipRules = skipRules,
            excludedItems = excluded
        )
    }

    companion object {
        const val MORNING_CHANTING_CUTOFF_HOUR = 12

        fun resolveTopPendingTodoIdFromData(
            checklistToday: List<ChecklistEntry>,
            priorityTiers: List<List<PriorityItemKey>>? = null,
            skipRules: Map<PriorityItemKey, PrioritySkipRule>? = null,
            nowMillis: Long = System.currentTimeMillis(),
            excludedItems: Set<PriorityItemKey> = emptySet()
        ): Long? {
            val activeIds = checklistToday.map { it.item.id }
            val normalizedExcluded = PriorityExcludedItems.normalize(excludedItems, activeIds)
            val normalized = ActivityPriorityOrder.normalizeTiers(
                priorityTiers ?: ActivityPriorityOrder.defaultTiers(activeIds),
                activeIds,
                normalizedExcluded
            )
            val normalizedSkipRules = PrioritySkipRules.normalize(skipRules, activeIds)
            val pendingById = checklistToday
                .filter {
                    val todoKey = PriorityItemKey.TodoItem(it.item.id)
                    !it.isCompleted &&
                        todoKey !in normalizedExcluded &&
                        !PrioritySkipRules.isSkipped(normalizedSkipRules, todoKey, nowMillis)
                }
                .associateBy { it.item.id }
            if (pendingById.isEmpty()) return null
            normalized.forEach { tier ->
                tier.forEach { key ->
                    if (key is PriorityItemKey.TodoItem && key.itemId in pendingById) {
                        return key.itemId
                    }
                }
            }
            return pendingById.keys.firstOrNull()
        }

        fun computeReadingTargetMinutes(
            sessions: List<ActivitySession>,
            summaries: List<DailySummary>,
            checklistCompletions: List<DailyChecklistCompletion>,
            nowMillis: Long = System.currentTimeMillis()
        ): Long {
            val todayKey = AnalyticsHelper.formatDateKey(nowMillis)
            val twoWeekDates = AnalyticsHelper.resolveDateRange(
                period = PeriodFilter.TWO_WEEKS,
                customRange = CustomDateRange(),
                existingDateKeys = emptyList(),
                nowMillis = nowMillis
            ).first
            val twoWeekDateSet = twoWeekDates.toSet()
            val twoWeekWindowStart = twoWeekDates.firstOrNull() ?: todayKey

            val allHistoricalDateKeys = (
                sessions.map { it.dateKey } +
                    summaries.map { it.dateKey } +
                    checklistCompletions.map { it.dateKey }
                ).filter { it.isNotBlank() && it < todayKey }
            val earliestHistoryDate = allHistoricalDateKeys.minOrNull()
            val hasTwoWeeksData = earliestHistoryDate != null && earliestHistoryDate <= twoWeekWindowStart

            if (hasTwoWeeksData) {
                val twoWeekReadingTotal = sessions
                    .filter { it.activityType == "READING" && it.dateKey in twoWeekDateSet && !it.isRunning }
                    .sumOf { it.durationMinutes }
                return if (twoWeekReadingTotal > 0L) maxOf(1L, twoWeekReadingTotal / 14L) else 1L
            }

            // Fallback before 14 days of history are available: average across logged prior reading days, or 1m if brand new
            val priorReadingSessions = sessions.filter {
                it.activityType == "READING" && it.dateKey < todayKey && !it.isRunning && it.durationMinutes > 0L
            }
            if (priorReadingSessions.isNotEmpty()) {
                val distinctDays = priorReadingSessions.map { it.dateKey }.distinct().size.coerceAtLeast(1)
                val avg = priorReadingSessions.sumOf { it.durationMinutes } / distinctDays
                return maxOf(1L, avg)
            }
            return 1L
        }

        fun resolvePriorityActionFromData(
            summaryToday: DailySummary?,
            sessionsToday: List<ActivitySession>,
            checklistToday: List<ChecklistEntry>,
            targetReadingMinutes: Long,
            nowMillis: Long = System.currentTimeMillis(),
            currentScreen: SubScreenKey? = null,
            visitedScreens: Set<SubScreenKey> = emptySet(),
            priorityTiers: List<List<PriorityItemKey>>? = null,
            skipRules: Map<PriorityItemKey, PrioritySkipRule>? = null,
            excludedItems: Set<PriorityItemKey> = emptySet()
        ): QuickPulsePriorityAction = resolvePriorityStepFromData(
            summaryToday = summaryToday,
            sessionsToday = sessionsToday,
            checklistToday = checklistToday,
            targetReadingMinutes = targetReadingMinutes,
            nowMillis = nowMillis,
            currentScreen = currentScreen,
            visitedScreens = visitedScreens,
            priorityTiers = priorityTiers,
            skipRules = skipRules,
            excludedItems = excludedItems
        ).action

        fun resolvePriorityStepFromData(
            summaryToday: DailySummary?,
            sessionsToday: List<ActivitySession>,
            checklistToday: List<ChecklistEntry>,
            targetReadingMinutes: Long,
            nowMillis: Long = System.currentTimeMillis(),
            currentScreen: SubScreenKey? = null,
            visitedScreens: Set<SubScreenKey> = emptySet(),
            priorityTiers: List<List<PriorityItemKey>>? = null,
            skipRules: Map<PriorityItemKey, PrioritySkipRule>? = null,
            excludedItems: Set<PriorityItemKey> = emptySet()
        ): QuickPulsePriorityResolution {
            val activeTodoIds = checklistToday.map { it.item.id }
            val normalizedExcluded = PriorityExcludedItems.normalize(excludedItems, activeTodoIds)
            val normalizedSkipRules = PrioritySkipRules.normalize(skipRules, activeTodoIds)

            val savedReadingMins = sessionsToday
                .filter { it.activityType == "READING" && !it.isRunning }
                .sumOf { it.durationMinutes }
            val activeReadingElapsedMins = sessionsToday
                .filter { it.activityType == "READING" && it.isRunning }
                .sumOf { ((nowMillis - it.startTimeMillis).coerceAtLeast(0L) / 60_000L) }
            val todayReadingMinutes = savedReadingMins + activeReadingElapsedMins
            val safeTargetMinutes = maxOf(1L, targetReadingMinutes)

            val chantingPending = summaryToday?.chanted16Rounds != true
            val readingPending = todayReadingMinutes < safeTargetMinutes
            val lecturePending = summaryToday?.prabhupadaLectureWatched != true
            val checklistById = checklistToday.associateBy { it.item.id }

            fun isPending(key: PriorityItemKey): Boolean {
                if (key in normalizedExcluded) {
                    return false
                }
                if (PrioritySkipRules.isSkipped(normalizedSkipRules, key, nowMillis)) {
                    return false
                }
                return when (key) {
                    PriorityItemKey.Chanting -> chantingPending
                    PriorityItemKey.Reading -> readingPending
                    PriorityItemKey.Lecture -> lecturePending
                    is PriorityItemKey.TodoItem -> checklistById[key.itemId]?.let { !it.isCompleted } == true
                }
            }

            val normalizedTiers = ActivityPriorityOrder.normalizeTiers(
                priorityTiers ?: ActivityPriorityOrder.defaultTiers(activeTodoIds),
                activeTodoIds,
                normalizedExcluded
            )
            val pendingTiers = normalizedTiers
                .map { tier -> tier.filter(::isPending) }
                .filter { it.isNotEmpty() }

            val pendingScreens = pendingTiers
                .flatten()
                .map { it.toSubScreenKey() }
                .toSet()

            val topPendingTodoId = resolveTopPendingTodoIdFromData(
                checklistToday = checklistToday,
                priorityTiers = normalizedTiers,
                skipRules = normalizedSkipRules,
                nowMillis = nowMillis,
                excludedItems = normalizedExcluded
            )

            if (pendingScreens.isEmpty()) {
                return QuickPulsePriorityResolution(
                    action = QuickPulsePriorityAction.AllCompleted,
                    visitedScreens = emptySet(),
                    highlightedTodoItemId = null
                )
            }

            if (currentScreen != null && pendingScreens == setOf(currentScreen)) {
                return QuickPulsePriorityResolution(
                    action = QuickPulsePriorityAction.OnlyCurrentRemaining,
                    visitedScreens = setOf(currentScreen),
                    highlightedTodoItemId = if (currentScreen == SubScreenKey.DAILY_TODO) topPendingTodoId else null
                )
            }

            val isPriorityScreen = currentScreen in pendingScreens ||
                currentScreen == SubScreenKey.CHANTING ||
                currentScreen == SubScreenKey.READING ||
                currentScreen == SubScreenKey.LECTURES ||
                currentScreen == SubScreenKey.DAILY_TODO

            val effectiveVisited = if (currentScreen != null && isPriorityScreen) {
                visitedScreens + currentScreen
            } else {
                visitedScreens
            }

            val remainingUnvisited = pendingScreens - effectiveVisited
            val didWrap = remainingUnvisited.isEmpty()
            val candidateScreens = if (didWrap) {
                if (currentScreen != null && isPriorityScreen) pendingScreens - currentScreen else pendingScreens
            } else {
                remainingUnvisited
            }
            val baseVisited = if (didWrap) emptySet() else effectiveVisited

            // Pick the highest-priority tier that contains at least one candidate screen.
            val winningTierKeys = pendingTiers
                .firstOrNull { tier -> tier.any { it.toSubScreenKey() in candidateScreens } }
                ?.filter { it.toSubScreenKey() in candidateScreens }
                ?: return QuickPulsePriorityResolution(
                    action = QuickPulsePriorityAction.AllCompleted,
                    visitedScreens = emptySet()
                )

            // Deduplicate by SubScreenKey while preserving first (highest-priority) todo item per tier.
            val distinctByScreen = LinkedHashMap<SubScreenKey, PriorityItemKey>()
            winningTierKeys.forEach { key ->
                val screen = key.toSubScreenKey()
                if (screen !in distinctByScreen) {
                    distinctByScreen[screen] = key
                }
            }

            if (distinctByScreen.size == 1) {
                val singleKey = distinctByScreen.values.first()
                return when (singleKey) {
                    PriorityItemKey.Chanting -> QuickPulsePriorityResolution(
                        action = QuickPulsePriorityAction.OpenChanting,
                        visitedScreens = baseVisited + SubScreenKey.CHANTING
                    )
                    PriorityItemKey.Reading -> QuickPulsePriorityResolution(
                        action = QuickPulsePriorityAction.OpenReading,
                        visitedScreens = baseVisited + SubScreenKey.READING
                    )
                    PriorityItemKey.Lecture -> QuickPulsePriorityResolution(
                        action = QuickPulsePriorityAction.OpenLecture,
                        visitedScreens = baseVisited + SubScreenKey.LECTURES
                    )
                    is PriorityItemKey.TodoItem -> QuickPulsePriorityResolution(
                        action = QuickPulsePriorityAction.OpenDailyTodo,
                        visitedScreens = baseVisited + SubScreenKey.DAILY_TODO,
                        highlightedTodoItemId = singleKey.itemId
                    )
                }
            }

            if (distinctByScreen.keys == setOf(SubScreenKey.READING, SubScreenKey.LECTURES)) {
                return QuickPulsePriorityResolution(
                    action = QuickPulsePriorityAction.ChooseReadingOrLecture(
                        todayReadingMinutes = todayReadingMinutes,
                        targetReadingMinutes = safeTargetMinutes
                    ),
                    visitedScreens = baseVisited
                )
            }

            val options = distinctByScreen.values.map { key ->
                when (key) {
                    PriorityItemKey.Chanting -> PriorityChoiceOption.Chanting
                    PriorityItemKey.Reading -> PriorityChoiceOption.Reading(
                        todayReadingMinutes = todayReadingMinutes,
                        targetReadingMinutes = safeTargetMinutes
                    )
                    PriorityItemKey.Lecture -> PriorityChoiceOption.Lecture
                    is PriorityItemKey.TodoItem -> PriorityChoiceOption.TodoItem(
                        itemId = key.itemId,
                        title = checklistById[key.itemId]?.item?.title ?: "Daily Todo"
                    )
                }
            }
            return QuickPulsePriorityResolution(
                action = QuickPulsePriorityAction.ChoosePriorityOptions(options),
                visitedScreens = baseVisited
            )
        }
    }

    class Factory(
        private val repository: TrackerRepository,
        private val layoutPreferences: LayoutPreferences? = null,
        private val authManager: AuthManager? = null,
        private val awarenessPreferences: AwarenessPreferences? = null,
        private val appContext: Context? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DailyTrackerViewModel(
                repository = repository,
                layoutPreferences = layoutPreferences,
                authManager = authManager,
                awarenessPreferences = awarenessPreferences,
                appContext = appContext
            ) as T
        }
    }
}
