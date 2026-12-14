package ca.sekhrit.alarmpro.wear

import android.content.Intent
import ca.sekhrit.alarmpro.receiver.AlarmReceiver
import ca.sekhrit.alarmpro.receiver.AlarmScheduler
import ca.sekhrit.alarmpro.service.AlarmRingingService
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

/** Handles "dismiss" and "snooze" pressed on the watch by reusing the notification buttons' receiver. */
class WearActionListenerService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != WearProtocol.PATH_ACTION) return
        val message = WearProtocol.decodeAction(event.data) ?: return
        // A late message from the watch must never touch an alarm that is not ringing.
        if (AlarmRingingService.ringingAlarmId != message.alarmId) return
        val receiverAction = when (message.type) {
            WearProtocol.ACTION_DISMISS -> AlarmReceiver.ACTION_DISMISS_ALARM
            WearProtocol.ACTION_SNOOZE -> AlarmReceiver.ACTION_SNOOZE_ALARM
            else -> return
        }
        sendBroadcast(
            Intent(this, AlarmReceiver::class.java).apply {
                action = receiverAction
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, message.alarmId)
            }
        )
    }
}
