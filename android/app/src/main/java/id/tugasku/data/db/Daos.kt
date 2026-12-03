package id.tugasku.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

private const val ROW_SELECT = """
    SELECT t.*, p.name AS projectName, p.color AS projectColor,
        (SELECT COUNT(*) FROM tasks s WHERE s.parentId = t.id AND s.deletedAt IS NULL) AS subtaskTotal,
        (SELECT COUNT(*) FROM tasks s WHERE s.parentId = t.id AND s.deletedAt IS NULL AND s.completedAt IS NOT NULL) AS subtaskDone,
        (SELECT COUNT(*) FROM checklist_items c WHERE c.taskId = t.id AND c.deletedAt IS NULL) AS checklistTotal,
        (SELECT COUNT(*) FROM checklist_items c WHERE c.taskId = t.id AND c.deletedAt IS NULL AND c.done = 1) AS checklistDone,
        (SELECT GROUP_CONCAT(l.name, ', ') FROM task_labels tl JOIN labels l ON l.id = tl.labelId
            WHERE tl.taskId = t.id AND tl.deletedAt IS NULL AND l.deletedAt IS NULL) AS labelNames,
        (SELECT COUNT(*) FROM reminders r WHERE r.taskId = t.id AND r.deletedAt IS NULL) AS reminderCount,
        (SELECT COUNT(*) FROM attachments a WHERE a.taskId = t.id AND a.deletedAt IS NULL) AS attachmentCount,
        (SELECT COALESCE(SUM(e.endedAt - e.startedAt), 0) FROM time_entries e
            WHERE e.taskId = t.id AND e.deletedAt IS NULL AND e.endedAt IS NOT NULL) AS trackedMs
    FROM tasks t LEFT JOIN projects p ON p.id = t.projectId
"""

private const val ACTIVE = "t.deletedAt IS NULL AND (p.id IS NULL OR (p.deletedAt IS NULL AND p.archivedAt IS NULL))"

@Dao
interface TaskDao {
    @Upsert
    suspend fun upsert(task: TaskEntity)

