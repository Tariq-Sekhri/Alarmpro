package ca.sekhrit.alarmpro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import ca.sekhrit.alarmpro.ui.components.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import ca.sekhrit.alarmpro.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ca.sekhrit.alarmpro.data.defaultAlarmElapsedSpeechTemplate
import ca.sekhrit.alarmpro.data.defaultAlarmSpeechWithLabel
import ca.sekhrit.alarmpro.data.defaultAlarmSpeechWithoutLabel
import ca.sekhrit.alarmpro.data.AlarmElapsedSpeechTiming
import ca.sekhrit.alarmpro.ui.theme.WarmAmber
import ca.sekhrit.alarmpro.viewmodel.AlarmViewModel
import ca.sekhrit.alarmpro.util.Strings
import ca.sekhrit.alarmpro.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmSpeechFormatScreen(
    onBack: () -> Unit,
    viewModel: AlarmViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsState()
    var withLabel by remember(settings.alarmSpeechWithLabel) { mutableStateOf(settings.alarmSpeechWithLabel) }
    var withoutLabel by remember(settings.alarmSpeechWithoutLabel) { mutableStateOf(settings.alarmSpeechWithoutLabel) }
    var elapsedTiming by remember(settings.alarmElapsedSpeechTiming) { mutableStateOf(settings.alarmElapsedSpeechTiming) }
    var elapsedTemplate by remember(settings.alarmElapsedSpeechTemplate) { mutableStateOf(settings.alarmElapsedSpeechTemplate) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { ca.sekhrit.alarmpro.ui.components.AutoSizingTopAppBarTitle(Strings.get(R.string.alarm_speech_format_2)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.get(R.string.back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text(Strings.get(R.string.cancel)) }
                Button(
                    onClick = {
                        viewModel.updateSettings(
                            settings.copy(
                                alarmSpeechWithLabel = withLabel.trim().ifBlank { defaultAlarmSpeechWithLabel() },
                                alarmSpeechWithoutLabel = withoutLabel.trim(),
                                alarmElapsedSpeechTiming = elapsedTiming,
                                alarmElapsedSpeechTemplate = elapsedTemplate.trim().ifBlank { defaultAlarmElapsedSpeechTemplate() }
                            )
                        )
                        onBack()
                    },
                    modifier = Modifier.weight(1f)
                ) { Text(Strings.get(R.string.save)) }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding)
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
        ) {
            TextButton(
                onClick = {
                    withLabel = defaultAlarmSpeechWithLabel()
                    withoutLabel = defaultAlarmSpeechWithoutLabel()
                    elapsedTiming = AlarmElapsedSpeechTiming.AFTER_EACH_SNOOZE
                    elapsedTemplate = defaultAlarmElapsedSpeechTemplate()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(Strings.get(R.string.restore_defaults)) }
            Text(
                text = Strings.get(R.string.s_1_primary_speech_text),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp, bottom = 12.dp)
            )
            Text(
                text = Strings.get(R.string.use_placeholders_where_you_want_them_spoke),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            AlarmToken("\$t", "time")
            AlarmToken("\$l", Strings.get(R.string.alarm_label))
            AlarmToken("\$d", Strings.get(R.string.day_of_week_example_saturday))
            AlarmToken("\$m", Strings.get(R.string.month_and_day_example_august_15))
            AlarmToken("\$w", Strings.get(R.string.weather_example_20))
            Text(Strings.get(R.string.a_when_label_present), modifier = Modifier.padding(top = 20.dp))
            OutlinedTextField(
                value = withLabel,
                onValueChange = { withLabel = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(Strings.get(R.string.speech_text)) }
            )
            Text(Strings.get(R.string.b_when_no_label), modifier = Modifier.padding(top = 16.dp))
            Text(
                Strings.get(R.string.leave_blank_to_use_the_text_above),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedTextField(
                value = withoutLabel,
                onValueChange = { withoutLabel = it },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                label = { Text(Strings.get(R.string.speech_text)) }
            )
            Text(
                text = Strings.get(R.string.s_2_elapsed_time),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)
            )
            Text(
                text = Strings.get(R.string.spoken_after_the_primary_text_never_during),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            AlarmElapsedSpeechTiming.entries.forEach { timing ->
                Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    RadioButton(
                        selected = elapsedTiming == timing,
                        onClick = { elapsedTiming = timing }
                    )
                    Text(timing.label, modifier = Modifier.padding(start = 8.dp, top = 12.dp))
                }
            }
            AlarmToken("\$e", Strings.get(R.string.elapsed_time_example_10_minutes))
            OutlinedTextField(
                value = elapsedTemplate,
                onValueChange = { elapsedTemplate = it },
                enabled = elapsedTiming != AlarmElapsedSpeechTiming.NEVER,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp),
                label = { Text(Strings.get(R.string.elapsed_speech_text)) }
            )
        }
    }
}

@Composable
private fun AlarmToken(token: String, description: String) {
    Row(modifier = Modifier.padding(top = 10.dp)) {
        Text(token, color = WarmAmber, style = MaterialTheme.typography.bodyLarge)
        Text("  $description", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
