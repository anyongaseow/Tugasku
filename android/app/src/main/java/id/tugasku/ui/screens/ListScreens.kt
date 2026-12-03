@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package id.tugasku.ui.screens

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.MutableState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import id.tugasku.ui.components.AppButton
import id.tugasku.ui.components.ButtonKind
import id.tugasku.ui.components.LoadingState
import id.tugasku.ui.components.LocalSnackbar
import id.tugasku.ui.components.rememberHaptics
import id.tugasku.ui.components.revealOnScroll
import id.tugasku.ui.components.success
import id.tugasku.ui.theme.Tokens
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.tugasku.R
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.CalendarViewWeek
import androidx.compose.runtime.saveable.rememberSaveable
import id.tugasku.ui.components.CalendarMode
import id.tugasku.core.Dates
import id.tugasku.data.db.TaskRow
import id.tugasku.ui.components.CountChip
import id.tugasku.ui.components.EmptyState
import id.tugasku.ui.components.SectionHeader
import id.tugasku.ui.components.SwipeableTask
import id.tugasku.ui.components.TaskRowItem
import id.tugasku.ui.components.dateLabel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

fun LazyListScope.taskItems(
    rows: List<TaskRow>,
    actions: TaskActions,
    onOpen: (String) -> Unit,
    showProject: Boolean = true,
    showDate: Boolean = true,
    selection: Set<String>? = null,
    onSelect: ((String) -> Unit)? = null,
    keyPrefix: String = "",
) {
    itemsIndexed(rows, key = { _, it -> keyPrefix + it.task.id }) { index, row ->
        val id = row.task.id
        val selecting = selection != null && selection.isNotEmpty()
        SwipeableTask(onSchedule = { actions.schedule(listOf(id)) }, onMove = { actions.move(listOf(id)) }) {
            TaskRowItem(
                row = row,
                onToggle = { actions.toggle(row.task) },
                onOpen = { if (selecting) onSelect?.invoke(id) else onOpen(id) },
                onLongPress = onSelect?.let { { it(id) } },
                selected = selection?.contains(id) == true,
                showProject = showProject,
                showDate = showDate,
                completing = id in actions.completing,
                modifier = Modifier.animateItem().revealOnScroll(index),
            )
        }
    }
}

/** Long-press selection for a task list; back clears it, and so does finishing a bulk action. */
@Composable
fun rememberTaskSelection(actions: TaskActions): MutableState<Set<String>> {
    val selection = remember { mutableStateOf(setOf<String>()) }
    actions.onDone = { selection.value = emptySet() }
    BackHandler(enabled = selection.value.isNotEmpty()) { selection.value = emptySet() }
    return selection
}

fun MutableState<Set<String>>.toggle(id: String) { value = if (id in value) value - id else value + id }

@Composable
fun SelectionTopBar(selection: MutableState<Set<String>>, actions: TaskActions, scroll: TopAppBarScrollBehavior? = null) {
    val ids = selection.value
    TopAppBar(
        scrollBehavior = scroll,
        navigationIcon = { IconButton(onClick = { selection.value = emptySet() }) { Icon(Icons.Filled.Close, stringResource(R.string.cancel)) } },
        title = { Text(stringResource(R.string.n_selected, ids.size)) },
        actions = {
            IconButton(onClick = { actions.share(ids.toList()) }) { Icon(Icons.Outlined.Share, stringResource(R.string.share)) }
            IconButton(onClick = { actions.schedule(ids.toList()) }) { Icon(Icons.Outlined.CalendarMonth, stringResource(R.string.schedule)) }
            IconButton(onClick = { actions.move(ids.toList()) }) { Icon(Icons.Outlined.DriveFileMove, stringResource(R.string.move_to_project)) }
            IconButton(onClick = { actions.delete(ids.toList()); selection.value = emptySet() }) {
                Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.delete))
            }
        },
    )
}

private enum class TodoPeriod(val label: Int) { TODAY(R.string.today), WEEK(R.string.todo_week), MONTH(R.string.todo_month) }

