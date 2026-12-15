package ca.sekhrit.alarmpro.data

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import androidx.annotation.StringRes
import ca.sekhrit.alarmpro.R
import ca.sekhrit.alarmpro.util.Strings

enum class TimerSpeechFormat(@StringRes private val labelRes: Int) {
    OFF(R.string.off),
    TIME(R.string.time),
    LABEL(R.string.label),
    TIME_AND_LABEL(R.string.time_and_label),
    CUSTOM(R.string.custom_template);

    val label: String get() = Strings.get(labelRes)

    companion object {
        fun fromStored(value: String?): TimerSpeechFormat {
            return entries.find { it.name == value } ?: TIME_AND_LABEL
        }
    }
}

fun timerSpeechText(
    format: TimerSpeechFormat,
    label: String,
    totalSeconds: Int,
    customTemplate: String = DEFAULT_TIMER_SPEECH_TEMPLATE
): String? {
    val timeText = formatDurationForSpeech(totalSeconds)
    return when (format) {
        TimerSpeechFormat.OFF -> null
        TimerSpeechFormat.TIME -> timeText
        TimerSpeechFormat.LABEL -> label.takeIf { it.isNotBlank() }
        TimerSpeechFormat.TIME_AND_LABEL -> {
            when {
                label.isNotBlank() -> "$timeText. $label"
                else -> timeText
            }
        }
        TimerSpeechFormat.CUSTOM -> formatTimerSpeechTemplate(
            template = customTemplate,
            label = label,
            totalSeconds = totalSeconds
        )
    }
}

enum class AlarmElapsedSpeechTiming(@StringRes private val labelRes: Int) {
    AFTER_EACH_SNOOZE(R.string.after_each_snooze),
    ALWAYS(R.string.always),
    NEVER(R.string.never);

    val label: String get() = Strings.get(labelRes)
}

fun alarmSpeechText(
    label: String,
    templateWithLabel: String,
    templateWithoutLabel: String,
    use24HourFormat: Boolean,
    weather: String = ""
): String? {
    val now = LocalDateTime.now()
    val time = now.format(
        DateTimeFormatter.ofPattern(if (use24HourFormat) "HH:mm" else "h:mm a", Locale.getDefault())
    )
    val template = if (label.isBlank()) templateWithoutLabel.ifBlank { templateWithLabel } else templateWithLabel
    return template
        .replace("\$t", time)
        .replace("\$l", label.trim())
        .replace("\$d", now.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()))
        .replace("\$m", now.toLocalDate().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)))
        .replace("\$w", weather)
        .replace(Regex("\\s+"), " ")
        .trim()
        .takeIf { it.isNotBlank() }
}

/**
 * Expands a timer speech template. `$t` is the natural duration, `$l` the label,
 * and `$h`, `$m`, `$s` the individual hours, minutes, and seconds. Every `$`
 * starts a special token; all other text is spoken exactly as written.
 */
fun formatTimerSpeechTemplate(
    template: String,
    label: String,
    totalSeconds: Int
): String? {
    val safeSeconds = totalSeconds.coerceAtLeast(0)
    val values = mapOf(
        "\$t" to formatDurationForSpeech(safeSeconds),
        "\$l" to label.trim(),
        "\$h" to (safeSeconds / 3600).toString(),
        "\$m" to ((safeSeconds % 3600) / 60).toString(),
        "\$s" to (safeSeconds % 60).toString()
    )
    val expanded = values.entries.fold(template) { text, (token, value) ->
        text.replace(token, value)
    }.replace(Regex("\\s+"), " ").trim()
    return expanded.takeIf { it.isNotBlank() }
}

const val DEFAULT_TIMER_SPEECH_TEMPLATE = "\$l finished. \$t."
const val DEFAULT_ALARM_SPEECH_WITH_LABEL = "The time is \$t. \$l."
const val DEFAULT_ALARM_SPEECH_WITHOUT_LABEL = "The time is \$t."
const val DEFAULT_ALARM_ELAPSED_SPEECH_TEMPLATE = "Your alarm has been active for \$e."

fun formatDurationForSpeech(totalSeconds: Int): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return when {
        hours > 0 && minutes > 0 -> Strings.get(
            R.string.list_and,
            Strings.plural(R.plurals.unit_hours, hours, hours),
            Strings.plural(R.plurals.unit_minutes, minutes, minutes)
        )
        hours > 0 -> Strings.plural(R.plurals.unit_hours, hours, hours)
        minutes > 0 -> Strings.plural(R.plurals.unit_minutes, minutes, minutes)
        else -> Strings.plural(R.plurals.unit_seconds, seconds, seconds)
    }
}

fun upcomingAlarmLeadLabel(minutes: Int): String {
    return when (minutes) {
        0 -> Strings.get(R.string.off)
        15 -> Strings.get(R.string.s_15_minutes_before)
        30 -> Strings.get(R.string.s_30_minutes_before)
        60 -> Strings.get(R.string.s_1_hour_before)
        else -> Strings.get(R.string.n_minutes_before, minutes)
    }
}

fun defaultTimerSpeechTemplate(): String = Strings.get(R.string.default_timer_speech_template)

fun defaultAlarmSpeechWithLabel(): String = Strings.get(R.string.default_alarm_speech_with_label)

fun defaultAlarmSpeechWithoutLabel(): String = Strings.get(R.string.default_alarm_speech_without_label)

fun defaultAlarmElapsedSpeechTemplate(): String = Strings.get(R.string.default_alarm_elapsed_speech_template)

/**
 * Picks the speech text to use. A missing value, or one that still equals the English default,
 * was never customized and therefore follows the current language. Blank values fall back to
 * the default unless [allowBlank] is set (an empty "no label" text means "use the other text").
 */
fun resolveSpeechTemplate(
    stored: String?,
    englishDefault: String,
    localizedDefault: String,
    allowBlank: Boolean = false
): String {
    if (stored == null || stored == englishDefault) return localizedDefault
    if (stored.isBlank() && !allowBlank) return localizedDefault
    return stored
}
