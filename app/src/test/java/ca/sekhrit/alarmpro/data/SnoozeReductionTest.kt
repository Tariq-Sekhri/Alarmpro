package ca.sekhrit.alarmpro.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class SnoozeReductionTest {
    private val alarm = Alarm(time = LocalTime.of(7, 0))

    private fun settings(base: Int = 10, reduction: Int) =
        AppSettings(defaultSnoozeMinutes = base, snoozeReductionMinutes = reduction)

    @Test
    fun `reduction off keeps the snooze length`() {
        assertEquals(10, alarm.copy(snoozeCount = 3).nextSnoozeMinutes(settings(reduction = 0)))
    }

    @Test
    fun `first snooze is not shortened`() {
        assertEquals(10, alarm.nextSnoozeMinutes(settings(reduction = 2)))
    }

    @Test
    fun `each further snooze is shortened`() {
        val s = settings(reduction = 2)
        assertEquals(8, alarm.copy(snoozeCount = 1).nextSnoozeMinutes(s))
        assertEquals(6, alarm.copy(snoozeCount = 2).nextSnoozeMinutes(s))
        assertEquals(2, alarm.copy(snoozeCount = 4).nextSnoozeMinutes(s))
    }

    @Test
    fun `never drops below one minute`() {
        val s = settings(reduction = 3)
        assertEquals(1, alarm.copy(snoozeCount = 3).nextSnoozeMinutes(s))
        assertEquals(1, alarm.copy(snoozeCount = 100).nextSnoozeMinutes(s))
    }

    @Test
    fun `per-alarm snooze length is the base`() {
        val custom = alarm.copy(snoozeMinutes = 5, snoozeCount = 1)
        assertEquals(3, custom.nextSnoozeMinutes(settings(reduction = 2)))
    }

    @Test
    fun `a base shorter than the minimum is left alone`() {
        assertEquals(0, alarm.copy(snoozeMinutes = 0, snoozeCount = 2).nextSnoozeMinutes(settings(reduction = 1)))
    }
}
