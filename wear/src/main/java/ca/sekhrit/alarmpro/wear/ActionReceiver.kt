package ca.sekhrit.alarmpro.wear

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** The dismiss and snooze buttons of the watch notification. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val type = intent.action ?: return
        if (type != WearProtocol.ACTION_DISMISS && type != WearProtocol.ACTION_SNOOZE) return
        val pending = goAsync()
        WatchRinging.answer(context, type) { pending.finish() }
    }
}
