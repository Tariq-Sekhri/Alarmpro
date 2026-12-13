package ca.sekhrit.alarmpro.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.TextButton as MaterialTextButton
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import ca.sekhrit.alarmpro.util.Strings
import ca.sekhrit.alarmpro.R

internal const val MAX_TIMER_SECONDS = 359_999

internal val timerDesignNames get() = listOf(
    Strings.get(R.string.original_wheels),
    Strings.get(R.string.keypad),
    Strings.get(R.string.quick_presets),
    Strings.get(R.string.drag_numbers),
    Strings.get(R.string.add_up_buttons),
    Strings.get(R.string.dial),
    Strings.get(R.string.sliders),
    Strings.get(R.string.stretch_ruler),
    Strings.get(R.string.number_grid),
    Strings.get(R.string.bead_rows)
)

private fun formatDuration(total: Int): String {
    if (total <= 0) return Strings.get(R.string.no_duration)
    val h = total / 3600
    val m = total % 3600 / 60
    val s = total % 60
    return buildList {
        if (h > 0) add(Strings.get(R.string.duration_h, h))
        if (m > 0) add(Strings.get(R.string.minutes_short, m))
        if (s > 0) add(Strings.get(R.string.duration_s, s))
    }.joinToString(" ")
}

@Composable
internal fun TimerDesignSelector(selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            timerDesignNames.indices.forEach { index ->
                val option = index + 1
                val active = option == selected
                Surface(
                    onClick = { onSelect(option) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).height(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("$option", fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }
        Text(
            "$selected · ${timerDesignNames[selected - 1]}",
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp)
        )
    }
}

@Composable
internal fun TimerDesignAlternative(
    option: Int, title: String, hours: Int, minutes: Int, seconds: Int, label: String,
    onDurationChange: (Int) -> Unit, onLabelChange: (String) -> Unit,
    onDismiss: () -> Unit, onConfirm: () -> Unit
) {
    val total = hours * 3600 + minutes * 60 + seconds
    val set: (Int) -> Unit = { onDurationChange(it.coerceIn(0, MAX_TIMER_SECONDS)) }
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title.trimEnd(':'), style = MaterialTheme.typography.headlineSmall)
            when (option) {
                2 -> KeypadOption(hours, minutes, seconds, set)
                3 -> PresetOption(total, set)
                4 -> DragDigitsOption(hours, minutes, seconds, set)
                5 -> AddUpOption(total, set)
                6 -> DialOption(hours, minutes, seconds, set)
                7 -> SlidersOption(hours, minutes, seconds, set)
                8 -> RulerOption(total, set)
                9 -> GridOption(hours, minutes, seconds, set)
                else -> BeadsOption(hours, minutes, seconds, set)
            }
            OutlinedTextField(
                value = label, onValueChange = onLabelChange, label = { Text(Strings.get(R.string.label_optional)) },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                MaterialTextButton(onClick = onDismiss) { Text(Strings.get(R.string.cancel)) }
                Button(onClick = onConfirm, enabled = total > 0) { Text(Strings.get(R.string.save_timer)) }
            }
        }
    }
}

@Composable
private fun BigReadout(hours: Int, minutes: Int, seconds: Int, highlight: Int = -1) {
    val primary = MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        buildAnnotatedString {
            listOf(hours, minutes, seconds).forEachIndexed { i, v ->
                if (i > 0) withStyle(SpanStyle(color = dim)) { append(":") }
                withStyle(SpanStyle(color = if (highlight == -1 || highlight == i) primary else dim)) {
                    append("%02d".format(v))
                }
            }
        },
        style = MaterialTheme.typography.displaySmall,
        fontFamily = FontFamily.Monospace,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
}

