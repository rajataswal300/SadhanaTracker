package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.HomeClockSettings
import com.example.ui.theme.homeClockDigitColor
import kotlin.math.roundToInt

data class HomeClockColorPreset(
    val key: String,
    val label: String,
    val colorArgb: Int?
)

val HOME_CLOCK_COLOR_PRESETS = listOf(
    HomeClockColorPreset(key = "auto", label = "Auto Green", colorArgb = null),
    HomeClockColorPreset(key = "emerald", label = "Emerald", colorArgb = 0xFF1EE63B.toInt()),
    HomeClockColorPreset(key = "forest", label = "Forest", colorArgb = 0xFF1B5E20.toInt()),
    HomeClockColorPreset(key = "cyan", label = "Cyan", colorArgb = 0xFF00ACC1.toInt()),
    HomeClockColorPreset(key = "amber", label = "Amber", colorArgb = 0xFFD97706.toInt()),
    HomeClockColorPreset(key = "terracotta", label = "Terracotta", colorArgb = 0xFFB84A27.toInt()),
    HomeClockColorPreset(key = "coral", label = "Coral", colorArgb = 0xFFE5534B.toInt()),
    HomeClockColorPreset(key = "indigo", label = "Indigo", colorArgb = 0xFF3F51B5.toInt()),
    HomeClockColorPreset(key = "espresso", label = "Espresso", colorArgb = 0xFF231B16.toInt()),
    HomeClockColorPreset(key = "cream", label = "Warm Cream", colorArgb = 0xFFF0E7D9.toInt())
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeClockSettingsDialog(
    settings: HomeClockSettings,
    previewTimeMillis: Long,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleShowSeconds: (Boolean) -> Unit,
    onSelectColor: (Int?) -> Unit,
    onChangeFontScale: (Float) -> Unit = {},
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    val autoColor = homeClockDigitColor()
    val effectiveColor = settings.customColorArgb?.let { Color(it) } ?: autoColor
    val effectiveArgb = effectiveColor.toArgb()

    var hue by remember {
        mutableFloatStateOf(FloatArray(3).also { AndroidColor.colorToHSV(effectiveArgb, it) }[0])
    }
    var brightness by remember {
        mutableFloatStateOf(
            FloatArray(3).also { AndroidColor.colorToHSV(effectiveArgb, it) }[2].coerceIn(0.20f, 1.0f)
        )
    }
    var lastSliderArgb by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(settings.customColorArgb, effectiveArgb) {
        if (settings.customColorArgb != lastSliderArgb || settings.customColorArgb == null) {
            val hsv = FloatArray(3)
            AndroidColor.colorToHSV(effectiveArgb, hsv)
            hue = hsv[0]
            brightness = hsv[2].coerceIn(0.20f, 1.0f)
        }
    }

    val previewText = remember(previewTimeMillis / 1000L, settings.showSeconds) {
        formatHomeClockTime(previewTimeMillis, showSeconds = settings.showSeconds)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("home_clock_settings_dialog"),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "Home Clock",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live preview over active theme background
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_clock_preview_box"),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val previewFontSizeValue = (30f * settings.fontScale).coerceIn(16f, 44f)
                        Text(
                            text = previewText,
                            color = if (settings.isEnabled) {
                                effectiveColor
                            } else {
                                effectiveColor.copy(alpha = 0.35f)
                            },
                            fontSize = previewFontSizeValue.sp,
                            lineHeight = (previewFontSizeValue * 1.10f).sp,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Normal,
                            letterSpacing = 1.sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.testTag("home_clock_preview_text")
                        )
                        if (!settings.isEnabled) {
                            Text(
                                text = "Clock hidden on Home",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Enable / Disable Clock
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Switch) { onToggleEnabled(!settings.isEnabled) }
                        .testTag("home_clock_enabled_row"),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Show Clock on Home",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Display live time above or below chips",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.isEnabled,
                            onCheckedChange = onToggleEnabled,
                            modifier = Modifier.testTag("home_clock_enabled_switch")
                        )
                    }
                }

                // Toggle Seconds in Clock Format
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            enabled = settings.isEnabled,
                            role = Role.Switch
                        ) { onToggleShowSeconds(!settings.showSeconds) }
                        .testTag("home_clock_show_seconds_row"),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Show Seconds",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = if (settings.isEnabled) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                }
                            )
                            Text(
                                text = if (settings.showSeconds) "Format: 11:22:43" else "Format: 11:22",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.showSeconds,
                            onCheckedChange = onToggleShowSeconds,
                            enabled = settings.isEnabled,
                            modifier = Modifier.testTag("home_clock_show_seconds_switch")
                        )
                    }
                }

                // Clock Size: Slider + Decrease (-) / Increase (+) step buttons
                val fontPercent = (settings.fontScale * 100f).roundToInt()
                val canDecrease = settings.isEnabled &&
                    settings.fontScale > HomeClockSettings.MIN_FONT_SCALE + 0.005f
                val canIncrease = settings.isEnabled &&
                    settings.fontScale < HomeClockSettings.MAX_FONT_SCALE - 0.005f

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Clock Size",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = if (settings.isEnabled) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                }
                            )
                            Text(
                                text = "$fontPercent%",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("home_clock_font_size_label")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    val next = ((settings.fontScale - HomeClockSettings.FONT_SCALE_STEP) * 100f)
                                        .roundToInt() / 100f
                                    onChangeFontScale(HomeClockSettings.clampFontScale(next))
                                },
                                enabled = canDecrease,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("home_clock_font_decrease_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Remove,
                                    contentDescription = "Decrease clock font size"
                                )
                            }
                            Slider(
                                value = settings.fontScale,
                                onValueChange = { newScale ->
                                    val snapped = (newScale * 20f).roundToInt() / 20f
                                    onChangeFontScale(HomeClockSettings.clampFontScale(snapped))
                                },
                                valueRange = HomeClockSettings.MIN_FONT_SCALE..HomeClockSettings.MAX_FONT_SCALE,
                                enabled = settings.isEnabled,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_clock_font_size_slider")
                            )
                            IconButton(
                                onClick = {
                                    val next = ((settings.fontScale + HomeClockSettings.FONT_SCALE_STEP) * 100f)
                                        .roundToInt() / 100f
                                    onChangeFontScale(HomeClockSettings.clampFontScale(next))
                                },
                                enabled = canIncrease,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("home_clock_font_increase_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Increase clock font size"
                                )
                            }
                        }
                    }
                }

                // Color Picker: Presets + Custom Hue/Brightness Sliders
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val activePresetLabel = HOME_CLOCK_COLOR_PRESETS
                        .firstOrNull { it.colorArgb == settings.customColorArgb }
                        ?.label
                        ?: "Custom"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Clock Color",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = activePresetLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("home_clock_active_color_label")
                        )
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        HOME_CLOCK_COLOR_PRESETS.forEach { preset ->
                            val swatchColor = preset.colorArgb?.let { Color(it) } ?: autoColor
                            val isSelected = preset.colorArgb == settings.customColorArgb
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        onClickLabel = "Select ${preset.label} clock color",
                                        role = Role.RadioButton
                                    ) {
                                        lastSliderArgb = null
                                        onSelectColor(preset.colorArgb)
                                    }
                                    .semantics { contentDescription = preset.label }
                                    .testTag("home_clock_color_${preset.key}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.outline
                                            },
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = if (swatchColor.luminance() > 0.5f) {
                                                Color(0xFF1B1612)
                                            } else {
                                                Color(0xFFF5EFE6)
                                            },
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    // Custom Hue Slider
                    Text(
                        text = "Custom Hue (${hue.roundToInt()}°)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Red,
                                        Color.Yellow,
                                        Color.Green,
                                        Color.Cyan,
                                        Color.Blue,
                                        Color.Magenta,
                                        Color.Red
                                    )
                                )
                            )
                    )
                    Slider(
                        value = hue,
                        onValueChange = { newHue ->
                            hue = newHue
                            val argb = AndroidColor.HSVToColor(floatArrayOf(newHue, 0.85f, brightness))
                            lastSliderArgb = argb
                            onSelectColor(argb)
                        },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(
                            thumbColor = effectiveColor,
                            activeTrackColor = effectiveColor,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_clock_hue_slider")
                    )

                    // Custom Brightness Slider
                    Text(
                        text = "Brightness (${(brightness * 100f).roundToInt()}%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(AndroidColor.HSVToColor(floatArrayOf(hue, 0.85f, 0.20f))),
                                        Color(AndroidColor.HSVToColor(floatArrayOf(hue, 0.85f, 1.0f)))
                                    )
                                )
                            )
                    )
                    Slider(
                        value = brightness,
                        onValueChange = { newBrightness ->
                            brightness = newBrightness
                            val argb = AndroidColor.HSVToColor(floatArrayOf(hue, 0.85f, newBrightness))
                            lastSliderArgb = argb
                            onSelectColor(argb)
                        },
                        valueRange = 0.20f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = effectiveColor,
                            activeTrackColor = effectiveColor,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_clock_brightness_slider")
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    lastSliderArgb = null
                    onResetDefaults()
                },
                modifier = Modifier.testTag("home_clock_reset_button")
            ) {
                Text("Reset")
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("home_clock_close_button")
            ) {
                Text("Close")
            }
        }
    )
}
