package ca.sekhrit.alarmpro.util

import ca.sekhrit.alarmpro.data.Alarm
import ca.sekhrit.alarmpro.data.AlarmGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

class AlarmGroupingTest {
    private val fixedNow = LocalDateTime.of(2026, 11, 29, 8, 0)

    @Test
    fun `active list excludes archived alarms and archived-only groups`() {
        val activeGroup = AlarmGroup(id = "g-active", label = "Morning")
        val archivedOnlyGroup = AlarmGroup(id = "g-archived", label = "Vacation")
        val alarms = listOf(
            Alarm(id = "a1", time = LocalTime.of(6, 30), groupId = activeGroup.id),
            Alarm(id = "a2", time = LocalTime.of(6, 45), groupId = activeGroup.id, isArchived = true, archivedAtEpochMillis = 100L),
            Alarm(id = "a3", time = LocalTime.of(9, 0), groupId = archivedOnlyGroup.id, isArchived = true, archivedAtEpochMillis = 200L),
            Alarm(id = "a4", time = LocalTime.of(10, 0), isArchived = true, archivedAtEpochMillis = 300L),
            Alarm(id = "a5", time = LocalTime.of(11, 0))
        )

        val entries = AlarmGrouping.buildListEntries(
            alarms = alarms,
            groups = listOf(activeGroup, archivedOnlyGroup),
            now = fixedNow,
            sortByNextTrigger = false
        )

        val headers = entries.filterIsInstance<AlarmGrouping.ListEntry.GroupHeader>()
        assertEquals(1, headers.size)
        assertEquals(activeGroup.id, headers.single().group.id)
        assertEquals(listOf("a1"), headers.single().alarms.map { it.id })

        val rows = entries.filterIsInstance<AlarmGrouping.ListEntry.AlarmRow>()
        assertEquals(listOf("a1", "a5"), rows.map { it.alarm.id })
    }

    @Test
    fun `archived list keeps archived groups together newest first and respects local collapse`() {
        val olderGroup = AlarmGroup(id = "g-old", label = "Old routine", isCollapsed = true)
        val newerGroup = AlarmGroup(id = "g-new", label = "New routine", isCollapsed = false)
        val alarms = listOf(
            Alarm(id = "active", time = LocalTime.of(5, 0), isArchived = false),
            Alarm(id = "old-late", time = LocalTime.of(8, 30), groupId = olderGroup.id, isArchived = true, archivedAtEpochMillis = 100L),
            Alarm(id = "old-early", time = LocalTime.of(7, 15), groupId = olderGroup.id, isArchived = true, archivedAtEpochMillis = 100L),
            Alarm(id = "solo-mid", time = LocalTime.of(9, 0), isArchived = true, archivedAtEpochMillis = 200L),
            Alarm(id = "new-second", time = LocalTime.of(6, 30), groupId = newerGroup.id, isArchived = true, archivedAtEpochMillis = 300L),
            Alarm(id = "new-first", time = LocalTime.of(6, 0), groupId = newerGroup.id, isArchived = true, archivedAtEpochMillis = 300L),
            Alarm(id = "orphan", time = LocalTime.of(12, 0), groupId = "missing-group", isArchived = true, archivedAtEpochMillis = 50L)
        )

        val expanded = AlarmGrouping.buildArchivedListEntries(
            alarms = alarms,
            groups = listOf(olderGroup, newerGroup)
        )

        assertEquals(8, expanded.size)
        val firstHeader = expanded[0] as AlarmGrouping.ListEntry.GroupHeader
        assertEquals(newerGroup.id, firstHeader.group.id)
        assertFalse(firstHeader.group.isCollapsed)
        assertEquals(listOf("new-first", "new-second"), firstHeader.alarms.map { it.id })
        assertEquals("new-first", (expanded[1] as AlarmGrouping.ListEntry.AlarmRow).alarm.id)
        assertEquals(1, (expanded[1] as AlarmGrouping.ListEntry.AlarmRow).indexInGroup)
        assertEquals("new-second", (expanded[2] as AlarmGrouping.ListEntry.AlarmRow).alarm.id)
        assertEquals(2, (expanded[2] as AlarmGrouping.ListEntry.AlarmRow).indexInGroup)

        assertEquals("solo-mid", (expanded[3] as AlarmGrouping.ListEntry.AlarmRow).alarm.id)

        val secondHeader = expanded[4] as AlarmGrouping.ListEntry.GroupHeader
        assertEquals(olderGroup.id, secondHeader.group.id)
        assertFalse("Local archive expansion should ignore AlarmGroup.isCollapsed", secondHeader.group.isCollapsed)
        assertEquals(listOf("old-early", "old-late"), secondHeader.alarms.map { it.id })
        assertEquals("old-early", (expanded[5] as AlarmGrouping.ListEntry.AlarmRow).alarm.id)
        assertEquals("old-late", (expanded[6] as AlarmGrouping.ListEntry.AlarmRow).alarm.id)

        val orphanRow = expanded[7] as AlarmGrouping.ListEntry.AlarmRow
        assertEquals("orphan", orphanRow.alarm.id)
        assertEquals(null, orphanRow.group)

        val collapsed = AlarmGrouping.buildArchivedListEntries(
            alarms = alarms,
            groups = listOf(olderGroup, newerGroup),
            collapsedGroupIds = setOf(newerGroup.id)
        )
        assertEquals(6, collapsed.size)
        assertTrue((collapsed[0] as AlarmGrouping.ListEntry.GroupHeader).group.isCollapsed)
        assertEquals("solo-mid", (collapsed[1] as AlarmGrouping.ListEntry.AlarmRow).alarm.id)
    }
}
