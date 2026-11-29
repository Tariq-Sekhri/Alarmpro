package ca.sekhrit.alarmpro.util

import ca.sekhrit.alarmpro.data.Alarm
import ca.sekhrit.alarmpro.data.AlarmGroup
import java.time.LocalDateTime

object AlarmGrouping {
    fun effectiveLabel(alarm: Alarm, group: AlarmGroup?, indexInGroup: Int?): String {
        if (alarm.label.isNotBlank()) return alarm.label
        if (group != null && indexInGroup != null) return "${group.label} $indexInGroup"
        return ""
    }

    fun membersOf(groupId: String, alarms: List<Alarm>): List<Alarm> =
        alarms
            .filter { it.groupId == groupId }
            .sortedBy { it.time.toSecondOfDay() }

    fun indexInGroup(alarm: Alarm, groupAlarms: List<Alarm>): Int? {
        if (alarm.groupId == null) return null
        val sorted = groupAlarms.sortedBy { it.time.toSecondOfDay() }
        val index = sorted.indexOfFirst { it.id == alarm.id }
        return if (index < 0) null else index + 1
    }

    fun groupAllEnabled(alarms: List<Alarm>): Boolean = alarms.isNotEmpty() && alarms.all { it.isEnabled }

    fun groupAnyEnabled(alarms: List<Alarm>): Boolean = alarms.any { it.isEnabled }

    fun groupSkipSummary(alarms: List<Alarm>, now: LocalDateTime = LocalDateTime.now()): Int =
        alarms.count { RepeatCalculator.hasSkipScheduled(it, now) }

    sealed interface ListEntry {
        data class GroupHeader(
            val group: AlarmGroup,
            val alarms: List<Alarm>,
            val allEnabled: Boolean,
            val skipScheduledCount: Int
        ) : ListEntry

        data class AlarmRow(
            val alarm: Alarm,
            val group: AlarmGroup?,
            val indexInGroup: Int?
        ) : ListEntry
    }

    private sealed interface ListSection {
        val sortKey: Long

        data class GroupSection(
            val group: AlarmGroup,
            val members: List<Alarm>,
            override val sortKey: Long
        ) : ListSection

        data class UngroupedAlarm(
            val alarm: Alarm,
            override val sortKey: Long
        ) : ListSection
    }

    fun buildListEntries(
        alarms: List<Alarm>,
        groups: List<AlarmGroup>,
        now: LocalDateTime = LocalDateTime.now(),
        sortByNextTrigger: Boolean = true,
        activeAlarmsFirst: Boolean = false
    ): List<ListEntry> {
        val activeAlarms = alarms.filterNot { it.isArchived }
        val knownGroupIds = groups.map { it.id }.toSet()
        val groupedIds = activeAlarms.mapNotNull { it.groupId }.filter { it in knownGroupIds }.toSet()
        val sections = mutableListOf<ListSection>()

        groups
            .filter { it.id in groupedIds }
            .forEach { group ->
                val labelMembers = membersOf(group.id, activeAlarms)
                if (labelMembers.isEmpty()) return@forEach
                val displayMembers = sortAlarms(
                    labelMembers,
                    now,
                    sortByNextTrigger,
                    activeAlarmsFirst
                )
                sections += ListSection.GroupSection(
                    group = group,
                    members = displayMembers,
                    sortKey = sectionSortKey(
                        labelMembers,
                        now,
                        sortByNextTrigger,
                        activeAlarmsFirst
                    )
                )
            }

        activeAlarms
            .filter { it.groupId == null || it.groupId !in knownGroupIds }
            .forEach { alarm ->
                sections += ListSection.UngroupedAlarm(
                    alarm = alarm,
                    sortKey = alarmSortKey(alarm, now, sortByNextTrigger, activeAlarmsFirst)
                )
            }

        val entries = mutableListOf<ListEntry>()
        sections.sortedBy { it.sortKey }.forEach { section ->
            when (section) {
                is ListSection.GroupSection -> {
                    val labelMembers = membersOf(section.group.id, activeAlarms)
                    entries += ListEntry.GroupHeader(
                        group = section.group,
                        alarms = labelMembers,
                        allEnabled = groupAllEnabled(labelMembers),
                        skipScheduledCount = groupSkipSummary(labelMembers, now)
                    )
                    if (!section.group.isCollapsed) {
                        section.members.forEach { alarm ->
                            entries += ListEntry.AlarmRow(
                                alarm = alarm,
                                group = section.group,
                                indexInGroup = indexInGroup(alarm, labelMembers)
                            )
                        }
                    }
                }
                is ListSection.UngroupedAlarm -> {
                    entries += ListEntry.AlarmRow(
                        alarm = section.alarm,
                        group = null,
                        indexInGroup = null
                    )
                }
            }
        }

        return entries
    }