/* 2 — Phone-style keypad: digits shift in from the right. */
@Composable
private fun KeypadOption(hours: Int, minutes: Int, seconds: Int, set: (Int) -> Unit) {
    var buffer by remember {
        mutableStateOf("%02d%02d%02d".format(hours.coerceAtMost(99), minutes, seconds).trimStart('0'))
    }
    fun apply(next: String) {
        buffer = next.trimStart('0').take(6)
        val p = buffer.padStart(6, '0')
        set(p.substring(0, 2).toInt() * 3600 + p.substring(2, 4).toInt() * 60 + p.substring(4, 6).toInt())
    }
    val padded = buffer.padStart(6, '0')
    val primary = MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    Text(
        buildAnnotatedString {
            listOf("h", "m", "s").forEachIndexed { i, unit ->
                val typed = 6 - buffer.length
                padded.substring(i * 2, i * 2 + 2).forEachIndexed { j, c ->
                    withStyle(SpanStyle(color = if (i * 2 + j >= typed) primary else dim)) { append(c) }
                }
                withStyle(SpanStyle(color = dim, fontSize = 20.sp)) { append(unit) }
                if (i < 2) append(" ")
            }
        },
        style = MaterialTheme.typography.displaySmall,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "00", "0", "⌫")
    keys.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { key ->
                Surface(
                    onClick = {
                        when (key) {
                            "⌫" -> apply(buffer.dropLast(1))
                            else -> if (buffer.length < 6) apply(buffer + key)
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = if (key == "⌫") MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                    modifier = Modifier.weight(1f).height(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) { Text(key, fontSize = 22.sp) }
                }
            }
        }
    }
}

/* 3 — Quick presets. */
@Composable
private fun PresetOption(total: Int, set: (Int) -> Unit) {
    BigReadout(total / 3600, total % 3600 / 60, total % 60)
    Text(Strings.get(R.string.quick_durations), style = MaterialTheme.typography.labelLarge)
    listOf(listOf(1, 5, 10), listOf(15, 30, 60)).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { mins ->
                OutlinedButton(onClick = { set(mins * 60) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) {
                    Text(if (mins == 60) Strings.get(R.string.s_1_hr) else Strings.get(R.string.minutes_short, mins))
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf(60 to Strings.get(R.string.plus_1_min), 300 to Strings.get(R.string.plus_5_min), -60 to Strings.get(R.string.minus_1_min)).forEach { (amount, text) ->
            MaterialTextButton(onClick = { set(total + amount) }) { Text(text) }
        }
    }
}

/* 4 — Drag each big number up or down to change it. */
@Composable
private fun DragDigitsOption(hours: Int, minutes: Int, seconds: Int, set: (Int) -> Unit) {
    val values by rememberUpdatedState(listOf(hours, minutes, seconds))
    var active by remember { mutableIntStateOf(-1) }
    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val stepPx = with(LocalDensity.current) { 14.dp.toPx() }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(Strings.get(R.string.hours) to 99, Strings.get(R.string.min_2) to 59, Strings.get(R.string.sec_2) to 59).forEachIndexed { i, (name, max) ->
            val multiplier = listOf(3600, 60, 1)[i]
            var carry by remember { mutableFloatStateOf(0f) }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (active == i) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .weight(1f)
                    .height(150.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragStart = { active = i; carry = 0f },
                            onDragEnd = { active = -1 },
                            onDragCancel = { active = -1 }
                        ) { change, dy ->
                            change.consume()
                            carry -= dy
                            val steps = (carry / stepPx).toInt()
                            if (steps != 0) {
                                carry -= steps * stepPx
                                val vs = values
                                val next = Math.floorMod(vs[i] + steps, max + 1)
                                set(vs[0] * 3600 + vs[1] * 60 + vs[2] + (next - vs[i]) * multiplier)
                            }
                        }
                    }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("▲", color = muted.copy(alpha = 0.5f), fontSize = 12.sp)
                    Text(
                        "%02d".format(values[i]), fontSize = 44.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                        color = if (active == i) MaterialTheme.colorScheme.onPrimaryContainer else primary
                    )
                    Text(name, color = muted, style = MaterialTheme.typography.labelLarge)
                    Text("▼", color = muted.copy(alpha = 0.5f), fontSize = 12.sp)
                }
            }
        }
    }
    Text(
        Strings.get(R.string.drag_a_number_up_or_down), color = muted, style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
    )
}

