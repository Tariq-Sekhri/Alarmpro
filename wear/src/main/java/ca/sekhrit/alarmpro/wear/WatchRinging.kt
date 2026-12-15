package ca.sekhrit.alarmpro.wear

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat

/**
 * What the watch does while an alarm rings on the phone: vibrate, show the alarm and offer
 * dismiss and snooze. The state is kept in SharedPreferences because the listener service
 * that receives the message is short-lived.
 */
object WatchRinging {
    /** Local broadcast that tells an open [RingActivity] to close. */
    const val ACTION_STOPPED = "ca.sekhrit.alarmpro.wear.STOPPED"

    private const val PREFS = "watch_ringing"
    private const val KEY_ID = "alarm_id"
    private const val KEY_SNOOZE = "snooze_allowed"
    private const val KEY_TIME = "time"
    private const val KEY_LABEL = "label"
    private const val CHANNEL_ID = "ringing"
    private const val NOTIFICATION_ID = 1001

    private const val BUZZ_MS = 500L
    private const val PAUSE_MS = 500L

    /** About two minutes. The vibration then ends on its own even if no stop message arrives. */
    private const val MAX_BUZZES = 120

    class State(val alarmId: String, val snoozeAllowed: Boolean, val time: String, val label: String)

    fun current(context: Context): State? {
        val prefs = prefs(context)
        val id = prefs.getString(KEY_ID, null) ?: return null
        return State(
            alarmId = id,
            snoozeAllowed = prefs.getBoolean(KEY_SNOOZE, false),
            time = prefs.getString(KEY_TIME, "").orEmpty(),
            label = prefs.getString(KEY_LABEL, "").orEmpty()
        )
    }

    /** The phone says an alarm started ringing. A newer alarm replaces the previous one. */
    fun start(context: Context, ringing: WearProtocol.Ringing) {
        val app = context.applicationContext
        cancelVibration(app)
        prefs(app).edit()
            .putString(KEY_ID, ringing.alarmId)
            .putBoolean(KEY_SNOOZE, ringing.snoozeAllowed)
            .putString(KEY_TIME, ringing.time)
            .putString(KEY_LABEL, ringing.label)
            .apply()
        vibrate(app)
        showNotification(app, ringing)
    }

    /** The phone says the alarm stopped. Messages about an older alarm are ignored. */
    fun stop(context: Context, alarmId: String) {
        val app = context.applicationContext
        if (current(app)?.alarmId != alarmId) return
        finish(app)
    }

    /** The user pressed dismiss or snooze on the watch: stop here and tell the phone. */
    fun answer(context: Context, type: String, onDone: () -> Unit = {}) {
        val app = context.applicationContext
        val state = current(app) ?: run {
            onDone()
            return
        }
        finish(app)
        PhoneLink.send(
            app,
            WearProtocol.PATH_ACTION,
            WearProtocol.encodeAction(WearProtocol.Action(type, state.alarmId)),
            onDone
        )
    }

    private fun finish(app: Context) {
        cancelVibration(app)
        app.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        prefs(app).edit().clear().apply()
        app.sendBroadcast(Intent(ACTION_STOPPED).setPackage(app.packageName))
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun vibrator(context: Context): Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    @Suppress("DEPRECATION")
    private fun vibrate(context: Context) {
        val timings = LongArray(1 + MAX_BUZZES * 2)
        for (i in 0 until MAX_BUZZES) {
            timings[1 + i * 2] = BUZZ_MS
            timings[2 + i * 2] = PAUSE_MS
        }
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        vibrator(context).vibrate(VibrationEffect.createWaveform(timings, -1), attributes)
    }

    private fun cancelVibration(context: Context) = vibrator(context).cancel()

    private fun showNotification(app: Context, ringing: WearProtocol.Ringing) {
        val manager = app.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, app.getString(R.string.channel_name), NotificationManager.IMPORTANCE_HIGH).apply {
                description = app.getString(R.string.channel_description)
                enableVibration(false)
                setSound(null, null)
            }
        )
        val open = PendingIntent.getActivity(
            app,
            0,
            Intent(app, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(ringing.label.ifBlank { app.getString(R.string.alarm) })
            .setContentText(ringing.time)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .addAction(0, app.getString(R.string.dismiss), actionIntent(app, WearProtocol.ACTION_DISMISS, 1))
        if (ringing.snoozeAllowed) {
            builder.addAction(0, app.getString(R.string.snooze), actionIntent(app, WearProtocol.ACTION_SNOOZE, 2))
        }
        // Without the notification permission this is simply not shown; the vibration still runs.
        manager.notify(NOTIFICATION_ID, builder.build())
    }

    private fun actionIntent(app: Context, action: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            app,
            requestCode,
            Intent(app, ActionReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
}
