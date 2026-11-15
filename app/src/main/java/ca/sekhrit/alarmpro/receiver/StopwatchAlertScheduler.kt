package ca.sekhrit.alarmpro.receiver

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock

/** One wakeup for the next pending mark in each session, independent of the UI. */
class StopwatchAlertScheduler(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    private fun pendingIntent(id: String): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, StopwatchAlertReceiver::class.java).apply {
            data = Uri.Builder().scheme("alarmpro").authority("stopwatch-alert").appendPath(id).build()
            putExtra(StopwatchActionReceiver.EXTRA_STOPWATCH_ID, id)
        }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun schedule(id: String, remainingMs: Long) {
        val at = SystemClock.elapsedRealtime() + remainingMs
        val pending = pendingIntent(id)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarms.canScheduleExactAlarms()) {
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pending)
        } else {
            alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pending)
        }
    }

    fun cancel(id: String) = alarms.cancel(pendingIntent(id))
}
