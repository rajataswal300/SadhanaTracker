package com.example.data.prefs

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.ActivityPriorityOrder
import com.example.data.model.AppThemeMode
import com.example.data.model.ConsolidatedShareField
import com.example.data.model.DailyShareField
import com.example.data.model.HomeClockSettings
import com.example.data.model.PriorityExcludedItems
import com.example.data.model.PriorityItemKey
import com.example.data.model.PrioritySkipRule
import com.example.data.model.PrioritySkipRules
import com.example.data.model.QuickPulsePosition
import com.example.data.model.SectionType
import com.example.data.model.SubScreenAlignment
import com.example.data.model.SubScreenKey

class LayoutPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("sadhana_layout_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_SECTION_ORDER = "key_section_order"
        private const val KEY_SHARE_MANUALLY_MOVED = "key_share_manually_moved"
        private const val KEY_SELECTED_BOOK_ID = "key_selected_book_id"
        private const val KEY_CHECKLIST_DEFAULTS_SEEDED = "key_checklist_defaults_seeded"
        private const val KEY_AUTO_SEEDED_DEFAULT_CHECKLIST_ID = "key_auto_seeded_default_checklist_id"
        private const val KEY_DELETED_CHECKLIST_IDS = "key_deleted_checklist_ids"
        private const val KEY_DAILY_EXCLUDED_SHARE_FIELDS = "key_daily_excluded_share_fields"
        private const val KEY_CONSOLIDATED_EXCLUDED_SHARE_FIELDS = "key_consolidated_excluded_share_fields"
        private const val KEY_DAILY_SHARE_HEADER = "key_daily_share_header"
        private const val KEY_DAILY_SHARE_FOOTER = "key_daily_share_footer"
        private const val KEY_DAILY_INCLUDE_APP_FOOTER = "key_daily_include_app_footer"
        private const val KEY_CONSOLIDATED_SHARE_HEADER = "key_consolidated_share_header"
        private const val KEY_CONSOLIDATED_SHARE_FOOTER = "key_consolidated_share_footer"
        private const val KEY_CONSOLIDATED_INCLUDE_APP_FOOTER = "key_consolidated_include_app_footer"
        private const val KEY_QUICK_PULSE_POSITION = "key_quick_pulse_position"
        private const val KEY_SUBSCREEN_ALIGNMENT_PREFIX = "key_subscreen_alignment_"
        private const val KEY_APP_THEME_MODE = "key_app_theme_mode"
        private const val KEY_DISMISSED_MISSED_SLEEP_DATES = "key_dismissed_missed_sleep_dates"
        private const val MAX_DISMISSED_MISSED_SLEEP_DATES = 180
        private const val KEY_HOME_CLOCK_ENABLED = "key_home_clock_enabled"
        private const val KEY_HOME_CLOCK_SHOW_SECONDS = "key_home_clock_show_seconds"
        private const val KEY_HOME_CLOCK_CUSTOM_COLOR = "key_home_clock_custom_color"
        private const val KEY_HOME_CLOCK_FONT_SCALE = "key_home_clock_font_scale"
        private const val KEY_HOME_MOON_PHASE_ENABLED = "key_home_moon_phase_enabled"
        private const val KEY_READING_DIM_BRIGHTNESS = "key_reading_dim_brightness"
        private const val KEY_ACTIVITY_PRIORITY_ORDER = "key_activity_priority_order"
        private const val KEY_PRIORITY_SKIP_RULES = "key_priority_skip_rules"
        private const val KEY_PRIORITY_EXCLUDED_ITEMS = "key_priority_excluded_items"
        const val MIN_READING_DIM_BRIGHTNESS = 0.01f
        const val DEFAULT_READING_DIM_BRIGHTNESS = 0.05f
        const val MAX_READING_DIM_BRIGHTNESS = 0.45f
    }

    fun getSelectedBookId(): Long? {
        val id = prefs.getLong(KEY_SELECTED_BOOK_ID, -1L)
        return if (id != -1L) id else null
    }

    fun saveSelectedBookId(bookId: Long?) {
        if (bookId != null && bookId > 0) {
            prefs.edit().putLong(KEY_SELECTED_BOOK_ID, bookId).apply()
        } else {
            prefs.edit().remove(KEY_SELECTED_BOOK_ID).apply()
        }
    }

    fun isShareManuallyMoved(): Boolean {
        return prefs.getBoolean(KEY_SHARE_MANUALLY_MOVED, false)
    }

    fun getSectionOrder(): List<SectionType> {
        val raw = prefs.getString(KEY_SECTION_ORDER, null) ?: return SectionType.DEFAULT_ORDER
        val keys = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val loaded = keys.mapNotNull { SectionType.fromKey(it) }
            .filter { it != SectionType.SHEETS }
            .distinct()
            .toMutableList()

        // Ensure any newly added sections in future updates are included
        SectionType.DEFAULT_ORDER.forEach { s ->
            if (!loaded.contains(s)) {
                loaded.add(s)
            }
        }

        // By default, "Share Today's Sadhana Card" stays at the bottom unless manually moved
        if (!isShareManuallyMoved() && loaded.lastOrNull() != SectionType.SHARE) {
            loaded.remove(SectionType.SHARE)
            loaded.add(SectionType.SHARE)
            saveSectionOrder(loaded, shareManuallyMoved = false)
        }
        return loaded
    }

    fun saveSectionOrder(order: List<SectionType>, shareManuallyMoved: Boolean? = null) {
        val cleaned = order.filter { it != SectionType.SHEETS }.distinct()
        val raw = cleaned.joinToString(",") { it.name }
        val editor = prefs.edit().putString(KEY_SECTION_ORDER, raw)
        if (shareManuallyMoved != null) {
            editor.putBoolean(KEY_SHARE_MANUALLY_MOVED, shareManuallyMoved)
        }
        editor.apply()
    }

    fun isChecklistDefaultsSeeded(): Boolean {
        return prefs.getBoolean(KEY_CHECKLIST_DEFAULTS_SEEDED, false)
    }

    fun markChecklistDefaultsSeeded() {
        if (!isChecklistDefaultsSeeded()) {
            prefs.edit().putBoolean(KEY_CHECKLIST_DEFAULTS_SEEDED, true).apply()
        }
    }

    fun getAutoSeededChecklistItemId(): Long? {
        val id = prefs.getLong(KEY_AUTO_SEEDED_DEFAULT_CHECKLIST_ID, -1L)
        return if (id > 0L) id else null
    }

    fun setAutoSeededChecklistItemId(itemId: Long?) {
        if (itemId != null && itemId > 0L) {
            prefs.edit().putLong(KEY_AUTO_SEEDED_DEFAULT_CHECKLIST_ID, itemId).apply()
        } else {
            prefs.edit().remove(KEY_AUTO_SEEDED_DEFAULT_CHECKLIST_ID).apply()
        }
    }

    fun getDeletedChecklistIds(): Set<Long> {
        val raw = prefs.getString(KEY_DELETED_CHECKLIST_IDS, null).orEmpty()
        return raw.split(",").mapNotNull { it.trim().toLongOrNull() }.toSet()
    }

    fun addDeletedChecklistId(itemId: Long) {
        if (itemId <= 0L) return
        val updated = getDeletedChecklistIds() + itemId
        prefs.edit().putString(KEY_DELETED_CHECKLIST_IDS, updated.joinToString(",")).apply()
    }

    fun removeDeletedChecklistId(itemId: Long) {
        if (itemId <= 0L) return
        val current = getDeletedChecklistIds()
        if (itemId in current) {
            val updated = current - itemId
            prefs.edit().putString(KEY_DELETED_CHECKLIST_IDS, updated.joinToString(",")).apply()
        }
    }

    fun getDailyShareFields(): Set<DailyShareField> {
        val raw = prefs.getString(KEY_DAILY_EXCLUDED_SHARE_FIELDS, null).orEmpty()
        val excluded = raw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { DailyShareField.fromKey(it) }
            .toSet()
        return DailyShareField.entries.filterTo(linkedSetOf()) { it !in excluded }
    }

    fun saveDailyShareFields(included: Set<DailyShareField>) {
        val excludedRaw = DailyShareField.entries
            .filter { it !in included }
            .joinToString(",") { it.name }
        prefs.edit().putString(KEY_DAILY_EXCLUDED_SHARE_FIELDS, excludedRaw).apply()
    }

    fun getConsolidatedShareFields(): Set<ConsolidatedShareField> {
        val raw = prefs.getString(KEY_CONSOLIDATED_EXCLUDED_SHARE_FIELDS, null).orEmpty()
        val excluded = raw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { ConsolidatedShareField.fromKey(it) }
            .toSet()
        return ConsolidatedShareField.entries.filterTo(linkedSetOf()) { it !in excluded }
    }

    fun saveConsolidatedShareFields(included: Set<ConsolidatedShareField>) {
        val excludedRaw = ConsolidatedShareField.entries
            .filter { it !in included }
            .joinToString(",") { it.name }
        prefs.edit().putString(KEY_CONSOLIDATED_EXCLUDED_SHARE_FIELDS, excludedRaw).apply()
    }

    fun getDailyShareHeader(): String {
        return prefs.getString(KEY_DAILY_SHARE_HEADER, "").orEmpty()
    }

    fun saveDailyShareHeader(header: String) {
        prefs.edit().putString(KEY_DAILY_SHARE_HEADER, header).apply()
    }

    fun getDailyShareFooter(): String {
        return prefs.getString(KEY_DAILY_SHARE_FOOTER, "").orEmpty()
    }

    fun saveDailyShareFooter(footer: String) {
        prefs.edit().putString(KEY_DAILY_SHARE_FOOTER, footer).apply()
    }

    fun isDailyAppFooterIncluded(): Boolean {
        return prefs.getBoolean(KEY_DAILY_INCLUDE_APP_FOOTER, true)
    }

    fun saveDailyAppFooterIncluded(included: Boolean) {
        prefs.edit().putBoolean(KEY_DAILY_INCLUDE_APP_FOOTER, included).apply()
    }

    fun getConsolidatedShareHeader(): String {
        return prefs.getString(KEY_CONSOLIDATED_SHARE_HEADER, "").orEmpty()
    }

    fun saveConsolidatedShareHeader(header: String) {
        prefs.edit().putString(KEY_CONSOLIDATED_SHARE_HEADER, header).apply()
    }

    fun getConsolidatedShareFooter(): String {
        return prefs.getString(KEY_CONSOLIDATED_SHARE_FOOTER, "").orEmpty()
    }

    fun saveConsolidatedShareFooter(footer: String) {
        prefs.edit().putString(KEY_CONSOLIDATED_SHARE_FOOTER, footer).apply()
    }

    fun isConsolidatedAppFooterIncluded(): Boolean {
        return prefs.getBoolean(KEY_CONSOLIDATED_INCLUDE_APP_FOOTER, true)
    }

    fun saveConsolidatedAppFooterIncluded(included: Boolean) {
        prefs.edit().putBoolean(KEY_CONSOLIDATED_INCLUDE_APP_FOOTER, included).apply()
    }

    fun getQuickPulsePosition(): QuickPulsePosition {
        val raw = prefs.getString(KEY_QUICK_PULSE_POSITION, null)
        return QuickPulsePosition.fromKey(raw) ?: QuickPulsePosition.DEFAULT
    }

    fun saveQuickPulsePosition(position: QuickPulsePosition) {
        prefs.edit().putString(KEY_QUICK_PULSE_POSITION, position.name).apply()
    }

    fun getSubScreenAlignment(screen: SubScreenKey): SubScreenAlignment {
        val raw = prefs.getString("$KEY_SUBSCREEN_ALIGNMENT_PREFIX${screen.prefKey}", null)
        return SubScreenAlignment.fromKey(raw) ?: SubScreenAlignment.DEFAULT
    }

    fun saveSubScreenAlignment(screen: SubScreenKey, alignment: SubScreenAlignment) {
        prefs.edit().putString("$KEY_SUBSCREEN_ALIGNMENT_PREFIX${screen.prefKey}", alignment.name).apply()
    }

    fun getAppThemeMode(): AppThemeMode {
        val raw = prefs.getString(KEY_APP_THEME_MODE, null)
        return AppThemeMode.fromKey(raw) ?: AppThemeMode.DEFAULT
    }

    fun saveAppThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_APP_THEME_MODE, mode.name).apply()
    }

    fun getHomeClockSettings(): HomeClockSettings {
        val enabled = prefs.getBoolean(KEY_HOME_CLOCK_ENABLED, false)
        val showSeconds = prefs.getBoolean(KEY_HOME_CLOCK_SHOW_SECONDS, false)
        val customColorArgb = if (prefs.contains(KEY_HOME_CLOCK_CUSTOM_COLOR)) {
            prefs.getInt(KEY_HOME_CLOCK_CUSTOM_COLOR, 0)
        } else {
            null
        }
        val fontScale = HomeClockSettings.clampFontScale(
            prefs.getFloat(KEY_HOME_CLOCK_FONT_SCALE, HomeClockSettings.DEFAULT_FONT_SCALE)
        )
        return HomeClockSettings(
            isEnabled = enabled,
            showSeconds = showSeconds,
            customColorArgb = customColorArgb,
            fontScale = fontScale
        )
    }

    fun saveHomeClockSettings(settings: HomeClockSettings) {
        val clampedScale = HomeClockSettings.clampFontScale(settings.fontScale)
        val editor = prefs.edit()
            .putBoolean(KEY_HOME_CLOCK_ENABLED, settings.isEnabled)
            .putBoolean(KEY_HOME_CLOCK_SHOW_SECONDS, settings.showSeconds)
            .putFloat(KEY_HOME_CLOCK_FONT_SCALE, clampedScale)
        if (settings.customColorArgb != null) {
            editor.putInt(KEY_HOME_CLOCK_CUSTOM_COLOR, settings.customColorArgb)
        } else {
            editor.remove(KEY_HOME_CLOCK_CUSTOM_COLOR)
        }
        editor.apply()
    }

    fun isHomeMoonPhaseEnabled(): Boolean {
        return prefs.getBoolean(KEY_HOME_MOON_PHASE_ENABLED, true)
    }

    fun saveHomeMoonPhaseEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HOME_MOON_PHASE_ENABLED, enabled).apply()
    }

    fun getReadingDimBrightness(): Float {
        return prefs.getFloat(KEY_READING_DIM_BRIGHTNESS, DEFAULT_READING_DIM_BRIGHTNESS)
            .coerceIn(MIN_READING_DIM_BRIGHTNESS, MAX_READING_DIM_BRIGHTNESS)
    }

    fun saveReadingDimBrightness(brightness: Float) {
        val clamped = brightness.coerceIn(MIN_READING_DIM_BRIGHTNESS, MAX_READING_DIM_BRIGHTNESS)
        prefs.edit().putFloat(KEY_READING_DIM_BRIGHTNESS, clamped).apply()
    }

    fun getActivityPriorityTiers(): List<List<PriorityItemKey>>? {
        return ActivityPriorityOrder.deserialize(
            prefs.getString(KEY_ACTIVITY_PRIORITY_ORDER, null)
        )
    }

    fun saveActivityPriorityTiers(tiers: List<List<PriorityItemKey>>) {
        val serialized = ActivityPriorityOrder.serialize(tiers)
        prefs.edit().putString(KEY_ACTIVITY_PRIORITY_ORDER, serialized).apply()
    }

    fun clearActivityPriorityTiers() {
        prefs.edit().remove(KEY_ACTIVITY_PRIORITY_ORDER).apply()
    }

    fun getPrioritySkipRules(): Map<PriorityItemKey, PrioritySkipRule>? {
        return PrioritySkipRules.deserialize(
            prefs.getString(KEY_PRIORITY_SKIP_RULES, null)
        )
    }

    fun savePrioritySkipRules(rules: Map<PriorityItemKey, PrioritySkipRule>) {
        prefs.edit()
            .putString(KEY_PRIORITY_SKIP_RULES, PrioritySkipRules.serialize(rules))
            .apply()
    }

    fun clearPrioritySkipRules() {
        prefs.edit().remove(KEY_PRIORITY_SKIP_RULES).apply()
    }

    fun getExcludedPriorityItems(): Set<PriorityItemKey> {
        return PriorityExcludedItems.deserialize(
            prefs.getString(KEY_PRIORITY_EXCLUDED_ITEMS, null)
        )
    }

    fun saveExcludedPriorityItems(items: Set<PriorityItemKey>) {
        prefs.edit()
            .putString(KEY_PRIORITY_EXCLUDED_ITEMS, PriorityExcludedItems.serialize(items))
            .apply()
    }

    fun clearExcludedPriorityItems() {
        prefs.edit().remove(KEY_PRIORITY_EXCLUDED_ITEMS).apply()
    }

    fun getDismissedMissedSleepDates(): Set<String> {
        val raw = prefs.getString(KEY_DISMISSED_MISSED_SLEEP_DATES, null).orEmpty()
        return raw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    fun dismissMissedSleepDate(dateKey: String) {
        val clean = dateKey.trim()
        if (clean.isEmpty()) return
        saveDismissedMissedSleepDates(getDismissedMissedSleepDates() + clean)
    }

    fun dismissMissedSleepDates(dateKeys: Collection<String>) {
        val cleaned = dateKeys.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return
        saveDismissedMissedSleepDates(getDismissedMissedSleepDates() + cleaned)
    }

    fun clearDismissedMissedSleepDate(dateKey: String) {
        val clean = dateKey.trim()
        if (clean.isEmpty()) return
        val current = getDismissedMissedSleepDates()
        if (clean in current) {
            saveDismissedMissedSleepDates(current - clean)
        }
    }

    private fun saveDismissedMissedSleepDates(dates: Set<String>) {
        val bounded = dates.sortedDescending().take(MAX_DISMISSED_MISSED_SLEEP_DATES)
        prefs.edit().putString(KEY_DISMISSED_MISSED_SLEEP_DATES, bounded.joinToString(",")).apply()
    }

    fun resetToDefault(): List<SectionType> {
        prefs.edit()
            .remove(KEY_SECTION_ORDER)
            .remove(KEY_SHARE_MANUALLY_MOVED)
            .apply()
        return SectionType.DEFAULT_ORDER
    }
}
