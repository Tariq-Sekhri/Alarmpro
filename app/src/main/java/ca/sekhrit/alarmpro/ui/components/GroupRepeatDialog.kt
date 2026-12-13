package ca.sekhrit.alarmpro.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ca.sekhrit.alarmpro.data.RepeatSchedule
import ca.sekhrit.alarmpro.data.RepeatType
import ca.sekhrit.alarmpro.util.RepeatCalculator
import java.time.LocalDate
import ca.sekhrit.alarmpro.util.Strings
import ca.sekhrit.alarmpro.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupRepeatDialog(
    groupLabel: String,
    schedules: List<RepeatSchedule>,
    onDismiss: () -> Unit,
    onSave: (RepeatSchedule) -> Unit
) {
    val initial = remember { schedules.firstOrNull() ?: RepeatSchedule(type = RepeatType.WEEKLY) }
    var type by remember { mutableStateOf(initial.type) }
    var days by remember {
        mutableStateOf(initial.daysOfWeek.ifEmpty { setOf(LocalDate.now().dayOfWeek.value) })
    }
    var weeks by remember { mutableStateOf(initial.weekInterval.toString()) }
    var months by remember { mutableStateOf(initial.monthInterval.toString()) }
    var monthDay by remember { mutableStateOf(initial.dayOfMonth.toString()) }
    var anchor by remember { mutableStateOf(LocalDate.ofEpochDay(initial.anchorEpochDay)) }
    val weekly = type == RepeatType.WEEKLY || type == RepeatType.INTERVAL_WEEKS
    val monthly = type == RepeatType.MONTHLY || type == RepeatType.INTERVAL_MONTHS
    val valid = (!weekly || days.isNotEmpty()) &&
        (type != RepeatType.INTERVAL_WEEKS || (weeks.toIntOrNull() ?: 0) in 1..104) &&
        (type != RepeatType.INTERVAL_MONTHS || (months.toIntOrNull() ?: 0) in 1..120) &&
        (!monthly || (monthDay.toIntOrNull() ?: 0) in 1..31)
    val schedule = RepeatSchedule(
        type = type,
        daysOfWeek = if (weekly) days else emptySet(),
        weekInterval = weeks.toIntOrNull() ?: 2,
        monthInterval = months.toIntOrNull() ?: 1,
        dayOfMonth = monthDay.toIntOrNull() ?: 1,
        anchorEpochDay = if (type == RepeatType.ONCE) LocalDate.now().toEpochDay() else anchor.toEpochDay()
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Strings.get(R.string.repeating_rules)) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(Strings.get(R.string.apply_to_all_n_alarms, schedules.size, groupLabel))
                if (schedules.distinct().size > 1) {
                    Text(Strings.get(R.string.this_group_has_different_repeat_rules_appl))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        RepeatType.ONCE to Strings.get(R.string.one_time),
                        RepeatType.DAILY to Strings.get(R.string.daily),
                        RepeatType.WEEKLY to Strings.get(R.string.weekly),
                        RepeatType.INTERVAL_WEEKS to Strings.get(R.string.every_n_weeks),
                        RepeatType.MONTHLY to Strings.get(R.string.monthly),
                        RepeatType.INTERVAL_MONTHS to Strings.get(R.string.every_n_months),
                        RepeatType.YEARLY to Strings.get(R.string.yearly)
                    ).forEach { (option, label) ->
                        FilterChip(selected = type == option, onClick = { type = option }, label = { Text(label) })
                    }
                }
                if (weekly) {
                    Text(Strings.get(R.string.days))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(Strings.get(R.string.day_mon), Strings.get(R.string.day_tue), Strings.get(R.string.day_wed), Strings.get(R.string.day_thu), Strings.get(R.string.day_fri), Strings.get(R.string.day_sat), Strings.get(R.string.day_sun)).forEachIndexed { index, label ->
                            val day = index + 1
                            FilterChip(
                                selected = day in days,
                                onClick = { days = if (day in days) days - day else days + day },
                                label = { Text(label) }
                            )
                        }
                    }
                    if (days.isEmpty()) Text(Strings.get(R.string.select_at_least_one_day), color = MaterialTheme.colorScheme.error)
                }
                if (type == RepeatType.INTERVAL_WEEKS) {
                    OutlinedTextField(
                        value = weeks, onValueChange = { weeks = it },
                        label = { Text(Strings.get(R.string.every_n_weeks_1_104)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = (weeks.toIntOrNull() ?: 0) !in 1..104
                    )
                    Text(Strings.get(R.string.starting_from))
                    YearlyDatePickerField(date = anchor, onDateSelected = { anchor = it })
                }
                if (type == RepeatType.INTERVAL_MONTHS) {
                    OutlinedTextField(
                        value = months, onValueChange = { months = it },
                        label = { Text(Strings.get(R.string.every_n_months_1_120)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = (months.toIntOrNull() ?: 0) !in 1..120
                    )
                    Text(Strings.get(R.string.starting_from))
                    YearlyDatePickerField(date = anchor, onDateSelected = { anchor = it })
                }
                if (monthly) {
                    OutlinedTextField(
                        value = monthDay, onValueChange = { monthDay = it },
                        label = { Text(Strings.get(R.string.day_of_month_1_31)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = (monthDay.toIntOrNull() ?: 0) !in 1..31
                    )
                    Text(Strings.get(R.string.shorter_months_use_their_last_day))
                }
                if (type == RepeatType.YEARLY) {
                    Text(Strings.get(R.string.date))
                    YearlyDatePickerField(date = anchor, onDateSelected = { anchor = it })
                }
                if (type == RepeatType.ONCE) Text(Strings.get(R.string.each_alarm_runs_once_at_its_next_upcoming))
                if (valid) Text(RepeatCalculator.summary(schedule), color = MaterialTheme.colorScheme.primary)
                Text(Strings.get(R.string.pending_skips_and_snoozes_will_be_cleared))
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(schedule) }, enabled = valid && schedules.isNotEmpty()) { Text(Strings.get(R.string.apply_to_group)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Strings.get(R.string.cancel)) } }
    )
}
