package id.tugasku.ui.components

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import java.time.DayOfWeek
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.tugasku.R
import id.tugasku.core.Dates
import id.tugasku.ui.theme.Tokens
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale

data class TimelineItem(
    val id: String,
    val label: String,
    val caption: String?,
    val start: LocalDate,
    val end: LocalDate,
    /** Share of the bar drawn solid, 0..1. */
    val progress: Float,
    val done: Boolean = false,
    /** Workflow status colours task bars; null for project rows. */
    val status: String? = null,
    /** Task bars are one solid colour; project bars show progress over a track. */
    val solid: Boolean = false,
)

private val ROW_HEIGHT = 32.dp
private val HEADER_HEIGHT = 36.dp
private val HANDLE_WIDTH = 12.dp
private val BAR_HEIGHT = 20.dp
private val LABEL_WIDTH = 100.dp
private const val MAX_SPAN_DAYS = 400L

/** Each zoom shows exactly this many days across the visible chart, whatever the phone's width. */
enum class TimelineZoom(val visibleDays: Int, val label: Int) {
    WEEK(7, R.string.zoom_week),
    MONTH(31, R.string.zoom_month),
    QUARTER(92, R.string.zoom_quarter),
}

/**
 * Gantt-style rows: names stay pinned on the left while the date axis scrolls sideways.
 * With [onReschedule], long-press a bar to move it and drag its right handle to change its length.
 */
