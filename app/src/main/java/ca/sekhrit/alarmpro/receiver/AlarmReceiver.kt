package ca.sekhrit.alarmpro.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ca.sekhrit.alarmpro.AlarmRingActivity
import ca.sekhrit.alarmpro.data.AlarmGroupRepository
import ca.sekhrit.alarmpro.data.AlarmRepository
import ca.sekhrit.alarmpro.data.SettingsRepository
import ca.sekhrit.alarmpro.data.effectiveAutoOffMinutes
import ca.sekhrit.alarmpro.data.isSnoozeAllowed
import ca.sekhrit.alarmpro.data.resolveSnoozeMinutes
import ca.sekhrit.alarmpro.MainActivity
import ca.sekhrit.alarmpro.data.TimerRepository
import ca.sekhrit.alarmpro.data.TimerPresetRepository
import ca.sekhrit.alarmpro.domain.AlarmActions
import ca.sekhrit.alarmpro.util.AlarmGrouping
import ca.sekhrit.alarmpro.util.AlarmSoundUtils
import ca.sekhrit.alarmpro.util.TimeUtils
import ca.sekhrit.alarmpro.service.AlarmRingingService
import ca.sekhrit.alarmpro.viewmodel.TimerViewModel

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AlarmScheduler.ACTION_ALARM -> handleAlarm(context, intent)
            AlarmScheduler.ACTION_UPCOMING_ALARM -> handleUpcomingAlarm(context, intent)
            TimerScheduler.ACTION_TIMER -> handleTimer(context, intent)
            ACTION_DISMISS_ALARM -> {
                val alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: return
                AlarmActions.dismiss(context, alarmId)
                AlarmRingingService.stopAlarm(context, alarmId)
                AlarmRingActivity.notifyRingingStopped(context, alarmId)
            }
            ACTION_AUTO_OFF_ALARM -> {
                val alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: return
                AlarmScheduler(context).cancelAutoOff(alarmId)
                AlarmActions.dismiss(context, alarmId, startWakeCheck = false)
                AlarmRingingService.stopAlarm(context, alarmId)
                AlarmRingActivity.notifyRingingStopped(context, alarmId)
            }
            ACTION_SNOOZE_ALARM -> {
                val alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: return
                AlarmActions.snooze(context, alarmId)
                AlarmRingingService.stop(context)
                AlarmRingActivity.notifyRingingStopped(context)
            }
            ACTION_CANCEL_ALARM -> {
                val alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: return
                AlarmActions.cancel(context, alarmId)
            }
            ACTION_SKIP_ALARM -> {
                val alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: return
                AlarmActions.skipNext(context, alarmId)
            }
            ACTION_DISMISS_TIMER -> {
                val timerId = intent.getStringExtra(TimerScheduler.EXTRA_TIMER_ID) ?: return
                TimerRepository(context).removeTimer(timerId)
                intent.getStringExtra(AlarmRingActivity.EXTRA_ASSISTANT_TIMER_PRESET_ID)
                    ?.takeIf { SettingsRepository(context).load().deleteAssistantTimersOnDismiss }
                    ?.let { TimerPresetRepository(context).removePreset(it) }
                TimerScheduler(context).cancel(timerId)
                NotificationHelper.cancelTimerNotification(context, timerId)
                AlarmRingingService.stop(context)
                AlarmRingActivity.notifyRingingStopped(context)
                TimerViewModel.instance()?.syncFromStorage()
            }
            ACTION_WAKE_CHECK -> {
                val alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: return
                val alarm = AlarmRepository(context).loadAlarms().find { it.id == alarmId && it.isEnabled && !it.isArchived } ?: return
                WakeCheckScheduler(context).scheduleTimeout(alarmId, alarm.wakeCheckResponseMinutes)
                val showingOverlay = WakeCheckOverlay.showIfDisplayIsAwake(context, alarmId)
                if (!showingOverlay) {
                    NotificationHelper.showWakeCheckNotification(context, alarmId)
                    launchRingingActivity(
                        context = context,
                        ringType = AlarmRingActivity.TYPE_WAKE_CHECK,
                        alarmId = alarmId,
                        label = alarm.label
                    )
                }
            }
            ACTION_WAKE_CHECK_TIMEOUT -> {
                val alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: return
                WakeCheckScheduler(context).cancel(alarmId)
                WakeCheckOverlay.dismiss(alarmId)
                handleAlarm(context, Intent().putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId))
            }
        }
    }

    private fun handleAlarm(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: run {
            pendingResult.finish()
            return
        }
        val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
        val prepared = prepareScheduledAlarm(context, alarmId) ?: run {
            pendingResult.finish()
            return
        }
        val scheduler = AlarmScheduler(context)
        if (prepared.autoOffMinutes != null) {
            scheduler.scheduleAutoOff(alarmId, prepared.autoOffMinutes)
        } else {
            scheduler.cancelAutoOff(alarmId)
        }
        launchRingingActivity(context, alarmId.hashCode(), prepared.ringIntent)
        if (prepared.silent) {
            NotificationHelper.showRingingAlarmNotification(
                context = context,
                alarmId = alarmId,
                hour = prepared.hour,
                minute = prepared.minute,
                label = prepared.label,
                snoozeAllowed = prepared.snoozeAllowed,
                snoozeMinutes = prepared.snoozeMinutes,
                silent = true
            )
        } else {
            AlarmRingingService.startAlarm(
                context = context,
                alarmId = alarmId,
                hour = prepared.hour,
                minute = prepared.minute,
                label = prepared.label,
                vibrate = prepared.vibrate,
                readLabelAloud = prepared.readLabelAloud,
                snoozeAllowed = prepared.snoozeAllowed,
                snoozeMinutes = prepared.snoozeMinutes,
                soundUri = prepared.soundUri,
                isSnooze = isSnooze
            )
        }
        pendingResult.finish()
    }

    private fun handleUpcomingAlarm(context: Context, intent: Intent) {
        val alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: return
        val alarm = AlarmRepository(context).loadAlarms()
            .find { it.id == alarmId && it.isEnabled && !it.isArchived } ?: run {
            AlarmScheduler(context).cancel(alarmId)
            NotificationHelper.cancelUpcomingNotification(context, alarmId)
            return
        }
        val settings = SettingsRepository(context).load()
        if (settings.upcomingAlarmLeadMinutes <= 0) {
            NotificationHelper.cancelUpcomingNotification(context, alarmId)
            return
        }
        val timeText = TimeUtils.formatNotificationTime(alarm.time, settings.use24HourFormat)
        val remainingMillis = TimeUtils.nextTriggerMillis(alarm) - System.currentTimeMillis()

        NotificationHelper.showUpcomingAlarmNotification(
            context = context,
            alarmId = alarmId,
            label = alarm.label,
            timeText = timeText,
            remainingMillis = remainingMillis,
            isRepeating = alarm.repeat.type != ca.sekhrit.alarmpro.data.RepeatType.ONCE
        )
    }

    private fun handleTimer(context: Context, intent: Intent) {
        val timerId = intent.getStringExtra(TimerScheduler.EXTRA_TIMER_ID) ?: return
        completeTimer(context, timerId)
    }

    companion object {
        private val timerCompletionLock = Any()

        private data class PreparedAlarm(
            val ringIntent: Intent,
            val hour: Int,
            val minute: Int,
            val label: String,
            val vibrate: Boolean,
            val readLabelAloud: Boolean,
            val snoozeAllowed: Boolean,
            val snoozeMinutes: Int,
            val soundUri: String,
            val silent: Boolean,
            val autoOffMinutes: Int?
        )

        private fun prepareScheduledAlarm(
            context: Context,
            alarmId: String
        ): PreparedAlarm? {
            val settings = SettingsRepository(context).load()
            val alarms = AlarmRepository(context).loadAlarms()
            val alarm = alarms.find { it.id == alarmId }
            if (alarm == null || !alarm.isEnabled || alarm.isArchived) {
                AlarmScheduler(context).cancel(alarmId)
                NotificationHelper.cancelAlarmNotification(context, alarmId)
                return null
            }
            val group = alarm.groupId?.let { groupId ->
                AlarmGroupRepository(context).loadGroups().find { it.id == groupId }
            }
            val activeAlarms = alarms.filterNot { it.isArchived }
            val members = alarm.groupId?.let { AlarmGrouping.membersOf(it, activeAlarms) }.orEmpty()
            val spokenLabel = alarm.let {
                AlarmGrouping.effectiveLabel(
                    it,
                    group,
                    AlarmGrouping.indexInGroup(it, members)
                )
            }
            val snoozeAllowed = alarm.isSnoozeAllowed(settings)
            val snoozeMinutes = alarm.resolveSnoozeMinutes(settings)
            val autoOffMinutes = alarm.effectiveAutoOffMinutes()
            val soundUri = if (alarm.silent) {
                ""
            } else {
                AlarmSoundUtils.resolvePlaybackUri(context, alarm, settings).toString()
            }

            NotificationHelper.cancelUpcomingNotification(context, alarmId)

            val ringIntent = Intent(context, AlarmRingActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(AlarmRingActivity.EXTRA_RING_TYPE, AlarmRingActivity.TYPE_ALARM)
                putExtra(AlarmRingActivity.EXTRA_ALARM_ID, alarmId)
                putExtra(AlarmRingActivity.EXTRA_HOUR, alarm.time.hour)
                putExtra(AlarmRingActivity.EXTRA_MINUTE, alarm.time.minute)
                putExtra(AlarmRingActivity.EXTRA_LABEL, spokenLabel)
                putExtra(AlarmRingActivity.EXTRA_SNOOZE_ALLOWED, snoozeAllowed)
                putExtra(AlarmRingActivity.EXTRA_SNOOZE_MINUTES, snoozeMinutes)
                putExtra(AlarmRingActivity.EXTRA_SILENT, alarm.silent)
            }
            return PreparedAlarm(
                ringIntent = ringIntent,
                hour = alarm.time.hour,
                minute = alarm.time.minute,
                label = spokenLabel,
                vibrate = !alarm.silent && alarm.vibrate,
                readLabelAloud = !alarm.silent && alarm.readLabelAloud,
                snoozeAllowed = snoozeAllowed,
                snoozeMinutes = snoozeMinutes,
                soundUri = soundUri,
                silent = alarm.silent,
                autoOffMinutes = autoOffMinutes
            )
        }

        /**
         * Claims a completed timer before starting its alert. Both the exact
         * alarm and the foreground countdown ticker use this path, so the
         * ticker can alert immediately without a delayed alarm firing twice.
         */
        fun completeTimer(context: Context, timerId: String) {
            synchronized(timerCompletionLock) {
                val repository = TimerRepository(context)
                val timer = repository.loadAll().find { it.id == timerId } ?: run {
                    TimerScheduler(context).cancel(timerId)
                    NotificationHelper.cancelTimerNotification(context, timerId)
                    return
                }
                val label = timer.label
                val totalSeconds = timer.totalSeconds
                val assistantPresetId = timer.presetId
                    ?.let { presetId ->
                        TimerPresetRepository(context).loadPresets()
                            .find { it.id == presetId && it.isAssistantCreated }
                            ?.id
                    }
                val settings = SettingsRepository(context).load()
                val soundUri = AlarmSoundUtils.resolveTimerPlaybackUri(settings).toString()
                TimerScheduler(context).cancel(timerId)
                NotificationHelper.cancelTimerNotification(context, timerId)
                repository.removeTimer(timerId)
                TimerViewModel.instance()?.syncFromStorage()
                MainActivity.dismissPipIfActive()
                launchRingingActivity(
                    context = context,
                    ringType = AlarmRingActivity.TYPE_TIMER,
                    timerId = timerId,
                    label = label,
                    totalSeconds = totalSeconds,
                    assistantPresetId = assistantPresetId
                )
                AlarmRingingService.startTimer(context, timerId, label, totalSeconds, assistantPresetId, soundUri)
            }
        }

        private fun launchRingingActivity(
            context: Context,
            ringType: String,
            alarmId: String = "",
            timerId: String = "",
            hour: Int = 0,
            minute: Int = 0,
            label: String = "",
            snoozeAllowed: Boolean = true,
            snoozeMinutes: Int = 10,
            totalSeconds: Int = 0,
            assistantPresetId: String? = null
        ) {
            val ringIntent = Intent(context, AlarmRingActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(AlarmRingActivity.EXTRA_RING_TYPE, ringType)
                putExtra(AlarmRingActivity.EXTRA_ALARM_ID, alarmId)
                putExtra(AlarmRingActivity.EXTRA_TIMER_ID, timerId)
                putExtra(AlarmRingActivity.EXTRA_HOUR, hour)
                putExtra(AlarmRingActivity.EXTRA_MINUTE, minute)
                putExtra(AlarmRingActivity.EXTRA_LABEL, label)
                putExtra(AlarmRingActivity.EXTRA_SNOOZE_ALLOWED, snoozeAllowed)
                putExtra(AlarmRingActivity.EXTRA_SNOOZE_MINUTES, snoozeMinutes)
                putExtra(AlarmRingActivity.EXTRA_TIMER_TOTAL_SECONDS, totalSeconds)
                assistantPresetId?.let {
                    putExtra(AlarmRingActivity.EXTRA_ASSISTANT_TIMER_PRESET_ID, it)
                }
            }
            val requestCode = if (alarmId.isNotBlank()) {
                alarmId.hashCode()
            } else {
                TimerScheduler.notificationIdFor(timerId)
            }
            launchRingingActivity(context, requestCode, ringIntent)
        }

        private fun launchRingingActivity(
            context: Context,
            requestCode: Int,
            intent: Intent
        ) {
            NotificationHelper.launchRingingActivity(context, requestCode, intent)
        }

        const val ACTION_DISMISS_ALARM = "ca.sekhrit.alarmpro.DISMISS_ALARM"
        const val ACTION_AUTO_OFF_ALARM = "ca.sekhrit.alarmpro.AUTO_OFF_ALARM"
        const val ACTION_SNOOZE_ALARM = "ca.sekhrit.alarmpro.SNOOZE_ALARM"
        const val ACTION_CANCEL_ALARM = "ca.sekhrit.alarmpro.CANCEL_ALARM"
        const val ACTION_SKIP_ALARM = "ca.sekhrit.alarmpro.SKIP_ALARM"
        const val ACTION_DISMISS_TIMER = "ca.sekhrit.alarmpro.DISMISS_TIMER"
        const val ACTION_WAKE_CHECK = "ca.sekhrit.alarmpro.WAKE_CHECK"
        const val ACTION_WAKE_CHECK_TIMEOUT = "ca.sekhrit.alarmpro.WAKE_CHECK_TIMEOUT"
    }
}
