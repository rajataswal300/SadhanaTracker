package com.example.data.model

sealed class PriorityItemKey {
    data object Chanting : PriorityItemKey()
    data object Reading : PriorityItemKey()
    data object Lecture : PriorityItemKey()
    data class TodoItem(val itemId: Long) : PriorityItemKey()

    fun toStorageKey(): String = when (this) {
        Chanting -> STORAGE_CHANTING
        Reading -> STORAGE_READING
        Lecture -> STORAGE_LECTURE
        is TodoItem -> "$STORAGE_TODO_PREFIX$itemId"
    }

    fun toSubScreenKey(): SubScreenKey = when (this) {
        Chanting -> SubScreenKey.CHANTING
        Reading -> SubScreenKey.READING
        Lecture -> SubScreenKey.LECTURES
        is TodoItem -> SubScreenKey.DAILY_TODO
    }

    companion object {
        private const val STORAGE_CHANTING = "CHANTING"
        private const val STORAGE_READING = "READING"
        private const val STORAGE_LECTURE = "LECTURE"
        private const val STORAGE_TODO_PREFIX = "TODO_"

        fun fromStorageKey(raw: String): PriorityItemKey? {
            val trimmed = raw.trim()
            return when {
                trimmed == STORAGE_CHANTING -> Chanting
                trimmed == STORAGE_READING -> Reading
                trimmed == STORAGE_LECTURE -> Lecture
                trimmed.startsWith(STORAGE_TODO_PREFIX) -> trimmed
                    .removePrefix(STORAGE_TODO_PREFIX)
                    .toLongOrNull()
                    ?.takeIf { it > 0L }
                    ?.let { TodoItem(it) }
                else -> null
            }
        }
    }
}

object ActivityPriorityOrder {
    private const val TIER_DELIMITER = "|"
    private const val ITEM_DELIMITER = ","

    fun defaultTiers(activeTodoIds: List<Long>): List<List<PriorityItemKey>> {
        val tiers = mutableListOf<List<PriorityItemKey>>(
            listOf(PriorityItemKey.Chanting),
            listOf(PriorityItemKey.Reading, PriorityItemKey.Lecture)
        )
        val uniqueTodoIds = activeTodoIds.filter { it > 0L }.distinct()
        if (uniqueTodoIds.isNotEmpty()) {
            tiers.add(uniqueTodoIds.map { PriorityItemKey.TodoItem(it) })
        }
        return tiers
    }

    fun normalizeTiers(
        savedTiers: List<List<PriorityItemKey>>,
        activeTodoIds: List<Long>,
        excludedItems: Set<PriorityItemKey> = emptySet()
    ): List<List<PriorityItemKey>> {
        val activeTodoSet = activeTodoIds.filter { it > 0L }.toSet()
        val seen = linkedSetOf<PriorityItemKey>()
        val result = mutableListOf<MutableList<PriorityItemKey>>()

        savedTiers.forEach { tier ->
            val cleaned = mutableListOf<PriorityItemKey>()
            tier.forEach { key ->
                val isValid = (key !is PriorityItemKey.TodoItem || key.itemId in activeTodoSet) &&
                    key !in excludedItems
                if (isValid && seen.add(key)) {
                    cleaned.add(key)
                }
            }
            if (cleaned.isNotEmpty()) {
                result.add(cleaned)
            }
        }

        // Ensure non-excluded core priority activities are always present.
        if (PriorityItemKey.Chanting !in seen && PriorityItemKey.Chanting !in excludedItems) {
            result.add(0, mutableListOf(PriorityItemKey.Chanting))
            seen.add(PriorityItemKey.Chanting)
        }
        val missingReadingOrLecture = listOf(PriorityItemKey.Reading, PriorityItemKey.Lecture)
            .filter { it !in seen && it !in excludedItems }
        if (missingReadingOrLecture.isNotEmpty()) {
            val chantingTierIndex = result.indexOfFirst { PriorityItemKey.Chanting in it }
            val insertIndex = if (chantingTierIndex >= 0) chantingTierIndex + 1 else 0
            result.add(insertIndex, missingReadingOrLecture.toMutableList())
            seen.addAll(missingReadingOrLecture)
        }

        // Append newly added non-excluded Daily Todo items at the bottom default tier.
        val missingTodos = activeTodoIds
            .filter { it > 0L }
            .distinct()
            .map { PriorityItemKey.TodoItem(it) }
            .filter { it !in seen && it !in excludedItems }
        if (missingTodos.isNotEmpty()) {
            val lastTier = result.lastOrNull()
            if (lastTier != null && lastTier.all { it is PriorityItemKey.TodoItem }) {
                lastTier.addAll(missingTodos)
            } else {
                result.add(missingTodos.toMutableList())
            }
        }

        return result.map { it.toList() }
    }

