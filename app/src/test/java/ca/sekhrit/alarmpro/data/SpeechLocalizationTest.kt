package ca.sekhrit.alarmpro.data

import ca.sekhrit.alarmpro.testutil.TestStrings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class SpeechLocalizationTest {
    @After
    fun resetTexts() = TestStrings.uninstall()

    @Test
    fun `missing or english default templates follow the language`() {
        assertEquals("de", resolveSpeechTemplate(null, "en", "de"))
        assertEquals("de", resolveSpeechTemplate("en", "en", "de"))
        assertEquals("de", resolveSpeechTemplate("  ", "en", "de"))
    }

    @Test
    fun `customized templates are kept`() {
        assertEquals("my text", resolveSpeechTemplate("my text", "en", "de"))
    }

    @Test
    fun `blank is kept only when allowed`() {
        assertEquals("", resolveSpeechTemplate("", "en", "de", allowBlank = true))
        assertEquals("de", resolveSpeechTemplate("", "en", "de"))
    }

    @Test
    fun `spoken durations in english`() {
        TestStrings.install()
        assertEquals("1 hour and 1 minute", formatDurationForSpeech(3_660))
        assertEquals("2 hours", formatDurationForSpeech(7_200))
        assertEquals("1 second", formatDurationForSpeech(1))
        assertEquals("45 seconds", formatDurationForSpeech(45))
    }

    @Test
    fun `spoken durations in german`() {
        TestStrings.install("values-de", Locale.GERMAN)
        assertEquals("1 Stunde und 1 Minute", formatDurationForSpeech(3_660))
        assertEquals("2 Stunden", formatDurationForSpeech(7_200))
        assertEquals("1 Sekunde", formatDurationForSpeech(1))
        assertEquals("45 Sekunden", formatDurationForSpeech(45))
    }

    @Test
    fun `labels follow the language`() {
        TestStrings.install()
        assertEquals("Normal (~150 WPM)", SpeechRate.NORMAL.label)
        assertEquals("1 hour before", upcomingAlarmLeadLabel(60))
        assertEquals("45 minutes before", upcomingAlarmLeadLabel(45))
        assertEquals("Time of day", AlarmSortMode.TIME_OF_DAY.label)

        TestStrings.install("values-de", Locale.GERMAN)
        assertEquals("Normal (~150 Wörter/Min.)", SpeechRate.NORMAL.label)
        assertEquals("1 Stunde vorher", upcomingAlarmLeadLabel(60))
        assertEquals("45 Minuten vorher", upcomingAlarmLeadLabel(45))
        assertEquals("Tageszeit", AlarmSortMode.TIME_OF_DAY.label)
    }
}
