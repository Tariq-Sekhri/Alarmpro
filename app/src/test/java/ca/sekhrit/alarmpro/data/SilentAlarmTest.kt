package ca.sekhrit.alarmpro.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class SilentAlarmTest {
    @Test
    fun `default alarm is not silent and has no auto-off`() {
        val alarm = Alarm(time = LocalTime.of(22, 30))

        assertFalse(alarm.silent)
        assertNull(alarm.autoOffMinutes)
        assertNull(alarm.effectiveAutoOffMinutes())
    }

    @Test
    fun `silent alarm disallows snooze even when enabled`() {
        val settings = AppSettings(defaultSnoozeEnabled = true)
        val silentAlarm = Alarm(
            time = LocalTime.of(22, 30),
            silent = true,
            snoozeEnabled = true
        )

        assertFalse(silentAlarm.isSnoozeAllowed(settings))
    }

    @Test
    fun `normal alarm obeys snoozeEnabled and defaultSnoozeEnabled`() {
        val alarmEnabled = Alarm(time = LocalTime.of(7, 0), snoozeEnabled = true)
        val alarmDisabled = Alarm(time = LocalTime.of(7, 0), snoozeEnabled = false)

        assertTrue(alarmEnabled.isSnoozeAllowed(AppSettings(defaultSnoozeEnabled = true)))
        assertFalse(alarmEnabled.isSnoozeAllowed(AppSettings(defaultSnoozeEnabled = false)))
        assertFalse(alarmDisabled.isSnoozeAllowed(AppSettings(defaultSnoozeEnabled = true)))
    }

    @Test
    fun `effectiveAutoOffMinutes resolves explicit defaults and invalid values`() {
        val silentDefault = Alarm(time = LocalTime.of(22, 30), silent = true, autoOffMinutes = null)
        val silentZero = Alarm(time = LocalTime.of(22, 30), silent = true, autoOffMinutes = 0)
        val silentNegative = Alarm(time = LocalTime.of(22, 30), silent = true, autoOffMinutes = -3)
        val silentCustom = Alarm(time = LocalTime.of(22, 30), silent = true, autoOffMinutes = 12)
        val normalCustom = Alarm(time = LocalTime.of(7, 0), silent = false, autoOffMinutes = 8)
        val normalZero = Alarm(time = LocalTime.of(7, 0), silent = false, autoOffMinutes = 0)
        val normalNegative = Alarm(time = LocalTime.of(7, 0), silent = false, autoOffMinutes = -1)

        assertEquals(DEFAULT_SILENT_AUTO_OFF_MINUTES, silentDefault.effectiveAutoOffMinutes())
        assertEquals(5, silentDefault.effectiveAutoOffMinutes())
        assertEquals(DEFAULT_SILENT_AUTO_OFF_MINUTES, silentZero.effectiveAutoOffMinutes())
        assertEquals(DEFAULT_SILENT_AUTO_OFF_MINUTES, silentNegative.effectiveAutoOffMinutes())
        assertEquals(12, silentCustom.effectiveAutoOffMinutes())
        assertEquals(8, normalCustom.effectiveAutoOffMinutes())
        assertNull(normalZero.effectiveAutoOffMinutes())
        assertNull(normalNegative.effectiveAutoOffMinutes())
    }
}
