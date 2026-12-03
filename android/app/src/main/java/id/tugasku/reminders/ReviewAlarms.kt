package id.tugasku.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import id.tugasku.MainActivity
import id.tugasku.R
import id.tugasku.TugaskuApp
import id.tugasku.data.Repository
import id.tugasku.data.SettingsStore
import id.tugasku.domain.followup.FollowUpSession
import id.tugasku.domain.followup.Review
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId

/** One alarm at a time, always armed for the next session start; firing re-arms the one after. */
class ReviewAlarms(
    private val context: Context,
    private val repository: Repository,
    private val settings: SettingsStore,
) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    suspend fun reschedule() {
        val s = settings.current()
        if (!s.reviewReminders) {
            alarms.cancel(intent())
            return
        }
        val next = s.sessionTimes.next(LocalDateTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // setAlarmClock is the only alarm Doze and battery savers never postpone.
        val show = PendingIntent.getActivity(
            context, REQUEST_OPEN, Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_REVIEW, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarms.setAlarmClock(AlarmManager.AlarmClockInfo(next, show), intent())
    }

    suspend fun notifyCurrentSession() {
        val s = settings.current()
        val now = LocalDateTime.now()
        val session = s.sessionTimes.current(now.toLocalTime()) ?: return
        val items = Review.build(
            repository.activeProjectsOnce(), repository.membersOnce(), repository.followUpsOnce(),
            repository.everyRow().first(), now, s.sessionTimes,
        ).filter { it.needsCheck }
        if (items.isEmpty() || !Notifications.canPost(context)) return
        val p1 = items.count { it.isTopPriority }
        val sessionName = context.getString(
            when (session) {
                FollowUpSession.MORNING -> R.string.session_morning
                FollowUpSession.NOON -> R.string.session_noon
                FollowUpSession.EVENING -> R.string.session_evening
            },
        )
        val names = items.sortedBy { it.project.priority }.joinToString(", ") { it.project.name }
        val body = listOfNotNull(if (p1 > 0) context.getString(R.string.notif_review_p1, p1) else null, names).joinToString(" ")
        val open = PendingIntent.getActivity(
            context, REQUEST_OPEN,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_REVIEW, true)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notif_review_title, sessionName, items.size))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (p1 > 0) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private fun intent(): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_ALARM,
        Intent(context, ReviewReceiver::class.java).setAction(ACTION_SESSION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val CHANNEL = "review"
        const val ACTION_SESSION = "id.tugasku.REVIEW_SESSION"
        private const val REQUEST_ALARM = 7_001
        private const val REQUEST_OPEN = 7_002
        private const val NOTIFICATION_ID = 7_003

        fun createChannel(context: Context) {
            val channel = NotificationChannel(CHANNEL, context.getString(R.string.channel_review), NotificationManager.IMPORTANCE_HIGH)
                .apply { description = context.getString(R.string.channel_review_desc) }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}

class ReviewReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReviewAlarms.ACTION_SESSION) return
        val graph = TugaskuApp.graph(context)
        val pending = goAsync()
        graph.scope.launch {
            try {
                graph.reviewAlarms.notifyCurrentSession()
            } finally {
                graph.reviewAlarms.reschedule()
                pending.finish()
            }
        }
    }
}
