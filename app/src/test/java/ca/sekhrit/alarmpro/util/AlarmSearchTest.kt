package ca.sekhrit.alarmpro.util

import ca.sekhrit.alarmpro.data.Alarm
import ca.sekhrit.alarmpro.data.RepeatSchedule
import ca.sekhrit.alarmpro.data.RepeatType
import ca.sekhrit.alarmpro.data.archived
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class AlarmSearchTest {
    private val daily = RepeatSchedule(type = RepeatType.DAILY)
    private val now = LocalDateTime.of(LocalDate.of(2026, 1, 5), LocalTime.of(8, 0))

    private val early = Alarm(time = LocalTime.of(7, 0), label = "Gym", repeat = daily)
    private val late = Alarm(time = LocalTime.of(9, 30), label = "Work meeting", repeat = daily)
    private val off = Alarm(time = LocalTime.of(8, 30), label = "Disabled", repeat = daily, isEnabled = false)
    private val archivedAlarm = Alarm(time = LocalTime.of(9, 30), label = "Old", repeat = daily).archived()
    private val all = listOf(early, late, off, archivedAlarm)

    @Test
    fun `all skips archived alarms`() {
        val result = AlarmSearch.find(all, AlarmSearchQuery(AlarmSearchMode.ALL), now)
        assertEquals(listOf(early, late, off), result)
    }

    @Test
    fun `next picks the soonest enabled alarm`() {
        val result = AlarmSearch.find(all, AlarmSearchQuery(AlarmSearchMode.NEXT), now)
        assertEquals(listOf(late), result)
    }

    @Test
    fun `next is empty without enabled alarms`() {
        val result = AlarmSearch.find(listOf(off), AlarmSearchQuery(AlarmSearchMode.NEXT), now)
        assertTrue(result.isEmpty())
    }

    @Test
    fun `time matches hour and minute and ignores archived`() {
        val result = AlarmSearch.find(all, AlarmSearchQuery(AlarmSearchMode.TIME, 9, 30), now)
        assertEquals(listOf(late), result)
    }

    @Test
    fun `label matches case-insensitively as substring`() {
        val result = AlarmSearch.find(all, AlarmSearchQuery(AlarmSearchMode.LABEL, label = "MEETING"), now)
        assertEquals(listOf(late), result)
    }

    @Test
    fun `blank label matches nothing`() {
        val result = AlarmSearch.find(all, AlarmSearchQuery(AlarmSearchMode.LABEL, label = "  "), now)
        assertTrue(result.isEmpty())
    }
}