/** Today's list, or today plus everything dated up to the end of this week or month, grouped by date. */
@Composable
fun TodayScreen(onOpen: (String) -> Unit, onSearch: () -> Unit, padding: PaddingValues) {
    val actions = rememberTaskActions()
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    val today = remember { LocalDate.now() }
    var period by rememberSaveable { mutableStateOf(TodoPeriod.TODAY) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    val everything by remember { actions.graph.repository.everyRow() }.collectAsStateWithLifecycle(emptyList())
    val until = when (period) {
        TodoPeriod.TODAY -> today
        TodoPeriod.WEEK -> today.with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.SUNDAY))
        TodoPeriod.MONTH -> today.withDayOfMonth(today.lengthOfMonth())
    }
    val rows by remember { actions.graph.repository.today(today) }.collectAsStateWithLifecycle(null)
    val later by remember(until) {
        actions.graph.repository.upcoming(today, java.time.temporal.ChronoUnit.DAYS.between(today, until))
    }.collectAsStateWithLifecycle(emptyList())
    val selection = rememberTaskSelection(actions)
    val all = rows ?: return LoadingState(stringResource(R.string.loading_tasks), Modifier.padding(padding))
    val overdue = all.filter { r -> listOfNotNull(r.task.startDate, r.task.deadline).any { it < today.toString() } }
    val rest = all - overdue.toSet()
    val ahead = if (period == TodoPeriod.TODAY) emptyList() else later
    Scaffold(
        modifier = Modifier.padding(padding).nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (selection.value.isNotEmpty()) SelectionTopBar(selection, actions, scroll) else TopAppBar(
                scrollBehavior = scroll,
                title = {
                    Column {
                        Text(stringResource(R.string.tab_todo))
                        Text(Dates.longDate(today), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    IconButton(onClick = { calendar = !calendar }) {
                        Icon(
                            if (calendar) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.CalendarMonth,
                            stringResource(if (calendar) R.string.view_list else R.string.view_calendar),
                        )
                    }
                    IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, stringResource(R.string.search)) }
                },
            )
        },
    ) { inner ->
        if (calendar) {
            TaskCalendar(everything, actions, onOpen, Modifier.padding(inner), initialMode = CalendarMode.MONTH)
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(inner)) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TodoPeriod.entries.forEach { p ->
                    val count = all.size + if (p == TodoPeriod.TODAY || p != period) 0 else ahead.size
                    CountChip(stringResource(p.label), if (p == period) count else null, p == period, { period = p })
                }
            }
            if (all.isEmpty() && ahead.isEmpty()) {
                if (period == TodoPeriod.TODAY) {
                    EmptyState(Icons.Outlined.WbSunny, stringResource(R.string.today_empty_title), stringResource(R.string.today_empty_body), celebrate = true)
                } else {
                    EmptyState(Icons.Outlined.CalendarMonth, stringResource(R.string.todo_empty_title), stringResource(R.string.upcoming_empty_body))
                }
                return@Column
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                if (overdue.isNotEmpty()) {
                    item(key = "overdue-header") {
                        OverdueHeader(overdue.map { it.task.id }, today, actions)
                    }
                    taskItems(overdue, actions, onOpen, selection = selection.value, onSelect = selection::toggle)
                }
                val day = rest.filter { !it.task.evening }
                val evening = rest.filter { it.task.evening }
                if (day.isNotEmpty()) {
                    if (overdue.isNotEmpty() || ahead.isNotEmpty()) item(key = "today-header") { SectionHeader(stringResource(R.string.today)) }
                    taskItems(day, actions, onOpen, showDate = false, selection = selection.value, onSelect = selection::toggle)
                }
                if (evening.isNotEmpty()) {
                    item(key = "evening-header") { SectionHeader(stringResource(R.string.this_evening)) }
                    taskItems(evening, actions, onOpen, showDate = false, selection = selection.value, onSelect = selection::toggle)
                }
                for ((iso, list) in ahead.groupBy { it.task.startDate ?: it.task.deadline!! }.toSortedMap()) {
                    val date = LocalDate.parse(iso)
                    item(key = "h-$iso") {
                        SectionHeader(dateLabel(date, today) + " · " + date.format(DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.getDefault())))
                    }
                    taskItems(list, actions, onOpen, showDate = false, selection = selection.value, onSelect = selection::toggle, keyPrefix = iso)
                }
            }
        }
    }
    TaskActionDialogs(actions)
}

