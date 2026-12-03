@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package id.tugasku.ui.components

import java.time.format.DateTimeFormatter
import java.time.ZoneId
import java.time.Instant
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.border
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.ChecklistRtl
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SubdirectoryArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.tugasku.R
import id.tugasku.core.Dates
import id.tugasku.data.db.TaskEntity
import id.tugasku.data.db.TaskRow
import id.tugasku.ui.theme.LocalMotionEnabled
import id.tugasku.ui.theme.PriorityColors
import id.tugasku.ui.theme.Tokens
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun dateLabel(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
    today -> stringResource(R.string.today)
    today.plusDays(1) -> stringResource(R.string.tomorrow)
    today.minusDays(1) -> stringResource(R.string.yesterday)
    else -> Dates.shortDate(date)
}

/**
 * The completion control. Open: a ring in the priority's severity colour. Tapping it fills the
 * circle green, draws the tick, bounces, and throws a small burst of dots, so the user sees the
 * task land before the list removes it.
 */
@Composable
fun CompleteCheckbox(done: Boolean, priority: Int, onToggle: () -> Unit, modifier: Modifier = Modifier, title: String? = null) {
    val ring = PriorityColors.of(priority)
    val status = Tokens.status
    val motion = LocalMotionEnabled.current
    val haptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var celebrate by remember { mutableStateOf(0) }

    val fill = remember { Animatable(if (done) 1f else 0f) }
    val tick = remember { Animatable(if (done) 1f else 0f) }
    val bounce = remember { Animatable(1f) }
    val burst = remember { Animatable(1f) }
    LaunchedEffect(done) {
        if (!motion) {
            fill.snapTo(if (done) 1f else 0f); tick.snapTo(if (done) 1f else 0f); return@LaunchedEffect
        }
        if (done) {
            fill.animateTo(1f, tween(140))
            tick.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
        } else {
            tick.snapTo(0f)
            fill.animateTo(0f, tween(160))
        }
    }
    LaunchedEffect(celebrate) {
        if (celebrate == 0 || !motion) return@LaunchedEffect
        burst.snapTo(0f)
        bounce.snapTo(0.78f)
        coroutineScope {
            launch { bounce.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMediumLow)) }
            launch { burst.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
        }
    }
    val pressScale by animateFloatAsState(if (pressed && motion) 0.85f else 1f, label = "press")
    val label = if (title != null) {
        stringResource(if (done) R.string.cd_mark_undone_named else R.string.cd_mark_done_named, title)
    } else {
        stringResource(if (done) R.string.cd_mark_undone else R.string.cd_mark_done)
    }
    val successColor = status.success
    val ringColor by animateColorAsState(if (done) successColor else ring, label = "ring")

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .combinedClickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(bounded = false, radius = 20.dp),
                role = Role.Checkbox,
                onClick = {
                    if (!done) { celebrate++; haptics.confirm() } else haptics.tick()
                    onToggle()
                },
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(48.dp).graphicsLayer { scaleX = bounce.value * pressScale; scaleY = bounce.value * pressScale }) {
            val c = center
            val r = 11.dp.toPx()
            if (burst.value < 1f) {
                val t = burst.value
                drawCircle(successColor.copy(alpha = (1f - t) * 0.35f), radius = r + t * 12.dp.toPx(), center = c, style = Stroke(2.dp.toPx()))
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0 + 22.5)
                    val d = r + 4.dp.toPx() + t * 10.dp.toPx()
                    drawCircle(
                        successColor.copy(alpha = 1f - t),
                        radius = (1f - t) * 2.2.dp.toPx() + 0.5f,
                        center = Offset(c.x + (cos(a) * d).toFloat(), c.y + (sin(a) * d).toFloat()),
                    )
                }
            }
            if (!done && priority < 4) drawCircle(ring.copy(alpha = 0.10f), radius = r, center = c)
            drawCircle(ringColor, radius = r - 1.dp.toPx(), center = c, style = Stroke(2.dp.toPx()))
            if (fill.value > 0f) drawCircle(successColor, radius = r * fill.value, center = c)
            if (tick.value > 0f) {
                val path = Path().apply {
                    moveTo(c.x - r * 0.42f, c.y + r * 0.02f)
                    lineTo(c.x - r * 0.12f, c.y + r * 0.32f)
                    lineTo(c.x + r * 0.45f, c.y - r * 0.30f)
                }
                val measure = PathMeasure().apply { setPath(path, false) }
                val partial = Path()
                measure.getSegment(0f, measure.length * tick.value, partial, true)
                drawPath(partial, Color.White, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/**
 * A small card: title and PIC, then status and the date that matters (deadline, else schedule),
 * then when it was created and whether it carries files.
 */
@Composable
fun TaskRowItem(
    row: TaskRow,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    showProject: Boolean = true,
    showDate: Boolean = true,
    today: LocalDate = LocalDate.now(),
    completing: Boolean = false,
) {
    val task = row.task
    val done = task.completedAt != null || completing
    val priorityLabel = priorityName(task.priority)
    val state = listOfNotNull(stringResource(if (done) R.string.state_done else R.string.state_open), priorityLabel).joinToString(", ")
    val border by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else Tokens.cardBorder, label = "selected")
    val fade by animateFloatAsState(if (completing) 0.55f else 1f, tween(250), label = "fade")
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier
            .padding(horizontal = Tokens.edge, vertical = 4.dp)
            .fillMaxWidth()
            .clip(CardShape)
            .background(Tokens.card)
            .border(if (selected) 2.dp else 1.dp, border, CardShape)
            .combinedClickable(onClick = onOpen, onLongClick = onLongPress, onLongClickLabel = onLongPress?.let { stringResource(R.string.cd_select) })
            .semantics(mergeDescendants = false) { stateDescription = state }
            .padding(end = Tokens.gapM, top = 4.dp, bottom = 4.dp)
            .graphicsLayer { alpha = fade },
        verticalAlignment = Alignment.Top,
    ) {
        CompleteCheckbox(done, task.priority, onToggle, title = task.title)
        Column(Modifier.weight(1f).padding(top = 10.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                    color = if (done) muted else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                task.assigneeId?.let { LocalMembers.current[it] }?.let { MemberAvatar(it, size = 24.dp, modifier = Modifier.padding(start = Tokens.gapS)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val status = if (done) TaskEntity.STATUS_DONE else task.status
                TagPill(stringResource(statusLabel(status)), statusColor(status))
                // Urgent work gets a word as well as the ring colour, so it reads without seeing red or amber.
                if (!done && task.priority <= 2) TagPill("P${task.priority}", PriorityColors.of(task.priority), Modifier.padding(start = 6.dp))
                Spacer(Modifier.weight(1f))
                DueLabel(task, done, showDate, today)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOfNotNull(
                        stringResource(R.string.created_at, CREATED.format(Instant.ofEpochMilli(task.meta.createdAt).atZone(ZoneId.systemDefault()))),
                        if (showProject) row.projectName else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (row.attachmentCount > 0) {
                    Icon(Icons.Outlined.AttachFile, stringResource(R.string.has_attachment), tint = muted, modifier = Modifier.padding(start = Tokens.gapS).size(Tokens.iconMeta))
                    Text("${row.attachmentCount}", style = MaterialTheme.typography.labelSmall, color = muted)
                }
            }
        }
    }
}

private val CardShape = RoundedCornerShape(14.dp)
private val CREATED = DateTimeFormatter.ofPattern("d MMM, HH.mm")

/** Deadline when there is one, otherwise the scheduled date; red once it has passed. */
@Composable
private fun DueLabel(task: TaskEntity, done: Boolean, showDate: Boolean, today: LocalDate) {
    val deadline = Dates.parseDate(task.deadline)
    val start = Dates.parseDate(task.startDate)
    val status = Tokens.status
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val (icon, text, date) = when {
        deadline != null -> Triple(Icons.Outlined.Flag, stringResource(R.string.deadline_short, dateLabel(deadline, today)), deadline)
        start != null && showDate -> Triple(Icons.Outlined.CalendarMonth, dateLabel(start, today) + (task.startTime?.let { " $it" } ?: ""), start)
        task.startTime != null -> Triple(Icons.Outlined.Schedule, task.startTime, null)
        else -> return
    }
    val color = when {
        done || date == null -> muted
        date < today -> status.danger
        deadline != null && deadline <= today.plusDays(1) -> status.warning
        else -> muted
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(Tokens.iconMeta))
        Text(text, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, modifier = Modifier.padding(start = 3.dp))
    }
}

/**
 * Swipe right schedules, swipe left moves to a project. A haptic tick marks the moment the swipe
 * passes its threshold and the icon grows, so the user knows letting go will act.
 */
@Composable
fun SwipeableTask(
    onSchedule: () -> Unit,
    onMove: () -> Unit,
    content: @Composable () -> Unit,
) {
    val haptics = rememberHaptics()
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> { haptics.confirm(); onSchedule() }
                SwipeToDismissBoxValue.EndToStart -> { haptics.confirm(); onMove() }
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false
        },
        positionalThreshold = { it * 0.35f },
    )
    val armed = state.targetValue != SwipeToDismissBoxValue.Settled
    LaunchedEffect(armed) { if (armed) haptics.tick() }
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val toRight = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val iconScale by animateFloatAsState(if (armed) 1.25f else 0.9f, spring(Spring.DampingRatioMediumBouncy), label = "arm")
            val bg by animateColorAsState(
                when {
                    state.dismissDirection == SwipeToDismissBoxValue.Settled -> Color.Transparent
                    !armed -> MaterialTheme.colorScheme.surfaceContainerHigh
                    toRight -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                },
                label = "swipeBg",
            )
            Row(
                Modifier.fillMaxSize().padding(horizontal = Tokens.edge, vertical = 4.dp).clip(CardShape).background(bg).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (toRight) Arrangement.Start else Arrangement.End,
            ) {
                Icon(
                    if (toRight) Icons.Outlined.CalendarMonth else Icons.Outlined.DriveFileMove,
                    contentDescription = stringResource(if (toRight) R.string.schedule else R.string.move_to_project),
                    tint = if (toRight && armed) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Tokens.iconBody).graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                )
            }
        },
        content = { content() },
    )
}

@Composable
private fun priorityName(priority: Int): String? = when (priority) {
    1 -> stringResource(R.string.share_p1)
    2 -> stringResource(R.string.share_p2)
    3 -> stringResource(R.string.share_p3)
    else -> null
}
