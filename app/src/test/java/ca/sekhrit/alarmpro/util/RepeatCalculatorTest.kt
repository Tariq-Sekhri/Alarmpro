package ca.sekhrit.alarmpro.util

import ca.sekhrit.alarmpro.data.Alarm
import ca.sekhrit.alarmpro.data.RepeatSchedule
import ca.sekhrit.alarmpro.data.RepeatType
import ca.sekhrit.alarmpro.testutil.TestStrings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale

class RepeatCalculatorTest {
    @Before
    fun useEnglishTexts() = TestStrings.install()

    @After
    fun resetTexts() = TestStrings.uninstall()

    @Test
    fun `one-time alarm uses its saved scheduled date`() {
        val scheduledDate = LocalDate.of(2026, 9, 21)
        val alarm = Alarm(
            time = LocalTime.of(9, 0),
            repeat = RepeatSchedule(type = RepeatType.ONCE, anchorEpochDay = scheduledDate.toEpochDay())
        )

        assertEquals(
            scheduledDate,
            RepeatCalculator.nextTriggerDate(alarm, LocalDate.of(2026, 9, 20), LocalTime.NOON)
        )
        // The weekday abbreviation follows the default locale (de: "MO."), so pin it.
        val previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            assertEquals(
                "09-21: MON",
                RepeatCalculator.alarmCardRepeatLine(alarm, LocalDateTime.of(2026, 9, 20, 12, 0))
            )
        } finally {
            Locale.setDefault(previousLocale)
        }
    }
}
