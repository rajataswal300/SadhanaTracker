package com.example

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.view.KeyEvent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.awareness.AwarenessPreferences
import com.example.data.awareness.NapAlarmController
import com.example.data.awareness.NapAlarmService
import com.example.data.awareness.NapAlarmState
import com.example.data.db.AppDatabase
import com.example.data.model.ActivitySession
import com.example.data.repository.TrackerRepository
import com.example.ui.components.SleepSection
import com.example.ui.screens.NapAlarmActivity
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.DailyTrackerViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NapAlarmAndTimerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: TrackerRepository
    private lateinit var awarenessPreferences: AwarenessPreferences
    private lateinit var viewModel: DailyTrackerViewModel

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("sadhana_awareness_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = TrackerRepository(db.activityDao(), db.bookDao())
        awarenessPreferences = AwarenessPreferences(context)
        viewModel = DailyTrackerViewModel(
            repository = repository,
            awarenessPreferences = awarenessPreferences,
            appContext = context
        )
    }

    @After
    fun tearDown() {
        NapAlarmController.stopAlarmAudioService(context)
        viewModel.viewModelScope.cancel()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        Thread.sleep(100)
        db.close()
    }

    private fun pumpMainLooperUntil(maxWaitMs: Long = 3000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + maxWaitMs
        while (System.currentTimeMillis() < deadline) {
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            if (condition()) return
            Thread.sleep(20)
        }
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    @Test
    fun `nap duration defaults to 25 minutes and persists customized duration across restarts`() {
        assertEquals(25, awarenessPreferences.napDurationMinutes)

        viewModel.updateNapDurationMinutes(40)
        assertEquals(40, viewModel.napAlarmState.value.napDurationMinutes)

        // Fresh instances simulate app relaunch
        val relaunchedPrefs = AwarenessPreferences(context)
        assertEquals(40, relaunchedPrefs.napDurationMinutes)

        // Bounds clamping
        relaunchedPrefs.napDurationMinutes = 0
        assertEquals(1, relaunchedPrefs.napDurationMinutes)
        relaunchedPrefs.napDurationMinutes = 999
        assertEquals(240, relaunchedPrefs.napDurationMinutes)
    }

    @Test
    fun `SleepSection lets user customize quick nap duration and persists updated label`() {
        composeTestRule.setContent {
            val napState by viewModel.napAlarmState.collectAsState()
            MaterialTheme {
                SleepSection(
                    sessions = emptyList(),
                    dailySummary = null,
                    activeSleepSession = null,
                    onStartSleep = { viewModel.startSleepSession(it) },
                    onWakeUp = { viewModel.stopSession(it) },
                    onUpdateTimes = { bed, wake -> viewModel.updateBedAndWakeTimes(bed, wake) },
                    onDeleteSession = { viewModel.deleteSession(it) },
                    isNightTime = false,
                    napAlarmState = napState,
                    onStartTimedNap = { viewModel.startTimedNapSession(it) },
                    onUpdateNapDuration = { viewModel.updateNapDurationMinutes(it) }
                )
            }
        }

        composeTestRule.onNodeWithText("Start 25 mins nap").assertIsDisplayed()
        composeTestRule.onNodeWithTag("customize_nap_duration_button").performClick()
        composeTestRule.onNodeWithTag("customize_nap_duration_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("customize_nap_minutes_input").performTextReplacement("35")
        composeTestRule.onNodeWithTag("customize_nap_save_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Start 35 mins nap").assertIsDisplayed()
        assertEquals(35, AwarenessPreferences(context).napDurationMinutes)
    }

    @Test
    fun `timed nap Wake Up stops alarm and records daytime nap session`() {
        viewModel.startTimedNapSession(25)
        pumpMainLooperUntil {
            val active = runBlocking { db.activityDao().getActiveSessionsOnce() }
            active.any { it.activityType == "SLEEP" && it.subType == "NAP" } &&
                awarenessPreferences.getNapAlarmState().hasScheduledAlarm
        }

        val running = runBlocking { db.activityDao().getActiveSessionsOnce() }.firstOrNull {
            it.activityType == "SLEEP" && it.subType == "NAP"
        }
        assertNotNull(running)
        val sessionId = running!!.id
        assertTrue(awarenessPreferences.getNapAlarmState().hasScheduledAlarm)

        NapAlarmController.triggerNapAlarm(context, sessionId)
        pumpMainLooperUntil { viewModel.napAlarmState.value.isRinging }
        assertTrue(viewModel.napAlarmState.value.isRinging)

        viewModel.wakeUpFromNapAlarm(sessionId)
        pumpMainLooperUntil {
            val s = runBlocking { db.activityDao().getSessionById(sessionId) }
            s?.endTimeMillis != null && !viewModel.napAlarmState.value.isRinging
        }

        val stopped = runBlocking { db.activityDao().getSessionById(sessionId) }
        assertNotNull(stopped)
        assertNotNull(stopped!!.endTimeMillis)
        assertFalse(stopped.isRunning)
        assertFalse(viewModel.napAlarmState.value.isRinging)
        assertEquals(-1L, viewModel.napAlarmState.value.activeSessionId)
    }

    @Test
    fun `Snooze and Stop Alarm keep nap timer running while silencing alarm`() {
        viewModel.startTimedNapSession(25)
        pumpMainLooperUntil {
            runBlocking { db.activityDao().getActiveSessionsOnce() }.any { it.activityType == "SLEEP" } &&
                awarenessPreferences.getNapAlarmState().hasScheduledAlarm
        }

        val sessionId = runBlocking { db.activityDao().getActiveSessionsOnce() }.first { it.activityType == "SLEEP" }.id
        NapAlarmController.triggerNapAlarm(context, sessionId)
        pumpMainLooperUntil { viewModel.napAlarmState.value.isRinging }
        assertTrue(viewModel.napAlarmState.value.isRinging)

        // Snooze 10 mins
        val beforeSnooze = System.currentTimeMillis()
        viewModel.snoozeNapAlarm(snoozeMinutes = 10)
        pumpMainLooperUntil { viewModel.napAlarmState.value.isSnoozed }

        val snoozedState = viewModel.napAlarmState.value
        assertFalse(snoozedState.isRinging)
        assertTrue(snoozedState.isSnoozed)
        assertTrue(snoozedState.alarmTriggerAtMillis >= beforeSnooze + 9 * 60_000L)
        assertNull(runBlocking { db.activityDao().getSessionById(sessionId) }?.endTimeMillis)

        // Ring again, then Stop Alarm to sleep more without stopping nap timer
        NapAlarmController.triggerNapAlarm(context, sessionId)
        pumpMainLooperUntil { viewModel.napAlarmState.value.isRinging }
        assertTrue(viewModel.napAlarmState.value.isRinging)

        viewModel.stopNapAlarmKeepSleeping()
        pumpMainLooperUntil { viewModel.napAlarmState.value.isAlarmStoppedKeepSleeping }

        val stoppedAlarmState = viewModel.napAlarmState.value
        assertFalse(stoppedAlarmState.isRinging)
        assertTrue(stoppedAlarmState.isAlarmStoppedKeepSleeping)
        assertEquals(0L, stoppedAlarmState.alarmTriggerAtMillis)
        // Daytime nap timer MUST still be running
        assertTrue(runBlocking { db.activityDao().getSessionById(sessionId) }?.isRunning == true)

        // User wakes up later -> stops and saves nap
        viewModel.stopSession(sessionId)
        pumpMainLooperUntil {
            runBlocking { db.activityDao().getSessionById(sessionId) }?.isRunning == false
        }
        assertFalse(runBlocking { db.activityDao().getSessionById(sessionId) }?.isRunning ?: true)
    }

    @Test
    fun `Volume Down or Up key during ringing alarm quiets alarm and reschedules for 10 minutes`() {
        viewModel.startTimedNapSession(25)
        pumpMainLooperUntil {
            runBlocking { db.activityDao().getActiveSessionsOnce() }.any { it.activityType == "SLEEP" } &&
                awarenessPreferences.getNapAlarmState().hasScheduledAlarm
        }
        val sessionId = runBlocking { db.activityDao().getActiveSessionsOnce() }.first { it.activityType == "SLEEP" }.id
        NapAlarmController.triggerNapAlarm(context, sessionId)
        pumpMainLooperUntil { awarenessPreferences.getNapAlarmState().isRinging }
        assertTrue(awarenessPreferences.getNapAlarmState().isRinging)

        val activityController = Robolectric.buildActivity(MainActivity::class.java).setup()
        try {
            val activity = activityController.get()
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

            val beforePress = System.currentTimeMillis()
            val consumed = activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN))
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            assertTrue(consumed)

            val stateAfterKey = AwarenessPreferences(context).getNapAlarmState()
            assertFalse(stateAfterKey.isRinging)
            assertTrue(stateAfterKey.isSnoozed)
            assertTrue(stateAfterKey.alarmTriggerAtMillis >= beforePress + 9 * 60_000L)
            // Nap session stays running
            assertTrue(runBlocking { db.activityDao().getSessionById(sessionId) }?.isRunning == true)
        } finally {
            activityController.pause().stop().destroy()
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        }
    }

    @Test
    fun `stale nap running over 2 hours flags missing end time and opens manual end-time picker`() {
        val now = System.currentTimeMillis()
        val twoHoursThirtyMinsAgo = now - (150L * 60_000L)
        val staleNap = ActivitySession(
            id = 77L,
            dateKey = "2026-11-20",
            activityType = "SLEEP",
            subType = "NAP",
            startTimeMillis = twoHoursThirtyMinsAgo,
            endTimeMillis = null,
            durationMinutes = 0L
        )

        composeTestRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    SleepSection(
                        sessions = listOf(staleNap),
                        dailySummary = null,
                        activeSleepSession = staleNap,
                        onStartSleep = {},
                        onWakeUp = {},
                        onUpdateTimes = { _, _ -> },
                        onDeleteSession = {},
                        isNightTime = false,
                        napAlarmState = NapAlarmState(),
                        currentTimeMillis = now
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("stale_nap_missing_end_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("stale_nap_enter_end_time_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // EditSleepSessionDialog opens directly with manual End Time picker card active!
        composeTestRule.onNodeWithTag("edit_sleep_session_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("edit_sleep_end_card").assertIsDisplayed()
    }

    @Test
    fun `SleepSection renders Start Nap and Start 25 mins nap in dark mode cleanly`() {
        composeTestRule.setContent {
            val napState by viewModel.napAlarmState.collectAsState()
            MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                SleepSection(
                    sessions = emptyList(),
                    dailySummary = null,
                    activeSleepSession = null,
                    onStartSleep = {},
                    onWakeUp = {},
                    onUpdateTimes = { _, _ -> },
                    onDeleteSession = {},
                    isNightTime = false,
                    napAlarmState = napState,
                    onStartTimedNap = { viewModel.startTimedNapSession(it) },
                    onUpdateNapDuration = { viewModel.updateNapDurationMinutes(it) }
                )
            }
        }

        composeTestRule.onNodeWithTag("start_nap_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("start_timed_nap_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Start 25 mins nap").assertIsDisplayed()
        composeTestRule.onNodeWithTag("customize_nap_duration_button").assertIsDisplayed()
    }

    @Test
    fun `trySnoozeFromVolumeKey is idempotent across concurrent layers`() {
        viewModel.startTimedNapSession(25)
        pumpMainLooperUntil {
            runBlocking { db.activityDao().getActiveSessionsOnce() }.any { it.activityType == "SLEEP" } &&
                awarenessPreferences.getNapAlarmState().hasScheduledAlarm
        }
        val sessionId = runBlocking { db.activityDao().getActiveSessionsOnce() }.first { it.activityType == "SLEEP" }.id
        NapAlarmController.triggerNapAlarm(context, sessionId)
        pumpMainLooperUntil { awarenessPreferences.getNapAlarmState().isRinging }
        assertTrue(awarenessPreferences.getNapAlarmState().isRinging)

        val firstHandled = NapAlarmController.trySnoozeFromVolumeKey(context, sessionId, snoozeMinutes = 10)
        val secondHandled = NapAlarmController.trySnoozeFromVolumeKey(context, sessionId, snoozeMinutes = 10)

        assertTrue(firstHandled)
        assertFalse(secondHandled)
        val updated = awarenessPreferences.getNapAlarmState()
        assertFalse(updated.isRinging)
        assertTrue(updated.isSnoozed)
        assertTrue(runBlocking { db.activityDao().getSessionById(sessionId) }?.isRunning == true)
    }

    @Test
    fun `NapAlarmService snoozes on VOLUME_CHANGED_ACTION broadcast while backgrounded or locked`() {
        viewModel.startTimedNapSession(25)
        pumpMainLooperUntil {
            runBlocking { db.activityDao().getActiveSessionsOnce() }.any { it.activityType == "SLEEP" } &&
                awarenessPreferences.getNapAlarmState().hasScheduledAlarm
        }
        val sessionId = runBlocking { db.activityDao().getActiveSessionsOnce() }.first { it.activityType == "SLEEP" }.id
        NapAlarmController.triggerNapAlarm(context, sessionId)
        pumpMainLooperUntil { awarenessPreferences.getNapAlarmState().isRinging }

        val serviceIntent = Intent(context, NapAlarmService::class.java).apply {
            action = NapAlarmService.ACTION_START_ALARM
            putExtra(NapAlarmService.EXTRA_SESSION_ID, sessionId)
        }
        val serviceController = Robolectric.buildService(NapAlarmService::class.java, serviceIntent)
            .create()
            .startCommand(0, 1)
        try {
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

            val beforeVol = System.currentTimeMillis()
            val volumeIntent = Intent(NapAlarmService.ACTION_VOLUME_CHANGED).apply {
                putExtra(NapAlarmService.EXTRA_VOLUME_STREAM_TYPE, AudioManager.STREAM_ALARM)
                putExtra(NapAlarmService.EXTRA_PREV_VOLUME_STREAM_VALUE, 5)
                putExtra(NapAlarmService.EXTRA_VOLUME_STREAM_VALUE, 4)
            }
            context.sendBroadcast(volumeIntent)
            pumpMainLooperUntil { awarenessPreferences.getNapAlarmState().isSnoozed }

            val stateAfterBroadcast = awarenessPreferences.getNapAlarmState()
            assertFalse(stateAfterBroadcast.isRinging)
            assertTrue(stateAfterBroadcast.isSnoozed)
            assertTrue(stateAfterBroadcast.alarmTriggerAtMillis >= beforeVol + 9 * 60_000L)
            assertTrue(runBlocking { db.activityDao().getSessionById(sessionId) }?.isRunning == true)
        } finally {
            serviceController.destroy()
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        }
    }

    @Test
    fun `NapAlarmActivity snoozes alarm when Volume Up key is pressed on lock screen`() {
        viewModel.startTimedNapSession(25)
        pumpMainLooperUntil {
            runBlocking { db.activityDao().getActiveSessionsOnce() }.any { it.activityType == "SLEEP" } &&
                awarenessPreferences.getNapAlarmState().hasScheduledAlarm
        }
        val sessionId = runBlocking { db.activityDao().getActiveSessionsOnce() }.first { it.activityType == "SLEEP" }.id
        NapAlarmController.triggerNapAlarm(context, sessionId)
        pumpMainLooperUntil { awarenessPreferences.getNapAlarmState().isRinging }

        val intent = Intent(context, NapAlarmActivity::class.java).apply {
            putExtra(NapAlarmActivity.EXTRA_SESSION_ID, sessionId)
        }
        val alarmActivityController = Robolectric.buildActivity(NapAlarmActivity::class.java, intent).setup()
        try {
            val alarmActivity = alarmActivityController.get()
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

            val beforePress = System.currentTimeMillis()
            val consumed = alarmActivity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP))
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            assertTrue(consumed)
            assertTrue(alarmActivity.isFinishing)

            val stateAfter = awarenessPreferences.getNapAlarmState()
            assertFalse(stateAfter.isRinging)
            assertTrue(stateAfter.isSnoozed)
            assertTrue(stateAfter.alarmTriggerAtMillis >= beforePress + 9 * 60_000L)
            assertTrue(runBlocking { db.activityDao().getSessionById(sessionId) }?.isRunning == true)
        } finally {
            alarmActivityController.pause().stop().destroy()
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        }
    }
}
