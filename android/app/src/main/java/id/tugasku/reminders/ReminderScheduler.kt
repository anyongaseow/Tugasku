package id.tugasku.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import id.tugasku.MainActivity
import id.tugasku.core.Dates
import id.tugasku.data.Repository
import id.tugasku.data.SettingsStore
import id.tugasku.data.db.ReminderEntity
import id.tugasku.data.db.TaskEntity
import java.time.LocalTime
import java.time.ZoneId

/**
 * Mirrors the reminders table into AlarmManager. Every call is idempotent: the PendingIntent is
 * keyed by reminder id, so rescheduling replaces rather than duplicates.
 */
class ReminderScheduler(
    private val context: Context,
    private val repository: Repository,
    private val settings: SettingsStore,
) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    suspend fun rescheduleAll() {
        for (reminder in repository.activeReminders()) {
            val task = repository.taskOnce(reminder.taskId) ?: continue
            schedule(reminder, task)
        }
    }

    suspend fun rescheduleTask(taskId: String) {
        val task = repository.taskOnce(taskId)
        for (reminder in repository.remindersIncludingRemoved(taskId)) {
            if (task == null || task.completedAt != null || task.meta.deletedAt != null || reminder.meta.deletedAt != null) {
                cancel(reminder.id)
            } else {
                schedule(reminder, task)
            }
        }
    }

    private suspend fun schedule(reminder: ReminderEntity, task: TaskEntity) {
        val trigger = triggerAt(reminder, task)
        if (trigger == null || trigger <= System.currentTimeMillis() || (reminder.firedAt != null && reminder.firedAt >= trigger)) {
            cancel(reminder.id)
            return
        }
        val operation = alarmIntent(reminder.id)
        when {
            settings.current().alarmStyle -> {
                val show = PendingIntent.getActivity(
                    context, reminder.id.hashCode(),
                    Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_TASK_ID, task.id),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                alarms.setAlarmClock(AlarmManager.AlarmClockInfo(trigger, show), operation)
            }
            canScheduleExact() -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, operation)
            else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, operation)
        }
    }

    fun cancel(reminderId: String) {
        alarms.cancel(alarmIntent(reminderId))
    }

    private fun alarmIntent(reminderId: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_FIRE)
            .setData(Uri.parse("tugasku://reminder/$reminderId"))
            .putExtra(ReminderReceiver.EXTRA_REMINDER_ID, reminderId)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        /** Untimed tasks anchor relative reminders at 09:00 on their start date, or else their deadline. */
        val DEFAULT_TIME: LocalTime = LocalTime.of(9, 0)

        fun triggerAt(reminder: ReminderEntity, task: TaskEntity): Long? {
            reminder.snoozedUntil?.let { return it }
            if (reminder.kind == ReminderEntity.ABSOLUTE) return reminder.atMillis
            val date = Dates.parseDate(task.startDate) ?: Dates.parseDate(task.deadline) ?: return null
            val time = Dates.parseTime(task.startTime) ?: DEFAULT_TIME
            val zone = runCatching { ZoneId.of(task.tz) }.getOrDefault(ZoneId.systemDefault())
            return Dates.toMillis(date, time, zone) - (reminder.offsetMinutes ?: 0) * 60_000L
        }
    }
}
