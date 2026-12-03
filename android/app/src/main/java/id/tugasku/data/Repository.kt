package id.tugasku.data

import androidx.room.withTransaction
import id.tugasku.core.FractionalIndex
import id.tugasku.core.Ids
import id.tugasku.core.VersionClock
import id.tugasku.data.db.AppDatabase
import id.tugasku.data.db.AreaEntity
import id.tugasku.data.db.AttachmentEntity
import id.tugasku.data.db.ChecklistItemEntity
import id.tugasku.data.db.FollowUpEntity
import id.tugasku.data.db.MemberEntity
import id.tugasku.data.db.LabelEntity
import id.tugasku.data.db.OutboxEntity
import id.tugasku.data.db.ProjectEntity
import id.tugasku.data.db.ReminderEntity
import id.tugasku.data.db.SectionEntity
import id.tugasku.data.db.SyncMeta
import id.tugasku.data.db.TaskEntity
import id.tugasku.data.db.TaskLabelEntity
import id.tugasku.data.db.TaskRow
import id.tugasku.data.db.TimeEntryEntity
import id.tugasku.domain.parser.ParsedTask
import id.tugasku.domain.recurrence.RRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Side effects that must follow a committed write: alarms and widgets. */
interface ChangeListener {
    suspend fun tasksChanged(taskIds: Collection<String>)
    suspend fun everythingChanged()
}

data class TaskDraft(
    val title: String,
    val notes: String = "",
    val projectId: String? = null,
    val sectionId: String? = null,
    val parentId: String? = null,
    val priority: Int = 4,
    val startDate: LocalDate? = null,
    val startTime: LocalTime? = null,
    val durationMinutes: Int? = null,
    val deadline: LocalDate? = null,
    val someday: Boolean = false,
    val rrule: RRule? = null,
    val repeatFromCompletion: Boolean = false,
    val labelNames: List<String> = emptyList(),
    val assigneeId: String? = null,
)

