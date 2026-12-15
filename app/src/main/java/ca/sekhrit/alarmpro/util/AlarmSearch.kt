package ca.sekhrit.alarmpro.util

import ca.sekhrit.alarmpro.data.Alarm
import java.time.LocalDateTime

enum class AlarmSearchMode { ALL, NEXT, TIME, LABEL }

/**
 * Describes which alarms an external caller (for example Assistant via
 * AlarmClock.ACTION_DELETE_ALARM) is referring to. [hour24] is already
 * resolved to a 24-hour value.
 */
data class AlarmSearchQuery(
    val mode: AlarmSearchMode,
    val hour24: Int? = null,
    val minute: Int? = null,
    val label: String? = null
)

object AlarmSearch {
    /** Returns the matching, non-archived alarms. Archived alarms are never matched. */
    fun find(
        alarms: List<Alarm>,
        query: AlarmSearchQuery,
        now: LocalDateTime = LocalDateTime.now()
    ): List<Alarm> {
        val candidates = alarms.filterNot { it.isArchived }
        return when (query.mode) {
            AlarmSearchMode.ALL -> candidates
            AlarmSearchMode.NEXT -> candidates
                .filter { it.isEnabled }
                .minByOrNull { RepeatCalculator.nextTriggerMillis(it, now) }
                ?.let(::listOf)
                .orEmpty()
            AlarmSearchMode.TIME -> {
                val hour = query.hour24 ?: return emptyList()
                val minute = query.minute ?: return emptyList()
                candidates.filter { it.time.hour == hour && it.time.minute == minute }
            }
            AlarmSearchMode.LABEL -> {
                val label = query.label?.trim().orEmpty()
                if (label.isEmpty()) emptyList()
                else candidates.filter { it.label.contains(label, ignoreCase = true) }
            }
        }
    }
}
