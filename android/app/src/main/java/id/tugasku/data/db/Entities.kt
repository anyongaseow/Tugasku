package id.tugasku.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/** Columns every syncable row carries; workspaceId stays null until a team version exists. */
@Serializable
data class SyncMeta(
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val version: Long,
    val deviceId: String,
    val workspaceId: String? = null,
)

@Serializable
@Entity(tableName = "areas")
data class AreaEntity(
    @PrimaryKey val id: String,
    val name: String,
    val color: Int,
    val sortKey: String,
    @Embedded val meta: SyncMeta,
)

@Serializable
@Entity(tableName = "projects", indices = [Index("areaId")])
data class ProjectEntity(
    @PrimaryKey val id: String,
    val areaId: String? = null,
    val name: String,
    val color: Int,
    val icon: String? = null,
    val viewMode: String = VIEW_LIST,
    val archivedAt: Long? = null,
    val sortKey: String,
    @Embedded val meta: SyncMeta,
    val picId: String? = null,
    @ColumnInfo(defaultValue = "4") val priority: Int = 4,
    /** One of the CHECK_* values; null means the project is never due for a follow-up. */
    val checkFreq: String? = null,
    /** Bitmask of FollowUpSession values, used by daily checks. */
    @ColumnInfo(defaultValue = "0") val checkSessions: Int = 0,
    /** ISO weekday (1 = Monday) for weekly checks, day of month for monthly checks. */
    val checkDay: Int? = null,
) {
    companion object {
        const val VIEW_LIST = "list"
        const val VIEW_BOARD = "board"
        const val VIEW_STATUS = "status"
        const val CHECK_DAILY = "daily"
        const val CHECK_WEEKLY = "weekly"
        const val CHECK_MONTHLY = "monthly"
    }
}

@Serializable
@Entity(tableName = "members")
data class MemberEntity(
    @PrimaryKey val id: String,
    val name: String,
    val role: String = "",
    val color: Int,
    val sortKey: String,
    @Embedded val meta: SyncMeta,
    /** Path under filesDir; a new file per change so cached images never go stale. */
    val photo: String? = null,
    /** WhatsApp number in international digits (62812...), see Phones.toWhatsApp. */
    val phone: String? = null,
)

/** One check the supervisor made on a project; session is a FollowUpSession bit, or 0 outside a session. */
@Serializable
@Entity(tableName = "follow_ups", indices = [Index("projectId")])
data class FollowUpEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val checkedAt: Long,
    val session: Int = 0,
    val note: String = "",
    @Embedded val meta: SyncMeta,
)

@Serializable
@Entity(tableName = "sections", indices = [Index("projectId")])
data class SectionEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val name: String,
    val sortKey: String,
    @Embedded val meta: SyncMeta,
)

/**
 * startDate is "when to work on it" and decides Today/Upcoming; deadline is the hard due date.
 * Dates are ISO strings (yyyy-MM-dd) so SQL comparisons sort correctly.
 */
@Serializable
@Entity(
    tableName = "tasks",
    indices = [Index("projectId"), Index("parentId"), Index("startDate"), Index("completedAt")],
)
data class TaskEntity(
    @PrimaryKey val id: String,
    val parentId: String? = null,
    val projectId: String? = null,
    val sectionId: String? = null,
    val title: String,
    val notes: String = "",
    val priority: Int = 4,
    val startDate: String? = null,
    val startTime: String? = null,
    val durationMinutes: Int? = null,
    val deadline: String? = null,
    val someday: Boolean = false,
    val evening: Boolean = false,
    val completedAt: Long? = null,
    val rrule: String? = null,
    val repeatFromCompletion: Boolean = false,
    val tz: String,
    val sortKey: String,
    val assigneeId: String? = null,
    /** Workflow stage of an open task; a completed task counts as done whatever this says. */
    @ColumnInfo(defaultValue = STATUS_TODO) val status: String = STATUS_TODO,
    val estimateMinutes: Int? = null,
    @Embedded val meta: SyncMeta,
) {
    val effectiveStatus: String get() = if (completedAt != null) STATUS_DONE else status

    companion object {
        const val STATUS_TODO = "todo"
        const val STATUS_PROGRESS = "in_progress"
        const val STATUS_REVIEW = "review"
        const val STATUS_DONE = "done"
        val STATUSES = listOf(STATUS_TODO, STATUS_PROGRESS, STATUS_REVIEW, STATUS_DONE)
    }
}