@Composable
private fun OverdueHeader(ids: List<String>, today: LocalDate, actions: TaskActions) {
    var moving by remember { mutableStateOf(false) }
    val snackbar = LocalSnackbar.current
    val haptics = rememberHaptics()
    val done = stringResource(R.string.moved_to_today, ids.size)
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            stringResource(R.string.overdue),
            style = MaterialTheme.typography.titleSmall,
            color = Tokens.status.danger,
            modifier = Modifier.align(Alignment.CenterVertically).padding(vertical = 8.dp),
        )
        AppButton(
            text = stringResource(R.string.reschedule_all_today),
            kind = ButtonKind.TEXT,
            loading = moving,
            onClick = {
                moving = true
                actions.graph.launch {
                    actions.graph.repository.schedule(ids, today)
                    moving = false
                    haptics.confirm()
                    snackbar.success(done)
                }
            },
        )
    }
}

@Composable
fun UpcomingScreen(onOpen: (String) -> Unit, onSearch: () -> Unit, padding: PaddingValues) {
    val actions = rememberTaskActions()
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    val today = remember { LocalDate.now() }
    val rows by remember { actions.graph.repository.upcoming(today) }.collectAsStateWithLifecycle(null)
    val everything by remember { actions.graph.repository.everyRow() }.collectAsStateWithLifecycle(emptyList())
    var calendar by rememberSaveable { mutableStateOf(false) }
    val selection = rememberTaskSelection(actions)
    val all = rows ?: return LoadingState(stringResource(R.string.loading_tasks), Modifier.padding(padding))
    val groups = all.groupBy { it.task.startDate ?: it.task.deadline!! }.toSortedMap()
    Scaffold(
        modifier = Modifier.padding(padding).nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (selection.value.isNotEmpty()) SelectionTopBar(selection, actions, scroll) else TopAppBar(
                scrollBehavior = scroll,
                title = { Text(stringResource(R.string.upcoming)) },
                actions = {
                    IconButton(onClick = { calendar = !calendar }) {
                        Icon(
                            if (calendar) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.CalendarViewWeek,
                            stringResource(if (calendar) R.string.view_list else R.string.view_calendar),
                        )
                    }
                    IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, stringResource(R.string.search)) }
                },
            )
        },
    ) { inner ->
        if (calendar) {
            TaskCalendar(everything, actions, onOpen, Modifier.padding(inner), initialMode = CalendarMode.WEEK)
            return@Scaffold
        }
        if (all.isEmpty()) {
            EmptyState(Icons.Outlined.CalendarMonth, stringResource(R.string.upcoming_empty_title), stringResource(R.string.upcoming_empty_body), Modifier.padding(inner))
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(inner), contentPadding = PaddingValues(bottom = 96.dp)) {
            for ((iso, list) in groups) {
                val date = LocalDate.parse(iso)
                item(key = "h-$iso") {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                        SectionHeader(
                            dateLabel(date, today) + " · " + date.format(DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.getDefault())),
                        )
                    }
                }
                taskItems(list, actions, onOpen, showDate = false, selection = selection.value, onSelect = selection::toggle, keyPrefix = iso)
                item(key = "d-$iso") { HorizontalDivider(Modifier.padding(horizontal = 16.dp)) }
            }
        }
    }
    TaskActionDialogs(actions)
}

