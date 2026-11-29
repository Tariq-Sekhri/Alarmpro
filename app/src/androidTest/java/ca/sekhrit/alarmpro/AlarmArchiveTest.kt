package ca.sekhrit.alarmpro

import android.app.AlarmManager
import android.app.Application
import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import ca.sekhrit.alarmpro.data.Alarm
import ca.sekhrit.alarmpro.data.AlarmGroup
import ca.sekhrit.alarmpro.data.AlarmGroupRepository
import ca.sekhrit.alarmpro.data.AlarmRepository
import ca.sekhrit.alarmpro.data.RepeatSchedule
import ca.sekhrit.alarmpro.data.RepeatType
import ca.sekhrit.alarmpro.receiver.AlarmScheduler
import ca.sekhrit.alarmpro.util.AlarmGrouping
import ca.sekhrit.alarmpro.viewmodel.AlarmViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class AlarmArchiveTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val repository = AlarmRepository(context)
    private val groupRepository = AlarmGroupRepository(context)
    private val scheduler = AlarmScheduler(context)
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    private fun withFixture(
        alarms: List<Alarm>,
        groups: List<AlarmGroup> = emptyList(),
        block: (AlarmViewModel) -> Unit
    ) {
        val previousAlarms = repository.loadAlarms()
        val previousGroups = groupRepository.loadGroups()
        try {
            previousAlarms.forEach { scheduler.cancel(it) }
            repository.saveAlarms(alarms)
            groupRepository.saveGroups(groups)
            instrumentation.runOnMainSync {
                val model = AlarmViewModel(context.applicationContext as Application)
                block(model)
            }
        } finally {
            alarms.forEach { scheduler.cancel(it) }
            repository.saveAlarms(previousAlarms)
            groupRepository.saveGroups(previousGroups)
            previousAlarms.filter { it.isEnabled && !it.isArchived }.forEach { scheduler.schedule(it) }
            val prefs = context.getSharedPreferences("alarmpro_prefs", 0)
            prefs.edit()
                .putString("alarms", prefs.getString("alarms", "[]"))
                .putString("alarm_groups", prefs.getString("alarm_groups", "[]"))
                .commit()
        }
    }

    private fun findNode(node: AccessibilityNodeInfo?, label: String): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.text?.toString() == label || node.contentDescription?.toString() == label) return node
        for (index in 0 until node.childCount) {
            findNode(node.getChild(index), label)?.let { return it }
        }
        return null
    }

    private fun waitUntil(timeoutMs: Long = 10_000, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            if (condition()) return
            SystemClock.sleep(150)
        }
        fail("Timed out waiting for UI condition")
    }

    private fun clickNode(label: String) {
        val deadline = SystemClock.elapsedRealtime() + 10_000
        while (SystemClock.elapsedRealtime() < deadline) {
            var node = findNode(instrumentation.uiAutomation.rootInActiveWindow, label)
            while (node != null && !node.isClickable) node = node.parent
            if (node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return
            SystemClock.sleep(150)
        }
        fail("Could not click $label")
    }

    private fun boundsOf(label: String): Rect {
        var found: AccessibilityNodeInfo? = null
        waitUntil {
            found = findNode(instrumentation.uiAutomation.rootInActiveWindow, label)
            found != null
        }
        return Rect().also { found!!.getBoundsInScreen(it) }
    }

    @Test
    fun archivingIndividualAlarmCancelsSchedulingAndUnarchivingRestoresDisabled() {
        val time = LocalTime.now().plusMinutes(3).withSecond(0).withNano(0)
        val alarm = Alarm(
            id = "qa-archive-single",
            time = time,
            label = "Single archive",
            isEnabled = true,
            repeat = RepeatSchedule(
                type = RepeatType.ONCE,
                anchorEpochDay = LocalDate.now().plusDays(if (time.isBefore(LocalTime.now())) 1 else 0).toEpochDay()
            )
        )
        withFixture(listOf(alarm)) { model ->
            assertNotNull(alarmManager.nextAlarmClock)

            model.archiveAlarm(alarm)

            val archived = repository.loadAlarms().single()
            assertTrue(archived.isArchived)
            assertNotNull(archived.archivedAtEpochMillis)
            assertFalse(archived.isEnabled)
            assertNull(alarmManager.nextAlarmClock)

            model.unarchiveAlarm(archived)

            val restored = repository.loadAlarms().single()
            assertFalse(restored.isArchived)
            assertNull(restored.archivedAtEpochMillis)
            assertFalse(restored.isEnabled)
            assertNull(alarmManager.nextAlarmClock)
        }
    }

    @Test
    fun archivingGroupKeepsMembersTogetherAndUnarchivingRestoresGroup() {
        val group = AlarmGroup(id = "qa-archive-group", label = "Morning Routine")
        val time1 = LocalTime.now().plusMinutes(4).withSecond(0).withNano(0)
        val time2 = LocalTime.now().plusMinutes(8).withSecond(0).withNano(0)
        val alarm1 = Alarm(
            id = "qa-archive-g1",
            time = time1,
            label = "Wake up",
            isEnabled = true,
            groupId = group.id,
            repeat = RepeatSchedule(type = RepeatType.DAILY)
        )
        val alarm2 = Alarm(
            id = "qa-archive-g2",
            time = time2,
            label = "Out of bed",
            isEnabled = true,
            groupId = group.id,
            repeat = RepeatSchedule(type = RepeatType.DAILY)
        )

        withFixture(listOf(alarm1, alarm2), listOf(group)) { model ->
            assertNotNull(alarmManager.nextAlarmClock)

            model.archiveGroup(group.id)

            val savedAlarms = repository.loadAlarms()
            assertTrue(savedAlarms.all { it.isArchived && !it.isEnabled && it.groupId == group.id })
            assertEquals(listOf(group.id), groupRepository.loadGroups().map { it.id })
            assertNull(alarmManager.nextAlarmClock)
            assertTrue(AlarmGrouping.buildListEntries(savedAlarms, groupRepository.loadGroups()).isEmpty())

            val archivedEntries = AlarmGrouping.buildArchivedListEntries(savedAlarms, groupRepository.loadGroups())
            assertEquals(3, archivedEntries.size)
            val header = archivedEntries[0] as AlarmGrouping.ListEntry.GroupHeader
            assertEquals(group.id, header.group.id)
            assertEquals(listOf("qa-archive-g1", "qa-archive-g2"), header.alarms.map { it.id })

            model.unarchiveGroup(group.id)

            val restoredAlarms = repository.loadAlarms()
            assertTrue(restoredAlarms.all { !it.isArchived && !it.isEnabled && it.groupId == group.id })
            val activeEntries = AlarmGrouping.buildListEntries(restoredAlarms, groupRepository.loadGroups())
            assertEquals(3, activeEntries.size)
            assertEquals(group.id, (activeEntries[0] as AlarmGrouping.ListEntry.GroupHeader).group.id)
        }
    }

    @Test
    fun deletingActiveGroupPreservesArchivedMemberUntilArchivedGroupDeleted() {
        val group = AlarmGroup(id = "qa-mixed-group", label = "Mixed Group")
        val activeMember = Alarm(
            id = "qa-mixed-active",
            time = LocalTime.of(7, 0),
            label = "Active member",
            isEnabled = false,
            groupId = group.id
        )
        val archivedMember = Alarm(
            id = "qa-mixed-archived",
            time = LocalTime.of(7, 15),
            label = "Archived member",
            isEnabled = false,
            groupId = group.id,
            isArchived = true,
            archivedAtEpochMillis = 500L
        )

        withFixture(listOf(activeMember, archivedMember), listOf(group)) { model ->
            model.deleteGroup(group.id)

            val remaining = repository.loadAlarms()
            assertEquals(listOf(archivedMember.id), remaining.map { it.id })
            assertEquals(listOf(group.id), groupRepository.loadGroups().map { it.id })

            model.deleteArchivedGroup(group.id)

            assertTrue(repository.loadAlarms().isEmpty())
            assertTrue(groupRepository.loadGroups().isEmpty())
        }
    }

    @Test
    fun archiveAndUnarchiveGroupAndIndividualAlarmThroughUi() {
        val previousAlarms = repository.loadAlarms()
        val previousGroups = groupRepository.loadGroups()
        val group = AlarmGroup(id = "qa-ui-group", label = "Work Prep")
        val groupAlarm1 = Alarm(
            id = "qa-ui-g1",
            time = LocalTime.of(7, 0),
            label = "Stretch",
            isEnabled = false,
            groupId = group.id
        )
        val groupAlarm2 = Alarm(
            id = "qa-ui-g2",
            time = LocalTime.of(7, 30),
            label = "Coffee",
            isEnabled = false,
            groupId = group.id
        )
        val soloAlarm = Alarm(
            id = "qa-ui-solo",
            time = LocalTime.of(9, 15),
            label = "Solo Check",
            isEnabled = false
        )

        var scenario: ActivityScenario<MainActivity>? = null
        try {
            previousAlarms.forEach { scheduler.cancel(it) }
            repository.saveAlarms(listOf(groupAlarm1, groupAlarm2, soloAlarm))
            groupRepository.saveGroups(listOf(group))

            scenario = ActivityScenario.launch(
                Intent(context, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_TARGET_TAB, "alarm")
                }
            )

            waitUntil {
                findNode(instrumentation.uiAutomation.rootInActiveWindow, "Work Prep") != null &&
                    findNode(instrumentation.uiAutomation.rootInActiveWindow, "Solo Check") != null
            }

            // Archive the group first so only the solo alarm remains on the main list.
            clickNode("Group options")
            clickNode("Archive group")
            waitUntil {
                findNode(instrumentation.uiAutomation.rootInActiveWindow, "Work Prep") == null &&
                    findNode(instrumentation.uiAutomation.rootInActiveWindow, "Stretch") == null
            }

            clickNode("Alarm options")
            clickNode("Archive")
            waitUntil {
                findNode(instrumentation.uiAutomation.rootInActiveWindow, "Solo Check") == null &&
                    findNode(instrumentation.uiAutomation.rootInActiveWindow, "Archived") != null
            }

            clickNode("Archived")
            waitUntil {
                findNode(instrumentation.uiAutomation.rootInActiveWindow, "Archived alarms") != null &&
                    findNode(instrumentation.uiAutomation.rootInActiveWindow, "Work Prep") != null &&
                    findNode(instrumentation.uiAutomation.rootInActiveWindow, "Stretch") != null &&
                    findNode(instrumentation.uiAutomation.rootInActiveWindow, "Coffee") != null &&
                    findNode(instrumentation.uiAutomation.rootInActiveWindow, "Solo Check") != null
            }

            val groupBounds = boundsOf("Work Prep")
            val member1Bounds = boundsOf("Stretch")
            val member2Bounds = boundsOf("Coffee")
            val soloBounds = boundsOf("Solo Check")
            assertTrue("Group members must stick together under their header", groupBounds.top < member1Bounds.top)
            assertTrue("Group members must stay ordered beneath their header", member1Bounds.top < member2Bounds.top)
            assertTrue("Solo alarm should not split the archived group", member2Bounds.bottom <= soloBounds.top || soloBounds.bottom <= groupBounds.top)

            clickNode("Unarchive group")
            waitUntil {
                findNode(instrumentation.uiAutomation.rootInActiveWindow, "Work Prep") == null &&
                    findNode(instrumentation.uiAutomation.rootInActiveWindow, "Solo Check") != null
            }

            clickNode("Unarchive alarm")
            waitUntil {
                findNode(instrumentation.uiAutomation.rootInActiveWindow, "No archived alarms") != null
            }

            clickNode("Back")
            waitUntil {
                findNode(instrumentation.uiAutomation.rootInActiveWindow, "Work Prep") != null &&
                    findNode(instrumentation.uiAutomation.rootInActiveWindow, "Stretch") != null &&
                    findNode(instrumentation.uiAutomation.rootInActiveWindow, "Coffee") != null &&
                    findNode(instrumentation.uiAutomation.rootInActiveWindow, "Solo Check") != null
            }
        } finally {
            scenario?.close()
            scheduler.cancel(groupAlarm1)
            scheduler.cancel(groupAlarm2)
            scheduler.cancel(soloAlarm)
            repository.saveAlarms(previousAlarms)
            groupRepository.saveGroups(previousGroups)
            previousAlarms.filter { it.isEnabled && !it.isArchived }.forEach { scheduler.schedule(it) }
            val prefs = context.getSharedPreferences("alarmpro_prefs", 0)
            prefs.edit()
                .putString("alarms", prefs.getString("alarms", "[]"))
                .putString("alarm_groups", prefs.getString("alarm_groups", "[]"))
                .commit()
        }
    }
}
