package id.tugasku.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import id.tugasku.TugaskuApp
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra(EXTRA_REMINDER_ID) ?: return
        val graph = TugaskuApp.graph(context)
        val pending = goAsync()
        graph.scope.launch {
            try {
                when (intent.action) {
                    ACTION_FIRE -> fire(context, reminderId)
                    ACTION_DONE -> {
                        Notifications.cancel(context, reminderId)
                        graph.repository.reminderOnce(reminderId)?.let { graph.repository.setCompleted(it.taskId, true) }
                    }
                    ACTION_SNOOZE_10 -> {
                        Notifications.cancel(context, reminderId)
                        graph.repository.snooze(reminderId, System.currentTimeMillis() + 10 * 60_000L)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun fire(context: Context, reminderId: String) {
        val repo = TugaskuApp.graph(context).repository
        val reminder = repo.reminderOnce(reminderId) ?: return
        val task = repo.taskOnce(reminder.taskId) ?: return
        if (reminder.meta.deletedAt != null || task.completedAt != null || task.meta.deletedAt != null) return
        Notifications.showReminder(context, reminder, task)
        repo.markFired(reminderId, System.currentTimeMillis())
    }

    companion object {
        const val ACTION_FIRE = "id.tugasku.REMINDER_FIRE"
        const val ACTION_DONE = "id.tugasku.REMINDER_DONE"
        const val ACTION_SNOOZE_10 = "id.tugasku.REMINDER_SNOOZE_10"
        const val EXTRA_REMINDER_ID = "reminder_id"
    }
}

/** Alarms do not survive reboots, clock changes or app updates, so all of them are rebuilt from the database. */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val graph = TugaskuApp.graph(context)
        val pending = goAsync()
        graph.scope.launch {
            try {
                graph.scheduler.rescheduleAll()
                graph.reviewAlarms.reschedule()
                graph.refreshWidgets()
            } finally {
                pending.finish()
            }
        }
    }
}