@Composable
fun InboxScreen(onOpen: (String) -> Unit, onSearch: () -> Unit, padding: PaddingValues) {
    val actions = rememberTaskActions()
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    val rows by remember { actions.graph.repository.inbox() }.collectAsStateWithLifecycle(null)
    val selection = rememberTaskSelection(actions)
    val all = rows ?: return LoadingState(stringResource(R.string.loading_tasks), Modifier.padding(padding))
    Scaffold(
        modifier = Modifier.padding(padding).nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (selection.value.isEmpty()) {
                TopAppBar(
                    scrollBehavior = scroll,
                    title = { Text(stringResource(R.string.inbox)) },
                    actions = { IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, stringResource(R.string.search)) } },
                )
            } else {
                SelectionTopBar(selection, actions, scroll)
            }
        },
    ) { inner ->
        if (all.isEmpty()) {
            EmptyState(Icons.Outlined.Inbox, stringResource(R.string.inbox_empty_title), stringResource(R.string.inbox_empty_body), Modifier.padding(inner))
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(inner), contentPadding = PaddingValues(bottom = 96.dp)) {
            taskItems(all, actions, onOpen, showProject = false, selection = selection.value, onSelect = selection::toggle)
        }
    }
    TaskActionDialogs(actions)
}

@Composable
fun SimpleListScreen(
    title: String,
    rowsFlow: kotlinx.coroutines.flow.Flow<List<TaskRow>>,
    emptyTitle: String,
    emptyBody: String,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    groupByDay: Boolean = false,
) {
    val actions = rememberTaskActions()
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    val rows by rowsFlow.collectAsStateWithLifecycle(null)
    val all = rows ?: return LoadingState(stringResource(R.string.loading_tasks))
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(
                scrollBehavior = scroll,
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { inner ->
        if (all.isEmpty()) {
            EmptyState(Icons.Outlined.TaskAlt, emptyTitle, emptyBody, Modifier.padding(inner))
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(inner), contentPadding = PaddingValues(bottom = 32.dp)) {
            if (groupByDay) {
                val byDay = all.groupBy { r ->
                    java.time.Instant.ofEpochMilli(r.task.completedAt ?: 0).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                }
                for ((day, list) in byDay) {
                    item(key = "h-$day") { SectionHeader(Dates.longDate(day)) }
                    taskItems(list, actions, onOpen, keyPrefix = day.toString())
                }
            } else {
                taskItems(all, actions, onOpen)
            }
        }
    }
    TaskActionDialogs(actions)
}

@Composable
fun SearchScreen(onOpen: (String) -> Unit, onBack: () -> Unit, initialQuery: String = "") {
    val actions = rememberTaskActions()
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    var query by remember { mutableStateOf(initialQuery) }
    val results by remember(query) { actions.graph.repository.search(query) }.collectAsStateWithLifecycle(emptyList())
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(
                scrollBehavior = scroll,
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                title = {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(stringResource(R.string.search_hint), color = Tokens.placeholder) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        modifier = Modifier.fillMaxWidth().padding(end = 8.dp).focusRequester(focus),
                    )
                },
            )
        },
    ) { inner ->
        if (query.isNotBlank() && results.isEmpty()) {
            EmptyState(Icons.Outlined.Search, stringResource(R.string.search_empty_title), stringResource(R.string.search_empty_body), Modifier.padding(inner))
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(inner), verticalArrangement = Arrangement.Top) {
            taskItems(results, actions, onOpen)
        }
    }
    TaskActionDialogs(actions)
}

@Composable
fun SomedayScreen(onOpen: (String) -> Unit, onBack: () -> Unit) {
    val repo = rememberTaskActions().graph.repository
    SimpleListScreen(
        stringResource(R.string.someday), remember { repo.someday() },
        stringResource(R.string.someday_empty_title), stringResource(R.string.someday_empty_body), onOpen, onBack,
    )
}

@Composable
fun LogbookScreen(onOpen: (String) -> Unit, onBack: () -> Unit) {
    val repo = rememberTaskActions().graph.repository
    SimpleListScreen(
        stringResource(R.string.logbook), remember { repo.logbook() },
        stringResource(R.string.logbook_empty_title), stringResource(R.string.logbook_empty_body), onOpen, onBack, groupByDay = true,
    )
}
