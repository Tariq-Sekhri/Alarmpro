package ca.sekhrit.alarmpro.ui.components

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import ca.sekhrit.alarmpro.ui.components.OutlinedButton
import androidx.compose.material3.Text
import ca.sekhrit.alarmpro.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ca.sekhrit.alarmpro.util.AlarmSoundUtils
import ca.sekhrit.alarmpro.util.Strings
import ca.sekhrit.alarmpro.R

@Composable
fun AlarmSoundPickerRow(
    soundName: String,
    pickerUri: Uri?,
    onSoundPicked: (Uri?) -> Unit,
    modifier: Modifier = Modifier,
    buttonTextPrefix: String? = null,
    inlineChoices: Boolean = false,
    title: String = Strings.get(R.string.choose_alarm_sound),
    text: String = Strings.get(R.string.choose_a_system_ringtone_or_select_any_aud),
    contentDescription: String = Strings.get(R.string.change_alarm_sound),
    pickerTitle: String = Strings.get(R.string.select_alarm_sound)
) {
    val context = LocalContext.current
    var showSourceDialog by remember { mutableStateOf(false) }
    val ringtoneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onSoundPicked(AlarmSoundUtils.parsePickerResult(result.data))
        }
    }
    val audioFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Some document providers grant access without supporting persistable permissions.
            }
            onSoundPicked(uri)
        }
    }

    if (showSourceDialog && !inlineChoices) {
        AlertDialog(
            onDismissRequest = { showSourceDialog = false },
            title = { Text(title) },
            text = { Text(text) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSourceDialog = false
                        ringtoneLauncher.launch(AlarmSoundUtils.createPickerIntent(context, pickerUri, pickerTitle))
                    }
                ) {
                    Text(Strings.get(R.string.system_ringtone))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showSourceDialog = false
                            audioFileLauncher.launch(arrayOf("audio/*"))
                        }
                    ) {
                        Text(Strings.get(R.string.audio_file))
                    }
                    TextButton(onClick = { showSourceDialog = false }) {
                        Text(Strings.get(R.string.cancel))
                    }
                }
            }
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
    OutlinedButton(
        onClick = { showSourceDialog = !showSourceDialog },
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = listOfNotNull(buttonTextPrefix, soundName).joinToString(" "),
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = contentDescription
            )
        }
    }
    if (inlineChoices && showSourceDialog) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButton(
                onClick = {
                    showSourceDialog = false
                    ringtoneLauncher.launch(AlarmSoundUtils.createPickerIntent(context, pickerUri, pickerTitle))
                },
                modifier = Modifier.weight(1f)
            ) { Text(Strings.get(R.string.system_sounds)) }
            TextButton(
                onClick = {
                    showSourceDialog = false
                    audioFileLauncher.launch(arrayOf("audio/*"))
                },
                modifier = Modifier.weight(1f)
            ) { Text(Strings.get(R.string.audio_file)) }
        }
    }
    }
}
