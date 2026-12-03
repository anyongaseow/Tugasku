@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package id.tugasku.ui.screens

import id.tugasku.ui.components.TaskRowItem
import id.tugasku.ui.components.CompleteCheckbox
import id.tugasku.data.db.MemberEntity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.pluralStringResource
import id.tugasku.ui.components.AttachmentList
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.activity.compose.BackHandler
import id.tugasku.ui.components.AppSheet
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextField
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Badge
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.tugasku.R
import id.tugasku.core.Dates
import id.tugasku.data.AppSettings
import id.tugasku.data.db.ProjectEntity
import id.tugasku.data.db.TaskRow
import id.tugasku.domain.followup.CheckState
import id.tugasku.ui.components.AppButton
import id.tugasku.ui.components.AppCard
import id.tugasku.ui.components.Avatar
import id.tugasku.ui.components.ButtonKind
import id.tugasku.ui.components.LoadingState
import id.tugasku.ui.components.LocalMembers
import id.tugasku.ui.components.MemberAvatar
import id.tugasku.ui.components.ProductivityChart
import id.tugasku.ui.components.RunningTimerCard
import id.tugasku.ui.components.TagPill
import id.tugasku.ui.components.TimelineItem
import id.tugasku.ui.components.dateLabel
import id.tugasku.ui.theme.Tokens
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** The date a task has to be finished by: its deadline, or its start date when it has none. */
fun TaskRow.dueDate(): LocalDate? = Dates.parseDate(task.deadline) ?: Dates.parseDate(task.startDate)

fun TaskRow.completedOn(zone: ZoneId = ZoneId.systemDefault()): LocalDate? =
    task.completedAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }

/** One bar per project, spanning its earliest to latest task date; projects without dates are left out. */
fun projectTimeline(projects: List<ProjectEntity>, rows: List<TaskRow>): List<TimelineItem> = projects.mapNotNull { p ->
    val mine = rows.filter { it.task.projectId == p.id }
    val dates = mine.flatMap { listOfNotNull(Dates.parseDate(it.task.startDate), Dates.parseDate(it.task.deadline)) }
    if (dates.isEmpty()) return@mapNotNull null
    val done = mine.count { it.task.completedAt != null }
    TimelineItem(p.id, p.name, "$done/${mine.size}", dates.min(), dates.max(), done.toFloat() / mine.size, done == mine.size)
}

fun taskTimeline(rows: List<TaskRow>): List<TimelineItem> = rows.mapNotNull { r ->
    val start = Dates.parseDate(r.task.startDate)
    val end = Dates.parseDate(r.task.deadline)
    val a = start ?: end ?: return@mapNotNull null
    val b = end ?: a
    val done = r.task.completedAt != null
    TimelineItem(r.task.id, r.task.title, null, minOf(a, b), maxOf(a, b), if (done) 1f else 0f, done, r.task.effectiveStatus, solid = true)
}.sortedBy { it.start }

/**
 * Answers "what needs me now": the review focus card, three counts, the tasks behind those counts,
 * the load of the coming week, the most urgent projects, who on the team is stretched, and one week
 * of output. Everything else lives on its own tab.
 */
