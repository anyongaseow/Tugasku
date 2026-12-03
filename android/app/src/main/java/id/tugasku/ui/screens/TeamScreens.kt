@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package id.tugasku.ui.screens

import id.tugasku.ui.components.SheetSection
import id.tugasku.ui.components.AppSheet
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.tugasku.R
import id.tugasku.ui.components.FieldStatus
import id.tugasku.core.Phones
import id.tugasku.TugaskuApp
import id.tugasku.core.Dates
import id.tugasku.data.AppSettings
import id.tugasku.data.db.FollowUpEntity
import id.tugasku.data.db.MemberEntity
import id.tugasku.data.db.ProjectEntity
import id.tugasku.data.db.TaskRow
import id.tugasku.domain.followup.CheckState
import id.tugasku.domain.followup.FollowUpSession
import id.tugasku.domain.followup.Review
import id.tugasku.domain.followup.ReviewItem
import id.tugasku.domain.followup.SessionTimes
import id.tugasku.ui.components.AppButton
import id.tugasku.ui.components.AppCard
import id.tugasku.ui.components.AppTextField
import id.tugasku.ui.components.Avatar
import id.tugasku.ui.components.MemberAvatar
import id.tugasku.ui.components.error
import id.tugasku.ui.components.ButtonKind
import id.tugasku.ui.components.ConfirmDialog
import id.tugasku.ui.components.CountChip
import id.tugasku.ui.components.EmptyState
import id.tugasku.ui.components.IconTile
import id.tugasku.ui.components.LoadingState
import id.tugasku.ui.components.LocalSnackbar
import id.tugasku.ui.components.SectionHeader
import id.tugasku.ui.components.TagPill
import id.tugasku.ui.components.TaskRowItem
import id.tugasku.ui.components.rememberHaptics
import id.tugasku.ui.components.success
import id.tugasku.ui.components.weekdayName
import id.tugasku.ui.theme.PriorityColors
import id.tugasku.ui.theme.Tokens
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
fun sessionLabel(session: FollowUpSession): String = stringResource(
    when (session) {
        FollowUpSession.MORNING -> R.string.session_morning
        FollowUpSession.NOON -> R.string.session_noon
        FollowUpSession.EVENING -> R.string.session_evening
    },
)

@Composable
fun checkStateLabel(state: CheckState): String = stringResource(
    when (state) {
        CheckState.DUE -> R.string.state_due
        CheckState.OVERDUE -> R.string.state_overdue
        CheckState.OK -> R.string.state_ok
        CheckState.NONE -> R.string.state_none
    },
)

/** OK without any check yet means the first slot has not come round, not that someone checked it. */
@Composable
fun itemStateLabel(item: ReviewItem): String =
    if (item.state == CheckState.OK && item.lastCheck == null) stringResource(R.string.state_not_due) else checkStateLabel(item.state)

@Composable
fun itemStateColor(item: ReviewItem): Color =
    if (item.state == CheckState.OK && item.lastCheck == null) MaterialTheme.colorScheme.outline else checkStateColor(item.state)

@Composable
fun checkStateColor(state: CheckState): Color = when (state) {
    CheckState.DUE -> Tokens.status.warning
    CheckState.OVERDUE -> Tokens.status.danger
    CheckState.OK -> Tokens.status.success
    CheckState.NONE -> MaterialTheme.colorScheme.outline
}

@Composable
fun checkScheduleLine(p: ProjectEntity): String? = when (p.checkFreq) {
    ProjectEntity.CHECK_DAILY -> stringResource(
        R.string.check_daily_line,
        FollowUpSession.inMask(p.checkSessions).ifEmpty { listOf(FollowUpSession.MORNING) }.map { sessionLabel(it) }.joinToString(", "),
    )
    ProjectEntity.CHECK_WEEKLY -> stringResource(R.string.check_weekly_line, weekdayName(DayOfWeek.of((p.checkDay ?: 1).coerceIn(1, 7))))
    ProjectEntity.CHECK_MONTHLY -> stringResource(R.string.check_monthly_line, p.checkDay ?: 1)
    else -> null
}

