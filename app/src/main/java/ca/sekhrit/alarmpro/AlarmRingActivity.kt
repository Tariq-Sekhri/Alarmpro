package ca.sekhrit.alarmpro

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.KeyEvent
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.sekhrit.alarmpro.data.AlarmRepository
import ca.sekhrit.alarmpro.data.SettingsRepository
import ca.sekhrit.alarmpro.data.TimerRepository
import ca.sekhrit.alarmpro.domain.AlarmActions
import ca.sekhrit.alarmpro.receiver.NotificationHelper
import ca.sekhrit.alarmpro.receiver.TimerScheduler
import ca.sekhrit.alarmpro.receiver.WakeCheckScheduler
import ca.sekhrit.alarmpro.service.AlarmRingingService
import ca.sekhrit.alarmpro.ui.theme.AlarmProTheme
import ca.sekhrit.alarmpro.util.AlarmSoundUtils
import ca.sekhrit.alarmpro.util.AlarmTimeParts
import ca.sekhrit.alarmpro.util.TimeUtils
import android.net.Uri
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

class AlarmRingActivity : ComponentActivity() {
    private var mediaPlayer: MediaPlayer? = null
    private var shortcutAction: ((String) -> Unit)? = null
    private var volumeAction = "none"
    private var shakeAction = "none"
    private var sensorManager: SensorManager? = null
    private var lastShake = 0L
    private var currentAlarmId: String = ""
    private var ringingReceiverRegistered = false
    private val shakeListener = object : SensorEventListener {
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        override fun onSensorChanged(event: SensorEvent) {
            val v = event.values
            val magnitude = kotlin.math.sqrt(v[0]*v[0] + v[1]*v[1] + v[2]*v[2])
            val now = android.os.SystemClock.elapsedRealtime()
            if (magnitude > 25f && now - lastShake > 2000) { lastShake = now; shortcutAction?.invoke(shakeAction) }
        }
    }
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) && volumeAction != "none") {
            if (event?.repeatCount == 0) shortcutAction?.invoke(volumeAction)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
    private val ringingStoppedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_RINGING_STOPPED) return
            val stoppedAlarmId = intent.getStringExtra(EXTRA_ALARM_ID)
            if (stoppedAlarmId == null || stoppedAlarmId == currentAlarmId) {
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Ringing is an interruption, not a screen the user can accidentally
        // back out of while the alarm continues underneath. Home can still
        // background the app as required by Android, but Back keeps this
        // full-screen alert in place until Snooze or Dismiss is chosen.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
        )

        val ringType = intent.getStringExtra(EXTRA_RING_TYPE) ?: TYPE_ALARM
        val alarmId = intent.getStringExtra(EXTRA_ALARM_ID).orEmpty()
        currentAlarmId = alarmId
        val silent = intent.getBooleanExtra(EXTRA_SILENT, false)
        val timerId = intent.getStringExtra(EXTRA_TIMER_ID).orEmpty()
        val assistantTimerPresetId = intent.getStringExtra(EXTRA_ASSISTANT_TIMER_PRESET_ID)
        val hour = intent.getIntExtra(EXTRA_HOUR, 7)
        val minute = intent.getIntExtra(EXTRA_MINUTE, 0)
        val label = intent.getStringExtra(EXTRA_LABEL).orEmpty()
        val snoozeAllowed = intent.getBooleanExtra(EXTRA_SNOOZE_ALLOWED, true)
        val settings = SettingsRepository(this).load()

        if (ringType == TYPE_WAKE_CHECK) {
            setContent {
                AlarmProTheme {
                    WakeCheckScreen(
                        onConfirm = {
                            WakeCheckScheduler(this@AlarmRingActivity).cancel(alarmId)
                            AlarmActions.dismiss(this@AlarmRingActivity, alarmId, startWakeCheck = false)
                            finish()
                        }
                    )
                }
            }
            return
        }

        ContextCompat.registerReceiver(
            this,
            ringingStoppedReceiver,
            IntentFilter(ACTION_RINGING_STOPPED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        ringingReceiverRegistered = true

        // Alarm/timer effects live in AlarmRingingService so they remain reliable
        // when Android displays only a heads-up notification. Preview audio is
        // intentionally activity-owned.
        if (ringType == TYPE_PREVIEW && !silent) {
            val previewUri =
                intent.getStringExtra(EXTRA_SOUND_URI)?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                    ?: AlarmSoundUtils.resolvePlaybackUri(this, null, settings)
            startAlarmSound(previewUri)
        }

        val headline = when (ringType) {
            TYPE_PREVIEW -> "Preview"
            TYPE_TIMER -> if (label.isBlank()) "Timer" else label
            else -> "Alarm"
        }
        val scheduledTime = LocalTime.of(hour, minute)
        val scheduledTimeParts = if (ringType == TYPE_ALARM || ringType == TYPE_PREVIEW) {
            TimeUtils.formatAlarmTimeParts(scheduledTime, settings.use24HourFormat)
        } else {
            null
        }
        val useLiveClock = ringType == TYPE_ALARM
        val dayLine = LocalDate.now()
            .format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault()))
            .uppercase(Locale.getDefault())

        val controls = getSharedPreferences("alarmpro_prefs", Context.MODE_PRIVATE)
        if (ringType == TYPE_ALARM || ringType == TYPE_PREVIEW) {
            volumeAction = controls.getString("ring_volume_action", "none") ?: "none"
            shakeAction = controls.getString("ring_shake_action", "none") ?: "none"
        }
        var snoozeCallback: () -> Unit = {}
        var dismissCallback: () -> Unit = {}
        shortcutAction = { action ->
            when (action) {
                "snooze" -> if (snoozeAllowed) snoozeCallback()
                "dismiss" -> dismissCallback()
            }
        }
        setContent {
            AlarmProTheme {
                DefaultAlarmRingScreen(
                    headline = headline,
                    useLiveClock = useLiveClock,
                    use24Hour = settings.use24HourFormat,
                    scheduledTime = scheduledTime,
                    scheduledTimeParts = scheduledTimeParts,
                    dayLine = dayLine,
                    showSnooze = (ringType == TYPE_ALARM || ringType == TYPE_PREVIEW) && snoozeAllowed,
                    holdSnooze = controls.getBoolean("ring_hold_snooze", false) && (ringType == TYPE_ALARM || ringType == TYPE_PREVIEW),
                    holdDismiss = controls.getBoolean("ring_hold_dismiss", false) && (ringType == TYPE_ALARM || ringType == TYPE_PREVIEW),
                    onSnooze = { snoozeCallback() },
                    onDismiss = { dismissCallback() }
                )
            }
        }
        snoozeCallback = {
                        stopEffects()
                        if (ringType == TYPE_ALARM) {
                            AlarmActions.snooze(this@AlarmRingActivity, alarmId)
                        }
                        AlarmRingingService.stop(this@AlarmRingActivity)
                        finish()
                    }
        dismissCallback = {
                        stopEffects()
                        when (ringType) {
                            TYPE_ALARM -> {
                                AlarmActions.dismiss(this@AlarmRingActivity, alarmId)
                                AlarmRingingService.stopAlarm(this@AlarmRingActivity, alarmId)
                            }
                            TYPE_PREVIEW -> Unit
                            else -> {
                                if (timerId.isNotBlank()) {
                                    TimerRepository(this@AlarmRingActivity).removeTimer(timerId)
                                    TimerScheduler(this@AlarmRingActivity).cancel(timerId)
                                    NotificationHelper.cancelTimerNotification(this@AlarmRingActivity, timerId)
                                }
                                if (
                                    assistantTimerPresetId != null &&
                                    SettingsRepository(this@AlarmRingActivity).load().deleteAssistantTimersOnDismiss
                                ) {
                                    ca.sekhrit.alarmpro.data.TimerPresetRepository(this@AlarmRingActivity)
                                        .removePreset(assistantTimerPresetId)
                                }
                                AlarmRingingService.stop(this@AlarmRingActivity)
                            }
                        }
                        finish()
                    }
    }

    override fun onStart() {
        super.onStart()
        if (shakeAction != "none") {
            sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
            sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                sensorManager?.registerListener(shakeListener, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    override fun onStop() {
        sensorManager?.unregisterListener(shakeListener)
        super.onStop()
    }

    private fun startAlarmSound(uri: Uri) {
        mediaPlayer = MediaPlayer().apply {
            setDataSource(this@AlarmRingActivity, uri)
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            isLooping = true
            prepare()
            start()
        }
    }

    private fun stopEffects() {
        mediaPlayer?.stop()
        mediaPlayer?.release()
        mediaPlayer = null
    }

    override fun onDestroy() {
        sensorManager?.unregisterListener(shakeListener)
        if (ringingReceiverRegistered) {
            unregisterReceiver(ringingStoppedReceiver)
            ringingReceiverRegistered = false
        }
        stopEffects()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_RING_TYPE = "RING_TYPE"
        const val EXTRA_ALARM_ID = "ALARM_ID"
        const val EXTRA_HOUR = "HOUR"
        const val EXTRA_MINUTE = "MINUTE"
        const val EXTRA_LABEL = "LABEL"
        const val EXTRA_VIBRATE = "VIBRATE"
        const val EXTRA_SILENT = "SILENT"
        const val EXTRA_READ_LABEL_ALOUD = "READ_LABEL_ALOUD"
        const val EXTRA_SNOOZE_ALLOWED = "SNOOZE_ALLOWED"
        const val EXTRA_SNOOZE_MINUTES = "SNOOZE_MINUTES"
        const val EXTRA_SOUND_URI = "SOUND_URI"
        const val EXTRA_TIMER_ID = "TIMER_ID"
        const val EXTRA_TIMER_TOTAL_SECONDS = "TIMER_TOTAL_SECONDS"
        const val EXTRA_ASSISTANT_TIMER_PRESET_ID = "ASSISTANT_TIMER_PRESET_ID"
        const val TYPE_ALARM = "alarm"
        const val TYPE_TIMER = "timer"
        const val TYPE_PREVIEW = "preview"
        const val TYPE_WAKE_CHECK = "wake_check"
        private const val ACTION_RINGING_STOPPED =
            "ca.sekhrit.alarmpro.action.RINGING_STOPPED"

        fun notifyRingingStopped(context: Context, alarmId: String? = null) {
            context.sendBroadcast(
                Intent(ACTION_RINGING_STOPPED).setPackage(context.packageName).apply {
                    alarmId?.let { putExtra(EXTRA_ALARM_ID, it) }
                }
            )
        }
    }
}

@Composable
private fun WakeCheckScreen(onConfirm: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RingBackground)
            .statusBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        RingActionButton(
            text = "I'M AWAKE",
            onClick = onConfirm,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp)
                .height(104.dp)
        )
    }
}

