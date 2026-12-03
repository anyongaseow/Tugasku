package id.tugasku.ui.screens

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.tugasku.AppGraph
import id.tugasku.R
import id.tugasku.TugaskuApp
import id.tugasku.data.db.TaskEntity
import id.tugasku.ui.components.ConfirmDialog
import id.tugasku.ui.components.DateDialog
import id.tugasku.ui.components.LocalSnackbar
import id.tugasku.ui.components.ProjectDialog
import id.tugasku.ui.components.undoable
import id.tugasku.core.Dates
import id.tugasku.ui.components.success
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Actions shared by every task list: complete with undo, schedule, move and delete. */
class TaskActions(
    val graph: AppGraph,
    private val snackbar: SnackbarHostState,
    private val context: Context,
) {
    var scheduleFor by mutableStateOf<List<String>?>(null)
    var moveFor by mutableStateOf<List<String>?>(null)
    var confirmComplete by mutableStateOf<String?>(null)
    var shareMessage by mutableStateOf<ShareMessage?>(null)
    var onDone: (() -> Unit)? = null

    /** Tasks whose tick animation is playing; the write lands after it so the row does not vanish mid-animation. */
    var completing by mutableStateOf(setOf<String>())
        private set

    private val repo get() = graph.repository

    fun toggle(task: TaskEntity) {
        val finishing = task.completedAt == null
        graph.launch {
            if (finishing && repo.hasOpenSubtasks(task.id)) {
                confirmComplete = task.id
                return@launch
            }
            complete(task.id, task.title, finishing, includeSubtasks = false)
        }
    }

    private suspend fun complete(id: String, title: String, done: Boolean, includeSubtasks: Boolean) {
        if (done) {
            completing = completing + id
            delay(COMPLETE_ANIMATION_MS)
        }
        val spawned = try {
            repo.setCompleted(id, done, includeSubtasks)
        } finally {
            completing = completing - id
        }
        if (!done) return
        graph.scope.launch {
            snackbar.undoable(context.getString(R.string.task_completed_named, title), context.getString(R.string.undo)) {
                repo.setCompleted(id, false)
                spawned?.let { repo.delete(listOf(it)) }
            }
        }
    }

    fun completeConfirmed(id: String) {
        confirmComplete = null
        graph.launch { complete(id, repo.taskOnce(id)?.title.orEmpty(), true, includeSubtasks = true) }
    }

    fun delete(ids: List<String>) {
        graph.launch {
            repo.delete(ids)
            graph.scope.launch {
                snackbar.undoable(
                    context.resources.getQuantityString(R.plurals.tasks_deleted, ids.size, ids.size),
                    context.getString(R.string.undo),
                ) { repo.restore(ids) }
            }
        }
    }

    fun share(ids: List<String>) {
        graph.launch { shareMessage = TaskMessage(context, repo).build(ids) }
    }

    fun schedule(ids: List<String>) { scheduleFor = ids }
    fun move(ids: List<String>) { moveFor = ids }

    fun applyDate(date: java.time.LocalDate?) {
        val ids = scheduleFor ?: return
        scheduleFor = null
        graph.launch {
            repo.schedule(ids, date)
            val where = date?.let { context.getString(R.string.scheduled_to, Dates.shortDate(it)) } ?: context.getString(R.string.date_cleared)
            graph.scope.launch { snackbar.success(where) }
        }
        onDone?.invoke()
    }

    fun applyProject(projectId: String?, sectionId: String?) {
        val ids = moveFor ?: return
        moveFor = null
        graph.launch {
            repo.moveToProject(ids, projectId, sectionId)
            val name = projectId?.let { graph.db.projects().project(it)?.name } ?: context.getString(R.string.inbox)
            graph.scope.launch { snackbar.success(context.getString(R.string.moved_to, name)) }
        }
        onDone?.invoke()
    }
}

@Composable
fun rememberTaskActions(): TaskActions {
    val context = LocalContext.current
    val snackbar = LocalSnackbar.current
    return remember { TaskActions(TugaskuApp.graph(context), snackbar, context) }
}

@Composable
fun TaskActionDialogs(actions: TaskActions) {
    val repo = actions.graph.repository
    if (actions.scheduleFor != null) {
        DateDialog(initial = null, onPick = actions::applyDate, onDismiss = { actions.scheduleFor = null })
    }
    if (actions.moveFor != null) {
        val projects by remember { repo.projects() }.collectAsStateWithLifecycle(emptyList())
        val sections by remember { repo.allSections() }.collectAsStateWithLifecycle(emptyList())
        ProjectDialog(projects, sections, onPick = actions::applyProject, onDismiss = { actions.moveFor = null })
    }
    actions.shareMessage?.let { m -> ShareTaskSheet(m, onDismiss = { actions.shareMessage = null }) }
    actions.confirmComplete?.let { id ->
        ConfirmDialog(
            title = stringResource(R.string.complete_all_title),
            text = stringResource(R.string.complete_all_text),
            confirm = stringResource(R.string.complete_all),
            onConfirm = { actions.completeConfirmed(id) },
            onDismiss = { actions.confirmComplete = null },
        )
    }
}

private const val COMPLETE_ANIMATION_MS = 650L