    @Upsert
    suspend fun upsertAll(tasks: List<TaskEntity>)

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: String): TaskEntity?

    @Query("SELECT * FROM tasks WHERE id IN (:ids)")
    suspend fun getAll(ids: List<String>): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id")
    fun observe(id: String): Flow<TaskEntity?>

    @Query("SELECT * FROM tasks")
    suspend fun everything(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE parentId = :parentId AND deletedAt IS NULL ORDER BY sortKey")
    suspend fun children(parentId: String): List<TaskEntity>

    @Query("$ROW_SELECT WHERE $ACTIVE AND t.completedAt IS NULL AND t.someday = 0 AND (t.startDate <= :today OR t.deadline <= :today) ORDER BY t.evening, COALESCE(t.startTime, '99'), t.priority, t.sortKey")
    fun today(today: String): Flow<List<TaskRow>>

    @Query("$ROW_SELECT WHERE $ACTIVE AND t.completedAt IS NULL AND t.someday = 0 AND (t.startDate <= :today OR t.deadline <= :today) ORDER BY t.priority, t.sortKey")
    suspend fun todaySnapshot(today: String): List<TaskRow>

    @Query("$ROW_SELECT WHERE $ACTIVE AND t.completedAt IS NULL AND t.someday = 0 AND ((t.startDate > :today AND t.startDate <= :until) OR (t.startDate IS NULL AND t.deadline > :today AND t.deadline <= :until)) ORDER BY COALESCE(t.startDate, t.deadline), COALESCE(t.startTime, '99'), t.priority, t.sortKey")
    fun upcoming(today: String, until: String): Flow<List<TaskRow>>

    @Query("$ROW_SELECT WHERE t.deletedAt IS NULL AND t.projectId IS NULL AND t.parentId IS NULL AND t.completedAt IS NULL AND t.someday = 0 AND t.startDate IS NULL AND t.deadline IS NULL ORDER BY t.sortKey DESC")
    fun inbox(): Flow<List<TaskRow>>

    @Query("SELECT COUNT(*) FROM tasks WHERE deletedAt IS NULL AND projectId IS NULL AND parentId IS NULL AND completedAt IS NULL AND someday = 0 AND startDate IS NULL AND deadline IS NULL")
    fun inboxCount(): Flow<Int>

    @Query("$ROW_SELECT WHERE $ACTIVE AND t.completedAt IS NULL AND t.someday = 1 ORDER BY t.sortKey")
    fun someday(): Flow<List<TaskRow>>

    @Query("$ROW_SELECT WHERE t.deletedAt IS NULL AND t.completedAt IS NOT NULL ORDER BY t.completedAt DESC LIMIT :limit")
    fun logbook(limit: Int = 500): Flow<List<TaskRow>>

    @Query("$ROW_SELECT WHERE t.deletedAt IS NULL AND t.projectId = :projectId AND t.parentId IS NULL AND t.completedAt IS NULL ORDER BY t.sortKey")
    fun forProject(projectId: String): Flow<List<TaskRow>>

    @Query("$ROW_SELECT WHERE $ACTIVE AND t.parentId IS NULL ORDER BY t.sortKey")
    fun everyRow(): Flow<List<TaskRow>>

    /** Subtasks included: work is assigned per person at any level. */
    @Query("$ROW_SELECT WHERE $ACTIVE ORDER BY t.sortKey")
    fun everyRowWithSubtasks(): Flow<List<TaskRow>>

    /** Open and completed, subtasks included; the calendar counts every piece of work. */
    @Query("$ROW_SELECT WHERE t.deletedAt IS NULL AND t.projectId = :projectId ORDER BY t.sortKey")
    fun allForProject(projectId: String): Flow<List<TaskRow>>

    @Query("$ROW_SELECT WHERE t.deletedAt IS NULL AND t.parentId = :parentId ORDER BY t.completedAt IS NOT NULL, t.sortKey")
    fun subtasks(parentId: String): Flow<List<TaskRow>>

    @Query("$ROW_SELECT JOIN task_fts f ON f.rowid = t.rowid WHERE t.deletedAt IS NULL AND task_fts MATCH :query ORDER BY t.completedAt IS NOT NULL, t.updatedAt DESC LIMIT 200")
    fun searchFts(query: String): Flow<List<TaskRow>>

    @Query("$ROW_SELECT WHERE t.deletedAt IS NULL AND (p.name LIKE :like OR t.id IN (SELECT tl.taskId FROM task_labels tl JOIN labels l ON l.id = tl.labelId WHERE l.name LIKE :like AND tl.deletedAt IS NULL)) ORDER BY t.completedAt IS NOT NULL LIMIT 200")
    fun searchMeta(like: String): Flow<List<TaskRow>>

    @Query("SELECT MAX(sortKey) FROM tasks WHERE (projectId IS :projectId) AND (sectionId IS :sectionId) AND (parentId IS :parentId)")
    suspend fun maxSortKey(projectId: String?, sectionId: String?, parentId: String?): String?

    @Query("SELECT * FROM tasks WHERE deletedAt IS NULL AND completedAt IS NULL AND (startDate IS NOT NULL OR deadline IS NOT NULL)")
    suspend fun scheduled(): List<TaskEntity>
}

@Dao
interface ProjectDao {
    @Upsert
    suspend fun upsertArea(area: AreaEntity)

    @Upsert
    suspend fun upsertAreas(areas: List<AreaEntity>)

    @Upsert
    suspend fun upsertProject(project: ProjectEntity)

    @Upsert
    suspend fun upsertProjects(projects: List<ProjectEntity>)

    @Upsert
    suspend fun upsertSection(section: SectionEntity)

    @Upsert
    suspend fun upsertSections(sections: List<SectionEntity>)

    @Query("SELECT * FROM areas WHERE deletedAt IS NULL ORDER BY sortKey")
    fun areas(): Flow<List<AreaEntity>>

    @Query("SELECT * FROM projects WHERE deletedAt IS NULL AND archivedAt IS NULL ORDER BY sortKey")
    fun projects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE deletedAt IS NULL AND archivedAt IS NOT NULL ORDER BY archivedAt DESC")
    fun archivedProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id")
    fun observeProject(id: String): Flow<ProjectEntity?>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun project(id: String): ProjectEntity?

    @Query("SELECT * FROM areas WHERE id = :id")
    suspend fun area(id: String): AreaEntity?

