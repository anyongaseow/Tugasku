package id.tugasku

import android.app.Application
import android.content.Context
import androidx.glance.appwidget.updateAll
import id.tugasku.data.AttachmentStore
import id.tugasku.data.ChangeListener
import id.tugasku.data.DeviceId
import id.tugasku.data.PhotoStore
import id.tugasku.data.Repository
import id.tugasku.data.SettingsStore
import id.tugasku.data.backup.BackupManager
import id.tugasku.data.backup.BackupWorker
import id.tugasku.data.db.AppDatabase
import id.tugasku.reminders.Notifications
import id.tugasku.reminders.ReminderScheduler
import id.tugasku.reminders.ReviewAlarms
import id.tugasku.widget.TodayWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppGraph(private val context: Context) {
    /** Outlives screens, so a write started just before navigating away still lands. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db = AppDatabase.build(context)
    val settings = SettingsStore(context)
    val repository = Repository(db, { DeviceId.get(context) }, settings)
    val scheduler = ReminderScheduler(context, repository, settings)
    val reviewAlarms = ReviewAlarms(context, repository, settings)
    val backup = BackupManager(context, db, repository)
    val attachments = AttachmentStore(context, repository)
    val photos = PhotoStore(context)

    init {
        repository.listener = object : ChangeListener {
            override suspend fun tasksChanged(taskIds: Collection<String>) {
                taskIds.forEach { scheduler.rescheduleTask(it) }
                refreshWidgets()
            }

            override suspend fun everythingChanged() = refreshWidgets()
        }
    }

    fun launch(block: suspend CoroutineScope.() -> Unit) {
        scope.launch(block = block)
    }

    suspend fun refreshWidgets() {
        runCatching { TodayWidget().updateAll(context) }
    }
}

class TugaskuApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun attachBaseContext(base: Context) = super.attachBaseContext(id.tugasku.core.AppLocale.wrap(base))

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        Notifications.createChannels(this)
        ReviewAlarms.createChannel(this)
        BackupWorker.schedule(this)
        graph.launch {
            graph.scheduler.rescheduleAll()
            graph.reviewAlarms.reschedule()
            graph.repository.trimOutbox()
        }
    }

    companion object {
        fun graph(context: Context): AppGraph = (context.applicationContext as TugaskuApp).graph
    }
}
