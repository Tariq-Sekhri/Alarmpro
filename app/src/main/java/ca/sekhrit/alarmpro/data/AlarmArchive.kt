package ca.sekhrit.alarmpro.data

/** Archiving disables an alarm and clears pending skips/snoozes while preserving its group. */
fun Alarm.archived(archivedAtEpochMillis: Long = System.currentTimeMillis()): Alarm = copy(
    isArchived = true,
    archivedAtEpochMillis = archivedAtEpochMillis,
    isEnabled = false,
    skipUntilEpochDay = null,
    snoozedUntilEpochMillis = null
)

/** Unarchiving returns an alarm to the active list disabled so it never fires unexpectedly. */
fun Alarm.unarchived(): Alarm = copy(
    isArchived = false,
    archivedAtEpochMillis = null,
    isEnabled = false,
    skipUntilEpochDay = null,
    snoozedUntilEpochMillis = null
)
