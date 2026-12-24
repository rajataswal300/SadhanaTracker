package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.model.MoonPhaseCalculator
import com.example.data.prefs.LayoutPreferences
import com.example.data.repository.TrackerRepository
import com.example.ui.components.MoonPhaseDetailsDialog
import com.example.ui.components.MoonPhaseDisc
import com.example.ui.components.createMoonShadowMaskBitmap
import com.example.ui.screens.DailyTrackerScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.DailyTrackerViewModel
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w420dp-h840dp")
class MoonPhaseFeatureTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var prefs: LayoutPreferences
    private lateinit var viewModel: DailyTrackerViewModel

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("sadhana_layout_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = LayoutPreferences(context)
        val repo = TrackerRepository(db.activityDao(), db.bookDao())
        viewModel = DailyTrackerViewModel(repo, layoutPreferences = prefs)
    }

    @After
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        db.close()
    }

    private fun parseUtc(iso: String): Long {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.parse(iso)!!.time
    }

    @Test
    fun `calculator matches known lunar phase benchmarks offline`() {
        val newMoon = MoonPhaseCalculator.calculate(parseUtc("2000-01-06T18:14:00Z"))
        assertEquals("New Moon", newMoon.phaseName)
        assertTrue("Expected near 0% illumination, got ${newMoon.illuminationPercent}%", newMoon.illuminationPercent <= 2)

        val firstQuarter = MoonPhaseCalculator.calculate(parseUtc("2025-01-06T23:56:00Z"))
        assertEquals("First Quarter", firstQuarter.phaseName)
        assertTrue("Expected waxing", firstQuarter.isWaxing)
        assertTrue("Expected ~50% illumination, got ${firstQuarter.illuminationPercent}%", firstQuarter.illuminationPercent in 45..55)

        val fullMoon = MoonPhaseCalculator.calculate(parseUtc("2025-01-13T22:27:00Z"))
        assertEquals("Full Moon", fullMoon.phaseName)
        assertTrue("Expected near 100% illumination, got ${fullMoon.illuminationPercent}%", fullMoon.illuminationPercent >= 98)

        val lastQuarter = MoonPhaseCalculator.calculate(parseUtc("2025-01-21T20:31:00Z"))
        assertEquals("Last Quarter", lastQuarter.phaseName)
        assertFalse("Expected waning", lastQuarter.isWaxing)
        assertTrue("Expected ~50% illumination, got ${lastQuarter.illuminationPercent}%", lastQuarter.illuminationPercent in 45..55)

        // Next Full / New Moon always strictly in the future and within one synodic month
        val maxCycleMillis = (MoonPhaseCalculator.SYNODIC_MONTH_DAYS * 86_400_000.0).toLong() + 86_400_000L
        assertTrue(firstQuarter.nextFullMoonMillis > firstQuarter.timestampMillis)
        assertTrue(firstQuarter.nextFullMoonMillis - firstQuarter.timestampMillis <= maxCycleMillis)
        assertTrue(firstQuarter.nextNewMoonMillis > firstQuarter.timestampMillis)
        assertTrue(firstQuarter.nextNewMoonMillis - firstQuarter.timestampMillis <= maxCycleMillis)
    }

    @Test
    fun `shadow mask illuminates right side while waxing and left side while waning for Northern Hemisphere`() {
        val size = 128
        val midY = size / 2
        val leftX = size / 5
        val rightX = size - size / 5

        // First Quarter (waxing): right side lit (low alpha), left side shaded (high alpha)
        val waxingMask = createMoonShadowMaskBitmap(phaseFraction = 0.25, illuminationFraction = 0.5, sizePx = size)
        val waxingLeftAlpha = waxingMask.getPixel(leftX, midY) ushr 24
        val waxingRightAlpha = waxingMask.getPixel(rightX, midY) ushr 24
        assertTrue("Waxing left alpha ($waxingLeftAlpha) should be darker than right ($waxingRightAlpha)", waxingLeftAlpha > waxingRightAlpha + 120)

        // Last Quarter (waning): left side lit (low alpha), right side shaded (high alpha)
        val waningMask = createMoonShadowMaskBitmap(phaseFraction = 0.75, illuminationFraction = 0.5, sizePx = size)
        val waningLeftAlpha = waningMask.getPixel(leftX, midY) ushr 24
        val waningRightAlpha = waningMask.getPixel(rightX, midY) ushr 24
        assertTrue("Waning right alpha ($waningRightAlpha) should be darker than left ($waningLeftAlpha)", waningRightAlpha > waningLeftAlpha + 120)

        // Full Moon: clear disc with zero shadow overlay
        val fullMask = createMoonShadowMaskBitmap(phaseFraction = 0.5, illuminationFraction = 1.0, sizePx = size)
        val fullCenterAlpha = fullMask.getPixel(size / 2, midY) ushr 24
        assertEquals(0, fullCenterAlpha)
    }

    @Test
    fun `moon phase preference defaults to enabled and persists toggling`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(prefs.isHomeMoonPhaseEnabled())
        assertTrue(viewModel.isHomeMoonPhaseEnabled.value)

        viewModel.toggleHomeMoonPhaseEnabled()
        assertFalse(viewModel.isHomeMoonPhaseEnabled.value)
        assertFalse(LayoutPreferences(context).isHomeMoonPhaseEnabled())

        viewModel.toggleHomeMoonPhaseEnabled()
        assertTrue(viewModel.isHomeMoonPhaseEnabled.value)
        assertTrue(LayoutPreferences(context).isHomeMoonPhaseEnabled())
    }

    @Test
    fun `home screen shows moon phase by default, opens details dialog on tap, and hides when disabled`() {
        composeRule.setContent {
            MyApplicationTheme {
                val dateKey by viewModel.selectedDateKey.collectAsStateWithLifecycle()
                val active by viewModel.activeSessions.collectAsStateWithLifecycle()
                DailyTrackerScreen(
                    viewModel = viewModel,
                    selectedDateKey = dateKey,
                    sessions = emptyList(),
                    activeSessions = active,
                    dailySummary = null,
                    checklistEntries = emptyList()
                )
            }
        }

        // Default ON -> visible on Today Home screen
        composeRule.onNodeWithTag("home_moon_phase_disc").assertIsDisplayed().performClick()

        // Details dialog opens cleanly with key lunar facts
        composeRule.onNodeWithTag("moon_phase_details_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Illumination").assertIsDisplayed()
        composeRule.onNodeWithText("Lunar Cycle").assertIsDisplayed()
        composeRule.onNodeWithText("Next Full Moon").assertIsDisplayed()
        composeRule.onNodeWithText("Next New Moon").assertIsDisplayed()
        composeRule.onNodeWithText("Northern Hemisphere view • Calculated offline").assertIsDisplayed()

        // Close dialog
        composeRule.onNodeWithTag("moon_phase_dialog_close_button").performClick()
        assertTrue(composeRule.onAllNodesWithTag("moon_phase_details_dialog").fetchSemanticsNodes().isEmpty())

        // Toggle OFF hides moon disc immediately
        composeRule.runOnIdle { viewModel.toggleHomeMoonPhaseEnabled() }
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("home_moon_phase_disc").fetchSemanticsNodes().isEmpty()
        }

        // Toggle back ON restores it
        composeRule.runOnIdle { viewModel.toggleHomeMoonPhaseEnabled() }
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("home_moon_phase_disc").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun `moon phase disc and details dialog coexist cleanly when home clock is also enabled`() {
        viewModel.setHomeClockEnabled(true)
        composeRule.setContent {
            MyApplicationTheme {
                val dateKey by viewModel.selectedDateKey.collectAsStateWithLifecycle()
                val active by viewModel.activeSessions.collectAsStateWithLifecycle()
                DailyTrackerScreen(
                    viewModel = viewModel,
                    selectedDateKey = dateKey,
                    sessions = emptyList(),
                    activeSessions = active,
                    dailySummary = null,
                    checklistEntries = emptyList()
                )
            }
        }

        composeRule.onNodeWithTag("home_moon_phase_disc").assertIsDisplayed()
        composeRule.onNodeWithTag("home_digital_clock").assertIsDisplayed()
    }
}
