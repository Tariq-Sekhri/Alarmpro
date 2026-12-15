package ca.sekhrit.alarmpro.wear

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Wearable

/** Sends messages from the watch to the paired phone. Best effort; [onDone] always runs. */
object PhoneLink {
    private const val TAG = "PhoneLink"

    fun send(context: Context, path: String, payload: ByteArray, onDone: () -> Unit = {}) {
        val app = context.applicationContext
        try {
            Wearable.getNodeClient(app).connectedNodes.addOnCompleteListener { nodesTask ->
                val nodes = if (nodesTask.isSuccessful) nodesTask.result.orEmpty() else emptyList()
                val client = Wearable.getMessageClient(app)
                val sends = nodes.map { client.sendMessage(it.id, path, payload) }
                if (sends.isEmpty()) {
                    Log.w(TAG, "No phone connected, $path was not sent")
                    onDone()
                } else {
                    Tasks.whenAllComplete(sends).addOnCompleteListener { onDone() }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not send $path", e)
            onDone()
        }
    }
}
