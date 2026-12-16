package com.example.data.model

enum class AppThemeMode(val label: String) {
    SYSTEM("System Default"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        val DEFAULT = SYSTEM

        fun fromKey(key: String?): AppThemeMode? {
            if (key.isNullOrBlank()) return null
            return entries.firstOrNull { it.name.equals(key.trim(), ignoreCase = true) }
        }
    }
}