    fun moveItemUp(
        tiers: List<List<PriorityItemKey>>,
        target: PriorityItemKey
    ): List<List<PriorityItemKey>> {
        val mutable = tiers.map { it.toMutableList() }.toMutableList()
        val tierIdx = mutable.indexOfFirst { target in it }
        if (tierIdx < 0) return tiers
        val tier = mutable[tierIdx]
        return if (tier.size > 1) {
            tier.remove(target)
            mutable.add(tierIdx, mutableListOf(target))
            mutable.filter { it.isNotEmpty() }.map { it.toList() }
        } else if (tierIdx > 0) {
            val tmp = mutable[tierIdx - 1]
            mutable[tierIdx - 1] = mutable[tierIdx]
            mutable[tierIdx] = tmp
            mutable.map { it.toList() }
        } else {
            tiers
        }
    }

    fun moveItemDown(
        tiers: List<List<PriorityItemKey>>,
        target: PriorityItemKey
    ): List<List<PriorityItemKey>> {
        val mutable = tiers.map { it.toMutableList() }.toMutableList()
        val tierIdx = mutable.indexOfFirst { target in it }
        if (tierIdx < 0) return tiers
        val tier = mutable[tierIdx]
        return if (tier.size > 1) {
            tier.remove(target)
            mutable.add(tierIdx + 1, mutableListOf(target))
            mutable.filter { it.isNotEmpty() }.map { it.toList() }
        } else if (tierIdx < mutable.lastIndex) {
            val tmp = mutable[tierIdx + 1]
            mutable[tierIdx + 1] = mutable[tierIdx]
            mutable[tierIdx] = tmp
            mutable.map { it.toList() }
        } else {
            tiers
        }
    }

    fun toggleTieWithAbove(
        tiers: List<List<PriorityItemKey>>,
        target: PriorityItemKey
    ): List<List<PriorityItemKey>> {
        val mutable = tiers.map { it.toMutableList() }.toMutableList()
        val tierIdx = mutable.indexOfFirst { target in it }
        if (tierIdx < 0) return tiers
        val tier = mutable[tierIdx]
        return if (tier.size > 1) {
            // Split target out of the shared tier right below it.
            tier.remove(target)
            mutable.add(tierIdx + 1, mutableListOf(target))
            mutable.filter { it.isNotEmpty() }.map { it.toList() }
        } else if (tierIdx > 0) {
            // Merge solo item into the tier directly above it.
            mutable.removeAt(tierIdx)
            mutable[tierIdx - 1].add(target)
            mutable.map { it.toList() }
        } else {
            tiers
        }
    }

    fun serialize(tiers: List<List<PriorityItemKey>>): String {
        return tiers
            .filter { it.isNotEmpty() }
            .joinToString(TIER_DELIMITER) { tier ->
                tier.joinToString(ITEM_DELIMITER) { it.toStorageKey() }
            }
    }

    fun deserialize(raw: String?): List<List<PriorityItemKey>>? {
        if (raw.isNullOrBlank()) return null
        val parsed = raw.split(TIER_DELIMITER)
            .map { tierStr ->
                tierStr.split(ITEM_DELIMITER)
                    .mapNotNull { PriorityItemKey.fromStorageKey(it) }
                    .distinct()
            }
            .filter { it.isNotEmpty() }
        return parsed.takeIf { it.isNotEmpty() }
    }
}

data class PrioritySkipRule(
    val enabled: Boolean,
    val cutoffMinutesOfDay: Int = DEFAULT_CUTOFF_MINUTES_OF_DAY
) {
    val clampedMinutesOfDay: Int
        get() = cutoffMinutesOfDay.coerceIn(0, MAX_MINUTES_OF_DAY)

    val hourOfDay: Int
        get() = clampedMinutesOfDay / 60

    val minuteOfHour: Int
        get() = clampedMinutesOfDay % 60

    fun isSkippedAt(nowMillis: Long): Boolean {
        if (!enabled) return false
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }
        val currentMinutes = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 +
            cal.get(java.util.Calendar.MINUTE)
        return currentMinutes >= clampedMinutesOfDay
    }

    fun formatCutoffTime(is24Hour: Boolean = false): String {
        val h = hourOfDay
        val m = minuteOfHour
        return if (is24Hour) {
            String.format(java.util.Locale.getDefault(), "%02d:%02d", h, m)
        } else {
            val amPm = if (h < 12) "AM" else "PM"
            val hour12 = when {
                h == 0 -> 12
                h > 12 -> h - 12
                else -> h
            }
            String.format(java.util.Locale.getDefault(), "%d:%02d %s", hour12, m, amPm)
        }
    }

    companion object {
        const val DEFAULT_CUTOFF_HOUR = 12
        const val DEFAULT_CUTOFF_MINUTES_OF_DAY = DEFAULT_CUTOFF_HOUR * 60
        const val MAX_MINUTES_OF_DAY = 23 * 60 + 59
    }
}

