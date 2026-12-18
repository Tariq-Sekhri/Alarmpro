package ca.sekhrit.alarmpro.data

enum class TimePickerStyle(val label: String) {
    ANALOG("Analog (Round Clock)"),
    SPINNER("Spinner (Scroll Wheel)")
}

enum class TimerControlStyle(val label: String) {
    SWITCH("Switch"),
    PLAY_PAUSE_BUTTON("Play/pause button")
}

enum class TimerSortMode {
    MANUAL,
    TIME_ASC,
    TIME_DESC
}

enum class AlarmSortMode(val label: String) {
    NEXT_TRIGGER("Next trigger"),
    TIME_OF_DAY("Time of day")
}

data class AppSettings(
    val defaultSnoozeEnabled: Boolean = true,
    val defaultSnoozeMinutes: Int = 10,
    val defaultVibrate: Boolean = true,
    val defaultReadLabelAloud: Boolean = false,
    val defaultAlarmSoundUri: String? = null,
    val timerSoundUri: String? = null,
    val use24HourFormat: Boolean = false,
    val timerSpeechFormat: TimerSpeechFormat = TimerSpeechFormat.TIME_AND_LABEL,
    val timerSpeechTemplate: String = DEFAULT_TIMER_SPEECH_TEMPLATE,
    val alarmSpeechWithLabel: String = DEFAULT_ALARM_SPEECH_WITH_LABEL,
    val alarmSpeechWithoutLabel: String = DEFAULT_ALARM_SPEECH_WITHOUT_LABEL,
    val alarmElapsedSpeechTiming: AlarmElapsedSpeechTiming = AlarmElapsedSpeechTiming.AFTER_EACH_SNOOZE,
    val alarmElapsedSpeechTemplate: String = DEFAULT_ALARM_ELAPSED_SPEECH_TEMPLATE,
    val speechRate: SpeechRate = SpeechRate.NORMAL,
    val upcomingAlarmLeadMinutes: Int = 60,
    val timePickerStyle: TimePickerStyle = TimePickerStyle.ANALOG,
    val timerControlStyle: TimerControlStyle = TimerControlStyle.SWITCH,
    val deleteAssistantTimersOnDismiss: Boolean = false,
    val defaultDeleteOneTimeAlarmsAfterDismiss: Boolean = true,
    val defaultWakeCheckEnabled: Boolean = false,
    val defaultWakeCheckDelayMinutes: Int = 10,
    val defaultWakeCheckResponseMinutes: Int = 5,
    val timerSortMode: TimerSortMode = TimerSortMode.MANUAL,
    val activeTimersFirst: Boolean = false,
    val silentNotifications: Boolean = false,
    val defaultAlarmSortMode: AlarmSortMode = AlarmSortMode.TIME_OF_DAY,
    val activeAlarmsFirst: Boolean = false,
    val rememberLastTab: Boolean = false,
    val largerButtons: Boolean = false,
    val notesEnabled: Boolean = false,
    val notesText: String = ""
) {
}

const val DEFAULT_SILENT_AUTO_OFF_MINUTES = 5

fun Alarm.resolveSnoozeMinutes(settings: AppSettings): Int =
    snoozeMinutes ?: settings.defaultSnoozeMinutes

fun Alarm.isSnoozeAllowed(settings: AppSettings): Boolean =
    !silent && snoozeEnabled && settings.defaultSnoozeEnabled

fun Alarm.effectiveAutoOffMinutes(): Int? =
    autoOffMinutes?.takeIf { it > 0 } ?: if (silent) DEFAULT_SILENT_AUTO_OFF_MINUTES else null

fun Alarm.shouldDeleteOnDismiss(): Boolean =
    repeat.type == RepeatType.ONCE && deleteAfterDismiss
