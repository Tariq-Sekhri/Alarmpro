package ca.sekhrit.alarmpro.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import kotlinx.coroutines.launch
import ca.sekhrit.alarmpro.util.BackupRestore
import ca.sekhrit.alarmpro.viewmodel.TimerViewModel
import ca.sekhrit.alarmpro.data.AlarmSortMode
import ca.sekhrit.alarmpro.data.TimePickerStyle
import ca.sekhrit.alarmpro.data.SpeechRate
import ca.sekhrit.alarmpro.data.upcomingAlarmLeadLabel
import ca.sekhrit.alarmpro.ui.components.SettingsCategoryHeader
import ca.sekhrit.alarmpro.ui.components.SettingsOptionDialog
import ca.sekhrit.alarmpro.ui.components.SettingsSwitchRow
import ca.sekhrit.alarmpro.ui.components.SettingsValueRow
import ca.sekhrit.alarmpro.viewmodel.AlarmViewModel
import ca.sekhrit.alarmpro.viewmodel.StopwatchViewModel
import ca.sekhrit.alarmpro.util.Strings
import ca.sekhrit.alarmpro.R

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GeneralSettingsScreen(
    onBack: () -> Unit,
    onOpenAlarmSpeechFormat: () -> Unit,
    viewModel: AlarmViewModel = viewModel()
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsState()
    var showSpeechRateDialog by remember { mutableStateOf(false) }
    var showUpcomingDialog by remember { mutableStateOf(false) }
    var showTimePickerStyleDialog by remember { mutableStateOf(false) }
    var showAlarmSortDialog by remember { mutableStateOf(false) }

    val timePickerOptions = remember { TimePickerStyle.entries.map { it.label } }
    val timePickerSelectedIndex = TimePickerStyle.entries.indexOf(settings.timePickerStyle)

    val speechRateOptions = remember { SpeechRate.entries.map { it.label } }
    val speechRateSelectedIndex = SpeechRate.entries.indexOf(settings.speechRate)

    val upcomingLeadOptions = remember { listOf(0, 15, 30, 60) }
    val upcomingOptionLabels = remember { upcomingLeadOptions.map { upcomingAlarmLeadLabel(it) } }
    val upcomingSelectedIndex = upcomingLeadOptions.indexOf(settings.upcomingAlarmLeadMinutes)
        .takeIf { it >= 0 } ?: 0

    val alarmSortOptions = remember { AlarmSortMode.entries.map { it.label } }
    val alarmSortSelectedIndex = AlarmSortMode.entries.indexOf(settings.defaultAlarmSortMode)

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val success = BackupRestore.exportData(context, uri)
                if (success) {
                    Toast.makeText(context, Strings.get(R.string.export_successful), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, Strings.get(R.string.export_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val success = BackupRestore.importData(context, uri)
                if (success) {
                    viewModel.refreshFromStorage()
                    TimerViewModel.instance()?.syncFromStorage()
                    StopwatchViewModel.syncAllFromStorage()
                    Toast.makeText(context, Strings.get(R.string.import_successful), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, Strings.get(R.string.import_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    if (showSpeechRateDialog) {
        SettingsOptionDialog(
            title = Strings.get(R.string.speech_rate),
            options = speechRateOptions,
            selectedIndex = speechRateSelectedIndex,
            onDismiss = { showSpeechRateDialog = false },
            onSelect = { index ->
                viewModel.updateSettings(
                    settings.copy(speechRate = SpeechRate.entries[index])
                )
                showSpeechRateDialog = false
            }
        )
    }

    if (showUpcomingDialog) {
        SettingsOptionDialog(
            title = Strings.get(R.string.upcoming_alarm_notification),
            options = upcomingOptionLabels,
            selectedIndex = upcomingSelectedIndex,
            onDismiss = { showUpcomingDialog = false },
            onSelect = { index ->
                viewModel.updateSettings(
                    settings.copy(upcomingAlarmLeadMinutes = upcomingLeadOptions[index])
                )
                showUpcomingDialog = false
            }
        )
    }

    if (showTimePickerStyleDialog) {
        SettingsOptionDialog(
            title = Strings.get(R.string.time_picker_style),
            options = timePickerOptions,
            selectedIndex = timePickerSelectedIndex,
            onDismiss = { showTimePickerStyleDialog = false },
            onSelect = { index ->
                viewModel.updateSettings(
                    settings.copy(timePickerStyle = TimePickerStyle.entries[index])
                )
                showTimePickerStyleDialog = false
            }
        )
    }

    if (showAlarmSortDialog) {
        SettingsOptionDialog(
            title = Strings.get(R.string.default_alarm_sorting),
            options = alarmSortOptions,
            selectedIndex = alarmSortSelectedIndex,
            onDismiss = { showAlarmSortDialog = false },
            onSelect = { index ->
                viewModel.updateSettings(
                    settings.copy(defaultAlarmSortMode = AlarmSortMode.entries[index])
                )
                showAlarmSortDialog = false
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    ca.sekhrit.alarmpro.ui.components.AutoSizingTopAppBarTitle(Strings.get(R.string.general_settings))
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
            SettingsCategoryHeader(Strings.get(R.string.display))
            SettingsSwitchRow(
                title = Strings.get(R.string.larger_buttons),
                subtitle = Strings.get(R.string.make_buttons_and_switches_50_bigger_for_ea),
                checked = settings.largerButtons,
                onCheckedChange = { viewModel.updateSettings(settings.copy(largerButtons = it)) }
            )
            SettingsSwitchRow(
                title = Strings.get(R.string.remember_last_tab),
                subtitle = Strings.get(R.string.reopen_the_last_used_alarm_timer_stopwatch),
                checked = settings.rememberLastTab,
                onCheckedChange = { viewModel.updateSettings(settings.copy(rememberLastTab = it)) }
            )
            SettingsSwitchRow(
                title = Strings.get(R.string.military_time),
                subtitle = Strings.get(R.string.use_24_hour_time_for_example_18_30),
                checked = settings.use24HourFormat,
                onCheckedChange = {
                    viewModel.updateSettings(settings.copy(use24HourFormat = it))
                }
            )
            SettingsValueRow(
                title = Strings.get(R.string.time_picker_style),
                value = settings.timePickerStyle.label,
                onClick = { showTimePickerStyleDialog = true }
            )

            SettingsCategoryHeader(Strings.get(R.string.speech_settings))
            SettingsValueRow(
                title = Strings.get(R.string.alarm_speech_format),
                value = Strings.get(R.string.customize_speech_text),
                onClick = onOpenAlarmSpeechFormat
            )
            SettingsValueRow(
                title = Strings.get(R.string.speech_rate),
                value = settings.speechRate.label,
                onClick = { showSpeechRateDialog = true }
            )

            SettingsCategoryHeader(Strings.get(R.string.misc_settings))
            SettingsSwitchRow(
                title = Strings.get(R.string.silent_notifications),
                subtitle = Strings.get(R.string.send_notifications_silently_without_sound),
                checked = settings.silentNotifications,
                onCheckedChange = {
                    viewModel.updateSettings(settings.copy(silentNotifications = it))
                }
            )
            SettingsValueRow(
                title = Strings.get(R.string.default_alarm_sorting),
                value = settings.defaultAlarmSortMode.label,
                onClick = { showAlarmSortDialog = true }
            )
            SettingsValueRow(
                title = Strings.get(R.string.upcoming_alarm_notification),
                value = upcomingAlarmLeadLabel(settings.upcomingAlarmLeadMinutes),
                onClick = { showUpcomingDialog = true }
            )

            SettingsCategoryHeader(Strings.get(R.string.backup_and_restore))
            SettingsValueRow(
                title = Strings.get(R.string.export_action),
                value = "",
                onClick = { exportLauncher.launch("alarmpro_backup.json") }
            )
            SettingsValueRow(
                title = Strings.get(R.string.import_action),
                value = "",
                onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }
            )
        }
    }
}

