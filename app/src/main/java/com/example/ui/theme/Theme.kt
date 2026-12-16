package com.example.ui.theme

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CardElevation
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.AppThemeMode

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
    surfaceDim = WarmSurfaceDimLight,
    surfaceBright = WarmSurfaceBrightLight,
    surfaceContainerLowest = WarmSurfaceContainerLowestLight,
    surfaceContainerLow = WarmSurfaceContainerLowLight,
    surfaceContainer = WarmSurfaceContainerLight,
    surfaceContainerHigh = WarmSurfaceContainerHighLight,
    surfaceContainerHighest = WarmSurfaceContainerHighestLight,
    outline = Color(0xFF9F917E),
    outlineVariant = Color(0xFFB5A793)
)

/**
 * Accurately detects whether the active theme is dark using surface luminance.
 */
@Composable
fun isAppInDarkTheme(): Boolean {
    return MaterialTheme.colorScheme.surface.luminance() < 0.5f
}

/**
 * Resolves effective darkTheme boolean from user-selected AppThemeMode.
 */
@Composable
fun resolveDarkTheme(themeMode: AppThemeMode): Boolean {
    return when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
}

/**
 * Returns a subtle border in dark mode for card edge definition,
 * and a calm warm stone border in light mode to frame sand cards cleanly.
 */
@Composable
fun sectionCardBorder(): BorderStroke {
    val isDark = isAppInDarkTheme()
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    return remember(isDark, outlineColor) {
        if (isDark) {
            BorderStroke(1.dp, outlineColor.copy(alpha = 0.6f))
        } else {
            BorderStroke(1.dp, Color(0xFFB3A490))
        }
    }
}

/**
 * In light mode, 0.dp elevation avoids harsh drop shadows over parchment.
 * In dark mode, 1.dp elevation provides subtle surface depth.
 */
@Composable
fun sectionCardElevation(): CardElevation {
    return if (isAppInDarkTheme()) {
        CardDefaults.cardElevation(defaultElevation = 1.dp)
    } else {
        CardDefaults.cardElevation(defaultElevation = 0.dp)
    }
}

/**
 * In light mode, provides muted warm sand surface against the soft parchment background.
 * In dark mode, provides semi-transparent surfaceVariant.
 */
@Composable
fun sectionCardColors(): CardColors {
    val isDark = isAppInDarkTheme()
    val containerColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    return CardDefaults.cardColors(containerColor = containerColor)
}

@Composable
fun sleepAccentColor(): Color = if (isAppInDarkTheme()) Color(0xFF9FA8DA) else Color(0xFF39488C)

@Composable
fun napAccentColor(): Color = if (isAppInDarkTheme()) Color(0xFF4DD0E1) else Color(0xFF1D6B78)

@Composable
fun bedtimeAccentColor(): Color = if (isAppInDarkTheme()) Color(0xFFB39DDB) else Color(0xFF513885)

@Composable
fun chantingAccentColor(): Color = if (isAppInDarkTheme()) Color(0xFFFFB74D) else Color(0xFF9E5016)

@Composable
fun lectureAccentColor(): Color = if (isAppInDarkTheme()) Color(0xFF81C784) else Color(0xFF285F38)

@Composable
fun dailyTodoAccentColor(): Color = if (isAppInDarkTheme()) Color(0xFF4DB6AC) else Color(0xFF1F615A)

@Composable
fun mayaAlertAccentColor(): Color = if (isAppInDarkTheme()) Color(0xFFE57373) else Color(0xFFA13232)

@Composable
fun mayaAlertBannerBackground(): Color = if (isAppInDarkTheme()) {
    Color(0xFFD32F2F).copy(alpha = 0.16f)
} else {
    Color(0xFFCEB3AC)
}

@Composable
fun homeClockDigitColor(): Color = if (isAppInDarkTheme()) Color(0xFF1EE63B) else Color(0xFF07661A)

data class NotesChipPalette(
    val background: Color,
    val border: Color,
    val content: Color
)

@Composable
fun notesChipPalette(): NotesChipPalette = if (isAppInDarkTheme()) {
    NotesChipPalette(
        background = Color(0xFF352E1D),
        border = Color(0xFF9E8238).copy(alpha = 0.45f),
        content = Color(0xFFE6D19A)
    )
} else {
    NotesChipPalette(
        background = Color(0xFFD1C59F),
        border = Color(0xFF9E8748).copy(alpha = 0.50f),
        content = Color(0xFF4A380C)
    )
}

fun resolveDarkThemeNonComposable(context: Context, themeMode: AppThemeMode): Boolean {
    return when (themeMode) {
        AppThemeMode.SYSTEM -> {
            val nightMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            nightMask == Configuration.UI_MODE_NIGHT_YES
        }
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
}

private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}

/**
 * Configures transparent edge-to-edge system bars without Android's default white 3-button scrim,
 * keeping navigation bar colors and icon contrast aligned with the active in-app theme.
 */
fun applyEdgeToEdgeTheme(activity: ComponentActivity, darkTheme: Boolean) {
    val transparent = android.graphics.Color.TRANSPARENT
    val legacyDarkScrim = android.graphics.Color.argb(0x80, 0x1B, 0x1B, 0x1B)
    val barStyle = if (darkTheme) {
        SystemBarStyle.dark(transparent)
    } else {
        SystemBarStyle.light(transparent, legacyDarkScrim)
    }
    activity.enableEdgeToEdge(
        statusBarStyle = barStyle,
        navigationBarStyle = barStyle
    )
    val window = activity.window
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        window.isNavigationBarContrastEnforced = false
        window.isStatusBarContrastEnforced = false
    }
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.isAppearanceLightNavigationBars = !darkTheme
    controller.isAppearanceLightStatusBars = !darkTheme
}

@Composable
fun MyApplicationTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    darkTheme: Boolean = resolveDarkTheme(themeMode),
    dynamicColor: Boolean = false, // Use our intentional low-glare warm parchment / espresso palette
    systemBarsDark: Boolean = darkTheme,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(view, systemBarsDark) {
            val activity = view.context.findComponentActivity()
            if (activity != null) {
                applyEdgeToEdgeTheme(activity = activity, darkTheme = systemBarsDark)
            }
            onDispose {}
        }
    }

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