class Repository(
    private val db: AppDatabase,
    private val deviceId: () -> String,
    private val settings: SettingsStore,
    private val clock: VersionClock = VersionClock(),
) {
    var listener: ChangeListener? = null

    private val tasks = db.tasks()
    private val projects = db.projects()
    private val details = db.details()
    private val attachments = db.attachments()
    private val time = db.time()
    private val team = db.team()
    private val json = Json { encodeDefaults = true }

    private fun now() = System.currentTimeMillis()

    fun newMeta(): SyncMeta {
        val t = now()
        return SyncMeta(createdAt = t, updatedAt = t, version = clock.next(), deviceId = deviceId())
    }

    private fun SyncMeta.touched() = copy(updatedAt = now(), version = clock.next(), deviceId = deviceId())
    private fun SyncMeta.removed() = copy(deletedAt = now(), updatedAt = now(), version = clock.next(), deviceId = deviceId())
    private fun SyncMeta.restored() = copy(deletedAt = null, updatedAt = now(), version = clock.next(), deviceId = deviceId())

    private suspend inline fun <reified T> log(entity: String, id: String, op: String, value: T) {
        details.appendOutbox(OutboxEntity(entity = entity, entityId = id, op = op, payload = json.encodeToString(value), createdAt = now()))
    }

    private suspend fun saveTask(task: TaskEntity, op: String = "upsert") {
        tasks.upsert(task)
        log("task", task.id, op, task)
    }

    private suspend fun notifyTasks(ids: Collection<String>) = listener?.tasksChanged(ids)
    private suspend fun notifyAll() = listener?.everythingChanged()

    // Queries

    fun today(today: LocalDate): Flow<List<TaskRow>> = tasks.today(today.toString())
    suspend fun todaySnapshot(today: LocalDate): List<TaskRow> = tasks.todaySnapshot(today.toString())
    fun upcoming(today: LocalDate, days: Long = 14): Flow<List<TaskRow>> = tasks.upcoming(today.toString(), today.plusDays(days).toString())
    fun inbox(): Flow<List<TaskRow>> = tasks.inbox()
    fun inboxCount(): Flow<Int> = tasks.inboxCount()
    fun someday(): Flow<List<TaskRow>> = tasks.someday()
    fun logbook(): Flow<List<TaskRow>> = tasks.logbook()
    fun projectTasks(projectId: String): Flow<List<TaskRow>> = tasks.forProject(projectId)
    fun projectAllTasks(projectId: String): Flow<List<TaskRow>> = tasks.allForProject(projectId)
    fun everyRow(): Flow<List<TaskRow>> = tasks.everyRow()
    fun everyRowWithSubtasks(): Flow<List<TaskRow>> = tasks.everyRowWithSubtasks()
    fun subtasks(parentId: String): Flow<List<TaskRow>> = tasks.subtasks(parentId)
    fun task(id: String): Flow<TaskEntity?> = tasks.observe(id)
    suspend fun taskOnce(id: String): TaskEntity? = tasks.get(id)
    suspend fun subtasksOnce(parentId: String): List<TaskEntity> = tasks.children(parentId)
    suspend fun checklistOnce(taskId: String) = details.checklistOnce(taskId)
    suspend fun projectOnce(id: String) = projects.project(id)
    fun checklist(taskId: String) = details.checklist(taskId)
    fun allChecklists() = details.liveChecklists()
    fun labels() = details.labels()
    fun labelsFor(taskId: String) = details.labelsFor(taskId)
    fun reminders(taskId: String) = details.reminders(taskId)
    fun areas() = projects.areas()
    fun projects() = projects.projects()
    fun archivedProjects() = projects.archivedProjects()
    fun project(id: String) = projects.observeProject(id)
    fun sections(projectId: String) = projects.sections(projectId)
    fun allSections() = projects.allSections()

    fun search(query: String): Flow<List<TaskRow>> {
        val words = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            .map { w -> w.replace(Regex("[\"*^():\\-]"), "") }.filter { it.isNotEmpty() }
        if (words.isEmpty()) return flowOf(emptyList())
        val fts = tasks.searchFts(words.joinToString(" ") { "$it*" })
        val meta = tasks.searchMeta("%${query.trim()}%")
        return combine(fts, meta) { a, b -> (a + b).distinctBy { it.task.id } }
    }

    // Tasks

    suspend fun createTask(draft: TaskDraft): String {
        val id = Ids.uuid7()
        val defaultOffset = settings.current().defaultReminderOffset
        db.withTransaction {
            val key = FractionalIndex.after(tasks.maxSortKey(draft.projectId, draft.sectionId, draft.parentId))
            val task = TaskEntity(
                id = id,
                parentId = draft.parentId,
                projectId = draft.projectId,
                sectionId = draft.sectionId,
                title = draft.title.trim(),
                notes = draft.notes,
                priority = draft.priority,
                startDate = draft.startDate?.toString(),
                startTime = draft.startTime?.toString(),
                durationMinutes = draft.durationMinutes,
                deadline = draft.deadline?.toString(),
                someday = draft.someday,
                rrule = draft.rrule?.format(),
                repeatFromCompletion = draft.repeatFromCompletion,
                tz = ZoneId.systemDefault().id,
                sortKey = key,
                assigneeId = draft.assigneeId,
                meta = newMeta(),
            )
            saveTask(task, "insert")
            for (name in draft.labelNames.distinctBy { it.lowercase() }) {
                val label = labelNamedInTx(name)
                details.upsertTaskLabel(TaskLabelEntity(id, label.id, newMeta()))
            }
            if (draft.startTime != null && defaultOffset >= 0) {
                insertReminder(ReminderEntity(Ids.uuid7(), id, ReminderEntity.RELATIVE, offsetMinutes = defaultOffset, meta = newMeta()))
            }
        }
        notifyTasks(listOf(id))
        return id
    }

    /** Turns a parsed quick-add line into a task; an unknown #project is created only when asked. */
    suspend fun createFromParsed(
        parsed: ParsedTask,
        fallbackProjectId: String? = null,
        fallbackSectionId: String? = null,
        fallbackDate: LocalDate? = null,
        createMissingProject: Boolean = true,
        notes: String = "",
    ): String {
        val named = parsed.project?.let { name ->
            projects.projectByName(name)?.id ?: if (createMissingProject) createProject(name, null) else null
        }
        val projectId = named ?: fallbackProjectId
        val date = parsed.startDate ?: fallbackDate.takeIf { !parsed.someday }
        return createTask(
            TaskDraft(
                title = parsed.title.ifBlank { parsed.tokens.joinToString(" ") { it.text } },
                notes = notes,
                projectId = projectId,
                sectionId = if (named == null) fallbackSectionId else null,
                priority = parsed.priority ?: 4,
                startDate = date,
                startTime = parsed.startTime,
                durationMinutes = parsed.durationMinutes,
                someday = parsed.someday,
                rrule = parsed.rrule,
                repeatFromCompletion = parsed.repeatFromCompletion,
                labelNames = parsed.labels,
            ),
        )
    }

    suspend fun projectExists(name: String): Boolean = projects.projectByName(name) != null

    suspend fun updateTask(id: String, transform: (TaskEntity) -> TaskEntity) {
        var scheduleChanged = false
        db.withTransaction {
            val old = tasks.get(id) ?: return@withTransaction
            val new = transform(old)
            if (new == old) return@withTransaction
            scheduleChanged = old.startDate != new.startDate || old.startTime != new.startTime || old.deadline != new.deadline
            saveTask(new.copy(meta = old.meta.touched()))
            if (scheduleChanged) rearmRemindersInTx(id)
        }
        notifyTasks(listOf(id))
    }

    suspend fun updateMany(ids: Collection<String>, transform: (TaskEntity) -> TaskEntity) {
        db.withTransaction {
            for (old in tasks.getAll(ids.toList())) {
                val new = transform(old)
                if (new != old) {
                    saveTask(new.copy(meta = old.meta.touched()))
                    if (old.startDate != new.startDate || old.startTime != new.startTime) rearmRemindersInTx(old.id)
                }
            }
        }
        notifyTasks(ids)
    }

    suspend fun schedule(ids: Collection<String>, date: LocalDate?) = updateMany(ids) {
        it.copy(startDate = date?.toString(), someday = false, startTime = if (date == null) null else it.startTime)
    }

    suspend fun moveToProject(ids: Collection<String>, projectId: String?, sectionId: String? = null) = updateMany(ids) {
        it.copy(projectId = projectId, sectionId = sectionId, parentId = null)
    }

    suspend fun hasOpenSubtasks(id: String): Boolean = tasks.children(id).any { it.completedAt == null }

    /**
     * Completing a repeating task logs this occurrence and spawns the next one, with fresh
     * subtasks, checklist, labels and reminders. Returns the id of the spawned task, if any.
     */
    suspend fun setCompleted(id: String, done: Boolean, includeSubtasks: Boolean = false): String? {
        var spawned: String? = null
        val touched = mutableListOf(id)
        db.withTransaction {
            val task = tasks.get(id) ?: return@withTransaction
            if ((task.completedAt != null) == done) return@withTransaction
            val stamp = if (done) now() else null
            saveTask(task.copy(completedAt = stamp, meta = task.meta.touched()), if (done) "complete" else "uncomplete")
            if (done && includeSubtasks) {
                for (child in tasks.children(id).filter { it.completedAt == null }) {
                    saveTask(child.copy(completedAt = stamp, meta = child.meta.touched()), "complete")
                    touched += child.id
                }
            }
            if (done) {
                spawned = spawnNextOccurrenceInTx(task)
                for (e in time.runningOnce().filter { it.taskId == id }) {
                    time.upsert(e.copy(endedAt = now(), meta = e.meta.touched()))
                }
            }
        }
        spawned?.let { touched += it }
        notifyTasks(touched)
        return spawned
    }

    private suspend fun spawnNextOccurrenceInTx(task: TaskEntity): String? {
        val rule = RRule.parse(task.rrule) ?: return null
        val today = LocalDate.now()
        val current = task.startDate?.let(LocalDate::parse) ?: task.deadline?.let(LocalDate::parse) ?: today
        val next = if (task.repeatFromCompletion) {
            rule.afterCompletion(today)
        } else {
            val candidate = rule.nextAfter(current, current) ?: return null
            if (candidate < today) rule.nextAfter(current, today.minusDays(1)) ?: return null else candidate
        }
        val shift = java.time.temporal.ChronoUnit.DAYS.between(current, next)
        val newId = Ids.uuid7()
        val anchorShift = { s: String? -> s?.let { LocalDate.parse(it).plusDays(shift).toString() } }
        saveTask(
            task.copy(
                id = newId,
                completedAt = null,
                status = TaskEntity.STATUS_TODO,
                startDate = if (task.startDate != null) next.toString() else null,
                deadline = if (task.startDate == null) next.toString() else anchorShift(task.deadline),
                meta = newMeta(),
            ),
            "insert",
        )
        for (child in tasks.children(task.id)) {
            saveTask(
                child.copy(
                    id = Ids.uuid7(), parentId = newId, completedAt = null, status = TaskEntity.STATUS_TODO,
                    startDate = anchorShift(child.startDate), deadline = anchorShift(child.deadline), meta = newMeta(),
                ),
                "insert",
            )
        }
        details.upsertChecklists(details.checklistOnce(task.id).map { it.copy(id = Ids.uuid7(), taskId = newId, done = false, meta = newMeta()) })
        details.upsertTaskLabels(details.linksFor(task.id).filter { it.meta.deletedAt == null }.map { it.copy(taskId = newId, meta = newMeta()) })
        details.upsertReminders(
            details.remindersOnce(task.id).map { r ->
                r.copy(
                    id = Ids.uuid7(), taskId = newId, firedAt = null, snoozedUntil = null,
                    atMillis = r.atMillis?.plus(shift * 86_400_000L), meta = newMeta(),
                )
            },
        )
        return newId
    }

    suspend fun delete(ids: Collection<String>) {
        db.withTransaction {
            for (task in tasks.getAll(ids.toList())) {
                saveTask(task.copy(meta = task.meta.removed()), "delete")
                for (child in tasks.children(task.id)) saveTask(child.copy(meta = child.meta.removed()), "delete")
            }
        }
        notifyTasks(ids)
    }

    suspend fun restore(ids: Collection<String>) {
        db.withTransaction {
            for (task in tasks.getAll(ids.toList())) saveTask(task.copy(meta = task.meta.restored()), "restore")
        }
        notifyTasks(ids)
    }

    /** Moves a task into [sectionId], placed before [beforeId] or at the end of that section. */
    suspend fun moveTask(id: String, projectId: String?, sectionId: String?, beforeId: String?) {
        db.withTransaction {
            val task = tasks.get(id) ?: return@withTransaction
            val siblings = tasks.everything().filter {
                it.projectId == projectId && it.sectionId == sectionId && it.parentId == null &&
                    it.meta.deletedAt == null && it.id != id
            }.sortedBy { it.sortKey }
            val idx = beforeId?.let { b -> siblings.indexOfFirst { it.id == b } } ?: -1
            val key = if (idx >= 0) {
                FractionalIndex.between(siblings.getOrNull(idx - 1)?.sortKey, siblings[idx].sortKey)
            } else {
                FractionalIndex.after(siblings.lastOrNull()?.sortKey)
            }
            saveTask(task.copy(projectId = projectId, sectionId = sectionId, sortKey = key, meta = task.meta.touched()))
        }
        notifyTasks(listOf(id))
    }

    /** Done completes the task (spawning the next repeat); any other stage reopens it if needed. */
    suspend fun setStatus(id: String, status: String) {
        val task = tasks.get(id) ?: return
        if (status == TaskEntity.STATUS_DONE) {
            setCompleted(id, true)
            return
        }
        if (task.completedAt != null) setCompleted(id, false)
        updateTask(id) { it.copy(status = status) }
    }

    /**
     * Applies a span dragged on the timeline. A single-date task stays single-date when moved,
     * and gains both dates once it is stretched over more than one day.
     */
    suspend fun setSpan(id: String, start: LocalDate, end: LocalDate) = updateTask(id) { t ->
        val ranged = start != end
        t.copy(
            startDate = if (t.startDate != null || ranged) start.toString() else null,
            deadline = if (t.deadline != null || ranged) end.toString() else null,
        )
    }

    // Time tracking

    fun runningTimer() = time.running()
    fun timeEntries(taskId: String) = time.forTask(taskId)
    fun activity(limit: Int = 30) = time.activity(limit)

    /** Starting a timer stops any other running one, so tracked time never overlaps. */
    suspend fun startTimer(taskId: String) {
        db.withTransaction {
            stopRunningInTx()
            val entry = TimeEntryEntity(Ids.uuid7(), taskId, startedAt = now(), meta = newMeta())
            time.upsert(entry)
            log("time_entry", entry.id, "insert", entry)
        }
        val task = tasks.get(taskId)
        if (task != null && task.completedAt == null && task.status == TaskEntity.STATUS_TODO) {
            updateTask(taskId) { it.copy(status = TaskEntity.STATUS_PROGRESS) }
        }
    }

    suspend fun stopTimer() = db.withTransaction { stopRunningInTx() }

    private suspend fun stopRunningInTx() {
        for (e in time.runningOnce()) {
            val stopped = e.copy(endedAt = now(), meta = e.meta.touched())
            time.upsert(stopped)
            log("time_entry", e.id, "upsert", stopped)
        }
    }

    suspend fun deleteTimeEntry(entry: TimeEntryEntity) {
        db.withTransaction {
            val removed = entry.copy(meta = entry.meta.removed())
            time.upsert(removed)
            log("time_entry", entry.id, "delete", removed)
        }
    }

    // Checklist

    suspend fun addChecklistItem(taskId: String, text: String) {
        if (text.isBlank()) return
        db.withTransaction {
            val last = details.checklistOnce(taskId).lastOrNull()?.sortKey
            val item = ChecklistItemEntity(Ids.uuid7(), taskId, text.trim(), sortKey = FractionalIndex.after(last), meta = newMeta())
            details.upsertChecklist(item)
            log("checklist", item.id, "insert", item)
        }
        notifyTasks(listOf(taskId))
    }

    suspend fun updateChecklistItem(id: String, transform: (ChecklistItemEntity) -> ChecklistItemEntity) {
        var taskId: String? = null
        db.withTransaction {
            val old = details.checklistItem(id) ?: return@withTransaction
            val new = transform(old).copy(meta = old.meta.touched())
            details.upsertChecklist(new)
            log("checklist", id, "upsert", new)
            taskId = old.taskId
        }
        taskId?.let { notifyTasks(listOf(it)) }
    }

    // Not via updateChecklistItem: it re-stamps meta with touched(), which drops deletedAt.
    suspend fun deleteChecklistItem(id: String) {
        var taskId: String? = null
        db.withTransaction {
            val old = details.checklistItem(id) ?: return@withTransaction
            val removed = old.copy(meta = old.meta.removed())
            details.upsertChecklist(removed)
            log("checklist", id, "delete", removed)
            taskId = old.taskId
        }
        taskId?.let { notifyTasks(listOf(it)) }
    }

    // Labels

    private suspend fun labelNamedInTx(name: String): LabelEntity {
        details.labelByName(name)?.let { return it }
        val label = LabelEntity(Ids.uuid7(), name.trim(), LABEL_COLORS[(name.hashCode() and 0x7fffffff) % LABEL_COLORS.size], newMeta())
        details.upsertLabel(label)
        log("label", label.id, "insert", label)
        return label
    }

    suspend fun createLabel(name: String): LabelEntity = db.withTransaction { labelNamedInTx(name) }

    suspend fun setLabels(taskId: String, labelIds: Set<String>) {
        db.withTransaction {
            val existing = details.linksFor(taskId).associateBy { it.labelId }
            for ((labelId, link) in existing) {
                val wanted = labelId in labelIds
                val active = link.meta.deletedAt == null
                if (wanted != active) {
                    val updated = link.copy(meta = if (wanted) link.meta.restored() else link.meta.removed())
                    details.upsertTaskLabel(updated)
                    log("task_label", "$taskId:$labelId", "upsert", updated)
                }
            }
            for (labelId in labelIds - existing.keys) {
                val link = TaskLabelEntity(taskId, labelId, newMeta())
                details.upsertTaskLabel(link)
                log("task_label", "$taskId:$labelId", "insert", link)
            }
        }
        notifyTasks(listOf(taskId))
    }

    suspend fun deleteLabel(label: LabelEntity) {
        db.withTransaction {
            val removed = label.copy(meta = label.meta.removed())
            details.upsertLabel(removed)
            log("label", label.id, "delete", removed)
        }
        notifyAll()
    }

    // Reminders

    private suspend fun insertReminder(reminder: ReminderEntity) {
        details.upsertReminder(reminder)
        log("reminder", reminder.id, "insert", reminder)
    }

    suspend fun addReminder(taskId: String, atMillis: Long? = null, offsetMinutes: Int? = null) {
        val kind = if (atMillis != null) ReminderEntity.ABSOLUTE else ReminderEntity.RELATIVE
        db.withTransaction {
            insertReminder(ReminderEntity(Ids.uuid7(), taskId, kind, atMillis = atMillis, offsetMinutes = offsetMinutes, meta = newMeta()))
        }
        notifyTasks(listOf(taskId))
    }

    suspend fun removeReminder(reminder: ReminderEntity) {
        db.withTransaction {
            val removed = reminder.copy(meta = reminder.meta.removed())
            details.upsertReminder(removed)
            log("reminder", reminder.id, "delete", removed)
        }
        notifyTasks(listOf(reminder.taskId))
    }

    suspend fun reminderOnce(id: String): ReminderEntity? = details.reminder(id)

    suspend fun activeReminders(): List<ReminderEntity> = details.activeReminders()

    suspend fun remindersFor(taskId: String): List<ReminderEntity> = details.remindersOnce(taskId)

    suspend fun remindersIncludingRemoved(taskId: String): List<ReminderEntity> = details.remindersIncludingRemoved(taskId)

    suspend fun markFired(id: String, at: Long) {
        db.withTransaction {
            val r = details.reminder(id) ?: return@withTransaction
            details.upsertReminder(r.copy(firedAt = at, meta = r.meta.touched()))
        }
    }

    suspend fun snooze(id: String, until: Long) {
        var taskId: String? = null
        db.withTransaction {
            val r = details.reminder(id) ?: return@withTransaction
            val updated = r.copy(snoozedUntil = until, meta = r.meta.touched())
            details.upsertReminder(updated)
            log("reminder", id, "snooze", updated)
            taskId = r.taskId
        }
        taskId?.let { notifyTasks(listOf(it)) }
    }

    private suspend fun rearmRemindersInTx(taskId: String) {
        for (r in details.remindersOnce(taskId)) {
            details.upsertReminder(r.copy(firedAt = null, snoozedUntil = null, meta = r.meta.touched()))
        }
    }

    // Areas, projects, sections

    suspend fun createArea(name: String): String {
        val id = Ids.uuid7()
        db.withTransaction {
            val area = AreaEntity(id, name.trim(), PROJECT_COLORS[0], FractionalIndex.after(projects.maxAreaKey()), newMeta())
            projects.upsertArea(area)
            log("area", id, "insert", area)
        }
        notifyAll()
        return id
    }

    suspend fun renameArea(id: String, name: String) {
        db.withTransaction {
            val a = projects.area(id) ?: return@withTransaction
            val updated = a.copy(name = name.trim(), meta = a.meta.touched())
            projects.upsertArea(updated)
            log("area", id, "upsert", updated)
        }
    }

    suspend fun deleteArea(id: String) {
        db.withTransaction {
            val a = projects.area(id) ?: return@withTransaction
            projects.upsertArea(a.copy(meta = a.meta.removed()))
            log("area", id, "delete", a)
            for (p in projects.allProjects().filter { it.areaId == id }) {
                projects.upsertProject(p.copy(areaId = null, meta = p.meta.touched()))
            }
        }
        notifyAll()
    }

    suspend fun createProject(name: String, areaId: String?, color: Int? = null): String {
        val id = Ids.uuid7()
        db.withTransaction {
            val count = projects.allProjects().size
            val project = ProjectEntity(
                id = id, areaId = areaId, name = name.trim(),
                color = color ?: PROJECT_COLORS[count % PROJECT_COLORS.size],
                sortKey = FractionalIndex.after(projects.maxProjectKey()), meta = newMeta(),
            )
            projects.upsertProject(project)
            log("project", id, "insert", project)
        }
        notifyAll()
        return id
    }

    suspend fun updateProject(id: String, transform: (ProjectEntity) -> ProjectEntity) {
        db.withTransaction {
            val old = projects.project(id) ?: return@withTransaction
            val new = transform(old).copy(meta = old.meta.touched())
            projects.upsertProject(new)
            log("project", id, "upsert", new)
        }
        notifyAll()
    }

    suspend fun archiveProject(id: String, archived: Boolean) = updateProject(id) { it.copy(archivedAt = if (archived) now() else null) }

    // Not via updateProject: it re-stamps meta with touched(), which drops deletedAt.
    suspend fun deleteProjects(ids: Collection<String>) {
        db.withTransaction {
            for (id in ids) {
                val old = projects.project(id) ?: continue
                val removed = old.copy(meta = old.meta.removed())
                projects.upsertProject(removed)
                log("project", id, "delete", removed)
            }
        }
        notifyAll()
    }

    suspend fun deleteProject(id: String) = deleteProjects(listOf(id))

    /** Reorders by rewriting only the moved row's key, placed between its new neighbours. */
    suspend fun reorderProject(ordered: List<ProjectEntity>, movedIndex: Int) {
        val prev = ordered.getOrNull(movedIndex - 1)?.sortKey
        val next = ordered.getOrNull(movedIndex + 1)?.sortKey
        val key = safeBetween(prev, next) ?: return renumberProjects(ordered)
        updateProject(ordered[movedIndex].id) { it.copy(sortKey = key) }
    }

    private suspend fun renumberProjects(ordered: List<ProjectEntity>) {
        db.withTransaction {
            var key: String? = null
            for (p in ordered) {
                key = FractionalIndex.after(key)
                projects.upsertProject(p.copy(sortKey = key, meta = p.meta.touched()))
            }
        }
        notifyAll()
    }

    suspend fun createSection(projectId: String, name: String): String {
        val id = Ids.uuid7()
        db.withTransaction {
            val section = SectionEntity(id, projectId, name.trim(), FractionalIndex.after(projects.maxSectionKey(projectId)), newMeta())
            projects.upsertSection(section)
            log("section", id, "insert", section)
        }
        notifyAll()
        return id
    }

    suspend fun updateSection(id: String, transform: (SectionEntity) -> SectionEntity) {
        db.withTransaction {
            val old = projects.section(id) ?: return@withTransaction
            val new = transform(old).copy(meta = old.meta.touched())
            projects.upsertSection(new)
            log("section", id, "upsert", new)
        }
        notifyAll()
    }

    /** Deleting a section keeps its tasks and moves them to the project's unsectioned group. */
    suspend fun deleteSection(id: String) {
        db.withTransaction {
            val old = projects.section(id) ?: return@withTransaction
            projects.upsertSection(old.copy(meta = old.meta.removed()))
            log("section", id, "delete", old)
            for (t in tasks.everything().filter { it.sectionId == id }) saveTask(t.copy(sectionId = null, meta = t.meta.touched()))
        }
        notifyAll()
    }

    suspend fun reorderSection(ordered: List<SectionEntity>, movedIndex: Int) {
        val key = safeBetween(ordered.getOrNull(movedIndex - 1)?.sortKey, ordered.getOrNull(movedIndex + 1)?.sortKey)
        if (key != null) {
            updateSection(ordered[movedIndex].id) { it.copy(sortKey = key) }
        } else {
            db.withTransaction {
                var k: String? = null
                for (s in ordered) {
                    k = FractionalIndex.after(k)
                    projects.upsertSection(s.copy(sortKey = k, meta = s.meta.touched()))
                }
            }
            notifyAll()
        }
    }

    private fun safeBetween(a: String?, b: String?): String? =
        if (a != null && b != null && a >= b) null else FractionalIndex.between(a, b)

    // Attachments

    fun searchAttachments(projectId: String?, query: String) = attachments.search(projectId, "%${query.trim()}%")
    fun taskAttachments(taskId: String) = attachments.forTask(taskId)

    suspend fun addAttachment(attachment: AttachmentEntity) {
        db.withTransaction {
            attachments.upsert(attachment)
            log("attachment", attachment.id, "insert", attachment)
        }
    }

    /** Returns the removed row so the caller can delete its file. */
    suspend fun removeAttachment(id: String): AttachmentEntity? = db.withTransaction {
        val old = attachments.get(id) ?: return@withTransaction null
        val removed = old.copy(meta = old.meta.removed())
        attachments.upsert(removed)
        log("attachment", id, "delete", removed)
        old
    }

    // Team and follow-ups

    fun members() = team.members()
    fun followUps() = team.followUps()
    fun projectFollowUps(projectId: String) = team.followUpsFor(projectId)
    suspend fun followUpsOnce() = team.followUpsOnce()
    suspend fun activeProjectsOnce() = projects.allProjects().filter { it.meta.deletedAt == null && it.archivedAt == null }
    suspend fun membersOnce() = team.allMembers().filter { it.meta.deletedAt == null }

    suspend fun createMember(name: String, role: String = "", photo: String? = null, phone: String? = null): String {
        val id = Ids.uuid7()
        db.withTransaction {
            val count = team.allMembers().size
            val member = MemberEntity(
                id, name.trim(), role.trim(), PROJECT_COLORS[count % PROJECT_COLORS.size],
                FractionalIndex.after(team.maxMemberKey()), newMeta(), photo, phone,
            )
            team.upsertMember(member)
            log("member", id, "insert", member)
        }
        notifyAll()
        return id
    }

    suspend fun updateMember(id: String, transform: (MemberEntity) -> MemberEntity) {
        db.withTransaction {
            val old = team.member(id) ?: return@withTransaction
            val new = transform(old).copy(meta = old.meta.touched())
            team.upsertMember(new)
            log("member", id, "upsert", new)
        }
        notifyAll()
    }

    /** Removing a member leaves their projects without a PIC rather than deleting them. */
    suspend fun deleteMember(id: String) {
        db.withTransaction {
            val old = team.member(id) ?: return@withTransaction
            val removed = old.copy(meta = old.meta.removed())
            team.upsertMember(removed)
            log("member", id, "delete", removed)
            for (p in projects.allProjects().filter { it.picId == id }) {
                projects.upsertProject(p.copy(picId = null, meta = p.meta.touched()))
            }
        }
        notifyAll()
    }

    suspend fun addFollowUp(projectId: String, note: String, session: Int, at: Long = now()) {
        db.withTransaction {
            val entry = FollowUpEntity(Ids.uuid7(), projectId, at, session, note.trim(), newMeta())
            team.upsertFollowUp(entry)
            log("follow_up", entry.id, "insert", entry)
        }
        notifyAll()
    }

    suspend fun deleteFollowUp(id: String) {
        db.withTransaction {
            val old = team.followUp(id) ?: return@withTransaction
            val removed = old.copy(meta = old.meta.removed())
            team.upsertFollowUp(removed)
            log("follow_up", id, "delete", removed)
        }
        notifyAll()
    }

    suspend fun trimOutbox(olderThanDays: Long = 30) {
        details.trimOutbox(Instant.now().minusSeconds(olderThanDays * 86_400).toEpochMilli())
    }

    companion object {
        val PROJECT_COLORS = listOf(
            0xFF4F6BED.toInt(), 0xFFE5484D.toInt(), 0xFF30A46C.toInt(), 0xFFF5A524.toInt(),
            0xFF8E4EC6.toInt(), 0xFF0091FF.toInt(), 0xFFD6409F.toInt(), 0xFF12A594.toInt(),
        )
        private val LABEL_COLORS = PROJECT_COLORS
    }
}
