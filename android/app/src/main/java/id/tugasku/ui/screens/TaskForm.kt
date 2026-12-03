@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package id.tugasku.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.tugasku.R
import id.tugasku.TugaskuApp
import id.tugasku.data.TaskDraft
import id.tugasku.ui.components.AppButton
import id.tugasku.ui.components.AppSheet
import id.tugasku.ui.components.AppTextField
import id.tugasku.ui.components.ButtonKind
import id.tugasku.ui.components.DateDialog
import id.tugasku.ui.components.FieldStatus
import id.tugasku.ui.components.SheetSection
import id.tugasku.ui.components.dateLabel
import id.tugasku.ui.theme.PriorityColors
import id.tugasku.ui.theme.Tokens
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * The new-task form: the name first, then where it belongs, who owns it and when it is due,
 * then the pieces (subtasks) and any notes. Subtasks are saved as child tasks of the new one.
 */
@Composable
fun NewTaskSheet(defaultProjectId: String?, defaultDate: LocalDate?, onDismiss: () -> Unit) {
    val graph = TugaskuApp.graph(androidx.compose.ui.platform.LocalContext.current)
    val repo = graph.repository
    val projects by remember { repo.projects() }.collectAsStateWithLifecycle(emptyList())
    val members by remember { repo.members() }.collectAsStateWithLifecycle(emptyList())
    val today = remember { LocalDate.now() }

    var title by remember { mutableStateOf("") }
    var projectId by remember { mutableStateOf(defaultProjectId) }
    var pic by remember { mutableStateOf<String?>(null) }
    var deadline by remember { mutableStateOf<LocalDate?>(null) }
    var priority by remember { mutableIntStateOf(4) }
    var notes by remember { mutableStateOf("") }
    val subtasks = remember { mutableStateListOf<String>() }
    var nextSubtask by remember { mutableStateOf("") }
    var pickingDate by remember { mutableStateOf(false) }
    var tried by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    // Picking a project defaults the PIC to the project's owner, until the user picks someone else.
    var picTouched by remember { mutableStateOf(false) }
    LaunchedEffect(projectId, projects) {
        if (!picTouched) pic = projects.firstOrNull { it.id == projectId }?.picId
    }

    val save = {
        tried = true
        if (title.isNotBlank()) {
            val parts = (subtasks + nextSubtask).map { it.trim() }.filter { it.isNotEmpty() }
            onDismiss()
            graph.launch {
                val id = repo.createTask(
                    TaskDraft(
                        title = title.trim(),
                        notes = notes.trim(),
                        projectId = projectId,
                        priority = priority,
                        deadline = deadline,
                        startDate = defaultDate,
                        assigneeId = pic,
                    ),
                )
                parts.forEach { repo.createTask(TaskDraft(title = it, parentId = id, projectId = projectId, assigneeId = pic)) }
            }
        }
    }

    AppSheet(
        title = stringResource(R.string.new_task),
        onDismiss = onDismiss,
        confirm = stringResource(R.string.save_task),
        onConfirm = save,
        keepOpen = title.isNotBlank() || notes.isNotBlank() || nextSubtask.isNotBlank() || subtasks.isNotEmpty(),
    ) {
        AppTextField(
            title, { title = it.replace("\n", " ") },
            label = stringResource(R.string.task_name),
            status = if (tried && title.isBlank()) FieldStatus.Error(stringResource(R.string.error_task_name)) else FieldStatus.Normal,
            focusRequester = focus,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )

        SheetSection(stringResource(R.string.project)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Tokens.gapS)) {
                FilterChip(projectId == null, { projectId = null }, { Text(stringResource(R.string.inbox)) })
                projects.forEach { p -> FilterChip(projectId == p.id, { projectId = p.id }, { Text(p.name) }) }
            }
        }

        if (members.isNotEmpty()) {
            SheetSection(stringResource(R.string.pic)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Tokens.gapS)) {
                    item { FaceOption(null, pic == null) { pic = null; picTouched = true } }
                    items(members, key = { it.id }) { m -> FaceOption(m, pic == m.id) { pic = m.id; picTouched = true } }
                }
            }
        }

        SheetSection(stringResource(R.string.deadline)) {
            val nextWeek = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
            val presets = listOf(null to stringResource(R.string.none), today to stringResource(R.string.today), today.plusDays(1) to stringResource(R.string.tomorrow), nextWeek to stringResource(R.string.next_week))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Tokens.gapS)) {
                presets.forEach { (date, label) -> FilterChip(deadline == date, { deadline = date }, { Text(label) }) }
                val custom = deadline?.takeIf { d -> presets.none { it.first == d } }
                FilterChip(
                    custom != null, { pickingDate = true },
                    { Text(custom?.let { dateLabel(it, today) } ?: stringResource(R.string.pick_date)) },
                    leadingIcon = { Icon(Icons.Outlined.CalendarMonth, null) },
                )
            }
        }

        SheetSection(stringResource(R.string.project_priority)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                (1..4).forEach { n ->
                    SegmentedButton(
                        selected = priority == n,
                        onClick = { priority = n },
                        shape = SegmentedButtonDefaults.itemShape(n - 1, 4),
                        label = { Text("P$n", color = if (priority == n) MaterialTheme.colorScheme.onSecondaryContainer else PriorityColors.of(n)) },
                    )
                }
            }
        }

        SheetSection(stringResource(R.string.subtasks)) {
            subtasks.forEachIndexed { i, text ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.outline)
                    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(start = Tokens.gapS))
                    IconButton(onClick = { subtasks.removeAt(i) }) { Icon(Icons.Filled.Close, stringResource(R.string.delete)) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val add = {
                    if (nextSubtask.isNotBlank()) {
                        subtasks += nextSubtask.trim()
                        nextSubtask = ""
                    }
                }
                AppTextField(
                    nextSubtask, { nextSubtask = it },
                    placeholder = stringResource(R.string.add_subtask),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = add, enabled = nextSubtask.isNotBlank()) { Icon(Icons.Filled.Add, stringResource(R.string.add_subtask)) }
            }
        }

        SheetSection(stringResource(R.string.notes)) {
            AppTextField(notes, { notes = it }, placeholder = stringResource(R.string.notes_short_hint), singleLine = false, minLines = 2, modifier = Modifier.fillMaxWidth())
        }
    }

    if (pickingDate) DateDialog(deadline ?: today, { d -> pickingDate = false; deadline = d }, { pickingDate = false })
}