private val RingBackground = Color.Black
private val RingMuted = Color(0xFF8A8A8A)
private val RingButtonSurface = Color(0xFF1B2230)

@Composable
private fun DefaultAlarmRingScreen(
    headline: String,
    useLiveClock: Boolean,
    use24Hour: Boolean,
    scheduledTime: LocalTime,
    scheduledTimeParts: AlarmTimeParts?,
    dayLine: String,
    showSnooze: Boolean,
    holdSnooze: Boolean,
    holdDismiss: Boolean,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit
) {
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(useLiveClock) {
        if (!useLiveClock) return@LaunchedEffect
        while (true) {
            now = LocalTime.now()
            delay(1000)
        }
    }

    val displayTimeParts = if (useLiveClock) {
        TimeUtils.formatAlarmTimeParts(now, use24Hour)
    } else {
        scheduledTimeParts
    }
    val showScheduledTime = useLiveClock &&
        (now.hour != scheduledTime.hour || now.minute != scheduledTime.minute)
    val scheduledTimeText = if (showScheduledTime) {
        TimeUtils.formatTime(scheduledTime, use24Hour)
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RingBackground)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = 72.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = headline,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Normal,
                fontSize = 16.sp,
                color = RingMuted,
                textAlign = TextAlign.Center
            )

            if (displayTimeParts != null) {
                Spacer(modifier = Modifier.height(28.dp))
                Text(
                    text = displayTimeParts.time,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Thin,
                    fontSize = 96.sp,
                    letterSpacing = (-3).sp,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                displayTimeParts.period?.let { period ->
                    Text(
                        text = period,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Normal,
                        fontSize = 20.sp,
                        color = RingMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            scheduledTimeText?.let { scheduledText ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = scheduledText,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Normal,
                    fontSize = 14.sp,
                    color = RingMuted.copy(alpha = 0.65f),
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(if (displayTimeParts?.period != null) 10.dp else 14.dp))
            Text(
                text = dayLine,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                letterSpacing = 4.sp,
                color = RingMuted,
                textAlign = TextAlign.Center
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(if (showSnooze) 0.52f else 0.24f)
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
                .navigationBarsPadding()
        ) {
            if (showSnooze) {
                RingActionButton(
                    text = if (holdSnooze) "HOLD TO SNOOZE" else "SNOOZE",
                    hold = holdSnooze,
                    onClick = onSnooze,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.height(12.dp))
                RingActionButton(
                    text = if (holdDismiss) "HOLD TO DISMISS" else "DISMISS",
                    hold = holdDismiss,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
            } else {
                RingActionButton(
                    text = if (holdDismiss) "HOLD TO DISMISS" else "DISMISS",
                    hold = holdDismiss,
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun RingActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hold: Boolean = false
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(RingButtonSurface)
            .then(if (!hold) Modifier.clickable(onClick = onClick) else Modifier.pointerInput(onClick) {
                detectTapGestures(onPress = {
                    coroutineScope {
                        val job = launch { delay(3000); onClick() }
                        try { awaitRelease() } finally { job.cancel() }
                    }
                })
            }),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = if (hold) 24.sp else 40.sp,
            letterSpacing = 0.5.sp,
            color = Color.White
        )
    }
}
