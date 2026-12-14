package ca.sekhrit.alarmpro.data

import android.content.Context
import ca.sekhrit.alarmpro.util.Storage

class SettingsRepository(context: Context) {
    private val prefs = Storage.prefs(context, PREFS_NAME)

    fun load(): AppSettings {
        return AppSettings(
            defaultSnoozeEnabled = prefs.getBoolean(KEY_DEFAULT_SNOOZE_ENABLED, true),
            defaultSnoozeMinutes = prefs.getInt(KEY_DEFAULT_SNOOZE_MINUTES, prefs.getInt(KEY_LEGACY_SNOOZE, 10)),
            snoozeReductionMinutes = prefs.getInt(KEY_SNOOZE_REDUCTION_MINUTES, 0).coerceAtLeast(0),
            defaultVibrate = prefs.getBoolean(KEY_DEFAULT_VIBRATE, prefs.getBoolean(KEY_LEGACY_VIBRATION, true)),
            watchVibrateEnabled = prefs.getBoolean(KEY_WATCH_VIBRATE, false),
            defaultReadLabelAloud = prefs.getBoolean(KEY_DEFAULT_READ_ALOUD, false),
            defaultAlarmSoundUri = prefs.getString(KEY_DEFAULT_ALARM_SOUND, null)?.ifBlank { null },
            timerSoundUri = prefs.getString(KEY_TIMER_SOUND, null)?.ifBlank { null },
            use24HourFormat = prefs.getBoolean(KEY_24H, false),
            timerSpeechFormat = TimerSpeechFormat.fromStored(prefs.getString(KEY_TIMER_SPEECH, null)),
            timerSpeechTemplate = resolveSpeechTemplate(
                prefs.getString(KEY_TIMER_SPEECH_TEMPLATE, null),
                DEFAULT_TIMER_SPEECH_TEMPLATE,
                defaultTimerSpeechTemplate()
            ),
            alarmSpeechWithLabel = resolveSpeechTemplate(
                prefs.getString(KEY_ALARM_SPEECH_WITH_LABEL, null),
                DEFAULT_ALARM_SPEECH_WITH_LABEL,
                defaultAlarmSpeechWithLabel()
            ),
            alarmSpeechWithoutLabel = resolveSpeechTemplate(
                prefs.getString(KEY_ALARM_SPEECH_WITHOUT_LABEL, null),
                DEFAULT_ALARM_SPEECH_WITHOUT_LABEL,
                defaultAlarmSpeechWithoutLabel(),
                allowBlank = true
            ),
            alarmElapsedSpeechTiming = try {
                AlarmElapsedSpeechTiming.valueOf(
                    prefs.getString(KEY_ALARM_ELAPSED_SPEECH_TIMING, AlarmElapsedSpeechTiming.AFTER_EACH_SNOOZE.name)
                        ?: AlarmElapsedSpeechTiming.AFTER_EACH_SNOOZE.name
                )
            } catch (_: Exception) { AlarmElapsedSpeechTiming.AFTER_EACH_SNOOZE },
            alarmElapsedSpeechTemplate = resolveSpeechTemplate(
                prefs.getString(KEY_ALARM_ELAPSED_SPEECH_TEMPLATE, null),
                DEFAULT_ALARM_ELAPSED_SPEECH_TEMPLATE,
                defaultAlarmElapsedSpeechTemplate()
            ),
            speechRate = SpeechRate.fromName(prefs.getString(KEY_SPEECH_RATE, null)),
            upcomingAlarmLeadMinutes = prefs.getInt(KEY_UPCOMING_ALARM_LEAD, 60),
            timePickerStyle = try {
                TimePickerStyle.valueOf(prefs.getString(KEY_TIME_PICKER_STYLE, TimePickerStyle.ANALOG.name) ?: TimePickerStyle.ANALOG.name)
            } catch (e: Exception) {
                TimePickerStyle.ANALOG
            },
            timerControlStyle = try {
                TimerControlStyle.valueOf(prefs.getString(KEY_TIMER_CONTROL_STYLE, TimerControlStyle.SWITCH.name) ?: TimerControlStyle.SWITCH.name)
            } catch (e: Exception) {
                TimerControlStyle.SWITCH
            },
            deleteAssistantTimersOnDismiss = prefs.getBoolean(KEY_DELETE_ASSISTANT_TIMERS_ON_DISMISS, false),
            defaultDeleteOneTimeAlarmsAfterDismiss = prefs.getBoolean(KEY_DEFAULT_DELETE_ONE_TIME_ALARMS_AFTER_DISMISS, true),
            defaultWakeCheckEnabled = prefs.getBoolean(KEY_DEFAULT_WAKE_CHECK_ENABLED, false),
            defaultWakeCheckDelayMinutes = prefs.getInt(KEY_DEFAULT_WAKE_CHECK_DELAY, 10).coerceAtLeast(1),
            defaultWakeCheckResponseMinutes = prefs.getInt(KEY_DEFAULT_WAKE_CHECK_RESPONSE, 5).coerceAtLeast(1),
            timerSortMode = try {
                TimerSortMode.valueOf(prefs.getString(KEY_TIMER_SORT_MODE, TimerSortMode.MANUAL.name) ?: TimerSortMode.MANUAL.name)
            } catch (e: Exception) {
                TimerSortMode.MANUAL
            },
            activeTimersFirst = prefs.getBoolean(KEY_ACTIVE_TIMERS_FIRST, false),
            silentNotifications = prefs.getBoolean(KEY_SILENT_NOTIFICATIONS, false),
            defaultAlarmSortMode = try {
                AlarmSortMode.valueOf(prefs.getString(KEY_DEFAULT_ALARM_SORT_MODE, AlarmSortMode.TIME_OF_DAY.name) ?: AlarmSortMode.TIME_OF_DAY.name)
            } catch (e: Exception) {
                AlarmSortMode.TIME_OF_DAY
            },
            activeAlarmsFirst = prefs.getBoolean(KEY_ACTIVE_ALARMS_FIRST, false),
            rememberLastTab = prefs.getBoolean(KEY_REMEMBER_LAST_TAB, false),
            largerButtons = prefs.getBoolean(KEY_LARGER_BUTTONS, false),
            notesEnabled = prefs.getBoolean(KEY_NOTES_ENABLED, false),
            notesText = prefs.getString(KEY_NOTES_TEXT, "").orEmpty()
        )
    }