private val HOUR = DateTimeFormatter.ofPattern("HH:mm")

/** Header line naming the session in progress, or the next one before the morning session. */
@Composable
fun sessionHeadline(times: SessionTimes, now: LocalDateTime): String {
    val current = times.current(now.toLocalTime())
    return if (current != null) {
        stringResource(R.string.review_session_now, sessionLabel(current), times.of(current).format(HOUR))
    } else {
        stringResource(R.string.review_next_session, sessionLabel(FollowUpSession.MORNING), times.morning.format(HOUR))
    }
}

class ReviewSnapshot(val items: List<ReviewItem>, val members: List<MemberEntity>, val rows: List<TaskRow>, val times: SessionTimes, val now: LocalDateTime) {
    val session: FollowUpSession? get() = times.current(now.toLocalTime())
}

/** Recomputes every minute so a project turns due the moment its session starts. */
@Composable
fun rememberReview(): ReviewSnapshot? {
    val graph = TugaskuApp.graph(LocalContext.current)
    val repo = graph.repository
    val projects by remember { repo.projects() }.collectAsStateWithLifecycle(null)
    val members by remember { repo.members() }.collectAsStateWithLifecycle(null)
    val followUps by remember { repo.followUps() }.collectAsStateWithLifecycle(null)
    val rows by remember { repo.everyRow() }.collectAsStateWithLifecycle(null)
    val settings by graph.settings.settings.collectAsStateWithLifecycle(AppSettings())
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = LocalDateTime.now()
        }
    }
    val p = projects ?: return null
    val m = members ?: return null
    val f = followUps ?: return null
    val r = rows ?: return null
    val times = settings.sessionTimes
    return remember(p, m, f, r, times, now) { ReviewSnapshot(Review.build(p, m, f, r, now, times), m, r, times, now) }
}

@Composable
fun ReviewScreen(
    memberId: String?,
    onOpenProject: (String) -> Unit,
    onOpenTask: (String) -> Unit,
    onMembers: () -> Unit,
    onBack: (() -> Unit)?,
    padding: PaddingValues,
) {
    val actions = rememberTaskActions()
    val graph = actions.graph
    val snackbar = LocalSnackbar.current
    val haptics = rememberHaptics()
    val savedText = stringResource(R.string.follow_up_saved)
    val review = rememberReview()
    var onlyDue by rememberSaveable { mutableStateOf(memberId == null) }
    var checking by remember { mutableStateOf<ReviewItem?>(null) }
    val member = review?.members?.firstOrNull { it.id == memberId }

    Scaffold(
        modifier = Modifier.padding(padding),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                title = {
                    Column {
                        Text(member?.name ?: stringResource(R.string.review_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (review != null) {
                            Text(
                                if (member != null && member.role.isNotBlank()) member.role else sessionHeadline(review.times, review.now),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    if (memberId == null) IconButton(onClick = onMembers) { Icon(Icons.Outlined.Groups, stringResource(R.string.members)) }
                },
            )
        },
    ) { inner ->
        val snapshot = review ?: return@Scaffold LoadingState(stringResource(R.string.loading_tasks), Modifier.padding(inner))
        val scope = if (memberId == null) snapshot.items else snapshot.items.filter { it.member?.id == memberId }
        val assigned = if (memberId == null) emptyList() else snapshot.rows.filter { it.task.assigneeId == memberId && it.task.completedAt == null }
        if (scope.isEmpty() && assigned.isEmpty()) {
            EmptyState(Icons.Outlined.FactCheck, stringResource(R.string.review_empty_title), stringResource(R.string.review_empty_body), Modifier.padding(inner))
            return@Scaffold
        }
        val due = scope.count { it.needsCheck }
        val overdue = scope.count { it.state == CheckState.OVERDUE }
        val shown = if (onlyDue) scope.filter { it.needsCheck } else scope
        val groups = Review.group(shown, snapshot.members.filter { memberId == null || it.id == memberId }).filter { it.items.isNotEmpty() }

        LazyColumn(Modifier.fillMaxSize().padding(inner), contentPadding = PaddingValues(bottom = 96.dp)) {
            item(key = "summary") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        stringResource(R.string.review_summary, due, overdue),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (overdue > 0) Tokens.status.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CountChip(stringResource(R.string.filter_needs_check), due, onlyDue, { onlyDue = true })
                        CountChip(stringResource(R.string.filter_all), scope.size, !onlyDue, { onlyDue = false })
                    }
                }
            }
            if (groups.isEmpty()) {
                item(key = "clear") {
                    EmptyState(Icons.Filled.Check, stringResource(R.string.review_all_clear), sessionHeadline(snapshot.times, snapshot.now), celebrate = true)
                }
            }
            for (group in groups) {
                if (memberId == null) {
                    item(key = "g-${group.member?.id}") { MemberHeader(group.member, group.dueCount, group.items.size) }
                }
                items(group.items, key = { it.project.id }) { item ->
                    ReviewItemCard(
                        item,
                        onOpen = { onOpenProject(item.project.id) },
                        onCheck = { checking = item },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp).animateItem(),
                    )
                }
            }
            if (assigned.isNotEmpty()) {
                item(key = "assigned") { SectionHeader(stringResource(R.string.assigned_tasks)) }
                items(assigned, key = { "t-" + it.task.id }) { row ->
                    TaskRowItem(row, onToggle = { actions.toggle(row.task) }, onOpen = { onOpenTask(row.task.id) }, completing = row.task.id in actions.completing)
                }
            }
        }
    }
    TaskActionDialogs(actions)

    checking?.let { item ->
        FollowUpDialog(item.project.name, onDismiss = { checking = null }, onConfirm = { note ->
            checking = null
            val session = review?.session?.bit ?: 0
            graph.launch {
                graph.repository.addFollowUp(item.project.id, note, session)
                haptics.confirm()
                snackbar.success(savedText)
            }
        })
    }
}

