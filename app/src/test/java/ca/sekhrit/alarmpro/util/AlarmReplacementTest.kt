package ca.sekhrit.alarmpro.util

import ca.sekhrit.alarmpro.data.Alarm
import ca.sekhrit.alarmpro.data.RepeatSchedule
import ca.sekhrit.alarmpro.data.RepeatType
import ca.sekhrit.alarmpro.data.archived
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class AlarmReplacementTest {
    private val gym = Alarm(time = LocalTime.of(7, 0), label = "Gym", soundUri = "content://sound", groupId = "g1", vibrate = false)
    private val work = Alarm(time = LocalTime.of(8, 0), label = "Work")

    @Test
    fun `finds an alarm with the same name ignoring case and spaces`() {
        assertEquals(gym, AlarmReplacement.findExisting(listOf(work, gym), "  gym "))
    }

    @Test
    fun `blank names never match`() {
        val unnamed = Alarm(time = LocalTime.of(6, 0))
        assertNull(AlarmReplacement.findExisting(listOf(unnamed), ""))
        assertNull(AlarmReplacement.findExisting(listOf(unnamed), "   "))
    }

    @Test
    fun `only the exact name matches`() {
        assertNull(AlarmReplacement.findExisting(listOf(gym), "Gym class"))
        assertNull(AlarmReplacement.findExisting(listOf(gym), "Gy"))
    }

    @Test
    fun `archived alarms are not overwritten`() {
        assertNull(AlarmReplacement.findExisting(listOf(gym.archived()), "Gym"))
    }

    @Test
    fun `the first of several matches is used`() {
        val second = gym.copy(id = "other", time = LocalTime.of(9, 0))
        assertEquals(gym, AlarmReplacement.findExisting(listOf(gym, second), "Gym"))
    }

    @Test
    fun `overwrite replaces time and repeat but keeps the user's settings`() {
        val daily = RepeatSchedule(type = RepeatType.DAILY)
        val result = AlarmReplacement.overwrite(gym, LocalTime.of(6, 30), daily, vibrate = null)
        assertEquals(gym.id, result.id)
        assertEquals(LocalTime.of(6, 30), result.time)
        assertEquals(daily, result.repeat)
        assertEquals("Gym", result.label)
        assertEquals("content://sound", result.soundUri)
        assertEquals("g1", result.groupId)
        assertFalse(result.vibrate)
    }

    @Test
    fun `overwrite applies vibrate only when given`() {
        val schedule = RepeatSchedule()
        assertTrue(AlarmReplacement.overwrite(gym, gym.time, schedule, vibrate = true).vibrate)
        assertFalse(AlarmReplacement.overwrite(gym, gym.time, schedule, vibrate = null).vibrate)
    }

    @Test
    fun `overwrite switches the alarm on and clears skip and snooze`() {
        val stale = gym.copy(isEnabled = false, skipUntilEpochDay = 100L, snoozedUntilEpochMillis = 5L, snoozeCount = 3)
        val result = AlarmReplacement.overwrite(stale, stale.time, stale.repeat, vibrate = null)
        assertTrue(result.isEnabled)
        assertNull(result.skipUntilEpochDay)
        assertNull(result.snoozedUntilEpochMillis)
        assertEquals(0, result.snoozeCount)
    }
}