@Composable
fun TimelineChart(
    items: List<TimelineItem>,
    onClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onReschedule: ((id: String, start: LocalDate, end: LocalDate) -> Unit)? = null,
    today: LocalDate = LocalDate.now(),
) {
    if (items.isEmpty()) return
    var zoom by rememberSaveable { mutableStateOf(TimelineZoom.WEEK) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
    val dayWidth = (maxWidth - LABEL_WIDTH) / zoom.visibleDays
    val first = minOf(items.minOf { it.start }, today).minusDays(7).coerceAtLeast(today.minusDays(MAX_SPAN_DAYS))
    val last = maxOf(items.maxOf { it.end }, today).plusDays(21).coerceAtMost(today.plusDays(MAX_SPAN_DAYS))
    val days = ChronoUnit.DAYS.between(first, last).toInt() + 1
    fun x(date: LocalDate): Dp = dayWidth * ChronoUnit.DAYS.between(first, date.coerceIn(first, last)).toInt()

    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val todayPx = with(density) { (x(today) - dayWidth * (zoom.visibleDays / 5)).roundToPx() }.coerceAtLeast(0)
    LaunchedEffect(first, last, zoom) { scroll.scrollTo(todayPx) }
    val stripe = MaterialTheme.colorScheme.surfaceContainerLow
    val monthFormat = DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault())
    val status = Tokens.status

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppButton(stringResource(R.string.today), onClick = { scope.launch { scroll.animateScrollTo(todayPx) } }, kind = ButtonKind.OUTLINED)
            TimelineZoom.entries.forEach { z ->
                FilterChip(zoom == z, { zoom = z }, label = { Text(stringResource(z.label)) })
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column(Modifier.width(LABEL_WIDTH)) {
                Spacer(Modifier.height(HEADER_HEIGHT))
                items.forEachIndexed { i, item ->
                    Column(
                        Modifier
                            .height(ROW_HEIGHT)
                            .fillMaxWidth()
                            .background(if (i % 2 == 0) stripe else Color.Transparent)
                            .clickable { onClick(item.id) }
                            .padding(start = 16.dp, end = 6.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            item.label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textDecoration = if (item.done) TextDecoration.LineThrough else null,
                        )
                    }
                }
            }
            Box(Modifier.weight(1f).horizontalScroll(scroll)) {
                Box(Modifier.width(dayWidth * days).height(HEADER_HEIGHT + ROW_HEIGHT * items.size)) {
                    items.indices.filter { it % 2 == 0 }.forEach { i ->
                        Box(Modifier.offset(y = HEADER_HEIGHT + ROW_HEIGHT * i).height(ROW_HEIGHT).fillMaxWidth().background(stripe))
                    }
                    var month = first.withDayOfMonth(1)
                    while (month <= last) {
                        val mx = x(month)
                        Box(Modifier.offset(x = mx).width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
                        Text(
                            month.format(monthFormat),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.offset(x = mx + 4.dp, y = 2.dp),
                        )
                        month = month.plusMonths(1)
                    }
                    if (zoom != TimelineZoom.QUARTER) {
                        val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        var d = first
                        while (d <= last) {
                            val tick = zoom == TimelineZoom.WEEK || d.dayOfWeek == DayOfWeek.MONDAY
                            if (tick) {
                                Box(Modifier.offset(x = x(d), y = HEADER_HEIGHT).width(1.dp).height(ROW_HEIGHT * items.size).background(grid))
                            }
                            // Today's date already sits in the marker pill, so its tick label would only collide with it.
                            if (tick && d != today) {
                                Text(
                                    if (zoom == TimelineZoom.WEEK) d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()) + " " + d.dayOfMonth else "${d.dayOfMonth}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = if (d == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = if (zoom == TimelineZoom.WEEK) TextAlign.Center else TextAlign.Start,
                                    maxLines = 1,
                                    modifier = Modifier.offset(x = x(d) + if (zoom == TimelineZoom.WEEK) 0.dp else 2.dp, y = 18.dp)
                                        .width(if (zoom == TimelineZoom.WEEK) dayWidth else 24.dp),
                                )
                            }
                            d = d.plusDays(1)
                        }
                    }
                    Box(
                        Modifier.offset(x = x(today) + dayWidth / 2 - 1.dp, y = HEADER_HEIGHT - 4.dp)
                            .width(2.dp).height(ROW_HEIGHT * items.size + 4.dp).background(MaterialTheme.colorScheme.onSurface),
                    )
                    Text(
                        "${today.dayOfMonth}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .offset(x = x(today) + dayWidth / 2 - 14.dp, y = 18.dp)
                            .width(28.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.inverseSurface)
                            .padding(vertical = 2.dp),
                    )
                    items.forEachIndexed { i, item ->
                        val overdue = !item.done && item.progress < 1f && item.end < today
                        val base = when {
                            item.done -> status.success
                            overdue -> status.danger
                            item.status != null -> statusColor(item.status)
                            else -> MaterialTheme.colorScheme.primary
                        }
                        TimelineBar(
                            item, i, dayWidth, ::x,
                            color = readable(base),
                            onClick = { onClick(item.id) },
                            onReschedule = onReschedule,
                        )
                    }
                }
            }
        }
    }
    }
}

/**
 * Task bars are solid with the title inside; project bars show progress as a solid part over a
 * light track. With [onReschedule]: long-press moves the bar, the grips at either end move one date.
 */
