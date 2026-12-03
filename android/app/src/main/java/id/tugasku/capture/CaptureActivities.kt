@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package id.tugasku.capture

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.tugasku.R
import id.tugasku.TugaskuApp
import id.tugasku.data.AppSettings
import id.tugasku.domain.parser.QuickAddParser
import id.tugasku.reminders.Notifications
import id.tugasku.reminders.ReminderReceiver
import id.tugasku.ui.components.ProjectDialog
import id.tugasku.ui.components.QuickAddSheet
import id.tugasku.ui.theme.TugaskuTheme
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.rememberCoroutineScope
import id.tugasku.ui.components.AppButton
import id.tugasku.ui.components.ButtonKind
import id.tugasku.ui.components.rememberHaptics
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Opened from the Quick Add widget and the launcher shortcut; floats over the home screen. */
class QuickAddActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(id.tugasku.core.AppLocale.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = TugaskuApp.graph(this)
        setContent {
            val settings by graph.settings.settings.collectAsStateWithLifecycle(AppSettings())
            TugaskuTheme(settings) {
                QuickAddSheet(
                    repository = graph.repository,
                    defaultProjectId = null,
                    onDismiss = { finish() },
                    onSubmit = { parsed ->
                        graph.launch { graph.repository.createFromParsed(parsed) }
                    },
                )
            }
        }
    }
}

/** Receives text shared from WhatsApp or any other app and turns it into one or many tasks. */
class ShareActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(id.tugasku.core.AppLocale.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = sharedText(intent)
        if (text.isBlank()) {
            finish()
            return
        }
        val graph = TugaskuApp.graph(this)
        setContent {
            val settings by graph.settings.settings.collectAsStateWithLifecycle(AppSettings())
            TugaskuTheme(settings) {
                ShareSheet(text, onDone = { count ->
                    if (count > 0) {
                        Toast.makeText(this, resources.getQuantityString(R.plurals.tasks_saved, count, count), Toast.LENGTH_SHORT).show()
                    }
                    finish()
                })
            }
        }
    }

    private fun sharedText(intent: Intent?): String {
        if (intent == null) return ""
        val parts = mutableListOf<String>()
        intent.getStringExtra(Intent.EXTRA_SUBJECT)?.takeIf { it.isNotBlank() }?.let(parts::add)
        when (intent.action) {
            Intent.ACTION_SEND -> intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.let(parts::add)
            Intent.ACTION_SEND_MULTIPLE -> intent.getCharSequenceArrayListExtra(Intent.EXTRA_TEXT)?.forEach { parts.add(it.toString()) }
        }
        return parts.joinToString("\n").trim()
    }
}

private enum class DateChoice { NONE, TODAY, TOMORROW }

