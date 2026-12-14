package ca.sekhrit.alarmpro.data

import android.content.Context
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import ca.sekhrit.alarmpro.receiver.StopwatchAlertScheduler
import ca.sekhrit.alarmpro.util.TimeUtils
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import ca.sekhrit.alarmpro.util.Storage

data class StopwatchMark(
    val id: String = UUID.randomUUID().toString(),
    val targetMs: Long,
    val triggered: Boolean = false
) {
    val label: String get() = TimeUtils.formatDuration(targetMs / 1000L)
}

data class StopwatchChange(
    val stopwatchId: String,
    val state: StopwatchRuntimeState
)

/**
 * The single durable state for a stopwatch session.
 *
 * Actions from the notification and PiP can arrive while no Compose screen (or
 * ViewModel) exists, so they must not depend on an in-memory UI instance.
 */
data class StopwatchRuntimeState(
    val elapsedMs: Long = 0L,
    val isRunning: Boolean = false,
    val startedAtMillis: Long = 0L
) {
    fun liveElapsedMs(nowMillis: Long = System.currentTimeMillis()): Long =
        if (isRunning && startedAtMillis > 0L) {
            elapsedMs + (nowMillis - startedAtMillis).coerceAtLeast(0L)
        } else {
            elapsedMs
        }
}

class StopwatchStateRepository(context: Context) {
    private val prefs = Storage.prefs(context, PREFS_NAME)
    private val scheduler = StopwatchAlertScheduler(context.applicationContext)

    fun sessionIds(): List<String> = prefs.all.keys.filter { it.endsWith(".$KEY_RUNNING") }
        .map { it.removeSuffix(".$KEY_RUNNING") }

    fun loadMarks(stopwatchId: String): List<StopwatchMark> = synchronized(lock) {
        val array = JSONArray(prefs.getString("$stopwatchId.marks", "[]"))
        (0 until array.length()).map { index ->
            val mark = array.getJSONObject(index)
            StopwatchMark(mark.getString("id"), mark.getLong("targetMs"), mark.optBoolean("triggered"))
        }
    }

    fun saveMarks(stopwatchId: String, marks: List<StopwatchMark>) = synchronized(lock) {
        val array = JSONArray()
        marks.forEach { array.put(JSONObject().put("id", it.id).put("targetMs", it.targetMs).put("triggered", it.triggered)) }
        prefs.edit().putString("$stopwatchId.marks", array.toString()).commit()
        reschedule(stopwatchId)
    }

    /** Atomically claim due marks so the UI and alarm receiver cannot alert twice. */
    fun claimDueMarks(stopwatchId: String): List<StopwatchMark> = synchronized(lock) {
        val runtime = load(stopwatchId)
        if (!runtime.isRunning) return@synchronized emptyList()
        val marks = loadMarks(stopwatchId)
        val due = marks.filter { !it.triggered && it.targetMs <= runtime.liveElapsedMs() }
        if (due.isNotEmpty()) saveMarks(stopwatchId, marks.map { mark ->
            if (due.any { it.id == mark.id }) mark.copy(triggered = true) else mark
        })
        due
    }

    fun reschedule(stopwatchId: String) {
        val state = load(stopwatchId)
        val next = loadMarks(stopwatchId).filter { !it.triggered }.minOfOrNull { it.targetMs }
        if (state.isRunning && next != null) {
            scheduler.schedule(stopwatchId, (next - state.liveElapsedMs()).coerceAtLeast(0L))
        } else scheduler.cancel(stopwatchId)
    }

    fun load(stopwatchId: String): StopwatchRuntimeState {
        val prefix = "$stopwatchId."
        return StopwatchRuntimeState(
            elapsedMs = prefs.getLong(prefix + KEY_ELAPSED, 0L),
            isRunning = prefs.getBoolean(prefix + KEY_RUNNING, false),
            startedAtMillis = prefs.getLong(prefix + KEY_STARTED_AT, 0L)
        )
    }

    fun save(stopwatchId: String, state: StopwatchRuntimeState) {
        val prefix = "$stopwatchId."
        prefs.edit()
            .putLong(prefix + KEY_ELAPSED, state.elapsedMs)
            .putBoolean(prefix + KEY_RUNNING, state.isRunning)
            .putLong(prefix + KEY_STARTED_AT, state.startedAtMillis)
            .commit()
        _changes.tryEmit(StopwatchChange(stopwatchId, state))
        reschedule(stopwatchId)
    }

    fun clear(stopwatchId: String) {
        val prefix = "$stopwatchId."
        prefs.edit()
            .remove(prefix + KEY_ELAPSED)
            .remove(prefix + KEY_RUNNING)
            .remove(prefix + KEY_STARTED_AT)
            .remove(prefix + "marks")
            .commit()
        scheduler.cancel(stopwatchId)
        _changes.tryEmit(StopwatchChange(stopwatchId, StopwatchRuntimeState()))
    }

    companion object {
        private val lock = Any()
        private const val PREFS_NAME = "stopwatch_runtime"
        private const val KEY_ELAPSED = "elapsed_ms"
        private const val KEY_RUNNING = "running"
        private const val KEY_STARTED_AT = "started_at_ms"

        private val _changes = MutableSharedFlow<StopwatchChange>(extraBufferCapacity = 64)
        val changes: SharedFlow<StopwatchChange> = _changes.asSharedFlow()
    }
}
