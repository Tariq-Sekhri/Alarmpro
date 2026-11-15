package ca.sekhrit.alarmpro

import android.app.AlarmManager
import android.app.Application
import androidx.test.platform.app.InstrumentationRegistry
import ca.sekhrit.alarmpro.data.*
import ca.sekhrit.alarmpro.domain.AlarmActions
import ca.sekhrit.alarmpro.receiver.AlarmScheduler
import ca.sekhrit.alarmpro.viewmodel.AlarmViewModel
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class AlarmSkipTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val repository = AlarmRepository(context)
    private val scheduler = AlarmScheduler(context)
    private val alarms = context.getSystemService(AlarmManager::class.java)

    private fun fixture(type: RepeatType, groupId: String? = null, block: (AlarmViewModel, Alarm) -> Unit) {
        val previous = repository.loadAlarms()
        val groups = AlarmGroupRepository(context)
        val previousGroups = groups.loadGroups()
        val time = LocalTime.now().plusMinutes(2).withSecond(0).withNano(0)
        val alarm = Alarm(id = "qa-skip", time = time, label = "Skip regression", groupId = groupId,
            repeat = RepeatSchedule(type = type,
                anchorEpochDay = LocalDate.now().plusDays(if (time.isBefore(LocalTime.now())) 1 else 0).toEpochDay()))
        try {
            previous.forEach { scheduler.cancel(it) }
            repository.saveAlarms(listOf(alarm))
            instrumentation.runOnMainSync {
                val model = AlarmViewModel(context.applicationContext as Application)
                block(model, alarm)
            }
        } finally {
            scheduler.cancel(alarm)
            repository.saveAlarms(previous)
            groups.saveGroups(previousGroups)
            previous.filter { it.isEnabled }.forEach { scheduler.schedule(it) }
            // Instrumentation force-stops the process on completion; flush restored preferences.
            val prefs = context.getSharedPreferences("alarmpro_prefs", 0)
            prefs.edit().putString("alarms", prefs.getString("alarms", "[]")).commit()
        }
    }

    @Test fun skippingOneTimeAlarmCancelsItsOnlyOccurrence() = fixture(RepeatType.ONCE) { model, alarm ->
        val original = alarms.nextAlarmClock!!.triggerTime
        model.skipNextAlarm(alarm)
        assertFalse("Skipping the only occurrence must disable the alarm",
            repository.loadAlarms().single().isEnabled)
        assertTrue("The skipped time must no longer be registered with Android",
            alarms.nextAlarmClock?.triggerTime != original)
    }

    @Test fun skippingRepeatingAlarmMovesItAndCanBeUndone() = fixture(RepeatType.DAILY) { model, alarm ->
        val original = alarms.nextAlarmClock!!.triggerTime
        model.skipNextAlarm(alarm)
        assertTrue(alarms.nextAlarmClock!!.triggerTime > original + 23 * 3_600_000L)
        model.skipNextAlarm(repository.loadAlarms().single())
        assertEquals(original, alarms.nextAlarmClock!!.triggerTime)
    }

    @Test fun selectionSkipCancelsOneTimeAlarm() = fixture(RepeatType.ONCE) { model, alarm ->
        model.skipNextAlarms(setOf(alarm.id))
        assertFalse(repository.loadAlarms().single().isEnabled)
        assertNull(alarms.nextAlarmClock)
    }

    @Test fun groupSkipCancelsOneTimeAlarm() = fixture(RepeatType.ONCE, "qa-skip-group") { model, _ ->
        model.skipNextGroup("qa-skip-group")
        assertFalse(repository.loadAlarms().single().isEnabled)
        assertNull(alarms.nextAlarmClock)
    }

    @Test fun skippingSnoozedAlarmClearsSnooze() = fixture(RepeatType.DAILY) { model, alarm ->
        val snoozed = alarm.copy(snoozedUntilEpochMillis = System.currentTimeMillis() + 60_000)
        repository.saveAlarms(listOf(snoozed))
        model.refreshFromStorage()
        scheduler.scheduleSnooze(snoozed, 1)
        model.skipNextAlarm(snoozed)
        assertNull("Skip must not leave an active snooze", repository.loadAlarms().single().snoozedUntilEpochMillis)
        assertTrue(alarms.nextAlarmClock!!.triggerTime > System.currentTimeMillis() + 23 * 3_600_000L)
    }

    @Test fun notificationSkipCancelsSnoozeWakeupToo() = fixture(RepeatType.DAILY) { _, alarm ->
        val snoozed = alarm.copy(snoozedUntilEpochMillis = System.currentTimeMillis() + 60_000)
        repository.saveAlarms(listOf(snoozed))
        scheduler.scheduleSnooze(snoozed, 1)
        AlarmActions.skipNext(context, alarm.id)
        assertNull(repository.loadAlarms().single().snoozedUntilEpochMillis)
        assertTrue("The old snooze wakeup must be cancelled",
            alarms.nextAlarmClock!!.triggerTime > System.currentTimeMillis() + 23 * 3_600_000L)
    }
}
