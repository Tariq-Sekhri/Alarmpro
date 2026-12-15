package ca.sekhrit.alarmpro.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ca.sekhrit.alarmpro.data.defaultTimerSpeechTemplate
import ca.sekhrit.alarmpro.data.TimerSpeechFormat
import ca.sekhrit.alarmpro.data.formatTimerSpeechTemplate
import ca.sekhrit.alarmpro.ui.theme.WarmAmber
import ca.sekhrit.alarmpro.viewmodel.AlarmViewModel
import ca.sekhrit.alarmpro.util.Strings
import ca.sekhrit.alarmpro.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerSpeechFormatScreen(
    onBack: () -> Unit,
    viewModel: AlarmViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsState()
    var format by remember(settings.timerSpeechFormat) { mutableStateOf(settings.timerSpeechFormat) }
    var template by remember(settings.timerSpeechTemplate) { mutableStateOf(settings.timerSpeechTemplate) }
    val preview = formatTimerSpeechTemplate(template, label = Strings.get(R.string.sample_timer_label), totalSeconds = 300)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { ca.sekhrit.alarmpro.ui.components.AutoSizingTopAppBarTitle(Strings.get(R.string.timer_speech_format_2)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.get(R.string.back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    onClick = onBack,
                    modifier = Modifier.weight(1f)
                ) { Text(Strings.get(R.string.cancel)) }
                Button(
                    onClick = {
                        viewModel.updateSettings(
                            settings.copy(
                                timerSpeechFormat = format,
                                timerSpeechTemplate = template.trim().ifBlank {
                                    defaultTimerSpeechTemplate()
                                }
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
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = Strings.get(R.string.choose_what_alarmpro_says_when_a_timer_fin),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp)
            )
            TextButton(
                onClick = {
                    format = TimerSpeechFormat.TIME_AND_LABEL
                    template = defaultTimerSpeechTemplate()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(Strings.get(R.string.restore_defaults))
            }

            Text(
                text = Strings.get(R.string.speech_format),
                style = MaterialTheme.typography.titleMedium,
                color = WarmAmber,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
            )
            TimerSpeechFormat.entries.forEach { option ->
                SpeechFormatChoice(
                    option = option,
                    selected = format == option,
                    onClick = { format = option }
                )
            }

            if (format == TimerSpeechFormat.CUSTOM) {
                Text(
                    text = Strings.get(R.string.custom_speech_text),
                    style = MaterialTheme.typography.titleMedium,
                    color = WarmAmber,
                    modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)
                )
                Text(
                    text = Strings.get(R.string.every_begins_a_special_token_everything_el),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TokenDescription(token = "\$t", description = Strings.get(R.string.timer_duration_example_10_minutes))
                TokenDescription(token = "\$l", description = Strings.get(R.string.timer_label))
                TokenDescription(token = "\$h", description = Strings.get(R.string.total_hours))
                TokenDescription(token = "\$m", description = Strings.get(R.string.remaining_minutes))
                TokenDescription(token = "\$s", description = Strings.get(R.string.remaining_seconds))
                OutlinedTextField(
                    value = template,
                    onValueChange = { template = it },
                    label = { Text(Strings.get(R.string.speech_text)) },
                    placeholder = { Text(defaultTimerSpeechTemplate()) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                )
                Text(
                    text = Strings.get(R.string.speech_preview, preview ?: Strings.get(R.string.no_speech)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )

            }
        }
    }
}

@Composable
private fun SpeechFormatChoice(
    option: TimerSpeechFormat,
    selected: Boolean,
    onClick: () -> Unit
) {
    val description = when (option) {
        TimerSpeechFormat.OFF -> Strings.get(R.string.do_not_speak_when_a_timer_finishes)
        TimerSpeechFormat.TIME -> Strings.get(R.string.speak_the_timer_duration)
        TimerSpeechFormat.LABEL -> Strings.get(R.string.speak_only_the_timer_label)
        TimerSpeechFormat.TIME_AND_LABEL -> Strings.get(R.string.speak_the_duration_then_the_label)
        TimerSpeechFormat.CUSTOM -> Strings.get(R.string.write_exactly_what_should_be_spoken)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(modifier = Modifier.padding(start = 8.dp)) {
            Text(option.label, style = MaterialTheme.typography.bodyLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TokenDescription(token: String, description: String) {
    Row(modifier = Modifier.padding(top = 8.dp)) {
        Text(token, color = WarmAmber, style = MaterialTheme.typography.bodyLarge)
        Text(
            text = "  $description",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}