@Composable
fun DashboardScreen(
    onOpenTask: (String) -> Unit,
    onOpenProject: (String) -> Unit,
    onSearch: () -> Unit,
    padding: PaddingValues,
    onOpenReview: () -> Unit,
    onAllProjects: () -> Unit,
    onSearchText: (String) -> Unit,
    onOpenMember: (String) -> Unit,
) {
    val actions = rememberTaskActions()
    val repo = actions.graph.repository
    val review = rememberReview()
    val loaded by actions.graph.settings.settings.collectAsStateWithLifecycle(null)
    val settings = loaded ?: AppSettings()
    val projects by remember { repo.projects() }.collectAsStateWithLifecycle(emptyList())
    val timer by remember { repo.runningTimer() }.collectAsStateWithLifecycle(null)
    var editingProfile by remember { mutableStateOf(false) }
    var showAlerts by remember { mutableStateOf(false) }
    var pickedDay by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    // Back first clears an active search instead of leaving the app.
    BackHandler(enabled = query.isNotEmpty()) { query = "" }

    Scaffold(
        modifier = Modifier.padding(padding),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Header(
                loaded = loaded != null,
                name = settings.userName,
                photo = settings.userPhoto,
                greeting = stringResource(greeting()),
                alerts = review?.let { alertsOf(it) }.orEmpty().size,
                query = query,
                onQuery = { query = it },
                onProfile = { editingProfile = true },
                onAlerts = { showAlerts = true },
            )
        },
    ) { inner ->
        val snapshot = review ?: return@Scaffold LoadingState(stringResource(R.string.loading_tasks), Modifier.padding(inner))
        val today = snapshot.now.toLocalDate()
        val iso = today.toString()
        val open = snapshot.rows.filter { it.task.completedAt == null }
        val overdue = open.count { r -> listOfNotNull(r.task.startDate, r.task.deadline).any { it < iso } }
        // Kept apart from the overdue count so the two tiles never count the same task twice.
        val dueToday = open.count { r -> listOfNotNull(r.task.startDate, r.task.deadline).let { d -> d.none { it < iso } && d.any { it == iso } } }
        val doneWeek = snapshot.rows.count { r -> r.completedOn()?.let { it >= today.minusDays(6) } == true }

        if (query.isNotBlank()) {
            SearchResults(snapshot, query.trim(), today, Modifier.padding(inner), onOpenProject, onOpenTask, onSearchTasks = { onSearchText(query.trim()) })
            return@Scaffold
        }

        Column(
            Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState())
                .padding(horizontal = Tokens.edge).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(Tokens.gapL),
        ) {
            FocusCard(snapshot, onOpenReview)

            BoxWithConstraints {
                // Tiles get narrow on small phones with large text; use the smaller label size before a word breaks.
                val small = (maxWidth - Tokens.gapS * 2) / 3 < 116.dp
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Tokens.gapS)) {
                    Stat(dueToday, stringResource(R.string.stat_card_today), MaterialTheme.colorScheme.onSurface, small, Modifier.weight(1f)) { showAlerts = true }
                    Stat(overdue, stringResource(R.string.stat_card_overdue), if (overdue > 0) Tokens.status.danger else MaterialTheme.colorScheme.onSurface, small, Modifier.weight(1f)) { showAlerts = true }
                    Stat(doneWeek, stringResource(R.string.stat_done_week), Tokens.status.success, small, Modifier.weight(1f), null)
                }
            }

            timer?.let { t ->
                RunningTimerCard(t, onOpen = { onOpenTask(t.entry.taskId) }, onStop = { actions.graph.launch { repo.stopTimer() } })
            }

            AgendaSection(snapshot, today, onOpenTask, onToggle = { actions.toggle(it.task) }, onSeeAll = { showAlerts = true })

            WeekAhead(open, today, onPickDay = { pickedDay = it.toString() })

            if (projects.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(Tokens.gapS)) {
                    SectionTitle(stringResource(R.string.projects), stringResource(R.string.see_all), onAllProjects)
                    val byProject = snapshot.rows.groupBy { it.task.projectId }
                    val states = snapshot.items.associate { it.project.id to it.state }
                    val ranked = projects.sortedWith(
                        compareBy<ProjectEntity>(
                            { states[it.id] != CheckState.OVERDUE },
                            { states[it.id] != CheckState.DUE },
                            { it.priority },
                        ).thenBy(nullsLast()) { p -> byProject[p.id].orEmpty().filter { it.task.completedAt == null }.mapNotNull { it.dueDate() }.minOrNull() },
                    ).take(PROJECT_LIMIT)
                    AppCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                        ranked.forEachIndexed { i, p ->
                            if (i > 0) HorizontalDivider(Modifier.padding(start = 60.dp), color = Tokens.cardBorder)
                            ProjectSummaryRow(p, byProject[p.id].orEmpty(), states[p.id], today) { onOpenProject(p.id) }
                        }
                    }
                }
            }

            TeamLoad(snapshot.members, open, iso, onOpenMember)

            Column(verticalArrangement = Arrangement.spacedBy(Tokens.gapS)) {
                SectionTitle(stringResource(R.string.chart_last_7))
                AppCard(Modifier.fillMaxWidth()) {
                    val report = lastSevenDays(snapshot.rows, today)
                    ProductivityChart(report.labels, report.completed, report.created)
                }
            }
        }
    }
    TaskActionDialogs(actions)
    pickedDay?.let { iso ->
        review?.let { snapshot ->
            DaySheet(
                day = LocalDate.parse(iso),
                today = snapshot.now.toLocalDate(),
                rows = snapshot.rows.filter { it.task.completedAt == null },
                onDismiss = { pickedDay = null },
                onOpenTask = { pickedDay = null; onOpenTask(it) },
                onToggle = { actions.toggle(it.task) },
            )
        }
    }
    if (editingProfile) ProfileDialog { editingProfile = false }
    if (showAlerts) review?.let { snapshot ->
        AlertsSheet(
            alertsOf(snapshot),
            onDismiss = { showAlerts = false },
            onOpenProject = { showAlerts = false; onOpenProject(it) },
            onOpenTask = { showAlerts = false; onOpenTask(it) },
        )
    }
}