    @Query("SELECT * FROM projects WHERE deletedAt IS NULL AND LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun projectByName(name: String): ProjectEntity?

    @Query("SELECT * FROM sections WHERE projectId = :projectId AND deletedAt IS NULL ORDER BY sortKey")
    fun sections(projectId: String): Flow<List<SectionEntity>>

    @Query("SELECT * FROM sections WHERE id = :id")
    suspend fun section(id: String): SectionEntity?

    @Query("SELECT * FROM sections WHERE deletedAt IS NULL ORDER BY sortKey")
    fun allSections(): Flow<List<SectionEntity>>

    @Query("SELECT MAX(sortKey) FROM projects")
    suspend fun maxProjectKey(): String?

    @Query("SELECT MAX(sortKey) FROM areas")
    suspend fun maxAreaKey(): String?

    @Query("SELECT MAX(sortKey) FROM sections WHERE projectId = :projectId")
    suspend fun maxSectionKey(projectId: String): String?

    @Query("SELECT * FROM areas")
    suspend fun allAreas(): List<AreaEntity>

    @Query("SELECT * FROM projects")
    suspend fun allProjects(): List<ProjectEntity>

    @Query("SELECT * FROM sections")
    suspend fun everySection(): List<SectionEntity>
}

private const val ATTACHMENT_SELECT = """
    SELECT a.*, COALESCE(a.projectId, t.projectId) AS tagProjectId, p.name AS projectName, t.title AS taskTitle
    FROM attachments a
    LEFT JOIN tasks t ON t.id = a.taskId
    LEFT JOIN projects p ON p.id = COALESCE(a.projectId, t.projectId) AND p.deletedAt IS NULL
    WHERE a.deletedAt IS NULL AND (t.id IS NULL OR t.deletedAt IS NULL)
"""

@Dao
interface TimeDao {
    @Upsert
    suspend fun upsert(entry: TimeEntryEntity)

    @Upsert
    suspend fun upsertAll(entries: List<TimeEntryEntity>)

    @Query("SELECT * FROM time_entries")
    suspend fun everything(): List<TimeEntryEntity>

    @Query("SELECT * FROM time_entries WHERE endedAt IS NULL AND deletedAt IS NULL")
    suspend fun runningOnce(): List<TimeEntryEntity>

    @Query("SELECT e.*, t.title AS taskTitle FROM time_entries e JOIN tasks t ON t.id = e.taskId WHERE e.endedAt IS NULL AND e.deletedAt IS NULL LIMIT 1")
    fun running(): Flow<RunningTimer?>

    @Query("SELECT * FROM time_entries WHERE taskId = :taskId AND deletedAt IS NULL ORDER BY startedAt DESC")
    fun forTask(taskId: String): Flow<List<TimeEntryEntity>>

    @Query("SELECT entity, op, payload, createdAt FROM outbox WHERE entity IN ('task', 'attachment', 'project') ORDER BY seq DESC LIMIT :limit")
    fun activity(limit: Int): Flow<List<ActivityEntry>>
}

@Dao
interface AttachmentDao {
    @Upsert
    suspend fun upsert(attachment: AttachmentEntity)

    @Upsert
    suspend fun upsertAll(attachments: List<AttachmentEntity>)

    @Query("SELECT * FROM attachments WHERE id = :id")
    suspend fun get(id: String): AttachmentEntity?

    @Query("SELECT * FROM attachments")
    suspend fun everything(): List<AttachmentEntity>

    /** A null projectId searches every project; the query matches file name, task title or project name. */
    @Query("$ATTACHMENT_SELECT AND (:projectId IS NULL OR COALESCE(a.projectId, t.projectId) = :projectId) AND (a.name LIKE :like OR t.title LIKE :like OR p.name LIKE :like) ORDER BY a.createdAt DESC")
    fun search(projectId: String?, like: String): Flow<List<AttachmentRow>>

    @Query("$ATTACHMENT_SELECT AND a.taskId = :taskId ORDER BY a.createdAt")
    fun forTask(taskId: String): Flow<List<AttachmentRow>>
}

@Dao
interface TeamDao {
    @Upsert
    suspend fun upsertMember(member: MemberEntity)

    @Upsert
    suspend fun upsertMembers(members: List<MemberEntity>)

    @Query("SELECT * FROM members WHERE deletedAt IS NULL ORDER BY sortKey")
    fun members(): Flow<List<MemberEntity>>

    @Query("SELECT * FROM members WHERE id = :id")
    suspend fun member(id: String): MemberEntity?

    @Query("SELECT * FROM members")
    suspend fun allMembers(): List<MemberEntity>

    @Query("SELECT MAX(sortKey) FROM members")
    suspend fun maxMemberKey(): String?

    @Upsert
    suspend fun upsertFollowUp(followUp: FollowUpEntity)

