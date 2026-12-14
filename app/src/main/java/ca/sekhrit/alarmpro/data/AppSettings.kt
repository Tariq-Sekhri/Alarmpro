package ca.sekhrit.alarmpro.data
import androidx.annotation.StringRes
import ca.sekhrit.alarmpro.R
import ca.sekhrit.alarmpro.util.Strings

enum class TimePickerStyle(@StringRes private val labelRes: Int) {
    ANALOG(R.string.time_picker_analog),
    SPINNER(R.string.time_picker_spinner);

    val label: String get() = Strings.get(labelRes)
}

enum class TimerControlStyle(@StringRes private val labelRes: Int) {
    SWITCH(R.string.timer_control_switch),
    PLAY_PAUSE_BUTTON(R.string.timer_control_play_pause);

    val label: String get() = Strings.get(labelRes)
}

enum class TimerSortMode {
    MANUAL,
    TIME_ASC,
    TIME_DESC
}

enum class AlarmSortMode(@StringRes private val labelRes: Int) {
    NEXT_TRIGGER(R.string.sort_next_trigger),
    TIME_OF_DAY(R.string.time_of_day);

    val label: String get() = Strings.get(labelRes)
}

data class AppSettings(
    val defaultSnoozeEnabled: Boolean = true,
    val defaultSnoozeMinutes: Int = 10,
    /** Minutes each further snooze is shortened by; 0 disables the reduction. */
    val snoozeReductionMinutes: Int = 0,
    val defaultVibrate: Boolean = true,
    /** Also vibrate a paired Wear OS watch (needs the Alarmpro watch app) while an alarm rings. */
    val watchVibrateEnabled: Boolean = false,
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

fun Alarm.resolveSnoozeMinutes(settings: AppSettings): Int =
    snoozeMinutes ?: settings.defaultSnoozeMinutes

/** Shortest snooze the reduction can produce. */
const val MIN_REDUCED_SNOOZE_MINUTES = 1

/**
 * Length of the next snooze. Every snooze already taken in the current series
 * shortens it by [AppSettings.snoozeReductionMinutes], never below
 * [MIN_REDUCED_SNOOZE_MINUTES] (or the base length if that is already shorter).
 */
fun Alarm.nextSnoozeMinutes(settings: AppSettings): Int {
    val base = resolveSnoozeMinutes(settings)
    val reduction = settings.snoozeReductionMinutes
    if (reduction <= 0 || snoozeCount <= 0) return base
    val reduced = base.toLong() - reduction.toLong() * snoozeCount
    return reduced.coerceAtLeast(minOf(base, MIN_REDUCED_SNOOZE_MINUTES).toLong()).toInt()
}

fun Alarm.isSnoozeAllowed(settings: AppSettings): Boolean =
    snoozeEnabled && settings.defaultSnoozeEnabled

fun Alarm.shouldDeleteOnDismiss(): Boolean =
    repeat.type == RepeatType.ONCE && deleteAfterDismiss
