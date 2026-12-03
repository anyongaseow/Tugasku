package id.tugasku.ui.components

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.zIndex
import id.tugasku.data.db.TaskEntity
import id.tugasku.ui.theme.Tokens
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.tugasku.R
import id.tugasku.core.Dates
import id.tugasku.data.db.TaskRow
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

enum class CalendarMode(val label: Int) { MONTH(R.string.cal_month), WEEK(R.string.cal_week), DAY(R.string.cal_day) }

@Composable
fun CalendarModeBar(mode: CalendarMode, onMode: (CalendarMode) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CalendarMode.entries.forEach { m -> FilterChip(mode == m, { onMode(m) }, label = { Text(stringResource(m.label)) }) }
    }
}

@Composable
fun PeriodNav(label: String, onPrev: () -> Unit, onNext: () -> Unit, onToday: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrev) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_period)) }
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
        IconButton(onClick = onNext) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_period)) }
        AppButton(stringResource(R.string.today), onClick = onToday, kind = ButtonKind.TEXT)
    }
}

private val HOUR_HEIGHT = 56.dp
private val GUTTER = 48.dp
private val CASCADE = 10.dp
private const val DEFAULT_MINUTES = 30
private const val ALL_DAY_SHOWN = 3

private data class Placed(val row: TaskRow, val startMin: Int, val endMin: Int, val lane: Int, val lanes: Int)

/** Side-by-side lanes for overlapping tasks; each cluster of overlaps shares one lane count. */
private fun layoutDay(rows: List<TaskRow>): List<Placed> {
    val events = rows.mapNotNull { r ->
        val t = Dates.parseTime(r.task.startTime) ?: return@mapNotNull null
        val start = t.hour * 60 + t.minute
        Triple(r, start, (start + (r.task.durationMinutes ?: DEFAULT_MINUTES).coerceAtLeast(15)).coerceAtMost(24 * 60))
    }.sortedBy { it.second }
    val out = mutableListOf<Placed>()
    var cluster = mutableListOf<Triple<TaskRow, Int, Int>>()
    var clusterEnd = -1
    fun flush() {
        val laneEnds = mutableListOf<Int>()
        val lanes = cluster.map { e ->
            val free = laneEnds.indexOfFirst { it <= e.second }
            if (free >= 0) { laneEnds[free] = e.third; free } else { laneEnds += e.third; laneEnds.lastIndex }
        }
        cluster.forEachIndexed { i, e -> out += Placed(e.first, e.second, e.third, lanes[i], laneEnds.size) }
        cluster = mutableListOf()
    }
    for (e in events) {
        if (e.second >= clusterEnd && cluster.isNotEmpty()) flush()
        cluster += e
        clusterEnd = maxOf(clusterEnd, e.third)
    }
    if (cluster.isNotEmpty()) flush()
    return out
}

/**
 * Hour grid for one or more days. Tasks with a start time become blocks sized by their duration
 * (30 minutes when unset); dated tasks without a time sit in the strip above the grid.
 */
