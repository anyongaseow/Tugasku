@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package id.tugasku.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.runtime.LaunchedEffect
import id.tugasku.ui.theme.Tokens
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.tugasku.R
import id.tugasku.data.db.ProjectEntity
import id.tugasku.data.db.SectionEntity
import id.tugasku.domain.recurrence.Freq
import id.tugasku.domain.recurrence.RRule
import id.tugasku.domain.recurrence.WeekdayNum
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@Composable
fun DateDialog(
    initial: LocalDate?,
    onPick: (LocalDate?) -> Unit,
    onDismiss: () -> Unit,
    allowClear: Boolean = true,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.atStartOfDay()?.toInstant(ZoneOffset.UTC)?.toEpochMilli(),
    )
    val today = LocalDate.now()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                onPick(state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() })
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SuggestionChip(onClick = { onPick(today) }, label = { Text(stringResource(R.string.today)) })
            SuggestionChip(onClick = { onPick(today.plusDays(1)) }, label = { Text(stringResource(R.string.tomorrow)) })
            SuggestionChip(
                onClick = { onPick(today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))) },
                label = { Text(stringResource(R.string.next_week)) },
            )
            if (allowClear) SuggestionChip(onClick = { onPick(null) }, label = { Text(stringResource(R.string.no_date)) })
        }
        DatePicker(state = state, showModeToggle = true)
    }
}

