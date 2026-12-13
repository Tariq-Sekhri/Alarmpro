package ca.sekhrit.alarmpro.util

import ca.sekhrit.alarmpro.data.RepeatSchedule
import ca.sekhrit.alarmpro.data.RepeatType
import ca.sekhrit.alarmpro.testutil.TestStrings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class RepeatSummaryLocalizationTest {
    private val weekdays = RepeatSchedule(type = RepeatType.WEEKLY, daysOfWeek = setOf(1, 2, 3, 4, 5))
    private val everyTwoMonths = RepeatSchedule(type = RepeatType.INTERVAL_MONTHS, monthInterval = 2, dayOfMonth = 15)
    private val everyFiveWeeks = RepeatSchedule(type = RepeatType.INTERVAL_WEEKS, weekInterval = 5, daysOfWeek = setOf(1, 3))

    @After
    fun resetTexts() = TestStrings.uninstall()

    @Test
    fun `summaries in english`() {
        TestStrings.install()
        assertEquals("Weekdays", RepeatCalculator.summary(weekdays))
        assertEquals("Every 2 months · day 15", RepeatCalculator.summary(everyTwoMonths))
        assertEquals("Every 5 weeks · M W", RepeatCalculator.summary(everyFiveWeeks))
    }

    @Test
    fun `summaries in german`() {
        TestStrings.install("values-de", Locale.GERMAN)
        assertEquals("Werktage", RepeatCalculator.summary(weekdays))
        assertEquals("Alle 2 Monate · Tag 15", RepeatCalculator.summary(everyTwoMonths))
        assertEquals("Alle 5 Wochen · M M", RepeatCalculator.summary(everyFiveWeeks))
    }
}