/**
 * Avatar and name (opens the profile), a bell with the count of things waiting on the supervisor,
 * and a search field that filters projects in place. A soft wash separates it from the content.
 */
@Composable
private fun Header(
    loaded: Boolean,
    name: String,
    photo: String?,
    greeting: String,
    alerts: Int,
    query: String,
    onQuery: (String) -> Unit,
    onProfile: () -> Unit,
    onAlerts: () -> Unit,
) {
    val wash = Brush.verticalGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surface))
    val focus = LocalFocusManager.current
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(wash)
            .statusBarsPadding()
            .padding(start = Tokens.edge, end = Tokens.gapS, top = Tokens.gapM, bottom = Tokens.edge),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).clickable(enabled = loaded, onClick = onProfile).padding(end = Tokens.gapS),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (loaded) Avatar(name.ifBlank { "?" }, MaterialTheme.colorScheme.primary, photo, 44.dp) else Spacer(Modifier.size(44.dp))
                Column(Modifier.padding(start = Tokens.gapM)) {
                    Text(greeting, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    Text(
                        if (name.isBlank()) stringResource(R.string.set_up_profile) else name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onAlerts) {
                BadgedBox(badge = { if (alerts > 0) Badge { Text(if (alerts > 99) "99+" else "$alerts") } }) {
                    Icon(Icons.Outlined.Notifications, stringResource(R.string.notifications))
                }
            }
        }
        TextField(
            value = query,
            onValueChange = onQuery,
            placeholder = { Text(stringResource(R.string.search_everything), color = Tokens.placeholder, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            trailingIcon = if (query.isNotEmpty()) ({ IconButton(onClick = { onQuery(""); focus.clearFocus() }) { Icon(Icons.Filled.Close, stringResource(R.string.clear)) } }) else null,
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Tokens.card,
                unfocusedContainerColor = Tokens.card,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().padding(top = Tokens.gapM, end = Tokens.gapS),
        )
    }
}

/** One search for everything: projects (by name or PIC), tasks (title, notes, labels) and files with their project. */
@Composable
private fun SearchResults(
    review: ReviewSnapshot,
    query: String,
    today: LocalDate,
    modifier: Modifier,
    onOpenProject: (String) -> Unit,
    onOpenTask: (String) -> Unit,
    onSearchTasks: () -> Unit,
) {
    val repo = rememberTaskActions().graph.repository
    val tasks by remember(query) { repo.search(query) }.collectAsStateWithLifecycle(emptyList())
    val files by remember(query) { repo.searchAttachments(null, query) }.collectAsStateWithLifecycle(emptyList())
    val q = query.lowercase()
    val projects = review.items.filter { it.project.name.lowercase().contains(q) || it.member?.name?.lowercase()?.contains(q) == true }
    val byProject = review.rows.groupBy { it.task.projectId }
    val nothing = projects.isEmpty() && tasks.isEmpty() && files.isEmpty()
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        if (nothing) {
            item {
                Text(
                    stringResource(R.string.search_none, query),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(Tokens.edge),
                )
            }
        }
        if (projects.isNotEmpty()) {
            item { ResultHeader(stringResource(R.string.projects), projects.size) }
            item {
                AppCard(Modifier.fillMaxWidth().padding(horizontal = Tokens.edge), padding = 0.dp) {
                    projects.forEachIndexed { i, item ->
                        if (i > 0) HorizontalDivider(Modifier.padding(start = 60.dp), color = Tokens.cardBorder)
                        ProjectSummaryRow(item.project, byProject[item.project.id].orEmpty(), item.state, today) { onOpenProject(item.project.id) }
                    }
                }
            }
        }
        if (tasks.isNotEmpty()) {
            item { ResultHeader(stringResource(R.string.tasks), tasks.size) }
            items(tasks.take(RESULT_LIMIT), key = { "t-" + it.task.id }) { row ->
                TaskRowItem(row, onToggle = {}, onOpen = { onOpenTask(row.task.id) })
            }
            if (tasks.size > RESULT_LIMIT) {
                item { AppButton(stringResource(R.string.show_more, tasks.size - RESULT_LIMIT), onClick = onSearchTasks, kind = ButtonKind.TEXT, modifier = Modifier.padding(horizontal = Tokens.gapS)) }
            }
        }
        if (files.isNotEmpty()) {
            item { ResultHeader(stringResource(R.string.attachments), files.size) }
            item {
                AppCard(Modifier.fillMaxWidth().padding(horizontal = Tokens.edge), padding = 0.dp) {
                    AttachmentList(files, showProject = true)
                }
            }
        }
    }
}

