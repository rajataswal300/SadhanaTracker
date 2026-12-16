package com.example.data.model

data class HomeClockSettings(
    val isEnabled: Boolean = false,
    val showSeconds: Boolean = false,
    val customColorArgb: Int? = null,
    val fontScale: Float = DEFAULT_FONT_SCALE
) {
    companion object {
        const val MIN_FONT_SCALE = 0.50f
        const val DEFAULT_FONT_SCALE = 1.00f
        const val MAX_FONT_SCALE = 1.50f
        const val FONT_SCALE_STEP = 0.10f

        fun clampFontScale(scale: Float): Float =
            scale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
    }
}
