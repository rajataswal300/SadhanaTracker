package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.model.ChecklistEntry
import com.example.data.model.ChecklistItem
import com.example.data.model.DailySummary
import com.example.data.model.PriorityItemKey
import com.example.data.model.PrioritySkipRule
import com.example.data.model.PrioritySkipRules
import com.example.data.prefs.LayoutPreferences
import com.example.data.repository.TrackerRepository
import com.example.ui.components.ActivityPriorityDialog
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.AnalyticsHelper
import com.example.ui.viewmodel.DailyTrackerViewModel
import com.example.ui.viewmodel.QuickPulsePriorityAction
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w420dp-h840dp")
class PrioritySkipRulesTest {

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

    private fun timeAt(hour: Int, minute: Int): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test
    fun `default rules skip chanting at 12 PM, and disabling chanting rule persists`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val todayKey = AnalyticsHelper.formatDateKey(timeAt(10, 0))
        val summary = DailySummary(dateKey = todayKey, chanted16Rounds = false, prabhupadaLectureWatched = false)

        val defaultRules = PrioritySkipRules.defaultRules()
        assertEquals(PrioritySkipRule(enabled = true, cutoffMinutesOfDay = 720), defaultRules[PriorityItemKey.Chanting])

        // Default rule: active at 11:59 AM, skipped at 12:00 PM
        assertEquals(
            QuickPulsePriorityAction.OpenChanting,
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = summary,
                sessionsToday = emptyList(),
                checklistToday = emptyList(),
                targetReadingMinutes = 30L,
                nowMillis = timeAt(11, 59)
            )
        )
        val atNoon = DailyTrackerViewModel.resolvePriorityActionFromData(
            summaryToday = summary,
            sessionsToday = emptyList(),
            checklistToday = emptyList(),
            targetReadingMinutes = 30L,
            nowMillis = timeAt(12, 0)
        )
        assertTrue(atNoon is QuickPulsePriorityAction.ChooseReadingOrLecture)

        // Explicitly disable Chanting skip rule and verify persistence across reload
        viewModel.updatePrioritySkipRule(
            PriorityItemKey.Chanting,
            PrioritySkipRule(enabled = false, cutoffMinutesOfDay = 720)
        )
        val reloaded = PrioritySkipRules.normalize(
            LayoutPreferences(context).getPrioritySkipRules(),
            emptyList()
        )
        assertEquals(false, reloaded[PriorityItemKey.Chanting]?.enabled)

        val afterNoonWithoutCutoff = DailyTrackerViewModel.resolvePriorityActionFromData(
            summaryToday = summary,
            sessionsToday = emptyList(),
            checklistToday = emptyList(),
            targetReadingMinutes = 30L,
            nowMillis = timeAt(20, 30),
            skipRules = reloaded
        )
        assertEquals(QuickPulsePriorityAction.OpenChanting, afterNoonWithoutCutoff)
    }

    @Test
    fun `custom skip rules filter reading, lecture, todo navigation, chooser ties, and todo highlight`() {
        val todayKey = AnalyticsHelper.formatDateKey(timeAt(10, 0))
        val summary = DailySummary(dateKey = todayKey, chanted16Rounds = false, prabhupadaLectureWatched = false)
        val urgent = ChecklistEntry(ChecklistItem(id = 1L, title = "Morning seva", createdAtMillis = 0L), false)
        val evening = ChecklistEntry(ChecklistItem(id = 2L, title = "Evening review", createdAtMillis = 1L), false)

        val rules = mapOf(
            PriorityItemKey.Chanting to PrioritySkipRule(enabled = true, cutoffMinutesOfDay = 12 * 60),
            PriorityItemKey.Reading to PrioritySkipRule(enabled = true, cutoffMinutesOfDay = 17 * 60 + 30),
            PriorityItemKey.Lecture to PrioritySkipRule(enabled = true, cutoffMinutesOfDay = 21 * 60),
            PriorityItemKey.TodoItem(1L) to PrioritySkipRule(enabled = true, cutoffMinutesOfDay = 10 * 60),
            PriorityItemKey.TodoItem(2L) to PrioritySkipRule(enabled = false, cutoffMinutesOfDay = 22 * 60)
        )

        // At 17:30, Chanting (12:00) and Reading (17:30) are skipped -> Lecture opens directly (no tie dialog!)
        val at530pm = DailyTrackerViewModel.resolvePriorityActionFromData(
            summaryToday = summary,
            sessionsToday = emptyList(),
            checklistToday = listOf(urgent, evening),
            targetReadingMinutes = 30L,
            nowMillis = timeAt(17, 30),
            skipRules = rules
        )
        assertEquals(QuickPulsePriorityAction.OpenLecture, at530pm)

        // Top pending todo highlight skips Todo 1 (cutoff 10:00) at 10:00 and picks Todo 2
        assertEquals(
            1L,
            DailyTrackerViewModel.resolveTopPendingTodoIdFromData(
                checklistToday = listOf(urgent, evening),
                skipRules = rules,
                nowMillis = timeAt(9, 59)
            )
        )
        assertEquals(
            2L,
            DailyTrackerViewModel.resolveTopPendingTodoIdFromData(
                checklistToday = listOf(urgent, evening),
                skipRules = rules,
                nowMillis = timeAt(10, 0)
            )
        )

        // At 21:00, Chanting, Reading, Lecture, and Todo 1 are all skipped -> Todo 2 opens with highlight 2L
        val at9pm = DailyTrackerViewModel.resolvePriorityStepFromData(
            summaryToday = summary,
            sessionsToday = emptyList(),
            checklistToday = listOf(urgent, evening),
            targetReadingMinutes = 30L,
            nowMillis = timeAt(21, 0),
            skipRules = rules
        )
        assertEquals(QuickPulsePriorityAction.OpenDailyTodo, at9pm.action)
        assertEquals(2L, at9pm.highlightedTodoItemId)

        // Deleted todo rule is pruned on normalize
        val pruned = PrioritySkipRules.normalize(rules, activeTodoIds = listOf(2L))
        assertNull(pruned[PriorityItemKey.TodoItem(1L)])
        assertTrue(pruned.containsKey(PriorityItemKey.TodoItem(2L)))
    }

    @Test
    fun `ActivityPriorityDialog clock button enables, disables, and resets skip rules`() {
        val sampleTodos = listOf(ChecklistItem(id = 7L, title = "Morning sloka", createdAtMillis = 0L))
        composeRule.setContent {
            MyApplicationTheme {
                val tiers by viewModel.activityPriorityTiers.collectAsStateWithLifecycle()
                val rules by viewModel.prioritySkipRules.collectAsStateWithLifecycle()
                ActivityPriorityDialog(
                    tiers = tiers,
                    checklistItems = sampleTodos,
                    skipRules = rules,
                    onMoveUp = { viewModel.movePriorityItemUp(it) },
                    onMoveDown = { viewModel.movePriorityItemDown(it) },
                    onToggleTieWithAbove = { viewModel.togglePriorityTieWithAbove(it) },
                    onUpdateSkipRule = { k, r -> viewModel.updatePrioritySkipRule(k, r) },
                    onResetDefaults = { viewModel.resetActivityPriorityTiers() },
                    onDismiss = {}
                )
            }
        }

        // Chanting shows default Skip after badge
        composeRule.onNodeWithTag("priority_skip_label_chanting", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("priority_skip_label_reading", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        // Enable skip rule on Book Reading by tapping item name/header + dialog switch + Save
        composeRule.onNodeWithTag("priority_skip_reading").performScrollTo().performClick()
        composeRule.onNodeWithTag("priority_skip_rule_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("skip_rule_enable_switch").performClick()
        composeRule.onNodeWithTag("skip_rule_save_button").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("priority_skip_label_reading", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }

        // Disable Chanting's default skip rule
        composeRule.onNodeWithTag("priority_skip_chanting").performScrollTo().performClick()
        composeRule.onNodeWithTag("priority_skip_rule_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("skip_rule_enable_switch").performClick()
        composeRule.onNodeWithTag("skip_rule_save_button").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("priority_skip_label_chanting", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }

        // Reset restores Chanting default and clears Book Reading skip rule
        composeRule.onNodeWithTag("priority_dialog_reset_button").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("priority_skip_label_chanting", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("priority_skip_label_reading", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }
        assertFalse(composeRule.onAllNodesWithTag("priority_skip_label_chanting", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }
}