/* 5 — Add-up buttons. */
@Composable
private fun AddUpOption(total: Int, set: (Int) -> Unit) {
    BigReadout(total / 3600, total % 3600 / 60, total % 60)
    listOf(
        listOf(1 to Strings.get(R.string.plus_1_sec), 10 to Strings.get(R.string.plus_10_sec), 60 to Strings.get(R.string.plus_1_min)),
        listOf(300 to Strings.get(R.string.plus_5_min), 600 to Strings.get(R.string.plus_10_min), 3600 to Strings.get(R.string.plus_1_hr))
    ).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { (amount, caption) ->
                OutlinedButton(onClick = { set(total + amount) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) {
                    Text(caption, fontSize = 13.sp)
                }
            }
        }
    }
    MaterialTextButton(onClick = { set(0) }) { Text(Strings.get(R.string.clear)) }
}

/* 6 — Drag around a dial; pick which unit the dial controls. */
@Composable
private fun DialOption(hours: Int, minutes: Int, seconds: Int, set: (Int) -> Unit) {
    var unit by remember { mutableIntStateOf(1) }
    val values = listOf(hours, minutes, seconds)
    val ranges = listOf(24, 60, 60)
    val multipliers = listOf(3600, 60, 1)
    val currentValues by rememberUpdatedState(values)
    val currentUnit by rememberUpdatedState(unit)

    fun setFrom(p: Offset, size: IntSize) {
        val dx = p.x - size.width / 2f
        val dy = p.y - size.height / 2f
        var deg = Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble()))
        if (deg < 0) deg += 360.0
        val u = currentUnit
        val v = (deg / 360.0 * ranges[u]).roundToInt() % ranges[u]
        val vs = currentValues
        set(vs[0] * 3600 + vs[1] * 60 + vs[2] - vs[u] * multipliers[u] + v * multipliers[u])
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Strings.get(R.string.hours_2), Strings.get(R.string.minutes), Strings.get(R.string.seconds)).forEachIndexed { i, name ->
            val active = i == unit
            Surface(
                onClick = { unit = i },
                shape = RoundedCornerShape(50),
                color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                contentColor = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).height(40.dp)
            ) { Box(contentAlignment = Alignment.Center) { Text(name) } }
        }
    }
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surface
    val tick = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(230.dp)
                .pointerInput(Unit) { detectTapGestures { setFrom(it, size) } }
                .pointerInput(Unit) {
                    detectDragGestures(onDragStart = { setFrom(it, size) }) { change, _ -> setFrom(change.position, size) }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 22.dp.toPx()
                val radius = size.minDimension / 2 - stroke
                val topLeft = Offset(center.x - radius, center.y - radius)
                drawCircle(track, radius, style = Stroke(stroke))
                val fraction = values[unit].toFloat() / ranges[unit]
                drawArc(primary, -90f, 360f * fraction, false, topLeft, Size(radius * 2, radius * 2), style = Stroke(stroke, cap = StrokeCap.Round))
                val marks = if (unit == 0) 24 else 12
                repeat(marks) { i ->
                    val a = Math.toRadians(i * 360.0 / marks - 90)
                    val inner = radius - stroke
                    val outer = radius - stroke * 0.6f
                    drawLine(tick, Offset(center.x + inner * cos(a).toFloat(), center.y + inner * sin(a).toFloat()),
                        Offset(center.x + outer * cos(a).toFloat(), center.y + outer * sin(a).toFloat()), 2.dp.toPx())
                }
                val a = Math.toRadians(360.0 * fraction - 90)
                drawCircle(Color.White, stroke * 0.7f, Offset(center.x + radius * cos(a).toFloat(), center.y + radius * sin(a).toFloat()))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("%02d".format(values[unit]), fontSize = 48.sp, fontWeight = FontWeight.Bold, color = primary)
                Text("%02d:%02d:%02d".format(hours, minutes, seconds), fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/* 7 — Three sliders. */
@Composable
private fun SlidersOption(hours: Int, minutes: Int, seconds: Int, set: (Int) -> Unit) {
    BigReadout(hours, minutes, seconds)
    listOf(Triple(Strings.get(R.string.hours_2), hours, 23), Triple(Strings.get(R.string.minutes), minutes, 59), Triple(Strings.get(R.string.seconds), seconds, 59)).forEachIndexed { i, (name, value, max) ->
        Column {
            Row(Modifier.fillMaxWidth()) {
                Text(name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                Text("$value", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = value.toFloat(),
                onValueChange = { v ->
                    val n = v.roundToInt()
                    set(when (i) { 0 -> n * 3600 + minutes * 60 + seconds; 1 -> hours * 3600 + n * 60 + seconds; else -> hours * 3600 + minutes * 60 + n })
                },
                valueRange = 0f..max.toFloat(),
                steps = max - 1
            )
        }
    }
}

private val rulerAnchors = listOf(0f to 0, 0.2f to 300, 0.4f to 900, 0.55f to 1800, 0.7f to 3600, 0.85f to 7200, 1f to 14400)

private fun rulerSeconds(t: Float): Int {
    val x = t.coerceIn(0f, 1f)
    val i = rulerAnchors.indexOfLast { it.first <= x }.coerceAtMost(rulerAnchors.size - 2)
    val (t0, s0) = rulerAnchors[i]
    val (t1, s1) = rulerAnchors[i + 1]
    val raw = s0 + (x - t0) / (t1 - t0) * (s1 - s0)
    val snap = when { raw < 300 -> 15; raw < 3600 -> 60; else -> 300 }
    return (raw / snap).roundToInt() * snap
}

private fun rulerPosition(seconds: Int): Float {
    val s = seconds.coerceIn(0, 14400)
    val i = rulerAnchors.indexOfLast { it.second <= s }.coerceAtMost(rulerAnchors.size - 2)
    val (t0, s0) = rulerAnchors[i]
    val (t1, s1) = rulerAnchors[i + 1]
    return t0 + (s - s0).toFloat() / (s1 - s0) * (t1 - t0)
}

/* 8 — One stretched ruler: fine control for short times, coarse for long ones. */
@Composable
private fun RulerOption(total: Int, set: (Int) -> Unit) {
    Text(
        formatDuration(total), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
    )
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surface
    val tick = MaterialTheme.colorScheme.onSurfaceVariant
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().height(84.dp)) {
        val boxWidth = maxWidth
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .pointerInput(Unit) { detectTapGestures { set(rulerSeconds(it.x / size.width)) } }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(onDragStart = { set(rulerSeconds(it.x / size.width)) }) { change, _ ->
                        change.consume()
                        set(rulerSeconds(change.position.x / size.width))
                    }
                }
        ) {
            val mid = size.height / 2
            val bar = 20.dp.toPx()
            val radius = CornerRadius(bar / 2)
            drawRoundRect(track, Offset(0f, mid - bar / 2), Size(size.width, bar), radius)
            val x = rulerPosition(total) * size.width
            drawRoundRect(primary, Offset(0f, mid - bar / 2), Size(x, bar), radius)
            for (k in 0..40) {
                val tx = k / 40f * size.width
                val major = rulerAnchors.any { abs(it.first - k / 40f) < 0.001f }
                drawLine(
                    tick.copy(alpha = if (major) 0.9f else 0.35f), Offset(tx, mid + 14.dp.toPx()),
                    Offset(tx, mid + (if (major) 26 else 20).dp.toPx()), 1.5.dp.toPx()
                )
            }
            val knob = 14.dp.toPx()
            drawCircle(Color.White, knob, Offset(x.coerceIn(knob, size.width - knob), mid))
        }
        listOf("0", "5m", "15m", "30m", "1h", "2h", "4h").zip(rulerAnchors).forEach { (text, anchor) ->
            val x = boxWidth * anchor.first
            Text(
                text, style = MaterialTheme.typography.labelMedium, color = tick,
                modifier = Modifier.offset(x = (x - 10.dp).coerceIn(0.dp, boxWidth - 24.dp), y = 60.dp)
            )
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf(-60 to Strings.get(R.string.minus_1_min), -15 to Strings.get(R.string.minus_15_s), 15 to Strings.get(R.string.plus_15_s), 60 to Strings.get(R.string.plus_1_min)).forEach { (amount, text) ->
            MaterialTextButton(onClick = { set(total + amount) }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text(text) }
        }
    }
}

/* 9 — Number grid: pick a unit, then tap the value. */
@Composable
private fun GridOption(hours: Int, minutes: Int, seconds: Int, set: (Int) -> Unit) {
    var unit by remember { mutableIntStateOf(1) }
    val values = listOf(hours, minutes, seconds)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("h", "m", "s").forEachIndexed { i, suffix ->
            val active = i == unit
            Surface(
                onClick = { unit = i },
                shape = RoundedCornerShape(12.dp),
                color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                contentColor = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).height(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("%02d$suffix".format(values[i]), fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
    val count = if (unit == 0) 24 else 60
    val columns = if (unit == 0) 6 else 10
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        (0 until count).chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { n ->
                    val selected = n == values[unit]
                    Surface(
                        onClick = {
                            set(
                                when (unit) {
                                    0 -> n * 3600 + minutes * 60 + seconds
                                    1 -> hours * 3600 + n * 60 + seconds
                                    else -> hours * 3600 + minutes * 60 + n
                                }
                            )
                            if (unit < 2) unit += 1
                        },
                        shape = RoundedCornerShape(6.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f).height(if (unit == 0) 40.dp else 34.dp)
                    ) { Box(contentAlignment = Alignment.Center) { Text("$n", fontSize = 15.sp) } }
                }
            }
        }
    }
}

/* 10 — Bead rows: each row is one digit; tap a bead to fill up to it. */
@Composable
private fun BeadsOption(hours: Int, minutes: Int, seconds: Int, set: (Int) -> Unit) {
    data class BeadRow(val name: String, val max: Int, val value: Int, val weight: Int)
    val rows = listOf(
        BeadRow(Strings.get(R.string.bead_hours), 12, hours.coerceAtMost(12), 3600),
        BeadRow(Strings.get(R.string.s_10_min), 5, minutes / 10, 600),
        BeadRow(Strings.get(R.string.bead_min), 9, minutes % 10, 60),
        BeadRow(Strings.get(R.string.s_10_sec), 5, seconds / 10, 10),
        BeadRow(Strings.get(R.string.bead_sec), 9, seconds % 10, 1)
    )
    fun totalWith(index: Int, newValue: Int) =
        rows.mapIndexed { i, r -> (if (i == index) newValue else r.value) * r.weight }.sum()

    BigReadout(hours, minutes, seconds)
    val primary = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.surface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEachIndexed { index, row ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(row.name, style = MaterialTheme.typography.labelLarge, color = muted, modifier = Modifier.width(60.dp))
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    (1..12).forEach { bead ->
                        Box(Modifier.weight(1f).height(30.dp), contentAlignment = Alignment.Center) {
                            if (bead <= row.max) {
                                val filled = bead <= row.value
                                Surface(
                                    onClick = { set(totalWith(index, if (row.value == bead) bead - 1 else bead)) },
                                    shape = CircleShape,
                                    color = if (filled) primary else empty,
                                    modifier = Modifier.size(22.dp)
                                ) {}
                            }
                        }
                    }
                }
                Text(
                    "${row.value}", style = MaterialTheme.typography.titleMedium, color = primary,
                    textAlign = TextAlign.End, modifier = Modifier.width(28.dp)
                )
            }
        }
    }
    Text(
        Strings.get(R.string.tap_a_bead_to_fill_up_to_it_tap_the_last_f),
        color = muted, style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
    )
}
