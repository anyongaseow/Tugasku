package id.tugasku.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import id.tugasku.MainActivity
import id.tugasku.R
import id.tugasku.TugaskuApp
import id.tugasku.capture.QuickAddActivity
import id.tugasku.data.db.TaskRow
import androidx.glance.material3.ColorProviders
import id.tugasku.ui.theme.DarkScheme
import id.tugasku.ui.theme.LightScheme
import java.time.LocalDate

/** Widgets use the app palette rather than wallpaper colours, so the brand blue stays the only accent. */
private val BrandColors = ColorProviders(light = LightScheme, dark = DarkScheme)

private val TaskIdKey = ActionParameters.Key<String>("task_id")

/** Today's open tasks with tappable checkboxes; only text and vectors, to stay under widget memory caps. */
class TodayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val rows = TugaskuApp.graph(context).repository.todaySnapshot(LocalDate.now()).take(30)
        val title = context.getString(R.string.today)
        val empty = context.getString(R.string.widget_today_empty)
        provideContent {
            GlanceTheme(colors = BrandColors) { TodayContent(title, empty, rows) }
        }
    }
}

@Composable
private fun TodayContent(title: String, empty: String, rows: List<TaskRow>) {
    Column(
        GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(20.dp).padding(12.dp),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$title · ${rows.size}",
                style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp, color = GlanceTheme.colors.onSurface),
                modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>()),
            )
            Image(
                ImageProvider(R.drawable.ic_add),
                contentDescription = null,
                modifier = GlanceModifier.size(32.dp).clickable(actionStartActivity<QuickAddActivity>()),
            )
        }
        Spacer(GlanceModifier.size(8.dp))
        if (rows.isEmpty()) {
            Text(empty, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant))
        } else {
            LazyColumn {
                items(rows, itemId = { it.task.id.hashCode().toLong() }) { row ->
                    Row(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        CheckBox(
                            checked = false,
                            onCheckedChange = actionRunCallback<CompleteTaskAction>(actionParametersOf(TaskIdKey to row.task.id)),
                        )
                        Spacer(GlanceModifier.width(4.dp))
                        Text(
                            row.task.title,
                            maxLines = 2,
                            style = TextStyle(color = GlanceTheme.colors.onSurface),
                            modifier = GlanceModifier.defaultWeight().clickable(
                                actionStartActivity(
                                    Intent().setClassName("id.tugasku", MainActivity::class.java.name)
                                        .putExtra(MainActivity.EXTRA_TASK_ID, row.task.id)
                                        .setData(android.net.Uri.parse("tugasku://task/${row.task.id}")),
                                ),
                            ),
                        )
                        row.task.startTime?.let {
                            Text(it, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp))
                        }
                    }
                }
            }
        }
    }
}

class CompleteTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[TaskIdKey] ?: return
        TugaskuApp.graph(context).repository.setCompleted(id, true)
        TodayWidget().updateAll(context)
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}

class QuickAddWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val label = context.getString(R.string.widget_add_task)
        provideContent {
            GlanceTheme(colors = BrandColors) {
                Box(
                    GlanceModifier.fillMaxSize().background(GlanceTheme.colors.primaryContainer).cornerRadius(28.dp)
                        .clickable(actionStartActivity<QuickAddActivity>()),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.padding(horizontal = 16.dp)) {
                        Image(ImageProvider(R.drawable.ic_add), contentDescription = null, modifier = GlanceModifier.size(24.dp))
                        Spacer(GlanceModifier.width(8.dp))
                        Text(label, style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontWeight = FontWeight.Medium))
                    }
                }
            }
        }
    }
}

class QuickAddWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickAddWidget()
}
