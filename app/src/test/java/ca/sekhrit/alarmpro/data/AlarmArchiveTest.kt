package ca.sekhrit.alarmpro.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class AlarmArchiveTest {
    @Test
    fun `archived disables alarm clears skip and snooze and preserves group`() {
        val alarm = Alarm(
            id = "alarm-1",
            time = LocalTime.of(7, 30),
            label = "Weekday wakeup",
            isEnabled = true,
            repeat = RepeatSchedule(type = RepeatType.DAILY),
            skipUntilEpochDay = 20_000L,
            snoozedUntilEpochMillis = 999_999L,
            groupId = "group-1"
        )

        val archived = alarm.archived(archivedAtEpochMillis = 123_456L)

        assertTrue(archived.isArchived)
        assertEquals(123_456L, archived.archivedAtEpochMillis)
        assertFalse(archived.isEnabled)
        assertNull(archived.skipUntilEpochDay)
        assertNull(archived.snoozedUntilEpochMillis)
        assertEquals("group-1", archived.groupId)
    }

    @Test
    fun `unarchived restores active state disabled and preserves group`() {
        val archived = Alarm(
            id = "alarm-1",
            time = LocalTime.of(7, 30),
            label = "Weekday wakeup",
            isEnabled = true,
            skipUntilEpochDay = 20_000L,
            snoozedUntilEpochMillis = 999_999L,
            groupId = "group-1",
            isArchived = true,
            archivedAtEpochMillis = 123_456L
        )

        val restored = archived.unarchived()

        assertFalse(restored.isArchived)
        assertNull(restored.archivedAtEpochMillis)
        assertFalse(restored.isEnabled)
        assertNull(restored.skipUntilEpochDay)
        assertNull(restored.snoozedUntilEpochMillis)
        assertEquals("group-1", restored.groupId)
    }
}
