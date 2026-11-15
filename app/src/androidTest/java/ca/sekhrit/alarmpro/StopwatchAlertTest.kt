package ca.sekhrit.alarmpro

import android.app.Application
import android.app.NotificationManager
import android.os.SystemClock
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import ca.sekhrit.alarmpro.viewmodel.StopwatchViewModel
import ca.sekhrit.alarmpro.data.StopwatchStateRepository
import org.junit.Assert.*
import org.junit.Test

class StopwatchAlertTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val manager = context.getSystemService(NotificationManager::class.java)

    private fun runAlertTest(clearUi: Boolean) {
        val store = ViewModelStore()
        lateinit var model: StopwatchViewModel
        instrumentation.runOnMainSync {
            model = ViewModelProvider(store, ViewModelProvider.AndroidViewModelFactory(
                context.applicationContext as Application))[StopwatchViewModel::class.java]
            model.bindToSession("qa-alert")
            model.reset()
            model.addMarkAtSeconds(3)
            model.start()
            if (clearUi) store.clear()
        }
        try {
            // Android clamps short AlarmManager wakeups to a minimum of 5 seconds.
            SystemClock.sleep(8_000)
            val alert = manager.activeNotifications.firstOrNull {
                it.notification.extras.getString("android.title") == "Stopwatch alert"
            }
            assertNotNull("A 3 second alert must fire even after the UI is destroyed", alert)
            val channel = manager.getNotificationChannel(alert!!.notification.channelId)
            assertNotNull("Stopwatch alerts must use an audible channel", channel.sound)
        } finally {
            instrumentation.runOnMainSync {
                if (clearUi) {
                    model = ViewModelProvider(store, ViewModelProvider.AndroidViewModelFactory(
                        context.applicationContext as Application))[StopwatchViewModel::class.java]
                    model.bindToSession("qa-alert")
                }
                model.reset()
                store.clear()
            }
        }
    }

    @Test fun foregroundAlertIsAudible() = runAlertTest(false)
    @Test fun alertSurvivesUiDestruction() = runAlertTest(true)

    @Test fun pausedAlertResumesAndResetCancelsIt() {
        val store = ViewModelStore()
        lateinit var model: StopwatchViewModel
        instrumentation.runOnMainSync {
            model = ViewModelProvider(store, ViewModelProvider.AndroidViewModelFactory(
                context.applicationContext as Application))[StopwatchViewModel::class.java]
            model.bindToSession("qa-pause")
            model.reset()
            model.addMarkAtSeconds(3)
            model.start()
            model.startPause()
        }
        try {
            SystemClock.sleep(6_000)
            assertFalse(manager.activeNotifications.any { it.notification.extras.getString("android.title") == "Stopwatch alert" })
            assertFalse(StopwatchStateRepository(context).loadMarks("qa-pause").single().triggered)
            instrumentation.runOnMainSync { model.start() }
            SystemClock.sleep(8_000)
            assertTrue(StopwatchStateRepository(context).loadMarks("qa-pause").single().triggered)
            instrumentation.runOnMainSync {
                model.reset()
                model.addMarkAtSeconds(2)
                model.start()
                model.reset()
            }
            SystemClock.sleep(6_000)
            assertTrue(StopwatchStateRepository(context).loadMarks("qa-pause").isEmpty())
            assertFalse(manager.activeNotifications.any { it.notification.extras.getString("android.title") == "Stopwatch alert" })
        } finally {
            instrumentation.runOnMainSync { model.reset(); store.clear() }
        }
    }
}