@Composable
fun TimeDialog(initial: LocalTime?, onPick: (LocalTime?) -> Unit, onDismiss: () -> Unit) {
    val start = initial ?: LocalTime.of(9, 0)
    val state = rememberTimePickerState(start.hour, start.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = {
            Row {
                if (initial != null) TextButton(onClick = { onPick(null) }) { Text(stringResource(R.string.no_time)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
        text = { TimePicker(state = state) },
    )
}

@Composable
fun TextDialog(
    title: String,
    initial: String = "",
    confirm: String = stringResource(R.string.save),
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    validate: (String) -> FieldStatus = { FieldStatus.Normal },
) {
    var value by remember { mutableStateOf(initial) }
    var submitted by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val emptyError = stringResource(R.string.error_name_empty)
    val status = when {
        submitted && value.isBlank() -> FieldStatus.Error(emptyError)
        value.isNotBlank() -> validate(value.trim())
        else -> FieldStatus.Normal
    }
    val submit: () -> Unit = {
        submitted = true
        if (value.isBlank() || status is FieldStatus.Error) haptics.reject() else onConfirm(value.trim())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            AppTextField(
                value = value,
                onValueChange = { value = it },
                status = status,
                focusRequester = focus,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
            )
        },
        confirmButton = { AppButton(confirm, onClick = submit, kind = ButtonKind.TEXT, enabled = status !is FieldStatus.Error) },
        dismissButton = { AppButton(stringResource(R.string.cancel), onClick = onDismiss, kind = ButtonKind.TEXT) },
    )
}

/** [destructive] paints the confirm button red, so a delete never looks like a save. */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { AppButton(confirm, onClick = onConfirm, kind = if (destructive) ButtonKind.DANGER else ButtonKind.PRIMARY) },
        dismissButton = { AppButton(stringResource(R.string.cancel), onClick = onDismiss, kind = ButtonKind.TEXT) },
    )
}

@Composable
fun ProjectDialog(
    projects: List<ProjectEntity>,
    sections: List<SectionEntity>,
    onPick: (projectId: String?, sectionId: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.move_to_project)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                item {
                    PickRow(stringResource(R.string.inbox), Icons.Outlined.Inbox, indent = false) { onPick(null, null) }
                }
                items(projects, key = { it.id }) { p ->
                    Column {
                        PickRow(p.name, Icons.Outlined.Folder, indent = false) { onPick(p.id, null) }
                        sections.filter { it.projectId == p.id }.forEach { s ->
                            PickRow(s.name, null, indent = true) { onPick(p.id, s.id) }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun PickRow(name: String, icon: ImageVector?, indent: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = if (indent) 32.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(Tokens.iconBody), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(name, style = if (indent) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge)
    }
}

fun weekdayName(day: DayOfWeek): String = day.getDisplayName(TextStyle.SHORT, Locale.getDefault())

@Composable
fun describeRule(rule: RRule?, fromCompletion: Boolean): String {
    if (rule == null) return stringResource(R.string.repeat_none)
    val unit = when (rule.freq) {
        Freq.DAILY -> pluralStringResource(R.plurals.unit_day, rule.interval)
        Freq.WEEKLY -> pluralStringResource(R.plurals.unit_week, rule.interval)
        Freq.MONTHLY -> pluralStringResource(R.plurals.unit_month, rule.interval)
        Freq.YEARLY -> pluralStringResource(R.plurals.unit_year, rule.interval)
    }
    val base = if (rule.interval > 1) stringResource(R.string.every_n, rule.interval, unit) else stringResource(R.string.every_one, unit)
    val lastFmt = stringResource(R.string.weekday_last)
    val nthFmt = stringResource(R.string.weekday_nth)
    val days = rule.byDay.joinToString(", ") {
        val name = weekdayName(it.day)
        when (val n = it.ordinal) {
            null -> name
            -1 -> lastFmt.format(name)
            else -> nthFmt.format(n, name)
        }
    }
    val monthDays = rule.byMonthDay.joinToString(", ")
    return buildString {
        append(base)
        if (days.isNotEmpty()) append(" · ").append(days)
        if (monthDays.isNotEmpty()) append(" · ").append(stringResource(R.string.on_day, monthDays))
        if (fromCompletion) append(" · ").append(stringResource(R.string.after_completion))
    }
}

@Composable
fun RecurrenceDialog(
    initial: RRule?,
    initialFromCompletion: Boolean,
    startDate: LocalDate?,
    onPick: (RRule?, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var freq by remember { mutableStateOf(initial?.freq ?: Freq.WEEKLY) }
    var interval by remember { mutableIntStateOf(initial?.interval ?: 1) }
    var days by remember { mutableStateOf(initial?.byDay?.map { it.day }?.toSet() ?: setOfNotNull(startDate?.dayOfWeek)) }
    var monthDay by remember { mutableStateOf(initial?.byMonthDay?.firstOrNull()?.toString() ?: startDate?.dayOfMonth?.toString().orEmpty()) }
    var fromCompletion by remember { mutableStateOf(initialFromCompletion) }
    val day = monthDay.toIntOrNull()
    val monthDayStatus = when {
        monthDay.isEmpty() -> FieldStatus.Hint(stringResource(R.string.hint_month_day_empty))
        day == null || day !in 1..31 -> FieldStatus.Error(stringResource(R.string.error_month_day))
        day >= 29 -> FieldStatus.Warning(stringResource(R.string.warning_short_month))
        else -> FieldStatus.Normal
    }
    val weekStatus = if (days.isEmpty()) FieldStatus.Warning(stringResource(R.string.warning_no_weekday)) else FieldStatus.Normal
    val invalid = freq == Freq.MONTHLY && !fromCompletion && monthDayStatus is FieldStatus.Error
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.repeat)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Freq.entries.forEach { f ->
                        FilterChip(
                            selected = freq == f,
                            onClick = { freq = f },
                            label = {
                                Text(
                                    stringResource(
                                        when (f) {
                                            Freq.DAILY -> R.string.freq_daily
                                            Freq.WEEKLY -> R.string.freq_weekly
                                            Freq.MONTHLY -> R.string.freq_monthly
                                            Freq.YEARLY -> R.string.freq_yearly
                                        },
                                    ),
                                )
                            },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.every_label))
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = interval.toString(),
                        onValueChange = { v -> v.filter(Char::isDigit).take(3).toIntOrNull()?.let { interval = it.coerceAtLeast(1) } },
                        singleLine = true,
                        modifier = Modifier.width(80.dp),
                    )
                }
                if (freq == Freq.WEEKLY && !fromCompletion) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DayOfWeek.entries.forEach { d ->
                            FilterChip(selected = d in days, onClick = { days = if (d in days) days - d else days + d }, label = { Text(weekdayName(d)) })
                        }
                    }
                }
                if (freq == Freq.MONTHLY && !fromCompletion) {
                    AppTextField(
                        value = monthDay,
                        onValueChange = { monthDay = it.filter(Char::isDigit).take(2) },
                        label = stringResource(R.string.day_of_month),
                        status = monthDayStatus,
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    )
                }
                if (freq == Freq.WEEKLY && !fromCompletion) StatusBanner(weekStatus)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = fromCompletion, onCheckedChange = { fromCompletion = it })
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.repeat_after_completion))
                }
            }
        },
        confirmButton = {
            AppButton(stringResource(R.string.ok), kind = ButtonKind.TEXT, enabled = !invalid, onClick = {
                val byDay = if (freq == Freq.WEEKLY && !fromCompletion) days.sorted().map { WeekdayNum(null, it) } else emptyList()
                val byMonthDay = if (freq == Freq.MONTHLY && !fromCompletion) listOfNotNull(monthDay.toIntOrNull()?.coerceIn(1, 31)) else emptyList()
                onPick(RRule(freq, interval, byDay, byMonthDay), fromCompletion)
            })
        },
        dismissButton = {
            Row {
                if (initial != null) TextButton(onClick = { onPick(null, false) }) { Text(stringResource(R.string.repeat_none)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

/** Relative offsets in minutes before the task's start; null picks a fixed date and time instead. */
val REMINDER_OFFSETS = listOf(0, 10, 30, 60, 24 * 60)

@Composable
fun offsetLabel(minutes: Int): String = when {
    minutes == 0 -> stringResource(R.string.at_start_time)
    minutes % (24 * 60) == 0 -> (minutes / (24 * 60)).let { pluralStringResource(R.plurals.days_before, it, it) }
    minutes % 60 == 0 -> (minutes / 60).let { pluralStringResource(R.plurals.hours_before, it, it) }
    else -> stringResource(R.string.minutes_before, minutes)
}

@Composable
fun ReminderDialog(
    hasAnchor: Boolean,
    onRelative: (Int) -> Unit,
    onAbsolute: () -> Unit,
    onDismiss: () -> Unit,
) {
    var choice by remember { mutableIntStateOf(if (hasAnchor) 0 else -1) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_reminder)) },
        text = {
            Column {
                if (!hasAnchor) {
                    Text(stringResource(R.string.reminder_needs_date), style = MaterialTheme.typography.bodySmall)
                }
                REMINDER_OFFSETS.forEachIndexed { i, minutes ->
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = hasAnchor) { choice = i }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = choice == i, onClick = { choice = i }, enabled = hasAnchor)
                        Text(offsetLabel(minutes))
                    }
                }
                Row(
                    Modifier.fillMaxWidth().clickable { choice = -1 }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = choice == -1, onClick = { choice = -1 })
                    Text(stringResource(R.string.pick_date_time))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (choice >= 0) onRelative(REMINDER_OFFSETS[choice]) else onAbsolute()
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun LabelDialog(
    all: List<id.tugasku.data.db.LabelEntity>,
    selected: Set<String>,
    onCreate: (String) -> Unit,
    onDone: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var picked by remember(selected) { mutableStateOf(selected) }
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.labels)) },
        text = {
            Column {
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(all, key = { it.id }) { l ->
                        Row(
                            Modifier.fillMaxWidth().clickable { picked = if (l.id in picked) picked - l.id else picked + l.id },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = l.id in picked, onCheckedChange = { picked = if (it) picked + l.id else picked - l.id })
                            Spacer(Modifier.width(8.dp))
                            Text(l.name)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it.replace(" ", "_") },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.new_label), color = Tokens.placeholder) },
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onCreate(newName); newName = "" }, enabled = newName.isNotBlank()) {
                        Text(stringResource(R.string.add))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(picked) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
