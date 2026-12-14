package ca.sekhrit.alarmpro.ui.screens

import android.net.Uri
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import ca.sekhrit.alarmpro.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import ca.sekhrit.alarmpro.ui.components.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ca.sekhrit.alarmpro.data.MIN_REDUCED_SNOOZE_MINUTES
import ca.sekhrit.alarmpro.ui.components.AlarmSoundPickerRow
import ca.sekhrit.alarmpro.ui.components.DurationPickerDialog
import ca.sekhrit.alarmpro.ui.components.SettingsSwitchRow
import ca.sekhrit.alarmpro.ui.components.SettingsValueRow
import ca.sekhrit.alarmpro.util.AlarmSoundUtils
import ca.sekhrit.alarmpro.util.TimeUtils
import ca.sekhrit.alarmpro.viewmodel.AlarmViewModel
import ca.sekhrit.alarmpro.util.Strings
import ca.sekhrit.alarmpro.R
import ca.sekhrit.alarmpro.util.Storage

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DefaultAlarmSettingsScreen(
    onBack: () -> Unit,
    onOpenSpeechFormat: () -> Unit,
    viewModel: AlarmViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsState()
    val alarms by viewModel.alarms.collectAsState()
    val context = LocalContext.current
    val controlPrefs = remember { Storage.prefs(context, "alarmpro_prefs") }
    var showControls by remember { mutableStateOf(false) }
    var volumeAction by remember { mutableStateOf(controlPrefs.getString("ring_volume_action", "none") ?: "none") }
    var shakeAction by remember { mutableStateOf(controlPrefs.getString("ring_shake_action", "none") ?: "none") }
    var holdSnooze by remember { mutableStateOf(controlPrefs.getBoolean("ring_hold_snooze", false)) }
    var holdDismiss by remember { mutableStateOf(controlPrefs.getBoolean("ring_hold_dismiss", false)) }
    if (showControls) {
        AlarmControlsDialog(
            volumeAction = volumeAction, shakeAction = shakeAction,
            holdSnooze = holdSnooze, holdDismiss = holdDismiss,
            onVolumeChange = { volumeAction = it; controlPrefs.edit().putString("ring_volume_action", it).apply() },
            onShakeChange = { shakeAction = it; controlPrefs.edit().putString("ring_shake_action", it).apply() },
            onHoldSnoozeChange = { holdSnooze = it; controlPrefs.edit().putBoolean("ring_hold_snooze", it).apply() },
            onHoldDismissChange = { holdDismiss = it; controlPrefs.edit().putBoolean("ring_hold_dismiss", it).apply() },
            onClose = { showControls = false }
        )
    }
    var pendingDefaultSoundUri by remember { mutableStateOf<String?>(null) }
    var showApplySoundDialog by remember { mutableStateOf(false) }
    var showSnoozePickerDialog by remember { mutableStateOf(false) }
    var showWakeCheckDelayDialog by remember { mutableStateOf(false) }
    var showWakeCheckResponseDialog by remember { mutableStateOf(false) }

    val defaultSoundTitle = AlarmSoundUtils.getTitle(
        context,
        settings.defaultAlarmSoundUri?.let { Uri.parse(it) }
            ?: AlarmSoundUtils.systemDefaultUri()
    )

    fun applyDefaultSound(uri: String?, applyToAll: Boolean) {
        viewModel.updateDefaultAlarmSound(uri, applyToAll)
        pendingDefaultSoundUri = null
        showApplySoundDialog = false
    }

    if (showApplySoundDialog) {
        AlertDialog(
            onDismissRequest = {
                pendingDefaultSoundUri?.let { applyDefaultSound(it, applyToAll = false) }
            },
            title = { Text(Strings.get(R.string.update_existing_alarms)) },
            text = {
                Text(Strings.get(R.string.apply_default_sound_to_n, alarms.size))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDefaultSoundUri?.let { applyDefaultSound(it, applyToAll = true) }
                    }
                ) {
                    Text(Strings.get(R.string.update_all))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingDefaultSoundUri?.let { applyDefaultSound(it, applyToAll = false) }
                    }
                ) {
                    Text(Strings.get(R.string.default_only))
                }
            }
        )
    }

    if (showSnoozePickerDialog) {
        DurationPickerDialog(
            title = Strings.get(R.string.snooze_duration),
            initialTotalSeconds = settings.defaultSnoozeMinutes * 60,
            showLabel = false,
            showSeconds = false,
            onDismiss = { showSnoozePickerDialog = false },
            onConfirm = { totalSeconds, _ ->
                viewModel.updateSettings(
                    settings.copy(
                        defaultSnoozeMinutes = TimeUtils.snoozeMinutesFromDurationSeconds(totalSeconds)
                    )
                )
                showSnoozePickerDialog = false
            }
        )
    }
    if (showWakeCheckDelayDialog) {
        DurationPickerDialog(
            title = Strings.get(R.string.check_after),
            initialTotalSeconds = settings.defaultWakeCheckDelayMinutes * 60,
            showLabel = false,
            showSeconds = false,
            onDismiss = { showWakeCheckDelayDialog = false },
            onConfirm = { totalSeconds, _ ->
                viewModel.updateSettings(settings.copy(defaultWakeCheckDelayMinutes = TimeUtils.snoozeMinutesFromDurationSeconds(totalSeconds)))
                showWakeCheckDelayDialog = false
            }
        )
    }
    if (showWakeCheckResponseDialog) {
        DurationPickerDialog(
            title = Strings.get(R.string.re_ring_after_no_response),
            initialTotalSeconds = settings.defaultWakeCheckResponseMinutes * 60,
            showLabel = false,
            showSeconds = false,
            onDismiss = { showWakeCheckResponseDialog = false },
            onConfirm = { totalSeconds, _ ->
                viewModel.updateSettings(settings.copy(defaultWakeCheckResponseMinutes = TimeUtils.snoozeMinutesFromDurationSeconds(totalSeconds)))
                showWakeCheckResponseDialog = false
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    ca.sekhrit.alarmpro.ui.components.AutoSizingTopAppBarTitle(
                        Strings.get(R.string.default_alarm_settings)
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.get(R.string.back))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SettingsValueRow(title = Strings.get(R.string.alarm_controls), value = Strings.get(R.string.snooze_and_dismiss_shortcuts), onClick = { showControls = true })
            Text(Strings.get(R.string.default_alarm_sound), style = MaterialTheme.typography.titleSmall)
            AlarmSoundPickerRow(
                soundName = defaultSoundTitle,
                pickerUri = settings.defaultAlarmSoundUri?.let { Uri.parse(it) }
                    ?: AlarmSoundUtils.systemDefaultUri(),
                onSoundPicked = { uri ->
                    val newUri = AlarmSoundUtils.uriToStorage(uri)
                    if (newUri != settings.defaultAlarmSoundUri && alarms.isNotEmpty()) {
                        pendingDefaultSoundUri = newUri
                        showApplySoundDialog = true
                    } else {
                        viewModel.updateDefaultAlarmSound(newUri, applyToAllAlarms = false)
                    }
                }
            )

            SettingsSwitchRow(
                title = Strings.get(R.string.snooze_2),
                subtitle = Strings.get(R.string.allow_snooze_on_new_alarms),
                checked = settings.defaultSnoozeEnabled,
                onCheckedChange = {
                    viewModel.updateSettings(settings.copy(defaultSnoozeEnabled = it))
                }
            )

            if (settings.defaultSnoozeEnabled) {
                Text(Strings.get(R.string.default_snooze_length), style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = TimeUtils.formatSnoozeDuration(settings.defaultSnoozeMinutes),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    TextButton(onClick = { showSnoozePickerDialog = true }) {
                        Text(Strings.get(R.string.change))
                    }
                }

                Text(
                    Strings.get(R.string.shorten_each_snooze),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    text = snoozeReductionSummary(settings.defaultSnoozeMinutes, settings.snoozeReductionMinutes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    snoozeReductionOptions.forEach { minutes ->
                        FilterChip(
                            selected = settings.snoozeReductionMinutes == minutes,
                            onClick = {
                                viewModel.updateSettings(settings.copy(snoozeReductionMinutes = minutes))
                            },
                            label = { Text(if (minutes == 0) Strings.get(R.string.off) else Strings.get(R.string.minutes_chip, minutes)) }
                        )
                    }
                }
            }

            SettingsSwitchRow(
                title = Strings.get(R.string.vibrate_during_alarm),
                subtitle = Strings.get(R.string.default_for_new_alarms),
                checked = settings.defaultVibrate,
                onCheckedChange = {
                    viewModel.updateSettings(settings.copy(defaultVibrate = it))
                }
            )

            SettingsSwitchRow(
                title = Strings.get(R.string.vibrate_watch),
                subtitle = Strings.get(R.string.vibrate_watch_summary),
                checked = settings.watchVibrateEnabled,
                onCheckedChange = {
                    viewModel.updateSettings(settings.copy(watchVibrateEnabled = it))
                }
            )

            SettingsSwitchRow(
                title = Strings.get(R.string.speak_time_and_label),
                subtitle = Strings.get(R.string.default_for_new_alarms),
                checked = settings.defaultReadLabelAloud,
                onCheckedChange = {
                    viewModel.updateSettings(settings.copy(defaultReadLabelAloud = it))
                }
            )
            SettingsSwitchRow(
                title = Strings.get(R.string.delete_one_time_alarms_after_dismissal),
                subtitle = Strings.get(R.string.default_for_new_one_time_and_google_assist),
                checked = settings.defaultDeleteOneTimeAlarmsAfterDismiss,
                onCheckedChange = {
                    viewModel.updateSettings(settings.copy(defaultDeleteOneTimeAlarmsAfterDismiss = it))
                }
            )
            SettingsSwitchRow(
                title = Strings.get(R.string.check_im_awake),
                subtitle = Strings.get(R.string.default_for_new_alarms_asks_for_a_silent_c),
                checked = settings.defaultWakeCheckEnabled,
                onCheckedChange = {
                    viewModel.updateSettings(settings.copy(defaultWakeCheckEnabled = it))
                }
            )
            if (settings.defaultWakeCheckEnabled) {
                SettingsValueRow(
                    title = Strings.get(R.string.check_after_dismissal),
                    value = TimeUtils.formatSnoozeDuration(settings.defaultWakeCheckDelayMinutes),
                    onClick = { showWakeCheckDelayDialog = true }
                )
                SettingsValueRow(
                    title = Strings.get(R.string.re_ring_if_no_response),
                    value = TimeUtils.formatSnoozeDuration(settings.defaultWakeCheckResponseMinutes),
                    onClick = { showWakeCheckResponseDialog = true }
                )
            }
            SettingsValueRow(
                title = Strings.get(R.string.alarm_speech_format),
                value = Strings.get(R.string.customize_speech_text),
                onClick = onOpenSpeechFormat
            )
        }
    }
}



@Composable
private fun AlarmControlsDialog(
    volumeAction: String, shakeAction: String,
    holdSnooze: Boolean, holdDismiss: Boolean,
    onVolumeChange: (String) -> Unit, onShakeChange: (String) -> Unit,
    onHoldSnoozeChange: (Boolean) -> Unit, onHoldDismissChange: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                androidx.compose.material3.IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.get(R.string.back), tint = Color.White)
                }
                Text(Strings.get(R.string.choose_your_controls), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
            }
            Text(Strings.get(R.string.choose_how_youd_like_to_snooze_and_dismiss), color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 16.sp, lineHeight = 23.sp, modifier = Modifier.padding(top = 18.dp, bottom = 28.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(Strings.get(R.string.snooze), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                Text(Strings.get(R.string.dismiss), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
            }
            ControlRow(Strings.get(R.string.volume), Strings.get(R.string.press_volume_up_or_down_on_your_device), Icons.Filled.VolumeUp,
                volumeAction, onVolumeChange)
            ControlRow(Strings.get(R.string.shake), Strings.get(R.string.give_your_device_a_shake), Icons.Filled.Vibration,
                shakeAction, onShakeChange)
            ControlRow(Strings.get(R.string.button), Strings.get(R.string.tap_the_on_screen_button_that_appears), Icons.Filled.TouchApp,
                "both", {}, fixed = true)
            Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = holdSnooze, onCheckedChange = onHoldSnoozeChange)
                Text(Strings.get(R.string.button_safeguard_needs_to_be_held_for_3_se), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, fontSize = 14.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
                Checkbox(checked = holdDismiss, onCheckedChange = onHoldDismissChange)
            }
        }
    }
}