@Fts4(contentEntity = TaskEntity::class)
@Entity(tableName = "task_fts")
data class TaskFts(
    val title: String,
    val notes: String,
)

@Serializable
@Entity(tableName = "checklist_items", indices = [Index("taskId")])
data class ChecklistItemEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val text: String,
    val done: Boolean = false,
    val sortKey: String,
    @Embedded val meta: SyncMeta,
)

@Serializable
@Entity(tableName = "labels")
data class LabelEntity(
    @PrimaryKey val id: String,
    val name: String,
    val color: Int,
    @Embedded val meta: SyncMeta,
)

@Serializable
@Entity(tableName = "task_labels", primaryKeys = ["taskId", "labelId"], indices = [Index("labelId")])
data class TaskLabelEntity(
    val taskId: String,
    val labelId: String,
    @Embedded val meta: SyncMeta,
)

/**
 * Source of truth for reminders; AlarmManager only mirrors this table and is rebuilt from it.
 * A reminder is due at snoozedUntil if set, otherwise at its absolute or task-relative time.
 */
@Serializable
@Entity(tableName = "reminders", indices = [Index("taskId")])
data class ReminderEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val kind: String,
    val atMillis: Long? = null,
    val offsetMinutes: Int? = null,
    val snoozedUntil: Long? = null,
    val firedAt: Long? = null,
    @Embedded val meta: SyncMeta,
) {
    companion object {
        const val ABSOLUTE = "absolute"
        const val RELATIVE = "relative"
    }
}

/**
 * A file copied into app storage under [path] (relative to filesDir). A task attachment leaves
 * projectId null and takes its project tag from the task, so the tag follows the task when it moves.
 */
@Serializable
@Entity(tableName = "attachments", indices = [Index("projectId"), Index("taskId")])
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val projectId: String? = null,
    val taskId: String? = null,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val path: String,
    @Embedded val meta: SyncMeta,
) {
    val isImage: Boolean get() = mimeType.startsWith("image/")
}

/** One stretch of tracked work; endedAt is null while the timer runs. At most one entry runs at a time. */
@Serializable
@Entity(tableName = "time_entries", indices = [Index("taskId")])
data class TimeEntryEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    @Embedded val meta: SyncMeta,
)

data class RunningTimer(
    @Embedded val entry: TimeEntryEntity,
    val taskTitle: String,
)

data class ActivityEntry(val entity: String, val op: String, val payload: String, val createdAt: Long)

data class AttachmentRow(
    @Embedded val attachment: AttachmentEntity,
    val tagProjectId: String?,
    val projectName: String?,
    val taskTitle: String?,
)

/** Append-only mutation log for a future sync engine; trimmed locally until then. */
@Entity(tableName = "outbox")
data class OutboxEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    val entity: String,
    val entityId: String,
    val op: String,
    val payload: String,
    val createdAt: Long,
)

data class TaskRow(
    @Embedded val task: TaskEntity,
    val projectName: String?,
    val projectColor: Int?,
    val subtaskTotal: Int,
    val subtaskDone: Int,
    val checklistTotal: Int,
    val checklistDone: Int,
    val labelNames: String?,
    val reminderCount: Int,
    val attachmentCount: Int = 0,
    /** Finished entries only; a running timer is shown live from [RunningTimer]. */
    val trackedMs: Long = 0,
)