@Composable
private fun TimelineBar(
    item: TimelineItem,
    index: Int,
    dayWidth: Dp,
    x: (LocalDate) -> Dp,
    color: Color,
    onClick: () -> Unit,
    onReschedule: ((String, LocalDate, LocalDate) -> Unit)?,
) {
    val dayPx = with(LocalDensity.current) { dayWidth.toPx() }
    val haptics = rememberHaptics()
    var shift by remember(item.id, item.start, item.end) { mutableIntStateOf(0) }
    var pull by remember(item.id, item.start) { mutableIntStateOf(0) }
    var stretch by remember(item.id, item.end) { mutableIntStateOf(0) }
    val end = maxOf(item.start, item.end.plusDays(stretch.toLong())).plusDays(shift.toLong())
    val start = minOf(item.start.plusDays((shift + pull).toLong()), end)
    val width = maxOf(x(end) - x(start) + dayWidth, 12.dp)
    val described = "${item.label}, ${Dates.shortDate(start)} - ${Dates.shortDate(end)}, ${(item.progress * 100).toInt()}%"
    val dragging = shift != 0 || stretch != 0 || pull != 0
    val latest by rememberUpdatedState(Triple(start, end, onReschedule))
    val onBar = Color.White
    val shape = RoundedCornerShape(6.dp)

    Box(
        Modifier
            .offset(x = x(start), y = HEADER_HEIGHT + ROW_HEIGHT * index + (ROW_HEIGHT - BAR_HEIGHT) / 2)
            .width(width)
            .height(BAR_HEIGHT)
            .clip(shape)
            .background(if (item.solid) color else color.copy(alpha = 0.18f))
            .then(
                if (onReschedule == null) {
                    Modifier
                } else {
                    Modifier.pointerInput(item.id, dayPx) {
                        var acc = 0f
                        detectDragGesturesAfterLongPress(
                            onDragStart = { acc = 0f; haptics.tick() },
                            onDrag = { change, delta ->
                                change.consume()
                                acc += delta.x
                                val moved = (acc / dayPx).roundToInt()
                                if (moved != shift) { shift = moved; haptics.tick() }
                            },
                            onDragEnd = {
                                val (s, e, cb) = latest
                                if (shift != 0) cb?.invoke(item.id, s, e)
                                haptics.confirm()
                            },
                            onDragCancel = { shift = 0 },
                        )
                    }
                },
            )
            .clickable(onClick = onClick)
            .semantics { contentDescription = described },
    ) {
        if (!item.solid) Box(Modifier.fillMaxHeight().fillMaxWidth(item.progress.coerceIn(0f, 1f)).background(color))
        val text = if (dragging) "${start.dayOfMonth}/${start.monthValue} - ${end.dayOfMonth}/${end.monthValue}" else item.label
        if (item.solid && width >= 64.dp || dragging) {
            Text(
                text,
                style = MaterialTheme.typography.labelSmall,
                color = if (item.solid) onBar else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = if (onReschedule != null) HANDLE_WIDTH else 8.dp),
            )
        }
        if (onReschedule != null && width >= HANDLE_WIDTH * 2) {
            Grip(Modifier.align(Alignment.CenterStart), item.id, dayPx, if (item.solid) onBar else color, onMove = { pull = it }, onEnd = {
                val (s, e, cb) = latest
                if (pull != 0) cb?.invoke(item.id, s, e)
            }, onCancel = { pull = 0 }, haptics = haptics)
            Grip(Modifier.align(Alignment.CenterEnd), item.id, dayPx, if (item.solid) onBar else color, onMove = { stretch = it }, onEnd = {
                val (s, e, cb) = latest
                if (stretch != 0) cb?.invoke(item.id, s, e)
            }, onCancel = { stretch = 0 }, haptics = haptics)
        }
    }
}

