package it.clubaudiolibro.taskshelf.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import it.clubaudiolibro.taskshelf.MainActivity
import it.clubaudiolibro.taskshelf.R
import it.clubaudiolibro.taskshelf.core.Dataset
import it.clubaudiolibro.taskshelf.core.DayEntry
import it.clubaudiolibro.taskshelf.core.Format
import it.clubaudiolibro.taskshelf.core.Views
import it.clubaudiolibro.taskshelf.data.Effects
import it.clubaudiolibro.taskshelf.data.Store
import it.clubaudiolibro.taskshelf.ui.theme.DayColors
import it.clubaudiolibro.taskshelf.ui.theme.NightColors
import it.clubaudiolibro.taskshelf.ui.theme.ShelfColors
import java.time.LocalDate

/** L'elenco sulla Home: spunta, stellina e aggiunta rapida. */
class TaskWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = Store.get(context)
        val first = store.load()
        val view = WidgetPrefs(context).view(GlanceAppWidgetManager(context).getAppWidgetId(id))
        provideContent {
            val changes = remember { store.observe() }
            val data by changes.collectAsState(first)
            WidgetContent(context, data, view, LocalDate.now())
        }
    }

    companion object {
        suspend fun refresh(context: Context) = TaskWidget().updateAll(context)
    }
}

private fun both(pick: (ShelfColors) -> Color): ColorProvider = ColorProvider(pick(DayColors), pick(NightColors))

private fun text(size: Int, color: ColorProvider, bold: Boolean = true) =
    TextStyle(color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)

@Composable
fun WidgetContent(context: Context, data: Dataset, view: String, today: LocalDate) {
    // la lista scelta può essere stata eliminata
    val shown = if (Views.exists(data, view)) view else Views.MY_DAY
    val day = shown == Views.MY_DAY
    val entries = if (day) Views.day(data, today, today).filter { !it.task.done } else Views.open(data, shown, today).map { DayEntry(it, null) }
    val open = actionStartActivity(MainActivity.openView(context, shown))
    val add = actionStartActivity(QuickAddActivity.intent(context, shown))
    val ink = both { it.page.ink }
    Column(GlanceModifier.fillMaxSize().appWidgetBackground()) {
        Column(GlanceModifier.fillMaxWidth().defaultWeight().background(both { it.page.back }).cornerRadius(28.dp)) {
            Row(GlanceModifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (day) Format.header(today) else Views.title(data, shown), GlanceModifier.defaultWeight().padding(vertical = 8.dp).clickable(open), style = text(20, ink), maxLines = 1)
                if (entries.isNotEmpty()) Text("${entries.size}", GlanceModifier.padding(end = 12.dp), style = text(15, both { it.page.muted }))
            }
            if (entries.isEmpty()) {
                Box(GlanceModifier.fillMaxSize().clickable(open), contentAlignment = Alignment.Center) {
                    Text(if (day) "Niente per oggi" else "Niente da fare qui", style = text(15, both { it.page.muted }, bold = false))
                }
            } else LazyColumn(GlanceModifier.fillMaxSize()) {
                items(entries.take(60), { it.task.id.hashCode().toLong() }) { WidgetRow(context, data, it, day, today) }
            }
        }
        Box(GlanceModifier.height(8.dp)) { }
        Row(
            GlanceModifier.fillMaxWidth().height(52.dp).background(both { it.page.back }).cornerRadius(26.dp).padding(horizontal = 16.dp).clickable(add),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(ImageProvider(R.drawable.ic_add), null, GlanceModifier.size(24.dp), colorFilter = ColorFilter.tint(both { it.page.muted }))
            Text("Aggiungi un'attività", GlanceModifier.padding(start = 12.dp), style = text(16, both { it.page.muted }, bold = false), maxLines = 1)
        }
    }
}

@Composable
internal fun WidgetRow(context: Context, data: Dataset, entry: DayEntry, timed: Boolean, today: LocalDate) {
    val task = entry.task
    val target = actionParametersOf(TASK to task.id)
    val ink = both { it.of(entry.part).ink }
    val muted = both { it.of(entry.part).muted }
    Row(GlanceModifier.fillMaxWidth().background(both { it.of(entry.part).back }).padding(start = if (timed) 20.dp else 8.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (timed) Text(entry.time?.let(Format::time).orEmpty(), GlanceModifier.width(46.dp), style = text(14, muted), maxLines = 1)
        Icon(R.drawable.ic_circle, "Completa ${task.title}", ink, GlanceModifier.clickable(actionRunCallback<CompleteAction>(target)))
        Column(GlanceModifier.defaultWeight().padding(vertical = 10.dp).clickable(actionStartActivity(MainActivity.openTask(context, task.id)))) {
            Text(task.title, style = text(16, ink), maxLines = 2)
            val late = task.dueDate != null && task.dueDate!! < today
            val detail = if (timed) data.list(task.listId)?.name else Format.due(task, today)
            if (detail != null) Text(detail, style = text(13, if (late && !timed) both { it.late } else muted, bold = false), maxLines = 1)
        }
        Icon(
            if (task.starred) R.drawable.ic_star else R.drawable.ic_star_outline,
            if (task.starred) "Togli la stella a ${task.title}" else "Metti la stella a ${task.title}",
            if (task.starred) ink else muted, GlanceModifier.clickable(actionRunCallback<StarAction>(target)),
        )
    }
}

@Composable
private fun Icon(resource: Int, label: String, tint: ColorProvider, modifier: GlanceModifier) {
    Box(modifier.size(44.dp).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Image(ImageProvider(resource), null, GlanceModifier.size(24.dp), colorFilter = ColorFilter.tint(tint))
    }
}

private val TASK = ActionParameters.Key<String>("attivita")

class CompleteAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Store.get(context).setDone(parameters[TASK] ?: return, true)
        Effects.run(context)
    }
}

class StarAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Store.get(context).editTask(parameters[TASK] ?: return) { it.copy(starred = !it.starred) }
        Effects.run(context)
    }
}

class TaskWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = TaskWidget()

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val prefs = WidgetPrefs(context)
        appWidgetIds.forEach(prefs::forget)
    }
}