    fun save(settings: AppSettings) {
        prefs.edit()
            .putBoolean(KEY_DEFAULT_SNOOZE_ENABLED, settings.defaultSnoozeEnabled)
            .putInt(KEY_DEFAULT_SNOOZE_MINUTES, settings.defaultSnoozeMinutes)
            .putInt(KEY_SNOOZE_REDUCTION_MINUTES, settings.snoozeReductionMinutes)
            .putBoolean(KEY_DEFAULT_VIBRATE, settings.defaultVibrate)
            .putBoolean(KEY_WATCH_VIBRATE, settings.watchVibrateEnabled)
            .putBoolean(KEY_DEFAULT_READ_ALOUD, settings.defaultReadLabelAloud)
            .putString(KEY_DEFAULT_ALARM_SOUND, settings.defaultAlarmSoundUri.orEmpty())
            .putString(KEY_TIMER_SOUND, settings.timerSoundUri.orEmpty())
            .putBoolean(KEY_24H, settings.use24HourFormat)
            .putString(KEY_TIMER_SPEECH, settings.timerSpeechFormat.name)
            .putString(KEY_TIMER_SPEECH_TEMPLATE, settings.timerSpeechTemplate)
            .putString(KEY_ALARM_SPEECH_WITH_LABEL, settings.alarmSpeechWithLabel)
            .putString(KEY_ALARM_SPEECH_WITHOUT_LABEL, settings.alarmSpeechWithoutLabel)
            .putString(KEY_ALARM_ELAPSED_SPEECH_TIMING, settings.alarmElapsedSpeechTiming.name)
            .putString(KEY_ALARM_ELAPSED_SPEECH_TEMPLATE, settings.alarmElapsedSpeechTemplate)
            .putString(KEY_SPEECH_RATE, settings.speechRate.name)
            .putInt(KEY_UPCOMING_ALARM_LEAD, settings.upcomingAlarmLeadMinutes)
            .putString(KEY_TIME_PICKER_STYLE, settings.timePickerStyle.name)
            .putString(KEY_TIMER_CONTROL_STYLE, settings.timerControlStyle.name)
            .putBoolean(KEY_DELETE_ASSISTANT_TIMERS_ON_DISMISS, settings.deleteAssistantTimersOnDismiss)
            .putBoolean(KEY_DEFAULT_DELETE_ONE_TIME_ALARMS_AFTER_DISMISS, settings.defaultDeleteOneTimeAlarmsAfterDismiss)
            .putBoolean(KEY_DEFAULT_WAKE_CHECK_ENABLED, settings.defaultWakeCheckEnabled)
            .putInt(KEY_DEFAULT_WAKE_CHECK_DELAY, settings.defaultWakeCheckDelayMinutes)
            .putInt(KEY_DEFAULT_WAKE_CHECK_RESPONSE, settings.defaultWakeCheckResponseMinutes)
            .putString(KEY_TIMER_SORT_MODE, settings.timerSortMode.name)
            .putBoolean(KEY_ACTIVE_TIMERS_FIRST, settings.activeTimersFirst)
            .putBoolean(KEY_SILENT_NOTIFICATIONS, settings.silentNotifications)
            .putString(KEY_DEFAULT_ALARM_SORT_MODE, settings.defaultAlarmSortMode.name)
            .putBoolean(KEY_ACTIVE_ALARMS_FIRST, settings.activeAlarmsFirst)
            .putBoolean(KEY_REMEMBER_LAST_TAB, settings.rememberLastTab)
            .putBoolean(KEY_LARGER_BUTTONS, settings.largerButtons)
            .putBoolean(KEY_NOTES_ENABLED, settings.notesEnabled)
            .putString(KEY_NOTES_TEXT, settings.notesText)
            .apply()
    }

