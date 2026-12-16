package com.example.data.awareness

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Foreground service that rings the nap alarm (sound + vibration), wakes the screen,
 * and listens for hardware Volume Up / Volume Down presses via:
 * 1) an active MediaSession + VolumeProvider (works locked, screen-off, and at min/max volume bounds),
 * 2) dynamic android.media.VOLUME_CHANGED_ACTION BroadcastReceiver across alarm/ring/media streams, and
 * 3) a Settings.System ContentObserver fallback.
 */
class NapAlarmService : Service() {

    companion object {
        private const val TAG = "NapAlarmService"
        const val ACTION_START_ALARM = "com.example.sadhana.ACTION_START_NAP_ALARM_SERVICE"
        const val EXTRA_SESSION_ID = "extra_nap_session_id"

        const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        const val EXTRA_VOLUME_STREAM_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE"
        const val EXTRA_PREV_VOLUME_STREAM_VALUE = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE"

        private val MONITORED_STREAMS = setOf(
            AudioManager.STREAM_ALARM,
            AudioManager.STREAM_RING,
            AudioManager.STREAM_MUSIC,
            AudioManager.STREAM_NOTIFICATION
        )
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var screenWakeLock: PowerManager.WakeLock? = null
    private var mediaSession: MediaSession? = null
    private var volumeObserver: ContentObserver? = null
    private var volumeBroadcastReceiver: BroadcastReceiver? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var baselineVolumes: Map<Int, Int> = emptyMap()
    private var activeSessionId: Long = -1L
    private var serviceStartElapsedMs: Long = 0L
    private val handledVolumeQuieten = AtomicBoolean(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        activeSessionId = intent?.getLongExtra(EXTRA_SESSION_ID, -1L)
            ?.takeIf { it > 0L }
            ?: AwarenessPreferences(this).getNapAlarmState().activeSessionId

        handledVolumeQuieten.set(false)
        serviceStartElapsedMs = SystemClock.elapsedRealtime()
        NotificationHelper.createNotificationChannels(this)

        val notification = NotificationHelper.buildNapAlarmForegroundNotification(
            context = this,
            sessionId = activeSessionId
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NotificationHelper.NOTIFICATION_ID_NAP_ALARM,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NotificationHelper.NOTIFICATION_ID_NAP_ALARM, notification)
        }

        acquireWakeLocks()
        startAlarmSoundAndVibration()
        registerMediaSessionForVolumeKeys()
        registerVolumeKeyObservers()

        return START_NOT_STICKY
    }

