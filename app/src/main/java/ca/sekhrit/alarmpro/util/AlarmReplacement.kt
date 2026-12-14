package ca.sekhrit.alarmpro.util

import ca.sekhrit.alarmpro.data.Alarm
import ca.sekhrit.alarmpro.data.RepeatSchedule
import java.time.LocalTime

/**
 * Decides when an alarm created from outside (SET_ALARM) replaces an existing one
 * instead of adding a duplicate.
 */
object AlarmReplacement {
    /**
     * The alarm that [label] refers to: same name ignoring case and surrounding spaces,
     * not archived. A blank label never matches, so unnamed alarms are always added.
     * If several alarms share the name, the first one in the list is used.
     */
    fun findExisting(alarms: List<Alarm>, label: String): Alarm? {
        val name = label.trim()
        if (name.isEmpty()) return null
        return alarms.firstOrNull { !it.isArchived && it.label.trim().equals(name, ignoreCase = true) }
    }

    /**
     * Applies the new time and repeat rule to [existing]. Everything the intent does not
     * carry (sound, snooze settings, group, label spelling) stays as the user set it.
     * The alarm is switched on again and a pending skip or snooze is cleared.
     * [vibrate] is only applied when the intent specified it.
     */
    fun overwrite(existing: Alarm, time: LocalTime, repeat: RepeatSchedule, vibrate: Boolean?): Alarm =
        existing.copy(
            time = time,
            repeat = repeat,
            vibrate = vibrate ?: existing.vibrate,
            isEnabled = true,
            skipUntilEpochDay = null,
            snoozedUntilEpochMillis = null,
            snoozeCount = 0
        )
}