    private sealed interface ArchivedSection {
        val archivedAtEpochMillis: Long
        val earliestTimeOfDay: Int

        data class GroupSection(
            val group: AlarmGroup,
            val members: List<Alarm>,
            override val archivedAtEpochMillis: Long,
            override val earliestTimeOfDay: Int
        ) : ArchivedSection

        data class UngroupedAlarm(
            val alarm: Alarm,
            override val archivedAtEpochMillis: Long,
            override val earliestTimeOfDay: Int
        ) : ArchivedSection
    }

    fun buildArchivedListEntries(
        alarms: List<Alarm>,
        groups: List<AlarmGroup>,
        collapsedGroupIds: Set<String> = emptySet()
    ): List<ListEntry> {
        val archivedAlarms = alarms.filter { it.isArchived }
        if (archivedAlarms.isEmpty()) return emptyList()

        val knownGroupIds = groups.map { it.id }.toSet()
        val groupedIds = archivedAlarms.mapNotNull { it.groupId }.filter { it in knownGroupIds }.toSet()
        val sections = mutableListOf<ArchivedSection>()

        groups
            .filter { it.id in groupedIds }
            .forEach { group ->
                val members = membersOf(group.id, archivedAlarms)
                if (members.isEmpty()) return@forEach
                sections += ArchivedSection.GroupSection(
                    group = group,
                    members = members,
                    archivedAtEpochMillis = members.maxOf { it.archivedAtEpochMillis ?: 0L },
                    earliestTimeOfDay = members.minOf { it.time.toSecondOfDay() }
                )
            }

        archivedAlarms
            .filter { it.groupId == null || it.groupId !in knownGroupIds }
            .sortedBy { it.time.toSecondOfDay() }
            .forEach { alarm ->
                sections += ArchivedSection.UngroupedAlarm(
                    alarm = alarm,
                    archivedAtEpochMillis = alarm.archivedAtEpochMillis ?: 0L,
                    earliestTimeOfDay = alarm.time.toSecondOfDay()
                )
            }

        val entries = mutableListOf<ListEntry>()
        sections
            .sortedWith(
                compareByDescending<ArchivedSection> { it.archivedAtEpochMillis }
                    .thenBy { it.earliestTimeOfDay }
            )
            .forEach { section ->
                when (section) {
                    is ArchivedSection.GroupSection -> {
                        val isCollapsed = section.group.id in collapsedGroupIds
                        entries += ListEntry.GroupHeader(
                            group = section.group.copy(isCollapsed = isCollapsed),
                            alarms = section.members,
                            allEnabled = false,
                            skipScheduledCount = 0
                        )
                        if (!isCollapsed) {
                            section.members.forEach { alarm ->
                                entries += ListEntry.AlarmRow(
                                    alarm = alarm,
                                    group = section.group,
                                    indexInGroup = indexInGroup(alarm, section.members)
                                )
                            }
                        }
                    }
                    is ArchivedSection.UngroupedAlarm -> {
                        entries += ListEntry.AlarmRow(
                            alarm = section.alarm,
                            group = null,
                            indexInGroup = null
                        )
                    }
                }
            }

        return entries
    }

    private fun sortAlarms(
        alarms: List<Alarm>,
        now: LocalDateTime,
        sortByNextTrigger: Boolean,
        activeAlarmsFirst: Boolean
    ): List<Alarm> {
        val timeComparator = compareBy<Alarm> {
            if (sortByNextTrigger) {
                RepeatCalculator.nextTriggerMillis(it, now)
            } else {
                it.time.toSecondOfDay().toLong()
            }
        }
        return alarms.sortedWith(
            if (activeAlarmsFirst) {
                compareBy<Alarm> { !it.isEnabled }.then(timeComparator)
            } else {
                timeComparator
            }
        )
    }

    private fun alarmSortKey(
        alarm: Alarm,
        now: LocalDateTime,
        sortByNextTrigger: Boolean,
        activeAlarmsFirst: Boolean
    ): Long {
        if (activeAlarmsFirst && !alarm.isEnabled) return Long.MAX_VALUE
        return if (sortByNextTrigger) {
            RepeatCalculator.nextTriggerMillis(alarm, now)
        } else {
            alarm.time.toSecondOfDay().toLong()
        }
    }

    private fun sectionSortKey(
        members: List<Alarm>,
        now: LocalDateTime,
        sortByNextTrigger: Boolean,
        activeAlarmsFirst: Boolean
    ): Long {
        val sortableMembers = if (activeAlarmsFirst) members.filter { it.isEnabled } else members
        if (sortableMembers.isEmpty()) return Long.MAX_VALUE
        return if (sortByNextTrigger) {
            sortableMembers.minOf { RepeatCalculator.nextTriggerMillis(it, now) }
        } else {
            sortableMembers.minOf { it.time.toSecondOfDay().toLong() }
        }
    }
}
