package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MoonPhaseInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Renders a circular, realistic full-moon texture overlaid with a 3D spherical
 * Lambertian terminator shadow for the Northern Hemisphere (waxing lights right side,
 * waning lights left side).
 */
@Composable
fun MoonPhaseDisc(
    phaseInfo: MoonPhaseInfo,
    size: Dp,
    modifier: Modifier = Modifier,
    showAmbientHalo: Boolean = true,
    onClick: (() -> Unit)? = null,
    testTag: String = "home_moon_phase_disc"
) {
    val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val quantizedPhase = remember(phaseInfo.phaseFraction) {
        (phaseInfo.phaseFraction * 500.0).roundToInt() / 500.0
    }
    val shadowMask: ImageBitmap = remember(quantizedPhase) {
        createMoonShadowMaskBitmap(
            phaseFraction = quantizedPhase,
            illuminationFraction = ((1.0 - cos(quantizedPhase * 2.0 * PI)) / 2.0).coerceIn(0.0, 1.0),
            sizePx = 192
        ).asImageBitmap()
    }

    val haloColor = if (isDarkSurface) {
        Color(0xFFEFE6C8).copy(alpha = 0.22f)
    } else {
        Color(0xFF4A4230).copy(alpha = 0.14f)
    }
    val rimColor = if (isDarkSurface) {
        Color(0xFFF3EBD3).copy(alpha = 0.18f)
    } else {
        Color(0xFF5D533C).copy(alpha = 0.22f)
    }

    val semanticsLabel =
        "Today's moon phase: ${phaseInfo.phaseName}, ${phaseInfo.illuminationPercent}% illuminated. Tap for details"

    val clickableModifier = if (onClick != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = semanticsLabel }
            .testTag(testTag)
    } else {
        Modifier
            .semantics { contentDescription = "${phaseInfo.phaseName}, ${phaseInfo.illuminationPercent}% illuminated" }
            .testTag(testTag)
    }

    val haloSize = if (showAmbientHalo) size * 1.18f else size

    Box(
        modifier = modifier
            .then(clickableModifier)
            .size(haloSize),
        contentAlignment = Alignment.Center
    ) {
        if (showAmbientHalo) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            haloColor,
                            Color.Transparent
                        ),
                        center = center,
                        radius = this.size.minDimension / 2f
                    )
                )
            }
        }

        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .border(width = 0.75.dp, color = rimColor, shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_full_moon),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.03f
                        scaleY = 1.03f
                    }
            )

            Canvas(modifier = Modifier.fillMaxSize()) {
                drawImage(
                    image = shadowMask,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(this.size.width.roundToInt(), this.size.height.roundToInt())
                )
            }
        }
    }
}

/**
 * Generates a soft-edged spherical shadow overlay for the given phase fraction.
 * Uses Northern Hemisphere lighting: sunX = +sin(elongation), sunZ = -cos(elongation),
 * so waxing phases (0..0.5) illuminate from the right and waning phases (0.5..1.0)
 * illuminate from the left.
 */
