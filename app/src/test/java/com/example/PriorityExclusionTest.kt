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
import com.example.data.model.ActivityPriorityOrder
import com.example.data.model.ChecklistEntry
import com.example.data.model.ChecklistItem
import com.example.data.model.DailySummary
import com.example.data.model.PriorityExcludedItems
import com.example.data.model.PriorityItemKey
import com.example.data.model.PrioritySkipRule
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
class PriorityExclusionTest {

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
    fun `excluded items are omitted from normalizeTiers, red dot, chooser ties, and todo highlight`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val morning = timeAt(9, 0)
        val todayKey = AnalyticsHelper.formatDateKey(morning)
        val summary = DailySummary(dateKey = todayKey, chanted16Rounds = false, prabhupadaLectureWatched = false)
        val todo1 = ChecklistEntry(ChecklistItem(id = 1L, title = "Low priority chore", createdAtMillis = 0L), false)
        val todo2 = ChecklistEntry(ChecklistItem(id = 2L, title = "Evening journal", createdAtMillis = 1L), false)

        // Exclude Chanting, Reading, and Todo 1 -> only Lecture and Todo 2 stay active
        val excluded = setOf(
            PriorityItemKey.Chanting,
            PriorityItemKey.Reading,
            PriorityItemKey.TodoItem(1L)
        )
        prefs.saveExcludedPriorityItems(excluded)
        val reloaded = PriorityExcludedItems.normalize(
            LayoutPreferences(context).getExcludedPriorityItems(),
            activeTodoIds = listOf(1L, 2L)
        )
        assertEquals(excluded, reloaded)

        // normalizeTiers must NOT re-add excluded core or todo items
        val tiers = ActivityPriorityOrder.normalizeTiers(
            ActivityPriorityOrder.defaultTiers(listOf(1L, 2L)),
            activeTodoIds = listOf(1L, 2L),
            excludedItems = reloaded
        )
        assertEquals(
            listOf(
                listOf(PriorityItemKey.Lecture),
                listOf(PriorityItemKey.TodoItem(2L))
            ),
            tiers
        )

        // Red dot skips Chanting (even at 9 AM!) and skips Reading (no tie dialog!) -> opens Lecture directly
        val action = DailyTrackerViewModel.resolvePriorityActionFromData(
            summaryToday = summary,
            sessionsToday = emptyList(),
            checklistToday = listOf(todo1, todo2),
            targetReadingMinutes = 30L,
            nowMillis = morning,
            excludedItems = reloaded
        )
        assertEquals(QuickPulsePriorityAction.OpenLecture, action)

        // Top pending todo highlight skips excluded Todo 1 and highlights Todo 2
        assertEquals(
            2L,
            DailyTrackerViewModel.resolveTopPendingTodoIdFromData(
                checklistToday = listOf(todo1, todo2),
                excludedItems = reloaded
            )
        )

        // Excluding ALL items yields AllCompleted and null todo highlight gracefully
        val allExcluded = setOf(
            PriorityItemKey.Chanting,
            PriorityItemKey.Reading,
            PriorityItemKey.Lecture,
            PriorityItemKey.TodoItem(1L),
            PriorityItemKey.TodoItem(2L)
        )
        assertEquals(
            QuickPulsePriorityAction.AllCompleted,
            DailyTrackerViewModel.resolvePriorityActionFromData(
                summaryToday = summary,
                sessionsToday = emptyList(),
                checklistToday = listOf(todo1, todo2),
                targetReadingMinutes = 30L,
                nowMillis = morning,
                excludedItems = allExcluded
            )
        )
        assertNull(
            DailyTrackerViewModel.resolveTopPendingTodoIdFromData(
                checklistToday = listOf(todo1, todo2),
                excludedItems = allExcluded
            )
        )

        // Deleted todo IDs are pruned automatically
        val pruned = PriorityExcludedItems.normalize(excluded, activeTodoIds = listOf(2L))
        assertFalse(PriorityItemKey.TodoItem(1L) in pruned)
        assertTrue(PriorityItemKey.Chanting in pruned)
    }

    @Test
    fun `excluding via item dialog moves item to No Priority section, preserves skip rule on restore, and Reset restores all`() {
        val sampleTodos = listOf(ChecklistItem(id = 7L, title = "Optional note", createdAtMillis = 0L))
        // Save a custom skip rule for Reading before excluding it
        val readingRule = PrioritySkipRule(enabled = true, cutoffMinutesOfDay = 18 * 60)
        viewModel.updatePrioritySkipRule(PriorityItemKey.Reading, readingRule)

        composeRule.setContent {
            MyApplicationTheme {
                val tiers by viewModel.activityPriorityTiers.collectAsStateWithLifecycle()
                val rules by viewModel.prioritySkipRules.collectAsStateWithLifecycle()
                val excluded by viewModel.excludedPriorityItems.collectAsStateWithLifecycle()
                ActivityPriorityDialog(
                    tiers = tiers,
                    checklistItems = sampleTodos,
                    skipRules = rules,
                    excludedItems = excluded,
                    onMoveUp = { viewModel.movePriorityItemUp(it) },
                    onMoveDown = { viewModel.movePriorityItemDown(it) },
                    onToggleTieWithAbove = { viewModel.togglePriorityTieWithAbove(it) },
                    onUpdateSkipRule = { k, r -> viewModel.updatePrioritySkipRule(k, r) },
                    onUpdateItemSettings = { k, inc, r -> viewModel.updatePriorityItemSettings(k, inc, r) },
                    onRestoreItem = { viewModel.restorePriorityItem(it) },
                    onResetDefaults = { viewModel.resetActivityPriorityTiers() },
                    onDismiss = {}
                )
            }
        }

        // Initially no "No Priority" section
        assertTrue(composeRule.onAllNodesWithTag("no_priority_section_header").fetchSemanticsNodes().isEmpty())

        // Tap Book Reading -> toggle Include in priority OFF -> Save
        composeRule.onNodeWithTag("priority_skip_reading").performScrollTo().performClick()
        composeRule.onNodeWithTag("priority_skip_rule_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("priority_include_switch").performClick()
        // Time skip controls hide when excluded
        assertTrue(composeRule.onAllNodesWithTag("skip_rule_enable_switch").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("skip_rule_save_button").performClick()

        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("no_priority_row_reading").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("priority_row_reading").fetchSemanticsNodes().isEmpty()
        }

        // Quick Restore button (+) brings Reading back to active priority WITH its saved 18:00 skip rule intact
        composeRule.onNodeWithTag("priority_restore_reading").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("priority_row_reading").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("no_priority_section_header").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("priority_skip_label_reading", useUnmergedTree = true).assertIsDisplayed()

        // Exclude Chanting too, then tap Reset -> Chanting returns with default rule and No Priority clears
        composeRule.onNodeWithTag("priority_skip_chanting").performScrollTo().performClick()
        composeRule.onNodeWithTag("priority_include_switch").performClick()
        composeRule.onNodeWithTag("skip_rule_save_button").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("no_priority_row_chanting").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("priority_dialog_reset_button").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("priority_row_chanting").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("no_priority_section_header").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("priority_skip_label_chanting", useUnmergedTree = true).assertIsDisplayed()
    }
}
