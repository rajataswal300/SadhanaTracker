package com.example.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.HomeClockSettings
import com.example.ui.theme.homeClockDigitColor
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatHomeClockTime(timeMillis: Long, showSeconds: Boolean = true): String {
    val pattern = if (showSeconds) "hh:mm:ss" else "hh:mm"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timeMillis))
}

internal fun computeHomeClockFontSizeSp(
    maxWidthDp: Float,
    maxHeightDp: Float,
    showSeconds: Boolean,
    fontScale: Float
): Float {
    val clampedScale = HomeClockSettings.clampFontScale(fontScale)
    val baselineWidthFactor = if (showSeconds) 0.195f else 0.25f
    val baselineWidthSp = (maxWidthDp * baselineWidthFactor).coerceIn(32f, 96f)
    val baselineHeightSp = (maxHeightDp * 0.60f).coerceIn(28f, 96f)
    val baselineSp = minOf(baselineWidthSp, baselineHeightSp)

    val maxSafeWidthSp = (maxWidthDp * if (showSeconds) 0.23f else 0.32f).coerceIn(28f, 128f)
    val maxSafeHeightSp = (maxHeightDp * 0.78f).coerceAtLeast(24f)
    val maxSafeSp = minOf(maxSafeWidthSp, maxSafeHeightSp)
    val minSafeSp = minOf(24f, maxSafeSp)

    return (baselineSp * clampedScale).coerceIn(minSafeSp, maxSafeSp)
}

@Composable
fun HomeDigitalClock(
    clockTimeFlow: StateFlow<Long>,
    maxWidth: Dp,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
    showSeconds: Boolean = true,
    customColorArgb: Int? = null,
    fontScale: Float = HomeClockSettings.DEFAULT_FONT_SCALE,
    timeMillisOverride: Long? = null
) {
    val flowTimeMillis by clockTimeFlow.collectAsStateWithLifecycle()
    val effectiveMillis = timeMillisOverride ?: flowTimeMillis
    val formattedTime = remember(effectiveMillis / 1000L, showSeconds) {
        formatHomeClockTime(effectiveMillis, showSeconds = showSeconds)
    }

    val clockFontSizeSp = computeHomeClockFontSizeSp(
        maxWidthDp = maxWidth.value,
        maxHeightDp = maxHeight.value,
        showSeconds = showSeconds,
        fontScale = fontScale
    )
    val digitColor = customColorArgb?.let { Color(it) } ?: homeClockDigitColor()

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = formattedTime,
            color = digitColor,
            fontSize = clockFontSizeSp.sp,
            lineHeight = (clockFontSizeSp * 1.10f).sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            letterSpacing = 1.sp,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .semantics { contentDescription = "Current time $formattedTime" }
                .testTag("home_digital_clock")
        )
    }
}
