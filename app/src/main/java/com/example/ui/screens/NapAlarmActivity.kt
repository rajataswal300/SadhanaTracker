package com.example.ui.screens

import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.example.data.awareness.AwarenessPreferences
import com.example.data.awareness.NapAlarmController
import com.example.data.db.AppDatabase
import com.example.ui.components.TimerHelpers
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.applyEdgeToEdgeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-screen / lock-screen alarm screen launched when a timed nap finishes.
 * Offers Wake Up, Snooze (10 min), Stop Alarm (sleep more), and intercepts physical
 * Volume Up / Volume Down keys to quiet the alarm sound and re-ring in 10 minutes.
 */
class NapAlarmActivity : ComponentActivity() {

    companion object {
        const val EXTRA_SESSION_ID = "extra_nap_session_id"
    }

    private lateinit var prefs: AwarenessPreferences
    private var sessionId: Long = -1L
    private var napStartMillis by mutableLongStateOf(0L)

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        if (!prefs.getNapAlarmState().isRinging) {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }

        prefs = AwarenessPreferences(this)
        sessionId = intent?.getLongExtra(EXTRA_SESSION_ID, -1L)
            ?.takeIf { it > 0L }
            ?: prefs.getNapAlarmState().activeSessionId

        prefs.registerPreferenceChangeListener(prefsListener)

        lifecycleScope.launch {
            val loadedStart = withContext(Dispatchers.IO) {
                val db = AppDatabase.getInstance(this@NapAlarmActivity)
                if (sessionId > 0L) db.activityDao().getSessionById(sessionId)?.startTimeMillis else null
            }
            if (loadedStart != null) {
                napStartMillis = loadedStart
            }
        }

        val savedThemeMode = com.example.data.prefs.LayoutPreferences(this).getAppThemeMode()
        applyEdgeToEdgeTheme(activity = this, darkTheme = true)
        setContent {
            MyApplicationTheme(
                themeMode = savedThemeMode,
                systemBarsDark = true
            ) {
                NapAlarmLockScreenContent(
                    napStartMillis = napStartMillis,
                    onWakeUp = {
                        lifecycleScope.launch {
                            NapAlarmController.wakeUpAndStopNap(this@NapAlarmActivity, sessionId)
                            Toast.makeText(
                                this@NapAlarmActivity,
                                "Good morning! Daytime nap saved.",
                                Toast.LENGTH_SHORT
                            ).show()
                            finish()
                        }
                    },
                    onSnooze10m = {
                        NapAlarmController.snoozeNapAlarm(
                            context = this@NapAlarmActivity,
                            sessionIdOverride = sessionId,
                            snoozeMinutes = AwarenessPreferences.DEFAULT_NAP_SNOOZE_MINUTES
                        )
                        Toast.makeText(
                            this@NapAlarmActivity,
                            "Snoozed for 10 minutes — nap timer running",
                            Toast.LENGTH_SHORT
                        ).show()
                        finish()
                    },
                    onStopAlarmKeepSleeping = {
                        NapAlarmController.stopAlarmKeepSleeping(
                            context = this@NapAlarmActivity,
                            sessionIdOverride = sessionId
                        )
                        Toast.makeText(
                            this@NapAlarmActivity,
                            "Alarm stopped — nap timer still running",
                            Toast.LENGTH_SHORT
                        ).show()
                        finish()
                    }
                )
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                val snoozed = NapAlarmController.trySnoozeFromVolumeKey(
                    context = this,
                    sessionIdOverride = sessionId,
                    snoozeMinutes = AwarenessPreferences.DEFAULT_NAP_SNOOZE_MINUTES
                )
                if (snoozed) {
                    Toast.makeText(
                        this,
                        "Alarm quieted — will ring again in 10 minutes",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                finish()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        prefs.unregisterPreferenceChangeListener(prefsListener)
        super.onDestroy()
    }
}

@Composable
fun NapAlarmLockScreenContent(
    napStartMillis: Long,
    onWakeUp: () -> Unit,
    onSnooze10m: () -> Unit,
    onStopAlarmKeepSleeping: () -> Unit
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("nap_alarm_activity_screen"),
        containerColor = Color(0xFF10173A)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Color(0xFF10173A))
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1A237E)),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Alarm,
                            contentDescription = "Nap Alarm Ringing",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }

                    Text(
                        text = "Nap Timer Complete",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )

                    if (napStartMillis > 0L) {
                        Text(
                            text = "Elapsed: ${TimerHelpers.formatElapsed((nowMs - napStartMillis).coerceAtLeast(0L))}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = onWakeUp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("alarm_activity_wake_up_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF1A237E)
                        )
                    ) {
                        Icon(Icons.Default.WbSunny, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Wake Up (Save Nap)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }

                    FilledTonalButton(
                        onClick = onSnooze10m,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("alarm_activity_snooze_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.Snooze, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Snooze 10 Minutes", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }

                    OutlinedButton(
                        onClick = onStopAlarmKeepSleeping,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("alarm_activity_stop_alarm_button"),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.NotificationsOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Stop Alarm (Sleep More)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.1f)
                    ) {
                        Text(
                            text = "Press Volume Up / Down to quiet alarm sound & re-ring in 10 minutes",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}