@Composable
private fun ResultHeader(text: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(start = Tokens.edge, end = Tokens.edge, top = Tokens.gapL, bottom = Tokens.gapS), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium)
        Text("$count", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
    }
}

private const val RESULT_LIMIT = 10

private enum class AlertGroup(val label: Int) { LATE(R.string.alerts_late), TODAY(R.string.alerts_today), CHECK(R.string.alerts_check) }

private sealed interface Alert {
    val group: AlertGroup

    data class Task(val row: TaskRow, override val group: AlertGroup) : Alert
    data class Check(val item: id.tugasku.domain.followup.ReviewItem) : Alert { override val group = AlertGroup.CHECK }
}

/** Everything that used to be a warning line on the page: late tasks, tasks due today, projects to check. */
private fun alertsOf(review: ReviewSnapshot): List<Alert> {
    val (late, today) = dueNow(review)
    return late.map { Alert.Task(it, AlertGroup.LATE) } +
        today.map { Alert.Task(it, AlertGroup.TODAY) } +
        review.items.filter { it.needsCheck }.sortedBy { it.project.priority }.map { Alert.Check(it) }
}

/** Open tasks whose date has passed, and open tasks dated today; each list most urgent first. */
private fun dueNow(review: ReviewSnapshot): Pair<List<TaskRow>, List<TaskRow>> {
    val iso = review.now.toLocalDate().toString()
    val open = review.rows.filter { it.task.completedAt == null }
    val dates = { r: TaskRow -> listOfNotNull(r.task.startDate, r.task.deadline) }
    val late = open.filter { r -> dates(r).any { it < iso } }
    val today = open.filter { r -> r !in late && dates(r).any { it == iso } }
    return late.sortedBy { it.task.priority } to today.sortedBy { it.task.priority }
}

/**
 * The tasks behind the "due today" and "overdue" counts, so the supervisor can act on them here:
 * tick one off, or open it. Late work first. When nothing is due, it says what comes next.
 */
@Composable
private fun AgendaSection(
    review: ReviewSnapshot,
    today: LocalDate,
    onOpenTask: (String) -> Unit,
    onToggle: (TaskRow) -> Unit,
    onSeeAll: () -> Unit,
) {
    val (late, dueToday) = dueNow(review)
    val all = late + dueToday
    Column(verticalArrangement = Arrangement.spacedBy(Tokens.gapS)) {
        SectionTitle(stringResource(R.string.agenda_title))
        AppCard(Modifier.fillMaxWidth(), padding = 0.dp) {
            if (all.isEmpty()) {
                val next = review.rows.filter { it.task.completedAt == null }
                    .mapNotNull { r -> r.dueDate()?.takeIf { it > today }?.let { r to it } }
                    .minWithOrNull(compareBy<Pair<TaskRow, LocalDate>> { it.second }.thenBy { it.first.task.priority })
                Column(Modifier.padding(Tokens.edge), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.agenda_empty), style = MaterialTheme.typography.titleSmall)
                    if (next != null) {
                        Text(
                            stringResource(R.string.agenda_next, next.first.task.title, dateLabel(next.second, today)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onOpenTask(next.first.task.id) },
                        )
                    }
                }
                return@AppCard
            }
            all.take(AGENDA_LIMIT).forEachIndexed { i, row ->
                if (i > 0) HorizontalDivider(Modifier.padding(start = 52.dp), color = Tokens.cardBorder)
                AgendaRow(row, isLate = row in late, today = today, onOpen = { onOpenTask(row.task.id) }, onToggle = { onToggle(row) })
            }
            if (all.size > AGENDA_LIMIT) {
                HorizontalDivider(color = Tokens.cardBorder)
                AppButton(
                    stringResource(R.string.show_more, all.size - AGENDA_LIMIT),
                    onClick = onSeeAll,
                    kind = ButtonKind.TEXT,
                    modifier = Modifier.padding(horizontal = Tokens.gapS),
                )
            }
        }
    }
}

