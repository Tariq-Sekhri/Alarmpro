package ca.sekhrit.alarmpro.viewmodel

import ca.sekhrit.alarmpro.data.archived
import ca.sekhrit.alarmpro.data.unarchived
import ca.sekhrit.alarmpro.data.withRepeatSchedule
import ca.sekhrit.alarmpro.data.withNextOccurrenceSkipped



import android.app.Application

import androidx.lifecycle.AndroidViewModel

import ca.sekhrit.alarmpro.data.Alarm

import ca.sekhrit.alarmpro.data.AlarmGroup

import ca.sekhrit.alarmpro.data.AlarmGroupRepository

import ca.sekhrit.alarmpro.data.AlarmRepository

import ca.sekhrit.alarmpro.data.AppSettings

import ca.sekhrit.alarmpro.data.RepeatSchedule

import ca.sekhrit.alarmpro.data.RepeatType

import ca.sekhrit.alarmpro.data.SettingsRepository

import ca.sekhrit.alarmpro.receiver.AlarmScheduler

import ca.sekhrit.alarmpro.receiver.NotificationHelper

import ca.sekhrit.alarmpro.util.RepeatCalculator

import ca.sekhrit.alarmpro.util.TimeUtils

import kotlinx.coroutines.flow.MutableStateFlow

import kotlinx.coroutines.flow.StateFlow

import kotlinx.coroutines.flow.asStateFlow

import java.time.LocalTime

import java.time.LocalDateTime
import java.time.LocalDate



class AlarmViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AlarmRepository(application)

    private val groupRepository = AlarmGroupRepository(application)

    private val settingsRepository = SettingsRepository(application)

    private val scheduler = AlarmScheduler(application)



    private val _alarms = MutableStateFlow(repository.loadAlarms())

    val alarms: StateFlow<List<Alarm>> = _alarms.asStateFlow()



    private val _groups = MutableStateFlow(groupRepository.loadGroups())

    val groups: StateFlow<List<AlarmGroup>> = _groups.asStateFlow()



    private val _settings = MutableStateFlow(settingsRepository.load())

    val settings: StateFlow<AppSettings> = _settings.asStateFlow()



    init {

        _alarms.value.filter { it.isEnabled && !it.isArchived }.forEach { scheduler.schedule(it) }

        cleanupEmptyGroups()

    }



    val sortedAlarms: List<Alarm>

        get() {

            val now = java.time.LocalDateTime.now()

            return _alarms.value.filterNot { it.isArchived }.sortedWith(

                compareBy<Alarm> { !it.isEnabled }

                    .thenBy { RepeatCalculator.nextTriggerMillis(it, now) }

            )

        }



    val nextAlarmHeader

        get() = TimeUtils.nextAlarmHeader(_alarms.value, _settings.value.use24HourFormat)

    fun refreshFromStorage() {
        _alarms.value = repository.loadAlarms()
        _groups.value = groupRepository.loadGroups()
        _settings.value = settingsRepository.load()
    }



    private fun persistAlarms(alarms: List<Alarm>) {

        _alarms.value = alarms

        repository.saveAlarms(alarms)

    }



    private fun persistGroups(groups: List<AlarmGroup>) {

        _groups.value = groups

        groupRepository.saveGroups(groups)

    }



    private fun reschedule(alarm: Alarm) {

        if (alarm.isEnabled && !alarm.isArchived) scheduler.schedule(alarm) else scheduler.cancel(alarm)

    }

    private fun retargetOneTimeAlarm(alarm: Alarm, now: LocalDateTime = LocalDateTime.now()): Alarm {
        if (alarm.repeat.type != RepeatType.ONCE) return alarm
        val today = now.toLocalDate()
        val nextDate = if (alarm.repeat.daysOfWeek.isEmpty()) {
            today
        } else {
            (0..7)
                .map { today.plusDays(it.toLong()) }
                .firstOrNull { date ->
                    date.dayOfWeek.value in alarm.repeat.daysOfWeek &&
                        (date.isAfter(today) || alarm.time.isAfter(now.toLocalTime()))
                } ?: today
        }
        return alarm.copy(repeat = alarm.repeat.copy(anchorEpochDay = nextDate.toEpochDay()))
    }

    private fun normalizeOneTimeAlarm(alarm: Alarm, now: LocalDateTime = LocalDateTime.now()): Alarm {
        if (alarm.repeat.type != RepeatType.ONCE) return alarm
        val scheduled = LocalDateTime.of(LocalDate.ofEpochDay(alarm.repeat.anchorEpochDay), alarm.time)
        return if (scheduled.isAfter(now)) alarm else retargetOneTimeAlarm(alarm, now)
    }



    private fun cleanupEmptyGroups() {

        val usedGroupIds = _alarms.value.mapNotNull { it.groupId }.toSet()

        val cleaned = _groups.value.filter { it.id in usedGroupIds }

        if (cleaned.size != _groups.value.size) {

            persistGroups(cleaned)

        }

    }



    fun addAlarm(

        time: LocalTime,

        label: String,

        repeat: RepeatSchedule,

        vibrate: Boolean,

        readLabelAloud: Boolean,

        snoozeEnabled: Boolean,

        snoozeMinutes: Int?,

        deleteAfterDismiss: Boolean = false,

        wakeCheckEnabled: Boolean = false,

        wakeCheckDelayMinutes: Int = 10,

        wakeCheckResponseMinutes: Int = 5,

        isEnabled: Boolean = true,

        groupId: String? = null,

        soundUri: String? = null,

        silent: Boolean = false,

        autoOffMinutes: Int? = null

    ) {

        val newAlarm = normalizeOneTimeAlarm(Alarm(

            time = time,

            label = label.trim(),

            repeat = repeat,

            vibrate = vibrate,

            silent = silent,

            autoOffMinutes = autoOffMinutes?.coerceAtLeast(1),

            readLabelAloud = readLabelAloud,

            snoozeEnabled = snoozeEnabled,

            snoozeMinutes = snoozeMinutes,

            deleteAfterDismiss = if (repeat.type == RepeatType.ONCE) deleteAfterDismiss else false,

            wakeCheckEnabled = wakeCheckEnabled,

            wakeCheckDelayMinutes = wakeCheckDelayMinutes.coerceAtLeast(1),

            wakeCheckResponseMinutes = wakeCheckResponseMinutes.coerceAtLeast(1),

            isEnabled = isEnabled,

            groupId = groupId,

            soundUri = soundUri

        ))

        persistAlarms(_alarms.value + newAlarm)

        if (newAlarm.isEnabled) {

            scheduler.schedule(newAlarm)

        }

    }



    fun updateAlarm(updated: Alarm) {

        val old = _alarms.value.find { it.id == updated.id }

        if (old != null) {

            scheduler.cancel(old)

        }

        val sanitized = if (updated.isArchived) {
            updated.copy(
                isEnabled = false,
                skipUntilEpochDay = null,
                snoozedUntilEpochMillis = null
            )
        } else {
            updated
        }

        val normalized = if (sanitized.isEnabled && !sanitized.isArchived) normalizeOneTimeAlarm(sanitized) else sanitized

        persistAlarms(_alarms.value.map { if (it.id == normalized.id) normalized else it })

        if (normalized.isEnabled && !normalized.isArchived) {

            scheduler.schedule(normalized)

        }

        cleanupEmptyGroups()

    }



    fun toggleAlarm(alarm: Alarm) {
        if (alarm.isArchived) return

        val updated = if (alarm.isEnabled) {
            alarm.copy(isEnabled = false)
        } else {
            retargetOneTimeAlarm(alarm).copy(isEnabled = true)
        }

        persistAlarms(_alarms.value.map { if (it.id == alarm.id) updated else it })

        reschedule(updated)

    }



    fun deleteAlarm(alarm: Alarm) {

        scheduler.cancel(alarm)

        persistAlarms(_alarms.value.filter { it.id != alarm.id })

        cleanupEmptyGroups()

    }



    fun copyAlarm(alarm: Alarm) {

        val copy = alarm.copy(

            id = java.util.UUID.randomUUID().toString(),

            skipUntilEpochDay = null,

            snoozedUntilEpochMillis = null,

            label = "",
            isArchived = false,
            archivedAtEpochMillis = null

        )

        persistAlarms(_alarms.value + copy)

        if (copy.isEnabled) {

            scheduler.schedule(copy)

        }

    }



    fun skipNextAlarm(alarm: Alarm) {
        skipNextAlarms(setOf(alarm.id))
    }



    fun cancelSnooze(alarm: Alarm) {

        val updated = alarm.copy(snoozedUntilEpochMillis = null)

        scheduler.cancelSnooze(alarm.id)

        persistAlarms(_alarms.value.map { if (it.id == alarm.id) updated else it })

        if (updated.isEnabled && !updated.isArchived) {

            scheduler.schedule(updated)

        }

    }



    fun createGroup(label: String): AlarmGroup {

        val trimmed = label.trim()

        require(trimmed.isNotEmpty())

        val nextOrder = (_groups.value.maxOfOrNull { it.sortOrder } ?: -1) + 1

        val group = AlarmGroup(label = trimmed, sortOrder = nextOrder)

        persistGroups(_groups.value + group)

        return group

    }



    fun renameGroup(groupId: String, label: String) {

        val trimmed = label.trim()

        if (trimmed.isEmpty()) return

        persistGroups(_groups.value.map { if (it.id == groupId) it.copy(label = trimmed) else it })

    }



    fun deleteGroup(groupId: String) {

        _alarms.value.filter { it.groupId == groupId && !it.isArchived }.forEach { scheduler.cancel(it) }

        // Keep group metadata if archived alarms still belong to this groupId.

        persistAlarms(_alarms.value.filterNot { it.groupId == groupId && !it.isArchived })
        cleanupEmptyGroups()

    }



    fun ungroupGroup(groupId: String) {

        // Keep group metadata if archived alarms still belong to this groupId.

        persistAlarms(_alarms.value.map { if (it.groupId == groupId && !it.isArchived) it.copy(groupId = null) else it })
        cleanupEmptyGroups()

    }



    fun toggleGroupCollapsed(groupId: String) {

        persistGroups(

            _groups.value.map {

                if (it.id == groupId) it.copy(isCollapsed = !it.isCollapsed) else it

            }

        )

    }



    fun toggleGroupEnabled(groupId: String) {

        val members = _alarms.value.filter { it.groupId == groupId && !it.isArchived }

        if (members.isEmpty()) return

        val enableAll = !members.all { it.isEnabled }

        val updatedAlarms = _alarms.value.map { alarm ->

            if (alarm.groupId != groupId || alarm.isArchived) alarm
            else if (enableAll) retargetOneTimeAlarm(alarm).copy(isEnabled = true)
            else alarm.copy(isEnabled = false)

        }

        persistAlarms(updatedAlarms)

        updatedAlarms.filter { it.groupId == groupId && !it.isArchived }.forEach { reschedule(it) }

    }



    fun setGroupRepeat(groupId: String, repeat: RepeatSchedule) {
        if (_groups.value.none { it.id == groupId }) return
        val updated = _alarms.value.map { alarm ->
            if (alarm.groupId != groupId || alarm.isArchived) alarm
            else normalizeOneTimeAlarm(alarm.withRepeatSchedule(repeat))
        }
        persistAlarms(updated)
        updated.filter { it.groupId == groupId && !it.isArchived }.forEach {
            scheduler.cancel(it)
            reschedule(it)
        }
    }

    fun skipNextGroup(groupId: String) {
        skipNextAlarms(_alarms.value.filter { it.groupId == groupId && !it.isArchived }.map { it.id }.toSet())
    }



    fun assignAlarmToGroup(alarmId: String, groupId: String?) {

        val alarm = _alarms.value.find { it.id == alarmId } ?: return

        updateAlarm(alarm.copy(groupId = groupId))

    }



    fun removeAlarmFromGroup(alarmId: String) {
        assignAlarmToGroup(alarmId, null)
    }

    fun archiveAlarm(alarm: Alarm) = archiveAlarms(setOf(alarm.id))

    fun archiveAlarms(alarmIds: Set<String>) {
        if (alarmIds.isEmpty()) return
        val targets = _alarms.value.filter { it.id in alarmIds && !it.isArchived }
        if (targets.isEmpty()) return
        val targetIds = targets.map { it.id }.toSet()
        val archivedAt = System.currentTimeMillis()
        targets.forEach {
            scheduler.cancel(it)
            NotificationHelper.cancelAlarmNotification(getApplication(), it.id)
        }
        persistAlarms(_alarms.value.map { if (it.id in targetIds) it.archived(archivedAt) else it })
    }

    fun archiveGroup(groupId: String) {
        archiveAlarms(_alarms.value.filter { it.groupId == groupId && !it.isArchived }.map { it.id }.toSet())
    }

    fun unarchiveAlarm(alarm: Alarm) = unarchiveAlarms(setOf(alarm.id))

    fun unarchiveAlarms(alarmIds: Set<String>, enableAlarmIds: Set<String> = emptySet()) {
        if (alarmIds.isEmpty()) return
        val targetIds = _alarms.value.filter { it.id in alarmIds && it.isArchived }.map { it.id }.toSet()
        if (targetIds.isEmpty()) return
        val updated = _alarms.value.map { alarm ->
            if (alarm.id !in targetIds) {
                alarm
            } else {
                val restored = alarm.unarchived()
                if (alarm.id in enableAlarmIds) {
                    retargetOneTimeAlarm(restored).copy(isEnabled = true)
                } else {
                    restored
                }
            }
        }
        persistAlarms(updated)
        if (enableAlarmIds.isNotEmpty()) {
            updated.filter { it.id in targetIds && it.isEnabled }.forEach { reschedule(it) }
        }
    }

    fun unarchiveGroup(groupId: String, enableAlarmIds: Set<String> = emptySet()) {
        unarchiveAlarms(
            _alarms.value.filter { it.groupId == groupId && it.isArchived }.map { it.id }.toSet(),
            enableAlarmIds
        )
    }

    fun deleteArchivedGroup(groupId: String) {
        val targets = _alarms.value.filter { it.groupId == groupId && it.isArchived }
        if (targets.isEmpty()) return
        targets.forEach {
            scheduler.cancel(it)
            NotificationHelper.cancelAlarmNotification(getApplication(), it.id)
        }
        persistAlarms(_alarms.value.filterNot { it.groupId == groupId && it.isArchived })
        cleanupEmptyGroups()
    }

    fun deleteAlarms(alarmIds: Set<String>) {
        if (alarmIds.isEmpty()) return
        alarmIds.forEach { id ->
            _alarms.value.find { it.id == id }?.let { scheduler.cancel(it) }
        }
        persistAlarms(_alarms.value.filter { it.id !in alarmIds })
        cleanupEmptyGroups()
    }

    fun setAlarmsEnabled(alarmIds: Set<String>, enabled: Boolean) {
        if (alarmIds.isEmpty()) return
        val updated = _alarms.value.map { alarm ->
            if (alarm.id !in alarmIds || alarm.isArchived) alarm
            else if (enabled && !alarm.isEnabled) retargetOneTimeAlarm(alarm).copy(isEnabled = true)
            else alarm.copy(isEnabled = enabled)
        }
        persistAlarms(updated)
        updated.filter { it.id in alarmIds && !it.isArchived }.forEach { reschedule(it) }
    }

    fun skipNextAlarms(alarmIds: Set<String>) {
        if (alarmIds.isEmpty()) return
        val now = java.time.LocalDateTime.now()
        val selected = _alarms.value.filter { it.id in alarmIds && it.isEnabled && !it.isArchived }
        if (selected.isEmpty()) return
        val selectedIds = selected.map { it.id }.toSet()
        val cancelAll = selected.all { RepeatCalculator.hasSkipScheduled(it, now) }
        val updated = _alarms.value.map { alarm ->
            if (alarm.id !in alarmIds || !alarm.isEnabled || alarm.isArchived) return@map alarm
            if (cancelAll) {
                alarm.copy(skipUntilEpochDay = null)
            } else if (!RepeatCalculator.hasSkipScheduled(alarm, now)) {
                alarm.withNextOccurrenceSkipped(now)
            } else {
                alarm
            }
        }
        persistAlarms(updated)
        updated.filter { it.id in selectedIds }.forEach {
            // A snooze has its own PendingIntent; replacing the regular alarm
            // alone leaves that old wakeup armed.
            scheduler.cancel(it)
            reschedule(it)
        }
    }

    fun assignAlarmsToGroup(alarmIds: Set<String>, groupId: String) {
        if (alarmIds.isEmpty()) return
        persistGroups(
            _groups.value.map {
                if (it.id == groupId) it.copy(isCollapsed = false) else it
            }
        )
        val updated = _alarms.value.map { alarm ->
            if (alarm.id in alarmIds && !alarm.isArchived) alarm.copy(groupId = groupId) else alarm
        }
        persistAlarms(updated)
        updated.filter { it.id in alarmIds && it.isEnabled && !it.isArchived }.forEach { reschedule(it) }
    }

    fun groupAlarms(alarmIds: Set<String>, groupLabel: String): AlarmGroup {
        val group = createGroup(groupLabel)
        persistGroups(
            _groups.value.map {
                if (it.id == group.id) it.copy(isCollapsed = false) else it
            }
        )
        val updated = _alarms.value.map { alarm ->
            if (alarm.id in alarmIds && !alarm.isArchived) alarm.copy(groupId = group.id) else alarm
        }
        persistAlarms(updated)
        updated.filter { it.id in alarmIds && it.isEnabled && !it.isArchived }.forEach { reschedule(it) }
        return group
    }

    fun updateSettings(settings: AppSettings) {
        val upcomingChanged = _settings.value.upcomingAlarmLeadMinutes != settings.upcomingAlarmLeadMinutes
        _settings.value = settings
        settingsRepository.save(settings)
        if (upcomingChanged) {
            _alarms.value.filter { it.isEnabled && !it.isArchived }.forEach { reschedule(it) }
        }
    }



    fun updateDefaultAlarmSound(uri: String?, applyToAllAlarms: Boolean) {

        updateSettings(_settings.value.copy(defaultAlarmSoundUri = uri))

        if (applyToAllAlarms) {

            persistAlarms(_alarms.value.map { it.copy(soundUri = null) })

        }

    }

}


