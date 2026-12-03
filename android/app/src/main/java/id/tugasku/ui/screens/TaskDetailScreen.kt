@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package id.tugasku.ui.screens

import id.tugasku.ui.components.AppCard
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import id.tugasku.ui.components.LocalMembers
import id.tugasku.ui.components.MemberAvatar
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.tugasku.R
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Timelapse
import androidx.compose.material3.LinearProgressIndicator
import id.tugasku.ui.components.TextDialog
import id.tugasku.ui.components.formatClock
import id.tugasku.ui.components.formatDuration
import id.tugasku.ui.components.rememberElapsed
import id.tugasku.ui.components.statusColor
import id.tugasku.ui.components.statusLabel
import id.tugasku.core.Dates
import id.tugasku.data.db.ReminderEntity
import id.tugasku.data.db.TaskEntity
import id.tugasku.domain.recurrence.RRule
import id.tugasku.reminders.ReminderScheduler
import id.tugasku.ui.components.CompleteCheckbox
import id.tugasku.ui.components.ConfirmDialog
import id.tugasku.ui.components.DateDialog
import id.tugasku.ui.components.LabelDialog
import id.tugasku.ui.components.MarkdownText
import id.tugasku.ui.components.ProjectDialog
import id.tugasku.ui.components.RecurrenceDialog
import id.tugasku.ui.components.ReminderDialog
import id.tugasku.ui.components.SectionHeader
import id.tugasku.ui.components.TimeDialog
import id.tugasku.ui.components.dateLabel
import id.tugasku.ui.components.describeRule
import id.tugasku.ui.components.offsetLabel
import id.tugasku.ui.theme.PriorityColors
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CheckboxDefaults
import id.tugasku.ui.components.AppTextField
import id.tugasku.ui.components.AppButton
import id.tugasku.ui.components.AttachButton
import id.tugasku.ui.components.AttachmentList
import id.tugasku.ui.components.ButtonKind
import id.tugasku.ui.components.rememberAttachmentLauncher
import id.tugasku.ui.components.FieldStatus
import id.tugasku.ui.components.rememberHaptics
import id.tugasku.ui.theme.Tokens
import java.time.LocalDate

private enum class Picker { PIC, START, TIME, DEADLINE, PROJECT, REPEAT, REMINDER, REMINDER_DATE, REMINDER_TIME, LABELS, DELETE, ESTIMATE }