object PrioritySkipRules {
    private const val ENTRY_DELIMITER = "|"
    private const val KEY_VALUE_DELIMITER = "="
    private const val FIELD_DELIMITER = ":"

    fun defaultRules(): Map<PriorityItemKey, PrioritySkipRule> = mapOf(
        PriorityItemKey.Chanting to PrioritySkipRule(
            enabled = true,
            cutoffMinutesOfDay = PrioritySkipRule.DEFAULT_CUTOFF_MINUTES_OF_DAY
        )
    )

    fun normalize(
        saved: Map<PriorityItemKey, PrioritySkipRule>?,
        activeTodoIds: List<Long>
    ): Map<PriorityItemKey, PrioritySkipRule> {
        if (saved == null) return defaultRules()
        val activeTodoSet = activeTodoIds.filter { it > 0L }.toSet()
        val result = linkedMapOf<PriorityItemKey, PrioritySkipRule>()
        saved.forEach { (key, rule) ->
            val isValid = key !is PriorityItemKey.TodoItem || key.itemId in activeTodoSet
            if (isValid) {
                result[key] = rule.copy(cutoffMinutesOfDay = rule.clampedMinutesOfDay)
            }
        }
        // Preserve Chanting's default 12:00 PM rule unless the user explicitly saved a custom/disabled entry for it.
        if (PriorityItemKey.Chanting !in result) {
            result[PriorityItemKey.Chanting] = PrioritySkipRule(
                enabled = true,
                cutoffMinutesOfDay = PrioritySkipRule.DEFAULT_CUTOFF_MINUTES_OF_DAY
            )
        }
        return result
    }

    fun isSkipped(
        rules: Map<PriorityItemKey, PrioritySkipRule>,
        key: PriorityItemKey,
        nowMillis: Long
    ): Boolean = rules[key]?.isSkippedAt(nowMillis) == true

    fun serialize(rules: Map<PriorityItemKey, PrioritySkipRule>): String {
        return rules.entries.joinToString(ENTRY_DELIMITER) { (key, rule) ->
            val enabledFlag = if (rule.enabled) "1" else "0"
            "${key.toStorageKey()}$KEY_VALUE_DELIMITER$enabledFlag$FIELD_DELIMITER${rule.clampedMinutesOfDay}"
        }
    }

    fun deserialize(raw: String?): Map<PriorityItemKey, PrioritySkipRule>? {
        if (raw == null) return null
        if (raw.isBlank()) return emptyMap()
        val parsed = linkedMapOf<PriorityItemKey, PrioritySkipRule>()
        raw.split(ENTRY_DELIMITER).forEach { entry ->
            val parts = entry.split(KEY_VALUE_DELIMITER)
            if (parts.size != 2) return@forEach
            val key = PriorityItemKey.fromStorageKey(parts[0]) ?: return@forEach
            val valueParts = parts[1].split(FIELD_DELIMITER)
            if (valueParts.size != 2) return@forEach
            val enabled = valueParts[0] == "1"
            val minutes = valueParts[1].toIntOrNull()
                ?.coerceIn(0, PrioritySkipRule.MAX_MINUTES_OF_DAY)
                ?: return@forEach
            parsed[key] = PrioritySkipRule(enabled = enabled, cutoffMinutesOfDay = minutes)
        }
        return parsed
    }
}

object PriorityExcludedItems {
    private const val ITEM_DELIMITER = ","

    fun normalize(
        saved: Set<PriorityItemKey>,
        activeTodoIds: List<Long>
    ): Set<PriorityItemKey> {
        val activeTodoSet = activeTodoIds.filter { it > 0L }.toSet()
        return saved.filterTo(linkedSetOf()) { key ->
            key !is PriorityItemKey.TodoItem || key.itemId in activeTodoSet
        }
    }

    fun orderedList(
        excluded: Set<PriorityItemKey>,
        activeTodoIds: List<Long>
    ): List<PriorityItemKey> {
        val coreOrder = listOf(
            PriorityItemKey.Chanting,
            PriorityItemKey.Reading,
            PriorityItemKey.Lecture
        )
        val todoOrder = activeTodoIds
            .filter { it > 0L }
            .distinct()
            .map { PriorityItemKey.TodoItem(it) }
        return (coreOrder + todoOrder).filter { it in excluded }
    }

    fun serialize(items: Set<PriorityItemKey>): String {
        return items.joinToString(ITEM_DELIMITER) { it.toStorageKey() }
    }

    fun deserialize(raw: String?): Set<PriorityItemKey> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(ITEM_DELIMITER)
            .mapNotNull { PriorityItemKey.fromStorageKey(it) }
            .toCollection(linkedSetOf())
    }
}


