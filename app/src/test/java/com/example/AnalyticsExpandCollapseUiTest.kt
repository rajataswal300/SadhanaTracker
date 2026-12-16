package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.model.ActivitySession
import com.example.data.model.DailyChecklistCompletion
import com.example.data.model.DailySummary
import com.example.ui.components.BookReadingTrendChartCard
import com.example.ui.components.ChecklistCompletionTrendCard
import com.example.ui.components.MayaAttackTrendChartCard
import com.example.ui.components.MorningChantingTrendChartCard
import com.example.ui.components.SleepDurationTrendChartCard
import com.example.ui.components.SleepSchedulePatternCard
import com.example.ui.components.SpiritualHabitsMatrixCard
import com.example.ui.viewmodel.AnalyticsHelper
import com.example.ui.viewmodel.ConsolidatedReport
import com.example.ui.viewmodel.CustomDateRange
import com.example.ui.viewmodel.PeriodFilter
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnalyticsExpandCollapseUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleReport(): ConsolidatedReport {
        val anchorCal = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 16, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val sessions = listOf(
            ActivitySession(dateKey = "2026-11-13", activityType = "SLEEP", subType = "NIGHT_SLEEP", durationMinutes = 300),
            ActivitySession(dateKey = "2026-11-14", activityType = "SLEEP", subType = "NIGHT_SLEEP", durationMinutes = 390),
            ActivitySession(dateKey = "2026-11-14", activityType = "SLEEP", subType = "DAY_NAP", durationMinutes = 30),
            ActivitySession(dateKey = "2026-11-15", activityType = "SLEEP", subType = "NIGHT_SLEEP", durationMinutes = 420),
            ActivitySession(dateKey = "2026-11-16", activityType = "SLEEP", subType = "NIGHT_SLEEP", durationMinutes = 450),
            ActivitySession(dateKey = "2026-11-14", activityType = "READING", subType = "READING", durationMinutes = 35),
            ActivitySession(dateKey = "2026-11-15", activityType = "READING", subType = "READING", durationMinutes = 45),
            ActivitySession(dateKey = "2026-11-16", activityType = "READING", subType = "READING", durationMinutes = 55)
        )
        val summaries = listOf(
            DailySummary(
                dateKey = "2026-11-13",
                chanted16Rounds = false,
                prabhupadaLectureWatched = false,
                strongMayaAttack = true
            ),
            DailySummary(
                dateKey = "2026-11-14",
                bedTimePreviousNight = "10:30 PM",
                wakeUpTime = "04:30 AM",
                chanted16Rounds = true,
                prabhupadaLectureWatched = true
            ),
            DailySummary(
                dateKey = "2026-11-15",
                bedTimePreviousNight = "10:15 PM",
                wakeUpTime = "04:15 AM",
                chanted16Rounds = true,
                prabhupadaLectureWatched = true
            ),
            DailySummary(
                dateKey = "2026-11-16",
                bedTimePreviousNight = "10:00 PM",
                wakeUpTime = "04:00 AM",
                chanted16Rounds = true,
                prabhupadaLectureWatched = true
            )
        )
        val completions = listOf(
            DailyChecklistCompletion(dateKey = "2026-11-14", itemId = 1L, isCompleted = true),
            DailyChecklistCompletion(dateKey = "2026-11-15", itemId = 1L, isCompleted = true),
            DailyChecklistCompletion(dateKey = "2026-11-16", itemId = 1L, isCompleted = true)
        )
        return AnalyticsHelper.buildConsolidatedReport(
            period = PeriodFilter.THREE_DAYS,
            customRange = CustomDateRange(),
            sessions = sessions,
            summaries = summaries,
            checklistTotalCount = 2,
            checklistCompletions = completions,
            nowMillis = anchorCal.timeInMillis
        )
    }

    @Test
    fun `analytics chart cards start collapsed and expand or collapse on click`() {
        val report = sampleReport()

        composeTestRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    SleepDurationTrendChartCard(report = report)
                    SleepSchedulePatternCard(report = report)
                    MorningChantingTrendChartCard(report = report)
                    BookReadingTrendChartCard(report = report)
                    MayaAttackTrendChartCard(report = report)
                    SpiritualHabitsMatrixCard(report = report)
                    ChecklistCompletionTrendCard(report = report)
                }
            }
        }

        composeTestRule.waitForIdle()

        // All 7 graph headers are visible (scrolling into view on compact Robolectric viewport)
        composeTestRule.onNodeWithText("Sleep Duration & Pattern").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Bedtime & Wake-Up Pattern").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Chanting Completed at Morning").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Book Reading Trend").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Maya Attack & Resistance").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("3 days since last attack", substring = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Daily Sadhana Habits Timeline").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Daily Checklist Completion").performScrollTo().assertIsDisplayed()

        // Inner chart content starts collapsed (not in hierarchy)
        composeTestRule.onNodeWithText("Night Sleep").assertDoesNotExist()
        composeTestRule.onNodeWithText("Wake-Up Time").assertDoesNotExist()
        composeTestRule.onNodeWithText("Morning Chanted").assertDoesNotExist()
        composeTestRule.onNodeWithText("Daily Reading").assertDoesNotExist()
        composeTestRule.onNodeWithText("Since Last Attack").assertDoesNotExist()
        composeTestRule.onNodeWithText("Maya Check").assertDoesNotExist()
        composeTestRule.onNodeWithText(
            "Tap any point to inspect daily checklist score",
            substring = true
        ).assertDoesNotExist()

        // Tap Sleep Duration card header -> expands only Sleep Duration chart
        composeTestRule.onNodeWithTag("sleep_duration_chart_card_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Night Sleep").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Day Nap").performScrollTo().assertIsDisplayed()
        // Others remain collapsed
        composeTestRule.onNodeWithText("Wake-Up Time").assertDoesNotExist()
        composeTestRule.onNodeWithText("Morning Chanted").assertDoesNotExist()
        composeTestRule.onNodeWithText("Since Last Attack").assertDoesNotExist()

        // Tap Sleep Duration card header again -> collapses back
        composeTestRule.onNodeWithTag("sleep_duration_chart_card_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Night Sleep").assertDoesNotExist()

        // Tap Morning Chanting card header -> expands Morning Chanting trend view
        composeTestRule.onNodeWithTag("morning_chanting_trend_chart_card_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Morning Chanted").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("3d Consistency Trend").performScrollTo().assertIsDisplayed()

        // Tap Maya Attack card header -> expands dedicated Maya Resistance view
        composeTestRule.onNodeWithTag("maya_attack_chart_card_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Since Last Attack").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Clean Streak (Days)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Maya Attack (Reset)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Habit & Sleep Pattern on Attack Days (1 logged)").performScrollTo().assertIsDisplayed()

        // Tap Maya Attack card header again -> collapses back
        composeTestRule.onNodeWithTag("maya_attack_chart_card_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Since Last Attack").assertDoesNotExist()

        // Tap Habits Matrix card header -> expands Habits Timeline with explicit Morning Chanting label
        composeTestRule.onNodeWithTag("spiritual_habits_matrix_card_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Morning Chanting").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Maya Check").performScrollTo().assertIsDisplayed()
    }
}
