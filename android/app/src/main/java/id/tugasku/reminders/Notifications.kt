package id.tugasku.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import id.tugasku.MainActivity
import id.tugasku.R
import id.tugasku.capture.SnoozeActivity
import id.tugasku.data.db.ReminderEntity
import id.tugasku.data.db.TaskEntity

object Notifications {
    const val CHANNEL_REMINDERS = "reminders"

    fun createChannels(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_REMINDERS,
            context.getString(R.string.channel_reminders),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply { description = context.getString(R.string.channel_reminders_desc) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun notificationId(reminderId: String) = reminderId.hashCode()

    fun canPost(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun showReminder(context: Context, reminder: ReminderEntity, task: TaskEntity) {
        if (!canPost(context)) return
        val open = PendingIntent.getActivity(
            context, notificationId(reminder.id),
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_TASK_ID, task.id)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val snoozeMore = PendingIntent.getActivity(
            context, notificationId(reminder.id) + 1,
            Intent(context, SnoozeActivity::class.java)
                .setData(Uri.parse("tugasku://snooze/${reminder.id}"))
                .putExtra(ReminderReceiver.EXTRA_REMINDER_ID, reminder.id)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_HISTORY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(task.title)
            .setContentText(task.notes.lineSequence().firstOrNull { it.isNotBlank() } ?: context.getString(R.string.reminder_default_text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.action_done), action(context, reminder.id, ReminderReceiver.ACTION_DONE, 2))
            .addAction(0, context.getString(R.string.action_snooze_10), action(context, reminder.id, ReminderReceiver.ACTION_SNOOZE_10, 3))
            .addAction(0, context.getString(R.string.action_snooze_more), snoozeMore)
            .build()
        NotificationManagerCompat.from(context).notify(notificationId(reminder.id), notification)
    }

    private fun action(context: Context, reminderId: String, action: String, offset: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, notificationId(reminderId) + offset,
            Intent(context, ReminderReceiver::class.java)
                .setAction(action)
                .setData(Uri.parse("tugasku://reminder/$reminderId"))
                .putExtra(ReminderReceiver.EXTRA_REMINDER_ID, reminderId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun cancel(context: Context, reminderId: String) {
        NotificationManagerCompat.from(context).cancel(notificationId(reminderId))
    }
}
