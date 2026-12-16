package com.example

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.model.AppThemeMode
import com.example.data.prefs.LayoutPreferences
import com.example.data.repository.TrackerRepository
import com.example.ui.components.AppThemePickerDialog
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.WarmBackgroundLight
import com.example.ui.theme.WarmSurfaceLight
import com.example.ui.theme.homeClockDigitColor
import com.example.ui.theme.isAppInDarkTheme
import com.example.ui.theme.notesChipPalette
import com.example.ui.viewmodel.DailyTrackerViewModel
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ThemeSwitcherUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var layoutPrefs: LayoutPreferences
    private lateinit var viewModel: DailyTrackerViewModel

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        layoutPrefs = LayoutPreferences(context)
        layoutPrefs.saveAppThemeMode(AppThemeMode.SYSTEM)
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repository = TrackerRepository(db.activityDao(), db.bookDao(), layoutPreferences = layoutPrefs)
        viewModel = DailyTrackerViewModel(repository, layoutPrefs)
    }

    @After
    fun tearDown() {
        layoutPrefs.saveAppThemeMode(AppThemeMode.SYSTEM)
        viewModel.viewModelScope.cancel()
        Thread.sleep(100)
        db.close()
    }

    @Test
    fun lightModeUsesSoftWarmParchmentWithoutPureWhiteAndDarkModeRemainsUnchanged() {
        var lightBg = Color.Unspecified
        var lightSurface = Color.Unspecified
        var lightNotesBg = Color.Unspecified
        var lightIsDark = true

        var lightContainerLowest = Color.Unspecified

        var lightClockDigit = Color.Unspecified
        var darkBg = Color.Unspecified
        var darkSurface = Color.Unspecified
        var darkClockDigit = Color.Unspecified
        var darkIsDark = false

        composeTestRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.LIGHT) {
                lightBg = MaterialTheme.colorScheme.background
                lightSurface = MaterialTheme.colorScheme.surface
                lightContainerLowest = MaterialTheme.colorScheme.surfaceContainerLowest
                lightNotesBg = notesChipPalette().background
                lightClockDigit = homeClockDigitColor()
                lightIsDark = isAppInDarkTheme()
            }
            MyApplicationTheme(themeMode = AppThemeMode.DARK) {
                darkBg = MaterialTheme.colorScheme.background
                darkSurface = MaterialTheme.colorScheme.surface
                darkClockDigit = homeClockDigitColor()
                darkIsDark = isAppInDarkTheme()
            }
        }
        composeTestRule.waitForIdle()

        assertFalse("Light mode should report isAppInDarkTheme() == false", lightIsDark)
        assertNotEquals("Light background must not be pure white", Color.White, lightBg)
        assertNotEquals("Light surface must not be pure white", Color.White, lightSurface)
        assertEquals(WarmBackgroundLight, lightBg)
        assertEquals(WarmSurfaceLight, lightSurface)
        assertTrue(
            "Light background luminance (${lightBg.luminance()}) should be noticeably dimmer (< 0.60)",
            lightBg.luminance() < 0.60f
        )
        assertTrue(
            "Light surface luminance (${lightSurface.luminance()}) should stay muted (< 0.65) and >= 0.50",
            lightSurface.luminance() < 0.65f && lightSurface.luminance() >= 0.50f
        )
        assertTrue(
            "Light lowest container luminance (${lightContainerLowest.luminance()}) should avoid bright off-white (< 0.70)",
            lightContainerLowest.luminance() < 0.70f
        )
        assertNotEquals("Notes chip should not be ultra-bright cream", Color(0xFFFFF9DC), lightNotesBg)
        assertEquals("Light clock digits should use crisp deep digital green", Color(0xFF07661A), lightClockDigit)

        assertTrue("Dark mode should report isAppInDarkTheme() == true", darkIsDark)
        assertEquals("Dark background should remain unchanged", DarkBackground, darkBg)
        assertEquals("Dark surface should remain unchanged", DarkSurface, darkSurface)
        assertEquals("Dark clock digits should use vibrant emerald green", Color(0xFF1EE63B), darkClockDigit)
    }

    @Test
    fun themePickerDialogSwitchesBetweenSystemLightAndDarkAndPersists() {
        var observedIsDark = false
        var observedBg = Color.Unspecified

        composeTestRule.setContent {
            val activeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            var showDialog by remember { mutableStateOf(true) }

            MyApplicationTheme(themeMode = activeMode) {
                observedIsDark = isAppInDarkTheme()
                observedBg = MaterialTheme.colorScheme.background

                if (showDialog) {
                    AppThemePickerDialog(
                        currentMode = activeMode,
                        onSelectMode = { viewModel.setThemeMode(it) },
                        onDismiss = { showDialog = false }
                    )
                }
            }
        }

        // Verify all 3 options render
        composeTestRule.onNodeWithTag("theme_picker_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("theme_option_system").assertIsDisplayed()
        composeTestRule.onNodeWithTag("theme_option_light").assertIsDisplayed()
        composeTestRule.onNodeWithTag("theme_option_dark").assertIsDisplayed()
        composeTestRule.onNodeWithText("Warm tan & stone sand (low glare)").assertIsDisplayed()

        // Switch to Dark -> verify dark palette activates & persists
        composeTestRule.onNodeWithTag("theme_option_dark").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AppThemeMode.DARK, viewModel.themeMode.value)
        assertEquals(AppThemeMode.DARK, layoutPrefs.getAppThemeMode())
        assertTrue(observedIsDark)
        assertEquals(DarkBackground, observedBg)
    }

    @Test
    fun navigationBarIsTransparentWithContrastScrimDisabledAndSyncsWithActiveTheme() {
        var hostActivity: Activity? = null

        composeTestRule.setContent {
            val activeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val ctx = LocalView.current.context
            hostActivity = remember(ctx) {
                var c: Context? = ctx
                while (c is ContextWrapper && c !is Activity) {
                    c = c.baseContext
                }
                c as? Activity
            }

            MyApplicationTheme(themeMode = activeMode) {
                androidx.compose.material3.Surface(
                    color = MaterialTheme.colorScheme.background
                ) {}
            }
        }

        // Light mode: transparent nav bar, contrast scrim disabled, dark nav icons (lightAppearance = true)
        composeTestRule.runOnIdle { viewModel.setThemeMode(AppThemeMode.LIGHT) }
        composeTestRule.waitForIdle()

        val activity = hostActivity!!
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        assertEquals(
            "Navigation bar should be transparent so WarmBackgroundLight shows seamlessly",
            android.graphics.Color.TRANSPARENT,
            window.navigationBarColor
        )
        assertFalse(
            "Forced 3-button contrast scrim must be disabled to avoid white tint",
            window.isNavigationBarContrastEnforced
        )
        assertTrue(
            "Light mode should use dark navigation bar icons",
            controller.isAppearanceLightNavigationBars
        )

        // Dark mode: transparent nav bar, contrast scrim disabled, light nav icons (lightAppearance = false)
        composeTestRule.runOnIdle { viewModel.setThemeMode(AppThemeMode.DARK) }
        composeTestRule.waitForIdle()

        assertEquals(android.graphics.Color.TRANSPARENT, window.navigationBarColor)
        assertFalse(window.isNavigationBarContrastEnforced)
        assertFalse(
            "Dark mode should use light navigation bar icons",
            controller.isAppearanceLightNavigationBars
        )
    }
}
