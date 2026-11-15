package ca.sekhrit.alarmpro

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import ca.sekhrit.alarmpro.data.*
import ca.sekhrit.alarmpro.receiver.AlarmScheduler
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

/** UI Automator accessibility actions avoid Espresso's incompatibility with API 37. */
class AlarmSkipUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun find(node: AccessibilityNodeInfo?, label: String): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.text?.toString() == label || node.contentDescription?.toString() == label) return node
        for (index in 0 until node.childCount) find(node.getChild(index), label)?.let { return it }
        return null
    }

    private fun click(label: String) {
        val deadline = SystemClock.elapsedRealtime() + 10_000
        while (SystemClock.elapsedRealtime() < deadline) {
            var node = find(instrumentation.uiAutomation.rootInActiveWindow, label)
            while (node != null && !node.isClickable) node = node.parent
            if (node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return
            SystemClock.sleep(200)
        }
        fail("Could not click $label in the actual app UI")
    }

    @Test fun oneTimeAlarmDoesNotRingAfterTappingSkip() {
        val repository = AlarmRepository(context)
        val scheduler = AlarmScheduler(context)
        val previous = repository.loadAlarms()
        val groupRepository = AlarmGroupRepository(context)
        val previousGroups = groupRepository.loadGroups()
        var target = LocalDateTime.now().plusMinutes(1).withSecond(0).withNano(0)
        if (target.isBefore(LocalDateTime.now().plusSeconds(15))) target = target.plusMinutes(1)
        val triggerAt = target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val alarm = Alarm(id = "qa-skip-ui", label = "Skip UI check", time = target.toLocalTime(),
            repeat = RepeatSchedule(type = RepeatType.ONCE, anchorEpochDay = target.toLocalDate().toEpochDay()))
        var scenario: ActivityScenario<MainActivity>? = null
        try {
            previous.forEach { scheduler.cancel(it) }
            repository.saveAlarms(listOf(alarm))
            scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_TARGET_TAB, "alarm")
            })
            click("Alarm options")
            click("Skip next time")
            SystemClock.sleep(500)
            assertFalse(repository.loadAlarms().single().isEnabled)
            assertNull(context.getSystemService(AlarmManager::class.java).nextAlarmClock)
            val file = File(context.getExternalFilesDir(null), "alarm-skip-verified.png")
            instrumentation.uiAutomation.takeScreenshot().let { bitmap ->
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
            }
            // Cross the actual scheduled minute, rather than just checking saved state.
            while (System.currentTimeMillis() < triggerAt + 3_000) SystemClock.sleep(500)
            assertFalse(context.getSystemService(NotificationManager::class.java).activeNotifications.any {
                it.notification.category == android.app.Notification.CATEGORY_ALARM
            })
            assertNotNull("The alarm list must remain visible after the skipped time",
                find(instrumentation.uiAutomation.rootInActiveWindow, "Skip UI check"))
        } finally {
            scenario?.close()
            scheduler.cancel(alarm)
            repository.saveAlarms(previous)
            groupRepository.saveGroups(previousGroups)
            previous.filter { it.isEnabled }.forEach { scheduler.schedule(it) }
            val prefs = context.getSharedPreferences("alarmpro_prefs", 0)
            prefs.edit().putString("alarms", prefs.getString("alarms", "[]")).commit()
        }
    }
}
