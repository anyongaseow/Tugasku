@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package id.tugasku.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.ui.graphics.StrokeCap
import id.tugasku.ui.components.CalendarMode
import id.tugasku.ui.components.CalendarModeBar
import id.tugasku.ui.components.PeriodNav
import id.tugasku.ui.components.TimeGridCalendar
import id.tugasku.ui.components.formatDuration
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.tugasku.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import id.tugasku.data.db.TaskEntity
import id.tugasku.ui.components.AppCard
import id.tugasku.ui.components.IconTile
import id.tugasku.ui.components.TagPill
import id.tugasku.ui.components.statusColor
import id.tugasku.ui.components.statusLabel
import id.tugasku.core.Dates
import id.tugasku.data.db.ProjectEntity
import id.tugasku.data.db.TaskRow
import id.tugasku.ui.components.AppTextField
import id.tugasku.ui.components.AttachButton
import id.tugasku.ui.components.AttachmentList
import id.tugasku.ui.components.CalendarHeatmap
import id.tugasku.ui.components.DayLoad
import id.tugasku.ui.components.EmptyState
import id.tugasku.ui.components.FieldStatus
import id.tugasku.ui.components.LoadingState
import id.tugasku.ui.components.SectionHeader
import id.tugasku.ui.components.TaskRowItem
import id.tugasku.ui.components.TextDialog
import id.tugasku.ui.components.TimelineChart
import id.tugasku.ui.components.dateLabel
import id.tugasku.ui.components.rememberAttachmentLauncher
import id.tugasku.ui.theme.Tokens
import java.time.LocalDate
import java.time.YearMonth

/** Month heatmap, or an hour grid for a week or a single day. */
@Composable
fun TaskCalendar(rows: List<TaskRow>, actions: TaskActions, onOpen: (String) -> Unit, modifier: Modifier, initialMode: CalendarMode = CalendarMode.MONTH) {
    val today = remember { LocalDate.now() }
    var mode by rememberSaveable { mutableStateOf(initialMode) }
    var anchor by rememberSaveable { mutableStateOf(today) }
    val locale = Locale.getDefault()
    val weekStart = anchor.with(TemporalAdjusters.previousOrSame(WeekFields.of(locale).firstDayOfWeek))
    Column(modifier.fillMaxSize()) {
        CalendarModeBar(mode, { mode = it }, Modifier.padding(top = 8.dp))
        when (mode) {
            CalendarMode.MONTH -> MonthView(rows, actions, onOpen, Modifier.weight(1f))
            CalendarMode.WEEK -> {
                val days = (0L until 7L).map { weekStart.plusDays(it) }
                val fmt = DateTimeFormatter.ofPattern("d MMM", locale)
                PeriodNav(
                    "${days.first().format(fmt)} - ${days.last().format(fmt)}",
                    onPrev = { anchor = anchor.minusWeeks(1) },
                    onNext = { anchor = anchor.plusWeeks(1) },
                    onToday = { anchor = today },
                )
                TimeGridCalendar(days, rows, onOpen, Modifier.weight(1f), today)
            }
            CalendarMode.DAY -> {
                PeriodNav(
                    Dates.shortDate(anchor),
                    onPrev = { anchor = anchor.minusDays(1) },
                    onNext = { anchor = anchor.plusDays(1) },
                    onToday = { anchor = today },
                )
                TimeGridCalendar(listOf(anchor), rows, onOpen, Modifier.weight(1f), today)
            }
        }
    }
}

@Composable
private fun MonthView(rows: List<TaskRow>, actions: TaskActions, onOpen: (String) -> Unit, modifier: Modifier) {
    val today = remember { LocalDate.now() }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today)) }
    var selected by rememberSaveable { mutableStateOf<LocalDate?>(today) }
    val loads = remember(rows) {
        val map = mutableMapOf<LocalDate, DayLoad>()
        for (r in rows) {
            r.dueDate()?.let { d -> map[d] = (map[d] ?: DayLoad()).let { it.copy(due = it.due + 1) } }
            r.completedOn()?.let { d -> map[d] = (map[d] ?: DayLoad()).let { it.copy(done = it.done + 1) } }
        }
        map
    }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 48.dp)) {
        CalendarHeatmap(month, loads, selected, onSelect = { selected = it }, onMonth = { month = it })
        val day = selected ?: return@Column
        val due = rows.filter { it.dueDate() == day }
        val finished = rows.filter { it.completedOn() == day }
        Text(
            Dates.longDate(day),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
        )
        if (due.isEmpty() && finished.isEmpty()) {
            Text(
                stringResource(R.string.calendar_day_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
        if (due.isNotEmpty()) {
            SectionHeader(stringResource(R.string.calendar_legend_due))
            due.forEach { row -> TaskRowItem(row, { actions.toggle(row.task) }, { onOpen(row.task.id) }, showProject = false, showDate = false, completing = row.task.id in actions.completing) }
        }
        if (finished.isNotEmpty()) {
            SectionHeader(stringResource(R.string.calendar_legend_done))
            finished.forEach { row -> TaskRowItem(row, { actions.toggle(row.task) }, { onOpen(row.task.id) }, showProject = false, showDate = false, completing = row.task.id in actions.completing) }
        }
    }
}
