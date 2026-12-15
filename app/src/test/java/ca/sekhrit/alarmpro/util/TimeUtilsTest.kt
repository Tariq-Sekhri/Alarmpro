package ca.sekhrit.alarmpro.util

import ca.sekhrit.alarmpro.data.Alarm
import ca.sekhrit.alarmpro.testutil.TestStrings
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.LocalTime
import java.util.Locale

class TimeUtilsTest {
    @Before
    fun useEnglishTexts() = TestStrings.install()

    @After
    fun resetTexts() = TestStrings.uninstall()

    @Test
    fun `alarm edit countdown is translated to german`() {
        TestStrings.install("values-de", Locale.GERMAN)
        val minute = 60_000L
        assertEquals("in weniger als einer Minute", TimeUtils.formatAlarmEditCountdown(1_000L, 0L))
        assertEquals("in 1 Minute", TimeUtils.formatAlarmEditCountdown(minute, 0L))
        assertEquals("in 3 Stunden und 15 Minuten", TimeUtils.formatAlarmEditCountdown(195 * minute, 0L))
        assertEquals("in 2 Tagen und 4 Stunden", TimeUtils.formatAlarmEditCountdown((2 * 24 + 4) * 60 * minute, 0L))
    }

    @Test
    fun `stopwatch retains centiseconds after one hour`() {
        assertEquals("1:38:10.76", TimeUtils.formatStopwatch(5_890_760L))
    }

    @Test
    fun `alarm edit countdown uses minutes hours days and weeks`() {
        val minute = 60_000L
        assertEquals("in less than a minute", TimeUtils.formatAlarmEditCountdown(1_000L, 0L))
        assertEquals("in 45 minutes", TimeUtils.formatAlarmEditCountdown(45 * minute, 0L))
        assertEquals("in 3 hours", TimeUtils.formatAlarmEditCountdown(3 * 60 * minute, 0L))
        assertEquals("in 3 hours and 15 minutes", TimeUtils.formatAlarmEditCountdown(195 * minute, 0L))
        assertEquals("in 2 days and 4 hours", TimeUtils.formatAlarmEditCountdown((2 * 24 + 4) * 60 * minute, 0L))
        assertEquals(
            "in 1 week, 2 days and 3 hours",
            TimeUtils.formatAlarmEditCountdown(((7 + 2) * 24 + 3) * 60 * minute, 0L)
        )
    }

    @Test
    fun `nextAlarmHeader ignores archived alarms`() {
        val archivedEnabled = Alarm(
            time = LocalTime.of(6, 0),
            isEnabled = true,
            isArchived = true,
            archivedAtEpochMillis = 123L
        )
        assertNull(TimeUtils.nextAlarmHeader(listOf(archivedEnabled), use24Hour = false))
    }
}
