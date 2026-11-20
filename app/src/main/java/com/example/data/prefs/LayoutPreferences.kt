package com.example.data.prefs

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.SectionType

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

    fun resetToDefault(): List<SectionType> {
        prefs.edit()
            .remove(KEY_SECTION_ORDER)
            .remove(KEY_SHARE_MANUALLY_MOVED)
            .apply()
        return SectionType.DEFAULT_ORDER
    }
}
