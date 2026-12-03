@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package id.tugasku.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.ChecklistRtl
import androidx.compose.material.icons.outlined.SubdirectoryArrowRight
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.tugasku.R
import id.tugasku.core.Dates
import id.tugasku.data.db.TaskEntity
import id.tugasku.data.db.TaskRow
import id.tugasku.ui.theme.PriorityColors
import id.tugasku.ui.theme.Tokens
import java.time.LocalDate

fun statusLabel(status: String): Int = when (status) {
    TaskEntity.STATUS_PROGRESS -> R.string.status_progress
    TaskEntity.STATUS_REVIEW -> R.string.status_review
    TaskEntity.STATUS_DONE -> R.string.status_done
    else -> R.string.status_todo
}

/** Ongoing is the palette green, completed the forest primary; review keeps the attention colour. */
@Composable
fun statusColor(status: String): Color = when (status) {
    TaskEntity.STATUS_PROGRESS -> Tokens.status.success
    TaskEntity.STATUS_REVIEW -> Tokens.status.warning
    TaskEntity.STATUS_DONE -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun StatusChip(status: String, modifier: Modifier = Modifier) {
    val color = statusColor(status)
    Text(
        stringResource(statusLabel(status)),
        style = MaterialTheme.typography.labelSmall,
        color = readable(color),
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Darkens a meaning colour just enough for small text or white-on-colour labels to stay legible. */
fun readable(color: Color): Color = lerp(color, Color.Black, 0.18f)

fun priorityLabel(priority: Int): Int? = when (priority) {
    1 -> R.string.prio_high
    2 -> R.string.prio_medium
    3 -> R.string.prio_normal
    else -> null
}

@Composable
fun formatDuration(ms: Long): String {
    val minutes = (ms / 60_000).toInt()
    return when {
        minutes < 60 -> stringResource(R.string.duration_m, minutes)
        minutes % 60 == 0 -> stringResource(R.string.duration_h, minutes / 60)
        else -> stringResource(R.string.duration_hm, minutes / 60, minutes % 60)
    }
}

fun formatClock(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60)
}

/** First lines of the notes without Markdown markers, for card previews. */
fun notesPreview(notes: String): String =
    notes.lineSequence().map { it.replace(Regex("^\\s*([-*#>]+|- \\[[ xX]\\])\\s*"), "").replace(Regex("[*_`]"), "").trim() }
        .filter { it.isNotEmpty() }.take(2).joinToString(" ")

private val TaskCardShape = RoundedCornerShape(16.dp)

/**
 * Board card: a priority band across the top (none for P4, which carries no priority), title and
 * notes preview, project and label tags with the status pill, then counts with the due date.
 * The caller adds whatever gesture the board needs (tap, drag).
 */
@Composable
fun TaskCard(
    row: TaskRow,
    today: LocalDate,
    showProject: Boolean,
    showStatus: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val task = row.task
    val done = task.completedAt != null
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val due = Dates.parseDate(task.deadline) ?: Dates.parseDate(task.startDate)
    val dueColor = when {
        done || due == null -> muted
        due < today -> Tokens.status.danger
        due <= today.plusDays(1) -> Tokens.status.warning
        else -> muted
    }
    val band = priorityLabel(task.priority)
    val prioColor = PriorityColors.of(task.priority)
    Column(
        modifier
            .fillMaxWidth()
            .clip(TaskCardShape)
            .background(Tokens.card)
            .border(1.dp, Tokens.cardBorder, TaskCardShape),
    ) {
        if (band != null) {
            Text(
                stringResource(band),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().background(readable(prioColor)).padding(vertical = 3.dp),
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(
                    if (band != null) Brush.verticalGradient(listOf(prioColor.copy(alpha = 0.10f), Color.Transparent))
                    else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)),
                )
                .padding(start = 4.dp, end = 12.dp, top = 2.dp, bottom = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                CompleteCheckbox(done, task.priority, onToggle)
                Column(Modifier.weight(1f).padding(top = 10.dp)) {
                    Text(
                        task.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        textDecoration = if (done) TextDecoration.LineThrough else null,
                    )
                    val preview = notesPreview(task.notes)
                    if (preview.isNotEmpty()) {
                        Text(preview, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
            val labels = row.labelNames?.takeIf { it.isNotBlank() }?.split(", ").orEmpty()
            val projectTag = row.projectName.takeIf { showProject }
            if (projectTag != null || labels.isNotEmpty() || showStatus) FlowRow(
                Modifier.padding(start = 12.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                projectTag?.let { TagPill(it) }
                labels.forEach { TagPill("@$it", MaterialTheme.colorScheme.onSurfaceVariant) }
                if (showStatus) StatusChip(task.effectiveStatus)
            }
            val hasCounts = row.subtaskTotal > 0 || row.checklistTotal > 0 || row.attachmentCount > 0 || row.trackedMs >= 60_000
            if (!hasCounts && due == null) return@Column
            HorizontalDivider(Modifier.padding(start = 12.dp, top = 10.dp, bottom = 8.dp), color = Tokens.cardBorder)
            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (row.subtaskTotal > 0) CardCount(Icons.Outlined.SubdirectoryArrowRight, "${row.subtaskDone}/${row.subtaskTotal}", muted)
                    if (row.checklistTotal > 0) CardCount(Icons.Outlined.ChecklistRtl, "${row.checklistDone}/${row.checklistTotal}", muted)
                    if (row.attachmentCount > 0) CardCount(Icons.Outlined.AttachFile, "${row.attachmentCount}", muted)
                    if (row.trackedMs >= 60_000) CardCount(Icons.Outlined.Timer, formatDuration(row.trackedMs), muted)
                }
                due?.let { Text(dateLabel(it, today), style = MaterialTheme.typography.labelSmall, color = dueColor, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun CardCount(icon: ImageVector, text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(Tokens.iconMeta))
        Text(text, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1, modifier = Modifier.padding(start = 2.dp))
    }
}
