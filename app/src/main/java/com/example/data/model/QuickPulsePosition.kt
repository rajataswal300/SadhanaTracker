package com.example.data.model

enum class QuickPulsePosition(val label: String) {
    RIGHT_TOP("Right Top"),
    RIGHT_BOTTOM("Right Bottom"),
    LEFT_BOTTOM("Left Bottom"),
    LEFT_TOP("Left Top"),
    CENTER("Center");

    val isTopAnchored: Boolean
        get() = this == RIGHT_TOP || this == LEFT_TOP

    fun next(): QuickPulsePosition = when (this) {
        CENTER -> RIGHT_TOP
        RIGHT_TOP -> RIGHT_BOTTOM
        RIGHT_BOTTOM -> LEFT_BOTTOM
        LEFT_BOTTOM -> LEFT_TOP
        LEFT_TOP -> CENTER
    }

    companion object {
        val DEFAULT = CENTER

        fun fromKey(key: String?): QuickPulsePosition? {
            if (key.isNullOrBlank()) return null
            return entries.firstOrNull { it.name.equals(key.trim(), ignoreCase = true) }
        }
    }
}