    @Upsert
    suspend fun upsertFollowUps(followUps: List<FollowUpEntity>)

    @Query("SELECT * FROM follow_ups WHERE id = :id")
    suspend fun followUp(id: String): FollowUpEntity?

    @Query("SELECT * FROM follow_ups WHERE deletedAt IS NULL ORDER BY checkedAt DESC")
    fun followUps(): Flow<List<FollowUpEntity>>

    @Query("SELECT * FROM follow_ups WHERE deletedAt IS NULL ORDER BY checkedAt DESC")
    suspend fun followUpsOnce(): List<FollowUpEntity>

    @Query("SELECT * FROM follow_ups WHERE projectId = :projectId AND deletedAt IS NULL ORDER BY checkedAt DESC")
    fun followUpsFor(projectId: String): Flow<List<FollowUpEntity>>

    @Query("SELECT * FROM follow_ups")
    suspend fun allFollowUps(): List<FollowUpEntity>
}

@Dao
interface DetailDao {
    @Upsert
    suspend fun upsertChecklist(item: ChecklistItemEntity)

    @Upsert
    suspend fun upsertChecklists(items: List<ChecklistItemEntity>)

    @Query("SELECT * FROM checklist_items WHERE taskId = :taskId AND deletedAt IS NULL ORDER BY sortKey")
    fun checklist(taskId: String): Flow<List<ChecklistItemEntity>>

    @Query("SELECT * FROM checklist_items WHERE taskId = :taskId AND deletedAt IS NULL ORDER BY sortKey")
    suspend fun checklistOnce(taskId: String): List<ChecklistItemEntity>

    @Query("SELECT * FROM checklist_items WHERE id = :id")
    suspend fun checklistItem(id: String): ChecklistItemEntity?

    @Query("SELECT * FROM checklist_items")
    suspend fun allChecklist(): List<ChecklistItemEntity>

    @Query("SELECT * FROM checklist_items WHERE deletedAt IS NULL ORDER BY taskId, sortKey")
    fun liveChecklists(): Flow<List<ChecklistItemEntity>>

    @Upsert
    suspend fun upsertLabel(label: LabelEntity)

    @Upsert
    suspend fun upsertLabels(labels: List<LabelEntity>)

    @Query("SELECT * FROM labels WHERE deletedAt IS NULL ORDER BY name COLLATE NOCASE")
    fun labels(): Flow<List<LabelEntity>>

    @Query("SELECT * FROM labels WHERE deletedAt IS NULL AND LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun labelByName(name: String): LabelEntity?

    @Query("SELECT * FROM labels")
    suspend fun allLabels(): List<LabelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTaskLabel(link: TaskLabelEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTaskLabels(links: List<TaskLabelEntity>)

    @Query("SELECT l.* FROM labels l JOIN task_labels tl ON tl.labelId = l.id WHERE tl.taskId = :taskId AND tl.deletedAt IS NULL AND l.deletedAt IS NULL ORDER BY l.name")
    fun labelsFor(taskId: String): Flow<List<LabelEntity>>

    @Query("SELECT * FROM task_labels WHERE taskId = :taskId")
    suspend fun linksFor(taskId: String): List<TaskLabelEntity>

    @Query("SELECT * FROM task_labels")
    suspend fun allTaskLabels(): List<TaskLabelEntity>

    @Upsert
    suspend fun upsertReminder(reminder: ReminderEntity)

    @Upsert
    suspend fun upsertReminders(reminders: List<ReminderEntity>)

    @Query("SELECT * FROM reminders WHERE taskId = :taskId AND deletedAt IS NULL ORDER BY createdAt")
    fun reminders(taskId: String): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE taskId = :taskId AND deletedAt IS NULL")
    suspend fun remindersOnce(taskId: String): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE taskId = :taskId")
    suspend fun remindersIncludingRemoved(taskId: String): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun reminder(id: String): ReminderEntity?

    @Query("SELECT r.* FROM reminders r JOIN tasks t ON t.id = r.taskId WHERE r.deletedAt IS NULL AND t.deletedAt IS NULL AND t.completedAt IS NULL")
    suspend fun activeReminders(): List<ReminderEntity>

    @Query("SELECT * FROM reminders")
    suspend fun allReminders(): List<ReminderEntity>

    @Insert
    suspend fun appendOutbox(entry: OutboxEntity)

    @Query("DELETE FROM outbox WHERE createdAt < :before")
    suspend fun trimOutbox(before: Long)
}