@Composable
private fun MemberHeader(member: MemberEntity?, due: Int, total: Int) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        MemberAvatar(member, size = 34.dp)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(member?.name ?: stringResource(R.string.no_pic), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!member?.role.isNullOrBlank()) {
                Text(member!!.role, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        Text(
            if (due > 0) "$due/$total" else "$total",
            style = MaterialTheme.typography.labelLarge,
            color = if (due > 0) Tokens.status.warning else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun ReviewItemCard(item: ReviewItem, onOpen: () -> Unit, onCheck: () -> Unit, modifier: Modifier = Modifier) {
    val p = item.project
    AppCard(modifier.fillMaxWidth(), onClick = onOpen, padding = Tokens.edge) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Tokens.gapS)) {
            Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (p.priority < 4) TagPill("P${p.priority}", PriorityColors.of(p.priority))
        }
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TagPill(itemStateLabel(item), itemStateColor(item))
            Text(
                checkScheduleLine(p).orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = Tokens.gapS),
            )
        }
        val last = item.lastCheck
        Text(
            last?.let { stringResource(R.string.last_checked, Dates.dateTime(it.checkedAt)) } ?: stringResource(R.string.never_checked),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Tokens.gapS),
        )
        last?.note?.takeIf { it.isNotBlank() }?.let {
            Text("“$it”", style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        Text(
            stringResource(R.string.open_tasks_line, item.openTasks, item.overdueTasks),
            style = MaterialTheme.typography.labelMedium,
            color = if (item.overdueTasks > 0) Tokens.status.danger else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Tokens.gapS),
        )
        AppButton(
            stringResource(R.string.mark_checked), onClick = onCheck,
            kind = if (item.needsCheck) ButtonKind.PRIMARY else ButtonKind.OUTLINED, icon = Icons.Filled.Check,
            modifier = Modifier.fillMaxWidth().padding(top = Tokens.gapM),
        )
    }
}

