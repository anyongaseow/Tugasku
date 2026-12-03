@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package id.tugasku.ui.screens

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.ui.res.pluralStringResource
import id.tugasku.ui.components.ConfirmDialog
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.tugasku.R
import id.tugasku.domain.followup.ReviewItem
import id.tugasku.ui.components.AppButton
import id.tugasku.ui.components.AppCard
import id.tugasku.ui.components.Avatar
import id.tugasku.ui.components.EmptyState
import id.tugasku.ui.components.FieldStatus
import id.tugasku.ui.components.LoadingState
import id.tugasku.ui.components.MemberAvatar
import id.tugasku.ui.components.TagPill
import id.tugasku.ui.components.TextDialog
import id.tugasku.ui.components.dateLabel
import id.tugasku.ui.theme.Tokens

/** Every active project as one card: who owns it, when it is checked, how far along it is. */
@Composable
fun ProjectsTabScreen(
    onProject: (String) -> Unit,
    onSearch: () -> Unit,
    padding: PaddingValues,
    onOpenMember: (String) -> Unit,
    onManageTeam: () -> Unit,
) {
    val graph = rememberTaskActions().graph
    val review = rememberReview()
    var creating by remember { mutableStateOf(false) }
    var byPerson by rememberSaveable { mutableStateOf(false) }
    var selection by remember { mutableStateOf(setOf<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    BackHandler(enabled = selection.isNotEmpty()) { selection = emptySet() }

    Scaffold(
        modifier = Modifier.padding(padding),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (selection.isNotEmpty()) TopAppBar(
                navigationIcon = { IconButton(onClick = { selection = emptySet() }) { Icon(Icons.Filled.Close, stringResource(R.string.cancel)) } },
                title = { Text(stringResource(R.string.n_selected, selection.size)) },
                actions = { IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.delete)) } },
            ) else TopAppBar(
                title = { Text(stringResource(R.string.projects), style = MaterialTheme.typography.headlineSmall) },
                actions = {
                    IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, stringResource(R.string.search)) }
                    IconButton(onClick = { creating = true }) { Icon(Icons.Filled.Add, stringResource(R.string.new_project)) }
                },
            )
        },
    ) { scaffoldInner ->
        // Two ways to read the same work: by project, or by the person doing it.
        Column(Modifier.fillMaxSize().padding(scaffoldInner)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Tokens.edge, vertical = Tokens.gapS)) {
                listOf(R.string.projects, R.string.by_employee).forEachIndexed { i, label ->
                    SegmentedButton(
                        selected = byPerson == (i == 1),
                        onClick = { byPerson = i == 1 },
                        shape = SegmentedButtonDefaults.itemShape(i, 2),
                        label = { Text(stringResource(label)) },
                    )
                }
            }
            if (byPerson) {
                EmployeesList(onOpenMember, onManageTeam, Modifier.weight(1f))
            } else {
                ProjectList(
                    review,
                    onProject = { id -> if (selection.isEmpty()) onProject(id) else selection = selection.toggled(id) },
                    onSelect = { id -> selection = selection.toggled(id) },
                    selection = selection,
                    onCreate = { creating = true },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (confirmDelete) ConfirmDialog(
        pluralStringResource(R.plurals.delete_projects_title, selection.size, selection.size),
        stringResource(R.string.delete_projects_text),
        stringResource(R.string.delete),
        onConfirm = {
            val ids = selection
            confirmDelete = false
            selection = emptySet()
            graph.launch { graph.repository.deleteProjects(ids) }
        },
        onDismiss = { confirmDelete = false },
    )
    if (creating) {
        val duplicate = stringResource(R.string.warning_project_exists)
        val names = review?.items?.map { it.project.name.lowercase() }.orEmpty()
        TextDialog(stringResource(R.string.new_project), validate = { name ->
            if (name.lowercase() in names) FieldStatus.Warning(duplicate) else FieldStatus.Normal
        }, onConfirm = { name ->
            creating = false
            graph.launch { graph.repository.createProject(name, null) }
        }, onDismiss = { creating = false })
    }
}

private fun Set<String>.toggled(id: String) = if (id in this) this - id else this + id

@Composable
private fun ProjectList(
    review: ReviewSnapshot?,
    onProject: (String) -> Unit,
    onSelect: (String) -> Unit,
    selection: Set<String>,
    onCreate: () -> Unit,
    modifier: Modifier,
) {
    val snapshot = review ?: return LoadingState(stringResource(R.string.loading_tasks), modifier)
    if (snapshot.items.isEmpty()) {
        Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            EmptyState(Icons.Outlined.CreateNewFolder, stringResource(R.string.projects), stringResource(R.string.projects_empty_tab), Modifier.weight(1f, fill = false))
            AppButton(stringResource(R.string.new_project), onClick = onCreate, icon = Icons.Filled.Add)
        }
        return
    }
    val today = snapshot.now.toLocalDate()
    val byProject = snapshot.rows.groupBy { it.task.projectId }
    val order = compareBy<ReviewItem>({ !it.needsCheck }, { it.project.priority }, { it.project.name.lowercase() })
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Tokens.edge, end = Tokens.edge, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(Tokens.gapM),
    ) {
        items(snapshot.items.sortedWith(order), key = { it.project.id }) { item ->
            val rows = byProject[item.project.id].orEmpty()
            ProjectCard(
                item, rows.size, rows.count { it.task.completedAt != null }, rows.filter { it.task.completedAt == null }.mapNotNull { it.dueDate() }.minOrNull(), today,
                selected = item.project.id in selection,
                onLongClick = { onSelect(item.project.id) },
            ) {
                onProject(item.project.id)
            }
        }
    }
}

@Composable
fun ProjectCard(
    item: ReviewItem,
    total: Int,
    done: Int,
    next: java.time.LocalDate?,
    today: java.time.LocalDate,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val p = item.project
    AppCard(Modifier.fillMaxWidth(), onClick = onClick, padding = Tokens.edge, onLongClick = onLongClick, selected = selected) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (item.member != null) MemberAvatar(item.member, size = 40.dp) else Avatar(p.name, Color(p.color), null, 40.dp)
            Column(Modifier.weight(1f).padding(start = Tokens.gapM)) {
                Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(item.member?.name ?: stringResource(R.string.no_pic), checkScheduleLine(p)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (item.needsCheck) TagPill(itemStateLabel(item), itemStateColor(item), Modifier.padding(start = Tokens.gapS))
            else if (p.priority == 1) TagPill("P1", Tokens.status.danger, Modifier.padding(start = Tokens.gapS))
        }
        LinearProgressIndicator(
            progress = { if (total == 0) 0f else done.toFloat() / total },
            modifier = Modifier.fillMaxWidth().padding(top = Tokens.gapM).height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = if (total > 0 && done == total) Tokens.status.success else MaterialTheme.colorScheme.secondary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
            drawStopIndicator = {},
        )
        Row(Modifier.padding(top = Tokens.gapS)) {
            Text(
                stringResource(R.string.progress_line, done, total),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            next?.let {
                Text(
                    stringResource(R.string.next_due, dateLabel(it, today)),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (it < today) Tokens.status.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
