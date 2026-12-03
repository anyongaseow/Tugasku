@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package id.tugasku.ui.screens

import android.content.ClipData
import android.content.ClipDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.mimeTypes
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.tugasku.R
import id.tugasku.data.db.TaskEntity
import id.tugasku.data.db.TaskRow
import id.tugasku.ui.components.TaskCard
import id.tugasku.ui.components.rememberHaptics
import id.tugasku.ui.components.statusColor
import id.tugasku.ui.components.statusLabel
import java.time.LocalDate

/**
 * One column per workflow status. Long-press a card and drop it on another column to change its
 * status; dropping on Done completes it. [cardLimit] caps each column when the board sits inside
 * a page that already scrolls, otherwise columns scroll on their own. Done keeps only recent work.
 */
@Composable
fun StatusBoard(
    rows: List<TaskRow>,
    actions: TaskActions,
    onOpen: (String) -> Unit,
    showProject: Boolean,
    modifier: Modifier = Modifier,
    cardLimit: Int? = null,
    today: LocalDate = LocalDate.now(),
) {
    val byStatus = rows.groupBy { it.task.effectiveStatus }
    val haptics = rememberHaptics()
    Row(
        modifier
            .then(if (cardLimit != null) Modifier.height(IntrinsicSize.Max) else Modifier)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TaskEntity.STATUSES.forEach { status ->
            val cards = byStatus[status].orEmpty().let { list ->
                if (status == TaskEntity.STATUS_DONE) {
                    list.filter { r -> r.completedOn()?.let { it >= today.minusDays(DONE_WINDOW_DAYS - 1) } == true }
                        .sortedByDescending { it.task.completedAt }
                }
                else list.sortedWith(compareBy<TaskRow> { it.task.priority }.thenBy(nullsLast()) { it.dueDate() })
            }
            var hovering by remember { mutableStateOf(false) }
            val target = remember(status) {
                object : DragAndDropTarget {
                    override fun onEntered(event: DragAndDropEvent) { hovering = true; haptics.tick() }
                    override fun onExited(event: DragAndDropEvent) { hovering = false }
                    override fun onEnded(event: DragAndDropEvent) { hovering = false }
                    override fun onDrop(event: DragAndDropEvent): Boolean {
                        hovering = false
                        val id = event.toAndroidDragEvent().clipData?.getItemAt(0)?.text?.toString() ?: return false
                        actions.graph.launch { actions.graph.repository.setStatus(id, status) }
                        haptics.confirm()
                        return true
                    }
                }
            }
            Column(
                Modifier
                    .width(268.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (hovering) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                    .dragAndDropTarget(
                        shouldStartDragAndDrop = { it.mimeTypes().contains(ClipDescription.MIMETYPE_TEXT_PLAIN) },
                        target = target,
                    ),
            ) {
                Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(4.dp).height(32.dp).clip(RoundedCornerShape(2.dp)).background(statusColor(status)))
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(stringResource(statusLabel(status)), style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (status == TaskEntity.STATUS_DONE) stringResource(R.string.lane_done_count, cards.size)
                            else pluralStringResource(R.plurals.task_count, cards.size, cards.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp)
                        .then(if (cardLimit == null) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val shown = cardLimit?.let { cards.take(it) } ?: cards
                    shown.forEach { row ->
                        TaskCard(
                            row,
                            today,
                            showProject = showProject,
                            showStatus = false,
                            onToggle = { actions.toggle(row.task) },
                            modifier = Modifier.dragAndDropSource {
                                detectTapGestures(
                                    onTap = { onOpen(row.task.id) },
                                    onLongPress = {
                                        haptics.tick()
                                        startTransfer(DragAndDropTransferData(ClipData.newPlainText("task", row.task.id)))
                                    },
                                )
                            },
                        )
                    }
                    if (shown.size < cards.size) {
                        Text(
                            stringResource(R.string.n_more, cards.size - shown.size),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(4.dp),
                        )
                    }
                }
            }
        }
    }
}

private const val DONE_WINDOW_DAYS = 14L