/** Checkbox, title, then the date that put it here and its project; red when late. */
@Composable
private fun AgendaRow(row: TaskRow, isLate: Boolean, today: LocalDate, onOpen: () -> Unit, onToggle: () -> Unit, on: LocalDate = today) {
    val t = row.task
    val deadline = Dates.parseDate(t.deadline)
    val scheduled = Dates.parseDate(t.startDate)
    val reason = when {
        deadline != null && (if (isLate) deadline < today else deadline == on) -> stringResource(R.string.deadline_short, dateLabel(deadline, today))
        scheduled != null -> stringResource(R.string.scheduled_short, dateLabel(scheduled, today) + (t.startTime?.let { " $it" } ?: ""))
        else -> null
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(end = Tokens.gapM, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompleteCheckbox(done = false, priority = t.priority, onToggle = onToggle, title = t.title)
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(reason, row.projectName).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = if (isLate) Tokens.status.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        t.assigneeId?.let { LocalMembers.current[it] }?.let { MemberAvatar(it, size = 28.dp, modifier = Modifier.padding(start = Tokens.gapS)) }
    }
}

/**
 * How many open tasks fall on each of the next seven days, so a pile-up shows before it arrives.
 * The busiest day is the only one drawn in the primary colour.
 */
@Composable
private fun WeekAhead(open: List<TaskRow>, today: LocalDate, onPickDay: (LocalDate) -> Unit) {
    val days = (1..7).map { today.plusDays(it.toLong()) }
    val counts = days.map { d -> open.count { it.dueDate() == d } }
    val total = counts.sum()
    val peak = counts.maxOrNull() ?: 0
    Column(verticalArrangement = Arrangement.spacedBy(Tokens.gapS)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.week_ahead_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("$total", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AppCard(Modifier.fillMaxWidth(), padding = Tokens.gapM) {
            if (total == 0) {
                Text(stringResource(R.string.week_ahead_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@AppCard
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                days.forEachIndexed { i, d ->
                    val n = counts[i]
                    val day = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                    val description = stringResource(R.string.week_ahead_cd, dateLabel(d, today), n)
                    val openLabel = stringResource(R.string.week_ahead_open)
                    // Only days with tasks open a list; an empty day has nothing to show.
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                            .clearAndSetSemantics {
                                contentDescription = description
                                if (n > 0) {
                                    role = Role.Button
                                    onClick(openLabel) { onPickDay(d); true }
                                }
                            }
                            .clickable(enabled = n > 0) { onPickDay(d) }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            if (n > 0) "$n" else "–",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (n > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                        )
                        val bar = if (n == 0) 3.dp else 8.dp + 48.dp * (n.toFloat() / peak)
                        Box(
                            Modifier.padding(vertical = 4.dp).fillMaxWidth().height(bar).clip(RoundedCornerShape(4.dp))
                                .background(
                                    when {
                                        n == 0 -> Tokens.cardBorder
                                        n == peak -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                    },
                                ),
                        )
                        Text(
                            day,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Text("${d.dayOfMonth}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, maxLines = 1)
                    }
                }
            }
            Text(
                stringResource(R.string.week_ahead_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Tokens.gapS),
            )
        }
    }
}

/** The open tasks due on one day of the coming week; tick them off here or open one. */
@Composable
private fun DaySheet(
    day: LocalDate,
    today: LocalDate,
    rows: List<TaskRow>,
    onDismiss: () -> Unit,
    onOpenTask: (String) -> Unit,
    onToggle: (TaskRow) -> Unit,
) {
    val due = rows.filter { it.dueDate() == day }.sortedWith(compareBy<TaskRow> { it.task.priority }.thenBy(nullsLast()) { it.task.startTime })
    // "Senin, 30 Nov": the full day name once, then the date.
    val title = day.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.getDefault()))
        .replaceFirstChar { it.titlecase(Locale.getDefault()) }
    AppSheet(
        title = title,
        subtitle = pluralStringResource(R.plurals.task_count, due.size, due.size),
        onDismiss = onDismiss,
    ) {
        if (due.isEmpty()) {
            Text(stringResource(R.string.calendar_day_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else AppCard(Modifier.fillMaxWidth(), padding = 0.dp) {
            due.forEachIndexed { i, row ->
                if (i > 0) HorizontalDivider(Modifier.padding(start = 52.dp), color = Tokens.cardBorder)
                AgendaRow(row, isLate = false, today = today, on = day, onOpen = { onOpenTask(row.task.id) }, onToggle = { onToggle(row) })
            }
        }
    }
}

/**
 * Who on the team carries the most right now: open tasks per person with their late count,
 * people with late work first. Each row opens that person's work.
 */
@Composable
private fun TeamLoad(members: List<MemberEntity>, open: List<TaskRow>, iso: String, onOpenMember: (String) -> Unit) {
    if (members.isEmpty()) return
    val byMember = open.groupBy { it.task.assigneeId }
    val loads = members.map { m ->
        val mine = byMember[m.id].orEmpty()
        Triple(m, mine.size, mine.count { r -> listOfNotNull(r.task.startDate, r.task.deadline).any { it < iso } })
    }.filter { it.second > 0 }
        .sortedWith(compareByDescending<Triple<MemberEntity, Int, Int>> { it.third }.thenByDescending { it.second })
    if (loads.isEmpty()) return
    val most = loads.maxOf { it.second }
    Column(verticalArrangement = Arrangement.spacedBy(Tokens.gapS)) {
        SectionTitle(stringResource(R.string.team_load_title))
        AppCard(Modifier.fillMaxWidth(), padding = 0.dp) {
            loads.take(TEAM_LIMIT).forEachIndexed { i, (member, count, late) ->
                if (i > 0) HorizontalDivider(Modifier.padding(start = 60.dp), color = Tokens.cardBorder)
                Row(
                    Modifier.fillMaxWidth().clickable { onOpenMember(member.id) }.padding(Tokens.gapM),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MemberAvatar(member, size = 36.dp)
                    Column(Modifier.weight(1f).padding(start = Tokens.gapM), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(member.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            Text(
                                " · " + stringResource(R.string.open_count, count),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            if (late > 0) {
                                Text(" · " + stringResource(R.string.overdue_count, late), style = MaterialTheme.typography.bodySmall, color = Tokens.status.danger, maxLines = 1)
                            }
                        }
                        // Share of the heaviest load on the team, with the late part in the danger colour.
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Tokens.cardBorder)) {
                            Box(Modifier.fillMaxWidth(count.toFloat() / most).fillMaxHeight().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)))
                            if (late > 0) Box(Modifier.fillMaxWidth(late.toFloat() / most).fillMaxHeight().background(Tokens.status.danger))
                        }
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
                }
            }
        }
    }
}

private const val AGENDA_LIMIT = 5
private const val TEAM_LIMIT = 4

@Composable
private fun AlertsSheet(alerts: List<Alert>, onDismiss: () -> Unit, onOpenProject: (String) -> Unit, onOpenTask: (String) -> Unit) {
    val today = remember { LocalDate.now() }
    AppSheet(title = stringResource(R.string.notifications), onDismiss = onDismiss) {
        if (alerts.isEmpty()) {
            Text(stringResource(R.string.notifications_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        alerts.groupBy { it.group }.toSortedMap().forEach { (group, list) ->
            Column {
                Text(
                    stringResource(group.label) + " · " + list.size,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (group == AlertGroup.LATE) Tokens.status.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                list.forEach { alert ->
                    when (alert) {
                        is Alert.Task -> {
                            val t = alert.row.task
                            // Show the date that put the task in this group: its deadline, or its scheduled day.
                            val deadline = Dates.parseDate(t.deadline)
                            val scheduled = Dates.parseDate(t.startDate)
                            val byDeadline = deadline != null && (if (alert.group == AlertGroup.LATE) deadline < today else deadline == today)
                            val reason = when {
                                byDeadline -> stringResource(R.string.deadline_short, dateLabel(deadline!!, today))
                                scheduled != null -> stringResource(R.string.scheduled_short, dateLabel(scheduled, today) + (t.startTime?.let { " $it" } ?: ""))
                                else -> null
                            }
                            AlertRow(
                                title = t.title,
                                detail = listOfNotNull(reason, alert.row.projectName).joinToString(" · "),
                                color = if (alert.group == AlertGroup.LATE) Tokens.status.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                                leading = {
                                    val pic = t.assigneeId?.let { LocalMembers.current[it] }
                                    if (pic != null) MemberAvatar(pic, size = 36.dp)
                                    else Icon(Icons.Outlined.TaskAlt, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                },
                            ) { onOpenTask(t.id) }
                        }
                        is Alert.Check -> AlertRow(
                            title = alert.item.project.name,
                            detail = listOfNotNull(checkStateLabel(alert.item.state), alert.item.member?.name).joinToString(" · "),
                            color = checkStateColor(alert.item.state),
                            leading = { if (alert.item.member != null) MemberAvatar(alert.item.member, size = 36.dp) else Avatar(alert.item.project.name, Color(alert.item.project.color), null, 36.dp) },
                        ) { onOpenProject(alert.item.project.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertRow(title: String, detail: String, color: Color, leading: @Composable () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { leading() }
        Column(Modifier.weight(1f).padding(start = Tokens.gapM)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
    }
}

/** The current review session and how many projects wait in it; warnings themselves live in the bell. */
@Composable
private fun FocusCard(review: ReviewSnapshot, onOpenReview: () -> Unit) {
    if (review.items.none { it.state != CheckState.NONE }) return
    val due = review.items.count { it.needsCheck }
    val fg = MaterialTheme.colorScheme.onPrimaryContainer
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onOpenReview).padding(Tokens.edge),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(sessionHeadline(review.times, review.now), style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.8f))
        Text(
            if (due > 0) stringResource(R.string.focus_due, due) else stringResource(R.string.review_all_clear),
            style = MaterialTheme.typography.titleMedium,
            color = fg,
        )
        if (due > 0) {
            Spacer(Modifier.height(Tokens.gapS))
            AppButton(stringResource(R.string.open_review), onClick = onOpenReview, kind = ButtonKind.PRIMARY)
        }
    }
}

@Composable
private fun Stat(value: Int, label: String, color: Color, small: Boolean, modifier: Modifier, onClick: (() -> Unit)?) {
    AppCard(modifier.fillMaxHeight(), onClick = onClick, padding = 0.dp) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = Tokens.gapM)) {
            Text("$value", style = MaterialTheme.typography.headlineSmall, color = color, maxLines = 1)
            Text(
                label,
                style = if (small) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) AppButton(action, onClick = onAction, kind = ButtonKind.TEXT)
    }
}

private class Report(val labels: List<String>, val completed: List<Int>, val created: List<Int>)

private fun lastSevenDays(rows: List<TaskRow>, today: LocalDate): Report {
    val zone = ZoneId.systemDefault()
    val createdOn = rows.map { Instant.ofEpochMilli(it.task.meta.createdAt).atZone(zone).toLocalDate() }
    val doneOn = rows.mapNotNull { it.completedOn() }
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    return Report(
        days.map { it.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()) },
        days.map { d -> doneOn.count { it == d } },
        days.map { d -> createdOn.count { it == d } },
    )
}

private fun greeting(hour: Int = LocalTime.now().hour): Int = when {
    hour < 11 -> R.string.greeting_morning
    hour < 15 -> R.string.greeting_noon
    hour < 18 -> R.string.greeting_afternoon
    else -> R.string.greeting_evening
}

/** PIC face, name, one status line and the check state; the row is the button. */
@Composable
private fun ProjectSummaryRow(p: ProjectEntity, rows: List<TaskRow>, state: CheckState?, today: LocalDate, onClick: () -> Unit) {
    val open = rows.filter { it.task.completedAt == null }
    val next = open.mapNotNull { it.dueDate() }.minOrNull()
    val pic = p.picId?.let { LocalMembers.current[it] }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(Tokens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (pic != null) MemberAvatar(pic, size = 36.dp) else Avatar(p.name, Color(p.color), null, 36.dp)
        Column(Modifier.weight(1f).padding(start = Tokens.gapM)) {
            Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val nextText = next?.let { stringResource(R.string.next_due, dateLabel(it, today)) }
            Text(
                listOfNotNull(stringResource(R.string.open_count, open.size), nextText).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = if (next != null && next < today) Tokens.status.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (state == CheckState.DUE || state == CheckState.OVERDUE) {
            TagPill(checkStateLabel(state), checkStateColor(state), Modifier.padding(start = Tokens.gapS))
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
    }
}

private const val PROJECT_LIMIT = 5
