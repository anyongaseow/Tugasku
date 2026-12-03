@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package id.tugasku.ui.screens

import id.tugasku.ui.components.LocalMembers
import id.tugasku.ui.components.MemberAvatar
import android.content.ClipData
import android.content.ClipDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewKanban
import androidx.compose.material.icons.outlined.ViewWeek
import id.tugasku.ui.components.TaskCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.mimeTypes
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.tugasku.R
import id.tugasku.data.Repository
import id.tugasku.data.db.AreaEntity
import id.tugasku.data.db.ProjectEntity
import id.tugasku.data.db.SectionEntity
import id.tugasku.data.db.TaskRow
import id.tugasku.ui.components.CompleteCheckbox
import id.tugasku.ui.components.ConfirmDialog
import id.tugasku.ui.components.EmptyState
import id.tugasku.ui.components.ReorderableColumn
import id.tugasku.ui.components.SectionHeader
import id.tugasku.ui.components.TextDialog
import id.tugasku.ui.components.AppButton
import id.tugasku.ui.components.ButtonKind
import id.tugasku.ui.components.FieldStatus
import id.tugasku.ui.components.revealOnScroll
import id.tugasku.ui.components.rememberHaptics
import id.tugasku.ui.theme.Tokens

@Composable
fun BrowseScreen(
    onProject: (String) -> Unit,
    onSomeday: () -> Unit,
    onLogbook: () -> Unit,
    onSettings: () -> Unit,
    onSearch: () -> Unit,
    onInbox: () -> Unit,
    onUpcoming: () -> Unit,
    onMembers: () -> Unit,
    padding: PaddingValues,
) {
    val actions = rememberTaskActions()
    val repo = actions.graph.repository
    val inboxCount by remember { repo.inboxCount() }.collectAsStateWithLifecycle(0)
    val areas by remember { repo.areas() }.collectAsStateWithLifecycle(emptyList())
    val projects by remember { repo.projects() }.collectAsStateWithLifecycle(emptyList())
    val archived by remember { repo.archivedProjects() }.collectAsStateWithLifecycle(emptyList())
    var newProjectArea by remember { mutableStateOf<String?>(null) }
    var creatingProject by remember { mutableStateOf(false) }
    var creatingArea by remember { mutableStateOf(false) }
    var editArea by remember { mutableStateOf<AreaEntity?>(null) }
    var deleteArea by remember { mutableStateOf<AreaEntity?>(null) }
    var showArchived by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.padding(padding),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.browse)) },
                actions = {
                    IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, stringResource(R.string.search)) }
                    IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, stringResource(R.string.settings)) }
                },
            )
        },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState()).padding(bottom = 96.dp)) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.inbox)) },
                leadingContent = { Icon(Icons.Outlined.Inbox, null) },
                trailingContent = { if (inboxCount > 0) Text("$inboxCount", style = MaterialTheme.typography.labelLarge) },
                modifier = Modifier.clickable(onClick = onInbox),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.upcoming)) },
                leadingContent = { Icon(Icons.Outlined.CalendarMonth, null) },
                modifier = Modifier.clickable(onClick = onUpcoming),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.members)) },
                leadingContent = { Icon(Icons.Outlined.Groups, null) },
                modifier = Modifier.clickable(onClick = onMembers),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.someday)) },
                leadingContent = { Icon(Icons.Outlined.Inventory2, null) },
                modifier = Modifier.clickable(onClick = onSomeday),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.logbook)) },
                leadingContent = { Icon(Icons.Outlined.History, null) },
                modifier = Modifier.clickable(onClick = onLogbook),
            )
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionHeader(stringResource(R.string.projects), Modifier.weight(1f))
                AppButton(stringResource(R.string.new_area), onClick = { creatingArea = true }, kind = ButtonKind.TEXT)
                AppButton(stringResource(R.string.new_project), onClick = { newProjectArea = null; creatingProject = true }, kind = ButtonKind.TONAL, icon = Icons.Filled.Add)
            }
            val loose = projects.filter { p -> p.areaId == null || areas.none { it.id == p.areaId } }
            if (projects.isEmpty() && areas.isEmpty()) {
                Text(
                    stringResource(R.string.projects_empty),
                    Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ProjectGroup(loose, repo, onProject)
            for (area in areas) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionHeader(area.name, Modifier.weight(1f), MaterialTheme.colorScheme.onSurface)
                    IconButton(onClick = { newProjectArea = area.id; creatingProject = true }) {
                        Icon(Icons.Filled.Add, stringResource(R.string.new_project))
                    }
                    AreaMenu(onRename = { editArea = area }, onDelete = { deleteArea = area })
                }
                ProjectGroup(projects.filter { it.areaId == area.id }, repo, onProject)
            }
            if (archived.isNotEmpty()) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.archived_projects, archived.size)) },
                    leadingContent = { Icon(Icons.Outlined.Archive, null) },
                    modifier = Modifier.clickable { showArchived = !showArchived },
                )
                if (showArchived) archived.forEach { p ->
                    ListItem(
                        headlineContent = { Text(p.name) },
                        trailingContent = {
                            TextButton(onClick = { actions.graph.launch { repo.archiveProject(p.id, false) } }) { Text(stringResource(R.string.unarchive)) }
                        },
                        modifier = Modifier.clickable { onProject(p.id) },
                    )
                }
            }
        }
    }

    if (creatingProject) {
        val duplicate = stringResource(R.string.warning_project_exists)
        TextDialog(stringResource(R.string.new_project), validate = { name ->
            if (projects.any { it.name.equals(name, ignoreCase = true) }) FieldStatus.Warning(duplicate) else FieldStatus.Normal
        }, onConfirm = { name ->
            creatingProject = false
            val area = newProjectArea
            actions.graph.launch { repo.createProject(name, area) }
        }, onDismiss = { creatingProject = false })
    }
    if (creatingArea) {
        TextDialog(stringResource(R.string.new_area), onConfirm = { name ->
            creatingArea = false
            actions.graph.launch { repo.createArea(name) }
        }, onDismiss = { creatingArea = false })
    }
    editArea?.let { a ->
        TextDialog(stringResource(R.string.rename), initial = a.name, onConfirm = { name ->
            editArea = null
            actions.graph.launch { repo.renameArea(a.id, name) }
        }, onDismiss = { editArea = null })
    }
    deleteArea?.let { a ->
        ConfirmDialog(
            stringResource(R.string.delete_area_title, a.name), stringResource(R.string.delete_area_text), stringResource(R.string.delete),
            onConfirm = { deleteArea = null; actions.graph.launch { repo.deleteArea(a.id) } },
            onDismiss = { deleteArea = null },
        )
    }
}

@Composable
private fun AreaMenu(onRename: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more)) }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, onClick = { open = false; onRename() })
            DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = { open = false; onDelete() })
        }
    }
}

@Composable
private fun ProjectGroup(projects: List<ProjectEntity>, repo: Repository, onProject: (String) -> Unit) {
    val members = LocalMembers.current
    val graph = rememberTaskActions().graph
    ReorderableColumn(
        items = projects,
        key = { it.id },
        onMove = { ordered, idx -> graph.launch { repo.reorderProject(ordered, idx) } },
    ) { p, dragging ->
        ListItem(
            headlineContent = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingContent = { Icon(Icons.Outlined.Folder, null, Modifier.size(Tokens.iconBody), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    p.picId?.let { members[it] }?.let { MemberAvatar(it, size = 26.dp, modifier = Modifier.padding(end = 8.dp)) }
                    Icon(Icons.Filled.DragHandle, stringResource(R.string.cd_reorder), tint = MaterialTheme.colorScheme.outline)
                }
            },
            tonalElevation = if (dragging) 4.dp else 0.dp,
            modifier = Modifier.clickable { onProject(p.id) },
        )
    }
}
