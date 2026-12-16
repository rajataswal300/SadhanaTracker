package com.example.data.model

enum class DailyShareField(val label: String) {
    SLEEP("Sleep"),
    READING("Book Reading"),
    CHANTING("Chanting"),
    LECTURES("Lectures"),
    MAYA_ATTACK("Maya Attack"),
    CHECKLIST("Daily Todo"),
    NOTES("Notes & Learnings");

    companion object {
        fun fromKey(key: String): DailyShareField? =
            entries.find { it.name.equals(key, ignoreCase = true) }
    }
}

enum class ConsolidatedShareField(val label: String) {
    SLEEP("Sleep Avg"),
    READING("Reading Avg"),
    LECTURES("Lectures"),
    CHANTING("Chanting"),
    CHECKLIST("Daily Todo"),
    MAYA_ATTACK("Maya & Streak");

    companion object {
        fun fromKey(key: String): ConsolidatedShareField? =
            entries.find { it.name.equals(key, ignoreCase = true) }
    }
}