@Composable
private fun ControlRow(
    title: String, description: String, icon: ImageVector, selection: String,
    onChange: (String) -> Unit, enabled: Boolean = true, fixed: Boolean = false
) {
    Row(Modifier.fillMaxWidth().padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        ControlTile(icon, Strings.get(R.string.control_x_snooze, title), selection == "snooze" || fixed, enabled && !fixed) {
            onChange(if (selection == "snooze") "none" else "snooze")
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
        }
        ControlTile(icon, Strings.get(R.string.control_x_dismiss, title), selection == "dismiss" || fixed, enabled && !fixed) {
            onChange(if (selection == "dismiss") "none" else "dismiss")
        }
    }
}

@Composable
private fun ControlTile(icon: ImageVector, label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(Modifier.size(70.dp).background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant, shape)
        .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
        .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(28.dp),
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 0.8f else 0.35f))
    }
}

private val snoozeReductionOptions = listOf(0, 1, 2, 3, 5)

/** Describes the effect with the user's own numbers, e.g. "10m, 8m, 6m, 4m, ...". */
private fun snoozeReductionSummary(baseMinutes: Int, reductionMinutes: Int): String {
    if (reductionMinutes <= 0) return Strings.get(R.string.every_snooze_has_the_same_length)
    val lengths = generateSequence(baseMinutes) { previous ->
        (previous - reductionMinutes).coerceAtLeast(minOf(baseMinutes, MIN_REDUCED_SNOOZE_MINUTES))
    }.take(5).distinct().toList()
    val tail = if (lengths.last() > MIN_REDUCED_SNOOZE_MINUTES) ", ..." else ""
    return lengths.joinToString(", ") { Strings.get(R.string.minutes_chip, it) } + tail + " " + Strings.get(R.string.minimum_1m)
}
