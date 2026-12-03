@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package id.tugasku.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.tugasku.R
import androidx.compose.material.icons.outlined.Share
import id.tugasku.data.db.MemberEntity
import id.tugasku.data.db.TaskRow
import id.tugasku.ui.components.AppButton
import id.tugasku.ui.components.AppCard
import id.tugasku.ui.components.ButtonKind
import id.tugasku.ui.components.EmptyState
import id.tugasku.ui.components.LoadingState
import id.tugasku.ui.components.MemberAvatar
import id.tugasku.ui.components.TaskRowItem
import id.tugasku.ui.theme.Tokens
import java.time.LocalDate

/** One person's load: projects they own, open tasks assigned to them, and how many of those are late. */
private class Workload(val member: MemberEntity, val projects: Int, val open: List<TaskRow>, val late: Int, val doneWeek: Int)

private fun TaskRow.isLate(iso: String) = task.completedAt == null && listOfNotNull(task.startDate, task.deadline).any { it < iso }

/** Everyone on the team with their current load; the people with late work come first. */
@Composable
fun EmployeesList(onOpenMember: (String) -> Unit, onManageTeam: () -> Unit, modifier: Modifier = Modifier) {
    val repo = rememberTaskActions().graph.repository
    val members by remember { repo.members() }.collectAsStateWithLifecycle(null)
    val projects by remember { repo.projects() }.collectAsStateWithLifecycle(emptyList())
    val rows by remember { repo.everyRowWithSubtasks() }.collectAsStateWithLifecycle(null)
    val list = members ?: return LoadingState(stringResource(R.string.loading_tasks), modifier)
    val all = rows ?: return LoadingState(stringResource(R.string.loading_tasks), modifier)
    if (list.isEmpty()) {
        Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            EmptyState(Icons.Outlined.Groups, stringResource(R.string.members), stringResource(R.string.members_empty), Modifier.weight(1f, fill = false))
            AppButton(stringResource(R.string.add_member), onClick = onManageTeam)
        }
        return
    }
    val today = LocalDate.now()
    val iso = today.toString()
    val weekAgo = today.minusDays(6)
    val loads = list.map { m ->
        val mine = all.filter { it.task.assigneeId == m.id }
        val open = mine.filter { it.task.completedAt == null }
        Workload(m, projects.count { it.picId == m.id }, open, open.count { it.isLate(iso) }, mine.count { r -> r.completedOn()?.let { it >= weekAgo } == true })
    }.sortedWith(compareByDescending<Workload> { it.late }.thenByDescending { it.open.size }.thenBy { it.member.name.lowercase() })
    val unassigned = all.count { it.task.completedAt == null && it.task.assigneeId == null }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Tokens.edge, end = Tokens.edge, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(Tokens.gapS),
    ) {
        items(loads, key = { it.member.id }) { load -> EmployeeCard(load) { onOpenMember(load.member.id) } }
        if (unassigned > 0) {
            item {
                Text(
                    stringResource(R.string.unassigned_tasks, unassigned),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Tokens.gapS),
                )
            }
        }
        item { AppButton(stringResource(R.string.manage_team), onClick = onManageTeam, kind = ButtonKind.TEXT) }
    }
}

