package ca.sekhrit.alarmpro.wear

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

/** Full-screen "alarm is ringing" view with dismiss and snooze. */
class RingActivity : Activity() {
    private val stoppedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        ContextCompat.registerReceiver(
            this,
            stoppedReceiver,
            IntentFilter(WatchRinging.ACTION_STOPPED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        render()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        render()
    }

    override fun onDestroy() {
        unregisterReceiver(stoppedReceiver)
        super.onDestroy()
    }

    private fun render() {
        val state = WatchRinging.current(this) ?: run {
            finish()
            return
        }
        val pad = dp(24)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            setPadding(pad, pad, pad, pad)
        }
        content.addView(text(state.time, 32f, Color.WHITE))
        if (state.label.isNotBlank()) content.addView(text(state.label, 16f, Color.LTGRAY))
        content.addView(button(getString(R.string.dismiss)) { answer(WearProtocol.ACTION_DISMISS) })
        if (state.snoozeAllowed) {
            content.addView(button(getString(R.string.snooze)) { answer(WearProtocol.ACTION_SNOOZE) })
        }
        setContentView(content)
    }

    private fun answer(type: String) {
        WatchRinging.answer(this, type)
        finish()
    }

    private fun text(value: String, size: Float, color: Int) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        gravity = Gravity.CENTER
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