internal fun createMoonShadowMaskBitmap(
    phaseFraction: Double,
    illuminationFraction: Double,
    sizePx: Int = 192
): Bitmap {
    val safeSize = sizePx.coerceAtLeast(32)
    val pixels = IntArray(safeSize * safeSize)
    val elongation = phaseFraction * 2.0 * PI
    val sunX = sin(elongation)
    val sunZ = -cos(elongation)

    // Keep slight earthshine translucency so the dark limb remains subtly visible as a sphere
    val maxShadowAlpha = 232.0 // ~91% opacity
    // Smoothly remove residual limb shading at 99%-100% Full Moon
    val fullnessClearance = ((1.0 - illuminationFraction) / 0.015).coerceIn(0.0, 1.0)
    val shadowScale = maxShadowAlpha * fullnessClearance

    // Base warm-charcoal shadow color matching reference imagery
    val baseR = 12
    val baseG = 11
    val baseB = 10

    val center = (safeSize - 1) / 2.0
    val invRadius = 2.0 / safeSize.toDouble()

    if (shadowScale <= 0.5) {
        return Bitmap.createBitmap(pixels, safeSize, safeSize, Bitmap.Config.ARGB_8888)
    }

    for (y in 0 until safeSize) {
        val ny = (y - center) * invRadius
        val ny2 = ny * ny
        val rowOffset = y * safeSize
        for (x in 0 until safeSize) {
            val nx = (x - center) * invRadius
            val r2 = nx * nx + ny2
            if (r2 > 1.02) {
                pixels[rowOffset + x] = 0
                continue
            }
            val nz = sqrt((1.0 - r2).coerceAtLeast(0.0))
            val dot = nx * sunX + nz * sunZ
            val lit = smoothstep(-0.15, 0.11, dot)
            val shadowAmount = (1.0 - lit).coerceIn(0.0, 1.0)
            val alpha = (shadowAmount * shadowScale).roundToInt().coerceIn(0, 255)
            pixels[rowOffset + x] = (alpha shl 24) or (baseR shl 16) or (baseG shl 8) or baseB
        }
    }

    return Bitmap.createBitmap(pixels, safeSize, safeSize, Bitmap.Config.ARGB_8888)
}

private fun smoothstep(edge0: Double, edge1: Double, x: Double): Double {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)
}

@Composable
fun MoonPhaseDetailsDialog(
    phaseInfo: MoonPhaseInfo,
    onDismiss: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }
    val fullMoonDate = remember(phaseInfo.nextFullMoonMillis) {
        dateFormat.format(Date(phaseInfo.nextFullMoonMillis))
    }
    val newMoonDate = remember(phaseInfo.nextNewMoonMillis) {
        dateFormat.format(Date(phaseInfo.nextNewMoonMillis))
    }
    val daysToFull = remember(phaseInfo.nextFullMoonMillis, phaseInfo.timestampMillis) {
        formatCountdownDays(phaseInfo.timestampMillis, phaseInfo.nextFullMoonMillis)
    }
    val daysToNew = remember(phaseInfo.nextNewMoonMillis, phaseInfo.timestampMillis) {
        formatCountdownDays(phaseInfo.timestampMillis, phaseInfo.nextNewMoonMillis)
    }
    val lunarAgeLabel = remember(phaseInfo.lunarAgeDays) {
        "Day ${String.format(Locale.getDefault(), "%.1f", phaseInfo.lunarAgeDays)} / 29.5"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("moon_phase_details_dialog"),
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF171614),
                    modifier = Modifier.size(176.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        MoonPhaseDisc(
                            phaseInfo = phaseInfo,
                            size = 148.dp,
                            showAmbientHalo = false,
                            testTag = "moon_phase_dialog_disc"
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = phaseInfo.phaseName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = phaseInfo.directionLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MoonMetricRow(
                            label = "Illumination",
                            value = "${phaseInfo.illuminationPercent}%"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        MoonMetricRow(
                            label = "Lunar Cycle",
                            value = lunarAgeLabel
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        MoonMetricRow(
                            label = "Next Full Moon",
                            value = "$fullMoonDate ($daysToFull)"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        MoonMetricRow(
                            label = "Next New Moon",
                            value = "$newMoonDate ($daysToNew)"
                        )
                    }
                }

                Text(
                    text = "Northern Hemisphere view • Calculated offline",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("moon_phase_dialog_close_button")
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun MoonMetricRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun formatCountdownDays(nowMillis: Long, targetMillis: Long): String {
    val diffDays = ceil((targetMillis - nowMillis) / 86_400_000.0).toInt().coerceAtLeast(0)
    return when (diffDays) {
        0 -> "today"
        1 -> "in 1 day"
        else -> "in $diffDays days"
    }
}