    private fun acquireWakeLocks() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            if (wakeLock?.isHeld != true) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DailySadhana:NapAlarmWakeLock").apply {
                    setReferenceCounted(false)
                    acquire(5 * 60_000L)
                }
            }
            if (screenWakeLock?.isHeld != true) {
                @Suppress("DEPRECATION")
                screenWakeLock = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                        PowerManager.ACQUIRE_CAUSES_WAKEUP or
                        PowerManager.ON_AFTER_RELEASE,
                    "DailySadhana:NapAlarmScreenWake"
                ).apply {
                    setReferenceCounted(false)
                    acquire(20_000L)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to acquire wake locks", e)
        }
    }

    private fun startAlarmSoundAndVibration() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            audioManager = am
            if (am != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am?.requestAudioFocus(null, AudioManager.STREAM_ALARM, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio focus request failed", e)
        }

        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

            if (uri != null) {
                mediaPlayer?.release()
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(this@NapAlarmService, uri)
                    isLooping = true
                    prepare()
                    start()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error playing alarm ringtone", e)
        }

        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator = vib
            val pattern = longArrayOf(0L, 600L, 450L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vib?.vibrate(pattern, 0)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error starting alarm vibration", e)
        }
    }

    private fun registerMediaSessionForVolumeKeys() {
        try {
            unregisterMediaSession()
            val session = MediaSession(this, "SadhanaNapAlarm")
            val playbackState = PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_STOP)
                .setState(PlaybackState.STATE_PLAYING, 0L, 1.0f)
                .build()
            session.setPlaybackState(playbackState)
            session.setPlaybackToRemote(
                object : VolumeProvider(VOLUME_CONTROL_RELATIVE, 100, 50) {
                    override fun onAdjustVolume(direction: Int) {
                        if (direction != 0) {
                            handleVolumeButtonSnooze("MediaSession.VolumeProvider(dir=$direction)")
                        }
                    }

                    override fun onSetVolumeTo(volume: Int) {
                        handleVolumeButtonSnooze("MediaSession.VolumeProvider(set=$volume)")
                    }
                }
            )
            session.isActive = true
            mediaSession = session
        } catch (e: Exception) {
            Log.w(TAG, "Unable to create MediaSession for hardware volume capture", e)
        }
    }

    private fun unregisterMediaSession() {
        mediaSession?.let { session ->
            try {
                session.isActive = false
                session.release()
            } catch (_: Exception) {
            }
            mediaSession = null
        }
    }

    private fun registerVolumeKeyObservers() {
        try {
            val am = audioManager ?: (getSystemService(Context.AUDIO_SERVICE) as? AudioManager) ?: return
            audioManager = am
            baselineVolumes = MONITORED_STREAMS.associateWith { stream -> am.getStreamVolume(stream) }

            unregisterVolumeObservers()

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    if (intent?.action != ACTION_VOLUME_CHANGED) return
                    val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1)
                    if (streamType !in MONITORED_STREAMS) return

                    val hasValues = intent.hasExtra(EXTRA_VOLUME_STREAM_VALUE) &&
                        intent.hasExtra(EXTRA_PREV_VOLUME_STREAM_VALUE)
                    if (hasValues) {
                        val newVol = intent.getIntExtra(EXTRA_VOLUME_STREAM_VALUE, -1)
                        val prevVol = intent.getIntExtra(EXTRA_PREV_VOLUME_STREAM_VALUE, -1)
                        val atBoundary = newVol == 0 || newVol == am.getStreamMaxVolume(streamType)
                        val pastInitWindow = SystemClock.elapsedRealtime() - serviceStartElapsedMs >= 250L
                        if (newVol != prevVol || (atBoundary && pastInitWindow)) {
                            handleVolumeButtonSnooze("VOLUME_CHANGED_ACTION(stream=$streamType)")
                        }
                    } else if (hasAnyMonitoredVolumeChanged(am)) {
                        handleVolumeButtonSnooze("VOLUME_CHANGED_ACTION_BASELINE")
                    }
                }
            }
            volumeBroadcastReceiver = receiver
            ContextCompat.registerReceiver(
                this,
                receiver,
                IntentFilter(ACTION_VOLUME_CHANGED),
                ContextCompat.RECEIVER_EXPORTED
            )

            val observer = object : ContentObserver(mainHandler) {
                override fun onChange(selfChange: Boolean) {
                    super.onChange(selfChange)
                    if (hasAnyMonitoredVolumeChanged(am)) {
                        handleVolumeButtonSnooze("Settings.ContentObserver")
                    }
                }
            }
            volumeObserver = observer
            contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register volume observers", e)
        }
    }

    private fun hasAnyMonitoredVolumeChanged(am: AudioManager): Boolean {
        return MONITORED_STREAMS.any { stream ->
            val current = am.getStreamVolume(stream)
            val baseline = baselineVolumes[stream]
            baseline != null && current != baseline
        }
    }

    private fun unregisterVolumeObservers() {
        volumeBroadcastReceiver?.let { receiver ->
            try {
                unregisterReceiver(receiver)
            } catch (_: Exception) {
            }
            volumeBroadcastReceiver = null
        }
        volumeObserver?.let { observer ->
            try {
                contentResolver.unregisterContentObserver(observer)
            } catch (_: Exception) {
            }
            volumeObserver = null
        }
    }

    private fun handleVolumeButtonSnooze(source: String) {
        if (!handledVolumeQuieten.compareAndSet(false, true)) return
        Log.d(TAG, "Volume key detected via $source; snoozing nap alarm for 10 min")
        mainHandler.post {
            val snoozed = NapAlarmController.trySnoozeFromVolumeKey(
                context = this@NapAlarmService,
                sessionIdOverride = activeSessionId.takeIf { it > 0L },
                snoozeMinutes = AwarenessPreferences.DEFAULT_NAP_SNOOZE_MINUTES
            )
            if (snoozed) {
                Toast.makeText(
                    this@NapAlarmService,
                    "Nap alarm quieted — will ring again in 10 minutes",
                    Toast.LENGTH_SHORT
                ).show()
            }
            stopSelf()
        }
    }

    override fun onDestroy() {
        unregisterVolumeObservers()
        unregisterMediaSession()

        try {
            val am = audioManager
            val req = audioFocusRequest
            if (am != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && req != null) {
                am.abandonAudioFocusRequest(req)
            } else {
                @Suppress("DEPRECATION")
                am?.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
        }
        audioFocusRequest = null

        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null

        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null

        try {
            if (screenWakeLock?.isHeld == true) {
                screenWakeLock?.release()
            }
        } catch (_: Exception) {
        }
        screenWakeLock = null

        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
        wakeLock = null

        super.onDestroy()
    }
}
