package ca.sekhrit.alarmpro.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ca.sekhrit.alarmpro.data.AlarmRepository
import ca.sekhrit.alarmpro.data.TimerRepository
import ca.sekhrit.alarmpro.util.Storage

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // LOCKED_BOOT_COMPLETED arrives before the first unlock. The data is in device-protected
        // storage, so alarms can already be rescheduled then. BOOT_COMPLETED follows after the
        // unlock and schedules everything again, which is harmless.
        if (intent.action != Intent.ACTION_LOCKED_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        Storage.onUserUnlocked(context)

        val alarmScheduler = AlarmScheduler(context)
        val stopwatches = ca.sekhrit.alarmpro.data.StopwatchStateRepository(context)
        stopwatches.sessionIds().forEach { stopwatches.reschedule(it) }
        AlarmRepository(context).loadAlarms()
            .filter { it.isEnabled && !it.isArchived }
            .forEach { alarmScheduler.schedule(it) }

        val timerScheduler = TimerScheduler(context)
        val timerRepository = TimerRepository(context)
        val now = System.currentTimeMillis()
        val activeTimers = timerRepository.loadAll()
        val stillRunning = activeTimers.filter { timer ->
            timer.isActive()
        }
        val expired = activeTimers.filter { timer ->
            timer.endTimeMillis > 0L && !timer.isActive()
        }
        if (expired.isNotEmpty()) {
            timerRepository.saveAll(stillRunning)
        }
        stillRunning.forEach { timer ->
            timerScheduler.schedule(timer.id, timer.endTimeMillis, timer.label, timer.totalSeconds)
            NotificationHelper.showActiveTimerNotification(context, timer)
        }
    }
}