    fun loadLastTab(): String = prefs.getString(KEY_LAST_TAB, "alarm") ?: "alarm"

    fun saveLastTab(tab: String) {
        prefs.edit().putString(KEY_LAST_TAB, tab).apply()
    }

    companion object {
        private const val KEY_REMEMBER_LAST_TAB = "remember_last_tab"
        private const val KEY_LARGER_BUTTONS = "larger_buttons"
        private const val KEY_LAST_TAB = "last_tab"
        private const val PREFS_NAME = "alarmpro_prefs"
        private const val KEY_DEFAULT_SNOOZE_ENABLED = "default_snooze_enabled"
        private const val KEY_DEFAULT_SNOOZE_MINUTES = "default_snooze_minutes"
        private const val KEY_SNOOZE_REDUCTION_MINUTES = "snooze_reduction_minutes"
        private const val KEY_DEFAULT_VIBRATE = "default_vibrate"
        private const val KEY_WATCH_VIBRATE = "watch_vibrate"
        private const val KEY_DEFAULT_READ_ALOUD = "default_read_aloud"
        private const val KEY_DEFAULT_ALARM_SOUND = "default_alarm_sound"
        private const val KEY_TIMER_SOUND = "timer_sound"
        private const val KEY_24H = "use_24h"
        private const val KEY_TIMER_SPEECH = "timer_speech_format"
        private const val KEY_TIMER_SPEECH_TEMPLATE = "timer_speech_template"
        private const val KEY_ALARM_SPEECH_WITH_LABEL = "alarm_speech_with_label"
        private const val KEY_ALARM_SPEECH_WITHOUT_LABEL = "alarm_speech_without_label"
        private const val KEY_ALARM_ELAPSED_SPEECH_TIMING = "alarm_elapsed_speech_timing"
        private const val KEY_ALARM_ELAPSED_SPEECH_TEMPLATE = "alarm_elapsed_speech_template"
        private const val KEY_SPEECH_RATE = "speech_rate"
        private const val KEY_UPCOMING_ALARM_LEAD = "upcoming_alarm_lead_minutes"
        private const val KEY_TIME_PICKER_STYLE = "time_picker_style"
        private const val KEY_TIMER_CONTROL_STYLE = "timer_control_style"
        private const val KEY_DELETE_ASSISTANT_TIMERS_ON_DISMISS = "delete_assistant_timers_on_dismiss"
        private const val KEY_DEFAULT_DELETE_ONE_TIME_ALARMS_AFTER_DISMISS = "default_delete_one_time_alarms_after_dismiss"
        private const val KEY_DEFAULT_WAKE_CHECK_ENABLED = "default_wake_check_enabled"
        private const val KEY_DEFAULT_WAKE_CHECK_DELAY = "default_wake_check_delay_minutes"
        private const val KEY_DEFAULT_WAKE_CHECK_RESPONSE = "default_wake_check_response_minutes"
        private const val KEY_TIMER_SORT_MODE = "timer_sort_mode"
        private const val KEY_ACTIVE_TIMERS_FIRST = "active_timers_first"
        private const val KEY_SILENT_NOTIFICATIONS = "silent_notifications"
        private const val KEY_DEFAULT_ALARM_SORT_MODE = "default_alarm_sort_mode"
        private const val KEY_ACTIVE_ALARMS_FIRST = "active_alarms_first"
        private const val KEY_NOTES_ENABLED = "notes_enabled"
        private const val KEY_NOTES_TEXT = "notes_text"
        private const val KEY_LEGACY_SNOOZE = "snooze_minutes"
        private const val KEY_LEGACY_VIBRATION = "vibration_enabled"
    }
}
