package id.tugasku.ui.components

import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import id.tugasku.ui.theme.Tokens
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.tugasku.R
import id.tugasku.data.db.ActivityEntry
import id.tugasku.data.db.RunningTimer
import id.tugasku.data.db.TaskEntity
import id.tugasku.ui.theme.PriorityColors
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** [question] says what the chart answers, so the reader knows why it is there. */
@Composable
fun ChartCard(title: String, question: String?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    AppCard(modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        question?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp)) }
        Box(Modifier.padding(top = 16.dp)) { content() }
    }
}

@Composable
fun StatusDonut(counts: Map<String, Int>, modifier: Modifier = Modifier) {
    val total = counts.values.sum()
    val colors = TaskEntity.STATUSES.associateWith { statusColor(it) }
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val done = counts[TaskEntity.STATUS_DONE] ?: 0
    val labels = TaskEntity.STATUSES.map { stringResource(statusLabel(it)) }
    val described = TaskEntity.STATUSES.indices.joinToString { "${labels[it]} ${counts[TaskEntity.STATUSES[it]] ?: 0}" }
    Row(modifier.semantics(mergeDescendants = true) { contentDescription = described }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(128.dp)) {
                val stroke = 18.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                if (total == 0) return@Canvas
                var start = -90f
                val gap = if (counts.count { it.value > 0 } > 1) 2f else 0f
                TaskEntity.STATUSES.forEach { s ->
                    val sweep = 360f * (counts[s] ?: 0) / total
                    if (sweep > 0f) drawArc(colors.getValue(s), start + gap / 2, sweep - gap, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (total == 0) "–" else "${done * 100 / total}%", style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.status_done), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Column(Modifier.padding(start = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TaskEntity.STATUSES.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(colors.getValue(s)))
                    Text(stringResource(statusLabel(s)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 8.dp).width(96.dp))
                    Text("${counts[s] ?: 0}", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** Open tasks per priority, P1 first. */
@Composable
fun PriorityBars(counts: Map<Int, Int>, modifier: Modifier = Modifier) {
    val max = counts.values.maxOrNull()?.coerceAtLeast(1) ?: 1
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        (1..4).forEach { p ->
            val n = counts[p] ?: 0
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("P$p", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(32.dp))
                val color = PriorityColors.of(p)
                Box(Modifier.weight(1f).height(22.dp).clip(RoundedCornerShape(8.dp)).background(track)) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(n.toFloat() / max)
                            .clip(RoundedCornerShape(8.dp))
                            .background(color.copy(alpha = 0.18f))
                            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .drawBehind { stripes(color.copy(alpha = 0.45f)) },
                    )
                }
                Text("$n", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End, modifier = Modifier.width(36.dp))
            }
        }
    }
}

/** Diagonal hatching, as in the reference bar charts; it keeps light fills readable without more colour. */
private fun DrawScope.stripes(color: Color) {
    val step = 7.dp.toPx()
    var x = -size.height
    while (x < size.width) {
        drawLine(color, Offset(x, size.height), Offset(x + size.height, 0f), 1.5.dp.toPx())
        x += step
    }
}

private val activityJson = Json { ignoreUnknownKeys = true }

private data class ActivityLine(val verb: Int, val subject: String, val at: Long)

private fun ActivityEntry.toLine(): ActivityLine? {
    val obj = runCatching { activityJson.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return null
    val subject = (obj["title"] ?: obj["name"])?.jsonPrimitive?.content ?: return null
    val verb = when (entity to op) {
        "task" to "insert" -> R.string.activity_created
        "task" to "complete" -> R.string.activity_completed
        "task" to "uncomplete" -> R.string.activity_reopened
        "task" to "delete" -> R.string.activity_deleted
        "task" to "restore" -> R.string.activity_restored
        "task" to "upsert" -> R.string.activity_updated
        "attachment" to "insert" -> R.string.activity_attached
        "attachment" to "delete" -> R.string.activity_detached
        "project" to "insert" -> R.string.activity_project_created
        "project" to "upsert" -> R.string.activity_project_updated
        else -> return null
    }
    return ActivityLine(verb, subject, createdAt)
}

/** Built from the local change log; repeated edits to the same item collapse into one line. */
@Composable
fun ActivityFeed(entries: List<ActivityEntry>, modifier: Modifier = Modifier) {
    val lines = entries.mapNotNull { it.toLine() }
        .fold(mutableListOf<ActivityLine>()) { acc, l -> if (acc.lastOrNull()?.let { it.verb == l.verb && it.subject == l.subject } != true) acc += l; acc }
        .take(8)
    if (lines.isEmpty()) {
        Text(stringResource(R.string.activity_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        lines.forEach { l ->
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.padding(top = 6.dp).size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                Column(Modifier.padding(start = 10.dp)) {
                    Text(stringResource(l.verb, l.subject), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        DateUtils.getRelativeTimeSpanString(l.at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun rememberElapsed(startedAt: Long): Long {
    val now by produceState(System.currentTimeMillis(), startedAt) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000)
        }
    }
    return (now - startedAt).coerceAtLeast(0)
}

@Composable
fun RunningTimerCard(timer: RunningTimer, onOpen: () -> Unit, onStop: () -> Unit, modifier: Modifier = Modifier) {
    val elapsed = rememberElapsed(timer.entry.startedAt)
    Surface(onClick = onOpen, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Timer, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(stringResource(R.string.timer_running), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(timer.taskTitle, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(formatClock(elapsed), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            AppButton(stringResource(R.string.timer_stop), onClick = onStop, kind = ButtonKind.TEXT, icon = Icons.Outlined.Stop)
        }
    }
}

enum class ReportPeriod(val label: Int) { WEEK(R.string.period_week), MONTH(R.string.period_month) }

/** Dark pill that opens the period menu, as in the reference report card. */
@Composable
fun PeriodPicker(period: ReportPeriod, onPick: (ReportPeriod) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.inverseSurface)
                .heightIn(min = 44.dp)
                .clickable(role = Role.DropdownList) { open = true }
                .padding(start = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(period.label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.inverseOnSurface)
            Icon(Icons.Filled.ArrowDropDown, null, tint = MaterialTheme.colorScheme.inverseOnSurface)
        }
        DropdownMenu(open, { open = false }) {
            ReportPeriod.entries.forEach { p ->
                DropdownMenuItem(text = { Text(stringResource(p.label)) }, onClick = { open = false; onPick(p) })
            }
        }
    }
}

/** Completed stacked under created per bucket; legend on the left like the reference. */
@Composable
fun ProductivityChart(labels: List<String>, completed: List<Int>, created: List<Int>, modifier: Modifier = Modifier) {
    val done = MaterialTheme.colorScheme.primary
    val made = MaterialTheme.colorScheme.outline
    val max = completed.indices.maxOfOrNull { completed[it] + created[it] }?.coerceAtLeast(1) ?: 1
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.width(92.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            LegendLine(stringResource(R.string.chart_completed_total, completed.sum()), done)
            LegendLine(stringResource(R.string.chart_created_total, created.sum()), made)
        }
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth().height(140.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                labels.indices.forEach { i ->
                    val total = completed[i] + created[i]
                    Column(
                        Modifier
                            .width(10.dp)
                            .fillMaxHeight(if (total == 0) 0.04f else total.toFloat() / max)
                            .semantics { contentDescription = "${labels[i]}: ${completed[i]} / ${created[i]}" },
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (created[i] > 0) Box(Modifier.fillMaxWidth().weight(created[i].toFloat()).clip(RoundedCornerShape(5.dp)).background(made))
                        if (completed[i] > 0) Box(Modifier.fillMaxWidth().weight(completed[i].toFloat()).clip(RoundedCornerShape(5.dp)).background(done))
                        if (total == 0) Box(Modifier.fillMaxSize().clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                labels.forEach { l ->
                    Text(l, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun LegendLine(text: String, color: Color) {
    Column {
        Text(text, style = MaterialTheme.typography.labelMedium)
        Box(Modifier.padding(top = 4.dp).width(28.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(color))
    }
}
