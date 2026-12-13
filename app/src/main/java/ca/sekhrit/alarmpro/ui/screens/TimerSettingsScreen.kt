package ca.sekhrit.alarmpro.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import ca.sekhrit.alarmpro.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ca.sekhrit.alarmpro.data.TimerControlStyle
import ca.sekhrit.alarmpro.ui.components.AlarmSoundPickerRow
import ca.sekhrit.alarmpro.ui.components.SettingsCategoryHeader
import ca.sekhrit.alarmpro.ui.components.SettingsOptionDialog
import ca.sekhrit.alarmpro.ui.components.SettingsSwitchRow
import ca.sekhrit.alarmpro.ui.components.SettingsValueRow
import ca.sekhrit.alarmpro.util.AlarmSoundUtils
import ca.sekhrit.alarmpro.viewmodel.AlarmViewModel
import ca.sekhrit.alarmpro.util.Strings
import ca.sekhrit.alarmpro.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerSettingsScreen(
    onBack: () -> Unit,
    onOpenSpeechFormat: () -> Unit,
    viewModel: AlarmViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsState()
    val context = LocalContext.current
    var showControlDialog by remember { mutableStateOf(false) }
    val controlOptions = remember { TimerControlStyle.entries.map { it.label } }
    val controlSelectedIndex = TimerControlStyle.entries.indexOf(settings.timerControlStyle)

    val timerSoundTitle = AlarmSoundUtils.getTitle(
        context,
        settings.timerSoundUri?.let { Uri.parse(it) }
            ?: AlarmSoundUtils.systemDefaultUri()
    )

    if (showControlDialog) {
        SettingsOptionDialog(
            title = Strings.get(R.string.timer_control),
            options = controlOptions,
            selectedIndex = controlSelectedIndex,
            onDismiss = { showControlDialog = false },
            onSelect = { index ->
                viewModel.updateSettings(
                    settings.copy(timerControlStyle = TimerControlStyle.entries[index])
                )
                showControlDialog = false
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    ca.sekhrit.alarmpro.ui.components.AutoSizingTopAppBarTitle(Strings.get(R.string.timer_settings))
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
        ) {
            SettingsCategoryHeader(Strings.get(R.string.timer))
            Text(
                text = Strings.get(R.string.timer_sound),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                AlarmSoundPickerRow(
                    soundName = timerSoundTitle,
                    pickerUri = settings.timerSoundUri?.let { Uri.parse(it) }
                        ?: AlarmSoundUtils.systemDefaultUri(),
                    onSoundPicked = { uri ->
                        val newUri = AlarmSoundUtils.uriToStorage(uri)
                        viewModel.updateSettings(settings.copy(timerSoundUri = newUri))
                    },
                    title = Strings.get(R.string.choose_timer_sound),
                    text = Strings.get(R.string.choose_a_system_ringtone_or_select_any_aud),
                    contentDescription = Strings.get(R.string.change_timer_sound),
                    pickerTitle = Strings.get(R.string.select_timer_sound)
                )
            }
            HorizontalDivider(
                modifier = Modifier.padding(top = 12.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
            )
            SettingsValueRow(
                title = Strings.get(R.string.timer_speech_format),
                value = settings.timerSpeechFormat.label,
                onClick = onOpenSpeechFormat
            )
            SettingsValueRow(
                title = Strings.get(R.string.timer_control),
                value = settings.timerControlStyle.label,
                onClick = { showControlDialog = true }
            )
            SettingsSwitchRow(
                title = Strings.get(R.string.delete_assistant_timers_after_dismissal),
                subtitle = Strings.get(R.string.remove_google_assistant_created_timers_onc),
                checked = settings.deleteAssistantTimersOnDismiss,
                onCheckedChange = { enabled ->
                    viewModel.updateSettings(settings.copy(deleteAssistantTimersOnDismiss = enabled))
                }
            )
            SettingsSwitchRow(
                title = Strings.get(R.string.gradually_increase_volume),
                checked = false,
                onCheckedChange = {}
            )
            SettingsValueRow(
                title = Strings.get(R.string.timer_finished_notification),
                value = Strings.get(R.string.show_notification)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StopwatchSettingsScreen(onBack: () -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    ca.sekhrit.alarmpro.ui.components.AutoSizingTopAppBarTitle(
                        Strings.get(R.string.stopwatch_settings)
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
        ) {
            SettingsCategoryHeader(Strings.get(R.string.stopwatch))
            SettingsSwitchRow(
                title = Strings.get(R.string.time_alerts),
                subtitle = Strings.get(R.string.alert_when_stopwatch_hits_targets),
                checked = true,
                onCheckedChange = {}
            )
            SettingsValueRow(
                title = Strings.get(R.string.alert_notification),
                value = Strings.get(R.string.show_notification_and_dialog)
            )
        }
    }
}