@Composable
fun TaskDetailScreen(taskId: String, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val actions = rememberTaskActions()
    val haptics = rememberHaptics()
    val repo = actions.graph.repository
    val task by remember(taskId) { repo.task(taskId) }.collectAsStateWithLifecycle(null)
    val subtasks by remember(taskId) { repo.subtasks(taskId) }.collectAsStateWithLifecycle(emptyList())
    val checklist by remember(taskId) { repo.checklist(taskId) }.collectAsStateWithLifecycle(emptyList())
    val labels by remember(taskId) { repo.labelsFor(taskId) }.collectAsStateWithLifecycle(emptyList())
    val allLabels by remember { repo.labels() }.collectAsStateWithLifecycle(emptyList())
    val reminders by remember(taskId) { repo.reminders(taskId) }.collectAsStateWithLifecycle(emptyList())
    val projects by remember { repo.projects() }.collectAsStateWithLifecycle(emptyList())
    val sections by remember { repo.allSections() }.collectAsStateWithLifecycle(emptyList())
    val attachments by remember(taskId) { repo.taskAttachments(taskId) }.collectAsStateWithLifecycle(emptyList())
    val launcher = rememberAttachmentLauncher(projectId = null, taskId = taskId)
    val timer by remember { repo.runningTimer() }.collectAsStateWithLifecycle(null)
    val entries by remember(taskId) { repo.timeEntries(taskId) }.collectAsStateWithLifecycle(emptyList())
    val t = task ?: return

    var title by remember(taskId) { mutableStateOf(t.title) }
    var notes by remember(taskId) { mutableStateOf(t.notes) }
    var editingNotes by remember(taskId) { mutableStateOf(t.notes.isBlank()) }
    var picker by remember { mutableStateOf<Picker?>(null) }
    val members = LocalMembers.current
    var reminderDate by remember { mutableStateOf<LocalDate?>(null) }
    var newSubtask by remember { mutableStateOf("") }
    var newItem by remember { mutableStateOf("") }

    val latestTitle by rememberUpdatedState(title)
    val latestNotes by rememberUpdatedState(notes)
    fun saveText() {
        val ti = latestTitle.trim()
        val no = latestNotes
        actions.graph.launch {
            repo.updateTask(taskId) { if (ti.isNotEmpty()) it.copy(title = ti, notes = no) else it.copy(notes = no) }
        }
    }
    LaunchedEffect(title, notes) {
        delay(800)
        if (title.trim() != t.title || notes != t.notes) saveText()
    }
    DisposableEffect(taskId) { onDispose { saveText() } }

    fun update(transform: (TaskEntity) -> TaskEntity) = actions.graph.launch { repo.updateTask(taskId, transform) }

    val project = projects.firstOrNull { it.id == t.projectId }
    val section = sections.firstOrNull { it.id == t.sectionId }
    val start = Dates.parseDate(t.startDate)
    val deadline = Dates.parseDate(t.deadline)
    val rule = RRule.parse(t.rrule)

    val today = remember { LocalDate.now() }
    val done = t.completedAt != null || taskId in actions.completing
    var more by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                title = {
                    AssistChip(
                        onClick = { picker = Picker.PROJECT },
                        label = {
                            Text(
                                project?.name?.let { name -> section?.let { "$name / ${it.name}" } ?: name } ?: stringResource(R.string.inbox),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = { Icon(Icons.Outlined.Folder, null, Modifier.size(18.dp)) },
                    )
                },
                actions = {
                    IconButton(onClick = { saveText(); actions.share(listOf(taskId)) }) { Icon(Icons.Outlined.Share, stringResource(R.string.share)) }
                    IconButton(onClick = { picker = Picker.DELETE }) { Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.delete)) }
                },
            )
        },
    ) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).imePadding().verticalScroll(rememberScrollState())
                .padding(start = Tokens.edge, end = Tokens.edge, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(Tokens.gapM),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                CompleteCheckbox(done, t.priority, onToggle = { actions.toggle(t) }, modifier = Modifier.padding(top = 4.dp), title = t.title)
                TextField(
                    value = title,
                    onValueChange = { title = it.replace("\n", " ") },
                    textStyle = MaterialTheme.typography.titleLarge.copy(textDecoration = if (done) TextDecoration.LineThrough else null),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    modifier = Modifier.weight(1f),
                    isError = title.isBlank(),
                    supportingText = if (title.isBlank()) ({ Text(stringResource(R.string.error_title_kept), color = Tokens.status.danger) }) else null,
                )
            }

            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Tokens.gapS)) {
                TaskEntity.STATUSES.forEach { st ->
                    FilterChip(
                        selected = t.effectiveStatus == st,
                        onClick = { actions.graph.launch { repo.setStatus(taskId, st) } },
                        label = { Text(stringResource(statusLabel(st))) },
                        leadingIcon = { Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor(st))) },
                    )
                }
            }

            DetailCard(stringResource(R.string.details)) {
                val assignee = members[t.assigneeId]
                InfoRow(
                    label = stringResource(R.string.pic),
                    value = assignee?.name ?: stringResource(R.string.no_pic),
                    leading = { MemberAvatar(assignee, size = 24.dp) },
                    onClear = if (assignee != null) ({ update { it.copy(assigneeId = null) } }) else null,
                ) { picker = Picker.PIC }
                InfoRow(
                    label = stringResource(R.string.deadline),
                    value = deadline?.let { dateLabel(it, today) } ?: stringResource(R.string.none),
                    icon = Icons.Outlined.Flag,
                    valueColor = when {
                        deadline == null || done -> null
                        deadline < today -> Tokens.status.danger
                        deadline <= today.plusDays(1) -> Tokens.status.warning
                        else -> null
                    },
                    onClear = if (deadline != null) ({ update { it.copy(deadline = null) } }) else null,
                ) { picker = Picker.DEADLINE }
                InfoRow(
                    label = stringResource(R.string.when_label),
                    value = start?.let { dateLabel(it, today) } ?: stringResource(R.string.no_date),
                    icon = Icons.Outlined.CalendarMonth,
                    onClear = if (start != null) ({ update { it.copy(startDate = null, startTime = null) } }) else null,
                ) { picker = Picker.START }
                if (start != null) {
                    InfoRow(
                        label = stringResource(R.string.time),
                        value = t.startTime ?: stringResource(R.string.no_time),
                        icon = Icons.Outlined.Schedule,
                        onClear = if (t.startTime != null) ({ update { it.copy(startTime = null, durationMinutes = null) } }) else null,
                    ) { picker = Picker.TIME }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = Tokens.gapM, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.PriorityHigh, null, Modifier.size(20.dp), tint = PriorityColors.of(t.priority))
                    Text(stringResource(R.string.project_priority), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = Tokens.gapM).weight(1f))
                    (1..4).forEach { n ->
                        val on = t.priority == n
                        Box(
                            Modifier.padding(start = 4.dp).sizeIn(minWidth = 44.dp, minHeight = 44.dp).clip(RoundedCornerShape(8.dp))
                                .background(if (on) PriorityColors.of(n) else Color.Transparent)
                                .clickable { update { it.copy(priority = n) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("P$n", style = MaterialTheme.typography.labelLarge, color = if (on) MaterialTheme.colorScheme.onPrimary else if (n == 4) MaterialTheme.colorScheme.onSurfaceVariant else PriorityColors.of(n))
                        }
                    }
                }
                InfoRow(label = stringResource(R.string.repeat), value = describeRule(rule, t.repeatFromCompletion), icon = Icons.Outlined.Repeat) { picker = Picker.REPEAT }
                InfoRow(
                    label = stringResource(R.string.reminders),
                    value = if (reminders.isEmpty()) stringResource(R.string.add) else stringResource(R.string.reminder_count, reminders.size),
                    icon = Icons.Outlined.Notifications,
                ) { picker = Picker.REMINDER }
                if (reminders.isNotEmpty()) {
                    FlowRow(Modifier.padding(start = 44.dp, end = Tokens.gapM, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        reminders.forEach { r ->
                            InputChip(
                                selected = false,
                                onClick = { actions.graph.launch { repo.removeReminder(r) } },
                                label = { Text(ReminderScheduler.triggerAt(r, t)?.let { Dates.dateTime(it) } ?: offsetLabel(r.offsetMinutes ?: 0)) },
                                trailingIcon = { Icon(Icons.Filled.Close, stringResource(R.string.delete), Modifier.size(16.dp)) },
                            )
                        }
                    }
                }
                InfoRow(
                    label = stringResource(R.string.labels),
                    value = labels.joinToString(", ") { it.name }.ifBlank { stringResource(R.string.none) },
                    icon = Icons.Outlined.Label,
                ) { picker = Picker.LABELS }
            }

            DetailCard(
                stringResource(R.string.notes),
                action = {
                    IconButton(onClick = { if (editingNotes) saveText(); editingNotes = !editingNotes }) {
                        Icon(if (editingNotes) Icons.Outlined.Visibility else Icons.Outlined.Edit, stringResource(if (editingNotes) R.string.preview else R.string.edit))
                    }
                },
            ) {
                if (editingNotes) {
                    AppTextField(
                        value = notes,
                        onValueChange = { notes = it.take(MAX_NOTES) },
                        placeholder = stringResource(R.string.notes_hint),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Tokens.gapM).padding(bottom = Tokens.gapM),
                        singleLine = false,
                        minLines = 3,
                        status = if (notes.length > MAX_NOTES * 9 / 10) FieldStatus.Warning(stringResource(R.string.warning_notes_long, notes.length, MAX_NOTES)) else FieldStatus.Normal,
                    )
                } else {
                    MarkdownText(notes, Modifier.fillMaxWidth().clickable { editingNotes = true }.padding(start = Tokens.gapM, end = Tokens.gapM, bottom = Tokens.gapM))
                }
            }

            if (t.parentId == null) {
                DetailCard(stringResource(R.string.subtasks), count = if (subtasks.isEmpty()) null else "${subtasks.count { it.task.completedAt != null }}/${subtasks.size}") {
                    subtasks.forEach { row ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onOpen(row.task.id) }.padding(end = Tokens.gapM)) {
                            CompleteCheckbox(row.task.completedAt != null || row.task.id in actions.completing, row.task.priority, onToggle = { actions.toggle(row.task) }, title = row.task.title)
                            Text(
                                row.task.title,
                                style = MaterialTheme.typography.bodyMedium,
                                textDecoration = if (row.task.completedAt != null) TextDecoration.LineThrough else null,
                                modifier = Modifier.weight(1f),
                            )
                            row.task.assigneeId?.let { members[it] }?.let { MemberAvatar(it, size = 22.dp) }
                        }
                    }
                    AddLine(newSubtask, { newSubtask = it }, stringResource(R.string.add_subtask)) {
                        val text = newSubtask
                        newSubtask = ""
                        actions.graph.launch {
                            repo.createTask(id.tugasku.data.TaskDraft(title = text, parentId = taskId, projectId = t.projectId, sectionId = t.sectionId, assigneeId = t.assigneeId))
                        }
                    }
                }
            }

            DetailCard(stringResource(R.string.checklist), count = if (checklist.isEmpty()) null else "${checklist.count { it.done }}/${checklist.size}") {
                checklist.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp)) {
                        Checkbox(
                            item.done,
                            { checked ->
                                if (checked) haptics.confirm() else haptics.tick()
                                actions.graph.launch { repo.updateChecklistItem(item.id) { it.copy(done = checked) } }
                            },
                            colors = CheckboxDefaults.colors(checkedColor = Tokens.status.success),
                        )
                        Text(
                            item.text,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                            textDecoration = if (item.done) TextDecoration.LineThrough else null,
                            color = if (item.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                        IconButton(onClick = { actions.graph.launch { repo.deleteChecklistItem(item.id) } }) {
                            Icon(Icons.Filled.Close, stringResource(R.string.delete), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                AddLine(newItem, { newItem = it }, stringResource(R.string.add_checklist_item)) {
                    val text = newItem
                    newItem = ""
                    actions.graph.launch { repo.addChecklistItem(taskId, text) }
                }
            }

            DetailCard(
                stringResource(R.string.attachments),
                count = attachments.size.takeIf { it > 0 }?.toString(),
                action = { AttachButton(launcher, kind = ButtonKind.TEXT) },
            ) {
                if (attachments.isEmpty()) {
                    Text(
                        stringResource(R.string.attachments_none),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = Tokens.gapM, end = Tokens.gapM, bottom = Tokens.gapM),
                    )
                } else {
                    AttachmentList(attachments, showProject = false)
                }
            }

            DetailCard(
                stringResource(R.string.more_options),
                action = {
                    IconButton(onClick = { more = !more }) {
                        Icon(if (more) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, stringResource(R.string.more_options))
                    }
                },
            ) {
                if (more) {
                    val runningHere = timer?.entry?.taskId == taskId
                    val finishedMs = entries.sumOf { e -> e.endedAt?.let { it - e.startedAt } ?: 0L }
                    val liveMs = timer?.takeIf { runningHere }?.let { rememberElapsed(it.entry.startedAt) } ?: 0L
                    val totalMs = finishedMs + liveMs
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = Tokens.gapM, vertical = 4.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.time_tracking), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(formatClock(totalMs), style = MaterialTheme.typography.titleMedium)
                            Text(
                                t.estimateMinutes?.let { stringResource(R.string.estimate_of, formatDuration(it * 60_000L)) } ?: stringResource(R.string.estimate_set),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable { picker = Picker.ESTIMATE }.padding(vertical = 14.dp),
                            )
                        }
                        AppButton(
                            stringResource(if (runningHere) R.string.timer_stop else R.string.timer_start),
                            onClick = { actions.graph.launch { if (runningHere) repo.stopTimer() else repo.startTimer(taskId) } },
                            kind = if (runningHere) ButtonKind.TONAL else ButtonKind.OUTLINED,
                            icon = if (runningHere) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                        )
                    }
                    ToggleRow(stringResource(R.string.someday), t.someday) { on -> update { it.copy(someday = on, startDate = if (on) null else it.startDate, startTime = if (on) null else it.startTime) } }
                    if (start != null) ToggleRow(stringResource(R.string.this_evening), t.evening) { on -> update { it.copy(evening = on) } }
                }
            }

            Text(
                stringResource(R.string.created_at, Dates.dateTime(t.meta.createdAt)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    TaskActionDialogs(actions)

    when (picker) {
        Picker.PIC -> MemberPickerDialog(members.values.toList(), t.assigneeId, { id -> picker = null; update { it.copy(assigneeId = id) } }, { picker = null })
        Picker.START -> DateDialog(start, { d -> picker = null; update { it.copy(startDate = d?.toString(), someday = if (d != null) false else it.someday, startTime = if (d == null) null else it.startTime) } }, { picker = null })
        Picker.TIME -> TimeDialog(Dates.parseTime(t.startTime), { tm -> picker = null; update { it.copy(startTime = tm?.let(Dates::formatTime)) } }, { picker = null })
        Picker.DEADLINE -> DateDialog(deadline, { d -> picker = null; update { it.copy(deadline = d?.toString()) } }, { picker = null })
        Picker.PROJECT -> ProjectDialog(projects, sections, { pid, sid -> picker = null; update { it.copy(projectId = pid, sectionId = sid) } }, { picker = null })
        Picker.REPEAT -> RecurrenceDialog(rule, t.repeatFromCompletion, start ?: deadline, { r, fromDone ->
            picker = null
            update {
                it.copy(
                    rrule = r?.format(), repeatFromCompletion = fromDone,
                    startDate = if (r != null && it.startDate == null && it.deadline == null) (r.nextAfter(LocalDate.now(), LocalDate.now().minusDays(1)) ?: LocalDate.now()).toString() else it.startDate,
                )
            }
        }, { picker = null })
        Picker.REMINDER -> ReminderDialog(
            hasAnchor = start != null || deadline != null,
            onRelative = { m -> picker = null; actions.graph.launch { repo.addReminder(taskId, offsetMinutes = m) } },
            onAbsolute = { picker = Picker.REMINDER_DATE },
            onDismiss = { picker = null },
        )
        Picker.REMINDER_DATE -> DateDialog(start ?: LocalDate.now(), { d ->
            if (d == null) picker = null else { reminderDate = d; picker = Picker.REMINDER_TIME }
        }, { picker = null }, allowClear = false)
        Picker.REMINDER_TIME -> TimeDialog(Dates.parseTime(t.startTime), { tm ->
            picker = null
            val d = reminderDate
            if (tm != null && d != null) actions.graph.launch { repo.addReminder(taskId, atMillis = Dates.toMillis(d, tm)) }
        }, { picker = null })
        Picker.LABELS -> LabelDialog(
            all = allLabels,
            selected = labels.map { it.id }.toSet(),
            onCreate = { name -> actions.graph.launch { repo.createLabel(name) } },
            onDone = { ids -> picker = null; actions.graph.launch { repo.setLabels(taskId, ids) } },
            onDismiss = { picker = null },
        )
        Picker.DELETE -> ConfirmDialog(
            stringResource(R.string.delete_task_title), stringResource(R.string.delete_task_text), stringResource(R.string.delete),
            onConfirm = { picker = null; actions.delete(listOf(taskId)); onBack() },
            onDismiss = { picker = null },
        )
        Picker.ESTIMATE -> {
            val invalid = stringResource(R.string.error_estimate)
            TextDialog(
                stringResource(R.string.estimate_hours),
                initial = t.estimateMinutes?.let { (it / 60f).toString().removeSuffix(".0") } ?: "",
                validate = { v -> if (v.isBlank() || v.replace(',', '.').toFloatOrNull()?.let { it > 0 } == true) FieldStatus.Normal else FieldStatus.Error(invalid) },
                onConfirm = { v ->
                    picker = null
                    val minutes = v.replace(',', '.').toFloatOrNull()?.let { (it * 60).toInt() }?.takeIf { it > 0 }
                    update { it.copy(estimateMinutes = minutes) }
                },
                onDismiss = { picker = null },
            )
        }
        null -> Unit
    }
}

/** A titled white card; the header carries an optional count and one action. */
@Composable
private fun DetailCard(title: String, count: String? = null, action: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    AppCard(Modifier.fillMaxWidth(), padding = 0.dp) {
        Row(Modifier.fillMaxWidth().padding(start = Tokens.gapM, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(vertical = 10.dp))
            count?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp)) }
            Spacer(Modifier.weight(1f))
            action()
        }
        content()
    }
}

/** Label on the left, value on the right; the whole row opens the editor, the cross clears it. */
@Composable
private fun InfoRow(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
    valueColor: Color? = null,
    onClear: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(onClick = onClick).padding(start = Tokens.gapM, end = if (onClear != null) 0.dp else Tokens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (leading != null) leading() else icon?.let { Icon(it, null, Modifier.size(20.dp), tint = valueColor ?: MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = Tokens.gapM).weight(0.42f))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor ?: MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.58f),
        )
        if (onClear != null) {
            IconButton(onClick = onClear) { Icon(Icons.Filled.Close, stringResource(R.string.clear), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun ToggleRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = Tokens.gapM, end = Tokens.gapS), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(on, onChange)
    }
}

@Composable
private fun AddLine(value: String, onValue: (String) -> Unit, hint: String, onAdd: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = Tokens.gapM, end = Tokens.gapS, bottom = 4.dp)) {
        Icon(Icons.Filled.Add, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        TextField(
            value = value,
            onValueChange = onValue,
            placeholder = { Text(hint, color = Tokens.placeholder) },
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (value.isNotBlank()) onAdd() }),
            modifier = Modifier.weight(1f),
        )
    }
}

private const val MAX_NOTES = 10_000
