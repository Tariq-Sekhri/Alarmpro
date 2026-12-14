package ca.sekhrit.alarmpro

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.AlarmClock
import android.widget.Toast
import ca.sekhrit.alarmpro.data.Alarm
import ca.sekhrit.alarmpro.data.AlarmRepository
import ca.sekhrit.alarmpro.data.RepeatSchedule
import ca.sekhrit.alarmpro.data.RepeatType
import ca.sekhrit.alarmpro.data.SettingsRepository
import ca.sekhrit.alarmpro.data.TimerPreset
import ca.sekhrit.alarmpro.data.TimerPresetRepository
import ca.sekhrit.alarmpro.data.TimerRepository
import ca.sekhrit.alarmpro.data.TimerState
import ca.sekhrit.alarmpro.receiver.AlarmScheduler
import ca.sekhrit.alarmpro.receiver.NotificationHelper
import ca.sekhrit.alarmpro.receiver.TimerScheduler
import ca.sekhrit.alarmpro.domain.AlarmActions
import ca.sekhrit.alarmpro.util.AlarmReplacement
import ca.sekhrit.alarmpro.util.AlarmSearch
import ca.sekhrit.alarmpro.util.AlarmSearchMode
import ca.sekhrit.alarmpro.util.AlarmSearchQuery
import ca.sekhrit.alarmpro.util.Storage
import java.time.LocalDate
import java.time.LocalTime
import java.util.Calendar
import ca.sekhrit.alarmpro.util.Strings

/**
 * Handles Android's public alarm-clock contract.  This is deliberately a
 * separate activity from MainActivity: callers such as Assistant need a
 * resolvable action which immediately performs the requested operation.
 */
class AlarmClockCommandActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleCommand(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleCommand(intent)
    }

    private fun handleCommand(command: Intent) {
        when (command.action) {
            AlarmClock.ACTION_SET_ALARM -> setAlarm(command)
            ACTION_DELETE_ALARM -> deleteAlarm(command)
            AlarmClock.ACTION_SET_TIMER -> setTimer(command)
            AlarmClock.ACTION_SHOW_ALARMS -> openMain("alarm")
            AlarmClock.ACTION_SHOW_TIMERS -> openMain("timer")
            Intent.ACTION_VIEW -> openFeature(command.getStringExtra("feature"))
            "com.android.deskclock.action.START_STOPWATCH" -> openMain("stopwatch", command = "START_STOPWATCH")
            "com.android.deskclock.action.STOP_STOPWATCH" -> openMain("stopwatch", command = "STOP_STOPWATCH")
            "com.android.deskclock.action.RESET_STOPWATCH" -> openMain("stopwatch", command = "RESET_STOPWATCH")
            else -> openMain("alarm")
        }
    }

    private companion object {
        // AlarmClock.ACTION_DELETE_ALARM is @hide in the public SDK, so the
        // action string is used directly. Assistant sends exactly this action.
        const val ACTION_DELETE_ALARM = "android.intent.action.DELETE_ALARM"
    }

    private fun openFeature(feature: String?) {
        when (feature?.lowercase()) {
            "stopwatch", "stop watch", "time tracker", "stoppuhr" -> openMain("stopwatch")
            else -> openMain("alarm")
        }
    }

    private fun setAlarm(command: Intent) {
        val hour = command.getIntExtra(AlarmClock.EXTRA_HOUR, -1)
        val minute = command.getIntExtra(AlarmClock.EXTRA_MINUTES, -1)
        if (hour !in 0..23 || minute !in 0..59) {
            openMain("alarm")
            return
        }

        val days = command.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS)
        val repeatSchedule = if (!days.isNullOrEmpty()) {
            val mappedDays = days.map { if (it == Calendar.SUNDAY) 7 else it - 1 }.toSet()
            RepeatSchedule(type = RepeatType.WEEKLY, daysOfWeek = mappedDays)
        } else {
            // One-time alarm: ring today if the time is still ahead, otherwise tomorrow.
            // Without this a past time would be scheduled in the past and ring immediately.
            val today = LocalDate.now()
            val target = LocalTime.of(hour, minute)
            val date = if (target.isAfter(LocalTime.now())) today else today.plusDays(1)
            RepeatSchedule(anchorEpochDay = date.toEpochDay())
        }

        val settings = SettingsRepository(this).load()
        val time = LocalTime.of(hour, minute)
        val label = command.getStringExtra(AlarmClock.EXTRA_MESSAGE).orEmpty().trim()
        val vibrate = if (command.hasExtra(AlarmClock.EXTRA_VIBRATE)) {
            command.getBooleanExtra(AlarmClock.EXTRA_VIBRATE, settings.defaultVibrate)
        } else {
            null
        }

        val repository = AlarmRepository(this)
        val scheduler = AlarmScheduler(this)
        val alarms = repository.loadAlarms()
        // An alarm with the same name is overwritten instead of duplicated.
        val existing = AlarmReplacement.findExisting(alarms, label)
        val alarm = if (existing != null) {
            AlarmReplacement.overwrite(existing, time, repeatSchedule, vibrate)
        } else {
            Alarm(
                time = time,
                label = label,
                repeat = repeatSchedule,
                vibrate = vibrate ?: settings.defaultVibrate,
                readLabelAloud = settings.defaultReadLabelAloud,
                snoozeEnabled = settings.defaultSnoozeEnabled,
                snoozeMinutes = settings.defaultSnoozeMinutes,
                deleteAfterDismiss = settings.defaultDeleteOneTimeAlarmsAfterDismiss,
                wakeCheckEnabled = settings.defaultWakeCheckEnabled,
                wakeCheckDelayMinutes = settings.defaultWakeCheckDelayMinutes,
                wakeCheckResponseMinutes = settings.defaultWakeCheckResponseMinutes,
                soundUri = settings.defaultAlarmSoundUri
            )
        }
        if (existing != null) {
            // Drop the old schedule, snooze and upcoming notification before the new time is set.
            scheduler.cancel(existing)
            repository.saveAlarms(alarms.map { if (it.id == existing.id) alarm else it })
        } else {
            repository.saveAlarms(alarms + alarm)
        }
        scheduler.schedule(alarm)
        val confirmation = if (existing != null) {
            Strings.get(R.string.alarm_updated_for, hour, minute)
        } else {
            Strings.get(R.string.alarm_set_for, hour, minute)
        }
        if (command.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false)) {
            finishWithToast(confirmation)
        } else {
            openMain("alarm", confirmation)
        }
    }

    /**
     * AlarmClock.ACTION_DELETE_ALARM: deletes alarms selected by
     * EXTRA_ALARM_SEARCH_MODE (all / next / time / label). Without a search
     * mode it is inferred from the other extras. Never opens the UI so a voice
     * command stays in the background.
     */
    private fun deleteAlarm(command: Intent) {
        val query = parseSearchQuery(command)
        if (query == null) {
            openMain("alarm")
            return
        }
        val matches = AlarmSearch.find(AlarmRepository(this).loadAlarms(), query)
        val deleted = AlarmActions.delete(this, matches.map { it.id }.toSet())
        finishWithToast(
            when (deleted.size) {
                0 -> Strings.get(R.string.no_matching_alarm_found)
                1 -> Strings.get(R.string.alarm_deleted)
                else -> Strings.get(R.string.n_alarms_deleted, deleted.size)
            }
        )
    }

    private fun parseSearchQuery(command: Intent): AlarmSearchQuery? {
        val hour24 = resolveHour(command)
        val minute = command.getIntExtra(AlarmClock.EXTRA_MINUTES, -1).takeIf { it in 0..59 }
        val label = command.getStringExtra(AlarmClock.EXTRA_MESSAGE)?.trim()?.takeIf { it.isNotEmpty() }

        val mode = when (command.getStringExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE)) {
            AlarmClock.ALARM_SEARCH_MODE_ALL -> AlarmSearchMode.ALL
            AlarmClock.ALARM_SEARCH_MODE_NEXT -> AlarmSearchMode.NEXT
            AlarmClock.ALARM_SEARCH_MODE_TIME -> AlarmSearchMode.TIME
            AlarmClock.ALARM_SEARCH_MODE_LABEL -> AlarmSearchMode.LABEL
            else -> when {
                hour24 != null && minute != null -> AlarmSearchMode.TIME
                label != null -> AlarmSearchMode.LABEL
                else -> return null
            }
        }
        return AlarmSearchQuery(mode, hour24, minute, label)
    }

    /** Resolves EXTRA_HOUR (+ optional EXTRA_IS_PM for 12-hour values) to 0..23. */
    private fun resolveHour(command: Intent): Int? {
        val hour = command.getIntExtra(AlarmClock.EXTRA_HOUR, -1)
        if (hour !in 0..23) return null
        if (command.hasExtra(AlarmClock.EXTRA_IS_PM) && hour in 1..12) {
            val pm = command.getBooleanExtra(AlarmClock.EXTRA_IS_PM, false)
            return hour % 12 + if (pm) 12 else 0
        }
        return hour
    }

    private fun finishWithToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun setTimer(command: Intent) {
        val seconds = command.getIntExtra(AlarmClock.EXTRA_LENGTH, 0)
        if (seconds <= 0) {
            openMain("timer")
            return
        }

        val label = command.getStringExtra(AlarmClock.EXTRA_MESSAGE).orEmpty().trim()
            .ifBlank { formatTimerLabel(seconds) }

        val presetRepo = TimerPresetRepository(this)
        val existingPresets = presetRepo.loadPresets()
        val sortOrder = existingPresets.maxOfOrNull { it.sortOrder }?.plus(1) ?: 0
        val preset = TimerPreset(
            totalSeconds = seconds,
            label = label,
            sortOrder = sortOrder,
            isAssistantCreated = true
        )
        presetRepo.savePresets(existingPresets + preset)

        val timer = TimerState(
            presetId = preset.id,
            totalSeconds = seconds,
            remainingSeconds = seconds,
            endTimeMillis = System.currentTimeMillis() + seconds * 1_000L,
            isRunning = true,
            label = label
        )
        val repository = TimerRepository(this)
        repository.saveAll(repository.loadAll() + timer)
        TimerScheduler(this).schedule(timer.id, timer.endTimeMillis, timer.label, timer.totalSeconds)
        NotificationHelper.showActiveTimerNotification(this, timer)
        openMain("timer", Strings.get(R.string.timer_started))
    }

    private fun openMain(tab: String, confirmation: String? = null, command: String? = null) {
        // Before the first unlock after a restart the main screen cannot start (it is not direct
        // boot aware). A new alarm or timer is already saved and scheduled by then, so only the
        // confirmation is shown. Stopwatch commands and "show" requests wait for the unlock.
        if (Storage.isUnlocked(this)) {
            startActivity(Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_TARGET_TAB, tab)
                command?.let { putExtra(MainActivity.EXTRA_STOPWATCH_COMMAND, it) }
            })
        }
        confirmation?.let { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() }
        finish()
    }

    private fun formatTimerLabel(seconds: Int): String = when {
        seconds % 3_600 == 0 -> Strings.get(R.string.timer_label_hours, seconds / 3_600)
        seconds % 60 == 0 -> Strings.get(R.string.timer_label_minutes, seconds / 60)
        else -> Strings.get(R.string.timer_label_seconds, seconds)
    }
}
