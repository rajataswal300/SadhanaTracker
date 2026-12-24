package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ActivitySession
import com.example.data.prefs.LayoutPreferences
import com.example.ui.util.rememberSadhanaHaptics
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

private val DimScreenBackdrop = Color(0xFF070605)
private val DimScreenCardSurface = Color(0xFF12100E)
private val DimScreenAccentBase = Color(0xFFC6AA7D)
private val DimScreenMutedTextBase = Color(0xFF9E8D76)

@Composable
fun ReadingDimOverlay(
    activeReadingSession: ActivitySession,
    tickerTimeFlow: StateFlow<Long>,
    dimBrightness: Float,
    onDimBrightnessChange: (Float) -> Unit,
    onUndimTemporarily: () -> Unit,
    onFinishReading: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberSadhanaHaptics()
    val currentTickerMillis by tickerTimeFlow.collectAsStateWithLifecycle()
    val elapsedMillis = (currentTickerMillis - activeReadingSession.startTimeMillis).coerceAtLeast(0L)
    val elapsedText = TimerHelpers.formatElapsed(elapsedMillis)

    val clampedBrightness = dimBrightness.coerceIn(
        LayoutPreferences.MIN_READING_DIM_BRIGHTNESS,
        LayoutPreferences.MAX_READING_DIM_BRIGHTNESS
    )
    val dimRatio = ((clampedBrightness - LayoutPreferences.MIN_READING_DIM_BRIGHTNESS) /
        (LayoutPreferences.MAX_READING_DIM_BRIGHTNESS - LayoutPreferences.MIN_READING_DIM_BRIGHTNESS))
        .coerceIn(0f, 1f)
    // Scale UI ink luminance mildly with dim slider so visual glare also responds smoothly
    val inkAlpha = 0.52f + dimRatio * 0.40f
    val accentColor = DimScreenAccentBase.copy(alpha = inkAlpha)
    val mutedColor = DimScreenMutedTextBase.copy(alpha = inkAlpha * 0.9f)
    val dimPercent = (clampedBrightness * 100f).roundToInt()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DimScreenBackdrop)
            .padding(horizontal = 24.dp, vertical = 28.dp)
            .testTag("reading_dim_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(DimScreenCardSurface, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MenuBook,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(26.dp)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Reading Dim Mode",
                    style = MaterialTheme.typography.labelMedium,
                    color = mutedColor,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = activeReadingSession.bookTitle?.takeIf { it.isNotBlank() } ?: "Book Reading",
                    style = MaterialTheme.typography.titleMedium,
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("reading_dim_book_title")
                )
            }

            Text(
                text = elapsedText,
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Normal,
                    fontSize = 48.sp,
                    letterSpacing = 2.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = accentColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.testTag("reading_dim_timer_text")
            )

            // Dim Brightness Slider Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = DimScreenCardSurface,
                border = BorderStroke(1.dp, DimScreenMutedTextBase.copy(alpha = 0.16f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.BrightnessLow,
                                contentDescription = null,
                                tint = mutedColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Dim Brightness",
                                style = MaterialTheme.typography.labelLarge,
                                color = mutedColor,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = "$dimPercent%",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = accentColor,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("reading_dim_brightness_label")
                        )
                    }
                    Slider(
                        value = clampedBrightness,
                        onValueChange = { value ->
                            val rounded = (value * 100f).roundToInt() / 100f
                            onDimBrightnessChange(
                                rounded.coerceIn(
                                    LayoutPreferences.MIN_READING_DIM_BRIGHTNESS,
                                    LayoutPreferences.MAX_READING_DIM_BRIGHTNESS
                                )
                            )
                        },
                        valueRange = LayoutPreferences.MIN_READING_DIM_BRIGHTNESS..LayoutPreferences.MAX_READING_DIM_BRIGHTNESS,
                        colors = SliderDefaults.colors(
                            thumbColor = accentColor,
                            activeTrackColor = accentColor.copy(alpha = 0.75f),
                            inactiveTrackColor = DimScreenMutedTextBase.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reading_dim_brightness_slider")
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        haptics.buttonClick()
                        onUndimTemporarily()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("reading_dim_undim_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, DimScreenMutedTextBase.copy(alpha = 0.28f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = accentColor
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Undim Screen",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }

                Button(
                    onClick = {
                        haptics.timerAction()
                        onFinishReading(activeReadingSession.id)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("reading_dim_finish_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DimScreenCardSurface,
                        contentColor = accentColor
                    ),
                    border = BorderStroke(1.dp, DimScreenAccentBase.copy(alpha = 0.35f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Finish Reading",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Screen dims only here while your reading timer runs",
                style = MaterialTheme.typography.labelSmall,
                color = mutedColor.copy(alpha = 0.7f),
                textAlign = TextAlign.Center
            )
        }
    }
}
