package id.tugasku.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import id.tugasku.TugaskuApp
import id.tugasku.core.Dates
import id.tugasku.data.Repository
import id.tugasku.data.TaskDraft
import id.tugasku.data.db.AppDatabase
import id.tugasku.data.db.AreaEntity
import id.tugasku.data.db.AttachmentEntity
import id.tugasku.data.db.ChecklistItemEntity
import id.tugasku.data.db.FollowUpEntity
import id.tugasku.data.db.LabelEntity
import id.tugasku.data.db.MemberEntity
import id.tugasku.data.db.ProjectEntity
import id.tugasku.data.db.ReminderEntity
import id.tugasku.data.db.SectionEntity
import id.tugasku.data.db.TaskEntity
import id.tugasku.data.db.TaskLabelEntity
import id.tugasku.data.db.TimeEntryEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Base64
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

@Serializable
data class BackupData(
    val format: Int = FORMAT,
    val exportedAt: Long,
    val areas: List<AreaEntity>,
    val projects: List<ProjectEntity>,
    val sections: List<SectionEntity>,
    val tasks: List<TaskEntity>,
    val checklist: List<ChecklistItemEntity>,
    val labels: List<LabelEntity>,
    val taskLabels: List<TaskLabelEntity>,
    val reminders: List<ReminderEntity>,
    val attachments: List<AttachmentEntity> = emptyList(),
    val timeEntries: List<TimeEntryEntity> = emptyList(),
    val members: List<MemberEntity> = emptyList(),
    val followUps: List<FollowUpEntity> = emptyList(),
    /** Avatar images keyed by their path under filesDir, as base64 JPEG. */
    val photos: Map<String, String> = emptyMap(),
    val profile: BackupProfile? = null,
) {
    companion object {
        const val FORMAT = 1
    }
}

@Serializable
data class BackupProfile(val name: String, val title: String, val photo: String?)

data class ImportResult(val tasks: Int)

class BackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val repository: Repository,
) {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true; prettyPrint = false }

    /** Includes soft-deleted rows so a restore reproduces the database exactly, tombstones and all. */
    suspend fun snapshot(): BackupData {
        val rows = rows()
        val settings = TugaskuApp.graph(context).settings.current()
        val paths = rows.members.mapNotNull { it.photo } + listOfNotNull(settings.userPhoto)
        val photos = paths.distinct().mapNotNull { path ->
            File(context.filesDir, path).takeIf { it.isFile }?.let { path to Base64.getEncoder().encodeToString(it.readBytes()) }
        }.toMap()
        return rows.copy(photos = photos, profile = BackupProfile(settings.userName, settings.userTitle, settings.userPhoto))
    }

    private suspend fun rows(): BackupData = db.withTransaction {
        BackupData(
            exportedAt = System.currentTimeMillis(),
            areas = db.projects().allAreas(),
            projects = db.projects().allProjects(),
            sections = db.projects().everySection(),
            tasks = db.tasks().everything(),
            checklist = db.details().allChecklist(),
            labels = db.details().allLabels(),
            taskLabels = db.details().allTaskLabels(),
            reminders = db.details().allReminders(),
            attachments = db.attachments().everything(),
            timeEntries = db.time().everything(),
            members = db.team().allMembers(),
            followUps = db.team().allFollowUps(),
        )
    }

    suspend fun exportJson(uri: Uri) {
        val text = json.encodeToString(snapshot())
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
    }

    suspend fun importJson(uri: Uri): ImportResult {
        val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
        return restore(json.decodeFromString<BackupData>(text))
    }

    /** Upserts by id: rows from the file win, rows only on this device are kept. */
    suspend fun restore(data: BackupData): ImportResult {
        require(data.format <= BackupData.FORMAT) { "Unsupported backup format ${data.format}" }
        db.withTransaction {
            db.projects().upsertAreas(data.areas)
            db.projects().upsertProjects(data.projects)
            db.projects().upsertSections(data.sections)
            db.tasks().upsertAll(data.tasks)
            db.details().upsertChecklists(data.checklist)
            db.details().upsertLabels(data.labels)
            db.details().upsertTaskLabels(data.taskLabels)
            db.details().upsertReminders(data.reminders)
            db.attachments().upsertAll(data.attachments)
            db.time().upsertAll(data.timeEntries)
            db.team().upsertMembers(data.members)
            db.team().upsertFollowUps(data.followUps)
        }
        for ((path, encoded) in data.photos) {
            // Paths come from a file the user picked, so only plain names inside avatars/ are written.
            if (!AVATAR_PATH.matches(path)) continue
            val file = File(context.filesDir, path)
            if (!file.exists()) runCatching { file.parentFile?.mkdirs(); file.writeBytes(Base64.getDecoder().decode(encoded)) }
        }
        data.profile?.let { p ->
            val settings = TugaskuApp.graph(context).settings
            settings.setProfile(p.name, p.title)
            settings.setUserPhoto(p.photo?.takeIf { AVATAR_PATH.matches(it) })
        }
        TugaskuApp.graph(context).scheduler.rescheduleAll()
        TugaskuApp.graph(context).refreshWidgets()
        return ImportResult(data.tasks.count { it.meta.deletedAt == null })
    }

    suspend fun exportCsv(uri: Uri) {
        val data = snapshot()
        val projects = data.projects.associateBy { it.id }
        val sections = data.sections.associateBy { it.id }
        val labels = data.labels.associateBy { it.id }
        val linksByTask = data.taskLabels.filter { it.meta.deletedAt == null }.groupBy { it.taskId }
        val rows = buildList {
            add(CSV_HEADER)
            for (t in data.tasks.filter { it.meta.deletedAt == null }) {
                add(
                    listOf(
                        t.id, t.title, projects[t.projectId]?.name.orEmpty(), sections[t.sectionId]?.name.orEmpty(),
                        "p${t.priority}", t.startDate.orEmpty(), t.startTime.orEmpty(), t.deadline.orEmpty(),
                        t.completedAt?.let { Instant.ofEpochMilli(it).toString() }.orEmpty(),
                        linksByTask[t.id].orEmpty().mapNotNull { labels[it.labelId]?.name }.joinToString(";"),
                        t.rrule.orEmpty(), t.notes, t.parentId.orEmpty(),
                    ),
                )
            }
        }
        context.contentResolver.openOutputStream(uri, "wt")!!.use { out ->
            out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            out.write(rows.joinToString("\r\n") { r -> r.joinToString(",") { csvEscape(it) } }.toByteArray())
        }
    }

    /**
     * Columns are matched by header name (English or Indonesian), so files from other apps
     * import as long as they have a title column.
     */
    suspend fun importCsv(uri: Uri): ImportResult {
        val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }.removePrefix("\uFEFF")
        val records = parseCsv(text)
        if (records.isEmpty()) return ImportResult(0)
        val header = records.first().map { it.trim().lowercase() }
        fun col(vararg names: String) = header.indexOfFirst { it in names }
        val cTitle = col("title", "judul", "task", "tugas", "content", "name", "nama")
        require(cTitle >= 0) { "No title column" }
        val cProject = col("project", "proyek", "list")
        val cPriority = col("priority", "prioritas")
        val cDate = col("start_date", "date", "tanggal", "due date", "due_date")
        val cTime = col("start_time", "time", "jam")
        val cDeadline = col("deadline", "tenggat")
        val cLabels = col("labels", "label", "tags")
        val cNotes = col("notes", "catatan", "description", "deskripsi")
        val cDone = col("completed_at", "completed", "selesai")
        var count = 0
        for (r in records.drop(1)) {
            fun cell(i: Int) = if (i >= 0) r.getOrNull(i)?.trim().orEmpty() else ""
            val title = cell(cTitle)
            if (title.isBlank()) continue
            val projectName = cell(cProject)
            val projectId = projectName.takeIf { it.isNotBlank() }?.let { name ->
                if (repository.projectExists(name)) null else repository.createProject(name, null)
                db.projects().projectByName(name)?.id
            }
            val id = repository.createTask(
                TaskDraft(
                    title = title,
                    notes = cell(cNotes),
                    projectId = projectId,
                    priority = cell(cPriority).filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 4) ?: 4,
                    startDate = Dates.parseDate(cell(cDate).take(10)),
                    startTime = Dates.parseTime(cell(cTime)),
                    deadline = Dates.parseDate(cell(cDeadline).take(10)),
                    labelNames = cell(cLabels).split(';', ',').map { it.trim() }.filter { it.isNotEmpty() },
                ),
            )
            if (cell(cDone).isNotBlank() && cell(cDone).lowercase() !in setOf("false", "0", "no", "tidak")) {
                repository.setCompleted(id, true)
            }
            count++
        }
        return ImportResult(count)
    }

    suspend fun exportIcs(uri: Uri) {
        val data = snapshot()
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
        val ics = buildString {
            append("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//Tugasku//ID\r\n")
            for (t in data.tasks.filter { it.meta.deletedAt == null && (it.startDate != null || it.deadline != null) }) {
                append("BEGIN:VTODO\r\n")
                append("UID:").append(t.id).append("@tugasku\r\n")
                append("DTSTAMP:").append(stamp.format(Instant.ofEpochMilli(t.meta.updatedAt))).append("\r\n")
                append("SUMMARY:").append(icsEscape(t.title)).append("\r\n")
                if (t.notes.isNotBlank()) append("DESCRIPTION:").append(icsEscape(t.notes)).append("\r\n")
                t.startDate?.let { d -> append("DTSTART").append(icsDate(d, t.startTime, t.tz)).append("\r\n") }
                t.deadline?.let { d -> append("DUE;VALUE=DATE:").append(d.replace("-", "")).append("\r\n") }
                t.rrule?.let { append("RRULE:").append(it).append("\r\n") }
                append("PRIORITY:").append(listOf(1, 5, 7, 0)[t.priority - 1]).append("\r\n")
                append("STATUS:").append(if (t.completedAt != null) "COMPLETED" else "NEEDS-ACTION").append("\r\n")
                t.completedAt?.let { append("COMPLETED:").append(stamp.format(Instant.ofEpochMilli(it))).append("\r\n") }
                append("END:VTODO\r\n")
            }
            append("END:VCALENDAR\r\n")
        }
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(ics.toByteArray()) }
    }

    private fun icsDate(date: String, time: String?, tz: String): String {
        val d = date.replace("-", "")
        return if (time == null) ";VALUE=DATE:$d" else ";TZID=$tz:${d}T${time.replace(":", "").padEnd(6, '0')}"
    }

    private fun icsEscape(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n")

    // Local rolling backups, also picked up by Android Auto Backup.

    private val backupDir get() = File(context.filesDir, "backups").apply { mkdirs() }

    fun localBackups(): List<File> = backupDir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedByDescending { it.name }

    suspend fun writeLocalBackup(keep: Int = 7): File {
        val file = File(backupDir, "tugasku-${LocalDate.now()}.json")
        file.writeText(json.encodeToString(snapshot()))
        localBackups().drop(keep).forEach { it.delete() }
        TugaskuApp.graph(context).settings.setLastBackup(System.currentTimeMillis())
        return file
    }

    suspend fun restoreLocal(file: File): ImportResult = restore(json.decodeFromString<BackupData>(file.readText()))

    companion object {
        private val CSV_HEADER = listOf(
            "id", "title", "project", "section", "priority", "start_date", "start_time", "deadline",
            "completed_at", "labels", "rrule", "notes", "parent_id",
        )

        private val AVATAR_PATH = Regex("avatars/[A-Za-z0-9_-]+\\.jpg")

        fun csvEscape(value: String): String =
            if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + value.replace("\"", "\"\"") + "\"" else value

        fun parseCsv(text: String): List<List<String>> {
            val rows = mutableListOf<List<String>>()
            var row = mutableListOf<String>()
            val field = StringBuilder()
            var quoted = false
            var i = 0
            while (i < text.length) {
                val c = text[i]
                when {
                    quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { field.append('"'); i++ }
                    c == '"' -> quoted = !quoted
                    !quoted && c == ',' -> { row.add(field.toString()); field.clear() }
                    !quoted && (c == '\n' || c == '\r') -> {
                        if (c == '\r' && text.getOrNull(i + 1) == '\n') i++
                        row.add(field.toString()); field.clear()
                        if (row.any { it.isNotEmpty() }) rows.add(row)
                        row = mutableListOf()
                    }
                    else -> field.append(c)
                }
                i++
            }
            if (field.isNotEmpty() || row.isNotEmpty()) {
                row.add(field.toString())
                if (row.any { it.isNotEmpty() }) rows.add(row)
            }
            return rows
        }
    }
}

class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = TugaskuApp.graph(applicationContext)
        if (!graph.settings.current().autoBackup) return Result.success()
        return runCatching { graph.backup.writeLocalBackup() }.fold({ Result.success() }, { Result.retry() })
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiresStorageNotLow(true).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("daily-backup", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
