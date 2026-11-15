package ca.sekhrit.alarmpro.data

import ca.sekhrit.alarmpro.util.RepeatCalculator
import java.time.LocalDateTime

/** Skipping the sole occurrence cancels a one-time alarm without deleting it. */
fun Alarm.withNextOccurrenceSkipped(now: LocalDateTime = LocalDateTime.now()): Alarm =
    if (repeat.type == RepeatType.ONCE) {
        copy(isEnabled = false, skipUntilEpochDay = null, snoozedUntilEpochMillis = null)
    } else {
        copy(skipUntilEpochDay = RepeatCalculator.nextUnskippedTriggerDate(this, now).toEpochDay(),
            snoozedUntilEpochMillis = null)
    }