@Composable
fun TimeGridCalendar(
    days: List<LocalDate>,
    rows: List<TaskRow>,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
) {
    val locale = Locale.getDefault()
    val byDay = days.associateWith { d -> rows.filter { (it.task.startDate ?: it.task.deadline) == d.toString() } }
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    LaunchedEffect(Unit) {
        val hour = if (today in days) (LocalTime.now().hour - 1).coerceAtLeast(0) else 7
        scroll.scrollTo(with(density) { (HOUR_HEIGHT * hour).roundToPx() })
    }
    val now by produceState(LocalTime.now()) {
        while (true) {
            delay(60_000)
            value = LocalTime.now()
        }
    }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Spacer(Modifier.width(GUTTER))
            days.forEach { d ->
                val isToday = d == today
                val fg = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                Column(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isToday) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("${d.dayOfMonth}", style = MaterialTheme.typography.titleSmall, color = fg)
                    Text(d.dayOfWeek.getDisplayName(TextStyle.SHORT, locale), style = MaterialTheme.typography.labelSmall, color = if (isToday) fg else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.all_day),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(GUTTER).padding(start = 4.dp, top = 4.dp),
            )
            days.forEach { d ->
                val untimed = byDay.getValue(d).filter { it.task.startTime == null }
                Column(Modifier.weight(1f).padding(horizontal = 1.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    untimed.take(ALL_DAY_SHOWN).forEach { r -> AllDayChip(r) { onOpen(r.task.id) } }
                    if (untimed.size > ALL_DAY_SHOWN) {
                        Text("+${untimed.size - ALL_DAY_SHOWN}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
        }
        HorizontalDivider(Modifier.padding(top = 4.dp))
        Box(Modifier.weight(1f).verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth().height(HOUR_HEIGHT * 24)) {
                for (h in 0 until 24) {
                    Text(
                        "%02d:00".format(h),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.offset(y = HOUR_HEIGHT * h - 6.dp).width(GUTTER).padding(start = 6.dp),
                    )
                    HorizontalDivider(Modifier.offset(x = GUTTER, y = HOUR_HEIGHT * h), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }
                if (today in days) {
                    val y = HOUR_HEIGHT * (now.hour * 60 + now.minute) / 60
                    Text(
                        "%02d:%02d".format(now.hour, now.minute),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .offset(x = 2.dp, y = y - 10.dp)
                            .width(GUTTER - 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(vertical = 2.dp)
                            .zIndex(1f),
                    )
                }
                Row(Modifier.fillMaxSize().padding(start = GUTTER)) {
                    days.forEach { d ->
                        BoxWithConstraints(Modifier.weight(1f).fillMaxSize().padding(horizontal = 1.dp)) {
                            val colWidth = maxWidth
                            val compact = days.size > 1
                            layoutDay(byDay.getValue(d)).forEach { p ->
                                // Week columns are too narrow to split, so overlaps cascade instead.
                                val x = if (compact) CASCADE * p.lane else colWidth / p.lanes * p.lane
                                val w = if (compact) colWidth - CASCADE * p.lane else colWidth / p.lanes
                                EventBlock(
                                    p.row,
                                    Modifier
                                        .offset(x = x, y = HOUR_HEIGHT * p.startMin / 60)
                                        .width(w - 2.dp)
                                        .height((HOUR_HEIGHT * (p.endMin - p.startMin) / 60).coerceAtLeast(22.dp) - 2.dp),
                                    compact = compact,
                                ) { onOpen(p.row.task.id) }
                            }
                            if (d == today) {
                                val y = HOUR_HEIGHT * (now.hour * 60 + now.minute) / 60
                                Box(Modifier.offset(y = y - 1.dp).fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.primary))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AllDayChip(row: TaskRow, onClick: () -> Unit) {
    val done = row.task.completedAt != null
    Text(
        row.task.title,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textDecoration = if (done) TextDecoration.LineThrough else null,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

@Composable
private fun EventBlock(row: TaskRow, modifier: Modifier, compact: Boolean, onClick: () -> Unit) {
    val task = row.task
    val done = task.completedAt != null
    val accent = if (done) MaterialTheme.colorScheme.outline else statusColor(task.effectiveStatus)
    val time = Dates.parseTime(task.startTime)
    val end = time?.plusMinutes((task.durationMinutes ?: DEFAULT_MINUTES).toLong())
    val fmt = DateTimeFormatter.ofPattern("HH:mm")
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier
            .clip(shape)
            .background(Tokens.card)
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.55f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 3.dp else 6.dp, vertical = 4.dp),
    ) {
        Text(
            task.title,
            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
            maxLines = if (compact) 3 else 2,
            overflow = TextOverflow.Ellipsis,
            textDecoration = if (done) TextDecoration.LineThrough else null,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (!compact && time != null && end != null) {
            Text(
                "${time.format(fmt)} - ${end.format(fmt)}" + (row.projectName?.let { " · #$it" } ?: ""),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            if (!done && task.effectiveStatus != TaskEntity.STATUS_TODO) StatusChip(task.effectiveStatus, Modifier.padding(top = 4.dp))
        }
    }
}