@Composable
private fun Grip(modifier: Modifier, id: String, dayPx: Float, color: Color, onMove: (Int) -> Unit, onEnd: () -> Unit, onCancel: () -> Unit, haptics: Haptics) {
    Box(
        modifier
            .width(HANDLE_WIDTH)
            .fillMaxHeight()
            .pointerInput(id, dayPx) {
                var acc = 0f
                var last = 0
                detectHorizontalDragGestures(
                    onDragStart = { acc = 0f; last = 0 },
                    onHorizontalDrag = { change, delta ->
                        change.consume()
                        acc += delta
                        val moved = (acc / dayPx).roundToInt()
                        if (moved != last) { last = moved; onMove(moved); haptics.tick() }
                    },
                    onDragEnd = onEnd,
                    onDragCancel = onCancel,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(2.dp).height(10.dp).clip(RoundedCornerShape(1.dp)).background(color.copy(alpha = 0.7f)))
    }
}

/** due: tasks whose deadline (or start date, without one) falls on the day; done: tasks completed that day. */
data class DayLoad(val due: Int = 0, val done: Int = 0)

private fun level(count: Int): Int = count.coerceIn(0, 4)
private val SOLID_ALPHA = floatArrayOf(0f, 0.3f, 0.5f, 0.72f, 0.92f)
private val HATCH_ALPHA = floatArrayOf(0f, 0.45f, 0.65f, 0.82f, 1f)

private fun DrawScope.hatch(color: Color, count: Int) {
    val lvl = level(count)
    if (lvl == 0) return
    val stroke = (1.dp + 0.5.dp * lvl).toPx()
    val step = 6.dp.toPx()
    val c = color.copy(alpha = HATCH_ALPHA[lvl])
    var x = -size.height
    while (x < size.width) {
        drawLine(c, Offset(x, size.height), Offset(x + size.height, 0f), stroke)
        x += step
    }
}

/**
 * Month grid where solid fill counts completed work and diagonal hatching counts work due;
 * both get denser as the count rises, capped at four.
 */
@Composable
fun CalendarHeatmap(
    month: YearMonth,
    loads: Map<LocalDate, DayLoad>,
    selected: LocalDate?,
    onSelect: (LocalDate) -> Unit,
    onMonth: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
) {
    val locale = Locale.getDefault()
    val firstDay = WeekFields.of(locale).firstDayOfWeek
    val weekdays = (0 until 7).map { firstDay.plus(it.toLong()) }
    val lead = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
    val cells = (List<LocalDate?>(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }).chunked(7)
    val solid = MaterialTheme.colorScheme.primary
    val hatchColor = Tokens.status.warning
    val dueLabel = stringResource(R.string.calendar_due)
    val doneLabel = stringResource(R.string.calendar_done)

    Column(modifier.padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onMonth(month.minusMonths(1)) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_month))
            }
            Text(
                month.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale)),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).clickable { onMonth(YearMonth.from(today)) },
                textAlign = TextAlign.Center,
            )
            IconButton(onClick = { onMonth(month.plusMonths(1)) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_month))
            }
        }
        Row {
            weekdays.forEach { d ->
                Text(
                    d.getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
        cells.forEach { week ->
            Row {
                for (i in 0 until 7) {
                    val date = week.getOrNull(i)
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp)) {
                        if (date != null) {
                            val load = loads[date] ?: DayLoad()
                            val isSelected = date == selected
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .drawBehind {
                                        if (load.done > 0) drawRect(solid.copy(alpha = SOLID_ALPHA[level(load.done)]))
                                        hatch(hatchColor, load.due)
                                    }
                                    .then(
                                        when {
                                            isSelected -> Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(8.dp))
                                            date == today -> Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                                            else -> Modifier
                                        },
                                    )
                                    .clickable { onSelect(date) }
                                    .semantics {
                                        contentDescription = "${Dates.shortDate(date)}: ${load.due} $dueLabel, ${load.done} $doneLabel"
                                    },
                            ) {
                                val onDark = level(load.done) >= 3
                                Text(
                                    "${date.dayOfMonth}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (onDark) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .padding(3.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (load.due > 0 && !onDark) MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f) else Color.Transparent)
                                        .padding(horizontal = 3.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        HeatmapLegend(solid, hatchColor, Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun HeatmapLegend(solid: Color, hatchColor: Color, modifier: Modifier = Modifier) {
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    @Composable
    fun Swatch(draw: DrawScope.() -> Unit) {
        Box(Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(base).drawBehind(draw))
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Swatch { hatch(hatchColor, 2) }
            Text(stringResource(R.string.calendar_legend_due), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.width(10.dp))
            Swatch { drawRect(solid.copy(alpha = SOLID_ALPHA[3])) }
            Text(stringResource(R.string.calendar_legend_done), style = MaterialTheme.typography.labelSmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.calendar_less), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            (1..4).forEach { n -> Swatch { drawRect(solid.copy(alpha = SOLID_ALPHA[n])) } }
            Text(stringResource(R.string.calendar_more), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
