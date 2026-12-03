@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package id.tugasku.ui.screens

import android.Manifest
import id.tugasku.core.AppLanguage
import id.tugasku.core.AppLocale
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import id.tugasku.R
import id.tugasku.TugaskuApp
import id.tugasku.core.Dates
import id.tugasku.data.AppSettings
import id.tugasku.data.ThemeMode
import id.tugasku.reminders.Notifications
import id.tugasku.ui.components.LocalSnackbar
import id.tugasku.ui.components.REMINDER_OFFSETS
import id.tugasku.ui.components.SectionHeader
import id.tugasku.ui.components.Avatar
import id.tugasku.ui.components.TimeDialog
import id.tugasku.domain.followup.FollowUpSession
import id.tugasku.ui.components.offsetLabel
import java.io.File
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.graphics.graphicsLayer
import id.tugasku.ui.components.error
import id.tugasku.ui.components.rememberHaptics
import id.tugasku.ui.components.success
import id.tugasku.ui.theme.Tokens
import kotlinx.coroutines.delay
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.draw.clip
import id.tugasku.ui.components.AppButton
import id.tugasku.ui.components.ButtonKind
import java.time.LocalDate

@Composable
fun SettingsScreen(onBack: () -> Unit, onHealth: () -> Unit) {
    val context = LocalContext.current
    val graph = TugaskuApp.graph(context)
    val settings by graph.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val snackbar = LocalSnackbar.current
    var reminderDialog by remember { mutableStateOf(false) }
    var restoreDialog by remember { mutableStateOf(false) }
    var sessionDialog by remember { mutableStateOf<FollowUpSession?>(null) }
    var profileDialog by remember { mutableStateOf(false) }

    var busy by remember { mutableStateOf<String?>(null) }
    var lastDone by remember { mutableStateOf<String?>(null) }
    val haptics = rememberHaptics()

    /** Runs a data action with a spinner on its row, then reports success (green) or failure (red). */
    fun report(key: String, block: suspend () -> String) {
        busy = key
        graph.launch {
            runCatching { block() }
                .onSuccess { message ->
                    busy = null
                    lastDone = key
                    haptics.confirm()
                    snackbar.success(message)
                }
                .onFailure {
                    busy = null
                    haptics.reject()
                    snackbar.error(context.getString(R.string.operation_failed, it.message ?: it.javaClass.simpleName))
                }
        }
    }
    LaunchedEffect(lastDone) {
        if (lastDone != null) {
            delay(2000)
            lastDone = null
        }
    }

    val stamp = LocalDate.now().toString()
    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { report("exportJson") { graph.backup.exportJson(it); context.getString(R.string.export_done) } }
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { report("exportCsv") { graph.backup.exportCsv(it); context.getString(R.string.export_done) } }
    }
    val exportIcs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/calendar")) { uri ->
        uri?.let { report("exportIcs") { graph.backup.exportIcs(it); context.getString(R.string.export_done) } }
    }
    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { report("importJson") { context.getString(R.string.import_done, graph.backup.importJson(it).tasks) } }
    }
    val importCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { report("importCsv") { context.getString(R.string.import_done, graph.backup.importCsv(it).tasks) } }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            ListItem(
                leadingContent = { Avatar(settings.userName, MaterialTheme.colorScheme.primary, settings.userPhoto, 48.dp) },
                headlineContent = { Text(settings.userName.ifBlank { stringResource(R.string.profile) }) },
                supportingContent = { Text(settings.userTitle.ifBlank { stringResource(R.string.profile_desc) }) },
                modifier = Modifier.clickable { profileDialog = true },
            )
            HorizontalDivider()
            SectionHeader(stringResource(R.string.appearance))
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.theme == mode,
                        onClick = { graph.launch { graph.settings.setTheme(mode) } },
                        label = {
                            Text(stringResource(when (mode) { ThemeMode.SYSTEM -> R.string.theme_system; ThemeMode.LIGHT -> R.string.theme_light; ThemeMode.DARK -> R.string.theme_dark }))
                        },
                    )
                }
            }
            SectionHeader(stringResource(R.string.language))
            val language = remember { AppLocale.current(context) }
            Row(Modifier.padding(horizontal = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = language == lang,
                        onClick = { if (lang != language) (context as? android.app.Activity)?.let { AppLocale.set(it, lang) } },
                        // Language names stay in their own language so they are findable from either one.
                        label = { Text(when (lang) { AppLanguage.SYSTEM -> stringResource(R.string.language_system); AppLanguage.INDONESIAN -> "Bahasa Indonesia"; AppLanguage.ENGLISH -> "English" }) },
                    )
                }
            }

            HorizontalDivider()
            SectionHeader(stringResource(R.string.reminders))
            ListItem(
                headlineContent = { Text(stringResource(R.string.reminder_health)) },
                supportingContent = { Text(stringResource(R.string.reminder_health_desc)) },
                modifier = Modifier.clickable(onClick = onHealth),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.default_reminder)) },
                supportingContent = {
                    Text(if (settings.defaultReminderOffset < 0) stringResource(R.string.none) else offsetLabel(settings.defaultReminderOffset))
                },
                modifier = Modifier.clickable { reminderDialog = true },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.alarm_style)) },
                supportingContent = { Text(stringResource(R.string.alarm_style_desc)) },
                trailingContent = {
                    Switch(settings.alarmStyle, { on ->
                        graph.launch {
                            graph.settings.setAlarmStyle(on)
                            graph.scheduler.rescheduleAll()
                        }
                    })
                },
            )

            HorizontalDivider()
            SectionHeader(stringResource(R.string.review_settings))
            ListItem(
                headlineContent = { Text(stringResource(R.string.review_reminders)) },
                supportingContent = { Text(stringResource(R.string.review_reminders_desc)) },
                trailingContent = {
                    Switch(settings.reviewReminders, { on ->
                        graph.launch {
                            graph.settings.setReviewReminders(on)
                            graph.reviewAlarms.reschedule()
                        }
                    })
                },
            )
            FollowUpSession.entries.forEach { session ->
                ListItem(
                    headlineContent = { Text(sessionLabel(session)) },
                    trailingContent = { Text(settings.sessionTimes.of(session).toString(), style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.clickable { sessionDialog = session },
                )
            }

            HorizontalDivider()
            SectionHeader(stringResource(R.string.backup_and_data))
            ListItem(
                headlineContent = { Text(stringResource(R.string.auto_backup)) },
                supportingContent = {
                    Text(
                        if (settings.lastBackupAt > 0) stringResource(R.string.last_backup, Dates.dateTime(settings.lastBackupAt))
                        else stringResource(R.string.auto_backup_desc),
                    )
                },
                trailingContent = { Switch(settings.autoBackup, { on -> graph.launch { graph.settings.setAutoBackup(on) } }) },
            )
            val row = @Composable { key: String, title: Int, desc: Int?, onClick: () -> Unit ->
                ActionRow(stringResource(title), desc?.let { stringResource(it) }, busy == key, lastDone == key, busy == null, onClick)
            }
            row("backup", R.string.backup_now, null) { report("backup") { graph.backup.writeLocalBackup(); context.getString(R.string.backup_done) } }
            row("restore", R.string.restore_local, null) { restoreDialog = true }
            row("exportJson", R.string.export_json, R.string.export_json_desc) { exportJson.launch("tugasku-$stamp.json") }
            row("importJson", R.string.import_json, null) { importJson.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
            row("exportCsv", R.string.export_csv, null) { exportCsv.launch("tugasku-$stamp.csv") }
            row("importCsv", R.string.import_csv, R.string.import_csv_desc) {
                importCsv.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/octet-stream"))
            }
            row("exportIcs", R.string.export_ics, null) { exportIcs.launch("tugasku-$stamp.ics") }

            HorizontalDivider()
            SectionHeader(stringResource(R.string.about))
            ListItem(
                headlineContent = { Text(stringResource(R.string.app_name)) },
                supportingContent = { Text(stringResource(R.string.about_desc)) },
            )
        }
    }

    if (reminderDialog) {
        var choice by remember { mutableIntStateOf(settings.defaultReminderOffset) }
        AlertDialog(
            onDismissRequest = { reminderDialog = false },
            title = { Text(stringResource(R.string.default_reminder)) },
            text = {
                Column {
                    (listOf(-1) + REMINDER_OFFSETS).forEach { m ->
                        Row(Modifier.fillMaxWidth().clickable { choice = m }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(choice == m, { choice = m })
                            Text(if (m < 0) stringResource(R.string.none) else offsetLabel(m))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { reminderDialog = false; graph.launch { graph.settings.setDefaultReminder(choice) } }) { Text(stringResource(R.string.ok)) }
            },
        )
    }
    if (profileDialog) ProfileDialog { profileDialog = false }
    sessionDialog?.let { session ->
        TimeDialog(settings.sessionTimes.of(session), onDismiss = { sessionDialog = null }, onPick = { time ->
            sessionDialog = null
            if (time != null) graph.launch {
                graph.settings.setSessionMinute(session, time.hour * 60 + time.minute)
                graph.reviewAlarms.reschedule()
            }
        })
    }
    if (restoreDialog) {
        val files = remember { graph.backup.localBackups() }
        var pick by remember { mutableStateOf<File?>(null) }
        AlertDialog(
            onDismissRequest = { restoreDialog = false },
            title = { Text(stringResource(R.string.restore_local)) },
            text = {
                Column {
                    if (files.isEmpty()) Text(stringResource(R.string.no_local_backups))
                    files.forEach { f ->
                        Row(Modifier.fillMaxWidth().clickable { pick = f }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(pick == f, { pick = f })
                            Text(f.nameWithoutExtension.removePrefix("tugasku-"))
                        }
                    }
                    Text(stringResource(R.string.restore_note), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = {
                TextButton(enabled = pick != null, onClick = {
                    val f = pick ?: return@TextButton
                    restoreDialog = false
                    report("restore") { context.getString(R.string.import_done, graph.backup.restoreLocal(f).tasks) }
                }) { Text(stringResource(R.string.restore)) }
            },
            dismissButton = { TextButton(onClick = { restoreDialog = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

data class HealthState(val notifications: Boolean, val exactAlarms: Boolean, val batteryUnrestricted: Boolean)

fun readHealth(context: Context): HealthState {
    val power = context.getSystemService(PowerManager::class.java)
    return HealthState(
        notifications = Notifications.canPost(context),
        exactAlarms = TugaskuApp.graph(context).scheduler.canScheduleExact(),
        batteryUnrestricted = power.isIgnoringBatteryOptimizations(context.packageName),
    )
}

/** Brand groups as sold in Indonesia; each kills background apps in its own way. */
private enum class Oem { XIAOMI, TRANSSION, OPPO, VIVO, SAMSUNG, OTHER }

private fun currentOem(): Oem {
    val m = (Build.MANUFACTURER + " " + Build.BRAND).lowercase()
    return when {
        listOf("xiaomi", "redmi", "poco").any { it in m } -> Oem.XIAOMI
        listOf("infinix", "tecno", "itel", "transsion").any { it in m } -> Oem.TRANSSION
        listOf("oppo", "realme", "oneplus").any { it in m } -> Oem.OPPO
        "vivo" in m || "iqoo" in m -> Oem.VIVO
        "samsung" in m -> Oem.SAMSUNG
        else -> Oem.OTHER
    }
}

private fun openFirst(context: Context, intents: List<Intent>) {
    for (intent in intents) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }
}

private fun appDetails(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

private fun autostartIntents(context: Context, oem: Oem): List<Intent> {
    val component = { pkg: String, cls: String -> Intent().setComponent(ComponentName(pkg, cls)) }
    val vendor = when (oem) {
        Oem.XIAOMI -> listOf(component("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"))
        Oem.TRANSSION -> listOf(
            component("com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity"),
            component("com.transsion.phonemanager", "com.itel.autobootmanager.activity.AutoBootMgrActivity"),
        )
        Oem.OPPO -> listOf(
            component("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            component("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
            component("com.oplus.safecenter", "com.oplus.safecenter.startupapp.StartupAppListActivity"),
        )
        Oem.VIVO -> listOf(
            component("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            component("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
        )
        Oem.SAMSUNG -> listOf(component("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"))
        Oem.OTHER -> emptyList()
    }
    return vendor + appDetails(context)
}

@Composable
fun ReminderHealthScreen(onBack: () -> Unit, onboarding: Boolean = false) {
    val context = LocalContext.current
    val graph = TugaskuApp.graph(context)
    var health by remember { mutableStateOf(readHealth(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            health = readHealth(context)
            graph.scheduler.rescheduleAll()
        }
    }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { health = readHealth(context) }
    val oem = remember { currentOem() }
    val oemText = when (oem) {
        Oem.XIAOMI -> R.string.oem_xiaomi
        Oem.TRANSSION -> R.string.oem_transsion
        Oem.OPPO -> R.string.oem_oppo
        Oem.VIVO -> R.string.oem_vivo
        Oem.SAMSUNG -> R.string.oem_samsung
        Oem.OTHER -> R.string.oem_other
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (onboarding) R.string.welcome_title else R.string.reminder_health)) },
                navigationIcon = {
                    if (!onboarding) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
            )
        },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(if (onboarding) R.string.welcome_body else R.string.reminder_health_intro), style = MaterialTheme.typography.bodyLarge)
            HealthItem(
                ok = health.notifications,
                critical = true,
                title = stringResource(R.string.health_notifications),
                body = stringResource(R.string.health_notifications_desc),
                action = stringResource(R.string.allow),
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openFirst(context, listOf(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName), appDetails(context)))
                }
            }
            HealthItem(
                ok = health.exactAlarms,
                title = stringResource(R.string.health_exact),
                body = stringResource(R.string.health_exact_desc),
                action = stringResource(R.string.allow),
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    openFirst(context, listOf(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")), appDetails(context)))
                }
            }
            HealthItem(
                ok = health.batteryUnrestricted,
                title = stringResource(R.string.health_battery),
                body = stringResource(R.string.health_battery_desc),
                action = stringResource(R.string.open_settings),
            ) {
                openFirst(context, listOf(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), appDetails(context)))
            }
            Text(stringResource(R.string.oem_title, Build.MANUFACTURER.replaceFirstChar { it.uppercase() }), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(oemText), style = MaterialTheme.typography.bodyMedium)
            AppButton(stringResource(R.string.open_autostart), onClick = { openFirst(context, autostartIntents(context, oem)) }, kind = ButtonKind.OUTLINED)
            if (onboarding) {
                AppButton(
                    stringResource(R.string.start_using),
                    onClick = { graph.launch { graph.settings.setOnboardingDone() }; onBack() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** A settings action row: spinner while running, a green tick for two seconds after it succeeds. */
@Composable
private fun ActionRow(title: String, desc: String?, running: Boolean, done: Boolean, enabled: Boolean, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = desc?.let { { Text(it) } },
        trailingContent = {
            AnimatedContent(targetState = running to done, label = "rowState") { (r, d) ->
                when {
                    r -> CircularProgressIndicator(Modifier.size(Tokens.iconBody), strokeWidth = 2.dp)
                    d -> Icon(Icons.Filled.CheckCircle, null, tint = Tokens.status.success, modifier = Modifier.size(Tokens.iconBody))
                    else -> Spacer(Modifier.size(Tokens.iconBody))
                }
            }
        },
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick).graphicsLayer { alpha = if (enabled || running) 1f else 0.5f },
    )
}

/**
 * Green when fine. When not: red if reminders cannot work at all ([critical]), amber if they work
 * but may arrive late. The row tints to match and the icon pops when the state flips.
 */
@Composable
private fun HealthItem(ok: Boolean, title: String, body: String, action: String, critical: Boolean = false, onFix: () -> Unit) {
    val s = Tokens.status
    val tint = when {
        ok -> s.success
        critical -> s.danger
        else -> s.warning
    }
    val bg by animateColorAsState(
        when {
            ok -> MaterialTheme.colorScheme.surface
            critical -> s.dangerContainer
            else -> s.warningContainer
        },
        label = "healthBg",
    )
    ListItem(
        colors = ListItemDefaults.colors(containerColor = bg),
        modifier = Modifier.clip(RoundedCornerShape(12.dp)),
        leadingContent = {
            AnimatedContent(ok, transitionSpec = { scaleIn(spring(0.4f)) togetherWith scaleOut() }, label = "healthIcon") { good ->
                Icon(
                    when {
                        good -> Icons.Filled.CheckCircle
                        critical -> Icons.Filled.Error
                        else -> Icons.Filled.Warning
                    },
                    stringResource(if (good) R.string.status_ok else R.string.status_needs_action),
                    tint = tint,
                    modifier = Modifier.size(Tokens.iconBody),
                )
            }
        },
        headlineContent = { Text(title) },
        supportingContent = { Text(body) },
        trailingContent = if (ok) null else ({
            AppButton(action, onClick = onFix, kind = if (critical) ButtonKind.PRIMARY else ButtonKind.TONAL)
        }),
    )
}