@Composable
fun FollowUpDialog(projectName: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var note by remember { mutableStateOf("") }
    AppSheet(
        title = stringResource(R.string.record_follow_up),
        subtitle = projectName,
        onDismiss = onDismiss,
        confirm = stringResource(R.string.mark_checked),
        onConfirm = { onConfirm(note) },
    ) {
        AppTextField(note, { note = it }, placeholder = stringResource(R.string.follow_up_note), singleLine = false, minLines = 3, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun MembersScreen(onBack: () -> Unit, onOpenMember: (String) -> Unit) {
    val graph = TugaskuApp.graph(LocalContext.current)
    val repo = graph.repository
    val members by remember { repo.members() }.collectAsStateWithLifecycle(null)
    val projects by remember { repo.projects() }.collectAsStateWithLifecycle(emptyList())
    var editing by remember { mutableStateOf<MemberEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<MemberEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(R.string.members)) },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { adding = true }) { Icon(Icons.Filled.Add, stringResource(R.string.add_member)) }
        },
    ) { inner ->
        val list = members ?: return@Scaffold LoadingState(stringResource(R.string.loading_tasks), Modifier.padding(inner))
        if (list.isEmpty()) {
            EmptyState(Icons.Outlined.Groups, stringResource(R.string.add_member), stringResource(R.string.members_empty), Modifier.padding(inner))
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(inner), contentPadding = PaddingValues(bottom = 96.dp)) {
            items(list, key = { it.id }) { m ->
                val count = projects.count { it.picId == m.id }
                ListItem(
                    leadingContent = { MemberAvatar(m, size = 44.dp) },
                    headlineContent = { Text(m.name) },
                    supportingContent = {
                        Text(listOf(m.role, stringResource(R.string.member_projects, count)).filter { it.isNotBlank() }.joinToString(" · "))
                    },
                    trailingContent = { MemberMenu(onEdit = { editing = m }, onDelete = { deleting = m }) },
                    modifier = Modifier.clickable { onOpenMember(m.id) },
                )
                HorizontalDivider(Modifier.padding(start = 72.dp))
            }
        }
    }

    if (adding) MemberDialog(null, onDismiss = { adding = false }) { name, role, photo, phone ->
        adding = false
        graph.launch { repo.createMember(name, role, photo, phone) }
    }
    editing?.let { m ->
        MemberDialog(m, onDismiss = { editing = null }) { name, role, photo, phone ->
            editing = null
            graph.launch {
                if (photo != m.photo) graph.photos.delete(m.photo)
                repo.updateMember(m.id) { it.copy(name = name, role = role, photo = photo, phone = phone) }
            }
        }
    }
    deleting?.let { m ->
        ConfirmDialog(
            stringResource(R.string.delete_member_title, m.name), stringResource(R.string.delete_member_text), stringResource(R.string.delete),
            onConfirm = { deleting = null; graph.launch { repo.deleteMember(m.id) } },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun MemberMenu(onEdit: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more)) }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.edit)) }, onClick = { open = false; onEdit() })
            DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = { open = false; onDelete() })
        }
    }
}

