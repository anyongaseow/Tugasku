package id.tugasku.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import id.tugasku.R
import id.tugasku.core.Dates
import id.tugasku.data.Repository
import id.tugasku.data.db.TaskEntity
import id.tugasku.ui.components.AppButton
import id.tugasku.ui.components.AppSheet
import id.tugasku.ui.components.AppTextField
import id.tugasku.ui.components.ButtonKind
import id.tugasku.ui.components.statusLabel

/**
 * Builds a WhatsApp-ready message for one or more tasks. *text* is bold in WhatsApp, and the
 * dates are written out in full because the employee reads them later, when "tomorrow" is wrong.
 */
class TaskMessage(private val context: Context, private val repo: Repository) {

    suspend fun build(ids: List<String>): ShareMessage? {
        val tasks = ids.mapNotNull { repo.taskOnce(it) }
        if (tasks.isEmpty()) return null
        val members = repo.membersOnce().associateBy { it.id }
        val member = tasks.map { it.assigneeId }.distinct().singleOrNull()?.let { members[it] }
        val name = member?.name?.substringBefore(' ')

        val out = StringBuilder()
        out.appendLine(name?.let { s(R.string.share_greeting_named, it) } ?: s(R.string.share_greeting))
        if (tasks.size == 1) {
            out.appendLine(s(R.string.share_intro_one)).appendLine()
            single(out, tasks[0])
        } else {
            out.appendLine(s(R.string.share_intro_many, tasks.size)).appendLine()
            tasks.forEachIndexed { i, t ->
                out.appendLine("${i + 1}. *${t.title}*")
                facts(t).forEach { out.appendLine("    $it") }
                out.appendLine()
            }
        }
        out.append(s(R.string.share_closing))
        return ShareMessage(out.toString(), member?.phone?.let { name to it })
    }

    private suspend fun single(out: StringBuilder, t: TaskEntity) {
        out.appendLine("*${t.title}*")
        facts(t).forEach { out.appendLine(it) }
        val steps = repo.subtasksOnce(t.id)
        if (steps.isNotEmpty()) {
            out.appendLine().appendLine("*${s(R.string.share_steps)}*")
            steps.forEachIndexed { i, st ->
                out.appendLine("${i + 1}. ${st.title}" + if (st.completedAt != null) " ${s(R.string.share_done_suffix)}" else "")
            }
        }
        val checks = repo.checklistOnce(t.id)
        if (checks.isNotEmpty()) {
            out.appendLine().appendLine("*${s(R.string.share_checklist)}*")
            checks.forEach { out.appendLine((if (it.done) "☑ " else "☐ ") + it.text) }
        }
        if (t.notes.isNotBlank()) {
            out.appendLine().appendLine("*${s(R.string.share_notes)}*").appendLine(t.notes.trim())
        }
        out.appendLine()
    }

    private suspend fun facts(t: TaskEntity): List<String> = buildList {
        t.projectId?.let { repo.projectOnce(it) }?.let { add(s(R.string.share_project, it.name)) }
        Dates.parseDate(t.deadline)?.let { add(s(R.string.share_deadline, Dates.longDate(it))) }
        Dates.parseDate(t.startDate)?.let { d -> add(s(R.string.share_schedule, Dates.longDate(d) + (t.startTime?.let { ", $it" } ?: ""))) }
        when (t.priority) {
            1 -> s(R.string.share_p1)
            2 -> s(R.string.share_p2)
            3 -> s(R.string.share_p3)
            else -> null
        }?.let { add(s(R.string.share_priority, it)) }
        add(s(R.string.share_status, s(statusLabel(t.effectiveStatus))))
    }

    private fun s(id: Int, vararg args: Any) = context.getString(id, *args)
}

/** [to] is the assignee's first name and WhatsApp number, when every task has the same one. */
data class ShareMessage(val text: String, val to: Pair<String?, String>? = null)

private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

/**
 * With a [phone] the chat with that number opens directly; without one WhatsApp shows its contact
 * picker. Tries WhatsApp, then WhatsApp Business, then hands off to the browser or share sheet.
 */
fun sendToWhatsApp(context: Context, text: String, phone: String? = null) {
    val intent = phone?.let { Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$it?text=" + Uri.encode(text))) } ?: textIntent(text)
    for (pkg in WHATSAPP_PACKAGES) {
        try {
            context.startActivity(Intent(intent).setPackage(pkg))
            return
        } catch (_: ActivityNotFoundException) {
        }
    }
    if (phone != null) {
        try {
            context.startActivity(intent)
            return
        } catch (_: ActivityNotFoundException) {
        }
    }
    shareElsewhere(context, text)
}

fun shareElsewhere(context: Context, text: String) {
    context.startActivity(Intent.createChooser(textIntent(text), null))
}

private fun textIntent(text: String) = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)

/** Preview of the message; the user can edit it before it leaves the app. */
@Composable
fun ShareTaskSheet(message: ShareMessage, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val initial = message.text
    var text by remember(initial) { mutableStateOf(initial) }
    val to = message.to
    val who = to?.first ?: to?.second?.let { "+$it" }
    AppSheet(
        title = stringResource(R.string.share_sheet_title),
        subtitle = if (who != null) stringResource(R.string.share_sheet_hint_direct, who) else stringResource(R.string.share_sheet_hint),
        onDismiss = onDismiss,
        confirm = if (who != null) stringResource(R.string.share_send_to, who) else stringResource(R.string.share_send_whatsapp),
        confirmEnabled = text.isNotBlank(),
        onConfirm = { sendToWhatsApp(context, text, to?.second); onDismiss() },
        keepOpen = text != initial,
    ) {
        AppTextField(text, { text = it }, singleLine = false, minLines = 8, modifier = Modifier.fillMaxWidth())
        AppButton(
            stringResource(R.string.share_other_apps),
            onClick = { shareElsewhere(context, text); onDismiss() },
            kind = ButtonKind.TEXT,
            icon = Icons.AutoMirrored.Outlined.Send,
        )
    }
}
