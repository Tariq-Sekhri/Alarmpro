package ca.sekhrit.alarmpro.wear

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.Wearable

/**
 * Sends messages to the paired Wear OS watch over the Google Play Services Data Layer.
 * Everything is best effort: without a watch, Bluetooth or Play Services nothing happens.
 */
object WearBridge {
    private const val TAG = "WearBridge"

    fun ringing(context: Context, ringing: WearProtocol.Ringing) =
        send(context, WearProtocol.PATH_RINGING, WearProtocol.encodeRinging(ringing))

    fun stopped(context: Context, alarmId: String) =
        send(context, WearProtocol.PATH_STOPPED, WearProtocol.encodeAlarmId(alarmId))

    private fun send(context: Context, path: String, payload: ByteArray) {
        val app = context.applicationContext
        try {
            Wearable.getNodeClient(app).connectedNodes
                .addOnSuccessListener { nodes ->
                    val messages = Wearable.getMessageClient(app)
                    nodes.forEach { node ->
                        messages.sendMessage(node.id, path, payload)
                            .addOnFailureListener { Log.w(TAG, "Could not send $path to the watch", it) }
                    }
                }
                .addOnFailureListener { Log.w(TAG, "No watch connection", it) }
        } catch (e: Exception) {
            Log.w(TAG, "Wear OS messaging is not available", e)
        }
    }
}