@Composable
private fun EmployeeCard(load: Workload, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onClick, padding = Tokens.gapM) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MemberAvatar(load.member, size = 44.dp)
            Column(Modifier.weight(1f).padding(start = Tokens.gapM)) {
                Text(load.member.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (load.member.role.isNotBlank()) {
                    Text(load.member.role, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                Row(Modifier.padding(top = 4.dp)) {
                    Text(
                        stringResource(R.string.workload_line, load.projects, load.open.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (load.late > 0) {
                        Text(
                            " · " + stringResource(R.string.overdue_count, load.late),
                            style = MaterialTheme.typography.labelMedium,
                            color = Tokens.status.danger,
                        )
                    }
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
        }
    }
}

/** Everything one person is working on: late work first, then open tasks by date, their projects, and what they finished. */
@Composable
fun MemberWorkScreen(memberId: String, onBack: () -> Unit, onOpenTask: (String) -> Unit, onOpenProject: (String) -> Unit) {
    val actions = rememberTaskActions()
    val repo = actions.graph.repository
    val members by remember { repo.members() }.collectAsStateWithLifecycle(null)
    val rows by remember { repo.everyRowWithSubtasks() }.collectAsStateWithLifecycle(null)
    val review = rememberReview()
    var showAllOpen by rememberSaveable { mutableStateOf(false) }
    var showAllDone by rememberSaveable { mutableStateOf(false) }
    val member = members?.firstOrNull { it.id == memberId }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                title = {},
                actions = {
                    val openIds = rows?.filter { it.task.assigneeId == memberId && it.task.completedAt == null }
                        ?.sortedWith(compareBy(nullsLast()) { r: TaskRow -> r.dueDate() })?.map { it.task.id }.orEmpty()
                    if (openIds.isNotEmpty()) {
                        IconButton(onClick = { actions.share(openIds) }) { Icon(Icons.Outlined.Share, stringResource(R.string.share_member_tasks)) }
                    }
                },
            )
        },
    ) { inner ->
        val m = member
        val all = rows
        val snapshot = review
        if (m == null || all == null || snapshot == null) {
            LoadingState(stringResource(R.string.loading_tasks), Modifier.padding(inner))
            return@Scaffold
        }
        val today = snapshot.now.toLocalDate()
        val iso = today.toString()
        val mine = all.filter { it.task.assigneeId == m.id }
        val open = mine.filter { it.task.completedAt == null }
        val late = open.filter { it.isLate(iso) }.sortedBy { it.task.priority }
        val active = (open - late.toSet()).sortedWith(compareBy(nullsLast()) { r: TaskRow -> r.dueDate() }.thenBy { it.task.priority })
        val done = mine.filter { it.task.completedAt != null }.sortedByDescending { it.task.completedAt }
        val owned = snapshot.items.filter { it.member?.id == m.id }
        val byProject = snapshot.rows.groupBy { it.task.projectId }

        LazyColumn(Modifier.fillMaxSize().padding(inner), contentPadding = PaddingValues(bottom = 48.dp)) {
            item(key = "head") { MemberHeader(m, owned.size, open.size, late.size) }

            if (late.isNotEmpty()) {
                item(key = "h-late") { WorkHeader(stringResource(R.string.alerts_late), late.size, Tokens.status.danger) }
                items(late, key = { "l-" + it.task.id }) { row -> WorkTask(row, actions, onOpenTask) }
            }

            item(key = "h-open") { WorkHeader(stringResource(R.string.active_tasks), active.size) }
            if (active.isEmpty()) item(key = "e-open") { WorkEmpty(stringResource(R.string.member_no_active)) }
            items(if (showAllOpen) active else active.take(LIMIT), key = { "a-" + it.task.id }) { row -> WorkTask(row, actions, onOpenTask) }
            if (active.size > LIMIT) item(key = "m-open") { MoreButton(showAllOpen, active.size - LIMIT) { showAllOpen = !showAllOpen } }

            item(key = "h-proj") { WorkHeader(stringResource(R.string.projects), owned.size) }
            if (owned.isEmpty()) item(key = "e-proj") { WorkEmpty(stringResource(R.string.member_no_projects)) }
            items(owned, key = { "p-" + it.project.id }) { item ->
                val projectRows = byProject[item.project.id].orEmpty()
                Column(Modifier.padding(horizontal = Tokens.edge, vertical = 4.dp)) {
                    ProjectCard(
                        item, projectRows.size, projectRows.count { it.task.completedAt != null },
                        projectRows.filter { it.task.completedAt == null }.mapNotNull { it.dueDate() }.minOrNull(), today,
                    ) { onOpenProject(item.project.id) }
                }
            }

            item(key = "h-done") { WorkHeader(stringResource(R.string.tab_done), done.size) }
            if (done.isEmpty()) item(key = "e-done") { WorkEmpty(stringResource(R.string.member_no_done)) }
            items(if (showAllDone) done else done.take(LIMIT), key = { "d-" + it.task.id }) { row -> WorkTask(row, actions, onOpenTask) }
            if (done.size > LIMIT) item(key = "m-done") { MoreButton(showAllDone, done.size - LIMIT) { showAllDone = !showAllDone } }
        }
    }
    TaskActionDialogs(actions)
}

@Composable
private fun MemberHeader(m: MemberEntity, projects: Int, open: Int, late: Int) {
    Column(Modifier.padding(horizontal = Tokens.edge, vertical = Tokens.gapS)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MemberAvatar(m, size = 56.dp)
            Column(Modifier.padding(start = Tokens.gapM)) {
                Text(m.name, style = MaterialTheme.typography.titleLarge)
                if (m.role.isNotBlank()) Text(m.role, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.padding(top = Tokens.gapM).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Tokens.gapS)) {
            Figure(projects, stringResource(R.string.projects), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
            Figure(open, stringResource(R.string.active_tasks), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
            Figure(late, stringResource(R.string.stat_card_overdue), if (late > 0) Tokens.status.danger else MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Figure(value: Int, label: String, color: Color, modifier: Modifier) {
    AppCard(modifier.fillMaxHeight(), padding = Tokens.gapM) {
        Text("$value", style = MaterialTheme.typography.headlineSmall, color = color)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun WorkHeader(text: String, count: Int, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.fillMaxWidth().padding(start = Tokens.edge, end = Tokens.edge, top = Tokens.gapL, bottom = Tokens.gapS), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = color)
        Text("$count", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun WorkTask(row: TaskRow, actions: TaskActions, onOpenTask: (String) -> Unit) {
    TaskRowItem(row, onToggle = { actions.toggle(row.task) }, onOpen = { onOpenTask(row.task.id) }, completing = row.task.id in actions.completing)
}

@Composable
private fun WorkEmpty(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Tokens.edge))
}

@Composable
private fun MoreButton(expanded: Boolean, hidden: Int, onClick: () -> Unit) {
    AppButton(
        if (expanded) stringResource(R.string.show_less) else stringResource(R.string.show_more, hidden),
        onClick = onClick,
        kind = ButtonKind.TEXT,
        modifier = Modifier.padding(horizontal = Tokens.gapS),
    )
}

private const val LIMIT = 5
