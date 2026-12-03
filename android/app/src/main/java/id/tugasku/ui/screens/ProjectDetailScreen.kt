@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package id.tugasku.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.tugasku.R
import id.tugasku.data.db.AttachmentRow
import id.tugasku.data.db.FollowUpEntity
import id.tugasku.data.db.TaskRow
import id.tugasku.ui.components.AppButton
import id.tugasku.ui.components.AppCard
import id.tugasku.ui.components.AttachButton
import id.tugasku.ui.components.AttachmentList
import id.tugasku.ui.components.Avatar
import id.tugasku.ui.components.ButtonKind
import id.tugasku.ui.components.CalendarHeatmap
import id.tugasku.ui.components.ConfirmDialog
import id.tugasku.ui.components.CountChip
import id.tugasku.ui.components.DayLoad
import id.tugasku.ui.components.LocalMembers
import id.tugasku.ui.components.LocalSnackbar
import id.tugasku.ui.components.MemberAvatar
import id.tugasku.ui.components.TagPill
import id.tugasku.ui.components.TaskRowItem
import id.tugasku.ui.components.TextDialog
import id.tugasku.ui.components.TimelineChart
import id.tugasku.ui.components.rememberAttachmentLauncher
import id.tugasku.ui.components.success
import id.tugasku.ui.theme.Tokens
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

private enum class Section(val label: Int) {
    TIMELINE(R.string.timeline),
    CALENDAR(R.string.tab_calendar),
    TASKS(R.string.tab_tasks),
    FOLLOW_UP(R.string.tab_follow_up),
    DONE(R.string.tab_done),
    FILES(R.string.tab_files),
}

/** One row of the page; building the page as data lets the jump chips find each section's index. */
private sealed interface Block {
    val key: String

    data object Summary : Block { override val key = "summary" }
    data object Jump : Block { override val key = "jump" }
    data class Header(val section: Section, val count: Int?) : Block { override val key = "h-$section" }
    data object Timeline : Block { override val key = "timeline" }
    data object Calendar : Block { override val key = "calendar" }
    data class Task(val row: TaskRow, val section: Section) : Block { override val key = "t-$section-${row.task.id}" }
    data class FollowUp(val entry: FollowUpEntity) : Block { override val key = "f-${entry.id}" }
    data class Files(val rows: List<AttachmentRow>) : Block { override val key = "files" }
    data class More(val section: Section, val hidden: Int) : Block { override val key = "m-$section" }
    data class Empty(val section: Section, val text: Int) : Block { override val key = "e-$section" }
}

private const val LIMIT = 5

