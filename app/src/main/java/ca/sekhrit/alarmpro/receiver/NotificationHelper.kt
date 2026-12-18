package ca.sekhrit.alarmpro.receiver

import android.Manifest
import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import ca.sekhrit.alarmpro.AlarmRingActivity
import ca.sekhrit.alarmpro.MainActivity
import ca.sekhrit.alarmpro.R
import ca.sekhrit.alarmpro.data.SettingsRepository
import ca.sekhrit.alarmpro.data.TimerState
import ca.sekhrit.alarmpro.util.TimeUtils
import java.time.Instant
import java.time.ZoneId

object NotificationHelper {
    // Ringing is handled by AlarmRingActivity so the selected sound is the only sound.
    // Version the channel to replace older installs whose channel still had a default sound.
    // v3 restores high-importance delivery for existing installs whose older
    // channel state can no longer be raised programmatically.
    private const val ALARM_CHANNEL = "alarm_channel_v3"
    private const val SILENT_ALARM_CHANNEL = "silent_alarm_channel_v1"
    private const val WAKE_CHECK_CHANNEL = "wake_check_channel_v1"
    private const val UPCOMING_CHANNEL = "upcoming_alarm_channel"
    // v4 also restores full-screen eligibility on upgraded physical devices.
    private const val TIMER_CHANNEL = "timer_channel_v4"
    private const val ACTIVE_TIMER_CHANNEL = "active_timer_channel_v1"
    private const val STOPWATCH_ALERT_CHANNEL = "stopwatch_alert_channel_v1"
    private const val STOPWATCH_MARK_NOTIFICATION_ID = 9002
    private const val STOPWATCH_NOTIFICATION_ID = 9003

    private data class NotificationControl(
        val label: String,
        val pendingIntent: PendingIntent,
        val icon: Int
    )

    fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun buildAlarmNotification(
        context: Context,
        alarmId: String,
        hour: Int,
        minute: Int,
        label: String,
        snoozeAllowed: Boolean,
        snoozeMinutes: Int,
        silent: Boolean = false
    ): Notification {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (silent) {
            ensureSilentAlarmChannel(notificationManager)
        } else {
            ensureAlarmChannel(notificationManager)
        }

        val ringIntent = Intent(context, AlarmRingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlarmRingActivity.EXTRA_RING_TYPE, AlarmRingActivity.TYPE_ALARM)
            putExtra(AlarmRingActivity.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmRingActivity.EXTRA_HOUR, hour)
            putExtra(AlarmRingActivity.EXTRA_MINUTE, minute)
            putExtra(AlarmRingActivity.EXTRA_LABEL, label)
            putExtra(AlarmRingActivity.EXTRA_SNOOZE_ALLOWED, snoozeAllowed)
            putExtra(AlarmRingActivity.EXTRA_SNOOZE_MINUTES, snoozeMinutes)
            putExtra(AlarmRingActivity.EXTRA_SILENT, silent)
        }
        val ringPendingIntent = ringingActivityPendingIntent(
            context = context,
            requestCode = alarmId.hashCode(),
            intent = ringIntent
        )

        val dismissIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_DISMISS_ALARM
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            alarmId.hashCode() + 1,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_SNOOZE_ALARM
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            alarmId.hashCode() + 2,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val settings = SettingsRepository(context).load()
        val timeText = TimeUtils.formatTime(
            java.time.LocalTime.of(hour, minute),
            settings.use24HourFormat
        ).replace(" ", "").lowercase()
        val defaultTitle = if (silent) "Silent alarm" else "Alarm"
        val title = "${if (label.isBlank()) defaultTitle else label} - $timeText"
        val channelId = if (silent) SILENT_ALARM_CHANNEL else ALARM_CHANNEL
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText("Tap to open")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setGroup(isolatedNotificationGroup("alarm", alarmId.hashCode()))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            // A ringing alarm must be posted immediately: Android can defer a
            // normal foreground-service notification, which also delays its
            // full-screen intent behind whatever app is currently visible.
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setFullScreenIntent(ringPendingIntent, true)
            .setContentIntent(ringPendingIntent)
            .addAction(0, "Dismiss", dismissPendingIntent)

        if (snoozeAllowed) {
            builder.addAction(0, "Snooze ${snoozeMinutes}m", snoozePendingIntent)
        }