@Composable
private fun MemberDialog(initial: MemberEntity?, onDismiss: () -> Unit, onSave: (String, String, String?, String?) -> Unit) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var role by remember { mutableStateOf(initial?.role.orEmpty()) }
    var photo by remember { mutableStateOf(initial?.photo) }
    var phone by remember { mutableStateOf(initial?.phone?.let { "+$it" }.orEmpty()) }
    val phoneOk = phone.isBlank() || Phones.toWhatsApp(phone) != null
    AppSheet(
        title = stringResource(if (initial == null) R.string.add_member else R.string.edit_member),
        onDismiss = onDismiss,
        confirm = stringResource(R.string.save),
        confirmEnabled = name.isNotBlank() && phoneOk,
        onConfirm = { onSave(name.trim(), role.trim(), photo, Phones.toWhatsApp(phone)) },
    ) {
        PhotoPicker(name, initial?.let { Color(it.color) } ?: MaterialTheme.colorScheme.primary, photo, owner = initial?.id ?: "member") { photo = it }
        AppTextField(name, { name = it }, label = stringResource(R.string.member_name), modifier = Modifier.fillMaxWidth())
        AppTextField(role, { role = it }, label = stringResource(R.string.member_role), modifier = Modifier.fillMaxWidth())
        AppTextField(
            phone, { phone = it },
            label = stringResource(R.string.member_phone),
            placeholder = "0812 3456 7890",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            status = if (phoneOk) FieldStatus.Normal else FieldStatus.Error(stringResource(R.string.member_phone_invalid)),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Tapping the avatar opens the system photo picker; the chosen image is cropped and stored at once. */
@Composable
fun PhotoPicker(name: String, color: Color, photo: String?, owner: String, size: Dp = 72.dp, onChange: (String?) -> Unit) {
    val graph = TugaskuApp.graph(LocalContext.current)
    val snackbar = LocalSnackbar.current
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) graph.launch {
            runCatching { graph.photos.save(uri, owner) }
                .onSuccess(onChange)
                .onFailure { snackbar.error(context.getString(R.string.operation_failed, it.message ?: it.javaClass.simpleName)) }
        }
    }
    val pick = { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(name.ifBlank { "?" }, color, photo, size, Modifier.clickable(onClick = pick))
        Column(Modifier.padding(start = 14.dp)) {
            Text(stringResource(R.string.change_photo), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (photo != null) AppButton(stringResource(R.string.remove_photo), onClick = { onChange(null) }, kind = ButtonKind.TEXT)
        }
    }
}

@Composable
fun MemberPickerDialog(members: List<MemberEntity>, selected: String?, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    AppSheet(title = stringResource(R.string.pic), onDismiss = onDismiss) {
        Column {
            PickRow(null, selected == null) { onPick(null) }
            members.forEach { m -> PickRow(m, selected == m.id) { onPick(m.id) } }
        }
    }
}

@Composable
private fun PickRow(member: MemberEntity?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MemberAvatar(member, size = 40.dp)
        Column(Modifier.weight(1f).padding(start = Tokens.gapM)) {
            Text(member?.name ?: stringResource(R.string.no_pic), style = MaterialTheme.typography.bodyLarge)
            if (!member?.role.isNullOrBlank()) Text(member!!.role, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun ProfileDialog(onDismiss: () -> Unit) {
    val graph = TugaskuApp.graph(LocalContext.current)
    val settings by graph.settings.settings.collectAsStateWithLifecycle(null)
    val current = settings ?: return
    var name by remember { mutableStateOf(current.userName) }
    var title by remember { mutableStateOf(current.userTitle) }
    var photo by remember { mutableStateOf(current.userPhoto) }
    AppSheet(
        title = stringResource(R.string.profile),
        onDismiss = onDismiss,
        confirm = stringResource(R.string.save),
        onConfirm = {
            onDismiss()
            graph.launch {
                if (photo != current.userPhoto) graph.photos.delete(current.userPhoto)
                graph.settings.setProfile(name, title)
                graph.settings.setUserPhoto(photo)
            }
        },
    ) {
        PhotoPicker(name, MaterialTheme.colorScheme.primary, photo, owner = "me") { photo = it }
        AppTextField(name, { name = it }, label = stringResource(R.string.profile_name), modifier = Modifier.fillMaxWidth())
        AppTextField(title, { title = it }, label = stringResource(R.string.profile_title), modifier = Modifier.fillMaxWidth())
    }
}

/** PIC as a scrolling row of faces (twenty people stay one line), then priority and the check schedule. */
@Composable
fun ProjectFollowUpDialog(project: ProjectEntity, members: List<MemberEntity>, onSave: (ProjectEntity) -> Unit, onDismiss: () -> Unit) {
    var pic by remember { mutableStateOf(project.picId) }
    var priority by remember { mutableIntStateOf(project.priority) }
    var freq by remember { mutableStateOf(project.checkFreq) }
    var sessions by remember { mutableIntStateOf(project.checkSessions.takeIf { it != 0 } ?: FollowUpSession.MORNING.bit) }
    var weekday by remember { mutableIntStateOf(if (project.checkFreq == ProjectEntity.CHECK_WEEKLY) project.checkDay ?: 1 else 1) }
    var monthDay by remember { mutableStateOf(if (project.checkFreq == ProjectEntity.CHECK_MONTHLY) "${project.checkDay ?: 1}" else "1") }
    val dayValid = monthDay.toIntOrNull()?.let { it in 1..31 } == true

    AppSheet(
        title = stringResource(R.string.follow_up_settings),
        subtitle = project.name,
        onDismiss = onDismiss,
        confirm = stringResource(R.string.save),
        confirmEnabled = freq != ProjectEntity.CHECK_MONTHLY || dayValid,
        onConfirm = {
            onSave(
                project.copy(
                    picId = pic,
                    priority = priority,
                    checkFreq = freq,
                    checkSessions = if (freq == ProjectEntity.CHECK_DAILY) sessions else 0,
                    checkDay = when (freq) {
                        ProjectEntity.CHECK_WEEKLY -> weekday
                        ProjectEntity.CHECK_MONTHLY -> monthDay.toIntOrNull()
                        else -> null
                    },
                ),
            )
        },
    ) {
        SheetSection(stringResource(R.string.pic)) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Tokens.gapS)) {
                item { FaceOption(null, pic == null) { pic = null } }
                items(members, key = { it.id }) { m -> FaceOption(m, pic == m.id) { pic = m.id } }
            }
        }
        SheetSection(stringResource(R.string.project_priority)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                (1..4).forEach { n ->
                    SegmentedButton(
                        selected = priority == n,
                        onClick = { priority = n },
                        shape = SegmentedButtonDefaults.itemShape(n - 1, 4),
                        label = { Text("P$n", color = if (priority == n) MaterialTheme.colorScheme.onSecondaryContainer else PriorityColors.of(n)) },
                    )
                }
            }
        }
        SheetSection(stringResource(R.string.check_schedule)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Tokens.gapS)) {
                listOf(
                    null to R.string.none,
                    ProjectEntity.CHECK_DAILY to R.string.freq_daily,
                    ProjectEntity.CHECK_WEEKLY to R.string.freq_weekly,
                    ProjectEntity.CHECK_MONTHLY to R.string.freq_monthly,
                ).forEach { (value, label) -> FilterChip(freq == value, { freq = value }, { Text(stringResource(label)) }, leadingIcon = selectedMark(freq == value)) }
            }
            when (freq) {
                ProjectEntity.CHECK_DAILY -> FlowRow(horizontalArrangement = Arrangement.spacedBy(Tokens.gapS)) {
                    FollowUpSession.entries.forEach { s ->
                        val on = sessions and s.bit != 0
                        FilterChip(on, {
                            val next = sessions xor s.bit
                            if (next != 0) sessions = next
                        }, { Text(sessionLabel(s)) }, leadingIcon = selectedMark(on))
                    }
                }
                ProjectEntity.CHECK_WEEKLY -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayOfWeek.entries.forEach { d -> FilterChip(weekday == d.value, { weekday = d.value }, { Text(weekdayName(d)) }) }
                }
                ProjectEntity.CHECK_MONTHLY -> AppTextField(
                    monthDay, { monthDay = it.filter(Char::isDigit).take(2) },
                    label = stringResource(R.string.check_day_of_month),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
fun FaceOption(member: MemberEntity?, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.width(64.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val ring = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
        Box(Modifier.border(2.dp, ring, CircleShape).padding(3.dp)) { MemberAvatar(member, size = 44.dp) }
        Text(
            member?.name?.substringBefore(' ') ?: stringResource(R.string.no_pic),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

private fun selectedMark(selected: Boolean): (@Composable () -> Unit)? =
    if (selected) ({ Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) }) else null

@Composable
fun FollowUpRow(entry: FollowUpEntity, onDelete: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val session = FollowUpSession.fromBit(entry.session)
                Text(
                    listOfNotNull(Dates.dateTime(entry.checkedAt), session?.let { sessionLabel(it) }).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (entry.note.isNotBlank()) Text(entry.note, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            }
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
