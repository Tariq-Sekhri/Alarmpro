package ca.sekhrit.alarmpro.wear

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

/** Receives "ringing" and "stopped" from the phone, even when this app is not open. */
class RingListenerService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        when (event.path) {
            WearProtocol.PATH_RINGING ->
                WearProtocol.decodeRinging(event.data)?.let { WatchRinging.start(this, it) }
            WearProtocol.PATH_STOPPED ->
                WearProtocol.decodeAlarmId(event.data)?.let { WatchRinging.stop(this, it) }
        }
    }
}