        return builder.build()
    }

    /**
     * Posts the full-screen alarm notification while the exact-alarm broadcast
     * is still active. Waiting for the foreground service to start first gives
     * some physical devices an opportunity to suppress the interruption.
     */
    fun showRingingAlarmNotification(
        context: Context,
        alarmId: String,
        hour: Int,
        minute: Int,
        label: String,
        snoozeAllowed: Boolean,
        snoozeMinutes: Int,
        silent: Boolean = false
    ) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notifySafely(
            context,
            notificationManager,
            alarmNotificationId(alarmId),
            buildAlarmNotification(context, alarmId, hour, minute, label, snoozeAllowed, snoozeMinutes, silent = silent)
        )
    }

    /**
     * Wake checks deliberately use a silent, high-priority full-screen
     * notification. This gives the check the same locked-screen and
     * background-app delivery path as an alarm without making any sound or
     * vibrating.
     */
    fun showWakeCheckNotification(context: Context, alarmId: String) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureWakeCheckChannel(notificationManager)

        val ringIntent = Intent(context, AlarmRingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlarmRingActivity.EXTRA_RING_TYPE, AlarmRingActivity.TYPE_WAKE_CHECK)
            putExtra(AlarmRingActivity.EXTRA_ALARM_ID, alarmId)
        }
        val pendingIntent = ringingActivityPendingIntent(
            context = context,
            requestCode = wakeCheckNotificationId(alarmId),
            intent = ringIntent
        )
        val notification = NotificationCompat.Builder(context, WAKE_CHECK_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Check I'm awake")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(pendingIntent, true)
            .setContentIntent(pendingIntent)
            .build()

        notifySafely(context, notificationManager, wakeCheckNotificationId(alarmId), notification)
    }

    fun showUpcomingAlarmNotification(
        context: Context,
        alarmId: String,
        label: String,
        timeText: String,
        remainingMillis: Long,
        isRepeating: Boolean
    ) {
        if (!canPostNotifications(context)) return

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureUpcomingChannel(notificationManager)

        val title = "Alarm - $timeText - ${formatUpcomingRemaining(remainingMillis)}"
        val content = label.takeIf { it.isNotBlank() }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlarmRingActivity.EXTRA_ALARM_ID, alarmId)
            putExtra(MainActivity.EXTRA_TARGET_TAB, "alarm")
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            upcomingNotificationId(alarmId),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val actionIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = if (isRepeating) AlarmReceiver.ACTION_SKIP_ALARM else AlarmReceiver.ACTION_CANCEL_ALARM
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
        }
        val actionPendingIntent = PendingIntent.getBroadcast(
            context,
            upcomingNotificationId(alarmId) + 1,
            actionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val silent = SettingsRepository(context).load().silentNotifications
        val actionLabel = if (isRepeating) "Skip" else "Cancel alarm"
        val controls = notificationControls(
            context,
            title,
            content,
            listOf(NotificationControl(
                actionLabel,
                actionPendingIntent,
                if (isRepeating) R.drawable.ic_notification_skip else R.drawable.ic_notification_close
            ))
        )
        val notification = NotificationCompat.Builder(context, UPCOMING_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(content)
            .setCustomContentView(controls.compact)
            .setCustomBigContentView(controls.expanded)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setGroup(isolatedNotificationGroup("upcoming", upcomingNotificationId(alarmId)))
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .setSilent(silent)
            .build()

        notifySafely(context, notificationManager, upcomingNotificationId(alarmId), notification)
    }

    fun cancelUpcomingNotification(context: Context, alarmId: String) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(upcomingNotificationId(alarmId))
    }

    private fun upcomingNotificationId(alarmId: String): Int {
        return alarmId.hashCode() + 50_000
    }

    private fun formatUpcomingRemaining(remainingMillis: Long): String {
        val remainingMinutes = remainingMillis.coerceAtLeast(0) / 60_000L
        val hours = remainingMinutes / 60
        val minutes = remainingMinutes % 60
        return when {
            remainingMinutes < 1 -> "less than 1 min"
            hours == 0L -> "$minutes min"
            minutes == 0L -> "${hours}h"
            else -> "${hours}h $minutes min"
        }
    }

    fun buildTimerNotification(
        context: Context,
        timerId: String,
        label: String,
        totalSeconds: Int,
        assistantPresetId: String? = null
    ): Notification {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureTimerChannel(notificationManager)
        val notificationId = TimerScheduler.notificationIdFor(timerId)

        val openIntent = Intent(context, AlarmRingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlarmRingActivity.EXTRA_RING_TYPE, AlarmRingActivity.TYPE_TIMER)
            putExtra(AlarmRingActivity.EXTRA_TIMER_ID, timerId)
            putExtra(AlarmRingActivity.EXTRA_LABEL, label)
            putExtra(AlarmRingActivity.EXTRA_TIMER_TOTAL_SECONDS, totalSeconds)
            assistantPresetId?.let {
                putExtra(AlarmRingActivity.EXTRA_ASSISTANT_TIMER_PRESET_ID, it)
            }
        }
        val openPendingIntent = ringingActivityPendingIntent(
            context = context,
            requestCode = notificationId,
            intent = openIntent
        )

        val dismissIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_DISMISS_TIMER
            putExtra(TimerScheduler.EXTRA_TIMER_ID, timerId)
            assistantPresetId?.let {
                putExtra(AlarmRingActivity.EXTRA_ASSISTANT_TIMER_PRESET_ID, it)
            }
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 1,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (label.isBlank()) "Timer finished" else label
        return NotificationCompat.Builder(context, TIMER_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText("Timer complete")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setGroup(isolatedNotificationGroup("timer", notificationId))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            // Timers share the alarm takeover contract, including immediate
            // delivery of the notification that owns the full-screen intent.
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setFullScreenIntent(openPendingIntent, true)
            .setContentIntent(openPendingIntent)
            .addAction(0, "Dismiss", dismissPendingIntent)
            .build()
    }

    fun showRingingTimerNotification(
        context: Context,
        timerId: String,
        label: String,
        totalSeconds: Int
    ) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notifySafely(
            context,
            notificationManager,
            TimerScheduler.notificationIdFor(timerId),
            buildTimerNotification(context, timerId, label, totalSeconds)
        )
    }

    fun showActiveTimerNotification(context: Context, timer: TimerState) {
        if (!timer.isActive() || !canPostNotifications(context)) return
        showTimerNotification(context, timer, isPaused = false)
    }

    fun showPausedTimerNotification(context: Context, timer: TimerState) {
        if (timer.remainingSeconds <= 0 || !canPostNotifications(context)) return
        showTimerNotification(context, timer, isPaused = true)
    }

    private fun showTimerNotification(context: Context, timer: TimerState, isPaused: Boolean) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureActiveTimerChannel(notificationManager)
        val notificationId = TimerScheduler.notificationIdFor(timer.id)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_TARGET_TAB, "timer")
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val remaining = TimeUtils.formatDuration(timer.liveRemainingSeconds().toLong())
        val total = TimeUtils.formatDuration(timer.totalSeconds.toLong())
        val settings = SettingsRepository(context).load()
        val timerSubtext = if (isPaused) {
            "Paused"
        } else {
            val ringTime = TimeUtils.formatTime(
                Instant.ofEpochMilli(timer.endTimeMillis).atZone(ZoneId.systemDefault()).toLocalTime(),
                settings.use24HourFormat
            )
            "Rings at $ringTime"
        }
        val timerActionIntent = Intent(context, TimerActionReceiver::class.java).apply {
            action = if (isPaused) TimerActionReceiver.ACTION_RESUME else TimerActionReceiver.ACTION_PAUSE
            putExtra(TimerScheduler.EXTRA_TIMER_ID, timer.id)
        }
        val timerActionPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 1,
            timerActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val closeIntent = Intent(context, TimerActionReceiver::class.java).apply {
            action = TimerActionReceiver.ACTION_CLOSE
            putExtra(TimerScheduler.EXTRA_TIMER_ID, timer.id)
        }
        val closePendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 2,
            closeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = "$remaining/$total"
        val controls = notificationControls(
            context,
            remaining,
            timerSubtext,
            listOf(
                NotificationControl(if (isPaused) "Resume" else "Pause", timerActionPendingIntent,
                    if (isPaused) R.drawable.ic_notification_play else R.drawable.ic_notification_pause),
                NotificationControl("Close", closePendingIntent, R.drawable.ic_notification_close)
            ),
            chronometerBaseElapsedRealtime = if (isPaused) null else {
                SystemClock.elapsedRealtime() + (timer.endTimeMillis - System.currentTimeMillis())
            },
            chronometerCountsDown = !isPaused,
            titleSuffix = "/$total"
        )
        val builder = NotificationCompat.Builder(context, ACTIVE_TIMER_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(timerSubtext)
            .setCustomContentView(controls.compact)
            .setCustomBigContentView(controls.expanded)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setGroup(isolatedNotificationGroup("timer", notificationId))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPendingIntent)
            .setSilent(settings.silentNotifications)

        if (!isPaused && LiveUpdateCompatibility.shouldRequestPromotion(Build.VERSION.SDK_INT)) {
            // Android 16 may surface this as a status-bar chip (for example, OxygenOS Live Alerts).
            // The system and user settings decide whether the request is promoted.
            builder
                .setOngoing(true)
                .setRequestPromotedOngoing(true)
        } else {
            // Paused timers and Android 15-and-lower timers stay dismissible.
            builder.setOngoing(false)
        }

        val notification = builder.build()

        notifySafely(context, notificationManager, notificationId, notification)
    }

    fun showStopwatchMarkNotification(context: Context, targetLabel: String) {
        if (!canPostNotifications(context)) return

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Timer notifications are silent because their ringing service plays audio.
        // Stopwatch marks have no ringing service, so need their own audible channel.
        notificationManager.createNotificationChannel(NotificationChannel(
            STOPWATCH_ALERT_CHANNEL, "Stopwatch alerts", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when a stopwatch reaches a selected time"
            enableVibration(true)
            setSound(android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM),
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            setBypassDnd(notificationManager.isNotificationPolicyAccessGranted())
        })

        val silent = SettingsRepository(context).load().silentNotifications
        val notification = NotificationCompat.Builder(context, STOPWATCH_ALERT_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Stopwatch alert")
            .setContentText("Reached $targetLabel")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setGroup(isolatedNotificationGroup("stopwatch-mark", STOPWATCH_MARK_NOTIFICATION_ID))
            .setAutoCancel(true)
            .setSilent(silent)
            .build()

        notifySafely(context, notificationManager, STOPWATCH_MARK_NOTIFICATION_ID, notification)
    }

    fun showActiveStopwatchNotification(context: Context, stopwatchId: String, elapsedMs: Long) {
        showStopwatchNotification(context, stopwatchId, elapsedMs, isRunning = true)
    }

    fun showPausedStopwatchNotification(context: Context, stopwatchId: String, elapsedMs: Long) {
        showStopwatchNotification(context, stopwatchId, elapsedMs, isRunning = false)
    }

    private fun showStopwatchNotification(
        context: Context,
        stopwatchId: String,
        elapsedMs: Long,
        isRunning: Boolean
    ) {
        if (!canPostNotifications(context)) return

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureActiveTimerChannel(notificationManager)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_TARGET_TAB, "stopwatch")
        }
        val notificationId = stopwatchNotificationId(stopwatchId)
        val openPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val lapIntent = Intent(context, StopwatchActionReceiver::class.java).apply {
            action = StopwatchActionReceiver.ACTION_ADD_LAP
            putExtra(StopwatchActionReceiver.EXTRA_STOPWATCH_ID, stopwatchId)
        }
        val lapPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 1,
            lapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val pauseResumeIntent = Intent(context, StopwatchActionReceiver::class.java).apply {
            action = StopwatchActionReceiver.ACTION_TOGGLE
            putExtra(StopwatchActionReceiver.EXTRA_STOPWATCH_ID, stopwatchId)
        }
        val pauseResumePendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 3,
            pauseResumeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(context, StopwatchActionReceiver::class.java).apply {
            action = StopwatchActionReceiver.ACTION_STOP
            putExtra(StopwatchActionReceiver.EXTRA_STOPWATCH_ID, stopwatchId)
        }
        val stopPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val silent = SettingsRepository(context).load().silentNotifications
        val stopwatchText = TimeUtils.formatDuration(elapsedMs / 1000)
        // RemoteViews chronometers use elapsed realtime, while NotificationCompat's
        // system template expects a wall-clock `when` value.
        val chronometerBaseElapsedRealtime = SystemClock.elapsedRealtime() - elapsedMs
        val chronometerBaseWallClock = System.currentTimeMillis() - elapsedMs
        val controls = notificationControls(
            context,
            stopwatchText,
            null,
            listOf(
                NotificationControl(if (isRunning) "Pause" else "Resume", pauseResumePendingIntent,
                    if (isRunning) R.drawable.ic_notification_pause else R.drawable.ic_notification_play),
                NotificationControl("Lap", lapPendingIntent, R.drawable.ic_notification_lap),
                NotificationControl("Stop", stopPendingIntent, R.drawable.ic_notification_stop)
            ),
            chronometerBaseElapsedRealtime = if (isRunning) chronometerBaseElapsedRealtime else null
        )
        val notification = NotificationCompat.Builder(context, ACTIVE_TIMER_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(stopwatchText)
            .setContentText(null)
            .setCustomContentView(controls.compact)
            .setCustomBigContentView(controls.expanded)
            .setShowWhen(false)
            .setUsesChronometer(isRunning)
            .setWhen(chronometerBaseWallClock)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setGroup(isolatedNotificationGroup("stopwatch", notificationId))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(false)
            .setContentIntent(openPendingIntent)
            .setSilent(silent)
            .build()

        notifySafely(context, notificationManager, notificationId, notification)
    }

    fun cancelActiveStopwatchNotification(context: Context, stopwatchId: String) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(stopwatchNotificationId(stopwatchId))
    }

    private fun stopwatchNotificationId(stopwatchId: String): Int =
        STOPWATCH_NOTIFICATION_ID + (stopwatchId.hashCode() and 0xFFFF)

    fun cancelStopwatchMarkNotification(context: Context) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(STOPWATCH_MARK_NOTIFICATION_ID)
    }

    fun cancelAlarmNotification(context: Context, alarmId: String) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(alarmId.hashCode())
    }

    fun cancelWakeCheckNotification(context: Context, alarmId: String) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(wakeCheckNotificationId(alarmId))
    }

    fun alarmNotificationId(alarmId: String): Int = alarmId.hashCode()

    private fun wakeCheckNotificationId(alarmId: String): Int = alarmId.hashCode() + 40_000

    fun cancelTimerNotification(context: Context, timerId: String) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(TimerScheduler.notificationIdFor(timerId))
    }

    internal fun launchRingingActivity(
        context: Context,
        requestCode: Int,
        intent: Intent
    ) {
        val pendingIntent = ringingActivityPendingIntent(context, requestCode, intent)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                pendingIntent.send(
                    context,
                    0,
                    null,
                    null,
                    null,
                    null,
                    backgroundActivityOptions(forCreator = false)
                )
            } else {
                pendingIntent.send()
            }
        } catch (_: PendingIntent.CanceledException) {
            // The activity intent is freshly created above, but retain a direct
            // launch as a best-effort fallback for a canceled pending intent.
            context.startActivity(intent)
        }
    }

    private fun ringingActivityPendingIntent(
        context: Context,
        requestCode: Int,
        intent: Intent
    ): PendingIntent {
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            backgroundActivityOptions(forCreator = true)
        )
    }

    private fun backgroundActivityOptions(forCreator: Boolean): android.os.Bundle? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null

        val launchMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
        } else {
            @Suppress("DEPRECATION")
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
        }
        return ActivityOptions.makeBasic().apply {
            if (forCreator) {
                pendingIntentCreatorBackgroundActivityStartMode = launchMode
            } else {
                pendingIntentBackgroundActivityStartMode = launchMode
            }
        }.toBundle()
    }

    private data class NotificationLayouts(val compact: RemoteViews, val expanded: RemoteViews)

    private fun notificationControls(
        context: Context,
        title: String,
        subtitle: String?,
        controls: List<NotificationControl>,
        chronometerBaseElapsedRealtime: Long? = null,
        chronometerCountsDown: Boolean = false,
        titleSuffix: String? = null
    ): NotificationLayouts {
        fun create(compact: Boolean): RemoteViews {
            val views = RemoteViews(context.packageName, if (compact) {
                R.layout.notification_controls_compact
            } else {
                R.layout.notification_controls
            })
            val colors = notificationTextColors(context)
            views.setTextColor(R.id.notification_title, colors.title)
            views.setTextColor(R.id.notification_title_suffix, colors.title)
            if (!compact) views.setTextColor(R.id.notification_subtitle, colors.subtitle)
            if (chronometerBaseElapsedRealtime == null) {
                views.setTextViewText(R.id.notification_title, title)
            } else {
                views.setChronometer(
                    R.id.notification_title,
                    chronometerBaseElapsedRealtime,
                    null,
                    true
                )
                views.setChronometerCountDown(
                    R.id.notification_title,
                    chronometerCountsDown
                )
            }
            views.setViewVisibility(
                R.id.notification_title_suffix,
                if (compact || titleSuffix == null) View.GONE else View.VISIBLE
            )
            if (titleSuffix != null) {
                views.setTextViewText(R.id.notification_title_suffix, titleSuffix)
            }
            if (!compact) views.setViewVisibility(
                R.id.notification_subtitle,
                if (subtitle.isNullOrBlank()) View.GONE else View.VISIBLE
            )
            if (!compact && !subtitle.isNullOrBlank()) {
                views.setTextViewText(R.id.notification_subtitle, subtitle)
            }

            val actionViewIds = intArrayOf(
                R.id.notification_action_one,
                R.id.notification_action_two,
                R.id.notification_action_three
            )
            actionViewIds.forEachIndexed { index, viewId ->
                val control = controls.getOrNull(index)
                if (control == null) {
                    views.setViewVisibility(viewId, View.GONE)
                } else {
                    views.setViewVisibility(viewId, View.VISIBLE)
                    if (compact) {
                        views.setImageViewResource(viewId, control.icon)
                        views.setInt(viewId, "setColorFilter", colors.action)
                    } else {
                        views.setTextViewText(viewId, control.label)
                        views.setTextColor(viewId, colors.action)
                    }
                    views.setContentDescription(viewId, control.label)
                    views.setOnClickPendingIntent(viewId, control.pendingIntent)
                }
            }
            return views
        }
        return NotificationLayouts(create(compact = true), create(compact = false))
    }

    private data class NotificationTextColors(
        val title: Int,
        val subtitle: Int,
        val action: Int
    )

    private fun notificationTextColors(context: Context): NotificationTextColors {
        val isDark = context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        return if (isDark) {
            NotificationTextColors(
                title = Color.WHITE,
                subtitle = Color.rgb(184, 192, 204),
                action = Color.rgb(69, 211, 243)
            )
        } else {
            NotificationTextColors(
                title = Color.rgb(32, 33, 36),
                subtitle = Color.rgb(95, 99, 104),
                action = Color.rgb(0, 96, 120)
            )
        }
    }

    private fun isolatedNotificationGroup(kind: String, id: Int): String =
        "ca.sekhrit.alarmpro.$kind.$id"

    private fun notifySafely(
        context: Context,
        notificationManager: NotificationManager,
        id: Int,
        notification: Notification
    ) {
        if (!canPostNotifications(context) || !notificationManager.areNotificationsEnabled()) return
        try {
            notificationManager.notify(id, notification)
        } catch (_: SecurityException) {
        }
    }

    private fun ensureAlarmChannel(notificationManager: NotificationManager) {
        val channel = NotificationChannel(
            ALARM_CHANNEL,
            "Alarms",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alarm notifications"
            enableVibration(true)
            setSound(null, null)
            setBypassDnd(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun ensureSilentAlarmChannel(notificationManager: NotificationManager) {
        val channel = NotificationChannel(
            SILENT_ALARM_CHANNEL,
            "Silent alarms",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Silent alarms that wake the screen without sound or vibration"
            enableVibration(false)
            setSound(null, null)
            setBypassDnd(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun ensureWakeCheckChannel(notificationManager: NotificationManager) {
        val channel = NotificationChannel(
            WAKE_CHECK_CHANNEL,
            "Wake checks",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Silent full-screen check-in after an alarm is dismissed"
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun ensureUpcomingChannel(notificationManager: NotificationManager) {
        val channel = NotificationChannel(
            UPCOMING_CHANNEL,
            "Upcoming alarms",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifications before alarms ring"
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun ensureTimerChannel(notificationManager: NotificationManager) {
        val channel = NotificationChannel(
            TIMER_CHANNEL,
            "Timers",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Timer completion and stopwatch alerts that can bypass Do Not Disturb"
            enableVibration(true)
            setSound(null, null)
            setBypassDnd(notificationManager.isNotificationPolicyAccessGranted())
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun ensureActiveTimerChannel(notificationManager: NotificationManager) {
        val channel = NotificationChannel(
            ACTIVE_TIMER_CHANNEL,
            "Active timers",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Quiet live countdown and stopwatch notifications"
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun vibrate(context: Context) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500), -1))
    }
}