@Composable
private fun ShareSheet(text: String, onDone: (Int) -> Unit) {
    val graph = TugaskuApp.graph(androidx.compose.ui.platform.LocalContext.current)
    val repo = graph.repository
    val lines = remember(text) { text.lines().map { it.trim().removePrefix("- ").removePrefix("* ").trim() }.filter { it.isNotEmpty() } }
    var perLine by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf(DateChoice.NONE) }
    var projectId by remember { mutableStateOf<String?>(null) }
    var sectionId by remember { mutableStateOf<String?>(null) }
    var pickProject by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val projects by remember { repo.projects() }.collectAsStateWithLifecycle(emptyList())
    val sections by remember { repo.allSections() }.collectAsStateWithLifecycle(emptyList())
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = { onDone(0) }, sheetState = sheet) {
        Column(Modifier.padding(horizontal = 16.dp).navigationBarsPadding().imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.share_title), style = MaterialTheme.typography.titleMedium)
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().heightIn(max = 160.dp).verticalScroll(rememberScrollState()),
            )
            if (lines.size > 1) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(!perLine, { perLine = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text(stringResource(R.string.share_one_task)) }
                    SegmentedButton(perLine, { perLine = true }, SegmentedButtonDefaults.itemShape(1, 2)) {
                        Text(stringResource(R.string.share_per_line, lines.size))
                    }
                }
            }
            ListItem(
                overlineContent = { Text(stringResource(R.string.project)) },
                headlineContent = { Text(projects.firstOrNull { it.id == projectId }?.name ?: stringResource(R.string.inbox)) },
                modifier = Modifier.clickable { pickProject = true },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(date == DateChoice.NONE, { date = DateChoice.NONE }, { Text(stringResource(R.string.no_date)) })
                FilterChip(date == DateChoice.TODAY, { date = DateChoice.TODAY }, { Text(stringResource(R.string.today)) })
                FilterChip(date == DateChoice.TOMORROW, { date = DateChoice.TOMORROW }, { Text(stringResource(R.string.tomorrow)) })
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.End) {
                AppButton(stringResource(R.string.cancel), onClick = { onDone(0) }, kind = ButtonKind.TEXT, enabled = !saving)
                Spacer(Modifier.width(8.dp))
                AppButton(
                    text = stringResource(if (saving) R.string.share_saving else R.string.save),
                    loading = saving,
                    icon = Icons.Filled.Check,
                    onClick = {
                    saving = true
                    val today = LocalDate.now()
                    val fallbackDate = when (date) {
                        DateChoice.NONE -> null
                        DateChoice.TODAY -> today
                        DateChoice.TOMORROW -> today.plusDays(1)
                    }
                    val items = if (perLine) lines else listOf(lines.firstOrNull() ?: text)
                    val notes = if (perLine) "" else text
                    val pid = projectId
                    val sid = sectionId
                    scope.launch {
                        for (line in items) {
                            val parsed = QuickAddParser.parse(line.take(500), today)
                            repo.createFromParsed(parsed, pid, sid, fallbackDate, createMissingProject = false, notes = notes)
                        }
                        haptics.confirm()
                        onDone(items.size)
                    }
                })
            }
        }
    }
    if (pickProject) {
        ProjectDialog(projects, sections, onPick = { p, s -> projectId = p; sectionId = s; pickProject = false }, onDismiss = { pickProject = false })
    }
}

/** "Snooze…" from a reminder notification: 1 hour, this evening or tomorrow morning. */
class SnoozeActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(id.tugasku.core.AppLocale.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val reminderId = intent.getStringExtra(ReminderReceiver.EXTRA_REMINDER_ID) ?: return finish()
        val graph = TugaskuApp.graph(this)
        setContent {
            val settings by graph.settings.settings.collectAsStateWithLifecycle(AppSettings())
            TugaskuTheme(settings) {
                val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                var chosen by remember { mutableIntStateOf(-1) }
                ModalBottomSheet(onDismissRequest = { finish() }, sheetState = sheet) {
                    Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
                        Text(stringResource(R.string.snooze_until), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
                        val now = System.currentTimeMillis()
                        val zone = ZoneId.systemDefault()
                        val today = LocalDate.now()
                        val options = listOf(
                            stringResource(R.string.snooze_1h) to now + 3_600_000L,
                            stringResource(R.string.snooze_3h) to now + 3 * 3_600_000L,
                            stringResource(R.string.snooze_tonight) to today.atTime(LocalTime.of(19, 0)).atZone(zone).toInstant().toEpochMilli(),
                            stringResource(R.string.snooze_tomorrow) to today.plusDays(1).atTime(LocalTime.of(8, 0)).atZone(zone).toInstant().toEpochMilli(),
                        ).filter { it.second > now }
                        options.forEachIndexed { i, (label, at) ->
                            ListItem(
                                headlineContent = { Text(label) },
                                modifier = Modifier.clickable(enabled = chosen < 0) {
                                    chosen = i
                                    Notifications.cancel(this@SnoozeActivity, reminderId)
                                    graph.launch { graph.repository.snooze(reminderId, at) }
                                    finish()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
