package com.example.data.model

enum class SubScreenAlignment(val label: String) {
    TOP("Top"),
    CENTER("Center"),
    BOTTOM("Bottom");

    fun next(): SubScreenAlignment = when (this) {
        TOP -> CENTER
        CENTER -> BOTTOM
        BOTTOM -> TOP
    }

    companion object {
        val DEFAULT = TOP

        fun fromKey(key: String?): SubScreenAlignment? {
            if (key.isNullOrBlank()) return null
            return entries.firstOrNull { it.name.equals(key.trim(), ignoreCase = true) }
        }
    }
}

enum class SubScreenKey(val prefKey: String) {
    SLEEP("sleep"),
    CHANTING("chanting"),
    READING("reading"),
    LECTURES("lectures"),
    DAILY_TODO("daily_todo"),
    MAYA("maya"),
    NOTES("notes")
}
