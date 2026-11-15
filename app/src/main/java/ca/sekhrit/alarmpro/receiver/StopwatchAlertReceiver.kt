package ca.sekhrit.alarmpro.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ca.sekhrit.alarmpro.data.StopwatchStateRepository
import ca.sekhrit.alarmpro.viewmodel.StopwatchViewModel

class StopwatchAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(StopwatchActionReceiver.EXTRA_STOPWATCH_ID) ?: return
        val repository = StopwatchStateRepository(context)
        repository.claimDueMarks(id).forEach { mark ->
            NotificationHelper.showStopwatchMarkNotification(context, mark.label)
            StopwatchViewModel.instance(id)?.onMarkTriggered(mark)
        }
        repository.reschedule(id)
    }
}
