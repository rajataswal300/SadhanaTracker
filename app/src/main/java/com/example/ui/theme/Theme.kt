package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = SaffronPrimaryDark,
    onPrimary = SaffronOnPrimaryContainer,
    primaryContainer = SaffronPrimary,
    onPrimaryContainer = SaffronPrimaryContainer,
    secondary = TeakSecondaryDark,
    onSecondary = TeakOnSecondaryContainer,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = DarkOnSurfaceVariant,
    tertiary = SageTertiaryDark,
    onTertiary = SageOnTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = Color(0xFF50443E),
    outlineVariant = Color(0xFF38312D)
)

private val LightColorScheme = lightColorScheme(
    primary = SaffronPrimary,
    onPrimary = SaffronOnPrimary,
    primaryContainer = SaffronPrimaryContainer,
    onPrimaryContainer = SaffronOnPrimaryContainer,
    secondary = TeakSecondary,
    onSecondary = TeakOnSecondary,
    secondaryContainer = TeakSecondaryContainer,
    onSecondaryContainer = TeakOnSecondaryContainer,
    tertiary = SageTertiary,
    onTertiary = SageOnTertiary,
    tertiaryContainer = SageTertiaryContainer,
    onTertiaryContainer = SageOnTertiaryContainer,
    background = WarmBackgroundLight,
    onBackground = WarmOnBackgroundLight,
    surface = WarmSurfaceLight,
    onSurface = WarmOnSurfaceLight,
    surfaceVariant = WarmSurfaceVariantLight,
    onSurfaceVariant = WarmOnSurfaceVariantLight,
    outline = Color(0xFFD7CCC8),
    outlineVariant = Color(0xFFE8DFD8)
)

/**
 * Accurately detects whether the active theme is dark using surface luminance.
 */
@Composable
fun isAppInDarkTheme(): Boolean {
    return MaterialTheme.colorScheme.surface.luminance() < 0.5f
}

/**
 * Returns a subtle border in dark mode for card edge definition,
 * and a refined, elegant border in light mode to frame views cleanly without thickness.
 */
@Composable
fun sectionCardBorder(): androidx.compose.foundation.BorderStroke {
    val isDark = isAppInDarkTheme()
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    return androidx.compose.runtime.remember(isDark, outlineColor) {
        if (isDark) {
            androidx.compose.foundation.BorderStroke(
                1.dp,
                outlineColor.copy(alpha = 0.6f)
            )
        } else {
            androidx.compose.foundation.BorderStroke(
                1.dp,
                Color(0xFFE2D7CE)
            )
        }
    }
}

/**
 * In light mode, 0.dp elevation eliminates the dark ambient shadow outline that looks like a thick border.
 * In dark mode, 1.dp elevation provides subtle surface depth.
 */
@Composable
fun sectionCardElevation(): androidx.compose.material3.CardElevation {
    return if (isAppInDarkTheme()) {
        CardDefaults.cardElevation(defaultElevation = 1.dp)
    } else {
        CardDefaults.cardElevation(defaultElevation = 0.dp)
    }
}

/**
 * In light mode, provides crisp surface background against the warm cream screen background.
 * In dark mode, provides semi-transparent surfaceVariant.
 */
@Composable
fun sectionCardColors(): androidx.compose.material3.CardColors {
    val isDark = isAppInDarkTheme()
    val containerColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    return CardDefaults.cardColors(containerColor = containerColor)
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false, // Use our intentional spiritual palette by default
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