/** The whole project on one scrolling page, in the order the supervisor reads it. */
@Composable
fun ProjectScreen(
    projectId: String,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    onQuickAdd: (projectId: String, sectionId: String?) -> Unit,
) {
    val actions = rememberTaskActions()
    val graph = actions.graph
    val repo = graph.repository
    val project by remember(projectId) { repo.project(projectId) }.collectAsStateWithLifecycle(null)
    val everything by remember(projectId) { repo.projectAllTasks(projectId) }.collectAsStateWithLifecycle(null)
    val history by remember(projectId) { repo.projectFollowUps(projectId) }.collectAsStateWithLifecycle(emptyList())
    val docs by remember(projectId) { repo.searchAttachments(projectId, "") }.collectAsStateWithLifecycle(emptyList())
    val memberList by remember { repo.members() }.collectAsStateWithLifecycle(emptyList())
    val areas by remember { repo.areas() }.collectAsStateWithLifecycle(emptyList())
    val review = rememberReview()
    val snackbar = LocalSnackbar.current
    val savedText = stringResource(R.string.follow_up_saved)
    val launcher = rememberAttachmentLauncher(projectId, null)
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var chipsHeight by remember { mutableStateOf(0) }

    var expanded by rememberSaveable { mutableStateOf(setOf<String>()) }
    var month by rememberSaveable { mutableStateOf(YearMonth.now()) }
    var day by rememberSaveable { mutableStateOf<LocalDate?>(LocalDate.now()) }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pickArea by remember { mutableStateOf(false) }
    var followUpSettings by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    val selection = rememberTaskSelection(actions)

    val p = project ?: return
    val all = everything ?: return
    val item = review?.items?.firstOrNull { it.project.id == p.id }
    val today = remember { LocalDate.now() }
    val top = all.filter { it.task.parentId == null }
    val open = top.filter { it.task.completedAt == null }
        .sortedWith(compareBy<TaskRow>({ it.task.priority }).thenBy(nullsLast()) { it.dueDate() })
    val done = top.filter { it.task.completedAt != null }.sortedByDescending { it.task.completedAt }
    val timeline = taskTimeline(top)

    fun MutableList<Block>.limited(section: Section, items: List<Block>) {
        val show = if (section.name in expanded) items else items.take(LIMIT)
        addAll(show)
        if (items.size > LIMIT) add(Block.More(section, if (section.name in expanded) 0 else items.size - LIMIT))
    }

    val blocks = buildList {
        add(Block.Summary)
        add(Block.Jump)
        add(Block.Header(Section.TIMELINE, null))
        add(if (timeline.isEmpty()) Block.Empty(Section.TIMELINE, R.string.timeline_empty) else Block.Timeline)
        add(Block.Header(Section.CALENDAR, null))
        add(Block.Calendar)
        add(Block.Header(Section.TASKS, open.size))
        if (open.isEmpty()) add(Block.Empty(Section.TASKS, R.string.no_open_tasks)) else limited(Section.TASKS, open.map { Block.Task(it, Section.TASKS) })
        add(Block.Header(Section.FOLLOW_UP, history.size))
        if (history.isEmpty()) add(Block.Empty(Section.FOLLOW_UP, R.string.follow_up_history_empty)) else limited(Section.FOLLOW_UP, history.map { Block.FollowUp(it) })
        add(Block.Header(Section.DONE, done.size))
        if (done.isEmpty()) add(Block.Empty(Section.DONE, R.string.project_done_empty)) else limited(Section.DONE, done.map { Block.Task(it, Section.DONE) })
        add(Block.Header(Section.FILES, docs.size))
        if (docs.isEmpty()) add(Block.Empty(Section.FILES, R.string.documents_empty)) else {
            val shown = if (Section.FILES.name in expanded) docs else docs.take(LIMIT)
            add(Block.Files(shown))
            if (docs.size > LIMIT) add(Block.More(Section.FILES, if (Section.FILES.name in expanded) 0 else docs.size - LIMIT))
        }
    }
    val counts = mapOf(
        Section.TIMELINE to null, Section.CALENDAR to null, Section.TASKS to open.size,
        Section.FOLLOW_UP to history.size, Section.DONE to done.size, Section.FILES to docs.size,
    )

    Scaffold(
        topBar = {
            if (selection.value.isNotEmpty()) SelectionTopBar(selection, actions) else TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more)) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.follow_up_settings)) }, onClick = { menu = false; followUpSettings = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, onClick = { menu = false; renaming = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.move_to_area)) }, onClick = { menu = false; pickArea = true })
                            DropdownMenuItem(
                                text = { Text(stringResource(if (p.archivedAt == null) R.string.archive else R.string.unarchive)) },
                                onClick = {
                                    menu = false
                                    graph.launch { repo.archiveProject(p.id, p.archivedAt == null) }
                                    if (p.archivedAt == null) onBack()
                                },
                            )
                            DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = { menu = false; confirmDelete = true })
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { onQuickAdd(p.id, null) }, containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
                Icon(Icons.Filled.Add, stringResource(R.string.new_task))
            }
        },
    ) { inner ->
        LazyColumn(Modifier.fillMaxSize().padding(inner), state = list, contentPadding = PaddingValues(bottom = 96.dp)) {
            blocks.forEach { block ->
                if (block is Block.Jump) {
                    stickyHeader(key = block.key) {
                        JumpChips(counts, Modifier.onSizeChanged { chipsHeight = it.height }) { section ->
                            val index = blocks.indexOfFirst { it is Block.Header && it.section == section }
                            // Land the header just below the pinned chips instead of underneath them.
                            scope.launch { list.animateScrollToItem(index, -chipsHeight) }
                        }
                    }
                } else {
                    item(key = block.key) {
                        when (block) {
                            Block.Summary -> Summary(p, item, top.size, done.size, open.count { r -> listOfNotNull(r.task.startDate, r.task.deadline).any { it < today.toString() } })
                            is Block.Header -> SectionTitle(block.section, block.count) {
                                when (block.section) {
                                    Section.FOLLOW_UP -> AppButton(stringResource(R.string.record), onClick = { recording = true }, kind = ButtonKind.TEXT, icon = Icons.Filled.Check)
                                    Section.FILES -> AttachButton(launcher, kind = ButtonKind.TEXT)
                                    else -> {}
                                }
                            }
                            Block.Timeline -> AppCard(Modifier.fillMaxWidth().padding(horizontal = Tokens.edge), padding = 0.dp) {
                                TimelineChart(
                                    timeline,
                                    onClick = onOpen,
                                    onReschedule = { id, start, end -> graph.launch { repo.setSpan(id, start, end) } },
                                    modifier = Modifier.padding(vertical = Tokens.gapM),
                                )
                            }
                            Block.Calendar -> CalendarBlock(all, month, day, { month = it }, { day = it }, actions, onOpen, today)
                            is Block.Task -> TaskRowItem(
                                block.row,
                                onToggle = { actions.toggle(block.row.task) },
                                onOpen = { if (selection.value.isEmpty()) onOpen(block.row.task.id) else selection.toggle(block.row.task.id) },
                                onLongPress = { selection.toggle(block.row.task.id) },
                                selected = block.row.task.id in selection.value,
                                showProject = false,
                                completing = block.row.task.id in actions.completing,
                            )
                            is Block.FollowUp -> Box(Modifier.padding(horizontal = Tokens.edge, vertical = 4.dp)) {
                                FollowUpRow(block.entry) { graph.launch { repo.deleteFollowUp(block.entry.id) } }
                            }
                            is Block.Files -> AppCard(Modifier.fillMaxWidth().padding(horizontal = Tokens.edge), padding = 0.dp) {
                                AttachmentList(block.rows, showProject = false)
                            }
                            is Block.More -> AppButton(
                                if (block.hidden > 0) stringResource(R.string.show_more, block.hidden) else stringResource(R.string.show_less),
                                onClick = {
                                    val k = block.section.name
                                    expanded = if (k in expanded) expanded - k else expanded + k
                                },
                                kind = ButtonKind.TEXT,
                                modifier = Modifier.padding(horizontal = Tokens.gapS),
                            )
                            is Block.Empty -> Text(
                                stringResource(block.text),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = Tokens.edge, vertical = Tokens.gapS),
                            )
                            Block.Jump -> {}
                        }
                    }
                }
            }
        }
    }
    TaskActionDialogs(actions)

    if (recording) FollowUpDialog(p.name, onDismiss = { recording = false }, onConfirm = { note ->
        recording = false
        graph.launch {
            repo.addFollowUp(p.id, note, review?.session?.bit ?: 0)
            snackbar.success(savedText)
        }
    })
    if (followUpSettings) ProjectFollowUpDialog(p, memberList, onDismiss = { followUpSettings = false }, onSave = { edited ->
        followUpSettings = false
        graph.launch {
            repo.updateProject(p.id) {
                it.copy(picId = edited.picId, priority = edited.priority, checkFreq = edited.checkFreq, checkSessions = edited.checkSessions, checkDay = edited.checkDay)
            }
        }
    })
    if (renaming) TextDialog(stringResource(R.string.rename), initial = p.name, onConfirm = { name ->
        renaming = false
        graph.launch { repo.updateProject(p.id) { it.copy(name = name) } }
    }, onDismiss = { renaming = false })
    if (confirmDelete) ConfirmDialog(
        stringResource(R.string.delete_project_title, p.name), stringResource(R.string.delete_project_text), stringResource(R.string.delete),
        onConfirm = { confirmDelete = false; graph.launch { repo.deleteProject(p.id) }; onBack() },
        onDismiss = { confirmDelete = false },
    )
    if (pickArea) {
        AlertDialog(
            onDismissRequest = { pickArea = false },
            title = { Text(stringResource(R.string.move_to_area)) },
            text = {
                Column {
                    ListItem(headlineContent = { Text(stringResource(R.string.no_area)) }, modifier = Modifier.clickable {
                        pickArea = false
                        graph.launch { repo.updateProject(p.id) { it.copy(areaId = null) } }
                    })
                    areas.forEach { a ->
                        ListItem(headlineContent = { Text(a.name) }, modifier = Modifier.clickable {
                            pickArea = false
                            graph.launch { repo.updateProject(p.id) { it.copy(areaId = a.id) } }
                        })
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickArea = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Who owns it, when it is checked, and how far along it is. */
@Composable
private fun Summary(p: id.tugasku.data.db.ProjectEntity, item: id.tugasku.domain.followup.ReviewItem?, total: Int, done: Int, overdue: Int) {
    val pic = p.picId?.let { LocalMembers.current[it] }
    AppCard(Modifier.fillMaxWidth().padding(horizontal = Tokens.edge, vertical = Tokens.gapS)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (pic != null) MemberAvatar(pic, size = 44.dp) else Avatar(p.name, Color(p.color), null, 44.dp)
            Column(Modifier.weight(1f).padding(start = Tokens.gapM)) {
                Text(pic?.name ?: stringResource(R.string.no_pic), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    checkScheduleLine(p) ?: stringResource(R.string.state_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            item?.let { TagPill(itemStateLabel(it), itemStateColor(it), Modifier.padding(start = Tokens.gapS)) }
        }
        LinearProgressIndicator(
            progress = { if (total == 0) 0f else done.toFloat() / total },
            modifier = Modifier.fillMaxWidth().padding(top = Tokens.gapM).height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = MaterialTheme.colorScheme.secondary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
            drawStopIndicator = {},
        )
        Row(Modifier.padding(top = Tokens.gapS)) {
            Text(stringResource(R.string.progress_line, done, total), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (overdue > 0) Text(stringResource(R.string.overdue_count, overdue), style = MaterialTheme.typography.labelMedium, color = Tokens.status.danger)
        }
    }
}

/** Shortcut row that stays at the top while scrolling; each chip scrolls to its section. */
@Composable
private fun JumpChips(counts: Map<Section, Int?>, modifier: Modifier, onJump: (Section) -> Unit) {
    Row(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).horizontalScroll(rememberScrollState())
            .padding(horizontal = Tokens.edge, vertical = Tokens.gapS),
        horizontalArrangement = Arrangement.spacedBy(Tokens.gapS),
    ) {
        Section.entries.forEach { s -> CountChip(stringResource(s.label), counts[s], false, { onJump(s) }) }
    }
}

@Composable
private fun SectionTitle(section: Section, count: Int?, action: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = Tokens.edge, end = Tokens.gapS, top = Tokens.gapL, bottom = Tokens.gapS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(section.label), style = MaterialTheme.typography.titleMedium)
        count?.let {
            Text("$it", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
        }
        Box(Modifier.weight(1f))
        action()
    }
}

/** Month heatmap of due and finished work; tapping a day lists that day's tasks underneath. */
@Composable
private fun CalendarBlock(
    rows: List<TaskRow>,
    month: YearMonth,
    day: LocalDate?,
    onMonth: (YearMonth) -> Unit,
    onDay: (LocalDate) -> Unit,
    actions: TaskActions,
    onOpen: (String) -> Unit,
    today: LocalDate,
) {
    val loads = remember(rows) {
        val map = mutableMapOf<LocalDate, DayLoad>()
        for (r in rows) {
            r.dueDate()?.let { d -> map[d] = (map[d] ?: DayLoad()).let { it.copy(due = it.due + 1) } }
            r.completedOn()?.let { d -> map[d] = (map[d] ?: DayLoad()).let { it.copy(done = it.done + 1) } }
        }
        map
    }
    Column {
        AppCard(Modifier.fillMaxWidth().padding(horizontal = Tokens.edge), padding = Tokens.gapS) {
            CalendarHeatmap(month, loads, day, onSelect = onDay, onMonth = onMonth, today = today)
        }
        val selected = day ?: return@Column
        val onDayRows = rows.filter { it.dueDate() == selected || it.completedOn() == selected }
        Text(
            id.tugasku.core.Dates.longDate(selected),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = Tokens.edge, end = Tokens.edge, top = Tokens.gapM, bottom = 4.dp),
        )
        if (onDayRows.isEmpty()) {
            Text(
                stringResource(R.string.calendar_day_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Tokens.edge),
            )
        }
        onDayRows.forEach { r ->
            TaskRowItem(r, onToggle = { actions.toggle(r.task) }, onOpen = { onOpen(r.task.id) }, showProject = false, completing = r.task.id in actions.completing)
        }
    }
}
